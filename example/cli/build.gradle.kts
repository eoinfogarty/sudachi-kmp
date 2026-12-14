import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
    application
    alias(libs.plugins.detekt)
}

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

sourceSets.main {
    resources.srcDir(rootProject.tasks.named("compressTestDictionary"))
}

detekt {
    toolVersion = libs.versions.detekt.get()
    config.setFrom(files(rootProject.file("gradle/detekt.yml")))
    buildUponDefaultConfig = true
    autoCorrect = false
    source.setFrom(files("src/main/kotlin"))
}
