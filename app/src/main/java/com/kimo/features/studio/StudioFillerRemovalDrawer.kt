package com.kimo.features.studio

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kimo.core.asr.CaptionSourceTarget
import com.kimo.core.asr.FillerCandidate
import com.kimo.core.asr.FillerCandidateKind
import com.kimo.core.asr.FillerRemovalMode
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.design.components.EditsCustomActionPill
import com.kimo.design.components.EditsCustomChip
import com.kimo.design.components.EditsCustomPrimaryCta
import com.kimo.design.components.EditsCustomSectionContainer
import com.kimo.design.components.EditsCustomSegmentedBar
import com.kimo.design.components.EditsCustomSlider
import com.kimo.design.components.EditsCustomToggleRow
import com.kimo.design.components.StudioIconButton
import com.kimo.design.components.StudioLoadingSpinner
import com.kimo.design.components.StudioNotificationBanner
import com.kimo.design.components.StudioNotificationType
import com.kimo.design.tokens.KimoSpacing
import java.util.Locale
import kotlin.math.roundToInt

private enum class FillerDrawerTab(val label: String) {
    SCAN("Scan"),
    REVIEW("Review")
}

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

    var activeTab by rememberSaveable { mutableStateOf(FillerDrawerTab.SCAN) }
    var previousCandidateCount by rememberSaveable { mutableIntStateOf(uiState.candidates.size) }

    LaunchedEffect(uiState.candidates.size) {
        if (previousCandidateCount == 0 && uiState.candidates.isNotEmpty()) {
            activeTab = FillerDrawerTab.REVIEW
        }
        previousCandidateCount = uiState.candidates.size
    }

    val acceptedCount = uiState.candidates.count { it.accepted }
    val acceptedSavingsSec = uiState.candidates
        .filter { it.accepted }
        .sumOf { (it.targetCutEndTimelineUs - it.startTimelineUs).coerceAtLeast(0L) } / 1_000_000f

    val fillerTabs = listOf(
        EditsIconTabItem(FillerDrawerTab.SCAN, "Scan", "filler_tab_0", icon = EditorIcons.Effects),
        EditsIconTabItem(FillerDrawerTab.REVIEW, "Review", "filler_tab_1", icon = EditorIcons.Split)
    )

    KimoToolDrawer(
        title = "Filler & Pause Removal",
        subtitle = if (uiState.candidates.isEmpty()) {
            "${activeTab.label} · English + Hindi/Hinglish"
        } else {
            "${activeTab.label} · $acceptedCount/${uiState.candidates.size} selected"
        },
        tabs = fillerTabs,
        selectedTab = activeTab,
        onSelectTab = { activeTab = it },
        onDismiss = onDismiss,
        hapticsEnabled = hapticsEnabled,
        confirmTestTag = "filler_drawer_close",
        scrollableBody = true,
        animateTabChanges = true,
        bottomPadding = KimoSpacing.lg,
        headerTrailingContent = if (uiState.hasAppliedFillerCuts) {
            {
                EditsCustomActionPill(
                    text = "Undo All",
                    leadingIcon = EditorIcons.Undo,
                    onClick = onUndoAllFillerCuts,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "filler_undo_all_button"
                )
            }
        } else null
    ) { tab ->
        if (tab == FillerDrawerTab.SCAN) {
            EditsCustomSectionContainer {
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
                        EditsCustomChip(
                            label = target.label,
                            selected = selectedSource == target,
                            onClick = { selectedSource = target },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "filler_source_${target.name.lowercase()}"
                        )
                    }
                }

                Text(
                    text = "Cleanup Mode",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                EditsCustomSegmentedBar(
                    items = FillerRemovalMode.entries,
                    selectedItem = selectedMode,
                    labelFor = { it.label },
                    onSelect = { selectedMode = it },
                    scrollable = true,
                    hapticsEnabled = hapticsEnabled,
                    testTagPrefix = "filler_mode"
                )
                Text(
                    text = selectedMode.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (selectedMode != FillerRemovalMode.FILLERS_ONLY) {
                    EditsCustomSlider(
                        label = "Minimum Pause Duration",
                        valueText = "${minPauseMs}ms",
                        value = minPauseMs.toFloat(),
                        onValueChange = { minPauseMs = it.roundToInt().toLong() },
                        valueRange = 400f..1800f,
                        compact = true,
                        hapticsEnabled = hapticsEnabled,
                        testTag = "filler_pause_threshold_slider"
                    )
                }
            }

            OutlinedTextField(
                value = customDictionary,
                onValueChange = { customDictionary = it },
                label = { Text("Custom Filler Words (comma-separated)") },
                placeholder = { Text("e.g. literally, matlab ki, sort of, haan toh") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("filler_custom_dictionary_input")
            )

            EditsCustomToggleRow(
                title = "Preserve Independent Music & Voiceover Tracks",
                checked = uiState.preserveMusicAndVoiceover,
                onCheckedChange = onTogglePreserveIndependentAudio,
                hapticsEnabled = hapticsEnabled,
                showBottomDivider = false,
                testTag = "filler_preserve_music_vo_switch"
            )

            EditsCustomPrimaryCta(
                text = if (uiState.isAnalyzing) "Analyzing Audio & Transcripts…" else "Detect Fillers & Pauses",
                leadingIcon = if (uiState.isAnalyzing) null else EditorIcons.Effects,
                enabled = !uiState.isAnalyzing,
                onClick = {
                    onAnalyzeFillers(selectedSource, selectedMode, customDictionary, minPauseMs)
                },
                hapticsEnabled = hapticsEnabled,
                modifier = Modifier.testTag("filler_analyze_button")
            )

            if (uiState.isAnalyzing) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StudioLoadingSpinner(size = 20.dp, strokeWidth = 2.dp)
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
        } else {
            if (uiState.candidates.isEmpty()) {
                EditsDrawerEmptyState(
                    message = if (uiState.isAnalyzing) {
                        "Scanning speech windows and pauses…"
                    } else {
                        "Run a scan first to review filler words and pauses."
                    },
                    isLoading = uiState.isAnalyzing,
                    heightDp = 170,
                    actions = if (!uiState.isAnalyzing) {
                        {
                            EditsCustomActionPill(
                                text = "Go to Scan",
                                leadingIcon = EditorIcons.Effects,
                                selected = true,
                                onClick = { activeTab = FillerDrawerTab.SCAN },
                                hapticsEnabled = hapticsEnabled,
                                testTag = "filler_go_to_scan_button"
                            )
                        }
                    } else null
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Review ($acceptedCount/${uiState.candidates.size} • -${String.format(Locale.US, "%.1f", acceptedSavingsSec)}s)",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        EditsCustomActionPill(
                            text = "All",
                            onClick = { onSetAllCandidatesAccepted(true) },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "filler_accept_all"
                        )
                        EditsCustomActionPill(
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
                    EditsCustomPrimaryCta(
                        text = "Apply $acceptedCount Synchronized Cuts",
                        leadingIcon = EditorIcons.Split,
                        enabled = acceptedCount > 0,
                        onClick = onApplyAcceptedCuts,
                        hapticsEnabled = hapticsEnabled,
                        modifier = Modifier.testTag("filler_apply_cuts_button")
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
    EditsCustomSectionContainer(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("filler_candidate_${candidate.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StudioIconButton(
                icon = EditorIcons.Play,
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
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                when (candidate.kind) {
                                    FillerCandidateKind.LONG_PAUSE -> MaterialTheme.colorScheme.secondaryContainer
                                    else -> MaterialTheme.colorScheme.primaryContainer
                                }
                            )
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "${candidate.kind.label} • ${confPct}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = when (candidate.kind) {
                                FillerCandidateKind.LONG_PAUSE -> MaterialTheme.colorScheme.onSecondaryContainer
                                else -> MaterialTheme.colorScheme.onPrimaryContainer
                            }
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
            EditsCustomChip(
                label = if (candidate.accepted) "Cut" else "Keep",
                leadingIcon = if (candidate.accepted) AppIcons.Check else AppIcons.Close,
                selected = candidate.accepted,
                onClick = onToggleAccept,
                hapticsEnabled = hapticsEnabled,
                testTag = "filler_toggle_${candidate.id}"
            )
        }
    }
}
