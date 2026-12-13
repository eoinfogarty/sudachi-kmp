package ie.redstar.sudachi.playground.ui

const val DEFAULT_SENTENCE = "国家公務員が寿司を食べました。"

data class ExampleSentence(
    val text: String,
    val hint: String,
)

val SUGGESTED_EXAMPLES: List<ExampleSentence> = listOf(
    ExampleSentence("国家公務員", "Compare the three ways to split a compound"),
    ExampleSentence("すもももももももものうち", "Find word boundaries in repeated kana"),
    ExampleSentence("食べなかった。", "Compare the surface and dictionary forms"),
    ExampleSentence("ＡＩとＷｅｂを学ぶ。", "Inspect normalization of full-width characters"),
    ExampleSentence("😊猫", "Inspect where 猫 starts after an emoji"),
    ExampleSentence("今日は学校に行きます。", "Explore readings and parts of speech"),
)
