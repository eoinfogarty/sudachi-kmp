package ie.redstar.sudachi

/**
 * Base exception for errors raised by the Sudachi runtime or wrapper.
 */
open class SudachiException(
    message: String,
    cause: Throwable? = null,
) : RuntimeException(message, cause)

/**
 * Raised when the Sudachi engine, native library, dictionary, or Web Worker is
 * unavailable, failed to load, or has already been closed.
 */
class SudachiUnavailableException(
    message: String,
    cause: Throwable? = null,
) : SudachiException(message, cause)
