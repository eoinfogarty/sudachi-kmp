package ie.redstar.sudachi.playground

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel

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
