package ie.redstar.sudachi.internal

internal object SudachiJni {
    external fun nativeCreate(dictionary: ByteArray): Long

    external fun nativeCreateFromPath(dictionaryPath: String): Long

    external fun nativeAnalyzeMode(handle: Long, text: String, mode: Byte): String?

    external fun nativeFree(handle: Long)
}
