package ie.redstar.sudachi.internal

import ie.redstar.sudachi.Morpheme
import ie.redstar.sudachi.SplitMode
import ie.redstar.sudachi.SudachiAnalyzer
import ie.redstar.sudachi.SudachiUnavailableException
import java.util.concurrent.locks.ReentrantReadWriteLock
import kotlin.concurrent.read
import kotlin.concurrent.write

internal class JniSudachiAnalyzer(
    private var handle: Long,
) : SudachiAnalyzer {
    private val lock = ReentrantReadWriteLock()

    override suspend fun analyze(text: String, mode: SplitMode): List<Morpheme> {
        lock.read {
            val activeHandle = handle
            if (activeHandle == 0L) {
                throw SudachiUnavailableException("SudachiAnalyzer is closed")
            }
            if (text.isEmpty()) {
                return emptyList()
            }
            val payload = try {
                SudachiJni.analyzeMode(activeHandle, text, mode.toNativeByte())
            } catch (error: UnsatisfiedLinkError) {
                throw SudachiUnavailableException("Sudachi JNI analyze entry point is unavailable", error)
            }
            return decodeMorphemes(payload)
        }
    }

    override suspend fun warmUp() {
        lock.read {
            if (handle == 0L) {
                throw SudachiUnavailableException("SudachiAnalyzer is closed")
            }
        }
    }

    override fun close() {
        lock.write {
            val activeHandle = handle
            if (activeHandle != 0L) {
                handle = 0L
                SudachiJni.free(activeHandle)
            }
        }
    }

    private fun SplitMode.toNativeByte(): Byte = when (this) {
        SplitMode.A -> 'A'.code.toByte()
        SplitMode.B -> 'B'.code.toByte()
        SplitMode.C -> 'C'.code.toByte()
    }
}
