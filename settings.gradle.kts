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

rootProject.name = "Mori-Android"
include(":app")
// Mori Admin on the Galaxy Watch (Wear OS): reads the laptop admin console over Wi-Fi. Sample data only.
include(":wear")
