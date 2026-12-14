package ie.redstar.sudachi

import java.io.File

internal actual val dictionaryCacheDir: File
    get() = File(System.getProperty("user.home"), ".cache/sudachi-kmp")
