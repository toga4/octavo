import dev.detekt.gradle.Detekt
import groovy.json.JsonOutput
import groovy.json.JsonSlurper
import org.gradle.api.tasks.testing.logging.TestExceptionFormat
import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.ReturnValueCheckerMode
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile
import java.time.Duration
import javax.inject.Inject

plugins {
    alias(libs.plugins.about.libraries)
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    // 指定しないと、Android lint は、このモジュールのコードを何も言わずに飛ばす
    alias(libs.plugins.android.lint)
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
        minSdk = 31

        compilerOptions {
            jvmTarget = JvmTarget.JVM_17
        }
        androidResources {
            enable = true
        }
        withHostTest {
            isIncludeAndroidResources = true
        }
        lint {
            // テストには、テストのための少しの規則しか当てはまらず、調べる時間のほうが長い
            ignoreTestSources = true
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
            implementation(libs.kotlinx.datetime)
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
            // androidApp が使う。ライセンスの一覧はこのモジュールの依存から作るため、androidApp の依存もここに書く
            api(libs.androidx.activity.compose)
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

// 共通のコードは、detektMainJvm と detektTestJvm が調べる。Android では、Android だけのコードを調べる
mapOf("detektMainAndroid" to "compileAndroidMain", "detektHostTestAndroid" to "compileAndroidHostTest")
    .forEach { (detekt, compile) ->
        tasks.withType<Detekt>().named { it == detekt }.configureEach {
            exclude { "/src/common" in it.file.path }
            // 調べない共通のコードの型を、コンパイルした結果から読む
            libraries.from(tasks.named<KotlinCompile>(compile).flatMap { it.destinationDirectory })
        }
    }

// CI のログだけで、どの確認が、何を待って失敗したかが分かるようにする
tasks.withType<AbstractTestTask>().configureEach {
    testLogging.exceptionFormat = TestExceptionFormat.FULL
    // 終わらないテストを、CI のジョブの時間切れより先に止める。ジョブが時間切れになると、ログが残らないことがある
    timeout = Duration.ofMinutes(20)
}

// commonTest は、jvmTest がすべて動かす。同じテストを 2 回動かさないように、Android では androidHostTest に書いたクラスだけを動かす。
// 画面の部品は Android と JVM で実装が違うため、commonTest の UI のテストは、そのクラスから両方で動かす
tasks.withType<Test>().named { it == "testAndroidHostTest" }.configureEach {
    val sources = fileTree("src/androidHostTest/kotlin")
    include(sources.map { it.toRelativeString(sources.dir).replace(".kt", ".class") })
}

// 画面に書く日付が、動かすマシンの時刻帯で変わらないようにする
tasks.withType<Test>().configureEach { systemProperty("user.timezone", "UTC") }

tasks.named<Test>("jvmTest") {
    // 画面の描画に、ウィンドウは要らない。指定しないと、macOS がテストを画面のあるアプリとして起動し、使っているアプリからフォーカスを奪う
    systemProperty("java.awt.headless", "true")
    // Linux の malloc は、大きいメモリの解放が続くと、次に使うために手元に残す。画像のメモリを、解放したらすぐに OS へ返す
    environment("MALLOC_MMAP_THRESHOLD_", "1048576")
    // 画面の描画が、時間のほとんどを占める。メモリを使い切らないように、プロセスの数に上限を付ける
    maxParallelForks = Runtime.getRuntime().availableProcessors().coerceAtMost(4)
    // CI が、テストを何台かのマシンに分けて動かす。「0/2」は、2 台のうちの 1 台目を指す
    providers.gradleProperty("octavo.shard").orNull?.let { shard ->
        val (index, total) = shard.split("/").map(String::toInt)
        // テストの中の class は、「テスト$名前.class」という別のファイルになる。外側の class と同じマシンに割り当てる
        exclude { !it.isDirectory && it.name.substringBefore('.').substringBefore('$').hashCode().mod(total) != index }
    }
    // ソースを文字として調べるテストが読むファイル。変えたときに、前の結果を使い回さない
    inputs
        .files(
            fileTree("src"),
            rootProject.file("androidApp/src/main/AndroidManifest.xml"),
            rootProject.file("config/npm/package.json"),
            rootProject.fileTree("design") { include("*.dc.html", "canvas.json") },
        )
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
        // 圧縮したファイルは、開くたびに初めから読む。1 度に、要るものをすべて取り出す
        val texts = mutableMapOf<String, String>()
        packages.forEach { archive ->
            archives.tarTree(archive).matching { include((scripts.get() + "LICENSE").map { "package/$it" }) }.visit {
                if (!isDirectory) texts.putIfAbsent(path.removePrefix("package/"), file.readText())
            }
        }

        fun read(path: String): String = texts[path] ?: error("MathJax に $path が無い")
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

aboutLibraries {
    // ライセンスの文は、licenses に置いたものを使う
    offlineMode = true
    // アプリに入るのは、Android の依存だけである
    collect { filterVariants.add("android") }
    // POM にライセンスの書いていない依存があれば、ビルドを失敗させる
    library {
        requireLicense = true
        // 版の衝突を避けるためだけにあり、中身が無い
        exclusionPatterns.add("com.google.guava:listenablefuture".toPattern())
    }
}

/** ほかの人が作り、アプリに入れるもの。[texts] は、ライセンスの文のあるリソース */
data class Software(
    val name: String,
    val version: String?,
    val license: String,
    val texts: List<String>,
) : java.io.Serializable

/**
 * アプリに入れるソフトウェアの一覧を、ライセンスの文と一緒に作る。
 *
 * Apache License 2.0 のほかのライセンスは、文に著作者の名前を含む。
 * そのため、文を licenses の「グループの名前.txt」に置いていない依存があれば、ビルドを失敗させる。
 */
abstract class BundleLicenses : DefaultTask() {
    /** AboutLibraries が依存の POM から集めた一覧 */
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val libraries: RegularFileProperty

    /** 依存に無い、同梱するもの */
    @get:Input
    abstract val bundled: ListProperty<Software>

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NAME_ONLY)
    abstract val texts: ConfigurableFileCollection

    @get:OutputDirectory
    abstract val directory: DirectoryProperty

    @TaskAction
    fun bundle() {
        val software = (readLibraries() + bundled.get()).sortedBy { it.name.lowercase() }
        val output = directory.get().asFile
        output.deleteRecursively()
        texts.files
            .filter { file -> software.any { "$FOLDER/${file.name}" in it.texts } }
            .forEach { it.copyTo(output.resolve(it.name)) }
        output.resolve("software.json").writeText(JsonOutput.toJson(software.map { it.toMap() }))
    }

    /** 同じグループの同じ版のライブラリを、1 つにまとめる */
    private fun readLibraries(): List<Software> {
        val all = (JsonSlurper().parse(libraries.get().asFile) as Map<*, *>)["libraries"] as List<*>
        val groups = all.map { it as Map<*, *> }.groupBy { "${it["uniqueId"]}".substringBefore(':') }
        return groups.flatMap { (group, members) ->
            val versions = members.groupBy { "${it["artifactVersion"]}" }
            versions.map { (version, same) ->
                val name = if (versions.size == 1) group else same.map { "${it["uniqueId"]}" }.filterNot { it.endsWith("-bom") }.minBy { it.length }
                val license = same.flatMap { it["licenses"] as List<*> }.distinct().joinToString()
                Software(name, version, license, listOf(textOf(group, license)))
            }
        }
    }

    private fun textOf(
        group: String,
        license: String,
    ): String {
        val name = if (license == "Apache-2.0") license else group
        return "$FOLDER/$name.txt".takeIf { texts.files.any { it.name == "$name.txt" } }
            ?: error("$group ($license) のライセンスの文が、licenses/$name.txt に無い")
    }

    private fun Software.toMap() =
        mapOf("name" to name, "version" to version, "license" to license, "texts" to texts).filterValues { it != null }

    private companion object {
        const val FOLDER = "files/licenses"
    }
}

val bundleLicenses =
    tasks.register<BundleLicenses>("bundleLicenses") {
        description = "アプリに入れるソフトウェアの一覧を、ライセンスの文と一緒に作る"
        libraries.fileProvider(tasks.exportLibraryDefinitions.map { it.outputs.files.singleFile })
        texts.from(rootProject.fileTree("licenses"))
        directory = layout.buildDirectory.dir("licenses")

        fun bundle(
            name: String,
            version: Provider<String>,
            license: String,
            vararg texts: String,
        ) = bundled.add(version.map { Software(name, it, license, texts.toList()) })
        bundle(
            "mermaid",
            npmVersion("mermaid"),
            "MIT",
            "files/diagram/mermaid-LICENSE.txt",
            "files/diagram/mermaid-NOTICES.txt",
        )
        bundle("mathjax", npmVersion("mathjax"), "Apache-2.0", "files/formula/mathjax-LICENSE.txt")
        // 配布物に文が無く、package.json にライセンスの名前だけがある
        bundle(
            "@mathjax/mathjax-newcm-font",
            npmVersion("@mathjax/mathjax-newcm-font"),
            "Apache-2.0",
            "files/licenses/Apache-2.0.txt",
        )
        // コードの書体。Hack と源柔ゴシックを合わせて作ってある
        bundled.add(Software("HackGen", null, "OFL-1.1", listOf("files/licenses/HackGen-LICENSE.txt")))
        bundled.add(Software("Hack", null, "MIT, Bitstream Vera", listOf("files/licenses/Hack-LICENSE.txt")))
        bundled.add(Software("源柔ゴシック", null, "OFL-1.1", listOf("files/licenses/GenJyuuGothic-OFL.txt")))
        // コードの配色。色の値だけを写してある
        mapOf(
            "Atom One" to "One",
            "Catppuccin" to "Catppuccin",
            "Dracula" to "Dracula",
            "Nord" to "Nord",
            "Primer" to "Primer",
            "Tokyo Night" to "TokyoNight",
            "Visual Studio Code" to "VisualStudioCode",
        ).forEach { (name, file) ->
            bundled.add(Software(name, null, "MIT", listOf("files/licenses/$file-LICENSE.txt")))
        }
    }

// androidApp が、APK に入る依存と照らす
configurations.create("licenses") { isCanBeResolved = false }
artifacts.add("licenses", bundleLicenses.flatMap { it.directory.file("software.json") })

val commonResources =
    tasks.register<Sync>("prepareCommonResources") {
        description = "共通のリソースに、Mermaid と MathJax と、ライセンスを足す"
        val archives = objects.newInstance<Archives>().operations
        from("src/commonMain/composeResources")
        from(mermaid.elements.map { files -> files.map { archives.tarTree(it) } }) {
            include("package/dist/mermaid.min.js", "package/LICENSE", "package/THIRD_PARTY_NOTICES")
            val names = mapOf("LICENSE" to "mermaid-LICENSE.txt", "THIRD_PARTY_NOTICES" to "mermaid-NOTICES.txt")
            eachFile { path = "files/diagram/${names[name] ?: name}" }
            includeEmptyDirs = false
        }
        from(bundleMathJax) { into("files/formula") }
        from(bundleLicenses) { into("files/licenses") }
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
