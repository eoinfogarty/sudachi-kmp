// Instance-scoped browser/Worker adapter for sudachi_kmp_wasm.
//
// Truly lazy: creating a client allocates 0 MiB and spawns no Worker.
// On first warmUp() or analyzeJson(), a dedicated Worker loads the dictionary
// into WASM linear memory and optionally auto-terminates after an idle period
// so the browser can reclaim the ~220+ MiB WASM heap.

const DEFAULT_IDLE_TIMEOUT_MS = 60_000;
const DEFAULT_REQUEST_TIMEOUT_MS = 120_000;
const DEFAULT_CHUNK_SIZE_BYTES = 4 * 1024 * 1024;

function normalizeBytes(bytes) {
  if (bytes == null) {
    return null;
  }
  if (bytes instanceof Uint8Array) {
    return bytes;
  }
  if (bytes instanceof ArrayBuffer) {
    return new Uint8Array(bytes);
  }
  if (ArrayBuffer.isView(bytes)) {
    return new Uint8Array(bytes.buffer, bytes.byteOffset, bytes.byteLength);
  }
  throw new TypeError("dictionaryBytes must be a Uint8Array or ArrayBuffer");
}

export function createSudachiClient(options = {}) {
  const dictionaryUrl = options.dictionaryUrl ?? null;
  let dictionaryBytes = normalizeBytes(options.dictionaryBytes ?? null);
  const expectedDictionaryBytes = options.expectedDictionaryBytes ?? null;
  const opfsCacheName = options.opfsCacheName ?? null;
  const idleTimeoutMs = options.idleTimeoutMs ?? DEFAULT_IDLE_TIMEOUT_MS;
  const requestTimeoutMs = options.requestTimeoutMs ?? DEFAULT_REQUEST_TIMEOUT_MS;
  const workerFactory = options.workerFactory ?? null;
  const chunkSizeBytes = options.chunkSizeBytes ?? DEFAULT_CHUNK_SIZE_BYTES;

  if (!dictionaryUrl && !dictionaryBytes) {
    throw new Error("Either dictionaryUrl or dictionaryBytes must be provided");
  }
  if (dictionaryBytes && dictionaryBytes.byteLength === 0) {
    throw new Error("dictionaryBytes must not be empty");
  }

  let worker = null;
  let workerGeneration = 0;
  let nextMessageId = 1;
  let inFlightCount = 0;
  let idleTimer = null;
  let initPromise = null;
  let closed = false;
  const pending = new Map();

  // Fallback state used only when global Worker is absent and no workerFactory is configured.
  let mainThreadInitPromise = null;
  let mainThreadTokenizer = null;

  function clearIdleTimer() {
    if (idleTimer !== null) {
      clearTimeout(idleTimer);
      idleTimer = null;
    }
  }

  function scheduleIdleTermination() {
    clearIdleTimer();
    if (!closed && inFlightCount === 0 && worker !== null && idleTimeoutMs > 0) {
      idleTimer = setTimeout(() => {
        idleTimer = null;
        terminateWorker(new Error("Sudachi worker terminated due to idle timeout"));
      }, idleTimeoutMs);
      idleTimer?.unref?.();
    }
  }

  function rejectAllPending(error) {
    for (const [id, entry] of pending.entries()) {
      pending.delete(id);
      if (entry.timer !== null) {
        clearTimeout(entry.timer);
      }
      entry.reject(error);
    }
  }

  function shouldUseWorker() {
    return typeof workerFactory === "function" || typeof Worker !== "undefined";
  }

  function terminateWorker(reasonError) {
    clearIdleTimer();
    workerGeneration += 1;
    inFlightCount = 0;
    initPromise = null;

    const activeWorker = worker;
    worker = null;
    if (activeWorker) {
      try {
        activeWorker.onmessage = null;
        activeWorker.onerror = null;
        activeWorker.onmessageerror = null;
        activeWorker.terminate();
      } catch (_) {
        // Ignore worker termination failures.
      }
    }

    if (mainThreadTokenizer) {
      try {
        mainThreadTokenizer.free();
      } catch (_) {
        // Ignore WASM free failures.
      }
      mainThreadTokenizer = null;
    }
    mainThreadInitPromise = null;

    rejectAllPending(reasonError instanceof Error ? reasonError : new Error("Sudachi worker terminated"));
  }

  function ensureWorker() {
    if (worker !== null) {
      return worker;
    }
    const created = typeof workerFactory === "function"
      ? workerFactory()
      : new Worker(new URL("./worker.mjs", import.meta.url), { type: "module" });

    created.onmessage = (event) => {
      const data = event?.data ?? {};
      const entry = pending.get(data.id);
      if (!entry) {
        return;
      }
      pending.delete(data.id);
      if (entry.timer !== null) {
        clearTimeout(entry.timer);
      }
      if (data.error) {
        entry.reject(new Error(String(data.error)));
      } else {
        entry.resolve(data);
      }
    };

    created.onerror = (event) => {
      const message = event?.message || event?.error?.message || "Sudachi worker error";
      terminateWorker(new Error(String(message)));
    };

    created.onmessageerror = () => {
      terminateWorker(new Error("Sudachi worker message deserialization error"));
    };

    worker = created;
    return worker;
  }

  async function sendWorkerRequest(payload) {
    if (closed) {
      throw new Error("SudachiAnalyzer is closed");
    }
    clearIdleTimer();
    const activeWorker = ensureWorker();
    const id = nextMessageId++;
    return await new Promise((resolve, reject) => {
      let timer = null;
      if (requestTimeoutMs > 0) {
        timer = setTimeout(() => {
          if (!pending.has(id)) {
            return;
          }
          terminateWorker(
            new Error(`Sudachi worker request timed out after ${requestTimeoutMs}ms`),
          );
        }, requestTimeoutMs);
        timer?.unref?.();
      }
      pending.set(id, { resolve, reject, timer });
      try {
        activeWorker.postMessage({ ...payload, id });
      } catch (error) {
        pending.delete(id);
        if (timer !== null) {
          clearTimeout(timer);
        }
        reject(error);
      }
    });
  }

  async function ensureWorkerInitialized() {
    if (initPromise !== null) {
      return initPromise;
    }
    const generation = workerGeneration;
    initPromise = (async () => {
      if (dictionaryBytes) {
        const total = dictionaryBytes.byteLength;
        await sendWorkerRequest({ type: "initBytesStart", capacity: total });
        for (let offset = 0; offset < total; offset += chunkSizeBytes) {
          const end = Math.min(offset + chunkSizeBytes, total);
          const chunk = dictionaryBytes.subarray(offset, end);
          await sendWorkerRequest({ type: "initBytesChunk", chunk });
        }
        await sendWorkerRequest({ type: "initBytesFinish" });
      } else {
        await sendWorkerRequest({
          type: "init",
          dictionaryUrl,
          expectedDictionaryBytes,
          opfsCacheName,
        });
      }
    })().catch((error) => {
      if (generation === workerGeneration) {
        initPromise = null;
      }
      throw error;
    });
    return initPromise;
  }

  async function ensureMainThreadTokenizer() {
    if (mainThreadTokenizer) {
      return mainThreadTokenizer;
    }
    if (!mainThreadInitPromise) {
      mainThreadInitPromise = (async () => {
        const wasmModule = await import("./sudachi_kmp_wasm.js");
        const { default: init, SudachiDictionaryBuilder, SudachiTokenizer } = wasmModule;
        await init();

        if (dictionaryBytes) {
          mainThreadTokenizer = new SudachiTokenizer(dictionaryBytes);
          return mainThreadTokenizer;
        }

        const response = await fetch(dictionaryUrl);
        if (!response.ok || !response.body) {
          throw new Error(`Sudachi dictionary fetch failed: ${response.status} ${response.statusText}`);
        }
        let stream = response.body;
        if (dictionaryUrl.endsWith(".gz") && typeof DecompressionStream !== "undefined") {
          stream = stream.pipeThrough(new DecompressionStream("gzip"));
        }

        const capacity = expectedDictionaryBytes && expectedDictionaryBytes > 0
          ? expectedDictionaryBytes
          : 0;
        const builder = new SudachiDictionaryBuilder(capacity);
        let built = false;
        const reader = stream.getReader();
        try {
          while (true) {
            const { value, done } = await reader.read();
            if (done) {
              break;
            }
            if (value && value.byteLength > 0) {
              const chunk = value instanceof Uint8Array ? value : new Uint8Array(value);
              builder.appendChunk(chunk);
            }
          }
          built = true;
          mainThreadTokenizer = builder.build();
          return mainThreadTokenizer;
        } catch (error) {
          if (!built) {
            try {
              builder.free();
            } catch (_) {
              // Ignore free error on partial build failure.
            }
          }
          throw error;
        } finally {
          reader.releaseLock();
        }
      })().catch((error) => {
        mainThreadInitPromise = null;
        throw error;
      });
    }
    return mainThreadInitPromise;
  }

  async function runOperation(fn) {
    if (closed) {
      throw new Error("SudachiAnalyzer is closed");
    }
    clearIdleTimer();
    const generation = workerGeneration;
    inFlightCount += 1;
    try {
      return await fn();
    } finally {
      if (generation === workerGeneration && inFlightCount > 0) {
        inFlightCount -= 1;
      }
      scheduleIdleTermination();
    }
  }

  return {
    async warmUp() {
      await runOperation(async () => {
        if (shouldUseWorker()) {
          await ensureWorkerInitialized();
        } else {
          await ensureMainThreadTokenizer();
        }
      });
    },

    async analyzeJson(text, mode = "B") {
      return await runOperation(async () => {
        if (shouldUseWorker()) {
          await ensureWorkerInitialized();
          const result = await sendWorkerRequest({
            type: "analyze",
            text,
            mode,
          });
          return result.json;
        }
        const tokenizer = await ensureMainThreadTokenizer();
        return tokenizer.analyzeJson(text, mode);
      });
    },

    close() {
      if (closed) {
        return;
      }
      closed = true;
      dictionaryBytes = null;
      terminateWorker(new Error("SudachiAnalyzer is closed"));
    },

    isWorkerActive() {
      return Boolean(worker);
    },

    isClosed() {
      return closed;
    },
  };
}
