import ie.redstar.sudachi.SudachiAnalyzer
import ie.redstar.sudachi.fromPath

suspend fun main(args: Array<String>) {
    val text = args.joinToString(" ").ifBlank { DEFAULT_TEXT }
    SudachiAnalyzer.fromPath(System.getProperty("sudachi.dictionary")).use { analyzer ->
        println(analyze(analyzer, text))
    }
}
