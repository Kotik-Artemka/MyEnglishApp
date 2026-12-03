pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "BriefAndroid"

include(
    ":app",
    ":core:model",
    ":core:storage",
    ":core:network",
    ":core:dictionary",
    ":feature:articles",
    ":feature:vocabulary",
    ":feature:settings",
)
