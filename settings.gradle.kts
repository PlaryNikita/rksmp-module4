pluginManagement {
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

rootProject.name = "rksmp-module4"
include(":zad1")
include(":zad2")
include(":zad3")
include(":zad4")
include(":zad5")
include(":zad6")
include(":zad7")
include(":zad8")
include(":zad9")
include(":zad10")
include(":zad11")
include(":zad12")
include(":zad13")
include(":zad14")
