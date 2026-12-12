package ie.redstar.sudachi

/**
 * Configuration options for Web (`wasmJs`) [SudachiAnalyzer] instances.
 *
 * @property expectedDictionaryBytes Optional expected uncompressed dictionary byte size, used for
 * pre-allocating WASM linear memory and validating cached OPFS entries.
 * @property opfsCacheName Optional Origin Private File System (OPFS) file name for caching the
 * decompressed dictionary across page loads. When null, OPFS caching is disabled.
 * @property idleTimeoutMs Idle duration in milliseconds after which the dedicated Web Worker is
 * terminated to reclaim WASM memory (default 60s). Set to `0` or negative to disable auto-termination.
 * @property requestTimeoutMs Per-request timeout in milliseconds for worker operations (default 120s).
 */
data class SudachiWebConfig(
    val expectedDictionaryBytes: Long? = null,
    val opfsCacheName: String? = null,
    val idleTimeoutMs: Long = DEFAULT_IDLE_TIMEOUT_MS,
    val requestTimeoutMs: Long = DEFAULT_REQUEST_TIMEOUT_MS,
) {
    init {
        require(expectedDictionaryBytes == null || expectedDictionaryBytes > 0L) {
            "expectedDictionaryBytes must be positive when provided"
        }
    }

    companion object {
        const val DEFAULT_IDLE_TIMEOUT_MS: Long = 60_000L
        const val DEFAULT_REQUEST_TIMEOUT_MS: Long = 120_000L
    }
}
