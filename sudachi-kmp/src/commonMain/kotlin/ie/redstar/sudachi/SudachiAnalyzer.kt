package ie.redstar.sudachi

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

    /**
     * Eagerly prepares the underlying runtime if initialization is lazy (for example, initializing
     * the Web Worker and loading the dictionary on `wasmJs`). No-op on eager native/JVM targets.
     */
    suspend fun warmUp() {}

    companion object
}
