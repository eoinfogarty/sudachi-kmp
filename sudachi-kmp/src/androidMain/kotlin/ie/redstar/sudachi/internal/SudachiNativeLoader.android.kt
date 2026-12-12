package ie.redstar.sudachi.internal

import ie.redstar.sudachi.SudachiUnavailableException

internal actual object SudachiNativeLoader {
    private val loadError: Throwable? by lazy {
        try {
            System.loadLibrary("sudachi_kmp")
            null
        } catch (error: UnsatisfiedLinkError) {
            error
        } catch (error: SecurityException) {
            error
        }
    }

    actual fun ensureLoaded() {
        loadError?.let { error ->
            throw SudachiUnavailableException(
                "Sudachi native library (libsudachi_kmp.so) is not packaged for this Android ABI",
                error,
            )
        }
    }
}
