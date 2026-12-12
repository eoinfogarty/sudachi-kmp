@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package ie.redstar.sudachi

import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.set
import kotlinx.cinterop.toKString
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import platform.posix.fclose
import platform.posix.fopen
import platform.posix.fread
import platform.posix.fseek
import platform.posix.ftell
import platform.posix.getenv
import platform.posix.SEEK_END
import platform.posix.SEEK_SET
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class IosSudachiIntegrationTest {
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
    fun corpus30CasesMatchReferenceOnIosSimulator() = runBlocking<Unit> {
        val root = requireNotNull(getenv("SUDACHI_TEST_ROOT")?.toKString()) {
            "SUDACHI_TEST_ROOT must be set for iOS Simulator integration tests"
        }
        val dictPath = "$root/build/test-dictionary/system.dic"
        val corpusText = requireNotNull(readUtf8File("$root/test-fixtures/sudachi-corpus-reference.json")) {
            "Could not read reference corpus under $root/test-fixtures/sudachi-corpus-reference.json"
        }
        val reference = json.decodeFromString<List<ReferenceCase>>(corpusText)
        assertEquals(30, reference.size)

        val pathAnalyzer = SudachiAnalyzer.fromPath(dictPath)
        try {
            pathAnalyzer.warmUp()
            assertTrue(pathAnalyzer.analyze("").isEmpty())
            for (testCase in reference) {
                val actual = pathAnalyzer.analyze(testCase.text, SplitMode.B)
                assertEquals(testCase.tokens.size, actual.size, testCase.text)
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
            }

            val modeA = pathAnalyzer.analyze("国家公務員", SplitMode.A).map { it.surface }
            val modeB = pathAnalyzer.analyze("国家公務員", SplitMode.B).map { it.surface }
            val modeC = pathAnalyzer.analyze("国家公務員", SplitMode.C).map { it.surface }
            assertEquals(listOf("国家", "公務", "員"), modeA)
            assertEquals(listOf("国家", "公務員"), modeB)
            assertEquals(listOf("国家公務員"), modeC)
        } finally {
            pathAnalyzer.close()
        }

        // Calling close() twice must remain idempotent and post-close calls must fail cleanly.
        pathAnalyzer.close()
        assertFailsWith<SudachiUnavailableException> { pathAnalyzer.warmUp() }
        assertFailsWith<SudachiUnavailableException> { pathAnalyzer.analyze("猫") }
    }

    @Test
    fun missingDictionaryReportsUnavailable() {
        assertFailsWith<SudachiUnavailableException> {
            SudachiAnalyzer.fromPath("/missing/sudachi-system.dic")
        }
    }

    private fun readUtf8File(path: String): String? {
        val file = fopen(path, "rb") ?: return null
        try {
            if (fseek(file, 0, SEEK_END) != 0) return null
            val size = ftell(file).toInt()
            if (size <= 0 || fseek(file, 0, SEEK_SET) != 0) return null
            return memScoped {
                val buffer = allocArray<ByteVar>(size + 1)
                val read = fread(buffer, 1.toULong(), size.toULong(), file).toInt()
                buffer[read] = 0
                buffer.toKString()
            }
        } finally {
            fclose(file)
        }
    }
}
