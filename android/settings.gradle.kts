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
    ":core:ui",
    ":core:update",
    ":feature:articles",
    ":feature:vocabulary",
    ":feature:settings",
    ":feature:account",
)
