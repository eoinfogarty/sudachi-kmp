package ie.redstar.sudachi

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Japanese morphological analyzer backed by `sudachi.rs`.
 *
 * Implementations own the underlying dictionary/engine handle and should be closed when no longer
 * needed. [analyze] runs on the caller's coroutine context; wrap calls in an appropriate background
 * dispatcher when invoking from UI threads.
 */
interface SudachiAnalyzer : AutoCloseable {
    /**
     * Tokenizes [text] using the specified [mode] (defaults to [SplitMode.B]).
     */
    suspend fun analyze(text: String, mode: SplitMode = SplitMode.B): List<Morpheme>

    companion object {
        /**
         * Opens the packaged SudachiDict core dictionary and waits until analysis is ready.
         * Package `system.dic.gz` on Android/JVM/Web or `system.dic` in the iOS main bundle.
         * Reuse the analyzer and close it when done.
         */
        suspend fun open(): SudachiAnalyzer = openDictionary()
    }
}

internal expect suspend fun openDictionary(): SudachiAnalyzer

// Keep ownership across both worker startup and the cancellable dispatcher handoff.
internal suspend fun <T : SudachiAnalyzer> openPrepared(
    create: () -> T,
    prepare: suspend (T) -> Unit = {},
): T {
    var pending: T? = null
    try {
        val ready = withContext(Dispatchers.Default) {
            val analyzer = create()
            pending = analyzer
            prepare(analyzer)
            analyzer
        }
        pending = null
        return ready
    } finally {
        pending?.close()
    }
}
