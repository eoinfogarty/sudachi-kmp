// Dedicated Web Worker that streams the Sudachi dictionary directly into
// WASM linear memory via SudachiDictionaryBuilder, keeping the main thread
// free of duplicated dictionary buffers and allowing idle termination to reclaim RAM.
import init, { SudachiDictionaryBuilder, SudachiTokenizer } from "./sudachi_kmp_wasm.js";

const FALLBACK_SLICE_BYTES = 1024 * 1024;

// Keep reference so bundlers preserve SudachiTokenizer exports.
void SudachiTokenizer;

let wasmInitPromise = null;
let tokenizerPromise = null;
let cachedTokenizer = null;
let activeBuilder = null;

async function ensureWasmInit() {
  if (!wasmInitPromise) {
    wasmInitPromise = init().catch((error) => {
      wasmInitPromise = null;
      throw error;
    });
  }
  await wasmInitPromise;
}

async function streamReadableIntoTokenizer(readableStream, expectedCapacity) {
  const builder = new SudachiDictionaryBuilder(expectedCapacity);
  let built = false;
  const reader = readableStream.getReader();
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
    return builder.build();
  } catch (error) {
    if (!built) {
      try {
        builder.free();
      } catch (_) {
        // Ignore free failures after partial build error.
      }
    }
    throw error;
  } finally {
    reader.releaseLock();
  }
}

async function streamFileIntoTokenizer(file, expectedDictionaryBytes) {
  const expectedCapacity = file.size || (expectedDictionaryBytes > 0 ? expectedDictionaryBytes : 0);
  if (typeof file.stream === "function") {
    return await streamReadableIntoTokenizer(file.stream(), expectedCapacity);
  }

  const builder = new SudachiDictionaryBuilder(expectedCapacity);
  let built = false;
  try {
    for (let offset = 0; offset < file.size; offset += FALLBACK_SLICE_BYTES) {
      const sliceBuffer = await file.slice(offset, offset + FALLBACK_SLICE_BYTES).arrayBuffer();
      const chunk = new Uint8Array(sliceBuffer);
      if (chunk.byteLength > 0) {
        builder.appendChunk(chunk);
      }
    }
    built = true;
    return builder.build();
  } catch (error) {
    if (!built) {
      try {
        builder.free();
      } catch (_) {
        // Ignore free failures after partial slice error.
      }
    }
    throw error;
  }
}

async function fetchDecompressedStream(dictionaryUrl) {
  const response = await fetch(dictionaryUrl);
  if (!response.ok || !response.body) {
    throw new Error(`Sudachi dictionary fetch failed: ${response.status} ${response.statusText}`);
  }
  let stream = response.body;
  if (dictionaryUrl.endsWith(".gz") && typeof DecompressionStream !== "undefined") {
    stream = stream.pipeThrough(new DecompressionStream("gzip"));
  }
  return stream;
}

async function writeStreamToOpfs(fileHandle, stream, markConsumed) {
  if (typeof fileHandle.createWritable === "function") {
    const writable = await fileHandle.createWritable();
    markConsumed();
    await stream.pipeTo(writable);
    return;
  }

  if (typeof fileHandle.createSyncAccessHandle === "function") {
    const accessHandle = await fileHandle.createSyncAccessHandle();
    markConsumed();
    const reader = stream.getReader();
    try {
      accessHandle.truncate(0);
      let offset = 0;
      while (true) {
        const { value, done } = await reader.read();
        if (done) {
          break;
        }
        if (!value || value.byteLength === 0) {
          continue;
        }
        const chunk = value instanceof Uint8Array ? value : new Uint8Array(value);
        let writtenInChunk = 0;
        while (writtenInChunk < chunk.byteLength) {
          const bytesWritten = accessHandle.write(chunk.subarray(writtenInChunk), { at: offset });
          if (!bytesWritten || bytesWritten <= 0) {
            throw new Error("OPFS sync access handle wrote 0 bytes");
          }
          writtenInChunk += bytesWritten;
          offset += bytesWritten;
        }
      }
      accessHandle.flush();
    } finally {
      reader.releaseLock();
      accessHandle.close();
    }
    return;
  }

  throw new Error("Neither createWritable nor createSyncAccessHandle is available on OPFS file handle");
}

function isExpectedSizeMatch(size, expectedDictionaryBytes) {
  if (expectedDictionaryBytes != null && expectedDictionaryBytes > 0) {
    return size === expectedDictionaryBytes;
  }
  return size > 0;
}

