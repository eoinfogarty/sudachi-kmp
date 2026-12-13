import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.JavaExec
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.process.CommandLineArgumentProvider
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
    application
    alias(libs.plugins.detekt)
}

abstract class SudachiDictionaryArgProvider : CommandLineArgumentProvider {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val dictionaryFile: RegularFileProperty

    override fun asArguments(): Iterable<String> = listOf(
        "-Dsudachi.dictionary=${dictionaryFile.get().asFile.absolutePath}",
    )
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
    implementation(libs.kotlinx.coroutines.core)
    SudachiRustSupport.detectHostJvmPlatformOrNull()?.let { host ->
        runtimeOnly(project(":natives:$host"))
    }
}

val fetchDictTask = rootProject.tasks.named<FetchTestDictionaryTask>("fetchTestDictionary")

tasks.withType<JavaExec>().configureEach {
    dependsOn(fetchDictTask)
    val argProvider = objects.newInstance<SudachiDictionaryArgProvider>().apply {
        dictionaryFile.set(fetchDictTask.flatMap { it.outputFile })
    }
    jvmArgumentProviders.add(argProvider)
}

detekt {
    toolVersion = libs.versions.detekt.get()
    config.setFrom(files(rootProject.file("gradle/detekt.yml")))
    buildUponDefaultConfig = true
    autoCorrect = false
    source.setFrom(files("src/main/kotlin"))
}
