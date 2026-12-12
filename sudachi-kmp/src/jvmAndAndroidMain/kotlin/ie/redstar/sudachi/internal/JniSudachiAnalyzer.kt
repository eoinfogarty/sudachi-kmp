package ie.redstar.sudachi.internal

import ie.redstar.sudachi.Morpheme
import ie.redstar.sudachi.SplitMode
import ie.redstar.sudachi.SudachiAnalyzer
import ie.redstar.sudachi.SudachiException
import java.util.concurrent.locks.ReentrantReadWriteLock
import kotlin.concurrent.read
import kotlin.concurrent.write

internal class JniSudachiAnalyzer(
    private var handle: Long,
) : SudachiAnalyzer {
    private val lock = ReentrantReadWriteLock()

    override suspend fun analyze(text: String, mode: SplitMode): List<Morpheme> {
        lock.read {
            val activeHandle = requireHandle()
            if (text.isEmpty()) {
                return emptyList()
            }
            val payload = try {
                SudachiJni.nativeAnalyzeMode(activeHandle, text, mode.toNativeByte())
            } catch (error: UnsatisfiedLinkError) {
                throw SudachiException("Sudachi JNI analyze entry point is unavailable", error)
            } ?: throw SudachiException("Sudachi analysis failed")
            return decodeMorphemes(payload)
        }
    }

    override suspend fun warmUp() {
        lock.read {
            requireHandle()
        }
    }

    private fun requireHandle(): Long {
        val activeHandle = handle
        if (activeHandle == 0L) {
            throw SudachiException("SudachiAnalyzer is closed")
        }
        return activeHandle
    }

    override fun close() {
        lock.write {
            val activeHandle = handle
            if (activeHandle != 0L) {
                handle = 0L
                SudachiJni.nativeFree(activeHandle)
            }
        }
    }

    private fun SplitMode.toNativeByte(): Byte = when (this) {
        SplitMode.A -> 'A'.code.toByte()
        SplitMode.B -> 'B'.code.toByte()
        SplitMode.C -> 'C'.code.toByte()
    }
}
