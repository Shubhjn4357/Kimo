package com.kimo.features.studio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kimo.core.asr.CaptionSourceTarget
import com.kimo.core.asr.FillerCandidate
import com.kimo.core.asr.FillerCandidateKind
import com.kimo.core.asr.FillerRemovalMode
import com.kimo.design.components.StudioBorderlessButton
import com.kimo.design.components.StudioBottomDrawer
import com.kimo.design.components.StudioExpressiveButtonGroup
import com.kimo.design.components.StudioIconButton
import com.kimo.design.components.StudioNotificationBanner
import com.kimo.design.components.StudioNotificationType
import com.kimo.design.components.StudioPrimaryPillButton
import com.kimo.design.components.StudioSettingSwitchRow
import com.kimo.design.components.StudioSurfaceCard
import com.kimo.design.tokens.KimoSpacing
import java.util.Locale
import kotlin.math.roundToInt

data class FillerRemovalUiState(
    val isAnalyzing: Boolean = false,
    val candidates: List<FillerCandidate> = emptyList(),
    val lastNotice: String? = null,
    val hasAppliedFillerCuts: Boolean = false,
    val preserveMusicAndVoiceover: Boolean = true
)

@Composable
fun StudioFillerRemovalDrawer(
    uiState: FillerRemovalUiState,
    hapticsEnabled: Boolean,
    onAnalyzeFillers: (
        sourceTarget: CaptionSourceTarget,
        mode: FillerRemovalMode,
        customWords: String,
        minPauseMs: Long
    ) -> Unit,
    onToggleCandidateAccepted: (String) -> Unit,
    onSetAllCandidatesAccepted: (Boolean) -> Unit,
    onPreviewCandidateUs: (Long) -> Unit,
    onTogglePreserveIndependentAudio: (Boolean) -> Unit,
    onApplyAcceptedCuts: () -> Unit,
    onUndoAllFillerCuts: () -> Unit,
    onDismiss: () -> Unit
) {
    var selectedSource by rememberSaveable { mutableStateOf(CaptionSourceTarget.ALL_TIMELINE_VIDEOS) }
    var selectedMode by rememberSaveable { mutableStateOf(FillerRemovalMode.FILLERS_AND_PAUSES) }
    var customDictionary by rememberSaveable { mutableStateOf("") }
    var minPauseMs by rememberSaveable { mutableLongStateOf(650L) }

    val acceptedCount = uiState.candidates.count { it.accepted }
    val acceptedSavingsSec = uiState.candidates
        .filter { it.accepted }
        .sumOf { (it.targetCutEndTimelineUs - it.startTimelineUs).coerceAtLeast(0L) } / 1_000_000f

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
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoFixHigh,
                        contentDescription = "Filler Word Removal",
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column {
                        Text(
                            text = "Filler & Pause Removal",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "English + Hindi/Hinglish fillers • Non-destructive ripple cuts",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (uiState.hasAppliedFillerCuts) {
                    StudioBorderlessButton(
                        text = "Undo All",
                        leadingIcon = Icons.AutoMirrored.Filled.Undo,
                        onClick = onUndoAllFillerCuts,
                        hapticsEnabled = hapticsEnabled,
                        testTag = "filler_undo_all_button"
                    )
                }
            }

            // Source target selector
            Text(
                text = "Audio Source",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    CaptionSourceTarget.SELECTED_VIDEO,
                    CaptionSourceTarget.ALL_TIMELINE_VIDEOS,
                    CaptionSourceTarget.ALL_VIDEO_AUDIO_TRACKS,
                    CaptionSourceTarget.SELECTED_AUDIO_TRACK,
                    CaptionSourceTarget.VOICEOVER_TRACK,
                    CaptionSourceTarget.ENTIRE_TIMELINE_MIX
                ).forEach { target ->
                    FilterChip(
                        selected = selectedSource == target,
                        onClick = { selectedSource = target },
                        label = { Text(target.label) },
                        modifier = Modifier.testTag("filler_source_${target.name.lowercase()}")
                    )
                }
            }

            // Mode selector
            Text(
                text = "Cleanup Mode",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            StudioExpressiveButtonGroup(
                items = FillerRemovalMode.entries,
                selectedItem = selectedMode,
                labelFor = { it.label },
                onSelect = { selectedMode = it },
                hapticsEnabled = hapticsEnabled,
                testTagPrefix = "filler_mode"
            )
            Text(
                text = selectedMode.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (selectedMode != FillerRemovalMode.FILLERS_ONLY) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Minimum Pause Duration",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${minPauseMs}ms",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Slider(
                    value = minPauseMs.toFloat(),
                    onValueChange = { minPauseMs = it.roundToInt().toLong() },
                    valueRange = 400f..1800f,
                    modifier = Modifier.testTag("filler_pause_threshold_slider")
                )
            }

            OutlinedTextField(
                value = customDictionary,
                onValueChange = { customDictionary = it },
                label = { Text("Custom Filler Words (comma-separated)") },
                placeholder = { Text("e.g. literally, matlab ki, sort of, haan toh") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("filler_custom_dictionary_input")
            )

            StudioSettingSwitchRow(
                title = "Preserve Independent Music & Voiceover Tracks",
                checked = uiState.preserveMusicAndVoiceover,
                onCheckedChange = onTogglePreserveIndependentAudio,
                hapticsEnabled = hapticsEnabled,
                testTag = "filler_preserve_music_vo_switch"
            )

            StudioPrimaryPillButton(
                text = if (uiState.isAnalyzing) "Analyzing Audio & Transcripts…" else "Detect Fillers & Pauses",
                leadingIcon = if (uiState.isAnalyzing) null else Icons.Default.AutoFixHigh,
                enabled = !uiState.isAnalyzing,
                onClick = {
                    onAnalyzeFillers(selectedSource, selectedMode, customDictionary, minPauseMs)
                },
                hapticsEnabled = hapticsEnabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("filler_analyze_button")
            )

            if (uiState.isAnalyzing) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Scanning speech windows and pauses…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            uiState.lastNotice?.let { msg ->
                StudioNotificationBanner(
                    visible = true,
                    message = msg,
                    type = if (uiState.candidates.isEmpty()) StudioNotificationType.INFO else StudioNotificationType.SUCCESS,
                    onDismiss = {},
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (uiState.candidates.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Review (${acceptedCount}/${uiState.candidates.size} • -${String.format(Locale.US, "%.1f", acceptedSavingsSec)}s)",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        StudioBorderlessButton(
                            text = "All",
                            onClick = { onSetAllCandidatesAccepted(true) },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "filler_accept_all"
                        )
                        StudioBorderlessButton(
                            text = "None",
                            onClick = { onSetAllCandidatesAccepted(false) },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "filler_reject_all"
                        )
                    }
                }

                uiState.candidates.forEach { cand ->
                    FillerCandidateRowCard(
                        candidate = cand,
                        hapticsEnabled = hapticsEnabled,
                        onPreview = { onPreviewCandidateUs(cand.startTimelineUs) },
                        onToggleAccept = { onToggleCandidateAccepted(cand.id) }
                    )
                }

                if (selectedMode != FillerRemovalMode.MANUAL_REVIEW_ONLY || acceptedCount > 0) {
                    StudioPrimaryPillButton(
                        text = "Apply $acceptedCount Synchronized Cuts",
                        leadingIcon = Icons.Default.ContentCut,
                        enabled = acceptedCount > 0,
                        onClick = onApplyAcceptedCuts,
                        hapticsEnabled = hapticsEnabled,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("filler_apply_cuts_button")
                    )
                }
            }
        }
    }
}

