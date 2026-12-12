package ie.redstar.sudachi

import ie.redstar.sudachi.internal.createNativeAnalyzerFromBytes
import ie.redstar.sudachi.internal.createNativeAnalyzerFromPath

/**
 * Creates a [SudachiAnalyzer] backed by a memory-mapped dictionary file at [dictionaryPath].
 */
fun SudachiAnalyzer.Companion.fromPath(dictionaryPath: String): SudachiAnalyzer {
    require(dictionaryPath.isNotBlank()) { "dictionaryPath must not be blank" }
    return createNativeAnalyzerFromPath(dictionaryPath)
}

/**
 * Creates a [SudachiAnalyzer] backed by an in-memory [dictionary] byte array.
 */
fun SudachiAnalyzer.Companion.fromBytes(dictionary: ByteArray): SudachiAnalyzer {
    require(dictionary.isNotEmpty()) { "dictionary must not be empty" }
    return createNativeAnalyzerFromBytes(dictionary)
}
