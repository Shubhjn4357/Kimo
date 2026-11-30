package com.kimo.features.studio

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kimo.core.storage.ProjectRecoveryDraft
import com.kimo.core.timeline.EditHistoryEntry
import com.kimo.design.components.StudioPrimaryPillButton
import com.kimo.design.components.StudioSecondaryButton
import com.kimo.design.tokens.KimoHaptics
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun StudioEditHistoryDialog(
    entries: List<EditHistoryEntry>,
    hapticsEnabled: Boolean,
    onJumpToIndex: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val view = LocalView.current
    val timeFormatter = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.History,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = "Edit History",
                style = MaterialTheme.typography.titleMedium
            )
        },
        text = {
            if (entries.isEmpty()) {
                Text(
                    text = "No edit snapshots yet. Changes you make on the timeline, canvas, audio, or color panels appear here so you can jump back to any step.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "${entries.size} saved checkpoints (tap any state to restore)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 300.dp)
                            .testTag("studio_edit_history_list"),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(entries.asReversed(), key = { "${it.index}_${it.timestampMs}" }) { entry ->
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                                        onJumpToIndex(entry.index)
                                    }
                                    .testTag("history_entry_${entry.index}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Restore,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Column {
                                            Text(
                                                text = entry.label,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "Step #${entry.index + 1} • ${timeFormatter.format(Date(entry.timestampMs))}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Text(
                                        text = "Restore",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        },
        modifier = Modifier.testTag("studio_edit_history_dialog")
    )
}

@Composable
fun StudioRecoveryDraftDialog(
    draft: ProjectRecoveryDraft,
    hapticsEnabled: Boolean,
    onRestoreDraft: () -> Unit,
    onDiscardDraft: () -> Unit
) {
    val timeText = SimpleDateFormat("MMM d, HH:mm:ss", Locale.getDefault()).format(Date(draft.savedAtMs))

    AlertDialog(
        onDismissRequest = onDiscardDraft,
        icon = {
            Icon(
                imageVector = Icons.Default.WarningAmber,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.tertiary
            )
        },
        title = {
            Text(
                text = "Recover Unsaved Work?",
                style = MaterialTheme.typography.titleMedium
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "A newer recovery checkpoint was found for \"${draft.project.name}\" (${draft.lastActionLabel}) from $timeText.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Restore to resume right where you left off, or discard to keep the last committed save.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            StudioPrimaryPillButton(
                text = "Restore Draft",
                onClick = onRestoreDraft,
                hapticsEnabled = hapticsEnabled,
                testTag = "recovery_restore_button"
            )
        },
        dismissButton = {
            StudioSecondaryButton(
                text = "Discard",
                onClick = onDiscardDraft,
                hapticsEnabled = hapticsEnabled,
                testTag = "recovery_discard_button"
            )
        },
        modifier = Modifier.testTag("studio_recovery_draft_dialog")
    )
}
