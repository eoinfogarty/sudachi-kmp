package ie.redstar.sudachi.playground

import androidx.compose.ui.window.ComposeUIViewController
import ie.redstar.sudachi.playground.sudachi.createIosAnalyzerFactory
import platform.UIKit.UIViewController

fun mainViewController(): UIViewController = ComposeUIViewController {
    PlaygroundApp(
        factory = createIosAnalyzerFactory(),
    )
}
