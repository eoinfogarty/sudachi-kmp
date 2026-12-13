package ie.redstar.sudachi.playground.sudachi

import ie.redstar.sudachi.Morpheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReadingFormatterTest {

    @Test
    fun katakanaToHiraganaConvertsStandardKatakanaAndPreservesOtherCharacters() {
        assertEquals("", katakanaToHiragana(""))
        assertEquals("かたかな", katakanaToHiragana("カタカナ"))
        assertEquals("たべ", katakanaToHiragana("タベ"))
        assertEquals("こっか", katakanaToHiragana("コッカ"))
        assertEquals("ぁゖ", katakanaToHiragana("ァヶ"))
        assertEquals("らーめん", katakanaToHiragana("ラーメン"))
        assertEquals("こーひー", katakanaToHiragana("コーヒー"))
        assertEquals("東京たわー123!😊あいう", katakanaToHiragana("東京タワー123!😊あいう"))
    }

    @Test
    fun containsKanjiDetectsUnifiedExtensionCompatibilityAndIterationMark() {
        assertTrue(containsKanji("猫"))
        assertTrue(containsKanji("国家公務員"))
        assertTrue(containsKanji("食べる"))
        assertTrue(containsKanji("\u3400"))
        assertTrue(containsKanji("\uF900"))
        assertTrue(containsKanji("人々"))
        assertTrue(containsKanji("々"))

        assertFalse(containsKanji(""))
        assertFalse(containsKanji("すもも"))
        assertFalse(containsKanji("カタカナ"))
        assertFalse(containsKanji("AI"))
        assertFalse(containsKanji("ＡＩ"))
        assertFalse(containsKanji("😊"))
        assertFalse(containsKanji("。"))
    }

    @Test
    fun displayReadingHidesNullBlankKanaFullWidthEmojiAndRedundantReadings() {
        assertNull(displayReading(morpheme("国家", reading = null)))
        assertNull(displayReading(morpheme("国家", reading = "")))
        assertNull(displayReading(morpheme("国家", reading = "   ")))
        assertNull(displayReading(morpheme("すもも", reading = "スモモ")))
        assertNull(displayReading(morpheme("カタカナ", reading = "カタカナ")))
        assertNull(displayReading(morpheme("ＡＩ", reading = "エーアイ")))
        assertNull(displayReading(morpheme("😊", reading = "キゴウ")))
        assertNull(displayReading(morpheme("猫", reading = "猫")))
    }

    @Test
    fun displayReadingConvertsKanjiReadingsToHiragana() {
        assertEquals("たべ", displayReading(morpheme("食べ", reading = "タベ")))
        assertEquals("こっか", displayReading(morpheme("国家", reading = "コッカ")))
        assertEquals("ひび", displayReading(morpheme("日々", reading = "ヒビ")))
    }

    private fun morpheme(surface: String, reading: String?): Morpheme = Morpheme(
        surface = surface,
        dictionaryForm = surface,
        reading = reading,
        normalizedForm = surface,
        partOfSpeech = listOf("名詞"),
        start = 0,
        endExclusive = surface.length,
        isOov = false,
    )
}
