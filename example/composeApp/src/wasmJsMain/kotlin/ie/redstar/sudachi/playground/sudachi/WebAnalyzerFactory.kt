package ie.redstar.sudachi.playground.sudachi

import ie.redstar.sudachi.SudachiAnalyzer
import ie.redstar.sudachi.SudachiWebConfig
import ie.redstar.sudachi.fromUrl

fun createWebAnalyzerFactory(): AnalyzerFactory = AnalyzerFactory {
    SudachiAnalyzer.fromUrl(
        dictionaryUrl = "./system.dic.gz",
        config = SudachiWebConfig(
            expectedDictionaryBytes = DictionaryManifest.RAW_BYTES,
            opfsCacheName = DictionaryManifest.OPFS_CACHE_NAME,
        ),
    )
}
