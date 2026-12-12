package ie.redstar.sudachi.internal

import ie.redstar.sudachi.SudachiAnalyzer

internal expect fun createNativeAnalyzerFromPath(dictionaryPath: String): SudachiAnalyzer

internal expect fun createNativeAnalyzerFromBytes(dictionary: ByteArray): SudachiAnalyzer
