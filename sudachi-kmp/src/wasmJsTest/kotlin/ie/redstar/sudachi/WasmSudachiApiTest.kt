@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package ie.redstar.sudachi

import ie.redstar.sudachi.internal.SudachiWorkerHandle
import ie.redstar.sudachi.internal.TimerScheduler
import ie.redstar.sudachi.internal.WasmSudachiAnalyzer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

class WasmSudachiApiTest {
    private class FakeWorkerHandle(
        private val onAnalyze: (text: String, mode: String) -> String = { text, _ ->
            """[{"surface":"$text","dictionaryForm":"$text","reading":"ネコ",""" +
                """"normalizedForm":"$text","partOfSpeech":["名詞"],"start":0,""" +
                """"endExclusive":${text.length},"isOov":false}]"""
        },
        private val failFirstInit: Boolean = false,
        private val deferResponses: Boolean = false,
    ) : SudachiWorkerHandle {
        var terminated = false
        val sentMessages = mutableListOf<String>()
        val pendingInitIds = mutableListOf<Int>()
        val pendingAnalyzeRequests = mutableListOf<Triple<Int, String, String>>()
        private var onMsg: ((Int, String?, String?) -> Unit)? = null
        private var onErr: ((String) -> Unit)? = null

        override fun setCallbacks(
            onMessage: (id: Int, json: String?, error: String?) -> Unit,
            onError: (String) -> Unit,
        ) {
            onMsg = onMessage
            onErr = onError
        }

        override fun postInit(
            id: Int,
            dictionaryUrl: String,
            expectedDictionaryBytes: Long?,
            opfsCacheName: String?,
        ) {
            sentMessages.add("init:$dictionaryUrl:$expectedDictionaryBytes:$opfsCacheName")
            if (deferResponses) {
                pendingInitIds.add(id)
                return
            }
            if (failFirstInit) {
                onErr?.invoke("simulated worker crash")
            } else {
                onMsg?.invoke(id, null, null)
            }
        }

        override fun postAnalyze(id: Int, text: String, mode: String) {
            sentMessages.add("analyze:$text:$mode")
            if (deferResponses) {
                pendingAnalyzeRequests.add(Triple(id, text, mode))
                return
            }
            onMsg?.invoke(id, onAnalyze(text, mode), null)
        }

        fun completeNextInit() {
            val id = pendingInitIds.removeFirst()
            onMsg?.invoke(id, null, null)
        }

        fun completeNextAnalyze() {
            val (id, text, mode) = pendingAnalyzeRequests.removeFirst()
            onMsg?.invoke(id, onAnalyze(text, mode), null)
        }

        override fun terminate() {
            terminated = true
        }
    }

    private class FakeTimerScheduler : TimerScheduler {
        val scheduled = mutableListOf<Pair<Long, () -> Unit>>()

        override fun schedule(delayMs: Long, action: () -> Unit): () -> Unit {
            val entry = delayMs to action
            scheduled.add(entry)
            return { scheduled.remove(entry) }
        }

        fun fireNext() {
            scheduled.removeFirstOrNull()?.second?.invoke()
        }

        fun fireAll() {
            while (scheduled.isNotEmpty()) {
                fireNext()
            }
        }
    }

    @Test
    fun webConfigRejectsNonPositiveExpectedBytes() {
        assertFailsWith<IllegalArgumentException> {
            SudachiWebConfig(expectedDictionaryBytes = 0L)
        }
        assertFailsWith<IllegalArgumentException> {
            SudachiWebConfig(expectedDictionaryBytes = -10L)
        }
        val defaults = SudachiWebConfig()
        assertEquals(60_000L, defaults.idleTimeoutMs)
        assertEquals(120_000L, defaults.requestTimeoutMs)
    }

    @Test
    fun lazyCreationSpawnsNoWorkerAndCloseRejectsCalls() = runTest {
        var spawns = 0
        val analyzer = WasmSudachiAnalyzer(
            dictionaryUrl = "./system.dic.gz",
            config = SudachiWebConfig(),
            workerFactory = {
                spawns += 1
                FakeWorkerHandle()
            },
            baseUrlProvider = { null },
        )
        assertFalse(analyzer.isWorkerActive)
        assertEquals(0, spawns)

        analyzer.close()
        analyzer.close()
        assertTrue(analyzer.isClosed)
        assertFailsWith<SudachiException> { analyzer.initialize() }
        assertFailsWith<SudachiException> { analyzer.analyze("猫") }
    }

    @Test
    fun multipleAnalyzersAreIsolatedAndIdleTerminatesAndRespawns() = runTest {
        val workersA = mutableListOf<FakeWorkerHandle>()
        val workersB = mutableListOf<FakeWorkerHandle>()
        val timers = FakeTimerScheduler()

        val analyzerA = WasmSudachiAnalyzer(
            dictionaryUrl = "./a.dic.gz",
            config = SudachiWebConfig(expectedDictionaryBytes = 100L, opfsCacheName = "cache-a", idleTimeoutMs = 50L),
            workerFactory = { FakeWorkerHandle().also(workersA::add) },
            timerScheduler = timers,
            baseUrlProvider = { "https://example.com/study/index.html" },
        )
        val analyzerB = WasmSudachiAnalyzer(
            dictionaryUrl = "./b.dic.gz",
            config = SudachiWebConfig(idleTimeoutMs = 50L),
            workerFactory = { FakeWorkerHandle().also(workersB::add) },
            timerScheduler = timers,
            baseUrlProvider = { "https://example.com/study/index.html" },
        )

        val tokensA = analyzerA.analyze("猫", SplitMode.C)
        assertEquals("猫", tokensA.single().surface)
        assertEquals(1, workersA.size)
        assertEquals("init:https://example.com/study/a.dic.gz:100:cache-a", workersA[0].sentMessages[0])

        val tokensB = analyzerB.analyze("犬", SplitMode.A)
        assertEquals("犬", tokensB.single().surface)
        assertEquals(1, workersB.size)

        // Fire idle timer on analyzerA and verify transparent respawn without affecting analyzerB.
        timers.fireNext()
        assertTrue(workersA[0].terminated)
        assertFalse(analyzerA.isWorkerActive)
        assertFalse(workersB[0].terminated)

        val respawned = analyzerA.analyze("鳥")
        assertEquals("鳥", respawned.single().surface)
        assertEquals(2, workersA.size)

        analyzerA.close()
        assertTrue(analyzerA.isClosed)
        assertFalse(analyzerB.isClosed)
        assertEquals("魚", analyzerB.analyze("魚").single().surface)
        analyzerB.close()
    }

