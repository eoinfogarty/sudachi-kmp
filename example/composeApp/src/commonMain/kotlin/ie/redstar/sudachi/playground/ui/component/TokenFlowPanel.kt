package ie.redstar.sudachi.playground.ui.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ie.redstar.sudachi.Morpheme
import ie.redstar.sudachi.SplitMode
import ie.redstar.sudachi.playground.sudachi.displayReading
import ie.redstar.sudachi.playground.theme.LocalPlaygroundColors
import ie.redstar.sudachi.playground.theme.PlaygroundMonoTypography
import ie.redstar.sudachi.playground.ui.EngineStatus
import ie.redstar.sudachi.playground.ui.TokenSelection

private val COMPARE_MODE_SECTIONS = listOf(
    SplitMode.A to "Mode A \u2014 Short",
    SplitMode.B to "Mode B \u2014 Middle",
    SplitMode.C to "Mode C \u2014 Named entity",
)

private data class TokenVisualStyle(
    val containerColor: Color,
    val contentColor: Color,
    val borderColor: Color,
    val borderWidth: Dp,
)

@Composable
fun TokenFlowPanel(
    input: String,
    selectedMode: SplitMode,
    compareModes: Boolean,
    showReadings: Boolean,
    showPartOfSpeech: Boolean,
    results: Map<SplitMode, List<Morpheme>>,
    selection: TokenSelection?,
    engineStatus: EngineStatus,
    onTokenSelected: (SplitMode, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TokenPanelHeader(
                compareModes = compareModes,
                selectedMode = selectedMode,
                singleModeCount = results[selectedMode]?.size,
            )

            when {
                input.isBlank() -> EmptyTokenState("Enter or paste Japanese text above to see tokens.")
                engineStatus == EngineStatus.Preparing && results.isEmpty() ->
                    EmptyTokenState("Tokens will appear once the dictionary finishes loading.")
                compareModes -> CompareModesContent(
                    results = results,
                    showReadings = showReadings,
                    showPartOfSpeech = showPartOfSpeech,
                    selection = selection,
                    onTokenSelected = onTokenSelected,
                )
                else -> SingleModeContent(
                    mode = selectedMode,
                    tokens = results[selectedMode].orEmpty(),
                    showReadings = showReadings,
                    showPartOfSpeech = showPartOfSpeech,
                    selection = selection,
                    onTokenSelected = onTokenSelected,
                )
            }
        }
    }
}

