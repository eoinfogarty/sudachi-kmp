import ie.redstar.sudachi.gradle.SudachiPlugin
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
    application
    alias(libs.plugins.detekt)
}

apply<SudachiPlugin>()

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

application {
    mainClass.set("ie.redstar.sudachi.cli.MainKt")
}

dependencies {
    implementation(project(":sudachi-kmp"))
    SudachiRustSupport.detectHostJvmPlatformOrNull()?.let { host ->
        runtimeOnly(project(":natives:$host"))
    }
}

detekt {
    toolVersion = libs.versions.detekt.get()
    config.setFrom(files(rootProject.file("gradle/detekt.yml")))
    buildUponDefaultConfig = true
    autoCorrect = false
    source.setFrom(files("src/main/kotlin"))
}
