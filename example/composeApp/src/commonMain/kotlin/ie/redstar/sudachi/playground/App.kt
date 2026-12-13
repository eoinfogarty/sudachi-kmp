package ie.redstar.sudachi.playground

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import ie.redstar.sudachi.playground.theme.PlaygroundTheme

@Composable
fun PlaygroundApp(
    factory: AnalyzerFactory,
    appFontFamily: FontFamily = FontFamily.Default,
    emojiFontFamily: FontFamily? = null,
) {
    PlaygroundTheme(
        appFontFamily = appFontFamily,
        emojiFontFamily = emojiFontFamily,
    ) {
        Surface(modifier = Modifier.fillMaxSize()) {
            AnalyzerScreen(factory = factory)
        }
    }
}