@Composable
private fun TokenPanelHeader(
    compareModes: Boolean,
    selectedMode: SplitMode,
    singleModeCount: Int?,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = if (compareModes) "Mode comparison" else "Tokens (Mode ${selectedMode.name})",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (!compareModes && singleModeCount != null) {
            Text(
                text = "$singleModeCount tokens",
                style = PlaygroundMonoTypography.propertyName,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun EmptyTokenState(message: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SingleModeContent(
    mode: SplitMode,
    tokens: List<Morpheme>,
    showReadings: Boolean,
    showPartOfSpeech: Boolean,
    selection: TokenSelection?,
    onTokenSelected: (SplitMode, Int) -> Unit,
) {
    if (tokens.isEmpty()) {
        EmptyTokenState("No tokens for the current input.")
        return
    }
    TokenFlowRow(
        mode = mode,
        tokens = tokens,
        showReadings = showReadings,
        showPartOfSpeech = showPartOfSpeech,
        selection = selection,
        onTokenSelected = onTokenSelected,
    )
}

@Composable
private fun CompareModesContent(
    results: Map<SplitMode, List<Morpheme>>,
    showReadings: Boolean,
    showPartOfSpeech: Boolean,
    selection: TokenSelection?,
    onTokenSelected: (SplitMode, Int) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        COMPARE_MODE_SECTIONS.forEachIndexed { sectionIndex, (mode, title) ->
            if (sectionIndex > 0) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            val tokens = results[mode].orEmpty()
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "${tokens.size} tokens",
                        style = PlaygroundMonoTypography.propertyName,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (tokens.isEmpty()) {
                    Text(
                        text = "Waiting for results\u2026",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    TokenFlowRow(
                        mode = mode,
                        tokens = tokens,
                        showReadings = showReadings,
                        showPartOfSpeech = showPartOfSpeech,
                        selection = selection,
                        onTokenSelected = onTokenSelected,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TokenFlowRow(
    mode: SplitMode,
    tokens: List<Morpheme>,
    showReadings: Boolean,
    showPartOfSpeech: Boolean,
    selection: TokenSelection?,
    onTokenSelected: (SplitMode, Int) -> Unit,
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        tokens.forEachIndexed { index, morpheme ->
            val isSelected = selection == TokenSelection(mode, index)
            TokenChip(
                morpheme = morpheme,
                showReadings = showReadings,
                showPartOfSpeech = showPartOfSpeech,
                isSelected = isSelected,
                onClick = { onTokenSelected(mode, index) },
            )
        }
    }
}

@Composable
private fun TokenChip(
    morpheme: Morpheme,
    showReadings: Boolean,
    showPartOfSpeech: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    val visual = resolveTokenVisualStyle(
        isSelected = isSelected,
        isOov = morpheme.isOov,
        isHovered = isHovered,
    )
    val readingText = if (showReadings) displayReading(morpheme) else null
    val primaryPos = if (showPartOfSpeech) morpheme.partOfSpeech.firstOrNull() else null
    val description = buildTokenDescription(morpheme, readingText, primaryPos)

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(12.dp),
        color = visual.containerColor,
        contentColor = visual.contentColor,
        border = BorderStroke(visual.borderWidth, visual.borderColor),
        tonalElevation = if (isSelected) 2.dp else 0.dp,
        modifier = Modifier
            .pointerHoverIcon(PointerIcon.Hand)
            .semantics {
                selected = isSelected
                contentDescription = description
            },
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (showReadings) {
                Box(
                    modifier = Modifier.heightIn(min = 18.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (readingText != null) {
                        Text(
                            text = readingText,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                            color = visual.contentColor.copy(alpha = 0.8f),
                            maxLines = 1,
                        )
                    }
                }
            }

            Text(
                text = rememberEmojiText(morpheme.surface),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    fontSize = 18.sp,
                ),
            )

            if (primaryPos != null || morpheme.isOov) {
                TokenBadgesRow(
                    primaryPos = primaryPos,
                    isOov = morpheme.isOov,
                    isSelected = isSelected,
                )
            }
        }
    }
}

@Composable
private fun TokenBadgesRow(
    primaryPos: String?,
    isOov: Boolean,
    isSelected: Boolean,
) {
    val playgroundColors = LocalPlaygroundColors.current
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (primaryPos != null) {
            val posBackground = if (isSelected) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            }
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = posBackground,
            ) {
                Text(
                    text = primaryPos,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                )
            }
        }
        if (isOov) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = playgroundColors.oovBorder.copy(alpha = 0.18f),
                border = BorderStroke(0.8.dp, playgroundColors.oovBorder),
            ) {
                Text(
                    text = "OOV",
                    style = PlaygroundMonoTypography.badge,
                    color = playgroundColors.oovOnContainer,
                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                )
            }
        }
    }
}

@Composable
private fun resolveTokenVisualStyle(
    isSelected: Boolean,
    isOov: Boolean,
    isHovered: Boolean,
): TokenVisualStyle {
    val scheme = MaterialTheme.colorScheme
    val playgroundColors = LocalPlaygroundColors.current
    return when {
        isSelected -> TokenVisualStyle(
            containerColor = scheme.primaryContainer,
            contentColor = scheme.onPrimaryContainer,
            borderColor = scheme.primary,
            borderWidth = 2.dp,
        )
        isOov -> TokenVisualStyle(
            containerColor = playgroundColors.oovContainer,
            contentColor = playgroundColors.oovOnContainer,
            borderColor = playgroundColors.oovBorder,
            borderWidth = 1.5.dp,
        )
        isHovered -> TokenVisualStyle(
            containerColor = playgroundColors.tokenHoverContainer,
            contentColor = scheme.onSurface,
            borderColor = scheme.primary.copy(alpha = 0.65f),
            borderWidth = 1.dp,
        )
        else -> TokenVisualStyle(
            containerColor = scheme.surfaceContainerLow,
            contentColor = scheme.onSurface,
            borderColor = scheme.outlineVariant,
            borderWidth = 1.dp,
        )
    }
}

private fun buildTokenDescription(
    morpheme: Morpheme,
    readingText: String?,
    primaryPos: String?,
): String {
    val parts = mutableListOf(morpheme.surface)
    if (readingText != null) {
        parts += readingText
    }
    if (primaryPos != null) {
        parts += primaryPos
    }
    if (morpheme.isOov) {
        parts += "out of vocabulary"
    }
    return parts.joinToString(", ")
}
