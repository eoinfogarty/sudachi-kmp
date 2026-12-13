package ie.redstar.sudachi.playground.sudachi

import ie.redstar.sudachi.SudachiAnalyzer
import ie.redstar.sudachi.SudachiException
import ie.redstar.sudachi.fromPath
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

fun createDesktopAnalyzerFactory(): AnalyzerFactory = AnalyzerFactory {
    withContext(Dispatchers.IO) {
        val path = System.getProperty("sudachi.dictionary")?.takeIf { it.isNotBlank() }
            ?: System.getenv("SUDACHI_DICTIONARY")?.takeIf { it.isNotBlank() }
            ?: throw SudachiException(
                "Missing Sudachi dictionary path. Set -Dsudachi.dictionary=<path> " +
                    "or the SUDACHI_DICTIONARY environment variable.",
            )
        val dictionaryFile = File(path)
        if (!dictionaryFile.isFile) {
            throw SudachiException(
                "Sudachi dictionary file does not exist at '${dictionaryFile.absolutePath}'. " +
                    "Verify -Dsudachi.dictionary or SUDACHI_DICTIONARY.",
            )
        }
        SudachiAnalyzer.fromPath(dictionaryFile.absolutePath)
    }
}
