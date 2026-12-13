package ie.redstar.sudachi.playground.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.window.core.layout.WindowSizeClass
import ie.redstar.sudachi.playground.sudachi.AnalyzerFactory
import ie.redstar.sudachi.playground.ui.component.InputSection
import ie.redstar.sudachi.playground.ui.component.ModeControlBar
import ie.redstar.sudachi.playground.ui.component.StatusBanner
import ie.redstar.sudachi.playground.ui.component.TokenFlowPanel
import ie.redstar.sudachi.playground.ui.component.TokenInspector

@Composable
fun AnalyzerScreen(
    factory: AnalyzerFactory,
    modifier: Modifier = Modifier,
) {
    val viewModel: AnalyzerViewModel = viewModel(
        key = "sudachi-playground-analyzer",
    ) {
        AnalyzerViewModel(factory = factory)
    }
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    AnalyzerContent(
        state = state,
        onEvent = viewModel::onEvent,
        modifier = modifier,
    )
}

@Composable
fun AnalyzerContent(
    state: AnalyzerUiState,
    onEvent: (AnalyzerEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val windowSizeClass = currentWindowAdaptiveInfoV2().windowSizeClass
    val isExpanded = windowSizeClass.isWidthAtLeastBreakpoint(
        WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND,
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .imePadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        val horizontalPadding = if (isExpanded) 24.dp else 16.dp
        val verticalPadding = if (isExpanded) 20.dp else 16.dp

        Column(
            modifier = Modifier
                .widthIn(max = 1280.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = horizontalPadding, vertical = verticalPadding),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            PlaygroundHeader(state = state, onEvent = onEvent)

            InputSection(
                input = state.input,
                onEvent = onEvent,
            )

            ModeControlBar(
                selectedMode = state.selectedMode,
                compareModes = state.compareModes,
                showReadings = state.showReadings,
                showPartOfSpeech = state.showPartOfSpeech,
                onEvent = onEvent,
            )

            ResultsWorkspace(
                state = state,
                isExpanded = isExpanded,
                onEvent = onEvent,
            )
        }
    }
}

@Composable
private fun PlaygroundHeader(
    state: AnalyzerUiState,
    onEvent: (AnalyzerEvent) -> Unit,
) {
    val isCompactStatus = state.engineStatus == EngineStatus.Ready ||
        state.engineStatus == EngineStatus.Analysing

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "Sudachi Playground",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Japanese morphological analysis powered by sudachi-kmp",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (isCompactStatus) {
                StatusBanner(
                    engineStatus = state.engineStatus,
                    errorMessage = state.errorMessage,
                    onRetry = { onEvent(AnalyzerEvent.RetryClicked) },
                )
            }
        }
        if (!isCompactStatus) {
            StatusBanner(
                engineStatus = state.engineStatus,
                errorMessage = state.errorMessage,
                onRetry = { onEvent(AnalyzerEvent.RetryClicked) },
            )
        }
    }
}

@Composable
private fun ResultsWorkspace(
    state: AnalyzerUiState,
    isExpanded: Boolean,
    onEvent: (AnalyzerEvent) -> Unit,
) {
    val hasTokens = state.results.values.any { it.isNotEmpty() }

    if (isExpanded) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalAlignment = Alignment.Top,
        ) {
            TokenFlowPanel(
                input = state.input,
                selectedMode = state.selectedMode,
                compareModes = state.compareModes,
                showReadings = state.showReadings,
                showPartOfSpeech = state.showPartOfSpeech,
                results = state.results,
                selection = state.selection,
                engineStatus = state.engineStatus,
                onTokenSelected = { mode, index ->
                    onEvent(AnalyzerEvent.TokenSelected(mode, index))
                },
                modifier = Modifier.weight(1.3f),
            )
            TokenInspector(
                selectedMorpheme = state.selectedMorpheme,
                compareModes = state.compareModes,
                hasTokens = hasTokens,
                modifier = Modifier.weight(1f),
            )
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            TokenFlowPanel(
                input = state.input,
                selectedMode = state.selectedMode,
                compareModes = state.compareModes,
                showReadings = state.showReadings,
                showPartOfSpeech = state.showPartOfSpeech,
                results = state.results,
                selection = state.selection,
                engineStatus = state.engineStatus,
                onTokenSelected = { mode, index ->
                    onEvent(AnalyzerEvent.TokenSelected(mode, index))
                },
            )
            TokenInspector(
                selectedMorpheme = state.selectedMorpheme,
                compareModes = state.compareModes,
                hasTokens = hasTokens,
            )
        }
    }
}
