@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package ie.redstar.sudachi.internal

import ie.redstar.sudachi.Morpheme
import ie.redstar.sudachi.SplitMode
import ie.redstar.sudachi.SudachiAnalyzer
import ie.redstar.sudachi.SudachiUnavailableException
import ie.redstar.sudachi.SudachiWebConfig
import kotlin.coroutines.cancellation.CancellationException
import kotlin.js.JsAny
import kotlin.js.JsArray
import kotlin.js.JsNumber
import kotlin.js.JsString
import kotlin.js.Promise
import kotlin.js.toJsArray
import kotlin.js.toJsNumber
import kotlinx.coroutines.await

internal class WasmSudachiAnalyzer(
    private val dictionaryUrl: String?,
    private var dictionaryBytes: ByteArray?,
    private val config: SudachiWebConfig,
) : SudachiAnalyzer {
    private var closed = false
    private var client: SudachiJsClient? = null
    private var clientPromise: Promise<SudachiJsClient>? = null

    override suspend fun warmUp() {
        runClientCall("warmUp") { activeClient ->
            activeClient.warmUp().await<JsAny?>()
        }
    }

    override suspend fun analyze(text: String, mode: SplitMode): List<Morpheme> {
        ensureNotClosed()
        if (text.isEmpty()) {
            return emptyList()
        }
        val payload = runClientCall("analysis") { activeClient ->
            activeClient.analyzeJson(text, mode.name).await<JsString>().toString()
        }
        return decodeMorphemes(payload)
    }

    @Suppress("TooGenericExceptionCaught")
    private suspend inline fun <T> runClientCall(
        operation: String,
        block: (SudachiJsClient) -> T,
    ): T {
        ensureNotClosed()
        return try {
            val activeClient = getOrCreateClient()
            val result = block(activeClient)
            ensureNotClosed()
            result
        } catch (error: Exception) {
            if (error is CancellationException || error is SudachiUnavailableException) {
                throw error
            }
            throw SudachiUnavailableException("Sudachi WASM $operation failed", error)
        }
    }

    override fun close() {
        if (closed) {
            return
        }
        closed = true
        dictionaryBytes = null
        client?.close()
        client = null
        clientPromise = null
    }

    private fun ensureNotClosed() {
        if (closed) {
            throw SudachiUnavailableException("SudachiAnalyzer is closed")
        }
    }

    private suspend fun getOrCreateClient(): SudachiJsClient {
        client?.let { return it }
        val promise = clientPromise ?: createClientPromise().also { clientPromise = it }
        val resolved = promise.await<SudachiJsClient>()
        if (closed) {
            resolved.close()
            throw SudachiUnavailableException("SudachiAnalyzer is closed")
        }
        client = resolved
        return resolved
    }

    private fun createClientPromise(): Promise<SudachiJsClient> {
        val bytes = dictionaryBytes?.toJsUint8Array()
        val expectedBytes = config.expectedDictionaryBytes?.toDouble() ?: -1.0
        return createJsSudachiClient(
            dictionaryUrl = dictionaryUrl,
            dictionaryBytes = bytes,
            expectedDictionaryBytes = expectedBytes,
            opfsCacheName = config.opfsCacheName,
            idleTimeoutMs = config.idleTimeoutMs.toDouble(),
            requestTimeoutMs = config.requestTimeoutMs.toDouble(),
        )
    }
}

private fun ByteArray.toJsUint8Array(): JsAny {
    val target = allocUint8Array(size)
    val chunkSize = 65_536
    var offset = 0
    while (offset < size) {
        val len = minOf(chunkSize, size - offset)
        val chunk = Array(len) { index -> this[offset + index].toInt().and(0xff).toJsNumber() }.toJsArray()
        writeUint8Chunk(target, chunk, offset)
        offset += len
    }
    return target
}

private external interface SudachiJsClient : JsAny {
    fun warmUp(): Promise<JsAny?>
    fun analyzeJson(text: String, mode: String): Promise<JsString>
    fun close()
}

@JsFun("(size) => new Uint8Array(size)")
private external fun allocUint8Array(size: Int): JsAny

@JsFun("(target, chunk, offset) => { target.set(chunk, offset); }")
private external fun writeUint8Chunk(target: JsAny, chunk: JsArray<JsNumber>, offset: Int)

@JsFun(
    """
    (dictionaryUrl, dictionaryBytes, expectedDictionaryBytes, opfsCacheName, idleTimeoutMs, requestTimeoutMs) => {
      return import("./ie/redstar/sudachi/bridge.mjs").then((m) =>
        m.createSudachiClient({
          dictionaryUrl: dictionaryUrl,
          dictionaryBytes: dictionaryBytes,
          expectedDictionaryBytes: expectedDictionaryBytes > 0 ? expectedDictionaryBytes : null,
          opfsCacheName: opfsCacheName,
          idleTimeoutMs: idleTimeoutMs,
          requestTimeoutMs: requestTimeoutMs,
        })
      );
    }
    """,
)
private external fun createJsSudachiClient(
    dictionaryUrl: String?,
    dictionaryBytes: JsAny?,
    expectedDictionaryBytes: Double,
    opfsCacheName: String?,
    idleTimeoutMs: Double,
    requestTimeoutMs: Double,
): Promise<SudachiJsClient>
