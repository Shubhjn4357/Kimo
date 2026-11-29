package com.kimo.feature.clipstudio

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.kimo.design.components.StudioBorderlessButton
import com.kimo.design.components.StudioBottomDrawer
import com.kimo.design.components.StudioPrimaryPillButton
import com.kimo.design.components.StudioSurfaceCard
import com.kimo.design.tokens.KimoSpacing
import com.kimo.engine.clipranking.RankedClipEntry
import java.util.Locale

@Composable
fun ClipReviewSheet(
    entry: RankedClipEntry,
    isSelectedForMontage: Boolean,
    hapticsEnabled: Boolean,
    onToggleSelect: () -> Unit,
    onNudgeStartMs: (Long) -> Unit,
    onNudgeEndMs: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    StudioBottomDrawer(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = KimoSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(KimoSpacing.sm)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = entry.candidate.topicLabel.ifBlank { "Highlight #${entry.globalRank}" },
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${entry.sourceAsset?.displayName ?: "Video"} • ${formatRangeMs(entry.candidate.startTimeMs, entry.candidate.endTimeMs)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = "${entry.score.overallScore.toInt()}%",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (entry.score.explanation.isNotBlank()) {
                Text(
                    text = entry.score.explanation,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            if (entry.candidate.transcriptExcerpt.isNotBlank()) {
                StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Spoken snippet",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "\"${entry.candidate.transcriptExcerpt}\"",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            // Human-friendly score breakdown
            StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Why this moment stood out",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(KimoSpacing.xs))
                val friendlyMetrics = listOf(
                    "Speech clarity" to (entry.score.individualScores["speechImportance"] ?: 0f),
                    "Audio energy" to (entry.score.individualScores["audioDynamics"] ?: 0f),
                    "Subject framing" to (entry.score.individualScores["subjectVisibility"] ?: 0f),
                    "Visual quality" to (entry.score.individualScores["visualQuality"] ?: 0f),
                    "Story flow" to (entry.score.individualScores["semanticCoherence"] ?: 0f)
                )
                friendlyMetrics.forEach { (label, scoreVal) ->
                    Column(modifier = Modifier.padding(vertical = 4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("${scoreVal.toInt()}%", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
                        }
                        LinearProgressIndicator(
                            progress = { (scoreVal / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 2.dp),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    }
                }
                if (entry.score.positiveSignals.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Strengths: ${entry.score.positiveSignals.joinToString(" • ")}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (entry.score.negativeSignals.isNotEmpty()) {
                    Text(
                        text = "Notes: ${entry.score.negativeSignals.joinToString(" • ")}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Fine trim controls
            StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Fine-tune clip edges",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(KimoSpacing.xs))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StudioBorderlessButton(
                        text = "Start -1s",
                        leadingIcon = Icons.Default.Remove,
                        onClick = { onNudgeStartMs(-1_000L) },
                        hapticsEnabled = hapticsEnabled,
                        modifier = Modifier.weight(1f),
                        testTag = "clip_review_start_minus"
                    )
                    StudioBorderlessButton(
                        text = "Start +1s",
                        leadingIcon = Icons.Default.Add,
                        onClick = { onNudgeStartMs(1_000L) },
                        hapticsEnabled = hapticsEnabled,
                        modifier = Modifier.weight(1f),
                        testTag = "clip_review_start_plus"
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StudioBorderlessButton(
                        text = "End -1s",
                        leadingIcon = Icons.Default.Remove,
                        onClick = { onNudgeEndMs(-1_000L) },
                        hapticsEnabled = hapticsEnabled,
                        modifier = Modifier.weight(1f),
                        testTag = "clip_review_end_minus"
                    )
                    StudioBorderlessButton(
                        text = "End +1s",
                        leadingIcon = Icons.Default.Add,
                        onClick = { onNudgeEndMs(1_000L) },
                        hapticsEnabled = hapticsEnabled,
                        modifier = Modifier.weight(1f),
                        testTag = "clip_review_end_plus"
                    )
                }
            }

            StudioPrimaryPillButton(
                text = if (isSelectedForMontage) "Included in Montage (Tap to Remove)" else "Include in Montage",
                leadingIcon = Icons.Default.CheckCircle,
                onClick = onToggleSelect,
                hapticsEnabled = hapticsEnabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("clip_review_toggle_montage")
            )
        }
    }
}

internal fun formatRangeMs(startMs: Long, endMs: Long): String {
    return "${formatClockMs(startMs)} – ${formatClockMs(endMs)}"
}

internal fun formatClockMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return String.format(Locale.US, "%d:%02d", mins, secs)
}
