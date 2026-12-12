@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package ie.redstar.sudachi.internal

import ie.redstar.sudachi.SudachiAnalyzer
import ie.redstar.sudachi.SudachiException
import ie.redstar.sudachi.internal.cinterop.sudachi_engine_from_path
import ie.redstar.sudachi.internal.cinterop.sudachi_engine_new
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.usePinned

internal actual fun createNativeAnalyzerFromPath(dictionaryPath: String): SudachiAnalyzer {
    val engine = sudachi_engine_from_path(dictionaryPath)
        ?: throw SudachiException("Failed to load Sudachi dictionary from path '$dictionaryPath'")
    return IosSudachiAnalyzer(engine)
}

internal actual fun createNativeAnalyzerFromBytes(dictionary: ByteArray): SudachiAnalyzer {
    val engine = dictionary.usePinned { pinned ->
        sudachi_engine_new(pinned.addressOf(0).reinterpret(), dictionary.size.toULong())
    } ?: throw SudachiException("Failed to load Sudachi dictionary from bytes")
    return IosSudachiAnalyzer(engine)
}
