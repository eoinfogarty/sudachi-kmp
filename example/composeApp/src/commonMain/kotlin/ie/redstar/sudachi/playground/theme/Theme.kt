package ie.redstar.sudachi.playground.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import ie.redstar.sudachi.playground.component.LocalEmojiFontFamily

@Immutable
data class PlaygroundColors(
    val oovContainer: Color,
    val oovOnContainer: Color,
    val oovBorder: Color,
    val tokenHoverContainer: Color,
    val codeContainer: Color,
    val codeOnContainer: Color,
    val nullValue: Color,
    val readyContainer: Color,
    val readyOnContainer: Color,
)

private val LightPlaygroundColors = PlaygroundColors(
    oovContainer = Color(0xFFFFF1DB),
    oovOnContainer = Color(0xFF5D3A00),
    oovBorder = Color(0xFFD68910),
    tokenHoverContainer = Color(0xFFE6EFE5),
    codeContainer = Color(0xFFEEECE4),
    codeOnContainer = Color(0xFF1C2D20),
    nullValue = Color(0xFF737971),
    readyContainer = Color(0xFFDAF2DE),
    readyOnContainer = Color(0xFF144B25),
)

private val DarkPlaygroundColors = PlaygroundColors(
    oovContainer = Color(0xFF3E2B0E),
    oovOnContainer = Color(0xFFFFD8A1),
    oovBorder = Color(0xFFF0A83C),
    tokenHoverContainer = Color(0xFF233226),
    codeContainer = Color(0xFF232823),
    codeOnContainer = Color(0xFFCBEFCC),
    nullValue = Color(0xFF9AA198),
    readyContainer = Color(0xFF164324),
    readyOnContainer = Color(0xFFA9E9BA),
)

val LocalPlaygroundColors = staticCompositionLocalOf { LightPlaygroundColors }

object PlaygroundThemeDefaults {
    val colors: PlaygroundColors
        @Composable
        get() = LocalPlaygroundColors.current
}

@Composable
fun PlaygroundTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    appFontFamily: FontFamily = FontFamily.Default,
    emojiFontFamily: FontFamily? = null,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkPlaygroundColorScheme else LightPlaygroundColorScheme
    val playgroundColors = if (darkTheme) DarkPlaygroundColors else LightPlaygroundColors
    val typography = playgroundTypography(appFontFamily)

    CompositionLocalProvider(
        LocalPlaygroundColors provides playgroundColors,
        LocalEmojiFontFamily provides emojiFontFamily,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            content = content,
        )
    }
}
