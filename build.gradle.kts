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

/** CI は、検査のまとまりの名前を checks.yaml に並べて動かす。書き忘れると、その検査は CI で動かない */
val checkedParts: TaskProvider<Exec> =
    tasks.register<Exec>("checkedParts") {
        group = "verification"
        val workflow = ".github/workflows/checks.yaml"
        val parts = (partsWithoutAndroidSdk + partsWithAndroidSdk).joinToString(" ") { it.name }
        val find = "grep -qwF \"\$part\" $workflow || { echo \"\$part を $workflow に足す\" >&2; exit 1; }"
        commandLine("bash", "-c", "for part in $parts; do $find; done")
    }

/** 検査のまとまりを作る。CI は、まとまりごとに別のマシンで同時に動かす */
fun registerPart(
    name: String,
    vararg checks: Any,
) = tasks.register(name) {
    group = "verification"
    dependsOn(*checks)
}

val partsWithoutAndroidSdk =
    listOf(
        registerPart(
            "verifyQuick",
            bareConditions,
            toolchainRange,
            checkedParts,
            registerScriptLint("actionlint", "actionlint"),
            registerScriptLint("shellcheck", "bash", "-c", "shellcheck .github/scripts/*.sh design/*.sh"),
            registerScriptLint("zizmor", "zizmor", "--offline", "--quiet", ".github"),
            ":androidApp:checkLicenses",
            ":androidApp:lintKotlin",
            ":shared:lintKotlin",
            // 型を調べない規則だけなら、Android のコードにも SDK 無しで動く
            ":androidApp:detektReleaseSourceSet",
            ":shared:detektAndroidMainSourceSet",
            ":shared:detektAndroidHostTestSourceSet",
            ":shared:detektAndroidDeviceTestSourceSet",
            ":shared:compileKotlinIosSimulatorArm64",
        ),
        registerPart("verifyMainTypes", ":shared:detektMainJvm"),
        registerPart("verifyTestTypes", ":shared:detektTestJvm"),
        registerPart("verifyTests", ":shared:jvmTest"),
    )

val partsWithAndroidSdk =
    listOf(
        registerPart(
            "verifyAndroidTypes",
            ":androidApp:detektRelease",
            ":shared:detektMainAndroid",
            ":shared:detektHostTestAndroid",
            ":shared:detektDeviceTestAndroid",
        ),
        registerPart("verifyAndroidLint", ":androidApp:lintRelease"),
        registerPart("verifyAndroidTests", ":shared:testAndroidHostTest"),
    )

tasks.register("verifyWithoutAndroidSdk") {
    group = "verification"
    description = "Android SDK の無い環境でもできる検査をすべて実行する"
    dependsOn(partsWithoutAndroidSdk)
}

val packageForDevices =
    tasks.register("packageForDevices") {
        group = "build"
        description = "リリースの APK と、端末で動かすテストを組み立てる"
        dependsOn(":androidApp:assembleRelease", ":shared:assembleAndroidDeviceTest")
    }

tasks.register("verify") {
    group = "verification"
    description = "CI と同じ検査をすべて実行し、端末に入れるものを組み立てる"
    dependsOn(partsWithoutAndroidSdk, partsWithAndroidSdk, packageForDevices)
}
