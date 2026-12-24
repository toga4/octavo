plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.kotlin.multiplatform.library) apply false
    alias(libs.plugins.compose.compiler) apply false
    alias(libs.plugins.compose.multiplatform) apply false
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.kotlinter) apply false
}

val lintScripts = tasks.register<Exec>("lintScripts") {
    description = "シェルスクリプトを shellcheck で検査する"
    commandLine("bash", "-c", "shellcheck .github/scripts/*.sh")
}

val verifyShared = tasks.register("verifyShared") {
    group = "verification"
    description = "Android SDK の無い環境でもできる検査をすべて実行する"
    dependsOn(
        ":androidApp:lintKotlin",
        ":shared:lintKotlin",
        ":shared:jvmTest",
        ":shared:compileKotlinIosSimulatorArm64",
    )
}

tasks.register("verify") {
    group = "verification"
    description = "CI と同じ検査をすべて実行し、リリースの APK を組み立てる"
    dependsOn(
        verifyShared,
        lintScripts,
        ":androidApp:lintRelease",
        ":shared:testAndroidHostTest",
        ":androidApp:assembleRelease",
    )
}
