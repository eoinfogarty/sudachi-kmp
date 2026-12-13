package ie.redstar.sudachi.playground

import androidx.compose.ui.window.ComposeUIViewController
import platform.UIKit.UIViewController

fun mainViewController(): UIViewController = ComposeUIViewController {
    val emojiFontFamily = rememberIosEmojiFontFamily()
    PlaygroundApp(
        factory = createIosAnalyzerFactory(),
        emojiFontFamily = emojiFontFamily,
    )
}
