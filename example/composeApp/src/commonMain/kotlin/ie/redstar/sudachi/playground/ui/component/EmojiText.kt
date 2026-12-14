package ie.redstar.sudachi.playground.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.withStyle

val LocalEmojiFontFamily = staticCompositionLocalOf<FontFamily?> { null }

@Composable
fun rememberEmojiText(text: String): AnnotatedString {
    val emojiFontFamily = LocalEmojiFontFamily.current
    return remember(text, emojiFontFamily) {
        formatEmojiText(text, emojiFontFamily)
    }
}

fun formatEmojiText(
    text: String,
    emojiFontFamily: FontFamily?,
): AnnotatedString {
    if (emojiFontFamily == null || text.isEmpty()) {
        return AnnotatedString(text)
    }
    return buildAnnotatedString {
        var index = 0
        while (index < text.length) {
            val charCount = nextCodePointCharCount(text, index)
            val codePoint = readCodePoint(text, index, charCount)
            val chunk = text.substring(index, index + charCount)
            if (isEmojiCodePoint(codePoint)) {
                withStyle(SpanStyle(fontFamily = emojiFontFamily)) {
                    append(chunk)
                }
            } else {
                append(chunk)
            }
            index += charCount
        }
    }
}

// Material 3's String-based OutlinedTextField still requires VisualTransformation.
@Suppress("DEPRECATION")
class EmojiVisualTransformation(
    private val emojiFontFamily: FontFamily?,
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText = TransformedText(
        text = formatEmojiText(text.text, emojiFontFamily),
        offsetMapping = OffsetMapping.Identity,
    )
}

private fun nextCodePointCharCount(text: String, index: Int): Int {
    val high = text[index]
    val hasLow = high.isHighSurrogate() && index + 1 < text.length && text[index + 1].isLowSurrogate()
    return if (hasLow) 2 else 1
}

private fun readCodePoint(text: String, index: Int, charCount: Int): Int {
    if (charCount == 1) {
        return text[index].code
    }
    val high = text[index].code - 0xD800
    val low = text[index + 1].code - 0xDC00
    return (high shl 10) + low + 0x10000
}

private fun isEmojiCodePoint(codePoint: Int): Boolean =
    codePoint in 0x1F000..0x1FAFF || codePoint in 0x2600..0x27BF || isEmojiJoiner(codePoint)

private fun isEmojiJoiner(codePoint: Int): Boolean =
    codePoint == 0xFE0F || codePoint == 0x200D