    @Test
    fun workerErrorClearsHandleAndAllowsRetry() = runTest {
        val workers = mutableListOf<FakeWorkerHandle>()
        val analyzer = WasmSudachiAnalyzer(
            dictionaryUrl = "./system.dic.gz",
            config = SudachiWebConfig(),
            workerFactory = {
                FakeWorkerHandle(failFirstInit = workers.isEmpty()).also(workers::add)
            },
            timerScheduler = FakeTimerScheduler(),
            baseUrlProvider = { null },
        )

        assertFailsWith<SudachiException> { analyzer.initialize() }
        assertTrue(workers[0].terminated)
        assertFalse(analyzer.isWorkerActive)

        val recovered = analyzer.analyze("猫")
        assertEquals("猫", recovered.single().surface)
        assertEquals(2, workers.size)
        analyzer.close()
    }

    @Test
    fun cancellingFirstCallerDoesNotAbortSharedInitOrLeakTimeout() = runTest {
        val workers = mutableListOf<FakeWorkerHandle>()
        val timers = FakeTimerScheduler()
        val analyzer = WasmSudachiAnalyzer(
            dictionaryUrl = "./system.dic.gz",
            config = SudachiWebConfig(idleTimeoutMs = 0L, requestTimeoutMs = 5_000L),
            workerFactory = { FakeWorkerHandle(deferResponses = true).also(workers::add) },
            timerScheduler = timers,
            baseUrlProvider = { null },
        )

        val firstCaller = launch { analyzer.initialize() }
        val secondCaller = async { analyzer.analyze("猫") }
        runCurrent()

        assertEquals(1, workers.size)
        assertEquals(1, workers[0].pendingInitIds.size)

        firstCaller.cancel()
        runCurrent()

        workers[0].completeNextInit()
        runCurrent()
        assertEquals(1, workers[0].pendingAnalyzeRequests.size)

        workers[0].completeNextAnalyze()
        val result = secondCaller.await()
        assertEquals("猫", result.single().surface)

        timers.fireAll()
        assertFalse(workers[0].terminated)
        assertTrue(analyzer.isWorkerActive)
        analyzer.close()
    }

    @Test
    fun cancellingAnalyzeRemovesPendingTimeoutWithoutResettingWorker() = runTest {
        val workers = mutableListOf<FakeWorkerHandle>()
        val timers = FakeTimerScheduler()
        val analyzer = WasmSudachiAnalyzer(
            dictionaryUrl = "./system.dic.gz",
            config = SudachiWebConfig(idleTimeoutMs = 0L, requestTimeoutMs = 5_000L),
            workerFactory = { FakeWorkerHandle(deferResponses = true).also(workers::add) },
            timerScheduler = timers,
            baseUrlProvider = { null },
        )

        val initJob = launch { analyzer.initialize() }
        runCurrent()
        workers[0].completeNextInit()
        initJob.join()

        val cancelledAnalyze = launch { analyzer.analyze("犬") }
        runCurrent()
        assertEquals(1, workers[0].pendingAnalyzeRequests.size)
        assertEquals(1, timers.scheduled.size)

        cancelledAnalyze.cancel()
        runCurrent()
        assertEquals(0, timers.scheduled.size)

        timers.fireAll()
        assertFalse(workers[0].terminated)

        // Late worker response for cancelled request is safely ignored and next call succeeds.
        workers[0].completeNextAnalyze()
        val nextAnalyze = async { analyzer.analyze("猫") }
        runCurrent()
        workers[0].completeNextAnalyze()
        assertEquals("猫", nextAnalyze.await().single().surface)
        assertEquals(1, workers.size)
        analyzer.close()
    }

    @Test
    fun relativeDictionaryUrlsResolveAgainstDocumentBase() = runTest {
        val subpathBase = "https://example.com/study/app/index.html"
        val cases = listOf(
            "./system.dic.gz" to "https://example.com/study/app/system.dic.gz",
            "assets/system.dic.gz" to "https://example.com/study/app/assets/system.dic.gz",
            "/dict/system.dic.gz" to "https://example.com/dict/system.dic.gz",
            "https://cdn.example.net/system.dic.gz" to "https://cdn.example.net/system.dic.gz",
        )

        for ((inputUrl, expectedResolved) in cases) {
            val workers = mutableListOf<FakeWorkerHandle>()
            val analyzer = WasmSudachiAnalyzer(
                dictionaryUrl = inputUrl,
                config = SudachiWebConfig(),
                workerFactory = { FakeWorkerHandle().also(workers::add) },
                timerScheduler = FakeTimerScheduler(),
                baseUrlProvider = { subpathBase },
            )
            analyzer.initialize()
            assertEquals("init:$expectedResolved:null:null", workers.single().sentMessages.single())
            analyzer.close()
        }
    }
}
