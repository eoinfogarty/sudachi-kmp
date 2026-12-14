package ie.redstar.sudachi.internal

import ie.redstar.sudachi.Morpheme
import ie.redstar.sudachi.SplitMode
import ie.redstar.sudachi.SudachiAnalyzer
import ie.redstar.sudachi.SudachiException
import ie.redstar.sudachi.SudachiWebConfig
import kotlin.coroutines.cancellation.CancellationException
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
    private val config: SudachiWebConfig = SudachiWebConfig(),
    private val workerFactory: () -> SudachiWorkerHandle = { BrowserSudachiWorkerHandle() },
    private val timerScheduler: TimerScheduler = JsTimerScheduler,
    private val baseUrlProvider: () -> String? = ::browserBaseUrl,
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

    suspend fun initialize() {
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
            awaitAnalyze(text, mode)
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

    private suspend fun ensureInitialized() {
        val current = initDeferred ?: startInit()
        current.await()
    }

    @Suppress("TooGenericExceptionCaught")
    private fun startInit(): CompletableDeferred<Unit> {
        val opGeneration = generation
        val initSignal = CompletableDeferred<Unit>()
        initDeferred = initSignal
        try {
            val resolvedUrl = resolveDictionaryUrl(dictionaryUrl, baseUrlProvider())
            val (_, requestDeferred) = dispatchRequest { id, handle ->
                handle.postInit(
                    id = id,
                    dictionaryUrl = resolvedUrl,
                    expectedDictionaryBytes = config.expectedDictionaryBytes,
                    opfsCacheName = config.opfsCacheName,
                )
            }
            requestDeferred.invokeOnCompletion { cause ->
                if (cause == null) {
                    initSignal.complete(Unit)
                } else {
                    if (opGeneration == generation && initDeferred === initSignal) {
                        initDeferred = null
                    }
                    initSignal.completeExceptionally(cause)
                }
            }
        } catch (error: Throwable) {
            if (opGeneration == generation && initDeferred === initSignal) {
                initDeferred = null
            }
            initSignal.completeExceptionally(error)
        }
        return initSignal
    }

    private suspend fun awaitAnalyze(text: String, mode: SplitMode): String {
        val (id, requestDeferred) = dispatchRequest { reqId, handle ->
            handle.postAnalyze(reqId, text, mode.name)
        }
        val response = try {
            requestDeferred.await()
        } catch (cancel: CancellationException) {
            pending.remove(id)?.cancelTimeout?.invoke()
            throw cancel
        }
        return response ?: throw SudachiException("Sudachi Web Worker returned empty analysis payload")
    }

    @Suppress("TooGenericExceptionCaught")
    private fun dispatchRequest(
        dispatch: (Int, SudachiWorkerHandle) -> Unit,
    ): Pair<Int, CompletableDeferred<String?>> {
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
        return id to deferred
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
                scheduleIdleTermination()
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
        if (inFlightCount != 0 || pending.isNotEmpty() || config.idleTimeoutMs <= 0L) {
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
