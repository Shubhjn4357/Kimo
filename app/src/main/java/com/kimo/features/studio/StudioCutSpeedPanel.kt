package com.kimo.features.studio

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kimo.R
import com.kimo.core.audio.SilenceGapInterval
import com.kimo.core.audio.StudioSilenceTrimEngine
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.SpeedRampPoint
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.AudioIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.core.ui.icons.MediaIcons
import com.kimo.design.components.EditsCustomActionPill
import com.kimo.design.components.EditsCustomChip
import com.kimo.design.components.EditsCustomDivider
import com.kimo.design.components.EditsCustomSectionContainer
import com.kimo.design.components.EditsCustomSegmentedBar
import com.kimo.design.components.EditsCustomSlider
import com.kimo.design.components.EditsUnderlineTabRow
import com.kimo.design.tokens.KimoDesign
import com.kimo.design.tokens.KimoHaptics
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

private enum class CutSpeedSimpleTab(val label: String) {
    ESSENTIALS("Essentials"),
    PRO_CUT("Pro Cut")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudioCutSpeedPanel(
    selectedClip: EditorClip?,
    effectiveVisualClip: EditorClip?,
    selectedTrackId: String?,
    playheadUs: Long,
    totalDurationUs: Long,
    canExtractAudio: Boolean,
    hasCopiedAttributes: Boolean,
    reversingProgressByClipId: Map<String, Float>,
    hapticsEnabled: Boolean,
    onPausePlayback: () -> Unit,
    onSeekToUs: (Long) -> Unit,
    onDismissTool: () -> Unit,
    onSplitAtPlayhead: (Long) -> Boolean,
    onDuplicateSelectedClip: () -> Unit,
    onRequestDeleteClip: () -> Unit,
    onInsertFreezeFrameAtPlayhead: (Long) -> Unit,
    onToggleReverseSelectedClip: () -> Unit,
    onExtractAudioFromVideo: () -> Unit,
    onStepFrames: (Int) -> Long,
    onCopyClipAttributes: () -> Unit,
    onOpenPasteAttributes: () -> Unit,
    onOpenAiAnalyzeDrawer: () -> Unit,
    onToggleSelectedClipMirror: (Boolean) -> Unit,
    onMoveClip: (String, String, Long, Long) -> Boolean,
    onSlipSelectedClipSourceWindow: (Long) -> Unit,
    onDetectBeatsForSelectedClip: (Float) -> Unit,
    onSplitClipAtNextBeat: (Long) -> Unit,
    onUpdateSelectedClipSpeed: (Float) -> Unit,
    onUpdateSelectedClipSpeedRamp: (String?, List<SpeedRampPoint>, Boolean) -> Unit,
    project: EditorProject? = null,
    waveformsByKey: Map<String, List<Float>> = emptyMap(),
    onAutoCutSilenceGaps: (List<SilenceGapInterval>) -> Unit = {},
    onApplySmartProjectEdit: (EditorProject, String) -> Unit = { _, _ -> },
    onReplaceClipWithUri: (String?, String, Uri) -> Unit = { _, _, _ -> },
    modifier: Modifier = Modifier
) {
    var activeTab by rememberSaveable { mutableStateOf(CutSpeedSimpleTab.ESSENTIALS) }
    var showMulticamDialog by rememberSaveable { mutableStateOf(false) }
    var smartActionHint by remember { mutableStateOf<String?>(null) }
    var pendingReplaceTrackId by remember { mutableStateOf<String?>(null) }
    var pendingReplaceClipId by remember { mutableStateOf<String?>(null) }
    val replaceClipPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val clipId = pendingReplaceClipId
        val trackId = pendingReplaceTrackId
        pendingReplaceClipId = null
        pendingReplaceTrackId = null
        if (uri != null && clipId != null) {
            onReplaceClipWithUri(trackId, clipId, uri)
        }
    }

