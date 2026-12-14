package ie.redstar.sudachi

/**
 * Metadata describing the bundled `sudachi.rs` engine and offset convention.
 */
object SudachiMetadata {
    const val ENGINE_NAME: String = "sudachi.rs"
    const val ENGINE_VERSION: String = "0.7.0"
    const val ENGINE_REVISION: String = "5de0410b6edfd428fc510cc9763440772e9619d5"
    /** SudachiDict core version expected by [SudachiAnalyzer.open]. */
    const val DICTIONARY_VERSION: String = DictionaryManifest.VERSION
    const val OFFSET_CONVENTION: String = "UTF-16 code-unit offsets"
}
