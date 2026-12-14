package ie.redstar.sudachi

import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking

class JvmSudachiParityTest {
    @Test
    fun corpus30CasesMatchReferenceViaFromPathAndFromBytes() = runBlocking<Unit> {
        val dictFile = requireTestFile("sudachi.test.dictionary")
        val corpusFile = requireNotNull(javaClass.getResource("/sudachi-corpus-reference.json"))
        val reference = decodeReferenceCorpus(corpusFile.readText())

        assertAnalyzerContract(SudachiAnalyzer.fromPath(dictFile.absolutePath), reference)

        val dictBytes = dictFile.readBytes()
        SudachiAnalyzer.fromBytes(dictBytes).use { bytesAnalyzer ->
            assertReferenceCorpus(bytesAnalyzer, reference)
        }
    }

    @Test
    fun opensPackagedDictionaryWithoutPlatformSetup() = runBlocking<Unit> {
        SudachiAnalyzer.open().use { assertSplitModes(it) }
    }

    @Test
    fun oversizedInputThrowsSudachiExceptionAndAnalyzerRemainsUsable() = runBlocking<Unit> {
        val dictFile = requireTestFile("sudachi.test.dictionary")
        SudachiAnalyzer.fromPath(dictFile.absolutePath).use { analyzer ->
            assertFailsWith<SudachiException> {
                analyzer.analyze("猫".repeat(60_000))
            }
            val next = analyzer.analyze("猫")
            assertEquals("猫", next.single().surface)
        }
    }

    @Test
    fun concurrentAnalyzeAndCloseAreThreadSafe() = runBlocking<Unit> {
        val dictFile = requireTestFile("sudachi.test.dictionary")
        val analyzer = SudachiAnalyzer.fromPath(dictFile.absolutePath)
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
                    } catch (_: SudachiException) {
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

        assertFailsWith<SudachiException> { analyzer.analyze("猫") }
    }

    @Test
    fun invalidDictionaryInputThrowsUnavailable() {
        assertFailsWith<SudachiException> {
            SudachiAnalyzer.fromPath("/missing/nonexistent-system.dic")
        }
        assertFailsWith<SudachiException> {
            SudachiAnalyzer.fromBytes(byteArrayOf(1, 2, 3, 4))
        }
    }

    private fun requireTestFile(property: String): File {
        val path = requireNotNull(System.getProperty(property)?.takeIf { it.isNotBlank() }) {
            "Missing required test system property '$property'"
        }
        val file = File(path)
        require(file.isFile) { "Test fixture file for '$property' does not exist: ${file.absolutePath}" }
        return file
    }
}