    if (showMulticamDialog && project != null) {
        StudioMulticamDialog(
            project = project,
            playheadUs = playheadUs,
            waveformsByKey = waveformsByKey,
            hapticsEnabled = hapticsEnabled,
            onDismiss = { showMulticamDialog = false },
            onApplyOffsetToClip = { trackId, clipId, newStartUs ->
                onMoveClip(trackId, clipId, newStartUs, playheadUs)
            },
            onSplitAtAngleSwitchUs = { switchUs ->
                onSplitAtPlayhead(switchUs)
            }
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("studio_cut_speed_panel"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        EditsUnderlineTabRow(
            items = CutSpeedSimpleTab.entries,
            selectedItem = activeTab,
            labelProvider = { it.label },
            onSelect = { activeTab = it },
            hapticsEnabled = hapticsEnabled,
            testTagPrefix = "cut_speed_tab"
        )

        when (activeTab) {
            CutSpeedSimpleTab.ESSENTIALS -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CutPrimaryTile(
                        label = stringResource(R.string.studio_split),
                        icon = EditorIcons.Split,
                        selected = true,
                        enabled = totalDurationUs > 0L,
                        isDestructive = false,
                        hapticsEnabled = hapticsEnabled,
                        onClick = {
                            onPausePlayback()
                            onSplitAtPlayhead(playheadUs)
                        },
                        testTag = "studio_action_split",
                        modifier = Modifier.weight(1f)
                    )
                    CutPrimaryTile(
                        label = stringResource(R.string.studio_duplicate),
                        icon = AppIcons.Copy,
                        selected = false,
                        enabled = selectedClip != null,
                        isDestructive = false,
                        hapticsEnabled = hapticsEnabled,
                        onClick = onDuplicateSelectedClip,
                        testTag = "studio_action_duplicate",
                        modifier = Modifier.weight(1f)
                    )
                    CutPrimaryTile(
                        label = stringResource(R.string.studio_delete),
                        icon = AppIcons.Delete,
                        selected = false,
                        enabled = selectedClip != null,
                        isDestructive = true,
                        hapticsEnabled = hapticsEnabled,
                        onClick = onRequestDeleteClip,
                        testTag = "studio_action_delete_clip",
                        modifier = Modifier.weight(1f)
                    )
                }

                if (selectedClip != null) {
                    val speedOptions = listOf(0.5f, 1.0f, 1.5f, 2.0f)
                    EditsCustomSectionContainer {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Clip Speed",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (selectedClip.speedRampPoints.isNotEmpty()) {
                                Text(
                                    text = selectedClip.speedRampPresetName ?: "Custom Curve",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        EditsCustomSegmentedBar(
                            items = speedOptions,
                            selectedItem = speedOptions.minByOrNull { abs(it - selectedClip.speed) } ?: 1.0f,
                            labelFor = { "${it}x" },
                            onSelect = onUpdateSelectedClipSpeed,
                            hapticsEnabled = hapticsEnabled,
                            testTagPrefix = "studio_clip_speed"
                        )
                    }
                }

                if (project != null && totalDurationUs > 0L) {
                    AutoCutSilenceCard(
                        project = project,
                        waveformsByKey = waveformsByKey,
                        hapticsEnabled = hapticsEnabled,
                        onRemoveSilences = { gaps ->
                            onPausePlayback()
                            onAutoCutSilenceGaps(gaps)
                        }
                    )
                }
            }

            CutSpeedSimpleTab.PRO_CUT -> {
                val activeRevProgress = selectedClip?.let { reversingProgressByClipId[it.id] }
                val reverseBtnLabel = when {
                    activeRevProgress != null -> "Rev ${(activeRevProgress * 100f).roundToInt().coerceIn(0, 100)}%"
                    selectedClip?.isReversed == true -> "Reversed"
                    else -> "Reverse"
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    EditsCustomActionPill(
                        text = "Freeze",
                        leadingIcon = MediaIcons.Image,
                        enabled = totalDurationUs > 0L,
                        onClick = {
                            onPausePlayback()
                            onInsertFreezeFrameAtPlayhead(playheadUs)
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "studio_action_freeze_frame"
                    )
                    EditsCustomActionPill(
                        text = reverseBtnLabel,
                        leadingIcon = AppIcons.Refresh,
                        selected = selectedClip?.isReversed == true || activeRevProgress != null,
                        enabled = selectedClip != null && !selectedClip.isFreezeFrame,
                        onClick = {
                            onPausePlayback()
                            onToggleReverseSelectedClip()
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "studio_action_reverse_clip"
                    )
                    EditsCustomActionPill(
                        text = "Mirror H",
                        leadingIcon = EditorIcons.Flip,
                        selected = selectedClip?.transform?.flipHorizontal == true,
                        enabled = effectiveVisualClip != null,
                        onClick = { onToggleSelectedClipMirror(true) },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "studio_action_mirror_h"
                    )
                    EditsCustomActionPill(
                        text = "Mirror V",
                        leadingIcon = EditorIcons.Flip,
                        selected = selectedClip?.transform?.flipVertical == true,
                        enabled = effectiveVisualClip != null,
                        onClick = { onToggleSelectedClipMirror(false) },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "studio_action_mirror_v"
                    )
                    EditsCustomActionPill(
                        text = "-1F",
                        leadingIcon = AppIcons.ChevronLeft,
                        onClick = {
                            onPausePlayback()
                            onSeekToUs(onStepFrames(-1))
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "studio_step_back_button"
                    )
                    EditsCustomActionPill(
                        text = "+1F",
                        leadingIcon = AppIcons.ChevronRight,
                        onClick = {
                            onPausePlayback()
                            onSeekToUs(onStepFrames(1))
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "studio_step_forward_button"
                    )
                    EditsCustomActionPill(
                        text = "Slip -0.25s",
                        leadingIcon = EditorIcons.Rewind,
                        enabled = selectedClip != null,
                        onClick = { onSlipSelectedClipSourceWindow(-250_000L) },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "studio_action_slip_back"
                    )
                    EditsCustomActionPill(
                        text = "Slip +0.25s",
                        leadingIcon = EditorIcons.FastForward,
                        enabled = selectedClip != null,
                        onClick = { onSlipSelectedClipSourceWindow(250_000L) },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "studio_action_slip_forward"
                    )
                    EditsCustomActionPill(
                        text = "Nudge -0.5s",
                        leadingIcon = EditorIcons.Rewind,
                        enabled = selectedClip != null && selectedTrackId != null,
                        onClick = {
                            val clip = selectedClip ?: return@EditsCustomActionPill
                            val trackId = selectedTrackId ?: return@EditsCustomActionPill
                            onMoveClip(trackId, clip.id, (clip.timelineStartUs - 500_000L).coerceAtLeast(0L), playheadUs)
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "studio_action_nudge_back"
                    )
                    EditsCustomActionPill(
                        text = "Nudge +0.5s",
                        leadingIcon = EditorIcons.FastForward,
                        enabled = selectedClip != null && selectedTrackId != null,
                        onClick = {
                            val clip = selectedClip ?: return@EditsCustomActionPill
                            val trackId = selectedTrackId ?: return@EditsCustomActionPill
                            onMoveClip(trackId, clip.id, clip.timelineStartUs + 500_000L, playheadUs)
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "studio_action_nudge_forward"
                    )
                    EditsCustomActionPill(
                        text = "Copy FX",
                        leadingIcon = AppIcons.Copy,
                        enabled = selectedClip != null || effectiveVisualClip != null,
                        onClick = onCopyClipAttributes,
                        hapticsEnabled = hapticsEnabled,
                        testTag = "studio_cut_copy_fx_button"
                    )
                    if (hasCopiedAttributes) {
                        EditsCustomActionPill(
                            text = "Paste FX",
                            leadingIcon = AppIcons.Sparkle,
                            selected = true,
                            onClick = onOpenPasteAttributes,
                            hapticsEnabled = hapticsEnabled,
                            testTag = "studio_cut_paste_fx_button"
                        )
                    }
                    if (canExtractAudio) {
                        EditsCustomActionPill(
                            text = "Extract Audio",
                            leadingIcon = AudioIcons.MusicNote,
                            onClick = {
                                onPausePlayback()
                                onExtractAudioFromVideo()
                            },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "studio_action_extract_audio"
                        )
                    }
                    EditsCustomActionPill(
                        text = "Detect Beats",
                        leadingIcon = AudioIcons.Waveform,
                        enabled = selectedClip != null || totalDurationUs > 0L,
                        onClick = { onDetectBeatsForSelectedClip(0.55f) },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "studio_action_detect_beats"
                    )
                    EditsCustomActionPill(
                        text = "Split Beat",
                        leadingIcon = EditorIcons.Split,
                        enabled = totalDurationUs > 0L,
                        onClick = {
                            onPausePlayback()
                            onSplitClipAtNextBeat(playheadUs)
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "studio_action_split_next_beat"
                    )
                    if (project != null) {
                        EditsCustomActionPill(
                            text = "Punch-In",
                            leadingIcon = EditorIcons.Split,
                            onClick = {
                                onPausePlayback()
                                val (updated, applied) = com.kimo.core.timeline.EditorSmartActionsEngine.applyAlternatingPunchIn(
                                    project = project,
                                    trackId = selectedTrackId
                                )
                                if (updated != project) {
                                    smartActionHint = null
                                    onApplySmartProjectEdit(
                                        updated,
                                        if (applied) "Punch-In 1.12x applied to alternating cuts" else "Punch-In reset to 1.0x"
                                    )
                                } else {
                                    smartActionHint = "Split your clip into 2+ cuts first to alternate Punch-In zoom."
                                }
                            },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "studio_action_punch_in"
                        )
                        EditsCustomActionPill(
                            text = "Beat Montage",
                            leadingIcon = AudioIcons.Waveform,
                            onClick = {
                                onPausePlayback()
                                val (updated, alignedCount) = com.kimo.core.timeline.EditorSmartActionsEngine.buildBeatCutMontage(
                                    project = project,
                                    trackId = selectedTrackId
                                )
                                if (alignedCount > 0 && updated != project) {
                                    smartActionHint = null
                                    onApplySmartProjectEdit(
                                        updated,
                                        "Beat Montage synced $alignedCount cuts to beat"
                                    )
                                } else {
                                    smartActionHint = "Tap Detect Beats first so Montage can snap cuts to the rhythm."
                                }
                            },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "studio_action_beat_montage"
                        )
                        EditsCustomActionPill(
                            text = "Close Gaps",
                            leadingIcon = EditorIcons.FastForward,
                            onClick = {
                                onPausePlayback()
                                val (updated, closedCount) = com.kimo.core.timeline.EditorSmartActionsEngine.closeAllGaps(
                                    project = project,
                                    primaryTrackId = selectedTrackId
                                )
                                if (closedCount > 0 && updated != project) {
                                    smartActionHint = null
                                    onApplySmartProjectEdit(
                                        updated,
                                        if (closedCount == 1) "Closed 1 timeline gap" else "Closed $closedCount timeline gaps"
                                    )
                                } else {
                                    smartActionHint = "Timeline is already tight — no empty gaps found."
                                }
                            },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "studio_action_close_gaps"
                        )
                        EditsCustomActionPill(
                            text = "J/L Polish",
                            leadingIcon = AudioIcons.Waveform,
                            onClick = {
                                onPausePlayback()
                                val (updated, applied) = com.kimo.core.timeline.EditorSmartActionsEngine.applyAutoJLCutPolish(
                                    project = project,
                                    trackId = selectedTrackId
                                )
                                if (updated != project) {
                                    smartActionHint = null
                                    onApplySmartProjectEdit(
                                        updated,
                                        if (applied) "Auto J/L-Cut audio overlap applied" else "J/L-Cut overlaps reset"
                                    )
                                } else {
                                    smartActionHint = "Split into 2+ cuts first to add smooth J/L-Cut audio overlaps."
                                }
                            },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "studio_action_jl_polish"
                        )
                        EditsCustomActionPill(
                            text = "Hook Teaser",
                            leadingIcon = AppIcons.Sparkle,
                            onClick = {
                                onPausePlayback()
                                val (updated, created) = com.kimo.core.timeline.EditorSmartActionsEngine.buildHookTeaser(
                                    project = project,
                                    trackId = selectedTrackId,
                                    selectedClipId = selectedClip?.id,
                                    waveformsByKey = waveformsByKey
                                )
                                if (created && updated != project) {
                                    smartActionHint = null
                                    onApplySmartProjectEdit(updated, "Added 2.4s Hook Teaser at start")
                                } else {
                                    smartActionHint = "Add a video clip first to generate a Hook Teaser intro."
                                }
                            },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "studio_action_hook_teaser"
                        )
                        EditsCustomActionPill(
                            text = "Reframe All",
                            leadingIcon = EditorIcons.AspectRatio,
                            onClick = {
                                onPausePlayback()
                                val (updated, count) = com.kimo.core.timeline.EditorSmartActionsEngine.batchAutoReframe(
                                    project = project,
                                    trackId = selectedTrackId
                                )
                                if (count > 0 && updated != project) {
                                    smartActionHint = null
                                    onApplySmartProjectEdit(
                                        updated,
                                        if (count == 1) "Reframed 1 clip to canvas" else "Reframed $count clips to canvas"
                                    )
                                } else {
                                    smartActionHint = "All clips already match this canvas aspect ratio."
                                }
                            },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "studio_action_batch_reframe"
                        )
                        if (selectedClip != null) {
                            EditsCustomActionPill(
                                text = "Replace",
                                leadingIcon = MediaIcons.Image,
                                onClick = {
                                    onPausePlayback()
                                    pendingReplaceTrackId = selectedTrackId
                                    pendingReplaceClipId = selectedClip.id
                                    replaceClipPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                    )
                                },
                                hapticsEnabled = hapticsEnabled,
                                testTag = "studio_action_replace_clip"
                            )
                        }
                        EditsCustomActionPill(
                            text = "Multicam",
                            leadingIcon = EditorIcons.Layers,
                            onClick = {
                                onPausePlayback()
                                showMulticamDialog = true
                            },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "studio_action_multicam_sync"
                        )
                    }
                    EditsCustomActionPill(
                        text = "Smart Cuts",
                        leadingIcon = AppIcons.Sparkle,
                        onClick = {
                            onPausePlayback()
                            onDismissTool()
                            onOpenAiAnalyzeDrawer()
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "cut_open_ai_analyze_button"
                    )
                }

                val hintText = smartActionHint
                if (!hintText.isNullOrBlank()) {
                    Text(
                        text = hintText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .padding(horizontal = 4.dp)
                            .testTag("studio_smart_action_hint")
                    )
                }

                if (selectedClip != null) {
                    EditsCustomDivider()
                    val rampPresets = remember {
                        listOf(
                            "Normal" to emptyList(),
                            "Hero" to listOf(
                                SpeedRampPoint(0f, 2.8f),
                                SpeedRampPoint(0.30f, 0.35f),
                                SpeedRampPoint(0.70f, 0.35f),
                                SpeedRampPoint(1f, 2.6f)
                            ),
                            "Montage" to listOf(
                                SpeedRampPoint(0f, 1.2f),
                                SpeedRampPoint(0.25f, 3.6f),
                                SpeedRampPoint(0.55f, 0.55f),
                                SpeedRampPoint(0.80f, 3.2f),
                                SpeedRampPoint(1f, 1.0f)
                            ),
                            "Bullet" to listOf(
                                SpeedRampPoint(0f, 4.5f),
                                SpeedRampPoint(0.28f, 0.30f),
                                SpeedRampPoint(0.76f, 0.45f),
                                SpeedRampPoint(1f, 3.8f)
                            ),
                            "Jump Cut" to listOf(
                                SpeedRampPoint(0f, 4.2f),
                                SpeedRampPoint(0.40f, 0.50f),
                                SpeedRampPoint(0.60f, 0.50f),
                                SpeedRampPoint(1f, 4.2f)
                            )
                        )
                    }
                    InteractiveSpeedCurveCard(
                        selectedClip = selectedClip,
                        rampPresets = rampPresets,
                        hapticsEnabled = hapticsEnabled,
                        onUpdateSpeedRamp = onUpdateSelectedClipSpeedRamp
                    )
                }
            }
        }
    }
}

@Composable
private fun AutoCutSilenceCard(
    project: EditorProject,
    waveformsByKey: Map<String, List<Float>>,
    hapticsEnabled: Boolean,
    onRemoveSilences: (List<SilenceGapInterval>) -> Unit
) {
    var thresholdNorm by rememberSaveable { mutableFloatStateOf(0.14f) }
    var minPauseMs by rememberSaveable { mutableLongStateOf(450L) }

    val detection = remember(project.tracks, project.subtitles, waveformsByKey, thresholdNorm, minPauseMs) {
        StudioSilenceTrimEngine.detectSilenceGaps(
            project = project,
            waveformsByKey = waveformsByKey,
            thresholdNorm = thresholdNorm,
            minSilenceMs = minPauseMs
        )
    }
    val savedSec = detection.totalSavedUs / 1_000_000f
    val dangerColor = KimoDesign.colors.destructive
    val waveColor = KimoDesign.colors.trackAudio

    EditsCustomSectionContainer(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("studio_auto_cut_silence_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Auto-Cut Silence",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (detection.gapCount > 0) {
                        String.format(Locale.US, "%d pauses found • saves %.1fs", detection.gapCount, savedSec)
                    } else {
                        "Adjust sensitivity to highlight breathing pauses"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (detection.gapCount > 0) dangerColor else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(
                        if (detection.gapCount > 0) dangerColor.copy(alpha = 0.16f)
                        else MaterialTheme.colorScheme.surfaceContainerHigh
                    )
                    .padding(horizontal = 9.dp, vertical = 4.dp)
            ) {
                Text(
                    text = if (detection.gapCount > 0) String.format(Locale.US, "-%.1fs", savedSec) else "Clean",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (detection.gapCount > 0) dangerColor else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Visual timeline waveform with highlighted red silence blocks
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                .padding(horizontal = 6.dp, vertical = 4.dp)
                .testTag("studio_silence_waveform_canvas")
        ) {
            val overview = detection.waveformOverview
            val totalDur = detection.timelineDurationUs.coerceAtLeast(1L)
            // Red silence gap highlight blocks
            detection.gaps.forEach { gap ->
                val x0 = (gap.startUs.toFloat() / totalDur.toFloat()).coerceIn(0f, 1f) * size.width
                val x1 = (gap.endUs.toFloat() / totalDur.toFloat()).coerceIn(0f, 1f) * size.width
                drawRoundRect(
                    color = dangerColor.copy(alpha = 0.28f),
                    topLeft = Offset(x0, 0f),
                    size = Size((x1 - x0).coerceAtLeast(3f), size.height),
                    cornerRadius = CornerRadius(4f, 4f)
                )
            }
            // Threshold line
            val threshY = size.height * (1f - thresholdNorm.coerceIn(0.03f, 0.5f))
            drawLine(
                color = dangerColor.copy(alpha = 0.55f),
                start = Offset(0f, threshY),
                end = Offset(size.width, threshY),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
            )
            // Waveform bars
            if (overview.isNotEmpty()) {
                val slotW = size.width / overview.size
                val barW = (slotW * 0.62f).coerceAtLeast(2f)
                overview.forEachIndexed { idx, amp ->
                    val x = idx * slotW + (slotW - barW) / 2f
                    val h = (amp * size.height * 0.92f).coerceAtLeast(3f)
                    val isSilent = amp <= thresholdNorm
                    drawRoundRect(
                        color = if (isSilent) dangerColor.copy(alpha = 0.72f) else waveColor.copy(alpha = 0.85f),
                        topLeft = Offset(x, size.height - h),
                        size = Size(barW, h),
                        cornerRadius = CornerRadius(3f, 3f)
                    )
                }
            }
        }

        EditsCustomSlider(
            label = "Sensitivity",
            value = thresholdNorm,
            valueRange = 0.04f..0.38f,
            valueText = "${(thresholdNorm * 100f).roundToInt()}%",
            onValueChange = { thresholdNorm = it },
            compact = true,
            hapticsEnabled = hapticsEnabled,
            testTag = "studio_silence_threshold_slider"
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf(300L to "0.3s", 450L to "0.5s", 800L to "0.8s").forEach { (ms, label) ->
                EditsCustomChip(
                    label = label,
                    selected = minPauseMs == ms,
                    onClick = { minPauseMs = ms },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "studio_silence_min_$ms"
                )
            }
            Box(modifier = Modifier.weight(1f))
            EditsCustomActionPill(
                text = if (detection.gapCount > 0) "Cut ${detection.gapCount} Pauses" else "No Pauses",
                leadingIcon = EditorIcons.Split,
                selected = detection.gapCount > 0,
                enabled = detection.gapCount > 0,
                onClick = { onRemoveSilences(detection.gaps) },
                hapticsEnabled = hapticsEnabled,
                testTag = "studio_silence_apply_cut_btn"
            )
        }
    }
}

@Composable
private fun InteractiveSpeedCurveCard(
    selectedClip: EditorClip,
    rampPresets: List<Pair<String, List<SpeedRampPoint>>>,
    hapticsEnabled: Boolean,
    onUpdateSpeedRamp: (String?, List<SpeedRampPoint>, Boolean) -> Unit
) {
    val view = LocalView.current
    val activeRampName = selectedClip.speedRampPresetName ?: "Normal"
    val basePoints = remember(selectedClip.id, selectedClip.speedRampPoints, selectedClip.speed) {
        if (selectedClip.speedRampPoints.size >= 2) {
            selectedClip.speedRampPoints.sortedBy { it.positionFraction }
        } else {
            listOf(
                SpeedRampPoint(0f, selectedClip.speed.coerceIn(0.2f, 6.0f)),
                SpeedRampPoint(0.5f, selectedClip.speed.coerceIn(0.2f, 6.0f)),
                SpeedRampPoint(1f, selectedClip.speed.coerceIn(0.2f, 6.0f))
            )
        }
    }
    var draftPoints by remember(selectedClip.id, selectedClip.speedRampPoints, selectedClip.speed) {
        mutableStateOf(basePoints)
    }
    var activePointIndex by remember { mutableIntStateOf(-1) }
    var wasSnappedTo1x by remember { mutableStateOf(false) }

    val latestPoints by rememberUpdatedState(draftPoints)
    val latestBlend by rememberUpdatedState(selectedClip.speedRampOpticalBlend)
    val latestOnUpdate by rememberUpdatedState(onUpdateSpeedRamp)

    val curveTint = MaterialTheme.colorScheme.primary
    val accentColor = KimoDesign.colors.info
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)

    EditsCustomSectionContainer(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("studio_speed_ramp_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Speed Curve Graph",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (activePointIndex in draftPoints.indices) {
                        val pt = draftPoints[activePointIndex]
                        String.format(Locale.US, "Node %d • %.2fx at %d%%", activePointIndex + 1, pt.speedMultiplier, (pt.positionFraction * 100).roundToInt())
                    } else {
                        "Drag nodes vertically (0.2x–6.0x) or pick a curve"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (activePointIndex >= 0) curveTint else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            EditsCustomChip(
                label = if (selectedClip.speedRampOpticalBlend) "Smooth: ON" else "Smooth: OFF",
                selected = selectedClip.speedRampOpticalBlend,
                onClick = {
                    onUpdateSpeedRamp(
                        selectedClip.speedRampPresetName,
                        draftPoints,
                        !selectedClip.speedRampOpticalBlend
                    )
                },
                hapticsEnabled = hapticsEnabled,
                testTag = "studio_speed_ramp_blend_toggle"
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            rampPresets.forEachIndexed { idx, (label, pts) ->
                EditsCustomChip(
                    label = label,
                    selected = activeRampName == label,
                    onClick = {
                        val applied = pts.ifEmpty {
                            listOf(SpeedRampPoint(0f, 1.0f), SpeedRampPoint(0.5f, 1.0f), SpeedRampPoint(1f, 1.0f))
                        }
                        draftPoints = applied
                        onUpdateSpeedRamp(
                            if (pts.isEmpty()) null else label,
                            pts,
                            selectedClip.speedRampOpticalBlend
                        )
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "studio_speed_ramp_preset_$idx"
                )
            }
        }

        // Interactive Draggable Smooth Cubic Speed-Curve Canvas (0.2x .. 6.0x)
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(126.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                .pointerInput(selectedClip.id) {
                    detectDragGestures(
                        onDragStart = { offset ->
                            val padX = 16.dp.toPx()
                            val padY = 14.dp.toPx()
                            val w = (size.width - padX * 2f).coerceAtLeast(1f)
                            val h = (size.height - padY * 2f).coerceAtLeast(1f)
                            val hitRadius = 28.dp.toPx()
                            var nearest = -1
                            var minDist = Float.MAX_VALUE
                            latestPoints.forEachIndexed { idx, pt ->
                                val px = padX + pt.positionFraction.coerceIn(0f, 1f) * w
                                val py = padY + (1f - speedToNorm(pt.speedMultiplier)) * h
                                val d = hypot(offset.x - px, offset.y - py)
                                if (d < hitRadius && d < minDist) {
                                    minDist = d
                                    nearest = idx
                                }
                            }
                            activePointIndex = nearest
                            if (nearest >= 0) {
                                KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                            }
                        },
                        onDragEnd = {
                            if (activePointIndex >= 0) {
                                latestOnUpdate("Custom", latestPoints, latestBlend)
                            }
                            activePointIndex = -1
                            wasSnappedTo1x = false
                        },
                        onDragCancel = {
                            activePointIndex = -1
                            wasSnappedTo1x = false
                        },
                        onDrag = { change, _ ->
                            val idx = activePointIndex
                            if (idx !in latestPoints.indices) return@detectDragGestures
                            change.consume()
                            val padX = 16.dp.toPx()
                            val padY = 14.dp.toPx()
                            val w = (size.width - padX * 2f).coerceAtLeast(1f)
                            val h = (size.height - padY * 2f).coerceAtLeast(1f)

                            val minX = if (idx == 0) 0f else if (idx == latestPoints.lastIndex) 1f else (latestPoints[idx - 1].positionFraction + 0.06f)
                            val maxX = if (idx == 0) 0f else if (idx == latestPoints.lastIndex) 1f else (latestPoints[idx + 1].positionFraction - 0.06f)
                            val nextFrac = ((change.position.x - padX) / w).coerceIn(minX, maxX)

                            val normY = (1f - (change.position.y - padY) / h).coerceIn(0f, 1f)
                            var nextSpeed = normToSpeed(normY)
                            // Magnetic snap to 1.0x reference line
                            if (abs(nextSpeed - 1.0f) < 0.12f) {
                                nextSpeed = 1.0f
                                if (!wasSnappedTo1x) {
                                    wasSnappedTo1x = true
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                }
                            } else {
                                wasSnappedTo1x = false
                            }

                            val mutable = latestPoints.toMutableList()
                            mutable[idx] = SpeedRampPoint(nextFrac, nextSpeed)
                            draftPoints = mutable
                        }
                    )
                }
                .testTag("studio_speed_curve_interactive_canvas")
        ) {
            val padX = 16.dp.toPx()
            val padY = 14.dp.toPx()
            val w = (size.width - padX * 2f).coerceAtLeast(1f)
            val h = (size.height - padY * 2f).coerceAtLeast(1f)

            // Reference horizontal lines for 0.5x, 1.0x (bold), 2.0x, 4.0x
            listOf(0.5f, 1.0f, 2.0f, 4.0f).forEach { spd ->
                val y = padY + (1f - speedToNorm(spd)) * h
                val isOneX = spd == 1.0f
                drawLine(
                    color = if (isOneX) accentColor.copy(alpha = 0.45f) else gridColor,
                    start = Offset(padX, y),
                    end = Offset(size.width - padX, y),
                    strokeWidth = if (isOneX) 1.4.dp.toPx() else 0.9.dp.toPx(),
                    pathEffect = if (isOneX) PathEffect.dashPathEffect(floatArrayOf(8f, 6f)) else null
                )
            }

            // Compute screen coords
            val coords = draftPoints.map { pt ->
                Offset(
                    x = padX + pt.positionFraction.coerceIn(0f, 1f) * w,
                    y = padY + (1f - speedToNorm(pt.speedMultiplier)) * h
                )
            }
            if (coords.size >= 2) {
                val curvePath = Path().apply {
                    moveTo(coords.first().x, coords.first().y)
                    for (i in 0 until coords.lastIndex) {
                        val p0 = coords[i]
                        val p1 = coords[i + 1]
                        val midX = (p0.x + p1.x) * 0.5f
                        cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
                    }
                }
                val fillPath = Path().apply {
                    addPath(curvePath)
                    lineTo(coords.last().x, size.height - padY)
                    lineTo(coords.first().x, size.height - padY)
                    close()
                }
                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(curveTint.copy(alpha = 0.28f), Color.Transparent),
                        startY = padY,
                        endY = size.height - padY
                    )
                )
                drawPath(
                    path = curvePath,
                    color = curveTint,
                    style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round)
                )
                coords.forEachIndexed { idx, center ->
                    val isDragging = idx == activePointIndex
                    if (isDragging) {
                        drawCircle(color = curveTint.copy(alpha = 0.24f), radius = 14.dp.toPx(), center = center)
                    }
                    drawCircle(color = Color.White, radius = if (isDragging) 7.5.dp.toPx() else 6.dp.toPx(), center = center)
                    drawCircle(color = if (isDragging) accentColor else curveTint, radius = if (isDragging) 5.dp.toPx() else 3.8.dp.toPx(), center = center)
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            EditsCustomActionPill(
                text = "+ Add Point",
                leadingIcon = AppIcons.Add,
                enabled = draftPoints.size < 7,
                onClick = {
                    // Insert midpoint in largest horizontal span
                    var bestIdx = 0
                    var bestSpan = -1f
                    for (i in 0 until draftPoints.lastIndex) {
                        val span = draftPoints[i + 1].positionFraction - draftPoints[i].positionFraction
                        if (span > bestSpan) {
                            bestSpan = span
                            bestIdx = i
                        }
                    }
                    val left = draftPoints[bestIdx]
                    val right = draftPoints[bestIdx + 1]
                    val newPt = SpeedRampPoint(
                        positionFraction = (left.positionFraction + right.positionFraction) * 0.5f,
                        speedMultiplier = ((left.speedMultiplier + right.speedMultiplier) * 0.5f).coerceIn(0.2f, 6.0f)
                    )
                    val next = (draftPoints + newPt).sortedBy { it.positionFraction }
                    draftPoints = next
                    onUpdateSpeedRamp("Custom", next, selectedClip.speedRampOpticalBlend)
                },
                hapticsEnabled = hapticsEnabled,
                modifier = Modifier.weight(1f),
                testTag = "studio_speed_curve_add_point"
            )
            EditsCustomActionPill(
                text = "Reset 1.0x",
                leadingIcon = AppIcons.Reset,
                onClick = {
                    val flat = listOf(SpeedRampPoint(0f, 1.0f), SpeedRampPoint(0.5f, 1.0f), SpeedRampPoint(1f, 1.0f))
                    draftPoints = flat
                    onUpdateSpeedRamp(null, emptyList(), selectedClip.speedRampOpticalBlend)
                },
                hapticsEnabled = hapticsEnabled,
                testTag = "studio_speed_curve_reset"
            )
        }
    }
}

// Piece-wise mapping so 0.2x..1.0x occupies lower 35% and 1.0x..6.0x occupies upper 65%
private fun speedToNorm(speed: Float): Float {
    val s = speed.coerceIn(0.2f, 6.0f)
    return if (s <= 1.0f) {
        ((s - 0.2f) / 0.8f) * 0.35f
    } else {
        0.35f + ((s - 1.0f) / 5.0f) * 0.65f
    }
}

private fun normToSpeed(norm: Float): Float {
    val n = norm.coerceIn(0f, 1f)
    return if (n <= 0.35f) {
        0.2f + (n / 0.35f) * 0.8f
    } else {
        1.0f + ((n - 0.35f) / 0.65f) * 5.0f
    }
}

@Composable
private fun CutPrimaryTile(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    enabled: Boolean,
    isDestructive: Boolean,
    hapticsEnabled: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val bgColor = when {
        isDestructive && enabled -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f)
        selected && enabled -> MaterialTheme.colorScheme.onSurface
        else -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.78f)
    }
    val fgColor = when {
        isDestructive && enabled -> MaterialTheme.colorScheme.onErrorContainer
        selected && enabled -> MaterialTheme.colorScheme.surface
        else -> MaterialTheme.colorScheme.onSurface
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically),
        modifier = modifier
            .defaultMinSize(minHeight = 56.dp)
            .alpha(if (enabled) 1f else 0.42f)
            .clip(RoundedCornerShape(14.dp))
            .background(bgColor)
            .clickable(enabled = enabled) {
                KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                onClick()
            }
            .padding(horizontal = 8.dp, vertical = 10.dp)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = fgColor,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = fgColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
