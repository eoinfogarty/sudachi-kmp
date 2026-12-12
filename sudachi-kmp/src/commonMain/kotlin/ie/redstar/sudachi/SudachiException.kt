package ie.redstar.sudachi

/**
 * Exception thrown when the Sudachi engine, native library, dictionary, or Web Worker is
 * unavailable, failed to load, failed analysis, or has already been closed.
 */
class SudachiException(
    message: String,
    cause: Throwable? = null,
) : RuntimeException(message, cause)
