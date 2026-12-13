@file:OptIn(ExperimentalWasmJsInterop::class)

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
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.Promise
import kotlinx.coroutines.async
import kotlinx.coroutines.await
import kotlinx.coroutines.coroutineScope
import org.khronos.webgl.ArrayBuffer
import org.khronos.webgl.Int8Array
import org.khronos.webgl.toByteArray

private const val NOTO_SANS_JP_REGULAR_URL =
    "https://fonts.gstatic.com/s/notosansjp/v57/-F6jfjtqLzI2JPCgQBnw7HFyzSD-AsregP8VFBEj75s.ttf"
private const val NOTO_SANS_JP_SEMIBOLD_URL =
    "https://fonts.gstatic.com/s/notosansjp/v57/-F6jfjtqLzI2JPCgQBnw7HFyzSD-AsregP8VFM8k75s.ttf"
private const val NOTO_EMOJI_REGULAR_URL =
    "https://fonts.gstatic.com/s/notoemoji/v65/bMrnmSyK7YY-MEu6aWjPDs-ar6uWaGWuob-r0jwv.ttf"

@Composable
fun rememberWebFontFamily(): FontFamily {
    val fontFamilyResolver = LocalFontFamilyResolver.current
    var fontFamily by remember { mutableStateOf<FontFamily>(FontFamily.Default) }

    LaunchedEffect(fontFamilyResolver) {
        loadWebFontFamily(fontFamilyResolver)?.let { loaded ->
            fontFamily = loaded
        }
    }

    return fontFamily
}

private suspend fun loadWebFontFamily(fontFamilyResolver: FontFamily.Resolver): FontFamily? {
    val (jpRegular, jpSemiBold, emojiRegular) = coroutineScope {
        val regularDeferred = async { fetchFontBytes(NOTO_SANS_JP_REGULAR_URL) }
        val semiBoldDeferred = async { fetchFontBytes(NOTO_SANS_JP_SEMIBOLD_URL) }
        val emojiDeferred = async { fetchFontBytes(NOTO_EMOJI_REGULAR_URL) }
        Triple(regularDeferred.await(), semiBoldDeferred.await(), emojiDeferred.await())
    }
    if (jpRegular == null) {
        return null
    }

    val fonts = buildList {
        add(
            Font(
                identity = "NotoSansJP-Regular",
                data = jpRegular,
                weight = FontWeight.Normal,
                style = FontStyle.Normal,
            ),
        )
        jpSemiBold?.let { bytes ->
            add(
                Font(
                    identity = "NotoSansJP-SemiBold",
                    data = bytes,
                    weight = FontWeight.SemiBold,
                    style = FontStyle.Normal,
                ),
            )
        }
        emojiRegular?.let { bytes ->
            add(
                Font(
                    identity = "NotoEmoji-Regular",
                    data = bytes,
                    weight = FontWeight.Normal,
                    style = FontStyle.Normal,
                ),
            )
        }
    }
    val family = FontFamily(fonts)

    return try {
        fontFamilyResolver.preload(family)
        family
    } catch (_: IllegalStateException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }
}

private suspend fun fetchFontBytes(url: String): ByteArray? {
    val buffer = fetchFontBuffer(url).await<ArrayBuffer?>() ?: return null
    return Int8Array(buffer).toByteArray()
}

@JsFun(
    """
    (url) => {
      try {
        return fetch(url)
          .then((response) => (response.ok ? response.arrayBuffer() : null))
          .catch(() => null);
      } catch (_) {
        return Promise.resolve(null);
      }
    }
    """,
)
private external fun fetchFontBuffer(url: String): Promise<ArrayBuffer?>
