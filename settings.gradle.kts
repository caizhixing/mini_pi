pluginManagement {
    plugins {
        id("org.jetbrains.compose") version "1.10.3"
        id("org.jetbrains.kotlin.plugin.compose") version "2.2.10"
        id("org.jetbrains.kotlin.jvm") version "2.2.10"
        id("com.android.library") version "9.5.3"
        id("com.android.kotlin.multiplatform.library") version "9.5.3"
    }
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "MiniPi"
include(":app")
include(":core")
include(":shared")
include(":ui")
include(":desktop")
