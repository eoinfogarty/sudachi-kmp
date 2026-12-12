package ie.redstar.sudachi

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.test.runTest

class WasmSudachiApiTest {
    @Test
    fun webConfigRejectsNonPositiveExpectedBytes() {
        assertFailsWith<IllegalArgumentException> {
            SudachiWebConfig(expectedDictionaryBytes = 0L)
        }
        assertFailsWith<IllegalArgumentException> {
            SudachiWebConfig(expectedDictionaryBytes = -10L)
        }
        val defaults = SudachiWebConfig()
        assertEquals(60_000L, defaults.idleTimeoutMs)
        assertEquals(120_000L, defaults.requestTimeoutMs)
    }

    @Test
    fun closedLazyWebAnalyzerRejectsSubsequentOperations() = runTest {
        val urlAnalyzer = SudachiAnalyzer.fromUrl("./nonexistent.dic.gz")
        urlAnalyzer.close()
        urlAnalyzer.close()
        assertFailsWith<SudachiUnavailableException> { urlAnalyzer.warmUp() }
        assertFailsWith<SudachiUnavailableException> { urlAnalyzer.analyze("猫") }

        val bytesAnalyzer = SudachiAnalyzer.fromBytes(byteArrayOf(1, 2, 3))
        bytesAnalyzer.close()
        assertFailsWith<SudachiUnavailableException> { bytesAnalyzer.warmUp() }
        assertFailsWith<SudachiUnavailableException> { bytesAnalyzer.analyze("猫") }
    }
}
