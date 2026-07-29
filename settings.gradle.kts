pluginManagement {
    includeBuild("build-logic")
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

rootProject.name = "Petu"
include(":app")
include(":core:common")
include(":core:designsystem")
include(":core:ui")
include(":core:network")
include(":core:datastore")
include(":core:security")
include(":core:database")
include(":core:ai")
include(":core:miniapp")
include(":core:backup")
include(":core:integrations:fitbit")
include(":feature:nutrition")
include(":feature:todo")
include(":feature:notes")
include(":feature:period")
include(":feature:finance")
include(":feature:investments")
