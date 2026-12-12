package ie.redstar.sudachi.internal

import ie.redstar.sudachi.Morpheme
import ie.redstar.sudachi.SudachiUnavailableException
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

private val sudachiJson = Json {
    ignoreUnknownKeys = true
}

@Serializable
internal data class MorphemeDto(
    val surface: String,
    val dictionaryForm: String,
    val reading: String? = null,
    val normalizedForm: String? = null,
    val partOfSpeech: List<String>,
    val start: Int,
    val endExclusive: Int,
    val isOov: Boolean,
) {
    fun toMorpheme(): Morpheme = Morpheme(
        surface = surface,
        dictionaryForm = dictionaryForm,
        reading = reading,
        normalizedForm = normalizedForm,
        partOfSpeech = partOfSpeech,
        start = start,
        endExclusive = endExclusive,
        isOov = isOov,
    )
}

internal fun decodeMorphemes(payload: String): List<Morpheme> = try {
    sudachiJson.decodeFromString<List<MorphemeDto>>(payload).map(MorphemeDto::toMorpheme)
} catch (exception: SerializationException) {
    val error = runCatching {
        (sudachiJson.parseToJsonElement(payload) as? JsonObject)
            ?.get("error")
            ?.toString()
    }.getOrNull()
    if (error != null) {
        throw SudachiUnavailableException("Sudachi analysis failed: $error", exception)
    }
    throw SudachiUnavailableException("Invalid Sudachi bridge response", exception)
}
