package ie.redstar.sudachi.playground

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    val factory = createWebAnalyzerFactory()
    ComposeViewport("composeApplication") {
        val fontFamily = rememberWebFontFamily()
        PlaygroundApp(
            factory = factory,
            appFontFamily = fontFamily,
        )
    }
}
