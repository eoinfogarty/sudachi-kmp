import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.detekt)
}

val useStagedPublished = providers.gradleProperty("sudachi.testPublished").isPresent
val publishedVersion = providers.gradleProperty("sudachi.publishedVersion").orNull
val usePublished = useStagedPublished || publishedVersion != null

kotlin {
    applyDefaultHierarchyTemplate()

    android {
        namespace = "ie.redstar.sudachi.playground.shared"
        compileSdk {
            version = release(37) {
                minorApiLevel = 1
            }
        }
        minSdk = 24
        androidResources {
            enable = true
        }
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    jvm {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    listOf(
        iosArm64(),
        iosSimulatorArm64(),
    ).forEach { iosTarget ->
        iosTarget.binaries.framework {
            baseName = "ComposeApp"
            isStatic = true
        }
    }

    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        browser {
            val published = usePublished
            commonWebpackConfig {
                outputFileName = "playground.js"
                if (published) configDirectory = null
            }
        }
        binaries.executable()
    }

    sourceSets {
        commonMain {
            dependencies {
                if (publishedVersion != null) {
                    implementation("io.github.eoinfogarty:sudachi-kmp:$publishedVersion")
                } else if (useStagedPublished) {
                    val version = providers.gradleProperty("VERSION_NAME").get()
                    implementation("io.github.eoinfogarty:sudachi-kmp:$version")
                } else {
                    implementation(project(":sudachi-kmp"))
                }
                implementation(libs.compose.runtime)
                implementation(libs.compose.foundation)
                implementation(libs.compose.ui)
                implementation(libs.compose.material3)
                implementation(libs.compose.components.resources)
                implementation(libs.compose.ui.tooling.preview)
                implementation(libs.compose.material3.adaptive)
                implementation(libs.androidx.lifecycle.viewmodel.compose)
                implementation(libs.androidx.lifecycle.runtime.compose)
                implementation(libs.kotlinx.coroutines.core)
            }
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
        }
        androidMain.dependencies {
            implementation(libs.compose.ui.tooling)
        }
        jvmMain.dependencies {
            implementation(libs.kotlinx.coroutines.swing)
            SudachiRustSupport.detectHostJvmPlatformOrNull()?.let { host ->
                runtimeOnly(project(":natives:$host"))
            }
        }
        listOf(androidMain, jvmMain, wasmJsMain).forEach { sourceSet ->
            sourceSet.configure { resources.srcDir(rootProject.tasks.named("compressTestDictionary")) }
        }
        wasmJsMain {
            if (!usePublished) {
                resources.srcDir(project(":sudachi-kmp").tasks.matching { it.name == "wasmJsProcessResources" })
            }
        }
    }
}

compose.desktop {
    application {
        mainClass = "ie.redstar.sudachi.playground.MainKt"
    }
}

compose.resources {
    packageOfResClass = "ie.redstar.sudachi.playground.generated.resources"
    generateResClass = always
}

detekt {
    toolVersion = libs.versions.detekt.get()
    config.setFrom(files(rootProject.file("gradle/detekt.yml")))
    buildUponDefaultConfig = true
    autoCorrect = false
    source.setFrom(
        files(
            "src/commonMain/kotlin",
            "src/androidMain/kotlin",
            "src/jvmMain/kotlin",
            "src/iosMain/kotlin",
            "src/wasmJsMain/kotlin",
            "src/commonTest/kotlin",
        ),
    )
}
