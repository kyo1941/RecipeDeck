pluginManagement {
    repositories {
        if (System.getenv("REFUSE") != null) {
            maven {
                url = uri("http://127.0.0.1:18999/m2")
                isAllowInsecureProtocol = true
            }
        }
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
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version (if (System.getenv("REFUSE") != null) "9.9.9" else "1.0.0")
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "RecipeDeck"
include(":androidApp")
include(":shared:domain")
include(":shared:usecase")
include(":shared:data")
include(":shared:ui")
include(":shared:app")
include(":shared:testing")
