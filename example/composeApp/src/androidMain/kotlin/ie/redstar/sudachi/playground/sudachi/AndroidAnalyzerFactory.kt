package ie.redstar.sudachi.playground.sudachi

import android.content.Context
import ie.redstar.sudachi.SudachiAnalyzer
import ie.redstar.sudachi.SudachiException
import ie.redstar.sudachi.fromPath
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.zip.GZIPInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val COPY_BUFFER_BYTES = 64 * 1024
private const val COMPRESSED_ASSET_NAME = "system.dic.gz"

fun createAndroidAnalyzerFactory(context: Context): AnalyzerFactory {
    val appContext = context.applicationContext ?: context
    return AnalyzerFactory {
        withContext(Dispatchers.IO) {
            val target = File(appContext.filesDir, DictionaryManifest.ANDROID_FILE_NAME)
            if (!target.isFile || target.length() != DictionaryManifest.RAW_BYTES) {
                extractDictionaryAsset(appContext, target)
            }
            SudachiAnalyzer.fromPath(target.absolutePath)
        }
    }
}

private fun extractDictionaryAsset(context: Context, target: File) {
    target.parentFile?.mkdirs()
    val temp = File(context.filesDir, "${DictionaryManifest.ANDROID_FILE_NAME}.tmp")
    temp.delete()

    try {
        openDictionaryAssetStream(context).use { input ->
            temp.outputStream().use { output ->
                input.copyTo(output, bufferSize = COPY_BUFFER_BYTES)
            }
        }
    } catch (error: IOException) {
        temp.delete()
        throw SudachiException("Failed to extract Sudachi dictionary from Android assets", error)
    }

    val actualBytes = temp.length()
    if (actualBytes != DictionaryManifest.RAW_BYTES) {
        temp.delete()
        throw SudachiException(
            "Extracted dictionary size mismatch: expected ${DictionaryManifest.RAW_BYTES} bytes, got $actualBytes",
        )
    }

    moveTempFile(temp, target)
}

private fun openDictionaryAssetStream(context: Context): InputStream {
    val rawStream = context.assets.open(COMPRESSED_ASSET_NAME)
    return try {
        GZIPInputStream(rawStream)
    } catch (error: IOException) {
        rawStream.close()
        throw error
    }
}

private fun moveTempFile(temp: File, target: File) {
    if (temp.renameTo(target)) {
        return
    }
    if (target.exists() && !target.delete()) {
        temp.delete()
        throw SudachiException("Failed to remove stale dictionary file at ${target.absolutePath}")
    }
    if (!temp.renameTo(target)) {
        temp.delete()
        throw SudachiException("Failed to move extracted dictionary to ${target.absolutePath}")
    }
}
