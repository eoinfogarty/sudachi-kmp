package ie.redstar.sudachi.playground.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ie.redstar.sudachi.playground.DictionaryManifest
import ie.redstar.sudachi.playground.EngineStatus
import ie.redstar.sudachi.playground.theme.LocalPlaygroundColors
import ie.redstar.sudachi.playground.theme.PlaygroundMonoTypography

@Composable
fun StatusBanner(
    engineStatus: EngineStatus,
    errorMessage: String?,
    isWebPlatform: Boolean,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (engineStatus) {
        EngineStatus.Preparing -> PreparingBanner(isWebPlatform = isWebPlatform, modifier = modifier)
        EngineStatus.Analysing -> AnalysingBadge(modifier = modifier)
        EngineStatus.Failed -> FailedBanner(
            errorMessage = errorMessage ?: "Dictionary failed to load.",
            onRetry = onRetry,
            modifier = modifier,
        )
        EngineStatus.Ready -> ReadyBadge(modifier = modifier)
    }
}

@Composable
private fun PreparingBanner(
    isWebPlatform: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Preparing dictionary\u2026",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            )
            if (isWebPlatform) {
                Text(
                    text = "The first visit downloads about 73 MiB of dictionary data. " +
                        "Your browser caches it locally (OPFS) when supported.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun AnalysingBadge(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(14.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            Text(
                text = "Analysing\u2026",
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}

@Composable
private fun FailedBanner(
    errorMessage: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = PlaygroundIcons.Warning,
                contentDescription = "Dictionary error",
                modifier = Modifier.size(22.dp),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "Engine unavailable",
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Button(
                onClick = onRetry,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
            ) {
                Icon(
                    imageVector = PlaygroundIcons.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(text = "Retry")
            }
        }
    }
}

@Composable
private fun ReadyBadge(modifier: Modifier = Modifier) {
    val playgroundColors = LocalPlaygroundColors.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = playgroundColors.readyContainer,
        contentColor = playgroundColors.readyOnContainer,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "Ready",
                style = MaterialTheme.typography.labelMedium,
            )
            Text(
                text = "\u00B7",
                style = MaterialTheme.typography.labelMedium,
            )
            Text(
                text = "dict ${DictionaryManifest.VERSION}",
                style = PlaygroundMonoTypography.badge,
            )
        }
    }
}
