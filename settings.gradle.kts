pluginManagement {
    // Resolve the published compiler artifact directly if the plugin marker is unavailable.
    resolutionStrategy {
        eachPlugin {
            if (requested.id.id == "org.jetbrains.kotlin.plugin.compose") {
                useModule("org.jetbrains.kotlin:compose-compiler-gradle-plugin:${requested.version}")
            }
        }
    }
    repositories {
        mavenCentral()
        google {
            content { excludeGroupByRegex("org\\.jetbrains(\\..*)?") }
        }
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        mavenCentral()
        google {
            content { excludeGroupByRegex("org\\.jetbrains(\\..*)?") }
        }
    }
}
rootProject.name = "Recomp"
include(":app")
