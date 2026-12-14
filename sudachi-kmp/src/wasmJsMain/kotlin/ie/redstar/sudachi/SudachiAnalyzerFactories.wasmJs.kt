package ie.redstar.sudachi

import ie.redstar.sudachi.internal.WasmSudachiAnalyzer

/** Loads a custom dictionary in a dedicated Web Worker on first analysis. */
fun SudachiAnalyzer.Companion.fromUrl(dictionaryUrl: String): SudachiAnalyzer {
    require(dictionaryUrl.isNotBlank()) { "dictionaryUrl must not be blank" }
    return WasmSudachiAnalyzer(dictionaryUrl)
}

internal actual suspend fun openDictionary(): SudachiAnalyzer = openPrepared(
    create = {
        WasmSudachiAnalyzer(
            dictionaryUrl = "system.dic.gz",
            config = SudachiWebConfig(
                expectedDictionaryBytes = DictionaryManifest.RAW_BYTES,
                opfsCacheName = DictionaryManifest.FILE_NAME,
            ),
        )
    },
    prepare = { it.initialize() },
)