async function loadTokenizerFromUrl(dictionaryUrl, expectedDictionaryBytes, opfsCacheName) {
  await ensureWasmInit();

  const capacityHint = expectedDictionaryBytes && expectedDictionaryBytes > 0
    ? expectedDictionaryBytes
    : 0;

  let root = null;
  if (opfsCacheName) {
    try {
      if (typeof navigator !== "undefined" && navigator?.storage?.getDirectory) {
        root = await navigator.storage.getDirectory();
      }
    } catch (_) {
      root = null;
    }
  }

  if (root && opfsCacheName) {
    try {
      const existingHandle = await root.getFileHandle(opfsCacheName);
      const existingFile = await existingHandle.getFile();
      if (isExpectedSizeMatch(existingFile.size, expectedDictionaryBytes)) {
        return await streamFileIntoTokenizer(existingFile, capacityHint);
      }
    } catch (_) {
      // Missing or invalid cached dictionary in OPFS; proceed to network fetch.
    }
  }

  const stream = await fetchDecompressedStream(dictionaryUrl);
  if (!root || !opfsCacheName) {
    return await streamReadableIntoTokenizer(stream, capacityHint);
  }

  let streamConsumed = false;
  try {
    const fileHandle = await root.getFileHandle(opfsCacheName, { create: true });
    await writeStreamToOpfs(fileHandle, stream, () => {
      streamConsumed = true;
    });
    const cachedFile = await fileHandle.getFile();
    if (isExpectedSizeMatch(cachedFile.size, expectedDictionaryBytes)) {
      return await streamFileIntoTokenizer(cachedFile, capacityHint);
    }
    try {
      await root.removeEntry(opfsCacheName);
    } catch (_) {
      // Ignore cleanup errors for mismatched OPFS entry.
    }
  } catch (err) {
    console.warn("Writing Sudachi dictionary to OPFS failed, streaming directly into WASM:", err);
  }

  if (!streamConsumed && !stream.locked) {
    return await streamReadableIntoTokenizer(stream, capacityHint);
  }
  const freshStream = await fetchDecompressedStream(dictionaryUrl);
  return await streamReadableIntoTokenizer(freshStream, capacityHint);
}

function ensureTokenizer(dictionaryUrl, expectedDictionaryBytes, opfsCacheName) {
  if (cachedTokenizer) {
    return Promise.resolve(cachedTokenizer);
  }
  if (!tokenizerPromise) {
    tokenizerPromise = loadTokenizerFromUrl(
      dictionaryUrl,
      expectedDictionaryBytes,
      opfsCacheName,
    ).then((tokenizer) => {
      cachedTokenizer = tokenizer;
      return tokenizer;
    }).catch((error) => {
      tokenizerPromise = null;
      throw error;
    });
  }
  return tokenizerPromise;
}

self.onmessage = async (event) => {
  const data = event?.data ?? {};
  const { id, type } = data;
  try {
    if (type === "init") {
      await ensureTokenizer(
        data.dictionaryUrl,
        data.expectedDictionaryBytes ?? null,
        data.opfsCacheName ?? null,
      );
      self.postMessage({ id, ok: true });
    } else if (type === "initBytesStart") {
      await ensureWasmInit();
      if (activeBuilder) {
        try {
          activeBuilder.free();
        } catch (_) {
          // Ignore stale builder free error.
        }
        activeBuilder = null;
      }
      activeBuilder = new SudachiDictionaryBuilder(data.capacity ?? 0);
      self.postMessage({ id, ok: true });
    } else if (type === "initBytesChunk") {
      if (!activeBuilder) {
        throw new Error("initBytesChunk called before initBytesStart");
      }
      const chunk = data.chunk instanceof Uint8Array ? data.chunk : new Uint8Array(data.chunk);
      activeBuilder.appendChunk(chunk);
      self.postMessage({ id, ok: true });
    } else if (type === "initBytesFinish") {
      if (!activeBuilder) {
        throw new Error("initBytesFinish called before initBytesStart");
      }
      const builder = activeBuilder;
      activeBuilder = null;
      if (cachedTokenizer) {
        try {
          cachedTokenizer.free();
        } catch (_) {
          // Ignore previous tokenizer free error.
        }
        cachedTokenizer = null;
      }
      cachedTokenizer = builder.build();
      tokenizerPromise = Promise.resolve(cachedTokenizer);
      self.postMessage({ id, ok: true });
    } else if (type === "analyze") {
      const tokenizer = cachedTokenizer ?? await ensureTokenizer(
        data.dictionaryUrl,
        data.expectedDictionaryBytes ?? null,
        data.opfsCacheName ?? null,
      );
      const json = tokenizer.analyzeJson(data.text, data.mode ?? "B");
      self.postMessage({ id, json });
    } else {
      self.postMessage({ id, error: `Unknown worker message type: ${String(type)}` });
    }
  } catch (error) {
    self.postMessage({ id, error: String(error?.message || error) });
  }
};
