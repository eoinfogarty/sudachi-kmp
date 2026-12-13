package ie.redstar.sudachi.playground.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RichTooltip
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.unit.dp
import ie.redstar.sudachi.SplitMode
import ie.redstar.sudachi.playground.ui.AnalyzerEvent
import kotlinx.coroutines.launch

private val SPLIT_MODES = listOf(SplitMode.A, SplitMode.B, SplitMode.C)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ModeControlBar(
    selectedMode: SplitMode,
    compareModes: Boolean,
    showReadings: Boolean,
    showPartOfSpeech: Boolean,
    onEvent: (AnalyzerEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            SplitModeSelector(
                selectedMode = selectedMode,
                compareModes = compareModes,
                onModeSelected = { onEvent(AnalyzerEvent.ModeSelected(it)) },
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                FilterChip(
                    selected = compareModes,
                    onClick = { onEvent(AnalyzerEvent.CompareModesToggled(!compareModes)) },
                    label = { Text(text = "Compare modes") },
                )
                FilterChip(
                    selected = showReadings,
                    onClick = { onEvent(AnalyzerEvent.ShowReadingsToggled(!showReadings)) },
                    label = { Text(text = "Readings") },
                )
                FilterChip(
                    selected = showPartOfSpeech,
                    onClick = { onEvent(AnalyzerEvent.ShowPartOfSpeechToggled(!showPartOfSpeech)) },
                    label = { Text(text = "Part of speech") },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SplitModeSelector(
    selectedMode: SplitMode,
    compareModes: Boolean,
    onModeSelected: (SplitMode) -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "Split mode",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SingleChoiceSegmentedButtonRow {
            SPLIT_MODES.forEachIndexed { index, mode ->
                SegmentedButton(
                    selected = !compareModes && selectedMode == mode,
                    onClick = { onModeSelected(mode) },
                    shape = SegmentedButtonDefaults.itemShape(
                        index = index,
                        count = SPLIT_MODES.size,
                    ),
                    label = { Text(text = mode.name) },
                )
            }
        }
        SplitModeHelpIcon()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SplitModeHelpIcon() {
    val tooltipState = rememberTooltipState(isPersistent = true)
    val scope = rememberCoroutineScope()

    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Below),
        tooltip = {
            RichTooltip(
                title = { Text(text = "Sudachi split modes") },
            ) {
                Text(
                    text = "A: Short (dictionary unit)\n" +
                        "B: Middle (balanced, default)\n" +
                        "C: Long (named entity / compound)",
                )
            }
        },
        state = tooltipState,
    ) {
        IconButton(
            onClick = { scope.launch { tooltipState.show() } },
            modifier = Modifier.size(32.dp),
        ) {
            Icon(
                imageVector = PlaygroundIcons.Info,
                contentDescription = "Explain split modes",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
