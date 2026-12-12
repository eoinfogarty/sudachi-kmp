pluginManagement {
    repositories {
        gradlePluginPortal()
        google()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "sudachi-kmp"

include(
    ":sudachi-kmp",
    ":natives:macos-arm64",
    ":natives:macos-x64",
    ":natives:linux-x64",
    ":natives:linux-arm64",
    ":natives:windows-x64",
    ":natives:all",
)
