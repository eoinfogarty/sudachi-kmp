@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package ie.redstar.sudachi.internal

import ie.redstar.sudachi.Morpheme
import ie.redstar.sudachi.SplitMode
import ie.redstar.sudachi.SudachiAnalyzer
import ie.redstar.sudachi.SudachiException
import ie.redstar.sudachi.SudachiWebConfig
import kotlin.coroutines.cancellation.CancellationException
import kotlin.js.JsAny
import kotlinx.coroutines.CompletableDeferred

internal interface SudachiWorkerHandle {
    fun setCallbacks(
        onMessage: (id: Int, json: String?, error: String?) -> Unit,
        onError: (String) -> Unit,
    )

    fun postInit(
        id: Int,
        dictionaryUrl: String,
        expectedDictionaryBytes: Long?,
        opfsCacheName: String?,
    )

    fun postAnalyze(
        id: Int,
        text: String,
        mode: String,
    )

    fun terminate()
}

internal fun interface TimerScheduler {
    fun schedule(delayMs: Long, action: () -> Unit): () -> Unit
}

internal class WasmSudachiAnalyzer(
    private val dictionaryUrl: String,
    private val config: SudachiWebConfig,
    private val workerFactory: () -> SudachiWorkerHandle = { BrowserSudachiWorkerHandle() },
    private val timerScheduler: TimerScheduler = JsTimerScheduler,
) : SudachiAnalyzer {
    private data class PendingRequest(
        val deferred: CompletableDeferred<String?>,
        val cancelTimeout: () -> Unit,
    )

    private var worker: SudachiWorkerHandle? = null
    private var generation = 0
    private var nextMessageId = 1
    private var inFlightCount = 0
    private var cancelIdleTimer: (() -> Unit)? = null
    private var initDeferred: CompletableDeferred<Unit>? = null
    private var closed = false
    private val pending = mutableMapOf<Int, PendingRequest>()

    internal val isWorkerActive: Boolean
        get() = worker != null

    internal val isClosed: Boolean
        get() = closed

    override suspend fun warmUp() {
        runOperation {
            ensureInitialized()
        }
    }

    override suspend fun analyze(text: String, mode: SplitMode): List<Morpheme> {
        ensureNotClosed()
        if (text.isEmpty()) {
            return emptyList()
        }
        val payload = runOperation {
            ensureInitialized()
            val response = sendRequest { id, handle ->
                handle.postAnalyze(id, text, mode.name)
            }
            response ?: throw SudachiException("Sudachi Web Worker returned empty analysis payload")
        }
        return decodeMorphemes(payload)
    }

    override fun close() {
        if (closed) {
            return
        }
        closed = true
        resetWorker(SudachiException("SudachiAnalyzer is closed"))
    }

    @Suppress("TooGenericExceptionCaught")
    private suspend inline fun <T> runOperation(block: () -> T): T {
        ensureNotClosed()
        cancelIdleTimer?.invoke()
        cancelIdleTimer = null
        val opGeneration = generation
        inFlightCount += 1
        return try {
            val result = block()
            ensureNotClosed()
            result
        } catch (error: Exception) {
            if (error is CancellationException || error is SudachiException) {
                throw error
            }
            throw SudachiException("Sudachi WASM operation failed", error)
        } finally {
            if (opGeneration == generation && inFlightCount > 0) {
                inFlightCount -= 1
            }
            scheduleIdleTermination()
        }
    }

    @Suppress("TooGenericExceptionCaught")
    private suspend fun ensureInitialized() {
        val current = initDeferred
        if (current != null) {
            current.await()
            return
        }
        val opGeneration = generation
        val created = CompletableDeferred<Unit>()
        initDeferred = created
        try {
            sendRequest { id, handle ->
                handle.postInit(
                    id = id,
                    dictionaryUrl = dictionaryUrl,
                    expectedDictionaryBytes = config.expectedDictionaryBytes,
                    opfsCacheName = config.opfsCacheName,
                )
            }
            created.complete(Unit)
        } catch (error: Throwable) {
            if (opGeneration == generation) {
                initDeferred = null
            }
            created.completeExceptionally(error)
            throw error
        }
    }

    @Suppress("TooGenericExceptionCaught")
    private suspend fun sendRequest(dispatch: (Int, SudachiWorkerHandle) -> Unit): String? {
        ensureNotClosed()
        val activeWorker = ensureWorker()
        val id = nextMessageId++
        val deferred = CompletableDeferred<String?>()
        val cancelTimeout = if (config.requestTimeoutMs > 0L) {
            timerScheduler.schedule(config.requestTimeoutMs) {
                if (pending.containsKey(id)) {
                    resetWorker(
                        SudachiException("Sudachi worker request timed out after ${config.requestTimeoutMs}ms"),
                    )
                }
            }
        } else {
            {}
        }
        pending[id] = PendingRequest(deferred, cancelTimeout)
        try {
            dispatch(id, activeWorker)
        } catch (error: Throwable) {
            pending.remove(id)?.cancelTimeout?.invoke()
            throw error
        }
        return deferred.await()
    }

    private fun ensureWorker(): SudachiWorkerHandle {
        worker?.let { return it }
        val created = workerFactory()
        created.setCallbacks(
            onMessage = { id, json, error ->
                val entry = pending.remove(id) ?: return@setCallbacks
                entry.cancelTimeout()
                if (error != null) {
                    entry.deferred.completeExceptionally(SudachiException(error))
                } else {
                    entry.deferred.complete(json)
                }
            },
            onError = { message ->
                resetWorker(SudachiException(message))
            },
        )
        worker = created
        return created
    }

    private fun scheduleIdleTermination() {
        cancelIdleTimer?.invoke()
        cancelIdleTimer = null
        if (closed || worker == null) {
            return
        }
        if (inFlightCount != 0 || config.idleTimeoutMs <= 0L) {
            return
        }
        cancelIdleTimer = timerScheduler.schedule(config.idleTimeoutMs) {
            cancelIdleTimer = null
            resetWorker(SudachiException("Sudachi worker terminated due to idle timeout"))
        }
    }

    private fun resetWorker(reason: SudachiException) {
        cancelIdleTimer?.invoke()
        cancelIdleTimer = null
        generation += 1
        inFlightCount = 0
        initDeferred = null

        val active = worker
        worker = null
        active?.terminate()

        val entries = pending.values.toList()
        pending.clear()
        for (entry in entries) {
            entry.cancelTimeout()
            entry.deferred.completeExceptionally(reason)
        }
    }

    private fun ensureNotClosed() {
        if (closed) {
            throw SudachiException("SudachiAnalyzer is closed")
        }
    }
}

