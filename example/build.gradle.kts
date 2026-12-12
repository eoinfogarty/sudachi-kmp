import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl

plugins {
    alias(libs.plugins.kotlin.multiplatform)
}

val usePublished = providers.gradleProperty("sudachi.testPublished").isPresent

kotlin {
    @OptIn(ExperimentalKotlinGradlePluginApi::class)
    jvm {
        mainRun { mainClass.set("MainKt") }
    }
    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        browser {
            val published = usePublished
            commonWebpackConfig {
                outputFileName = "example.js"
                // The staged package must resolve on its own, even after a local build.
                if (published) configDirectory = null
            }
        }
        binaries.executable()
    }

    sourceSets {
        commonMain.dependencies {
            if (usePublished) {
                val version = providers.gradleProperty("VERSION_NAME").get()
                implementation("io.github.eoinfogarty:sudachi-kmp:$version")
            } else {
                implementation(project(":sudachi-kmp"))
            }
        }
        jvmMain.dependencies {
            SudachiRustSupport.detectHostJvmPlatformOrNull()?.let { host ->
                runtimeOnly(project(":natives:$host"))
            }
        }
        wasmJsMain {
            dependencies { implementation(libs.kotlinx.coroutines.core) }
            resources.srcDir(rootProject.tasks.named("compressTestDictionary"))
            if (!usePublished) {
                // In a project dependency the worker is a separate resource output.
                resources.srcDir(project(":sudachi-kmp").tasks.matching { it.name == "wasmJsProcessResources" })
            }
        }
    }
}

tasks.withType<JavaExec>().configureEach {
    val dictionary = rootProject.tasks.named<FetchTestDictionaryTask>("fetchTestDictionary").flatMap { it.outputFile }
    inputs.file(dictionary)
    systemProperty("sudachi.dictionary", dictionary.get().asFile.absolutePath)
}
