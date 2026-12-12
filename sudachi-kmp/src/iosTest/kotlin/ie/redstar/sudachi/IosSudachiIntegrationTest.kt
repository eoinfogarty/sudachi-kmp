@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)

package ie.redstar.sudachi

import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlinx.cinterop.toKString
import kotlinx.coroutines.runBlocking
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.posix.getenv

class IosSudachiIntegrationTest {
    @Test
    fun corpus30CasesMatchReferenceOnIosSimulator() = runBlocking<Unit> {
        val dictPath = testPath("SUDACHI_TEST_DICTIONARY")
        val corpusPath = testPath("SUDACHI_TEST_CORPUS")
        val corpus = requireNotNull(
            NSString.create(contentsOfFile = corpusPath, encoding = NSUTF8StringEncoding, error = null),
        ) { "Could not read reference corpus at $corpusPath" }
        val reference = decodeReferenceCorpus(corpus.toString())

        assertAnalyzerContract(SudachiAnalyzer.fromPath(dictPath), reference)
    }

    @Test
    fun missingDictionaryReportsUnavailable() {
        assertFailsWith<SudachiException> {
            SudachiAnalyzer.fromPath("/missing/sudachi-system.dic")
        }
    }

    private fun testPath(key: String): String = requireNotNull(getenv(key)?.toKString()) {
        "$key must be set for iOS Simulator integration tests"
    }
}
