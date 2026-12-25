import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.ReturnValueCheckerMode
import javax.inject.Inject

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.detekt)
    alias(libs.plugins.kotlinter)
}

kotlin {
    android {
        namespace = "dev.clomie.octavo.shared"
        compileSdk {
            version = release(37) { minorApiLevel = 2 }
        }
        minSdk = 37

        compilerOptions {
            jvmTarget = JvmTarget.JVM_17
        }
        androidResources {
            enable = true
        }
        withHostTest {
            isIncludeAndroidResources = true
        }
        // Robolectric では確かめられない WebView のテスト。CI の smoke が、エミュレータで動かす
        withDeviceTest {
            instrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        }
    }

    // Android SDK の無い環境で、共通のコードのテストと画面の描画を動かすためのターゲット
    jvm {
        compilerOptions {
            jvmTarget = JvmTarget.JVM_17
        }
    }

    iosArm64()
    iosSimulatorArm64()

    compilerOptions {
        allWarningsAsErrors = true
    }
    @OptIn(ExperimentalKotlinGradlePluginApi::class)
    returnValueCheckerMode = ReturnValueCheckerMode.Full

    sourceSets {
        commonMain.dependencies {
            implementation(libs.coil.compose)
            implementation(libs.coil.network.ktor)
            implementation(libs.coil.svg)
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.material3)
            implementation(libs.compose.ui)
            implementation(libs.compose.components.resources)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.ktor.client.core)
            implementation(libs.lifecycle.runtime.compose)
            implementation(libs.lifecycle.viewmodel.compose)
            implementation(libs.lifecycle.viewmodel.navigation3)
            implementation(libs.navigation3.ui)
            implementation(libs.okio)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.ktor.client.mock)
            implementation(libs.compose.ui.test)
            implementation(libs.okio.fakefilesystem)
        }
        androidMain.dependencies {
            implementation(libs.androidx.browser)
            // 動く GIF を再生する。Android 以外は、最初のコマだけを見せる
            implementation(libs.coil.gif)
            implementation(libs.ktor.client.okhttp)
        }
        jvmTest.dependencies {
            implementation(libs.coil.test)
            // Dispatchers.Main の実装
            implementation(libs.kotlinx.coroutines.swing)
        }
        getByName("androidHostTest").dependencies {
            implementation(kotlin("test-junit"))
            implementation(libs.androidx.compose.ui.test.manifest)
            implementation(libs.robolectric)
        }
        getByName("androidDeviceTest").dependencies {
            implementation(kotlin("test-junit"))
            implementation(libs.androidx.compose.ui.test.manifest)
            implementation(libs.androidx.test.junit)
            implementation(libs.androidx.test.runner)
            implementation(libs.compose.ui.test)
        }
    }
}

tasks.named("jvmTest") {
    // ソースを文字として調べるテストが読むファイル。変えたときに、前の結果を使い回さない
    inputs
        .files(fileTree("src"), rootProject.file("androidApp/src/main/AndroidManifest.xml"))
        .withPropertyName("inspectedSources")
        .withPathSensitivity(PathSensitivity.RELATIVE)
}

// 図を描く Mermaid。Maven には新しい版が無いため、npm の配布物から取り出す。
// 版は、Dependabot が上げられるように、npm の形式のファイルに書く
val mermaid =
    configurations.create("mermaid") {
        isCanBeConsumed = false
    }
dependencies.addProvider(
    mermaid.name,
    providers
        .fileContents(rootProject.layout.projectDirectory.file("config/mermaid/package.json"))
        .asText
        .map { """"mermaid": "([\d.]+)"""".toRegex().find(it)?.groupValues?.get(1) ?: error("Mermaid の版が無い") }
        .map { "npm:mermaid:$it@tgz" },
)

interface Archives {
    @get:Inject
    val operations: ArchiveOperations
}

val commonResources =
    tasks.register<Sync>("prepareCommonResources") {
        description = "共通のリソースに、Mermaid とそのライセンスを足す"
        val archives = objects.newInstance<Archives>().operations
        from("src/commonMain/composeResources")
        from(mermaid.elements.map { files -> files.map { archives.tarTree(it) } }) {
            include("package/dist/mermaid.min.js", "package/LICENSE")
            eachFile { path = "files/diagram/${if (name == "LICENSE") "mermaid-LICENSE.txt" else name}" }
            includeEmptyDirs = false
        }
        into(layout.buildDirectory.dir("commonResources"))
    }

compose.resources {
    packageOfResClass = "dev.clomie.octavo.resources"
    customDirectory("commonMain", layout.dir(commonResources.map { it.destinationDir }))
}
