package ie.redstar.sudachi.playground.sudachi

import ie.redstar.sudachi.Morpheme

private const val KATAKANA_TO_HIRAGANA_OFFSET = 0x60

fun katakanaToHiragana(text: String): String {
    if (text.isEmpty()) return text
    val builder = StringBuilder(text.length)
    for (ch in text) {
        if (ch in '\u30A1'..'\u30F6') {
            builder.append((ch.code - KATAKANA_TO_HIRAGANA_OFFSET).toChar())
        } else {
            builder.append(ch)
        }
    }
    return builder.toString()
}

fun containsKanji(text: String): Boolean = text.any { ch ->
    ch in '\u4E00'..'\u9FFF' ||
        ch in '\u3400'..'\u34BF' ||
        ch in '\uF900'..'\uFAFF' ||
        ch == '\u3005'
}

fun displayReading(morpheme: Morpheme): String? {
    val rawReading = morpheme.reading
    if (rawReading.isNullOrBlank() || !containsKanji(morpheme.surface)) {
        return null
    }
    val hiraganaReading = katakanaToHiragana(rawReading)
    return if (hiraganaReading == katakanaToHiragana(morpheme.surface)) {
        null
    } else {
        hiraganaReading
    }
}
