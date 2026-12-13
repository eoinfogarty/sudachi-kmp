package ie.redstar.sudachi.playground.sudachi

import ie.redstar.sudachi.SudachiAnalyzer
import ie.redstar.sudachi.SudachiException
import ie.redstar.sudachi.fromPath
import platform.Foundation.NSBundle

fun createIosAnalyzerFactory(): AnalyzerFactory = AnalyzerFactory {
    val path = NSBundle.mainBundle.pathForResource("system", ofType = "dic")
        ?: throw SudachiException("Missing system.dic in app bundle")
    SudachiAnalyzer.fromPath(path)
}
