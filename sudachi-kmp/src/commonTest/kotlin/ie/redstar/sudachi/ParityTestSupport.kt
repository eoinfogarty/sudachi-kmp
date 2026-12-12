package ie.redstar.sudachi

import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
internal data class ReferenceCase(
    val text: String,
    val tokens: List<ReferenceToken>,
)

@Serializable
internal data class ReferenceToken(
    val surface: String,
    val dictionaryForm: String,
    val reading: String? = null,
    val normalizedForm: String? = null,
    val partOfSpeech: List<String>,
    val start: Int,
    val endExclusive: Int,
    val isOov: Boolean,
)

private val parityJson = Json { ignoreUnknownKeys = true }

internal fun decodeReferenceCorpus(jsonText: String): List<ReferenceCase> {
    val reference = parityJson.decodeFromString<List<ReferenceCase>>(jsonText)
    assertEquals(30, reference.size, "Expected 30 reference corpus cases")
    return reference
}

internal suspend fun assertReferenceCorpus(
    analyzer: SudachiAnalyzer,
    reference: List<ReferenceCase>,
) {
    for (testCase in reference) {
        val actual = analyzer.analyze(testCase.text, SplitMode.B)
        assertEquals(
            testCase.tokens.size,
            actual.size,
            "Token count mismatch for '${testCase.text}'",
        )
        testCase.tokens.zip(actual).forEach { (expected, got) ->
            assertEquals(expected.surface, got.surface)
            assertEquals(expected.dictionaryForm, got.dictionaryForm)
            assertEquals(expected.reading, got.reading)
            assertEquals(expected.normalizedForm, got.normalizedForm)
            assertEquals(6, got.partOfSpeech.size)
            assertEquals(expected.partOfSpeech, got.partOfSpeech)
            assertEquals(expected.start, got.start)
            assertEquals(expected.endExclusive, got.endExclusive)
            assertEquals(expected.isOov, got.isOov)
            assertEquals(got.surface, testCase.text.substring(got.start, got.endExclusive))
        }
    }
}

internal suspend fun assertSplitModes(analyzer: SudachiAnalyzer) {
    val text = "国家公務員"
    val modeA = analyzer.analyze(text, SplitMode.A).map { it.surface }
    val modeB = analyzer.analyze(text, SplitMode.B).map { it.surface }
    val modeC = analyzer.analyze(text, SplitMode.C).map { it.surface }
    assertEquals(listOf("国家", "公務", "員"), modeA)
    assertEquals(listOf("国家", "公務員"), modeB)
    assertEquals(listOf("国家公務員"), modeC)
}

internal suspend fun assertAnalyzerContract(analyzer: SudachiAnalyzer, reference: List<ReferenceCase>) {
    analyzer.use {
        it.warmUp()
        assertTrue(it.analyze("").isEmpty())
        assertReferenceCorpus(it, reference)
        assertSplitModes(it)
        val text = "🍣を食べました。"
        val particle = it.analyze(text).first { token -> token.surface == "を" }
        assertEquals(2, particle.start)
        assertEquals(3, particle.endExclusive)
    }
    analyzer.close()
    assertFailsWith<SudachiException> { analyzer.warmUp() }
    assertFailsWith<SudachiException> { analyzer.analyze("猫") }
}
