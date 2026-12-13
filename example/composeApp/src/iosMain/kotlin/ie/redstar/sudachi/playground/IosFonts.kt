@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package ie.redstar.sudachi.playground

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import kotlinx.cinterop.readBytes
import platform.Foundation.NSBundle
import platform.Foundation.NSData
import platform.Foundation.dataWithContentsOfFile

@Composable
fun rememberIosEmojiFontFamily(): FontFamily? {
    val fontFamilyResolver = LocalFontFamilyResolver.current
    var emojiFontFamily by remember { mutableStateOf<FontFamily?>(null) }

    LaunchedEffect(fontFamilyResolver) {
        val loaded = loadBundledEmojiFontFamily() ?: return@LaunchedEffect
        try {
            fontFamilyResolver.preload(loaded)
            emojiFontFamily = loaded
        } catch (_: IllegalStateException) {
            emojiFontFamily = null
        } catch (_: IllegalArgumentException) {
            emojiFontFamily = null
        }
    }

    return emojiFontFamily
}

private fun loadBundledEmojiFontFamily(): FontFamily? {
    val path = NSBundle.mainBundle.pathForResource("noto_emoji", ofType = "ttf")
    val data = path?.let { NSData.dataWithContentsOfFile(it) }
    val length = data?.length?.toInt() ?: 0
    val bytesPtr = data?.bytes
    if (bytesPtr == null || length <= 0) {
        return null
    }
    return FontFamily(
        Font(
            identity = "NotoEmoji-Regular",
            data = bytesPtr.readBytes(length),
            weight = FontWeight.Normal,
            style = FontStyle.Normal,
        ),
    )
}
