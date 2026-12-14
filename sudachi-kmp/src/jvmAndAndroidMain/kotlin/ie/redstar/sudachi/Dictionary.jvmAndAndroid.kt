package ie.redstar.sudachi

import java.io.File
import java.io.IOException
import java.util.zip.GZIPInputStream

internal expect val dictionaryCacheDir: File

internal actual suspend fun openDictionary(): SudachiAnalyzer = openPrepared(create = ::loadPackagedDictionary)

private fun loadPackagedDictionary(): SudachiAnalyzer {
    val cached = File(dictionaryCacheDir, DictionaryManifest.FILE_NAME)
    if (cached.isFile && cached.length() == DictionaryManifest.RAW_BYTES) {
        return SudachiAnalyzer.fromPath(cached.absolutePath)
    }
    try {
        dictionaryCacheDir.mkdirs()
        val temp = File.createTempFile("sudachi-", ".dic", dictionaryCacheDir)
        try {
            extractResource(temp)
            // Publish only complete files, never write into a live memory mapping.
            if (temp.renameTo(cached) || cached.length() == DictionaryManifest.RAW_BYTES) {
                return SudachiAnalyzer.fromPath(cached.absolutePath)
            }
            return SudachiAnalyzer.fromPath(temp.absolutePath)
        } finally {
            if (!temp.delete() && temp.exists()) temp.deleteOnExit()
        }
    } catch (error: IOException) {
        throw SudachiException("Failed to extract system.dic.gz", error)
    }
}

private fun extractResource(target: File) {
    val resource = SudachiAnalyzer::class.java.getResourceAsStream("/system.dic.gz")
        ?: throw SudachiException("Missing system.dic.gz in application resources")
    resource.use { raw ->
        GZIPInputStream(raw).use { stream ->
            target.outputStream().use { stream.copyTo(it, bufferSize = 64 * 1024) }
        }
    }
    if (target.length() != DictionaryManifest.RAW_BYTES) {
        throw SudachiException("Expected SudachiDict core ${DictionaryManifest.VERSION} in system.dic.gz")
    }
}
