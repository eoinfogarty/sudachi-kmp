import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

abstract class StageDictionaryAssetTask : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val compressedDictionary: RegularFileProperty

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun stage() {
        val out = outputDir.get().asFile
        out.deleteRecursively()
        out.mkdirs()
        compressedDictionary.get().asFile.copyTo(out.resolve("system.dic.gz"), overwrite = true)
    }
}

val compressDictTask = rootProject.tasks.named("compressTestDictionary")

val stageDictionaryAsset = tasks.register<StageDictionaryAssetTask>("stageDictionaryAsset") {
    dependsOn(compressDictTask)
    compressedDictionary.fileProvider(
        compressDictTask.map { it.outputs.files.singleFile.resolve("system.dic.gz") },
    )
    outputDir.set(layout.buildDirectory.dir("generated/sudachi/assets"))
}

android {
    namespace = "ie.redstar.sudachi.playground"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "ie.redstar.sudachi.playground"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    androidResources {
        noCompress += "gz"
    }
}

androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(
            stageDictionaryAsset,
            StageDictionaryAssetTask::outputDir,
        )
    }
}

dependencies {
    implementation(project(":example:composeApp"))
    implementation(libs.androidx.activity.compose)
}
