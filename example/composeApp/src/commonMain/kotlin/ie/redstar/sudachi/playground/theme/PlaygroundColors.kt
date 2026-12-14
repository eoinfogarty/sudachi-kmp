package ie.redstar.sudachi.playground.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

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

internal val LightPlaygroundColors = PlaygroundColors(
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

internal val DarkPlaygroundColors = PlaygroundColors(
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

// Light palette — inspired by sudachi citrus green & warm stone/paper
private val PrimaryLight = Color(0xFF2B6A3E)
private val OnPrimaryLight = Color(0xFFFFFFFF)
private val PrimaryContainerLight = Color(0xFFCBEFCC)
private val OnPrimaryContainerLight = Color(0xFF0A2B14)

private val SecondaryLight = Color(0xFF4F6353)
private val OnSecondaryLight = Color(0xFFFFFFFF)
private val SecondaryContainerLight = Color(0xFFD2E8D4)
private val OnSecondaryContainerLight = Color(0xFF0D1F13)

private val TertiaryLight = Color(0xFF6B6529)
private val OnTertiaryLight = Color(0xFFFFFFFF)
private val TertiaryContainerLight = Color(0xFFF4EC9F)
private val OnTertiaryContainerLight = Color(0xFF221F00)

private val ErrorLight = Color(0xFFBA1A1A)
private val OnErrorLight = Color(0xFFFFFFFF)
private val ErrorContainerLight = Color(0xFFFFDAD6)
private val OnErrorContainerLight = Color(0xFF410002)

private val BackgroundLight = Color(0xFFF9F8F3)
private val OnBackgroundLight = Color(0xFF191C19)
private val SurfaceLight = Color(0xFFF9F8F3)
private val OnSurfaceLight = Color(0xFF191C19)
private val SurfaceVariantLight = Color(0xFFE3E4DA)
private val OnSurfaceVariantLight = Color(0xFF434842)
private val SurfaceContainerLowestLight = Color(0xFFFFFFFF)
private val SurfaceContainerLowLight = Color(0xFFF2F0E8)
private val SurfaceContainerLight = Color(0xFFECEAE0)
private val SurfaceContainerHighLight = Color(0xFFE6E4DA)
private val SurfaceContainerHighestLight = Color(0xFFE0DED4)
private val OutlineLight = Color(0xFF737971)
private val OutlineVariantLight = Color(0xFFC2C8BE)

// Dark palette — deep charcoal-olive surfaces with vibrant lime/citrus accents
private val PrimaryDark = Color(0xFF6FD08C)
private val OnPrimaryDark = Color(0xFF003919)
private val PrimaryContainerDark = Color(0xFF14522A)
private val OnPrimaryContainerDark = Color(0xFFCBEFCC)

private val SecondaryDark = Color(0xFFB6CCB8)
private val OnSecondaryDark = Color(0xFF223526)
private val SecondaryContainerDark = Color(0xFF384B3C)
private val OnSecondaryContainerDark = Color(0xFFD2E8D4)

private val TertiaryDark = Color(0xFFD7CF85)
private val OnTertiaryDark = Color(0xFF383400)
private val TertiaryContainerDark = Color(0xFF524C12)
private val OnTertiaryContainerDark = Color(0xFFF4EC9F)

private val ErrorDark = Color(0xFFFFB4AB)
private val OnErrorDark = Color(0xFF690005)
private val ErrorContainerDark = Color(0xFF93000A)
private val OnErrorContainerDark = Color(0xFFFFDAD6)

private val BackgroundDark = Color(0xFF131613)
private val OnBackgroundDark = Color(0xFFE1E3DE)
private val SurfaceDark = Color(0xFF131613)
private val OnSurfaceDark = Color(0xFFE1E3DE)
private val SurfaceVariantDark = Color(0xFF414941)
private val OnSurfaceVariantDark = Color(0xFFC2C8BE)
private val SurfaceContainerLowestDark = Color(0xFF0E110E)
private val SurfaceContainerLowDark = Color(0xFF1B1F1B)
private val SurfaceContainerDark = Color(0xFF1F241F)
private val SurfaceContainerHighDark = Color(0xFF292E29)
private val SurfaceContainerHighestDark = Color(0xFF343A34)
private val OutlineDark = Color(0xFF8C9289)
private val OutlineVariantDark = Color(0xFF424941)

val LightPlaygroundColorScheme = lightColorScheme(
    primary = PrimaryLight,
    onPrimary = OnPrimaryLight,
    primaryContainer = PrimaryContainerLight,
    onPrimaryContainer = OnPrimaryContainerLight,
    secondary = SecondaryLight,
    onSecondary = OnSecondaryLight,
    secondaryContainer = SecondaryContainerLight,
    onSecondaryContainer = OnSecondaryContainerLight,
    tertiary = TertiaryLight,
    onTertiary = OnTertiaryLight,
    tertiaryContainer = TertiaryContainerLight,
    onTertiaryContainer = OnTertiaryContainerLight,
    error = ErrorLight,
    onError = OnErrorLight,
    errorContainer = ErrorContainerLight,
    onErrorContainer = OnErrorContainerLight,
    background = BackgroundLight,
    onBackground = OnBackgroundLight,
    surface = SurfaceLight,
    onSurface = OnSurfaceLight,
    surfaceVariant = SurfaceVariantLight,
    onSurfaceVariant = OnSurfaceVariantLight,
    surfaceContainerLowest = SurfaceContainerLowestLight,
    surfaceContainerLow = SurfaceContainerLowLight,
    surfaceContainer = SurfaceContainerLight,
    surfaceContainerHigh = SurfaceContainerHighLight,
    surfaceContainerHighest = SurfaceContainerHighestLight,
    outline = OutlineLight,
    outlineVariant = OutlineVariantLight,
)

val DarkPlaygroundColorScheme = darkColorScheme(
    primary = PrimaryDark,
    onPrimary = OnPrimaryDark,
    primaryContainer = PrimaryContainerDark,
    onPrimaryContainer = OnPrimaryContainerDark,
    secondary = SecondaryDark,
    onSecondary = OnSecondaryDark,
    secondaryContainer = SecondaryContainerDark,
    onSecondaryContainer = OnSecondaryContainerDark,
    tertiary = TertiaryDark,
    onTertiary = OnTertiaryDark,
    tertiaryContainer = TertiaryContainerDark,
    onTertiaryContainer = OnTertiaryContainerDark,
    error = ErrorDark,
    onError = OnErrorDark,
    errorContainer = ErrorContainerDark,
    onErrorContainer = OnErrorContainerDark,
    background = BackgroundDark,
    onBackground = OnBackgroundDark,
    surface = SurfaceDark,
    onSurface = OnSurfaceDark,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = OnSurfaceVariantDark,
    surfaceContainerLowest = SurfaceContainerLowestDark,
    surfaceContainerLow = SurfaceContainerLowDark,
    surfaceContainer = SurfaceContainerDark,
    surfaceContainerHigh = SurfaceContainerHighDark,
    surfaceContainerHighest = SurfaceContainerHighestDark,
    outline = OutlineDark,
    outlineVariant = OutlineVariantDark,
)
