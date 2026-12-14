package ie.redstar.sudachi

import platform.Foundation.NSBundle

internal actual suspend fun openDictionary(): SudachiAnalyzer = openPrepared(
    create = {
        val path = NSBundle.mainBundle.pathForResource("system", ofType = "dic")
            ?: throw SudachiException("Missing system.dic in the main bundle")
        SudachiAnalyzer.fromPath(path)
    },
)
