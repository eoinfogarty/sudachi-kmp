@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package ie.redstar.sudachi.internal

import ie.redstar.sudachi.Morpheme
import ie.redstar.sudachi.SplitMode
import ie.redstar.sudachi.SudachiAnalyzer
import ie.redstar.sudachi.SudachiUnavailableException
import ie.redstar.sudachi.internal.cinterop.sudachi_buffer_free
import ie.redstar.sudachi.internal.cinterop.sudachi_engine_analyze_mode
import ie.redstar.sudachi.internal.cinterop.sudachi_engine_free
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.readBytes
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.useContents
import kotlinx.cinterop.usePinned
import platform.Foundation.NSLock

/** Guards native engine analysis and disposal with [NSLock] so close cannot race with tokenize. */
internal class IosSudachiAnalyzer(
    initialEngine: COpaquePointer,
) : SudachiAnalyzer {
    private val lock = NSLock()
    private var engine: COpaquePointer? = initialEngine

    override suspend fun analyze(text: String, mode: SplitMode): List<Morpheme> {
        val modeByte = when (mode) {
            SplitMode.A -> 'A'.code.toUByte()
            SplitMode.B -> 'B'.code.toUByte()
            SplitMode.C -> 'C'.code.toUByte()
        }
        lock.lock()
        try {
            val liveEngine = engine ?: throw SudachiUnavailableException("SudachiAnalyzer is closed")
            if (text.isEmpty()) {
                return emptyList()
            }
            val bytes = text.encodeToByteArray()
            val buffer = bytes.usePinned { pinned ->
                sudachi_engine_analyze_mode(
                    liveEngine.reinterpret(),
                    pinned.addressOf(0).reinterpret(),
                    bytes.size.toULong(),
                    modeByte,
                )
            }
            val payload = try {
                buffer.useContents {
                    val pointer = ptr ?: throw SudachiUnavailableException("Sudachi analysis failed")
                    pointer.reinterpret<ByteVar>().readBytes(len.toInt()).decodeToString()
                }
            } finally {
                sudachi_buffer_free(buffer)
            }
            return decodeMorphemes(payload)
        } finally {
            lock.unlock()
        }
    }

    override suspend fun warmUp() {
        lock.lock()
        try {
            if (engine == null) {
                throw SudachiUnavailableException("SudachiAnalyzer is closed")
            }
        } finally {
            lock.unlock()
        }
    }

    override fun close() {
        lock.lock()
        try {
            val active = engine
            engine = null
            active?.let { sudachi_engine_free(it.reinterpret()) }
        } finally {
            lock.unlock()
        }
    }
}
