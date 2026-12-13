package ie.redstar.sudachi.playground.ui.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import ie.redstar.sudachi.Morpheme
import ie.redstar.sudachi.SplitMode
import ie.redstar.sudachi.playground.theme.LocalPlaygroundColors
import ie.redstar.sudachi.playground.theme.PlaygroundMonoTypography
import kotlinx.coroutines.launch

@Composable
fun TokenInspector(
    selectedMorpheme: Pair<SplitMode, Morpheme>?,
    compareModes: Boolean,
    hasTokens: Boolean,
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
            InspectorHeader(
                selectedMode = selectedMorpheme?.first,
                compareModes = compareModes,
            )

            if (selectedMorpheme == null) {
                Text(
                    text = if (hasTokens) {
                        "Select a token to inspect its morphological properties."
                    } else {
                        "Enter Japanese text to inspect a token's properties."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            } else {
                InspectorDetails(morpheme = selectedMorpheme.second)
            }
        }
    }
}

@Composable
private fun InspectorHeader(
    selectedMode: SplitMode?,
    compareModes: Boolean,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Token inspector",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (compareModes && selectedMode != null) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ) {
                Text(
                    text = "Mode ${selectedMode.name}",
                    style = PlaygroundMonoTypography.badge,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun InspectorDetails(morpheme: Morpheme) {
    val playgroundColors = LocalPlaygroundColors.current
    val posSummary = if (morpheme.partOfSpeech.isEmpty()) {
        "[]"
    } else {
        morpheme.partOfSpeech.joinToString(" / ")
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = playgroundColors.codeContainer,
            contentColor = playgroundColors.codeOnContainer,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = rememberEmojiText(morpheme.surface),
                    style = MaterialTheme.typography.headlineSmall,
                )
                Text(
                    text = "[${morpheme.start}, ${morpheme.endExclusive})",
                    style = PlaygroundMonoTypography.propertyValue,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }

        InspectorPropertyRow(
            name = "surface",
            value = morpheme.surface,
        )
        InspectorDivider()
        InspectorPropertyRow(
            name = "dictionaryForm",
            value = morpheme.dictionaryForm,
            tooltip = "Base dictionary (lemma) form, e.g. inflected 食べ \u2192 食べる.",
        )
        InspectorDivider()
        InspectorPropertyRow(
            name = "reading",
            value = morpheme.reading,
        )
        InspectorDivider()
        InspectorPropertyRow(
            name = "normalizedForm",
            value = morpheme.normalizedForm,
            tooltip = "Orthographical and full-width normalization, e.g. Ｗｅｂ \u2192 ウェブ.",
        )
        InspectorDivider()
        InspectorPropertyRow(
            name = "partOfSpeech",
            value = posSummary,
        )
        InspectorDivider()
        InspectorOffsetsRow(
            start = morpheme.start,
            endExclusive = morpheme.endExclusive,
        )
        InspectorDivider()
        InspectorPropertyRow(
            name = "isOov",
            value = morpheme.isOov.toString(),
            tooltip = "Out-Of-Vocabulary fallback used when the surface was absent from the dictionary.",
        )
    }
}

@Composable
private fun InspectorDivider() {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
}

@Composable
private fun InspectorPropertyRow(
    name: String,
    value: String?,
    tooltip: String? = null,
) {
    val playgroundColors = LocalPlaygroundColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.weight(0.9f),
        ) {
            Text(
                text = name,
                style = PlaygroundMonoTypography.propertyName,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (tooltip != null) {
                PropertyTooltip(
                    text = tooltip,
                    contentDescription = "Explain $name",
                )
            }
        }
        Text(
            text = if (value == null) {
                AnnotatedString("null")
            } else {
                rememberEmojiText(value)
            },
            style = if (value == null) {
                PlaygroundMonoTypography.nullValue
            } else {
                PlaygroundMonoTypography.propertyValue
            },
            color = if (value == null) {
                playgroundColors.nullValue
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            modifier = Modifier.weight(1.1f),
        )
    }
}

@Composable
private fun InspectorOffsetsRow(
    start: Int,
    endExclusive: Int,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.weight(0.9f),
        ) {
            Text(
                text = "start / endExclusive",
                style = PlaygroundMonoTypography.propertyName,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            PropertyTooltip(
                text = "Half-open UTF-16 code-unit range [$start, $endExclusive) matching Kotlin String indexing " +
                    "(e.g. after 😊 surrogate pair, start = 2).",
                contentDescription = "Explain UTF-16 offsets",
            )
        }
        Text(
            text = "start=$start, endExclusive=$endExclusive",
            style = PlaygroundMonoTypography.propertyValue,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1.1f),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PropertyTooltip(
    text: String,
    contentDescription: String,
) {
    val tooltipState = rememberTooltipState(isPersistent = true)
    val scope = rememberCoroutineScope()

    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
        tooltip = {
            PlainTooltip {
                Text(text = text)
            }
        },
        state = tooltipState,
    ) {
        IconButton(
            onClick = { scope.launch { tooltipState.show() } },
            modifier = Modifier.size(24.dp),
        ) {
            Icon(
                imageVector = PlaygroundIcons.Info,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(15.dp),
            )
        }
    }
}
