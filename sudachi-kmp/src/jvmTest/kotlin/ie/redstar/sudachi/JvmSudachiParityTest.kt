package ie.redstar.sudachi

import java.io.File
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

class JvmSudachiParityTest {
    @Serializable
    private data class ReferenceCase(
        val text: String,
        val tokens: List<ReferenceToken>,
    )

    @Serializable
    private data class ReferenceToken(
        val surface: String,
        val dictionaryForm: String,
        val reading: String? = null,
        val normalizedForm: String? = null,
        val partOfSpeech: List<String>,
        val start: Int,
        val endExclusive: Int,
        val isOov: Boolean,
    )

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun corpus30CasesMatchReferenceViaFromPathAndFromBytes() = runBlocking {
        val dictPath = System.getProperty("sudachi.test.dictionary") ?: return@runBlocking
        val corpusPath = System.getProperty("sudachi.test.corpus") ?: return@runBlocking
        val reference = json.decodeFromString<List<ReferenceCase>>(File(corpusPath).readText())
        assertEquals(30, reference.size, "Expected 30 reference corpus cases")

        SudachiAnalyzer.fromPath(dictPath).use { pathAnalyzer ->
            pathAnalyzer.warmUp()
            assertEquals(emptyList(), pathAnalyzer.analyze(""))
            verifyReferenceCorpus(pathAnalyzer, reference)
        }

        val dictBytes = File(dictPath).readBytes()
        SudachiAnalyzer.fromBytes(dictBytes).use { bytesAnalyzer ->
            verifyReferenceCorpus(bytesAnalyzer, reference)
        }
    }

    @Test
    fun splitModesProduceValidDistinctSegmentations() = runBlocking {
        val dictPath = System.getProperty("sudachi.test.dictionary") ?: return@runBlocking
        SudachiAnalyzer.fromPath(dictPath).use { analyzer ->
            val text = "国家公務員"
            val modeA = analyzer.analyze(text, SplitMode.A).map { it.surface }
            val modeB = analyzer.analyze(text, SplitMode.B).map { it.surface }
            val modeC = analyzer.analyze(text, SplitMode.C).map { it.surface }
            assertEquals(listOf("国家", "公務", "員"), modeA)
            assertEquals(listOf("国家", "公務員"), modeB)
            assertEquals(listOf("国家公務員"), modeC)
        }
    }

    @Test
    fun concurrentAnalyzeAndCloseAreThreadSafe() = runBlocking {
        val dictPath = System.getProperty("sudachi.test.dictionary") ?: return@runBlocking
        val analyzer = SudachiAnalyzer.fromPath(dictPath)
        val completedBeforeClose = AtomicInteger(0)

        val jobs = (0 until 8).map { worker ->
            async(Dispatchers.Default) {
                repeat(40) { iter ->
                    try {
                        val tokens = analyzer.analyze("今日は学校に行きます。😊", SplitMode.B)
                        assertEquals("今日", tokens.first().surface)
                        assertEquals(11, tokens.last().start)
                        assertEquals(13, tokens.last().endExclusive)
                        completedBeforeClose.incrementAndGet()
                    } catch (_: SudachiUnavailableException) {
                        // Expected once close() executes concurrently.
                        return@async
                    }
                    if (worker == 0 && iter == 5) {
                        analyzer.close()
                    }
                }
            }
        }
        jobs.awaitAll()
        assertTrue(completedBeforeClose.get() > 0)

        // Calling close() again must be an idempotent no-op.
        analyzer.close()

        assertFailsWith<SudachiUnavailableException> { analyzer.warmUp() }
        assertFailsWith<SudachiUnavailableException> { analyzer.analyze("猫") }
    }

    @Test
    fun invalidDictionaryInputThrowsUnavailable() {
        assertFailsWith<SudachiUnavailableException> {
            SudachiAnalyzer.fromPath("/missing/nonexistent-system.dic")
        }
        assertFailsWith<SudachiUnavailableException> {
            SudachiAnalyzer.fromBytes(byteArrayOf(1, 2, 3, 4))
        }
    }

    private suspend fun verifyReferenceCorpus(
        analyzer: SudachiAnalyzer,
        reference: List<ReferenceCase>,
    ) {
        val digest = MessageDigest.getInstance("SHA-256")
        for (testCase in reference) {
            val actual = analyzer.analyze(testCase.text, SplitMode.B)
            assertEquals(
                testCase.tokens.size,
                actual.size,
                "Token count mismatch for '${testCase.text}'",
            )
            testCase.tokens.zip(actual).forEach { (expected, got) ->
                assertEquals(expected.surface, got.surface)
                assertEquals(expected.dictionaryForm, got.dictionaryForm)
                assertEquals(expected.reading, got.reading)
                assertEquals(expected.normalizedForm, got.normalizedForm)
                assertEquals(expected.partOfSpeech, got.partOfSpeech)
                assertEquals(expected.start, got.start)
                assertEquals(expected.endExclusive, got.endExclusive)
                assertEquals(expected.isOov, got.isOov)
                assertEquals(got.surface, testCase.text.substring(got.start, got.endExclusive))
            }
            val line = actual.joinToString("|") {
                "${it.surface}:${it.dictionaryForm}:${it.reading}:${it.start}..${it.endExclusive}:${it.isOov}"
            }
            digest.update(line.encodeToByteArray())
        }
        val actualDigest = digest.digest().joinToString("") { "%02x".format(it) }
        val expectedDigest = computeExpectedDigest(reference)
        assertEquals(expectedDigest, actualDigest)
    }

    private fun computeExpectedDigest(reference: List<ReferenceCase>): String {
        val digest = MessageDigest.getInstance("SHA-256")
        for (testCase in reference) {
            val line = testCase.tokens.joinToString("|") {
                "${it.surface}:${it.dictionaryForm}:${it.reading}:${it.start}..${it.endExclusive}:${it.isOov}"
            }
            digest.update(line.encodeToByteArray())
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
