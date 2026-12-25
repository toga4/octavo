pluginManagement {
    repositories {
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories {
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        mavenCentral()
        // Mermaid と MathJax だけを npm から取る
        exclusiveContent {
            forRepository {
                ivy("https://registry.npmjs.org") {
                    patternLayout { artifact("[module]/-/[module]-[revision].[ext]") }
                    metadataSources { artifact() }
                }
            }
            filter {
                includeModule("npm", "mermaid")
                includeModule("npm", "mathjax")
            }
        }
        exclusiveContent {
            forRepository {
                ivy("https://registry.npmjs.org/@mathjax") {
                    patternLayout { artifact("[module]/-/[module]-[revision].[ext]") }
                    metadataSources { artifact() }
                }
            }
            filter { includeGroup("@mathjax") }
        }
    }
}

rootProject.name = "octavo"

include(":androidApp")
include(":shared")
