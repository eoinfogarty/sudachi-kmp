package ie.redstar.sudachi

import ie.redstar.sudachi.internal.SudachiWorkerHandle
import ie.redstar.sudachi.internal.TimerScheduler
import ie.redstar.sudachi.internal.WasmSudachiAnalyzer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class WasmSudachiApiTest {
    private class FakeWorkerHandle(
        private val onAnalyze: (text: String, mode: String) -> String = { text, _ ->
            """[{"surface":"$text","dictionaryForm":"$text","reading":"ネコ",""" +
                """"normalizedForm":"$text","partOfSpeech":["名詞"],"start":0,""" +
                """"endExclusive":${text.length},"isOov":false}]"""
        },
        private val failFirstInit: Boolean = false,
    ) : SudachiWorkerHandle {
        var terminated = false
        val sentMessages = mutableListOf<String>()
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
            if (failFirstInit) {
                onErr?.invoke("simulated worker crash")
            } else {
                onMsg?.invoke(id, null, null)
            }
        }

        override fun postAnalyze(id: Int, text: String, mode: String) {
            sentMessages.add("analyze:$text:$mode")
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
        )
        assertFalse(analyzer.isWorkerActive)
        assertEquals(0, spawns)

        analyzer.close()
        analyzer.close()
        assertTrue(analyzer.isClosed)
        assertFailsWith<SudachiException> { analyzer.warmUp() }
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
        )
        val analyzerB = WasmSudachiAnalyzer(
            dictionaryUrl = "./b.dic.gz",
            config = SudachiWebConfig(idleTimeoutMs = 50L),
            workerFactory = { FakeWorkerHandle().also(workersB::add) },
            timerScheduler = timers,
        )

        val tokensA = analyzerA.analyze("猫", SplitMode.C)
        assertEquals("猫", tokensA.single().surface)
        assertEquals(1, workersA.size)
        assertEquals("init:./a.dic.gz:100:cache-a", workersA[0].sentMessages[0])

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
        )

        assertFailsWith<SudachiException> { analyzer.warmUp() }
        assertTrue(workers[0].terminated)
        assertFalse(analyzer.isWorkerActive)

        val recovered = analyzer.analyze("猫")
        assertEquals("猫", recovered.single().surface)
        assertEquals(2, workers.size)
        analyzer.close()
    }
}
