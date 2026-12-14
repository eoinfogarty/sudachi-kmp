package ie.redstar.sudachi.gradle

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.tasks.AbstractCopyTask
import java.io.File

class SudachiPlugin : Plugin<Project> {
    override fun apply(project: Project) = with(project) {
        val compressed = tasks.register("prepareSudachiDictionary", PrepareDictionary::class.java) {
            it.outputFile.set(layout.buildDirectory.file("generated/sudachi/system.dic.gz"))
        }
        // Both Gradle and AGP expose resource processing as copy tasks. Avoid a dependency on AGP.
        val mainResources = setOf(
            "processResources", "jvmProcessResources", "desktopProcessResources", "wasmJsProcessResources",
        )
        tasks.withType(AbstractCopyTask::class.java).configureEach { task ->
            val android = task.name.startsWith("process") && task.name.endsWith("JavaRes") && "Test" !in task.name
            if (task.name in mainResources || android) task.from(compressed)
        }

        val bundle = providers.environmentVariable("TARGET_BUILD_DIR")
            .zip(providers.environmentVariable("UNLOCALIZED_RESOURCES_FOLDER_PATH")) { dir, resources ->
                File(dir, resources).resolve("system.dic")
            }
        if (bundle.isPresent) {
            val unpacked = tasks.register("bundleSudachiDictionary", PrepareDictionary::class.java) {
                it.outputFile.fileProvider(bundle)
            }
            tasks.matching { it.name == "embedAndSignAppleFrameworkForXcode" }.configureEach {
                it.dependsOn(unpacked)
            }
        }
    }
}
