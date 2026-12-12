import ie.redstar.sudachi.SplitMode
import ie.redstar.sudachi.SudachiAnalyzer

const val DEFAULT_TEXT = "国家公務員が寿司を食べました。"

suspend fun analyze(analyzer: SudachiAnalyzer, text: String): String =
    SplitMode.entries.map { mode ->
        val tokens = analyzer.analyze(text, mode)
        "$mode  " + tokens.joinToString("  |  ") { it.surface }
    }.joinToString("\n")