private class BrowserSudachiWorkerHandle : SudachiWorkerHandle {
    private val jsWorker: JsAny = createBrowserWorker()

    override fun setCallbacks(
        onMessage: (id: Int, json: String?, error: String?) -> Unit,
        onError: (String) -> Unit,
    ) {
        installWorkerCallbacks(jsWorker, onMessage, onError)
    }

    override fun postInit(
        id: Int,
        dictionaryUrl: String,
        expectedDictionaryBytes: Long?,
        opfsCacheName: String?,
    ) {
        postWorkerInit(
            worker = jsWorker,
            id = id,
            dictionaryUrl = dictionaryUrl,
            expectedDictionaryBytes = expectedDictionaryBytes?.toDouble() ?: -1.0,
            opfsCacheName = opfsCacheName,
        )
    }

    override fun postAnalyze(id: Int, text: String, mode: String) {
        postWorkerAnalyze(jsWorker, id, text, mode)
    }

    override fun terminate() {
        terminateJsWorker(jsWorker)
    }
}

private object JsTimerScheduler : TimerScheduler {
    override fun schedule(delayMs: Long, action: () -> Unit): () -> Unit {
        val timerId = jsSetTimeout(action, delayMs.toDouble())
        return { jsClearTimeout(timerId) }
    }
}

@JsFun(
    """
    () => new Worker(new URL("./ie/redstar/sudachi/worker.mjs", import.meta.url), { type: "module" })
    """,
)
private external fun createBrowserWorker(): JsAny

@JsFun(
    """
    (worker, onMessage, onError) => {
      worker.onmessage = (event) => {
        const data = event?.data ?? {};
        const id = typeof data.id === "number" ? data.id : -1;
        const json = data.json !== undefined && data.json !== null ? String(data.json) : null;
        const err = data.error ? String(data.error) : null;
        onMessage(id, json, err);
      };
      worker.onerror = (event) => {
        const msg = event?.message || event?.error?.message || "Sudachi worker error";
        onError(String(msg));
      };
      worker.onmessageerror = () => {
        onError("Sudachi worker message deserialization error");
      };
    }
    """,
)
private external fun installWorkerCallbacks(
    worker: JsAny,
    onMessage: (Int, String?, String?) -> Unit,
    onError: (String) -> Unit,
)

@JsFun(
    """
    (worker, id, dictionaryUrl, expectedDictionaryBytes, opfsCacheName) => {
      worker.postMessage({
        id,
        type: "init",
        dictionaryUrl,
        expectedDictionaryBytes: expectedDictionaryBytes > 0 ? expectedDictionaryBytes : null,
        opfsCacheName,
      });
    }
    """,
)
private external fun postWorkerInit(
    worker: JsAny,
    id: Int,
    dictionaryUrl: String,
    expectedDictionaryBytes: Double,
    opfsCacheName: String?,
)

@JsFun(
    """
    (worker, id, text, mode) => {
      worker.postMessage({ id, type: "analyze", text, mode });
    }
    """,
)
private external fun postWorkerAnalyze(worker: JsAny, id: Int, text: String, mode: String)

@JsFun(
    """
    (worker) => {
      try {
        worker.onmessage = null;
        worker.onerror = null;
        worker.onmessageerror = null;
        worker.terminate();
      } catch (_) {}
    }
    """,
)
private external fun terminateJsWorker(worker: JsAny)

@JsFun("(fn, ms) => setTimeout(fn, ms)")
private external fun jsSetTimeout(fn: () -> Unit, ms: Double): Int

@JsFun("(id) => clearTimeout(id)")
private external fun jsClearTimeout(id: Int)
