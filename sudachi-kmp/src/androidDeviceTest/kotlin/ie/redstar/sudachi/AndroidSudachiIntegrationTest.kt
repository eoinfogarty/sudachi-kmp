package ie.redstar.sudachi

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.runBlocking

class AndroidSudachiIntegrationTest {
    @Test
    fun loadsJniAndAnalyzesRealDictionary() = runBlocking<Unit> {
        val corpus = resource("sudachi-corpus-reference.json").bufferedReader().use { it.readText() }
        val reference = decodeReferenceCorpus(corpus)
        val cache = File(dictionaryCacheDir, DictionaryManifest.FILE_NAME)
        try {
            assertAnalyzerContract(SudachiAnalyzer.open(), reference)
            assertEquals(DictionaryManifest.RAW_BYTES, cache.length())
            val modified = cache.lastModified()
            SudachiAnalyzer.open().use {
                assertSplitModes(it)
            }
            assertEquals(modified, cache.lastModified())
        } finally {
            cache.delete()
        }
        assertFailsWith<SudachiException> { SudachiAnalyzer.fromPath(cache.absolutePath) }
    }

    private fun resource(name: String) = requireNotNull(javaClass.getResourceAsStream("/$name")) {
        "Missing Android test resource $name"
    }
}
