package ie.redstar.sudachi.playground.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ie.redstar.sudachi.playground.ui.AnalyzerEvent
import ie.redstar.sudachi.playground.ui.ExampleSentence
import ie.redstar.sudachi.playground.ui.SUGGESTED_EXAMPLES

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InputSection(
    input: String,
    onEvent: (AnalyzerEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeExample = SUGGESTED_EXAMPLES.firstOrNull { it.text == input }
    val emojiFontFamily = LocalEmojiFontFamily.current
    val emojiTransformation = remember(emojiFontFamily) {
        EmojiVisualTransformation(emojiFontFamily)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        OutlinedTextField(
            value = input,
            onValueChange = { onEvent(AnalyzerEvent.InputChanged(it)) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(text = "Japanese text") },
            placeholder = { Text(text = "Enter or paste Japanese text\u2026") },
            visualTransformation = emojiTransformation,
            minLines = 2,
            maxLines = 5,
            shape = RoundedCornerShape(14.dp),
            trailingIcon = {
                if (input.isNotEmpty()) {
                    IconButton(onClick = { onEvent(AnalyzerEvent.ClearInput) }) {
                        Icon(
                            imageVector = PlaygroundIcons.Close,
                            contentDescription = "Clear input",
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            },
        )

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Try an example",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                SUGGESTED_EXAMPLES.forEach { example ->
                    ExampleChip(
                        example = example,
                        selected = example.text == input,
                        onSelect = { onEvent(AnalyzerEvent.ExampleSelected(example.text)) },
                    )
                }
            }
            if (activeExample != null) {
                Text(
                    text = activeExample.hint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExampleChip(
    example: ExampleSentence,
    selected: Boolean,
    onSelect: () -> Unit,
) {
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val labelColor = if (selected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
        tooltip = {
            PlainTooltip {
                Text(text = example.hint)
            }
        },
        state = rememberTooltipState(),
    ) {
        SuggestionChip(
            onClick = onSelect,
            label = {
                Text(
                    text = rememberEmojiText(example.text),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            colors = SuggestionChipDefaults.suggestionChipColors(
                containerColor = containerColor,
                labelColor = labelColor,
            ),
        )
    }
}
