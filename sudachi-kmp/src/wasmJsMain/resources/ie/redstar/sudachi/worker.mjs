// Dedicated Web Worker that streams the Sudachi dictionary directly into
// WASM linear memory via SudachiDictionaryBuilder.
import init, { SudachiDictionaryBuilder, SudachiTokenizer } from "./sudachi_kmp_wasm.js";

// Keep reference so bundlers preserve SudachiTokenizer exports.
void SudachiTokenizer;

let wasmInitPromise = null;
let tokenizerPromise = null;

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
      if (done) break;
      if (value && value.byteLength > 0) {
        const chunk = value instanceof Uint8Array ? value : new Uint8Array(value);
        builder.appendChunk(chunk);
      }
    }
    if (expectedCapacity > 0 && builder.len() !== expectedCapacity) {
      throw new Error(`Sudachi dictionary size mismatch: expected ${expectedCapacity} bytes, got ${builder.len()}`);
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

async function fetchDecompressedStream(dictionaryUrl) {
  const response = await fetch(dictionaryUrl);
  if (!response.ok || !response.body) {
    throw new Error(`Sudachi dictionary fetch failed: ${response.status} ${response.statusText}`);
  }
  let stream = response.body;
  if (new URL(dictionaryUrl).pathname.endsWith(".gz") && !response.headers.get("content-encoding")?.includes("gzip")) {
    if (typeof DecompressionStream === "undefined") throw new Error("Gzip decompression is unavailable");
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
        if (done) break;
        if (!value || value.byteLength === 0) continue;
        const chunk = value instanceof Uint8Array ? value : new Uint8Array(value);
        let written = 0;
        while (written < chunk.byteLength) {
          const bytesWritten = accessHandle.write(chunk.subarray(written), { at: offset });
          if (!bytesWritten || bytesWritten <= 0) {
            throw new Error("OPFS sync access handle wrote 0 bytes");
          }
          written += bytesWritten;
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

  throw new Error("OPFS writable stream and sync access handle are unavailable");
}

function isExpectedSizeMatch(size, expectedDictionaryBytes) {
  return expectedDictionaryBytes != null && expectedDictionaryBytes > 0
    ? size === expectedDictionaryBytes
    : size > 0;
}

async function loadTokenizer(dictionaryUrl, expectedDictionaryBytes, opfsCacheName) {
  await ensureWasmInit();
  const capacityHint = expectedDictionaryBytes > 0 ? expectedDictionaryBytes : 0;

  let root = null;
  if (opfsCacheName) {
    try {
      root = await navigator?.storage?.getDirectory?.();
    } catch (_) {
      root = null;
    }
  }

  if (root && opfsCacheName) {
    try {
      const existingFile = await (await root.getFileHandle(opfsCacheName)).getFile();
      if (isExpectedSizeMatch(existingFile.size, expectedDictionaryBytes)) {
        return await streamReadableIntoTokenizer(existingFile.stream(), existingFile.size || capacityHint);
      }
    } catch (_) {
      // Cache miss or invalid entry; fetch from network.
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
      return await streamReadableIntoTokenizer(cachedFile.stream(), cachedFile.size || capacityHint);
    }
    await root.removeEntry(opfsCacheName).catch(() => {});
  } catch (err) {
    console.warn("OPFS dictionary cache failed, streaming directly into WASM:", err);
  }

  const fallbackStream = (!streamConsumed && !stream.locked)
    ? stream
    : await fetchDecompressedStream(dictionaryUrl);
  return await streamReadableIntoTokenizer(fallbackStream, capacityHint);
}

function ensureTokenizer(dictionaryUrl, expectedDictionaryBytes, opfsCacheName) {
  if (!tokenizerPromise) {
    tokenizerPromise = loadTokenizer(dictionaryUrl, expectedDictionaryBytes, opfsCacheName)
      .catch((error) => {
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
    } else if (type === "analyze") {
      if (!tokenizerPromise) {
        throw new Error("Sudachi worker must be initialized before analyze");
      }
      const tokenizer = await tokenizerPromise;
      const json = tokenizer.analyzeJson(data.text, data.mode ?? "B");
      self.postMessage({ id, json });
    } else {
      self.postMessage({ id, error: `Unknown worker message type: ${String(type)}` });
    }
  } catch (error) {
    self.postMessage({ id, error: String(error?.message || error) });
  }
};
