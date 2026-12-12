package com.kimo.features.studio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kimo.R
import com.kimo.core.model.EditorClip
import com.kimo.core.model.SpeedRampPoint
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.AudioIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.core.ui.icons.MediaIcons
import com.kimo.design.components.EditsUnderlineTabRow
import com.kimo.design.components.StudioBorderlessButton
import com.kimo.design.components.StudioExpressiveButtonGroup
import com.kimo.design.components.StudioSelectableChip
import com.kimo.design.tokens.KimoHaptics
import kotlin.math.abs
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
    modifier: Modifier = Modifier
) {
    var activeTab by rememberSaveable { mutableStateOf(CutSpeedSimpleTab.ESSENTIALS) }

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
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
                        StudioExpressiveButtonGroup(
                            items = speedOptions,
                            selectedItem = speedOptions.minByOrNull { abs(it - selectedClip.speed) } ?: 1.0f,
                            labelFor = { "${it}x" },
                            onSelect = onUpdateSelectedClipSpeed,
                            hapticsEnabled = hapticsEnabled,
                            testTagPrefix = "studio_clip_speed"
                        )
                    }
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
                    StudioBorderlessButton(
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
                    StudioBorderlessButton(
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
                    StudioBorderlessButton(
                        text = "Mirror H",
                        leadingIcon = EditorIcons.Flip,
                        selected = selectedClip?.transform?.flipHorizontal == true,
                        enabled = effectiveVisualClip != null,
                        onClick = { onToggleSelectedClipMirror(true) },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "studio_action_mirror_h"
                    )
                    StudioBorderlessButton(
                        text = "Mirror V",
                        leadingIcon = EditorIcons.Flip,
                        selected = selectedClip?.transform?.flipVertical == true,
                        enabled = effectiveVisualClip != null,
                        onClick = { onToggleSelectedClipMirror(false) },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "studio_action_mirror_v"
                    )
                    StudioBorderlessButton(
                        text = "-1F",
                        leadingIcon = AppIcons.ChevronLeft,
                        onClick = {
                            onPausePlayback()
                            onSeekToUs(onStepFrames(-1))
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "studio_step_back_button"
                    )
                    StudioBorderlessButton(
                        text = "+1F",
                        leadingIcon = AppIcons.ChevronRight,
                        onClick = {
                            onPausePlayback()
                            onSeekToUs(onStepFrames(1))
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "studio_step_forward_button"
                    )
                    StudioBorderlessButton(
                        text = "Slip -0.25s",
                        leadingIcon = EditorIcons.Rewind,
                        enabled = selectedClip != null,
                        onClick = { onSlipSelectedClipSourceWindow(-250_000L) },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "studio_action_slip_back"
                    )
                    StudioBorderlessButton(
                        text = "Slip +0.25s",
                        leadingIcon = EditorIcons.FastForward,
                        enabled = selectedClip != null,
                        onClick = { onSlipSelectedClipSourceWindow(250_000L) },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "studio_action_slip_forward"
                    )
                    StudioBorderlessButton(
                        text = "Nudge -0.5s",
                        leadingIcon = EditorIcons.Rewind,
                        enabled = selectedClip != null && selectedTrackId != null,
                        onClick = {
                            val clip = selectedClip ?: return@StudioBorderlessButton
                            val trackId = selectedTrackId ?: return@StudioBorderlessButton
                            onMoveClip(trackId, clip.id, (clip.timelineStartUs - 500_000L).coerceAtLeast(0L), playheadUs)
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "studio_action_nudge_back"
                    )
                    StudioBorderlessButton(
                        text = "Nudge +0.5s",
                        leadingIcon = EditorIcons.FastForward,
                        enabled = selectedClip != null && selectedTrackId != null,
                        onClick = {
                            val clip = selectedClip ?: return@StudioBorderlessButton
                            val trackId = selectedTrackId ?: return@StudioBorderlessButton
                            onMoveClip(trackId, clip.id, clip.timelineStartUs + 500_000L, playheadUs)
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "studio_action_nudge_forward"
                    )
                    StudioBorderlessButton(
                        text = "Copy FX",
                        leadingIcon = AppIcons.Copy,
                        enabled = selectedClip != null || effectiveVisualClip != null,
                        onClick = onCopyClipAttributes,
                        hapticsEnabled = hapticsEnabled,
                        testTag = "studio_cut_copy_fx_button"
                    )
                    if (hasCopiedAttributes) {
                        StudioBorderlessButton(
                            text = "Paste FX",
                            leadingIcon = AppIcons.Sparkle,
                            selected = true,
                            onClick = onOpenPasteAttributes,
                            hapticsEnabled = hapticsEnabled,
                            testTag = "studio_cut_paste_fx_button"
                        )
                    }
                    if (canExtractAudio) {
                        StudioBorderlessButton(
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
                    StudioBorderlessButton(
                        text = "Detect Beats",
                        leadingIcon = AudioIcons.Waveform,
                        enabled = selectedClip != null || totalDurationUs > 0L,
                        onClick = { onDetectBeatsForSelectedClip(0.55f) },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "studio_action_detect_beats"
                    )
                    StudioBorderlessButton(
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
                    StudioBorderlessButton(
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

                if (selectedClip != null) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
                    val rampPresets = remember {
                        listOf(
                            "Normal" to emptyList(),
                            "Hero Slow-Mo" to listOf(
                                SpeedRampPoint(0f, 2.4f),
                                SpeedRampPoint(0.32f, 0.4f),
                                SpeedRampPoint(0.68f, 0.4f),
                                SpeedRampPoint(1f, 2.2f)
                            ),
                            "Fast Flash" to listOf(
                                SpeedRampPoint(0f, 1.0f),
                                SpeedRampPoint(0.5f, 3.5f),
                                SpeedRampPoint(1f, 1.0f)
                            ),
                            "Beat Drop" to listOf(
                                SpeedRampPoint(0f, 0.5f),
                                SpeedRampPoint(0.45f, 3.0f),
                                SpeedRampPoint(0.72f, 0.45f),
                                SpeedRampPoint(1f, 1.4f)
                            ),
                            "Jump Cut" to listOf(
                                SpeedRampPoint(0f, 3.6f),
                                SpeedRampPoint(0.4f, 0.5f),
                                SpeedRampPoint(0.6f, 0.5f),
                                SpeedRampPoint(1f, 3.6f)
                            )
                        )
                    }
                    val activeRampName = selectedClip.speedRampPresetName ?: "Normal"
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("studio_speed_ramp_card")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Speed Curve",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            StudioSelectableChip(
                                label = if (selectedClip.speedRampOpticalBlend) "Smooth Blend: ON" else "Smooth Blend: OFF",
                                selected = selectedClip.speedRampOpticalBlend,
                                onClick = {
                                    onUpdateSelectedClipSpeedRamp(
                                        selectedClip.speedRampPresetName,
                                        selectedClip.speedRampPoints,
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
                                StudioSelectableChip(
                                    label = label,
                                    selected = activeRampName == label,
                                    onClick = {
                                        onUpdateSelectedClipSpeedRamp(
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
                        val drawPoints = selectedClip.speedRampPoints.ifEmpty {
                            listOf(
                                SpeedRampPoint(0f, selectedClip.speed),
                                SpeedRampPoint(1f, selectedClip.speed)
                            )
                        }
                        val curveTint = MaterialTheme.colorScheme.primary
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            val midY = size.height * (1f - (1f - 0.25f) / 3.75f)
                            drawLine(
                                color = curveTint.copy(alpha = 0.22f),
                                start = Offset(0f, midY),
                                end = Offset(size.width, midY),
                                strokeWidth = 1.dp.toPx()
                            )
                            val path = Path()
                            drawPoints.forEachIndexed { i, pt ->
                                val x = pt.positionFraction.coerceIn(0f, 1f) * size.width
                                val normY = ((pt.speedMultiplier - 0.25f) / 3.75f).coerceIn(0f, 1f)
                                val y = size.height * (1f - normY)
                                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                            }
                            drawPath(
                                path = path,
                                color = curveTint,
                                style = Stroke(width = 2.2.dp.toPx())
                            )
                            drawPoints.forEach { pt ->
                                val x = pt.positionFraction.coerceIn(0f, 1f) * size.width
                                val normY = ((pt.speedMultiplier - 0.25f) / 3.75f).coerceIn(0f, 1f)
                                val y = size.height * (1f - normY)
                                drawCircle(color = curveTint, radius = 3.5.dp.toPx(), center = Offset(x, y))
                            }
                        }
                    }
                }
            }
        }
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
    val tintColor = when {
        !enabled -> Color.White.copy(alpha = 0.32f)
        isDestructive -> MaterialTheme.colorScheme.error
        selected -> MaterialTheme.colorScheme.primary
        else -> Color.White
    }
    Surface(
        onClick = {
            KimoHaptics.performSegmentSelect(view, hapticsEnabled)
            onClick()
        },
        enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        color = when {
            isDestructive && enabled -> MaterialTheme.colorScheme.error.copy(alpha = 0.14f)
            selected && enabled -> MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
            else -> Color(0xFF171C26)
        },
        border = BorderStroke(
            width = 0.8.dp,
            color = when {
                isDestructive && enabled -> MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
                selected && enabled -> MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                else -> Color(0xFF2B3344)
            }
        ),
        modifier = modifier
            .defaultMinSize(minHeight = 56.dp)
            .testTag(testTag)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tintColor,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = if (isDestructive && enabled) MaterialTheme.colorScheme.error else Color.White.copy(alpha = if (enabled) 1f else 0.4f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
