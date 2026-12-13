package ie.redstar.sudachi.cli

import ie.redstar.sudachi.SplitMode
import ie.redstar.sudachi.SudachiAnalyzer
import ie.redstar.sudachi.fromPath

private const val DEFAULT_TEXT = "国家公務員が寿司を食べました。"

suspend fun main(args: Array<String>) {
    val text = args.joinToString(" ").ifBlank { DEFAULT_TEXT }
    val dictionaryPath = requireNotNull(System.getProperty("sudachi.dictionary")) {
        "Missing -Dsudachi.dictionary system property"
    }
    SudachiAnalyzer.fromPath(dictionaryPath).use { analyzer ->
        val output = SplitMode.entries.map { mode ->
            val tokens = analyzer.analyze(text, mode)
            "$mode  " + tokens.joinToString("  |  ") { it.surface }
        }.joinToString("\n")
        println(output)
    }
}