@Composable
private fun FillerCandidateRowCard(
    candidate: FillerCandidate,
    hapticsEnabled: Boolean,
    onPreview: () -> Unit,
    onToggleAccept: () -> Unit
) {
    val startSec = candidate.startTimelineUs / 1_000_000f
    val confPct = (candidate.confidence * 100f).roundToInt()
    val borderColor = if (candidate.accepted) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
    }
    StudioSurfaceCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("filler_candidate_${candidate.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StudioIconButton(
                icon = Icons.Default.PlayArrow,
                contentDescription = "Preview timestamp ${String.format(Locale.US, "%.1f", startSec)}s",
                onClick = onPreview,
                hapticsEnabled = hapticsEnabled,
                testTag = "filler_preview_${candidate.id}"
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = candidate.word,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = when (candidate.kind) {
                            FillerCandidateKind.LONG_PAUSE -> MaterialTheme.colorScheme.secondaryContainer
                            else -> MaterialTheme.colorScheme.primaryContainer
                        }
                    ) {
                        Text(
                            text = "${candidate.kind.label} • ${confPct}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = when (candidate.kind) {
                                FillerCandidateKind.LONG_PAUSE -> MaterialTheme.colorScheme.onSecondaryContainer
                                else -> MaterialTheme.colorScheme.onPrimaryContainer
                            },
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    text = "${String.format(Locale.US, "%.2f", startSec)}s • ${candidate.suggestedAction}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(
                onClick = onToggleAccept,
                shape = RoundedCornerShape(12.dp),
                color = if (candidate.accepted) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                },
                border = BorderStroke(1.dp, borderColor),
                modifier = Modifier.testTag("filler_toggle_${candidate.id}")
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (candidate.accepted) Icons.Default.Check else Icons.Default.Close,
                            contentDescription = if (candidate.accepted) "Accepted" else "Rejected",
                            tint = if (candidate.accepted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (candidate.accepted) "Cut" else "Keep",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (candidate.accepted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
