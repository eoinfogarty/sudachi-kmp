package ie.redstar.sudachi.playground

import ie.redstar.sudachi.Morpheme
import ie.redstar.sudachi.SplitMode

enum class EngineStatus {
    Preparing,
    Ready,
    Analysing,
    Failed,
}

data class TokenSelection(
    val mode: SplitMode,
    val index: Int,
)

data class AnalyzerUiState(
    val engineStatus: EngineStatus = EngineStatus.Preparing,
    val input: String = DEFAULT_SENTENCE,
    val selectedMode: SplitMode = SplitMode.B,
    val compareModes: Boolean = false,
    val showReadings: Boolean = true,
    val showPartOfSpeech: Boolean = true,
    val results: Map<SplitMode, List<Morpheme>> = emptyMap(),
    val selection: TokenSelection? = null,
    val errorMessage: String? = null,
    val isWebPlatform: Boolean = false,
) {
    val selectedMorpheme: Pair<SplitMode, Morpheme>?
        get() {
            val current = selection ?: return null
            val morpheme = results[current.mode]?.getOrNull(current.index) ?: return null
            return current.mode to morpheme
        }
}

sealed interface AnalyzerEvent {
    data class InputChanged(val text: String) : AnalyzerEvent
    data class ExampleSelected(val text: String) : AnalyzerEvent
    data class ModeSelected(val mode: SplitMode) : AnalyzerEvent
    data class CompareModesToggled(val enabled: Boolean) : AnalyzerEvent
    data class ShowReadingsToggled(val enabled: Boolean) : AnalyzerEvent
    data class ShowPartOfSpeechToggled(val enabled: Boolean) : AnalyzerEvent
    data class TokenSelected(val mode: SplitMode, val index: Int) : AnalyzerEvent
    data object RetryClicked : AnalyzerEvent
    data object ClearInput : AnalyzerEvent
}
