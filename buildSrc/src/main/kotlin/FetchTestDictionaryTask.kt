import groovy.json.JsonSlurper
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import java.io.File
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.time.Duration
import java.util.zip.ZipFile

abstract class FetchTestDictionaryTask : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val manifestFile: RegularFileProperty

    @get:OutputFile
    abstract val outputFile: RegularFileProperty

    @TaskAction
    fun fetch() {
        @Suppress("UNCHECKED_CAST")
        val manifest = JsonSlurper().parse(manifestFile.get().asFile) as Map<String, Any>
        @Suppress("UNCHECKED_CAST")
        val dict = manifest["dictionary"] as Map<String, Any>
        val url = dict["url"].toString()
        val expectedWheelSha = dict["sha256"].toString()
        val expectedWheelBytes = (dict["compressedBytes"] as Number).toLong()
        val expectedRawSha = dict["rawSha256"].toString()
        val expectedRawBytes = (dict["rawBytes"] as Number).toLong()

        val target = outputFile.get().asFile
        if (verifyFile(target, expectedRawSha, expectedRawBytes)) {
            logger.lifecycle("Sudachi test dictionary already verified: {}", target.absolutePath)
            return
        }

        target.parentFile.mkdirs()
        val wheelTemp = File(target.parentFile, ".sudachi-dict.whl.partial")
        val dictTemp = File(target.parentFile, "${target.name}.partial")
        try {
            download(url, wheelTemp)
            if (!verifyFile(wheelTemp, expectedWheelSha, expectedWheelBytes)) {
                throw GradleException("Downloaded dictionary wheel failed SHA-256 or size verification")
            }
            ZipFile(wheelTemp).use { zip ->
                val entry = zip.getEntry("sudachidict_core/resources/system.dic")
                    ?: throw GradleException("Dictionary wheel did not contain sudachidict_core/resources/system.dic")
                zip.getInputStream(entry).use { input ->
                    dictTemp.outputStream().use { output -> input.copyTo(output) }
                }
            }
            if (!verifyFile(dictTemp, expectedRawSha, expectedRawBytes)) {
                throw GradleException("Extracted system.dic failed SHA-256 or size verification")
            }
            Files.move(dictTemp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
            logger.lifecycle("Sudachi test dictionary extracted and verified: {}", target.absolutePath)
        } finally {
            wheelTemp.delete()
            dictTemp.delete()
        }
    }

    private fun download(url: String, destination: File) {
        val client = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(Duration.ofSeconds(15))
            .build()
        val request = HttpRequest.newBuilder(URI.create(url))
            .GET()
            .build()
        val response = client.send(request, HttpResponse.BodyHandlers.ofFile(destination.toPath()))
        if (response.statusCode() !in 200..299) {
            throw GradleException("Failed to download dictionary ($url): HTTP ${response.statusCode()}")
        }
    }

    private fun verifyFile(file: File, expectedSha: String, expectedSize: Long): Boolean {
        if (!file.isFile || file.length() != expectedSize) {
            return false
        }
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                digest.update(buf, 0, read)
            }
        }
        val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
        return actualSha.equals(expectedSha, ignoreCase = true)
    }
}
