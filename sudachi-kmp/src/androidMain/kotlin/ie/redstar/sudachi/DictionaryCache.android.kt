package ie.redstar.sudachi

import java.io.File

internal actual val dictionaryCacheDir: File
    get() = File(System.getProperty("java.io.tmpdir"), "sudachi-kmp")
