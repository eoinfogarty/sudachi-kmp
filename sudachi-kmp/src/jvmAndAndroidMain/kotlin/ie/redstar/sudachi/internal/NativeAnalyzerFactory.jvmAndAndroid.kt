package ie.redstar.sudachi.internal

import ie.redstar.sudachi.SudachiAnalyzer
import ie.redstar.sudachi.SudachiUnavailableException

internal actual fun createNativeAnalyzerFromPath(dictionaryPath: String): SudachiAnalyzer {
    SudachiNativeLoader.ensureLoaded()
    val handle = try {
        SudachiJni.createFromPath(dictionaryPath)
    } catch (error: UnsatisfiedLinkError) {
        throw SudachiUnavailableException("Sudachi JNI createFromPath entry point is unavailable", error)
    }
    if (handle == 0L) {
        throw SudachiUnavailableException("Failed to load Sudachi dictionary from path '$dictionaryPath'")
    }
    return JniSudachiAnalyzer(handle)
}

internal actual fun createNativeAnalyzerFromBytes(dictionary: ByteArray): SudachiAnalyzer {
    SudachiNativeLoader.ensureLoaded()
    val handle = try {
        SudachiJni.create(dictionary)
    } catch (error: UnsatisfiedLinkError) {
        throw SudachiUnavailableException("Sudachi JNI create entry point is unavailable", error)
    }
    if (handle == 0L) {
        throw SudachiUnavailableException("Failed to load Sudachi dictionary from bytes")
    }
    return JniSudachiAnalyzer(handle)
}
