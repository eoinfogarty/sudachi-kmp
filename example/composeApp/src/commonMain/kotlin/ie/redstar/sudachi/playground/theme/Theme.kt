package ie.redstar.sudachi.playground.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.text.font.FontFamily
import ie.redstar.sudachi.playground.generated.resources.Res
import ie.redstar.sudachi.playground.generated.resources.noto_emoji
import ie.redstar.sudachi.playground.ui.component.LocalEmojiFontFamily
import org.jetbrains.compose.resources.Font

@Composable
fun PlaygroundTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkPlaygroundColorScheme else LightPlaygroundColorScheme
    val playgroundColors = if (darkTheme) DarkPlaygroundColors else LightPlaygroundColors
    val typography = playgroundTypography()
    val emojiFontFamily = if (useBundledEmojiFont) {
        FontFamily(Font(Res.font.noto_emoji))
    } else {
        null
    }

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
