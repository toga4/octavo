import groovy.json.JsonSlurper
import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.ReturnValueCheckerMode

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.detekt)
    alias(libs.plugins.kotlinter)
}

val appVersionCode = providers.gradleProperty("octavo.versionCode").map(String::toInt).orElse(1)

android {
    namespace = "dev.clomie.octavo"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "dev.clomie.octavo"
        minSdk = 37
        targetSdk = 37
        versionCode = appVersionCode.get()
        versionName = "0.1.${appVersionCode.get()}"
    }

    buildTypes {
        debug {
            // Releases から入れたアプリと同じ端末に並べて入れる
            applicationIdSuffix = ".debug"
        }
        release {
            optimization {
                enable = true
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    dependenciesInfo {
        // Play だけが読める依存の一覧で、Releases で配る APK には要らない
        includeInApk = false
    }

    lint {
        warningsAsErrors = true
        checkDependencies = true
        // 依存の更新は Dependabot が知らせる
        disable += setOf("AndroidGradlePluginVersion", "GradleDependency", "NewerVersionAvailable")
    }
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
        allWarningsAsErrors = true
    }
    @OptIn(ExperimentalKotlinGradlePluginApi::class)
    returnValueCheckerMode = ReturnValueCheckerMode.Full
}

val licenses = configurations.create("licenses") { isCanBeConsumed = false }

dependencies {
    implementation(project(":shared"))
    licenses(project(path = ":shared", configuration = "licenses"))
}

/** APK に入る依存が、同じ版でライセンスの一覧に載っていることを確かめる。一覧は shared の依存から作る */
abstract class CheckLicenses : DefaultTask() {
    @get:Input
    abstract val root: Property<ResolvedComponentResult>

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val software: ConfigurableFileCollection

    @TaskAction
    fun check() {
        val listed =
            (JsonSlurper().parse(software.singleFile) as List<*>)
                .map { it as Map<*, *> }
                .map { "${it["name"]}".substringBefore(':') + ":" + it["version"] }
        val missing = modules().map { "${it.group}:${it.version}" }.toSet() - listed.toSet()
        check(missing.isEmpty()) { "ライセンスの一覧に無い依存が APK に入る。shared の依存に書く: $missing" }
    }

    private fun modules(): List<ModuleComponentIdentifier> {
        val found = mutableSetOf(root.get())
        val queue = ArrayDeque(found)
        while (queue.isNotEmpty()) {
            val next = queue.removeFirst().dependencies.filterIsInstance<ResolvedDependencyResult>()
            queue += next.map { it.selected }.filter(found::add)
        }
        return found
            .mapNotNull { it.id as? ModuleComponentIdentifier }
            // 版の衝突を避けるためだけにあり、中身が無い
            .filterNot { it.version.startsWith("9999.0-empty") }
    }
}

val checkLicenses =
    tasks.register<CheckLicenses>("checkLicenses") {
        group = "verification"
        software.from(licenses)
    }

androidComponents.onVariants(androidComponents.selector().withBuildType("release")) { variant ->
    checkLicenses.configure { root = variant.runtimeConfiguration.incoming.resolutionResult.rootComponent }
}
