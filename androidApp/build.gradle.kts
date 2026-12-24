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

dependencies {
    implementation(project(":shared"))
    implementation(libs.androidx.activity.compose)
}
