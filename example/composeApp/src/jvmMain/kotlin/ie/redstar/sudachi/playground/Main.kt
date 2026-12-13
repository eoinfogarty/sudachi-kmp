package ie.redstar.sudachi.playground

import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import ie.redstar.sudachi.playground.sudachi.createDesktopAnalyzerFactory

fun main() {
    val factory = createDesktopAnalyzerFactory()
    application {
        val windowState = rememberWindowState(width = 1120.dp, height = 780.dp)
        Window(
            onCloseRequest = ::exitApplication,
            state = windowState,
            title = "Sudachi Playground",
        ) {
            PlaygroundApp(factory = factory)
        }
    }
}
