package ie.redstar.sudachi.cli

import ie.redstar.sudachi.SplitMode
import ie.redstar.sudachi.SudachiAnalyzer

private const val DEFAULT_TEXT = "国家公務員が寿司を食べました。"

suspend fun main(args: Array<String>) {
    val text = args.joinToString(" ").ifBlank { DEFAULT_TEXT }
    SudachiAnalyzer.open().use { analyzer ->
        val output = SplitMode.entries.map { mode ->
            val tokens = analyzer.analyze(text, mode)
            "$mode  " + tokens.joinToString("  |  ") { it.surface }
        }.joinToString("\n")
        println(output)
    }
}
