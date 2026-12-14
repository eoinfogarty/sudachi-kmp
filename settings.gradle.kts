pluginManagement {
    repositories {
        gradlePluginPortal()
        google()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositories {
        if (providers.gradleProperty("sudachi.testPublished").isPresent) {
            exclusiveContent {
                forRepository { maven { url = uri("build/smoke-maven-repo") } }
                filter { includeGroup("io.github.eoinfogarty") }
            }
        }
        google()
        mavenCentral()
    }
}

rootProject.name = "sudachi-kmp"

include(
    ":sudachi-kmp",
    ":sudachi-gradle-plugin",
    ":example:cli",
    ":example:composeApp",
    ":example:androidApp",
    ":natives:macos-arm64",
    ":natives:macos-x64",
    ":natives:linux-x64",
    ":natives:linux-arm64",
    ":natives:windows-x64",
    ":natives:all",
)
