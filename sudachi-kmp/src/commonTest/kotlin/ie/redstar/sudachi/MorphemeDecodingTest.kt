package ie.redstar.sudachi

import ie.redstar.sudachi.internal.decodeMorphemes
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MorphemeDecodingTest {
    @Test
    fun metadataMatchesPinnedUpstreamEngine() {
        assertEquals("sudachi.rs", SudachiMetadata.ENGINE_NAME)
        assertEquals("0.7.0", SudachiMetadata.ENGINE_VERSION)
        assertEquals("5de0410b6edfd428fc510cc9763440772e9619d5", SudachiMetadata.ENGINE_REVISION)
        assertEquals("UTF-16 code-unit offsets", SudachiMetadata.OFFSET_CONVENTION)
    }

    @Test
    fun splitModesContainAllThreeModes() {
        assertEquals(listOf(SplitMode.A, SplitMode.B, SplitMode.C), SplitMode.entries)
    }

    @Test
    fun morphemeRejectsInvalidOffsets() {
        assertFailsWith<IllegalArgumentException> {
            Morpheme("猫", "猫", "ネコ", "猫", emptyList(), start = -1, endExclusive = 1, isOov = false)
        }
        assertFailsWith<IllegalArgumentException> {
            Morpheme("猫", "猫", "ネコ", "猫", emptyList(), start = 2, endExclusive = 1, isOov = false)
        }
    }

    @Test
    fun decodeMorphemesParsesFullAndNullableFields() {
        val json = """
            [
              {
                "surface": "食べ",
                "dictionaryForm": "食べる",
                "reading": "タベ",
                "normalizedForm": "食べる",
                "partOfSpeech": ["動詞", "一般", "*", "*", "下一段-バ行", "連用形-一般"],
                "start": 0,
                "endExclusive": 2,
                "isOov": false
              },
              {
                "surface": "😊",
                "dictionaryForm": "😊",
                "reading": null,
                "normalizedForm": null,
                "partOfSpeech": ["補助記号", "一般", "*", "*", "*", "*"],
                "start": 2,
                "endExclusive": 4,
                "isOov": true
              }
            ]
        """.trimIndent()

        val result = decodeMorphemes(json)
        assertEquals(2, result.size)
        assertEquals("食べる", result[0].dictionaryForm)
        assertEquals("タベ", result[0].reading)
        assertEquals(6, result[0].partOfSpeech.size)
        assertNull(result[1].reading)
        assertNull(result[1].normalizedForm)
        assertTrue(result[1].isOov)
        assertEquals(2, result[1].start)
        assertEquals(4, result[1].endExclusive)
    }

    @Test
    fun decodeMorphemesSurfacesErrorsAsUnavailable() {
        val error = assertFailsWith<SudachiUnavailableException> {
            decodeMorphemes("""{"error":"dictionary missing"}""")
        }
        assertTrue(error.message.orEmpty().contains("dictionary missing"))

        assertFailsWith<SudachiUnavailableException> {
            decodeMorphemes("{not valid json")
        }
    }
}
