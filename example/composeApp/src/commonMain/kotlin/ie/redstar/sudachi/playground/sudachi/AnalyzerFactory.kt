package ie.redstar.sudachi.playground.sudachi

import ie.redstar.sudachi.SudachiAnalyzer

fun interface AnalyzerFactory {
    suspend fun create(): SudachiAnalyzer
}
