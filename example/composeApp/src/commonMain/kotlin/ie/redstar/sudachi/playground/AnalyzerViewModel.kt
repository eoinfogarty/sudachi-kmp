package ie.redstar.sudachi.playground

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ie.redstar.sudachi.Morpheme
import ie.redstar.sudachi.SplitMode
import ie.redstar.sudachi.SudachiAnalyzer
import ie.redstar.sudachi.SudachiException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

const val DEFAULT_DEBOUNCE_MS = 300L

private val COMPARE_MODES = listOf(SplitMode.A, SplitMode.B, SplitMode.C)

class AnalyzerViewModel(
    private val factory: AnalyzerFactory,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val debounceMs: Long = DEFAULT_DEBOUNCE_MS,
    isWebPlatform: Boolean = ie.redstar.sudachi.playground.isWebPlatform,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AnalyzerUiState(isWebPlatform = isWebPlatform))
    val uiState: StateFlow<AnalyzerUiState> = _uiState.asStateFlow()

    private var analyzer: SudachiAnalyzer? = null
    private var prepareJob: Job? = null
    private var analysisJob: Job? = null
    private var requestVersion: Long = 0L

    init {
        prepareEngine()
    }

    fun onEvent(event: AnalyzerEvent) {
        when (event) {
            is AnalyzerEvent.InputChanged -> handleInputChanged(event.text, immediate = false)
            is AnalyzerEvent.ExampleSelected -> handleInputChanged(event.text, immediate = true)
            is AnalyzerEvent.ModeSelected -> handleModeSelected(event.mode)
            is AnalyzerEvent.CompareModesToggled -> handleCompareToggled(event.enabled)
            is AnalyzerEvent.ShowReadingsToggled -> _uiState.update { it.copy(showReadings = event.enabled) }
            is AnalyzerEvent.ShowPartOfSpeechToggled -> _uiState.update { it.copy(showPartOfSpeech = event.enabled) }
            is AnalyzerEvent.TokenSelected -> _uiState.update { state ->
                val tokens = state.results[event.mode]
                if (tokens != null && event.index in tokens.indices) {
                    state.copy(selection = TokenSelection(event.mode, event.index))
                } else {
                    state
                }
            }
            is AnalyzerEvent.RetryClicked -> prepareEngine()
            is AnalyzerEvent.ClearInput -> handleInputChanged("", immediate = true)
        }
    }

    private fun prepareEngine() {
        prepareJob?.cancel()
        analysisJob?.cancel()
        requestVersion++
        closeAnalyzer(analyzer)
        analyzer = null
        _uiState.update {
            it.copy(
                engineStatus = EngineStatus.Preparing,
                errorMessage = null,
                results = emptyMap(),
                selection = null,
            )
        }
        prepareJob = viewModelScope.launch {
            var created: SudachiAnalyzer? = null
            try {
                val instance = withContext(ioDispatcher) { factory.create() }
                created = instance
                withContext(ioDispatcher) { instance.warmUp() }
                analyzer = instance
                created = null
                _uiState.update { it.copy(engineStatus = EngineStatus.Ready, errorMessage = null) }
                val currentInput = _uiState.value.input
                if (currentInput.isNotBlank()) {
                    scheduleAnalysis(currentInput, delayMs = 0L)
                }
            } catch (ce: CancellationException) {
                closeAnalyzer(created)
                throw ce
            } catch (e: SudachiException) {
                closeAnalyzer(created)
                onFailure(e)
            } catch (e: IllegalStateException) {
                closeAnalyzer(created)
                onFailure(e)
            } catch (e: IllegalArgumentException) {
                closeAnalyzer(created)
                onFailure(e)
            }
        }
    }

    private fun handleInputChanged(text: String, immediate: Boolean) {
        if (text.isBlank()) {
            analysisJob?.cancel()
            requestVersion++
            _uiState.update { state ->
                val nextStatus = if (state.engineStatus == EngineStatus.Analysing) {
                    EngineStatus.Ready
                } else {
                    state.engineStatus
                }
                state.copy(input = text, engineStatus = nextStatus, results = emptyMap(), selection = null)
            }
            return
        }
        _uiState.update { it.copy(input = text) }
        if (analyzer != null && _uiState.value.engineStatus != EngineStatus.Failed) {
            scheduleAnalysis(text, delayMs = if (immediate) 0L else debounceMs)
        }
    }

    private fun handleModeSelected(mode: SplitMode) {
        val hadPendingJob = analysisJob?.isActive == true
        _uiState.update { state ->
            val nextSelection = resolveSelection(state.results, mode, compareModes = false, state.selection)
            state.copy(selectedMode = mode, compareModes = false, selection = nextSelection)
        }
        val state = _uiState.value
        val needsAnalysis = hadPendingJob || state.results[mode] == null
        if (needsAnalysis && canAnalyze(state)) {
            scheduleAnalysis(state.input, delayMs = 0L)
        }
    }

    private fun handleCompareToggled(enabled: Boolean) {
        val hadPendingJob = analysisJob?.isActive == true
        _uiState.update { state ->
            val nextResults = if (enabled) {
                state.results
            } else {
                state.results[state.selectedMode]?.let { mapOf(state.selectedMode to it) } ?: emptyMap()
            }
            val nextSelection = resolveSelection(nextResults, state.selectedMode, enabled, state.selection)
            state.copy(compareModes = enabled, results = nextResults, selection = nextSelection)
        }
        val state = _uiState.value
        if (analyzer == null || state.engineStatus == EngineStatus.Failed || state.input.isBlank()) {
            return
        }
        if (enabled || hadPendingJob || state.results[state.selectedMode] == null) {
            scheduleAnalysis(state.input, delayMs = 0L)
        }
    }

    private fun scheduleAnalysis(text: String, delayMs: Long) {
        analysisJob?.cancel()
        val version = ++requestVersion
        analysisJob = viewModelScope.launch {
            if (delayMs > 0L) {
                delay(delayMs)
            }
            val snapshot = _uiState.value
            val activeAnalyzer = analyzer
            if (activeAnalyzer == null || isStaleRequest(version, text, snapshot)) {
                return@launch
            }
            val modes = if (snapshot.compareModes) COMPARE_MODES else listOf(snapshot.selectedMode)
            _uiState.update { current ->
                if (version == requestVersion && current.engineStatus != EngineStatus.Failed) {
                    current.copy(engineStatus = EngineStatus.Analysing, errorMessage = null)
                } else {
                    current
                }
            }
            runAnalysis(activeAnalyzer, text, modes, version)
        }
    }

    private suspend fun runAnalysis(
        activeAnalyzer: SudachiAnalyzer,
        capturedInput: String,
        modes: List<SplitMode>,
        version: Long,
    ) {
        try {
            val computed = withContext(ioDispatcher) {
                modes.associateWith { mode -> activeAnalyzer.analyze(capturedInput, mode) }
            }
            applyAnalysisResults(computed, capturedInput, version)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: SudachiException) {
            onFailure(e, version, capturedInput)
        } catch (e: IllegalStateException) {
            onFailure(e, version, capturedInput)
        } catch (e: IllegalArgumentException) {
            onFailure(e, version, capturedInput)
        }
    }

    private fun applyAnalysisResults(
        computed: Map<SplitMode, List<Morpheme>>,
        capturedInput: String,
        version: Long,
    ) {
        _uiState.update { current ->
            if (version != requestVersion ||
                current.input != capturedInput ||
                current.engineStatus == EngineStatus.Failed
            ) {
                return@update current
            }
            val nextSelection = resolveSelection(
                results = computed,
                selectedMode = current.selectedMode,
                compareModes = current.compareModes,
                currentSelection = current.selection,
            )
            current.copy(
                engineStatus = EngineStatus.Ready,
                results = computed,
                selection = nextSelection,
                errorMessage = null,
            )
        }
    }

    private fun onFailure(
        error: Throwable,
        version: Long? = null,
        capturedInput: String? = null,
    ) {
        val message = error.message?.takeIf { it.isNotBlank() } ?: "Sudachi analyzer failed"
        _uiState.update { current ->
            val stale = version != null && (version != requestVersion || current.input != capturedInput)
            if (stale) {
                current
            } else {
                current.copy(engineStatus = EngineStatus.Failed, errorMessage = message)
            }
        }
    }

    private fun resolveSelection(
        results: Map<SplitMode, List<Morpheme>>,
        selectedMode: SplitMode,
        compareModes: Boolean,
        currentSelection: TokenSelection?,
    ): TokenSelection? {
        val keepCurrent = currentSelection != null &&
            (compareModes || currentSelection.mode == selectedMode) &&
            currentSelection.index in (results[currentSelection.mode]?.indices ?: IntRange.EMPTY)
        if (keepCurrent) {
            return currentSelection
        }
        val fallbackMode = when {
            !results[selectedMode].isNullOrEmpty() -> selectedMode
            compareModes -> COMPARE_MODES.firstOrNull { !results[it].isNullOrEmpty() }
            else -> null
        }
        return fallbackMode?.let { TokenSelection(it, 0) }
    }

    private fun canAnalyze(state: AnalyzerUiState): Boolean =
        analyzer != null && state.engineStatus != EngineStatus.Failed && state.input.isNotBlank()

    private fun isStaleRequest(version: Long, text: String, snapshot: AnalyzerUiState): Boolean =
        version != requestVersion || snapshot.input != text || snapshot.engineStatus == EngineStatus.Failed

    private fun closeAnalyzer(target: SudachiAnalyzer?) {
        if (target == null) return
        try {
            target.close()
        } catch (_: SudachiException) {
            // Best-effort cleanup when closing an analyzer instance.
        } catch (_: IllegalStateException) {
            // Best-effort cleanup when closing an analyzer instance.
        }
    }

    override fun onCleared() {
        super.onCleared()
        closeAnalyzer(analyzer)
        analyzer = null
    }
}
