pluginManagement {
    repositories {
        google()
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

rootProject.name = "DownloadSort"
include(":core") // Pure Kotlin logic, tested on any computer
include(":app")  // DownloadSort: sees files, has no internet permission

// Raise vulnerable build tooling libraries to patched versions.
apply(from = "gradle/security-floors.settings.gradle.kts")
