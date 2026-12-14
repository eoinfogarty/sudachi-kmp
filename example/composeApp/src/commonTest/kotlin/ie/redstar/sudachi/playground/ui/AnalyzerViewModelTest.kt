package ie.redstar.sudachi.playground.ui

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import ie.redstar.sudachi.Morpheme
import ie.redstar.sudachi.SplitMode
import ie.redstar.sudachi.SudachiAnalyzer
import ie.redstar.sudachi.SudachiException
import ie.redstar.sudachi.playground.sudachi.AnalyzerFactory
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class AnalyzerViewModelTest {

    @Test
    fun initialPrepareAnalyzesDefaultSentenceInModeBAndSelectsFirstToken() = runViewModelTest(
        createAnalyzer = { FakeAnalyzer(warmUpDelayMs = 50L) },
    ) { viewModel, _, _ ->
        assertEquals(EngineStatus.Preparing, viewModel.uiState.value.engineStatus)

        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(EngineStatus.Ready, state.engineStatus)
        assertEquals(DEFAULT_SENTENCE, state.input)
        assertEquals(SplitMode.B, state.selectedMode)
        val modeBTokens = assertNotNull(state.results[SplitMode.B])
        assertTrue(modeBTokens.isNotEmpty())
        assertEquals(TokenSelection(SplitMode.B, 0), state.selection)
        assertEquals(modeBTokens.first(), state.selectedMorpheme?.second)
    }

    @Test
    fun debounceCoalescesRapidInputChanges() = runViewModelTest(
        createAnalyzer = { FakeAnalyzer() },
    ) { viewModel, _, fake ->
        advanceUntilIdle()
        fake.analyzedCalls.clear()

        viewModel.onEvent(AnalyzerEvent.InputChanged("あ"))
        advanceTimeBy(100L)
        viewModel.onEvent(AnalyzerEvent.InputChanged("あい"))
        advanceTimeBy(100L)
        viewModel.onEvent(AnalyzerEvent.InputChanged("あいう"))

        advanceTimeBy(299L)
        runCurrent()
        assertTrue(fake.analyzedCalls.isEmpty())

        advanceTimeBy(1L)
        advanceUntilIdle()
        assertEquals(listOf("あいう" to SplitMode.B), fake.analyzedCalls)
    }

    @Test
    fun blankAndClearInputImmediatelyClearResultsWithoutCallingAnalyze() = runViewModelTest(
        createAnalyzer = { FakeAnalyzer() },
    ) { viewModel, _, fake ->
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.results.isEmpty())
        assertNotNull(viewModel.uiState.value.selection)
        fake.analyzedCalls.clear()

        viewModel.onEvent(AnalyzerEvent.InputChanged("   "))
        runCurrent()
        assertEquals(EngineStatus.Ready, viewModel.uiState.value.engineStatus)
        assertTrue(viewModel.uiState.value.results.isEmpty())
        assertNull(viewModel.uiState.value.selection)

        advanceUntilIdle()
        assertTrue(fake.analyzedCalls.isEmpty())

        viewModel.onEvent(AnalyzerEvent.ExampleSelected("猫"))
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.results.isEmpty())
        fake.analyzedCalls.clear()

        viewModel.onEvent(AnalyzerEvent.ClearInput)
        runCurrent()
        assertEquals("", viewModel.uiState.value.input)
        assertTrue(viewModel.uiState.value.results.isEmpty())
        assertNull(viewModel.uiState.value.selection)

        advanceUntilIdle()
        assertTrue(fake.analyzedCalls.isEmpty())
    }

    @Test
    fun staleSlowResultIsIgnoredAfterNewerEditCompletes() = runViewModelTest(
        createAnalyzer = {
            FakeAnalyzer().apply {
                onAnalyze = { text, mode ->
                    if (text == "古い") {
                        withContext(NonCancellable) { slowGate.await() }
                    }
                    defaultTokens(text, mode)
                }
            }
        },
    ) { viewModel, _, fake ->
        advanceUntilIdle()

        viewModel.onEvent(AnalyzerEvent.InputChanged("古い"))
        advanceTimeBy(DEFAULT_DEBOUNCE_MS)
        runCurrent()
        assertEquals(EngineStatus.Analysing, viewModel.uiState.value.engineStatus)

        viewModel.onEvent(AnalyzerEvent.InputChanged("新しい"))
        advanceTimeBy(DEFAULT_DEBOUNCE_MS)
        advanceUntilIdle()

        assertEquals(EngineStatus.Ready, viewModel.uiState.value.engineStatus)
        assertEquals("新しい", viewModel.uiState.value.results[SplitMode.B]?.first()?.surface)

        fake.slowGate.complete(Unit)
        advanceUntilIdle()

        assertEquals("新しい", viewModel.uiState.value.input)
        assertEquals("新しい", viewModel.uiState.value.results[SplitMode.B]?.first()?.surface)
        assertEquals(EngineStatus.Ready, viewModel.uiState.value.engineStatus)
    }

    @Test
    fun compareModesAnalyzesAllModesAndRestoresSelectedMode() = runViewModelTest(
        createAnalyzer = { FakeAnalyzer() },
    ) { viewModel, _, fake ->
        advanceUntilIdle()
        assertEquals(SplitMode.B, viewModel.uiState.value.selectedMode)
        fake.analyzedCalls.clear()

        viewModel.onEvent(AnalyzerEvent.CompareModesToggled(true))
        advanceUntilIdle()

        val compareState = viewModel.uiState.value
        assertTrue(compareState.compareModes)
        assertEquals(setOf(SplitMode.A, SplitMode.B, SplitMode.C), compareState.results.keys)
        assertEquals(
            listOf(
                DEFAULT_SENTENCE to SplitMode.A,
                DEFAULT_SENTENCE to SplitMode.B,
                DEFAULT_SENTENCE to SplitMode.C,
            ),
            fake.analyzedCalls,
        )

        viewModel.onEvent(AnalyzerEvent.TokenSelected(SplitMode.C, 1))
        assertEquals(TokenSelection(SplitMode.C, 1), viewModel.uiState.value.selection)
        assertEquals(SplitMode.C, viewModel.uiState.value.selectedMorpheme?.first)

        viewModel.onEvent(AnalyzerEvent.CompareModesToggled(false))
        val singleState = viewModel.uiState.value
        assertFalse(singleState.compareModes)
        assertEquals(SplitMode.B, singleState.selectedMode)
        assertEquals(setOf(SplitMode.B), singleState.results.keys)
        assertEquals(TokenSelection(SplitMode.B, 0), singleState.selection)
    }

    @Test
    fun prepareFailureSetsFailedAndRetryCreatesFreshAnalyzer() = runTest {
        val first = FakeAnalyzer(warmUpError = SudachiException("Dictionary missing"))
        val second = FakeAnalyzer(warmUpDelayMs = 50L)
        val created = mutableListOf<FakeAnalyzer>()
        var index = 0
        runViewModelTestWithFactory(
            factory = AnalyzerFactory {
                val next = if (index == 0) first else second
                index++
                created += next
                next
            },
        ) { viewModel, _ ->
            advanceUntilIdle()
            val failed = viewModel.uiState.value
            assertEquals(EngineStatus.Failed, failed.engineStatus)
            assertEquals("Dictionary missing", failed.errorMessage)
            assertTrue(first.isClosed)

            viewModel.onEvent(AnalyzerEvent.RetryClicked)
            runCurrent()
            assertEquals(EngineStatus.Preparing, viewModel.uiState.value.engineStatus)

            advanceUntilIdle()
            val recovered = viewModel.uiState.value
            assertEquals(EngineStatus.Ready, recovered.engineStatus)
            assertNull(recovered.errorMessage)
            assertFalse(recovered.results.isEmpty())
            assertFalse(second.isClosed)
            assertEquals(2, created.size)
        }
    }

    @Test
    fun analysisFailureAndRetryClosesPriorAnalyzer() = runTest {
        val first = FakeAnalyzer(analyzeError = SudachiException("Worker crashed"))
        val second = FakeAnalyzer()
        var index = 0
        runViewModelTestWithFactory(
            factory = AnalyzerFactory {
                val next = if (index == 0) first else second
                index++
                next
            },
        ) { viewModel, _ ->
            advanceUntilIdle()
            assertEquals(EngineStatus.Failed, viewModel.uiState.value.engineStatus)
            assertEquals("Worker crashed", viewModel.uiState.value.errorMessage)
            assertFalse(first.isClosed)

            viewModel.onEvent(AnalyzerEvent.RetryClicked)
            advanceUntilIdle()
            assertTrue(first.isClosed)
            assertFalse(second.isClosed)
            assertEquals(EngineStatus.Ready, viewModel.uiState.value.engineStatus)
        }
    }

    @Test
    fun clearingViewModelStoreClosesOwnedAnalyzer() = runViewModelTest(
        createAnalyzer = { FakeAnalyzer() },
    ) { _, store, fake ->
        advanceUntilIdle()
        assertFalse(fake.isClosed)

        store.clear()
        assertTrue(fake.isClosed)
    }

    private fun runViewModelTest(
        createAnalyzer: () -> FakeAnalyzer,
        block: suspend TestScope.(AnalyzerViewModel, ViewModelStore, FakeAnalyzer) -> Unit,
    ) = runTest {
        val fake = createAnalyzer()
        runViewModelTestWithFactory(
            factory = AnalyzerFactory { fake },
        ) { viewModel, store ->
            block(viewModel, store, fake)
        }
    }

    private suspend fun TestScope.runViewModelTestWithFactory(
        factory: AnalyzerFactory,
        block: suspend TestScope.(AnalyzerViewModel, ViewModelStore) -> Unit,
    ) {
        val dispatcher: TestDispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val store = ViewModelStore()
        try {
            val viewModel = ViewModelProvider.create(
                store = store,
                factory = viewModelFactory {
                    initializer {
                        AnalyzerViewModel(
                            factory = factory,
                            ioDispatcher = dispatcher,
                            debounceMs = DEFAULT_DEBOUNCE_MS,
                        )
                    }
                },
            )[AnalyzerViewModel::class]
            block(viewModel, store)
        } finally {
            store.clear()
            Dispatchers.resetMain()
        }
    }

    private class FakeAnalyzer(
        private val warmUpDelayMs: Long = 0L,
        private val analyzeDelayMs: Long = 0L,
        private val warmUpError: Throwable? = null,
        private val analyzeError: Throwable? = null,
    ) : SudachiAnalyzer {
        val analyzedCalls = mutableListOf<Pair<String, SplitMode>>()
        val slowGate = CompletableDeferred<Unit>()
        var isClosed = false
        var onAnalyze: (suspend (String, SplitMode) -> List<Morpheme>)? = null

        override suspend fun warmUp() {
            if (warmUpDelayMs > 0L) delay(warmUpDelayMs)
            warmUpError?.let { throw it }
        }

        override suspend fun analyze(text: String, mode: SplitMode): List<Morpheme> {
            analyzedCalls += text to mode
            if (analyzeDelayMs > 0L) delay(analyzeDelayMs)
            analyzeError?.let { throw it }
            return onAnalyze?.invoke(text, mode) ?: defaultTokens(text, mode)
        }

        override fun close() {
            isClosed = true
        }

        fun defaultTokens(text: String, mode: SplitMode): List<Morpheme> {
            if (text.isBlank()) return emptyList()
            return listOf(
                Morpheme(
                    surface = text,
                    dictionaryForm = text,
                    reading = "ダミー",
                    normalizedForm = text,
                    partOfSpeech = listOf("名詞", mode.name),
                    start = 0,
                    endExclusive = text.length,
                    isOov = false,
                ),
                Morpheme(
                    surface = "。",
                    dictionaryForm = "。",
                    reading = "。",
                    normalizedForm = "。",
                    partOfSpeech = listOf("補助記号"),
                    start = text.length,
                    endExclusive = text.length + 1,
                    isOov = false,
                ),
            )
        }
    }
}
