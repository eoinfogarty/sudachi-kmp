import groovy.json.JsonSlurper
import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction

abstract class GenerateDictionaryManifestTask : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val manifestFile: RegularFileProperty

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun generate() {
        @Suppress("UNCHECKED_CAST")
        val manifest = JsonSlurper().parse(manifestFile.get().asFile) as Map<String, Any>
        @Suppress("UNCHECKED_CAST")
        val dict = manifest["dictionary"] as Map<String, Any>
        val version = dict["version"].toString()
        val rawBytes = (dict["rawBytes"] as Number).toLong()
        val rawSha256 = dict["rawSha256"].toString()
        val compressedBytes = (dict["compressedBytes"] as Number).toLong()

        val outRoot = outputDir.get().asFile
        outRoot.deleteRecursively()
        val targetFile = outRoot.resolve("ie/redstar/sudachi/playground/DictionaryManifest.kt")
        targetFile.parentFile.mkdirs()
        targetFile.writeText(
            """
            |package ie.redstar.sudachi.playground
            |
            |object DictionaryManifest {
            |    const val VERSION: String = "$version"
            |    const val RAW_BYTES: Long = ${rawBytes}L
            |    const val RAW_SHA256: String = "$rawSha256"
            |    const val COMPRESSED_BYTES: Long = ${compressedBytes}L
            |    const val OPFS_CACHE_NAME: String = "sudachi-system-core-${'$'}VERSION.dic"
            |    const val ANDROID_FILE_NAME: String = "sudachi-system-core-${'$'}VERSION.dic"
            |}
            |
            """.trimMargin(),
        )
    }
}
