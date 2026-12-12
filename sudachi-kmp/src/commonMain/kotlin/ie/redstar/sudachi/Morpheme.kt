package ie.redstar.sudachi

/**
 * A morphological token returned by [SudachiAnalyzer].
 *
 * [start] and [endExclusive] are UTF-16 code-unit offsets matching Kotlin [String] indexing.
 * [reading] and [normalizedForm] are nullable because out-of-vocabulary tokens may omit them.
 */
data class Morpheme(
    val surface: String,
    val dictionaryForm: String,
    val reading: String?,
    val normalizedForm: String?,
    val partOfSpeech: List<String>,
    val start: Int,
    val endExclusive: Int,
    val isOov: Boolean,
) {
    init {
        require(start >= 0) { "start must be non-negative" }
        require(endExclusive >= start) { "endExclusive must not precede start" }
    }
}
