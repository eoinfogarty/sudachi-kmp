package ie.redstar.sudachi.playground.ui

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import ie.redstar.sudachi.Morpheme
import ie.redstar.sudachi.SplitMode
import ie.redstar.sudachi.playground.theme.PlaygroundTheme

private val PREVIEW_MODE_A_TOKENS = listOf(
    Morpheme("国家", "国家", "コッカ", "国家", listOf("名詞", "普通名詞", "一般"), 0, 2, false),
    Morpheme("公務", "公務", "コウム", "公務", listOf("名詞", "普通名詞", "一般"), 2, 4, false),
    Morpheme("員", "員", "イン", "員", listOf("接尾辞", "名詞的", "一般"), 4, 5, false),
)

private val PREVIEW_MODE_B_TOKENS = listOf(
    Morpheme("国家", "国家", "コッカ", "国家", listOf("名詞", "普通名詞", "一般"), 0, 2, false),
    Morpheme("公務員", "公務員", "コウムイン", "公務員", listOf("名詞", "普通名詞", "一般"), 2, 5, false),
    Morpheme("が", "が", "ガ", "が", listOf("助詞", "格助詞"), 5, 6, false),
    Morpheme("寿司", "寿司", "スシ", "寿司", listOf("名詞", "普通名詞", "一般"), 6, 8, false),
    Morpheme("を", "を", "ヲ", "を", listOf("助詞", "格助詞"), 8, 9, false),
    Morpheme("食べ", "食べる", "タベ", "食べる", listOf("動詞", "一般"), 9, 11, false),
    Morpheme("まし", "ます", "マシ", "ます", listOf("助動詞"), 11, 13, false),
    Morpheme("た", "た", "タ", "た", listOf("助動詞"), 13, 14, false),
    Morpheme("。", "。", "。", "。", listOf("補助記号", "句点"), 14, 15, false),
)

private val PREVIEW_MODE_C_TOKENS = listOf(
    Morpheme("国家公務員", "国家公務員", "コッカコウムイン", "国家公務員", listOf("名詞", "普通名詞", "一般"), 0, 5, false),
    Morpheme("😊", "😊", null, null, listOf("補助記号", "一般"), 5, 7, true),
)

@Preview(widthDp = 412, heightDp = 892)
@Composable
private fun AnalyzerCompactLightPreview() {
    PlaygroundTheme(darkTheme = false) {
        Surface {
            AnalyzerContent(
                state = AnalyzerUiState(
                    engineStatus = EngineStatus.Ready,
                    results = mapOf(SplitMode.B to PREVIEW_MODE_B_TOKENS),
                    selection = TokenSelection(SplitMode.B, 5),
                ),
                onEvent = {},
            )
        }
    }
}

@Preview(widthDp = 1120, heightDp = 780)
@Composable
private fun AnalyzerExpandedLightPreview() {
    PlaygroundTheme(darkTheme = false) {
        Surface {
            AnalyzerContent(
                state = AnalyzerUiState(
                    engineStatus = EngineStatus.Ready,
                    results = mapOf(SplitMode.B to PREVIEW_MODE_B_TOKENS),
                    selection = TokenSelection(SplitMode.B, 1),
                ),
                onEvent = {},
            )
        }
    }
}

@Preview(widthDp = 1120, heightDp = 780)
@Composable
private fun AnalyzerExpandedDarkPreview() {
    PlaygroundTheme(darkTheme = true) {
        Surface {
            AnalyzerContent(
                state = AnalyzerUiState(
                    engineStatus = EngineStatus.Ready,
                    results = mapOf(SplitMode.B to PREVIEW_MODE_B_TOKENS),
                    selection = TokenSelection(SplitMode.B, 3),
                ),
                onEvent = {},
            )
        }
    }
}

@Preview(widthDp = 1120, heightDp = 780)
@Composable
private fun AnalyzerCompareModePreview() {
    PlaygroundTheme(darkTheme = false) {
        Surface {
            AnalyzerContent(
                state = AnalyzerUiState(
                    engineStatus = EngineStatus.Ready,
                    input = "国家公務員",
                    compareModes = true,
                    results = mapOf(
                        SplitMode.A to PREVIEW_MODE_A_TOKENS,
                        SplitMode.B to PREVIEW_MODE_B_TOKENS.take(2),
                        SplitMode.C to PREVIEW_MODE_C_TOKENS,
                    ),
                    selection = TokenSelection(SplitMode.C, 1),
                ),
                onEvent = {},
            )
        }
    }
}

@Preview(widthDp = 412, heightDp = 892)
@Composable
private fun AnalyzerFailedStatePreview() {
    PlaygroundTheme(darkTheme = false) {
        Surface {
            AnalyzerContent(
                state = AnalyzerUiState(
                    engineStatus = EngineStatus.Failed,
                    errorMessage = "Failed to open system dictionary.",
                ),
                onEvent = {},
            )
        }
    }
}
