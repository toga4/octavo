import org.gradle.api.tasks.testing.logging.TestExceptionFormat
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
            implementation(libs.snakeyaml.engine.kmp)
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
            implementation(libs.androidx.concurrent.futures.ktx)
            implementation(libs.androidx.javascriptengine)
            // 動く GIF を再生する。Android 以外は、最初のコマだけを見せる
            implementation(libs.coil.gif)
            implementation(libs.ktor.client.okhttp)
        }
        jvmTest.dependencies {
            implementation(libs.coil.test)
            // 端末の代わりに、数式を描く JavaScript を動かす
            implementation(libs.graaljs)
            implementation(libs.graaljs.polyglot)
            // 問い合わせを、GitHub のスキーマと照らす
            implementation(libs.graphql.java)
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

// CI のログだけで、どの確認が、何を待って失敗したかが分かるようにする
tasks.withType<AbstractTestTask>().configureEach { testLogging.exceptionFormat = TestExceptionFormat.FULL }

tasks.named("jvmTest") {
    // ソースを文字として調べるテストが読むファイル。変えたときに、前の結果を使い回さない
    inputs
        .files(fileTree("src"), rootProject.file("androidApp/src/main/AndroidManifest.xml"))
        .withPropertyName("inspectedSources")
        .withPathSensitivity(PathSensitivity.RELATIVE)
    // 宣言しないと、テストの結果をキャッシュから戻したときに、前に描いた古い画像が残る
    outputs.dir(layout.buildDirectory.dir("screens")).withPropertyName("screens")
}

// 図を描く Mermaid・数式を描く MathJax・テストで使う GitHub のスキーマ。Maven には新しい版が無いため、npm の配布物から取り出す。
// 版は、Dependabot が上げられるように、npm の形式のファイルに書く
fun npmVersion(name: String): Provider<String> =
    providers
        .fileContents(rootProject.layout.projectDirectory.file("config/npm/package.json"))
        .asText
        .map { """"$name": "([\d.]+)"""".toRegex().find(it)?.groupValues?.get(1) ?: error("$name の版が無い") }

val mermaid = configurations.create("mermaid") { isCanBeConsumed = false }
val mathJax = configurations.create("mathJax") { isCanBeConsumed = false }
val gitHubSchema = configurations.create("gitHubSchema") { isCanBeConsumed = false }
dependencies {
    addProvider(mermaid.name, npmVersion("mermaid").map { "npm:mermaid:$it@tgz" })
    addProvider(mathJax.name, npmVersion("mathjax").map { "npm:mathjax:$it@tgz" })
    addProvider(
        mathJax.name,
        npmVersion("@mathjax/mathjax-newcm-font").map { "@mathjax:mathjax-newcm-font:$it@tgz" },
    )
    addProvider(gitHubSchema.name, npmVersion("@octokit/graphql-schema").map { "@octokit:graphql-schema:$it@tgz" })
}

/** MathJax の部品のうち、TeX を SVG にするのに要るものを、[scripts] の順に 1 つのファイルにまとめる */
@CacheableTask
abstract class BundleMathJax : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val packages: ConfigurableFileCollection

    @get:Input
    abstract val scripts: ListProperty<String>

    @get:OutputDirectory
    abstract val directory: DirectoryProperty

    @get:Inject
    abstract val archives: ArchiveOperations

    @TaskAction
    fun bundle() {
        val trees = packages.map { archives.tarTree(it) }

        fun read(path: String): String =
            trees.firstNotNullOfOrNull { it.matching { include("package/$path") }.singleOrNull() }?.readText()
                ?: error("MathJax に $path が無い")
        directory.file("mathjax.js").get().asFile.writeText(scripts.get().joinToString("\n;\n") { read(it) })
        directory.file("mathjax-LICENSE.txt").get().asFile.writeText(read("LICENSE"))
    }
}

val bundleMathJax =
    tasks.register<BundleMathJax>("bundleMathJax") {
        description = "MathJax の部品を、アプリに入れる 1 つのファイルにまとめる"
        packages.from(mathJax)
        directory = layout.buildDirectory.dir("mathJax")
        // 前の部品を使う部品を、後に置く
        scripts.addAll("loader.js", "startup.js", "core.js", "adaptors/liteDOM.js", "input/tex.js")
        scripts.addAll(
            listOf("boldsymbol", "braket", "color", "enclose", "cancel", "mathtools")
                .map { "input/tex/extensions/$it.js" },
        )
        scripts.addAll("output/svg.js", "svg.js")
        // よく使う書体だけを入れる。入れていない文字は、端末の書体で描く
        scripts.addAll(
            listOf(
                "accents",
                "arrows",
                "calligraphic",
                "double-struck",
                "fraktur",
                "marrows",
                "math",
                "monospace",
                "mshapes",
                "sans-serif",
                "sans-serif-b",
                "script",
                "shapes",
                "symbols",
                "variants",
            ).map { "svg/dynamic/$it.js" },
        )
    }

interface Archives {
    @get:Inject
    val operations: ArchiveOperations
}

val commonResources =
    tasks.register<Sync>("prepareCommonResources") {
        description = "共通のリソースに、Mermaid と MathJax と、そのライセンスを足す"
        val archives = objects.newInstance<Archives>().operations
        from("src/commonMain/composeResources")
        from(mermaid.elements.map { files -> files.map { archives.tarTree(it) } }) {
            include("package/dist/mermaid.min.js", "package/LICENSE")
            eachFile { path = "files/diagram/${if (name == "LICENSE") "mermaid-LICENSE.txt" else name}" }
            includeEmptyDirs = false
        }
        from(bundleMathJax) { into("files/formula") }
        into(layout.buildDirectory.dir("commonResources"))
    }

val gitHubSchemaResources =
    tasks.register<Sync>("prepareGitHubSchema") {
        description = "GitHub の GraphQL のスキーマを、テストのリソースに置く"
        val archives = objects.newInstance<Archives>().operations
        from(gitHubSchema.elements.map { files -> files.map { archives.tarTree(it) } }) {
            include("package/schema.graphql")
            eachFile { path = "github-schema.graphql" }
            includeEmptyDirs = false
        }
        into(layout.buildDirectory.dir("gitHubSchema"))
    }
kotlin.sourceSets.named("jvmTest") { resources.srcDir(gitHubSchemaResources) }

compose.resources {
    packageOfResClass = "dev.clomie.octavo.resources"
    customDirectory("commonMain", layout.dir(commonResources.map { it.destinationDir }))
}
