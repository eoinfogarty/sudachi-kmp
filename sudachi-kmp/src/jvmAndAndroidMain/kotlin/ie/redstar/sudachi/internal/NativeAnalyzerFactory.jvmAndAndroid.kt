package ie.redstar.sudachi.internal

import ie.redstar.sudachi.SudachiAnalyzer
import ie.redstar.sudachi.SudachiException

internal actual fun createNativeAnalyzerFromPath(dictionaryPath: String): SudachiAnalyzer {
    SudachiNativeLoader.ensureLoaded()
    val handle = try {
        SudachiJni.nativeCreateFromPath(dictionaryPath)
    } catch (error: UnsatisfiedLinkError) {
        throw SudachiException("Sudachi JNI createFromPath entry point is unavailable", error)
    }
    if (handle == 0L) {
        throw SudachiException("Failed to load Sudachi dictionary from path '$dictionaryPath'")
    }
    return JniSudachiAnalyzer(handle)
}

internal actual fun createNativeAnalyzerFromBytes(dictionary: ByteArray): SudachiAnalyzer {
    SudachiNativeLoader.ensureLoaded()
    val handle = try {
        SudachiJni.nativeCreate(dictionary)
    } catch (error: UnsatisfiedLinkError) {
        throw SudachiException("Sudachi JNI create entry point is unavailable", error)
    }
    if (handle == 0L) {
        throw SudachiException("Failed to load Sudachi dictionary from bytes")
    }
    return JniSudachiAnalyzer(handle)
}
