package ie.redstar.sudachi.playground.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

fun playgroundTypography(appFontFamily: FontFamily): Typography {
    val base = Typography()
    return Typography(
        displayLarge = base.displayLarge.copy(fontFamily = appFontFamily),
        displayMedium = base.displayMedium.copy(fontFamily = appFontFamily),
        displaySmall = base.displaySmall.copy(fontFamily = appFontFamily),
        headlineLarge = base.headlineLarge.copy(fontFamily = appFontFamily),
        headlineMedium = base.headlineMedium.copy(fontFamily = appFontFamily),
        headlineSmall = base.headlineSmall.copy(fontFamily = appFontFamily, fontWeight = FontWeight.SemiBold),
        titleLarge = base.titleLarge.copy(fontFamily = appFontFamily, fontWeight = FontWeight.SemiBold),
        titleMedium = base.titleMedium.copy(fontFamily = appFontFamily, fontWeight = FontWeight.Medium),
        titleSmall = base.titleSmall.copy(fontFamily = appFontFamily, fontWeight = FontWeight.Medium),
        bodyLarge = base.bodyLarge.copy(fontFamily = appFontFamily),
        bodyMedium = base.bodyMedium.copy(fontFamily = appFontFamily),
        bodySmall = base.bodySmall.copy(fontFamily = appFontFamily),
        labelLarge = base.labelLarge.copy(fontFamily = appFontFamily),
        labelMedium = base.labelMedium.copy(fontFamily = appFontFamily),
        labelSmall = base.labelSmall.copy(fontFamily = appFontFamily),
    )
}

object PlaygroundMonoTypography {
    val propertyName = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.sp,
    )

    val propertyValue = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.sp,
    )

    val nullValue = propertyValue.copy(
        fontStyle = FontStyle.Italic,
    )

    val badge = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.SemiBold,
        fontSize = 10.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.2.sp,
    )
}
