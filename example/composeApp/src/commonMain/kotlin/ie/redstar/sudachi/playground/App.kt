package ie.redstar.sudachi.playground

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import ie.redstar.sudachi.playground.sudachi.AnalyzerFactory
import ie.redstar.sudachi.playground.theme.PlaygroundTheme
import ie.redstar.sudachi.playground.ui.AnalyzerScreen

@Composable
fun PlaygroundApp(
    factory: AnalyzerFactory,
) {
    PlaygroundTheme {
        Surface(modifier = Modifier.fillMaxSize()) {
            AnalyzerScreen(factory = factory)
        }
    }
}
