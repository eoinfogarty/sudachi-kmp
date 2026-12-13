package ie.redstar.sudachi.playground

import ie.redstar.sudachi.SudachiAnalyzer

fun interface AnalyzerFactory {
    suspend fun create(): SudachiAnalyzer
}
