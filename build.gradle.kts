import dev.detekt.gradle.Detekt
import dev.detekt.gradle.extensions.DetektExtension
import org.jmailen.gradle.kotlinter.tasks.ConfigurableKtLintTask

plugins {
    alias(libs.plugins.about.libraries) apply false
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.kotlin.multiplatform.library) apply false
    alias(libs.plugins.android.lint) apply false
    alias(libs.plugins.compose.compiler) apply false
    alias(libs.plugins.compose.multiplatform) apply false
    alias(libs.plugins.detekt) apply false
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.kotlinter) apply false
}

// 静的解析の設定を、すべてのモジュールでそろえる
subprojects {
    // Compose が生成する Res など、手で直さないコードは検査しない
    val isGenerated = Spec<FileTreeElement> { "/build/generated/" in it.file.path }
    pluginManager.withPlugin("org.jmailen.kotlinter") {
        dependencies.add("ktlint", rootProject.libs.compose.rules.ktlint)
        tasks.withType<ConfigurableKtLintTask>().configureEach { exclude(isGenerated) }
    }
    pluginManager.withPlugin("dev.detekt") {
        extensions.configure<DetektExtension> {
            buildUponDefaultConfig = true
            parallel = true
        }
        tasks.withType<Detekt>().configureEach { exclude(isGenerated) }
    }
}

/** CI の設定とシェルスクリプトを、config/lint/uv.lock で版を固定した道具で検査する */
fun registerScriptLint(
    name: String,
    vararg command: String,
) = tasks.register<Exec>(name) {
    group = "verification"
    environment("UV_PROJECT_ENVIRONMENT", layout.buildDirectory.dir("lint").get().asFile.path)
    commandLine("uv", "run", "--project", "config/lint", "--locked", *command)
}

/**
 * macOS の bash 3.2 は、`[[ ]]` か `(( ))` だけの行が偽になっても、`set -e` で止まらない。
 * 条件を確かめたつもりで先へ進むため、`if` で書く。
 */
val bareConditions =
    tasks.register<Exec>("bareConditions") {
        group = "verification"
        val pattern = """^\s*(\[\[.*\]\]|\(\(.*\)\))\s*$"""
        commandLine("bash", "-c", "! grep -nE '$pattern' .github/scripts/*.sh design/*.sh")
    }

/** Dependabot に上げさせる AGP と Gradle の範囲は、Kotlin の版で決まる。Kotlin だけを上げると、正式に対応した版の PR が来ないままになる */
val toolchainRange =
    tasks.register<Exec>("toolchainRange") {
        group = "verification"
        val config = ".github/dependabot.yml"
        val kotlin = libs.versions.kotlin.get()
        val message = "Kotlin $kotlin の互換表を見て、$config の AGP と Gradle の範囲を直す"
        commandLine("bash", "-c", "grep -qF '# Kotlin $kotlin が' $config || { echo '$message' >&2; exit 1; }")
    }

val scriptLints =
    listOf(
        bareConditions,
        toolchainRange,
        registerScriptLint("actionlint", "actionlint"),
        registerScriptLint("shellcheck", "bash", "-c", "shellcheck .github/scripts/*.sh design/*.sh"),
        registerScriptLint("zizmor", "zizmor", "--offline", "--quiet", ".github"),
    )

val verifyWithoutAndroidSdk =
    tasks.register("verifyWithoutAndroidSdk") {
        group = "verification"
        description = "Android SDK の無い環境でもできる検査をすべて実行する"
        dependsOn(
            scriptLints,
            ":androidApp:checkLicenses",
            ":androidApp:lintKotlin",
            ":shared:lintKotlin",
            ":shared:detektMainJvm",
            ":shared:detektTestJvm",
            // 型を調べない規則だけなら、Android のコードにも SDK 無しで動く
            ":androidApp:detektReleaseSourceSet",
            ":shared:detektAndroidMainSourceSet",
            ":shared:detektAndroidHostTestSourceSet",
            ":shared:detektAndroidDeviceTestSourceSet",
            ":shared:jvmTest",
            ":shared:compileKotlinIosSimulatorArm64",
        )
    }

/** Android SDK の無い環境では、Android のコードをコンパイルできない。CI は、その誤りを早く知らせるため、`verify` より先に実行する */
tasks.register("compileAndroid") {
    group = "verification"
    description = "Android のコードとテストを、すべてコンパイルする"
    dependsOn(
        ":shared:compileAndroidMain",
        ":shared:compileAndroidHostTest",
        ":shared:compileAndroidDeviceTest",
        ":androidApp:compileReleaseKotlin",
    )
}

tasks.register("verify") {
    group = "verification"
    description = "CI と同じ検査をすべて実行し、リリースの APK と、端末で動かすテストを組み立てる"
    dependsOn(
        verifyWithoutAndroidSdk,
        ":androidApp:detektRelease",
        ":androidApp:lintRelease",
        ":shared:detektMainAndroid",
        ":shared:detektHostTestAndroid",
        ":shared:detektDeviceTestAndroid",
        ":shared:testAndroidHostTest",
        ":androidApp:assembleRelease",
        ":shared:assembleAndroidDeviceTest",
    )
}
