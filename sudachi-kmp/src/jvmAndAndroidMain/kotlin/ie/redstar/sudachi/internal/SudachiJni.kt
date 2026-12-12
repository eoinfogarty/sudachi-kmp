package ie.redstar.sudachi.internal

internal object SudachiJni {
    fun create(dictionary: ByteArray): Long = nativeCreate(dictionary)

    fun createFromPath(dictionaryPath: String): Long = nativeCreateFromPath(dictionaryPath)

    fun analyzeMode(handle: Long, text: String, mode: Byte): String =
        nativeAnalyzeMode(handle, text, mode)

    fun free(handle: Long) = nativeFree(handle)

    private external fun nativeCreate(dictionary: ByteArray): Long

    private external fun nativeCreateFromPath(dictionaryPath: String): Long

    private external fun nativeAnalyzeMode(handle: Long, text: String, mode: Byte): String

    private external fun nativeFree(handle: Long)
}
