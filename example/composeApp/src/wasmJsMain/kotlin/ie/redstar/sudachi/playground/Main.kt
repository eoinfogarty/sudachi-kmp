package ie.redstar.sudachi.playground

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import ie.redstar.sudachi.playground.sudachi.createWebAnalyzerFactory

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    val factory = createWebAnalyzerFactory()
    ComposeViewport("composeApplication") {
        PlaygroundApp(
            factory = factory,
        )
    }
}
