package ie.redstar.sudachi

import ie.redstar.sudachi.internal.WasmSudachiAnalyzer

/**
 * Creates a lazy browser [SudachiAnalyzer] that fetches a Sudachi dictionary from [dictionaryUrl]
 * inside a dedicated Web Worker on first [SudachiAnalyzer.warmUp] or [SudachiAnalyzer.analyze].
 */
fun SudachiAnalyzer.Companion.fromUrl(
    dictionaryUrl: String,
    config: SudachiWebConfig = SudachiWebConfig(),
): SudachiAnalyzer {
    require(dictionaryUrl.isNotBlank()) { "dictionaryUrl must not be blank" }
    return WasmSudachiAnalyzer(
        dictionaryUrl = dictionaryUrl,
        config = config,
    )
}
