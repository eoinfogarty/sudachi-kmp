@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package ie.redstar.sudachi.internal

import kotlin.js.JsAny

internal class BrowserSudachiWorkerHandle : SudachiWorkerHandle {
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

internal object JsTimerScheduler : TimerScheduler {
    override fun schedule(delayMs: Long, action: () -> Unit): () -> Unit {
        val timerId = jsSetTimeout(action, delayMs.toDouble())
        return { jsClearTimeout(timerId) }
    }
}

@JsFun(
    """
    () => (typeof document !== "undefined" && document?.baseURI) || globalThis.location?.href || null
    """,
)
internal external fun browserBaseUrl(): String?

@JsFun("(url, base) => (base ? new URL(url, base).href : url)")
internal external fun resolveDictionaryUrl(url: String, base: String?): String

@JsFun(
    """
    () => new Worker(
      new URL("sudachi-kmp-wasm-js/ie/redstar/sudachi/worker.mjs", import.meta.url),
      { type: "module" }
    )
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
