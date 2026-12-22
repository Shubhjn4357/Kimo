package com.kimo.features.studio
import com.kimo.core.ui.icons.AppIcons

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.minimumInteractiveComponentSize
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

import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.kimo.core.storage.ProjectCheckpoint
import com.kimo.design.components.StudioIconButton
import com.kimo.design.components.StudioSelectableChip

private enum class HistoryDialogTab(val label: String) {
    STEPS("Edit Steps"),
    CHECKPOINTS("Save States")
}

@Composable
fun StudioEditHistoryDialog(
    entries: List<EditHistoryEntry>,
    hapticsEnabled: Boolean,
    onJumpToIndex: (Int) -> Unit,
    onDismiss: () -> Unit,
    checkpoints: List<ProjectCheckpoint> = emptyList(),
    onSaveCheckpoint: (String) -> Unit = {},
    onRestoreCheckpoint: (String) -> Unit = {},
    onForkCheckpoint: (String) -> Unit = {},
    onDeleteCheckpoint: (String) -> Unit = {}
) {
    val view = LocalView.current
    val timeFormatter = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }
    val checkpointDateFormatter = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }
    var activeTab by remember { mutableStateOf(HistoryDialogTab.STEPS) }
    var newCheckpointLabel by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = AppIcons.History,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = "History & Save States",
                style = MaterialTheme.typography.titleMedium
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HistoryDialogTab.entries.forEach { tab ->
                        val count = if (tab == HistoryDialogTab.STEPS) entries.size else checkpoints.size
                        StudioSelectableChip(
                            label = "${tab.label} ($count)",
                            selected = activeTab == tab,
                            onClick = { activeTab = tab },
                            hapticsEnabled = hapticsEnabled,
                            modifier = Modifier.weight(1f),
                            testTag = "history_tab_${tab.name.lowercase()}"
                        )
                    }
                }

                when (activeTab) {
                    HistoryDialogTab.STEPS -> {
                        if (entries.isEmpty()) {
                            Text(
                                text = "No edit steps yet. Changes you make on the timeline, canvas, audio, or color panels appear here so you can jump back to any step.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Quick Jump Strip",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                LazyRow(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("studio_visual_undo_strip"),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    items(
                                        items = entries.asReversed().take(12),
                                        key = { "strip_${it.index}_${it.timestampMs}" }
                                    ) { entry ->
                                        val isLatest = entry.index == entries.lastOrNull()?.index
                                        Surface(
                                            shape = MaterialTheme.shapes.medium,
                                            color = if (isLatest) {
                                                MaterialTheme.colorScheme.primaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.surfaceContainerHighest
                                            },
                                            border = BorderStroke(
                                                width = if (isLatest) 1.dp else 0.75.dp,
                                                color = if (isLatest) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.outlineVariant
                                                }
                                            ),
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .widthIn(min = 78.dp, max = 128.dp)
                                                .clickable {
                                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                                    onJumpToIndex(entry.index)
                                                }
                                                .testTag("history_strip_entry_${entry.index}")
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                                verticalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Text(
                                                    text = "#${entry.index + 1}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (isLatest) {
                                                        MaterialTheme.colorScheme.onPrimaryContainer
                                                    } else {
                                                        MaterialTheme.colorScheme.primary
                                                    }
                                                )
                                                Text(
                                                    text = entry.label,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (isLatest) {
                                                        MaterialTheme.colorScheme.onPrimaryContainer
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurface
                                                    },
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 220.dp)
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
                                                    imageVector = AppIcons.Restore,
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

                    HistoryDialogTab.CHECKPOINTS -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = newCheckpointLabel,
                                onValueChange = { newCheckpointLabel = it },
                                placeholder = { Text("Checkpoint name", maxLines = 1) },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("checkpoint_name_input")
                            )
                            StudioPrimaryPillButton(
                                text = "Save",
                                onClick = {
                                    val label = newCheckpointLabel.trim().ifBlank {
                                        "Save ${checkpoints.size + 1}"
                                    }
                                    onSaveCheckpoint(label)
                                    newCheckpointLabel = ""
                                },
                                hapticsEnabled = hapticsEnabled,
                                testTag = "checkpoint_save_button"
                            )
                        }

                        if (checkpoints.isEmpty()) {
                            Text(
                                text = "Save named checkpoints before major edits so you can return to an exact cut anytime, even after reopening the app.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 240.dp)
                                    .testTag("studio_checkpoints_list"),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                items(checkpoints, key = { it.id }) { cp ->
                                    Surface(
                                        shape = MaterialTheme.shapes.medium,
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                                onRestoreCheckpoint(cp.id)
                                            }
                                            .testTag("checkpoint_item_${cp.id}")
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = if (cp.isAutoCheckpoint) "${cp.label} (Auto)" else cp.label,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "${checkpointDateFormatter.format(Date(cp.createdAtMs))} • ${cp.clipCount} clips",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Text(
                                                    text = "Restore",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.padding(horizontal = 4.dp)
                                                )
                                                TextButton(
                                                    onClick = {
                                                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                                                        onForkCheckpoint(cp.id)
                                                    },
                                                    modifier = Modifier.testTag("checkpoint_fork_${cp.id}")
                                                ) {
                                                    Text(
                                                        text = "Fork",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.tertiary
                                                    )
                                                }
                                                StudioIconButton(
                                                    icon = AppIcons.Delete,
                                                    contentDescription = "Delete save state",
                                                    tint = MaterialTheme.colorScheme.error,
                                                    onClick = { onDeleteCheckpoint(cp.id) },
                                                    hapticsEnabled = hapticsEnabled,
                                                    testTag = "checkpoint_delete_${cp.id}"
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            com.kimo.design.components.StudioBorderlessButton(
                text = "Close",
                onClick = onDismiss,
                testTag = "history_close_button"
            )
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
                imageVector = AppIcons.Warning,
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
