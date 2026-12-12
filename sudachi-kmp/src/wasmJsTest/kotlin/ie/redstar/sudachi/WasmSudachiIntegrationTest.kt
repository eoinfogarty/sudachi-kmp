@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package ie.redstar.sudachi

import kotlin.js.JsString
import kotlin.js.Promise
import kotlin.test.Test
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.await
import kotlinx.coroutines.test.runTest

class WasmSudachiIntegrationTest {
    @Test
    fun workerAnalyzesGzippedDictionary() = runTest(timeout = 2.minutes) {
        val reference = decodeReferenceCorpus(fetchCorpus().await().toString())
        val analyzer = SudachiAnalyzer.fromUrl("/base/kotlin/system.dic.gz")
        assertAnalyzerContract(analyzer, reference)
    }
}

@JsFun("""() => fetch("/base/kotlin/sudachi-corpus-reference.json").then(response => response.text())""")
private external fun fetchCorpus(): Promise<JsString>
