package ie.redstar.sudachi.gradle

import groovy.json.JsonSlurper
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault
import java.io.File
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.time.Duration
import java.util.zip.GZIPOutputStream
import java.util.zip.ZipFile

@DisableCachingByDefault(because = "The verified dictionary is cached locally across builds")
abstract class PrepareDictionary : DefaultTask() {
    @get:Input
    val manifest: String = requireNotNull(PrepareDictionary::class.java.getResource("dictionary-manifest.json"))
        .readText()

    @get:Internal
    val offline: Boolean = project.gradle.startParameter.isOffline

    @get:Internal
    val cacheDir: File = project.gradle.gradleUserHomeDir.resolve("caches/sudachi-kmp")

    @get:OutputFile
    abstract val outputFile: RegularFileProperty

    @TaskAction
    fun prepare() {
        val dictionary = (JsonSlurper().parseText(manifest) as Map<*, *>)["dictionary"] as Map<*, *>
        // Avoid duplicate downloads when multiple target tasks start in parallel.
        val raw = synchronized(PrepareDictionary::class.java) { cachedDictionary(dictionary) }
        val output = outputFile.get().asFile
        if (output.name.endsWith(".gz")) {
            GZIPOutputStream(output.outputStream().buffered()).use { gzip ->
                raw.inputStream().use { it.copyTo(gzip) }
            }
        } else {
            raw.copyTo(output, overwrite = true)
        }
    }

    private fun cachedDictionary(dict: Map<*, *>): File {
        val url = dict["url"].toString()
        val expectedWheelSha = dict["sha256"].toString()
        val expectedWheelBytes = (dict["compressedBytes"] as Number).toLong()
        val expectedRawSha = dict["rawSha256"].toString()
        val expectedRawBytes = (dict["rawBytes"] as Number).toLong()

        val target = cacheDir.resolve("$expectedRawSha/system.dic")
        if (verifyFile(target, expectedRawSha, expectedRawBytes)) return target
        if (offline) {
            throw GradleException(
                "SudachiDict core ${dict["version"]} is missing or corrupt. Run once without --offline.",
            )
        }

        // Separate builds can populate the same cache concurrently. Only expose verified files.
        target.parentFile.mkdirs()
        val wheelTemp = File.createTempFile("sudachi-", ".whl", target.parentFile)
        val dictTemp = File.createTempFile("system-", ".partial", target.parentFile)
        try {
            logger.lifecycle("Downloading SudachiDict core ${dict["version"]}")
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
            Files.move(
                dictTemp.toPath(), target.toPath(),
                StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING,
            )
            return target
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
