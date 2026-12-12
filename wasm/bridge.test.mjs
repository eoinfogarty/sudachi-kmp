import assert from "node:assert/strict";
import test from "node:test";

import { createSudachiClient } from "./bridge.mjs";

function createMockWorkerHarness(behavior) {
  const workers = [];
  const workerFactory = () => {
    const mock = {
      onmessage: null,
      onerror: null,
      onmessageerror: null,
      terminated: false,
      messages: [],
      postMessage(payload) {
        this.messages.push(payload);
        behavior(mock, payload, workers.length);
      },
      terminate() {
        this.terminated = true;
      },
    };
    workers.push(mock);
    return mock;
  };
  return { workers, workerFactory };
}

function standardBehavior(mock, payload) {
  setTimeout(() => {
    if (mock.terminated || !mock.onmessage) return;
    if (payload.type === "analyze") {
      mock.onmessage({
        data: {
          id: payload.id,
          json: JSON.stringify([{ surface: payload.text, mode: payload.mode }]),
        },
      });
    } else {
      mock.onmessage({ data: { id: payload.id, ok: true } });
    }
  }, 5);
}

test("creating a client is lazy, spawns no worker, and leaves globalThis clean", () => {
  const beforeKeys = new Set(Object.keys(globalThis));
  const harness = createMockWorkerHarness(standardBehavior);
  const client = createSudachiClient({
    dictionaryUrl: "https://example.invalid/system.dic",
    workerFactory: harness.workerFactory,
  });

  assert.equal(client.isWorkerActive(), false);
  assert.equal(client.isClosed(), false);
  assert.equal(harness.workers.length, 0);
  const addedKeys = Object.keys(globalThis).filter((key) => !beforeKeys.has(key));
  assert.deepEqual(addedKeys, []);
});

test("multiple clients are strictly isolated and closing one leaves the other working", async () => {
  const harnessA = createMockWorkerHarness(standardBehavior);
  const harnessB = createMockWorkerHarness(standardBehavior);

  const clientA = createSudachiClient({
    dictionaryUrl: "https://example.invalid/a.dic",
    workerFactory: harnessA.workerFactory,
    idleTimeoutMs: 5_000,
  });
  const clientB = createSudachiClient({
    dictionaryUrl: "https://example.invalid/b.dic",
    workerFactory: harnessB.workerFactory,
    idleTimeoutMs: 5_000,
  });

  try {
    const resA = JSON.parse(await clientA.analyzeJson("猫", "B"));
    const resB = JSON.parse(await clientB.analyzeJson("犬", "C"));
    assert.deepEqual(resA, [{ surface: "猫", mode: "B" }]);
    assert.deepEqual(resB, [{ surface: "犬", mode: "C" }]);
    assert.equal(harnessA.workers.length, 1);
    assert.equal(harnessB.workers.length, 1);

    clientA.close();
    assert.equal(clientA.isClosed(), true);
    assert.equal(harnessA.workers[0].terminated, true);
    assert.equal(clientB.isClosed(), false);
    assert.equal(harnessB.workers[0].terminated, false);

    await assert.rejects(() => clientA.analyzeJson("猫", "B"), /closed/i);
    const resB2 = JSON.parse(await clientB.analyzeJson("鳥", "A"));
    assert.deepEqual(resB2, [{ surface: "鳥", mode: "A" }]);
  } finally {
    clientA.close();
    clientB.close();
  }
});

test("fromUrl client auto-terminates when idle and respawns transparently", async () => {
  const harness = createMockWorkerHarness(standardBehavior);
  const client = createSudachiClient({
    dictionaryUrl: "https://example.invalid/system.dic.gz",
    expectedDictionaryBytes: 12345,
    opfsCacheName: "custom-cache.dic",
    idleTimeoutMs: 40,
    workerFactory: harness.workerFactory,
  });

  try {
    const first = JSON.parse(await client.analyzeJson("寿司", "B"));
    assert.deepEqual(first, [{ surface: "寿司", mode: "B" }]);
    assert.equal(harness.workers.length, 1);
    assert.equal(harness.workers[0].messages[0].type, "init");
    assert.equal(harness.workers[0].messages[0].opfsCacheName, "custom-cache.dic");
    assert.equal(harness.workers[0].messages[0].expectedDictionaryBytes, 12345);

    await new Promise((resolve) => setTimeout(resolve, 80));
    assert.equal(harness.workers[0].terminated, true);
    assert.equal(client.isWorkerActive(), false);

    const second = JSON.parse(await client.analyzeJson("お茶", "C"));
    assert.deepEqual(second, [{ surface: "お茶", mode: "C" }]);
    assert.equal(harness.workers.length, 2);
    assert.equal(client.isWorkerActive(), true);
  } finally {
    client.close();
  }
});

test("fromBytes client streams chunks into worker and respawns cleanly after idle", async () => {
  const harness = createMockWorkerHarness(standardBehavior);
  const bytes = new Uint8Array([1, 2, 3, 4, 5, 6, 7]);
  const client = createSudachiClient({
    dictionaryBytes: bytes,
    chunkSizeBytes: 3,
    idleTimeoutMs: 40,
    workerFactory: harness.workerFactory,
  });

  try {
    await client.warmUp();
    assert.equal(harness.workers.length, 1);
    const types = harness.workers[0].messages.map((m) => m.type);
    assert.deepEqual(types, [
      "initBytesStart",
      "initBytesChunk",
      "initBytesChunk",
      "initBytesChunk",
      "initBytesFinish",
    ]);
    assert.equal(harness.workers[0].messages[0].capacity, 7);
    assert.deepEqual(Array.from(harness.workers[0].messages[1].chunk), [1, 2, 3]);
    assert.deepEqual(Array.from(harness.workers[0].messages[2].chunk), [4, 5, 6]);
    assert.deepEqual(Array.from(harness.workers[0].messages[3].chunk), [7]);

    await new Promise((resolve) => setTimeout(resolve, 80));
    assert.equal(harness.workers[0].terminated, true);

    const out = JSON.parse(await client.analyzeJson("桜", "A"));
    assert.deepEqual(out, [{ surface: "桜", mode: "A" }]);
    assert.equal(harness.workers.length, 2);
  } finally {
    client.close();
  }
});

test("worker error clears failed worker and allows subsequent respawn", async () => {
  const harness = createMockWorkerHarness((mock, payload, spawnIndex) => {
    setTimeout(() => {
      if (mock.terminated) return;
      if (spawnIndex === 1 && payload.type === "init") {
        mock.onerror?.({ message: "simulated crash" });
        return;
      }
      standardBehavior(mock, payload);
    }, 5);
  });

  const client = createSudachiClient({
    dictionaryUrl: "https://example.invalid/system.dic",
    idleTimeoutMs: 5_000,
    workerFactory: harness.workerFactory,
  });

  try {
    await assert.rejects(() => client.analyzeJson("猫", "B"), /simulated crash/);
    assert.equal(client.isWorkerActive(), false);
    assert.equal(harness.workers[0].terminated, true);

    const recovered = JSON.parse(await client.analyzeJson("猫", "B"));
    assert.deepEqual(recovered, [{ surface: "猫", mode: "B" }]);
    assert.equal(harness.workers.length, 2);
  } finally {
    client.close();
  }
});
