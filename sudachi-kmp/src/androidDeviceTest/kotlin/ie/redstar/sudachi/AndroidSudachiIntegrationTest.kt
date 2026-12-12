package ie.redstar.sudachi

import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.zip.GZIPInputStream
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlinx.coroutines.runBlocking

class AndroidSudachiIntegrationTest {
    @Test
    fun loadsJniAndAnalyzesRealDictionary() = runBlocking<Unit> {
        val cache = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        val dictionary = File.createTempFile("sudachi", ".dic", cache)
        try {
            GZIPInputStream(resource("system.dic.gz")).use { input ->
                dictionary.outputStream().use { input.copyTo(it) }
            }
            val corpus = resource("sudachi-corpus-reference.json").bufferedReader().use { it.readText() }
            val reference = decodeReferenceCorpus(corpus)
            assertAnalyzerContract(SudachiAnalyzer.fromPath(dictionary.absolutePath), reference)
        } finally {
            dictionary.delete()
        }
        assertFailsWith<SudachiException> { SudachiAnalyzer.fromPath(dictionary.absolutePath) }
    }

    private fun resource(name: String) = requireNotNull(javaClass.getResourceAsStream("/$name")) {
        "Missing Android test resource $name"
    }
}
