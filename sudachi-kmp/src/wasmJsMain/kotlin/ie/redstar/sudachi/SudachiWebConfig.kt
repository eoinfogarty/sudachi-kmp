package ie.redstar.sudachi

internal data class SudachiWebConfig(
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
