package com.kimo.features.studio

import androidx.compose.foundation.BorderStroke
import com.kimo.design.components.LocalStudioBorderless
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kimo.core.model.EditorClip
import com.kimo.core.model.TimelineMarker
import com.kimo.core.model.TimelineTrimMode
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.AudioIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.design.tokens.KimoDesign
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoPalette

private val ChromeCompoundTeal = KimoPalette.TimelineCompoundTeal
private val ChromeSlipCyan = KimoPalette.TimelineSlipCyan
private val ChromeSlideAmber = KimoPalette.TimelineSlideAmber
private val ChromeEnvelopeEmerald = KimoPalette.TimelineEnvelopeEmerald
private val ChromeMarkerGold = KimoPalette.TimelineMarkerGold

/**
 * Phase 1 Decluttered Timeline Top Strip:
 * - Replaces the 8-pill timeline header row and the floating clip action toolbar above tracks.
 * - Left side shows ONLY dynamic, on-demand active indicators (Compound Multi-Select / Active Compound /
 *   non-default Trim/1F/Env modes / selected clip chip).
 * - Right side stays anchored with a single compact "Modes ▾" button that opens [StudioTimelineModesPopover].
 */
@Composable
internal fun StudioSlimTimelineControlStrip(
    selectedClip: EditorClip?,
    selectedTrackId: String?,
    isSelectedTrackLocked: Boolean,
    markerCount: Int,
    trimMode: TimelineTrimMode,
    isFramePrecisionExpanded: Boolean,
    isLockedFramePrecision: Boolean,
    snapEnabled: Boolean,
    rippleEnabled: Boolean,
    isAudioEnvelopeEditMode: Boolean,
    isCompoundMultiSelectMode: Boolean,
    selectedMultiCount: Int,
    hapticsEnabled: Boolean,
    onTrimModeChange: ((TimelineTrimMode) -> Unit)?,
    onToggleLockedFramePrecision: () -> Unit,
    onToggleSnap: ((Boolean) -> Unit)?,
    onToggleRipple: ((Boolean) -> Unit)?,
    onToggleAudioEnvelopeEditMode: ((Boolean) -> Unit)?,
    onAddMarkerAtPlayhead: (() -> Unit)?,
    onToggleCompoundMultiSelectMode: ((Boolean) -> Unit)?,
    onCreateCompoundFromMultiSelect: (() -> Unit)?,
    onEnterSelectedCompound: (() -> Unit)?,
    onUngroupSelectedCompound: (() -> Unit)?,
    onClearSelection: () -> Unit,
    onDuplicateSelectedClip: (() -> Unit)? = null,
    onReplaceSelectedClip: (() -> Unit)? = null,
    onShiftClipLayerOrder: ((Boolean) -> Unit)? = null,
    onToggleSelectedTrackLock: (() -> Unit)? = null,
    onDeleteSelectedClip: (() -> Unit)? = null,
    showModesButton: Boolean = true,
    isStoryboardMode: Boolean = false,
    onToggleStoryboardMode: (() -> Unit)? = null,
    beatSnapEnabled: Boolean = true,
    beatMarkerCount: Int = 0,
    onToggleBeatSnap: ((Boolean) -> Unit)? = null,
    onToggleBeatMarkerAtPlayhead: (() -> Unit)? = null,
    onJumpToPrevBeat: (() -> Unit)? = null,
    onJumpToNextBeat: (() -> Unit)? = null,
    markers: List<TimelineMarker> = emptyList(),
    onSeekToMarker: ((TimelineMarker) -> Unit)? = null,
    onEditMarker: ((TimelineMarker) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    var showModesPopover by remember { mutableStateOf(false) }
    var showFlagsMenu by remember { mutableStateOf(false) }

    val hasNonDefaultProMode = trimMode != TimelineTrimMode.NORMAL ||
        isFramePrecisionExpanded ||
        isAudioEnvelopeEditMode ||
        rippleEnabled ||
        !snapEnabled ||
        isStoryboardMode

    val hasVisibleActiveChips = isCompoundMultiSelectMode ||
        selectedClip?.compoundSpecId != null ||
        trimMode != TimelineTrimMode.NORMAL ||
        isFramePrecisionExpanded ||
        isAudioEnvelopeEditMode ||
        markerCount > 0 ||
        beatMarkerCount > 0

    // When Modes button is integrated into the Transport Bar and no active mode badge needs display,
    // reclaim 100% of vertical space above the timeline tracks (0dp height).
    if (!showModesButton && !hasVisibleActiveChips) {
        return
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 2.dp)
            .testTag("studio_slim_timeline_strip"),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left: Dynamic on-demand active badges only (no static toolbar clutter)
        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isCompoundMultiSelectMode) {
                if (selectedMultiCount > 0 && onCreateCompoundFromMultiSelect != null) {
                    Surface(
                        onClick = {
                            KimoHaptics.performConfirm(view, hapticsEnabled)
                            onCreateCompoundFromMultiSelect()
                        },
                        shape = CircleShape,
                        color = ChromeCompoundTeal,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .defaultMinSize(minHeight = 28.dp)
                            .testTag("timeline_create_compound_pill")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = EditorIcons.Layers,
                                contentDescription = "Create Compound Clip",
                                tint = KimoPalette.TimelineOnCompoundDark,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "Compound ($selectedMultiCount)",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = KimoPalette.TimelineOnCompoundDark
                            )
                        }
                    }
                }
                if (onToggleCompoundMultiSelectMode != null) {
                    Surface(
                        onClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onToggleCompoundMultiSelectMode(false)
                        },
                        shape = CircleShape,
                        color = ChromeCompoundTeal.copy(alpha = 0.2f),
                        border = if (LocalStudioBorderless.current) null else BorderStroke(1.dp, ChromeCompoundTeal),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .defaultMinSize(minHeight = 28.dp)
                            .testTag("timeline_multiselect_cancel_pill")
                    ) {
                        Text(
                            text = if (selectedMultiCount == 0) "Tap clips to group • Cancel" else "Cancel",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = ChromeCompoundTeal,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }
            } else if (selectedClip?.compoundSpecId != null) {
                if (onEnterSelectedCompound != null) {
                    Surface(
                        onClick = {
                            KimoHaptics.performConfirm(view, hapticsEnabled)
                            onEnterSelectedCompound()
                        },
                        shape = CircleShape,
                        color = ChromeCompoundTeal.copy(alpha = 0.22f),
                        border = if (LocalStudioBorderless.current) null else BorderStroke(1.dp, ChromeCompoundTeal),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .defaultMinSize(minHeight = 28.dp)
                            .testTag("timeline_enter_compound_pill")
                    ) {
                        Text(
                            text = "Open Group",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = ChromeCompoundTeal,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                if (onUngroupSelectedCompound != null) {
                    Surface(
                        onClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onUngroupSelectedCompound()
                        },
                        shape = CircleShape,
                        color = KimoPalette.CameraTraySurface,
                        border = if (LocalStudioBorderless.current) null else BorderStroke(1.dp, ChromeCompoundTeal.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .defaultMinSize(minHeight = 28.dp)
                            .testTag("timeline_ungroup_compound_pill")
                    ) {
                        Text(
                            text = "Ungroup",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White.copy(alpha = 0.88f),
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            if (trimMode != TimelineTrimMode.NORMAL && onTrimModeChange != null) {
                val trimColor = if (trimMode == TimelineTrimMode.SLIP) ChromeSlipCyan else ChromeSlideAmber
                ActiveTimelineModePill(
                    label = "${trimMode.label} ×",
                    accentColor = trimColor,
                    hapticsEnabled = hapticsEnabled,
                    onClick = { onTrimModeChange(TimelineTrimMode.NORMAL) },
                    testTag = "timeline_active_trim_chip"
                )
            }

            if (isFramePrecisionExpanded) {
                ActiveTimelineModePill(
                    label = if (isLockedFramePrecision) "1F ×" else "1F",
                    accentColor = MaterialTheme.colorScheme.primary,
                    hapticsEnabled = hapticsEnabled,
                    onClick = { if (isLockedFramePrecision) onToggleLockedFramePrecision() },
                    testTag = "timeline_active_1f_chip"
                )
            }

            if (isAudioEnvelopeEditMode && onToggleAudioEnvelopeEditMode != null) {
                ActiveTimelineModePill(
                    label = "Env ×",
                    accentColor = ChromeEnvelopeEmerald,
                    hapticsEnabled = hapticsEnabled,
                    onClick = { onToggleAudioEnvelopeEditMode(false) },
                    testTag = "timeline_active_env_chip"
                )
            }

            if (markerCount > 0) {
                Box {
                    Surface(
                        onClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            showFlagsMenu = true
                        },
                        shape = CircleShape,
                        color = ChromeMarkerGold.copy(alpha = 0.16f),
                        border = if (LocalStudioBorderless.current) null else BorderStroke(1.dp, ChromeMarkerGold.copy(alpha = 0.58f)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .defaultMinSize(minHeight = 26.dp)
                            .testTag("timeline_marker_count_chip")
                    ) {
                        Text(
                            text = "$markerCount Flag${if (markerCount == 1) "" else "s"}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = ChromeMarkerGold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }

                    DropdownMenu(
                        expanded = showFlagsMenu,
                        onDismissRequest = { showFlagsMenu = false },
                        containerColor = KimoPalette.StudioSurface,
                        shape = RoundedCornerShape(14.dp),
                        border = if (LocalStudioBorderless.current) null else BorderStroke(1.dp, KimoPalette.StudioOutline),
                        modifier = Modifier
                            .widthIn(min = 216.dp, max = 280.dp)
                            .testTag("timeline_flags_dropdown_menu")
                    ) {
                        markers.forEach { marker ->
                            val flagColor = Color(marker.colorHex)
                            val titleLabel = marker.label.ifBlank { marker.type.name.lowercase().replaceFirstChar { it.uppercase() } }
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "${formatTimelineClock(marker.timeUs)} · $titleLabel",
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                leadingIcon = {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .rotate(45f)
                                            .clip(RoundedCornerShape(1.5.dp))
                                            .background(flagColor)
                                    )
                                },
                                trailingIcon = onEditMarker?.let { editFn ->
                                    {
                                        IconButton(
                                            onClick = {
                                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                                showFlagsMenu = false
                                                editFn(marker)
                                            },
                                            modifier = Modifier.testTag("timeline_flag_menu_edit_${marker.id}")
                                        ) {
                                            Icon(
                                                imageVector = EditorIcons.Tune,
                                                contentDescription = "Edit flag $titleLabel",
                                                tint = flagColor,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                },
                                onClick = {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    showFlagsMenu = false
                                    onSeekToMarker?.invoke(marker)
                                },
                                modifier = Modifier.testTag("timeline_flag_menu_item_${marker.id}")
                            )
                        }
                        if (onAddMarkerAtPlayhead != null) {
                            if (markers.isNotEmpty()) {
                                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                            }
                            DropdownMenuItem(
                                text = { Text("+ Flag at Playhead", color = ChromeMarkerGold, fontWeight = FontWeight.SemiBold) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = AppIcons.Pin,
                                        contentDescription = null,
                                        tint = ChromeMarkerGold
                                    )
                                },
                                onClick = {
                                    KimoHaptics.performConfirm(view, hapticsEnabled)
                                    showFlagsMenu = false
                                    onAddMarkerAtPlayhead()
                                },
                                modifier = Modifier.testTag("timeline_flag_menu_add_playhead")
                            )
                        }
                    }
                }
            }

            if (beatMarkerCount > 0) {
                if (onJumpToPrevBeat != null) {
                    ActiveTimelineModePill(
                        label = "‹ Beat",
                        accentColor = KimoPalette.TimelineBeatGold,
                        hapticsEnabled = hapticsEnabled,
                        onClick = onJumpToPrevBeat,
                        testTag = "timeline_jump_prev_beat_chip"
                    )
                }
                if (onToggleBeatMarkerAtPlayhead != null) {
                    ActiveTimelineModePill(
                        label = "+ Beat ($beatMarkerCount)",
                        accentColor = if (beatSnapEnabled) KimoPalette.TimelineBeatGold else KimoPalette.TextSecondary,
                        hapticsEnabled = hapticsEnabled,
                        onClick = onToggleBeatMarkerAtPlayhead,
                        testTag = "timeline_pin_beat_chip"
                    )
                }
                if (onJumpToNextBeat != null) {
                    ActiveTimelineModePill(
                        label = "Beat ›",
                        accentColor = KimoPalette.TimelineBeatGold,
                        hapticsEnabled = hapticsEnabled,
                        onClick = onJumpToNextBeat,
                        testTag = "timeline_jump_next_beat_chip"
                    )
                }
            }

            if (showModesButton && selectedClip != null && !isCompoundMultiSelectMode && selectedClip.compoundSpecId == null) {
                Surface(
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onClearSelection()
                    },
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.08f),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .defaultMinSize(minHeight = 26.dp)
                        .testTag("timeline_selected_clip_chip")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = selectedClip.label.ifBlank { "Selected" },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = Color.White.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 120.dp)
                        )
                        Icon(
                            imageVector = AppIcons.Close,
                            contentDescription = "Clear selection",
                            tint = Color.White.copy(alpha = 0.65f),
                            modifier = Modifier.size(11.dp)
                        )
                    }
                }
            }
        }

        // Right: Optional inline "Modes ▾" trigger (hidden when integrated into Transport Bar)
        if (showModesButton) {
            Box {
                Surface(
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        showModesPopover = !showModesPopover
                    },
                    shape = CircleShape,
                    color = if (showModesPopover || hasNonDefaultProMode) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                    } else {
                        KimoPalette.CameraHudSurface
                    },
                    border = if (LocalStudioBorderless.current) {
                        null
                    } else {
                        BorderStroke(
                            width = 1.dp,
                            color = if (showModesPopover || hasNonDefaultProMode) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.72f)
                            } else {
                                Color.White.copy(alpha = 0.14f)
                            }
                        )
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .defaultMinSize(minHeight = 28.dp)
                        .testTag("studio_timeline_modes_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        if (hasNonDefaultProMode) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                            )
                        }
                        Icon(
                            imageVector = EditorIcons.Tune,
                            contentDescription = "Timeline modes",
                            tint = if (hasNonDefaultProMode) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "Modes",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (hasNonDefaultProMode) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.88f)
                        )
                        Icon(
                            imageVector = AppIcons.ExpandMore,
                            contentDescription = null,
                            tint = if (hasNonDefaultProMode) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.65f),
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }

                StudioTimelineModesPopover(
                    expanded = showModesPopover,
                    onDismiss = { showModesPopover = false },
                    selectedClip = selectedClip,
                    selectedTrackId = selectedTrackId,
                    isSelectedTrackLocked = isSelectedTrackLocked,
                    markerCount = markerCount,
                    trimMode = trimMode,
                    isFramePrecisionExpanded = isFramePrecisionExpanded,
                    snapEnabled = snapEnabled,
                    rippleEnabled = rippleEnabled,
                    isAudioEnvelopeEditMode = isAudioEnvelopeEditMode,
                    isCompoundMultiSelectMode = isCompoundMultiSelectMode,
                    hapticsEnabled = hapticsEnabled,
                    onTrimModeChange = onTrimModeChange,
                    onToggleLockedFramePrecision = onToggleLockedFramePrecision,
                    onToggleSnap = onToggleSnap,
                    onToggleRipple = onToggleRipple,
                    onToggleAudioEnvelopeEditMode = onToggleAudioEnvelopeEditMode,
                    onAddMarkerAtPlayhead = onAddMarkerAtPlayhead,
                    onToggleCompoundMultiSelectMode = onToggleCompoundMultiSelectMode,
                    onDuplicateSelectedClip = onDuplicateSelectedClip,
                    onReplaceSelectedClip = onReplaceSelectedClip,
                    onShiftClipLayerOrder = onShiftClipLayerOrder,
                    onToggleSelectedTrackLock = onToggleSelectedTrackLock,
                    onDeleteSelectedClip = onDeleteSelectedClip,
                    isStoryboardMode = isStoryboardMode,
                    onToggleStoryboardMode = onToggleStoryboardMode,
                    beatSnapEnabled = beatSnapEnabled,
                    beatMarkerCount = beatMarkerCount,
                    onToggleBeatSnap = onToggleBeatSnap,
                    onToggleBeatMarkerAtPlayhead = onToggleBeatMarkerAtPlayhead
                )
            }
        }
    }
}

@Composable
private fun ActiveTimelineModePill(
    label: String,
    accentColor: Color,
    hapticsEnabled: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val view = LocalView.current
    Surface(
        onClick = {
            KimoHaptics.performSnapTick(view, hapticsEnabled)
            onClick()
        },
        shape = CircleShape,
        color = accentColor.copy(alpha = 0.18f),
        border = if (LocalStudioBorderless.current) null else BorderStroke(1.dp, accentColor.copy(alpha = 0.72f)),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .defaultMinSize(minHeight = 26.dp)
            .testTag(testTag)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = accentColor,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
internal fun StudioTimelineModesPopover(
    expanded: Boolean,
    onDismiss: () -> Unit,
    selectedClip: EditorClip?,
    selectedTrackId: String?,
    isSelectedTrackLocked: Boolean,
    markerCount: Int,
    trimMode: TimelineTrimMode,
    isFramePrecisionExpanded: Boolean,
    snapEnabled: Boolean,
    rippleEnabled: Boolean,
    isAudioEnvelopeEditMode: Boolean,
    isCompoundMultiSelectMode: Boolean,
    hapticsEnabled: Boolean,
    onTrimModeChange: ((TimelineTrimMode) -> Unit)?,
    onToggleLockedFramePrecision: () -> Unit,
    onToggleSnap: ((Boolean) -> Unit)?,
    onToggleRipple: ((Boolean) -> Unit)?,
    onToggleAudioEnvelopeEditMode: ((Boolean) -> Unit)?,
    onAddMarkerAtPlayhead: (() -> Unit)?,
    onToggleCompoundMultiSelectMode: ((Boolean) -> Unit)?,
    onDuplicateSelectedClip: (() -> Unit)?,
    onReplaceSelectedClip: (() -> Unit)?,
    onShiftClipLayerOrder: ((Boolean) -> Unit)?,
    onToggleSelectedTrackLock: (() -> Unit)?,
    onDeleteSelectedClip: (() -> Unit)?,
    isStoryboardMode: Boolean = false,
    onToggleStoryboardMode: (() -> Unit)? = null,
    beatSnapEnabled: Boolean = true,
    beatMarkerCount: Int = 0,
    onToggleBeatSnap: ((Boolean) -> Unit)? = null,
    onToggleBeatMarkerAtPlayhead: (() -> Unit)? = null
) {
    val view = LocalView.current
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        containerColor = KimoPalette.StudioSurface,
        shape = RoundedCornerShape(16.dp),
        border = if (LocalStudioBorderless.current) null else BorderStroke(1.dp, KimoPalette.StudioOutline),
        modifier = Modifier
            .widthIn(min = 268.dp, max = 310.dp)
            .testTag("studio_timeline_modes_popover")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Timeline Modes",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = KimoPalette.TextPrimary
            )

            // 1. Trim Mode selector (Normal | Slip | Slide)
            if (onTrimModeChange != null) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Trim Behavior",
                        style = MaterialTheme.typography.labelSmall,
                        color = KimoPalette.TextSecondary
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(KimoPalette.StudioCharcoal)
                            .padding(3.dp)
                            .testTag("timeline_trim_mode_selector"),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        TimelineTrimMode.entries.forEach { mode ->
                            val active = trimMode == mode
                            val accentColor = when (mode) {
                                TimelineTrimMode.NORMAL -> Color.White
                                TimelineTrimMode.SLIP -> ChromeSlipCyan
                                TimelineTrimMode.SLIDE -> ChromeSlideAmber
                            }
                            Surface(
                                onClick = {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    onTrimModeChange(mode)
                                },
                                shape = RoundedCornerShape(8.dp),
                                color = if (active) accentColor.copy(alpha = 0.2f) else Color.Transparent,
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .defaultMinSize(minHeight = 32.dp)
                                    .testTag("trim_mode_${mode.name.lowercase()}")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = mode.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                        color = if (active) accentColor else Color.White.copy(alpha = 0.7f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

            // 2. Clean 2x2 Precision & Timeline Toggle Grid
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TimelinePopoverTogglePill(
                    title = "1F Scrub",
                    checked = isFramePrecisionExpanded,
                    accentColor = MaterialTheme.colorScheme.primary,
                    hapticsEnabled = hapticsEnabled,
                    onToggle = onToggleLockedFramePrecision,
                    modifier = Modifier.weight(1f),
                    testTag = "studio_timeline_frame_precision_pill"
                )
                if (onToggleSnap != null) {
                    TimelinePopoverTogglePill(
                        title = "Snap",
                        checked = snapEnabled,
                        accentColor = MaterialTheme.colorScheme.primary,
                        hapticsEnabled = hapticsEnabled,
                        onToggle = { onToggleSnap(!snapEnabled) },
                        modifier = Modifier.weight(1f),
                        testTag = "studio_timeline_snap_pill"
                    )
                }
            }

            if (onToggleRipple != null || onToggleAudioEnvelopeEditMode != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (onToggleRipple != null) {
                        TimelinePopoverTogglePill(
                            title = "Ripple",
                            checked = rippleEnabled,
                            accentColor = MaterialTheme.colorScheme.secondary,
                            hapticsEnabled = hapticsEnabled,
                            onToggle = { onToggleRipple(!rippleEnabled) },
                            modifier = Modifier.weight(1f),
                            testTag = "studio_timeline_ripple_pill"
                        )
                    }
                    if (onToggleAudioEnvelopeEditMode != null) {
                        TimelinePopoverTogglePill(
                            title = "Volume Env",
                            checked = isAudioEnvelopeEditMode,
                            accentColor = ChromeEnvelopeEmerald,
                            hapticsEnabled = hapticsEnabled,
                            onToggle = { onToggleAudioEnvelopeEditMode(!isAudioEnvelopeEditMode) },
                            modifier = Modifier.weight(1f),
                            testTag = "studio_timeline_envelope_pill"
                        )
                    }
                }
            }

            if (onToggleStoryboardMode != null || onToggleBeatSnap != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (onToggleStoryboardMode != null) {
                        TimelinePopoverTogglePill(
                            title = "Storyboard",
                            checked = isStoryboardMode,
                            accentColor = MaterialTheme.colorScheme.primary,
                            hapticsEnabled = hapticsEnabled,
                            onToggle = {
                                onToggleStoryboardMode()
                                onDismiss()
                            },
                            modifier = Modifier.weight(1f),
                            testTag = "studio_timeline_storyboard_toggle"
                        )
                    }
                    if (onToggleBeatSnap != null) {
                        TimelinePopoverTogglePill(
                            title = "Beat Snap",
                            checked = beatSnapEnabled,
                            accentColor = KimoPalette.TimelineBeatGold,
                            hapticsEnabled = hapticsEnabled,
                            onToggle = { onToggleBeatSnap(!beatSnapEnabled) },
                            modifier = Modifier.weight(1f),
                            testTag = "studio_timeline_beat_snap_pill"
                        )
                    }
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

            // 3. Actions (Markers, Beat Pin & Compound Grouping)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (onToggleBeatMarkerAtPlayhead != null) {
                    TimelinePopoverActionChip(
                        label = if (beatMarkerCount > 0) "+ Beat ($beatMarkerCount)" else "+ Beat",
                        icon = AudioIcons.MusicNote,
                        accentColor = KimoPalette.TimelineBeatGold,
                        hapticsEnabled = hapticsEnabled,
                        onClick = {
                            onToggleBeatMarkerAtPlayhead()
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f),
                        testTag = "studio_timeline_add_beat_pill"
                    )
                }
                if (onAddMarkerAtPlayhead != null) {
                    TimelinePopoverActionChip(
                        label = if (markerCount > 0) "+ Flag ($markerCount)" else "+ Flag",
                        icon = AppIcons.Pin,
                        accentColor = ChromeMarkerGold,
                        hapticsEnabled = hapticsEnabled,
                        onClick = {
                            onAddMarkerAtPlayhead()
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f),
                        testTag = "studio_timeline_add_marker_pill"
                    )
                }
            }

            if (onToggleCompoundMultiSelectMode != null) {
                TimelinePopoverActionChip(
                    label = if (isCompoundMultiSelectMode) "Cancel Group" else "Group Clips",
                    icon = EditorIcons.Layers,
                    accentColor = ChromeCompoundTeal,
                    hapticsEnabled = hapticsEnabled,
                    onClick = {
                        onToggleCompoundMultiSelectMode(!isCompoundMultiSelectMode)
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "timeline_multiselect_toggle"
                )
            }

            // 4. On-Demand Selected Clip Quick Actions (replaces the removed floating toolbar above timeline)
            if (selectedClip != null && selectedTrackId != null) {
                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                Text(
                    text = "Selected Clip",
                    style = MaterialTheme.typography.labelSmall,
                    color = KimoPalette.TextSecondary
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (onReplaceSelectedClip != null && selectedClip.compoundSpecId == null) {
                        TimelinePopoverActionChip(
                            label = "Replace",
                            icon = AppIcons.Swap,
                            accentColor = Color.White,
                            hapticsEnabled = hapticsEnabled,
                            onClick = {
                                onDismiss()
                                onReplaceSelectedClip()
                            },
                            testTag = "popover_clip_replace"
                        )
                    }
                    if (onDuplicateSelectedClip != null) {
                        TimelinePopoverActionChip(
                            label = "Copy",
                            icon = AppIcons.Copy,
                            accentColor = Color.White,
                            hapticsEnabled = hapticsEnabled,
                            onClick = {
                                onDismiss()
                                onDuplicateSelectedClip()
                            },
                            testTag = "popover_clip_duplicate"
                        )
                    }
                    if (onShiftClipLayerOrder != null) {
                        TimelinePopoverActionChip(
                            label = "Front",
                            icon = AppIcons.ArrowUp,
                            accentColor = Color.White,
                            hapticsEnabled = hapticsEnabled,
                            onClick = {
                                onDismiss()
                                onShiftClipLayerOrder(true)
                            },
                            testTag = "popover_clip_front"
                        )
                        TimelinePopoverActionChip(
                            label = "Back",
                            icon = AppIcons.ArrowDown,
                            accentColor = Color.White,
                            hapticsEnabled = hapticsEnabled,
                            onClick = {
                                onDismiss()
                                onShiftClipLayerOrder(false)
                            },
                            testTag = "popover_clip_back"
                        )
                    }
                    if (onToggleSelectedTrackLock != null) {
                        TimelinePopoverActionChip(
                            label = if (isSelectedTrackLocked) "Unlock" else "Lock",
                            icon = if (isSelectedTrackLocked) EditorIcons.Lock else EditorIcons.LockOpen,
                            accentColor = if (isSelectedTrackLocked) MaterialTheme.colorScheme.primary else Color.White,
                            hapticsEnabled = hapticsEnabled,
                            onClick = {
                                onDismiss()
                                onToggleSelectedTrackLock()
                            },
                            testTag = "popover_clip_lock"
                        )
                    }
                    if (onDeleteSelectedClip != null) {
                        TimelinePopoverActionChip(
                            label = "Delete",
                            icon = AppIcons.Delete,
                            accentColor = KimoDesign.colors.destructive,
                            hapticsEnabled = hapticsEnabled,
                            onClick = {
                                onDismiss()
                                onDeleteSelectedClip()
                            },
                            testTag = "popover_clip_delete"
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TimelinePopoverTogglePill(
    title: String,
    checked: Boolean,
    accentColor: Color,
    hapticsEnabled: Boolean,
    onToggle: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    Surface(
        onClick = {
            KimoHaptics.performSnapTick(view, hapticsEnabled)
            onToggle()
        },
        shape = RoundedCornerShape(10.dp),
        color = if (checked) accentColor.copy(alpha = 0.16f) else KimoPalette.StudioSurfaceElevated,
        border = if (LocalStudioBorderless.current) {
            null
        } else {
            BorderStroke(
                width = 1.dp,
                color = if (checked) accentColor.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.12f)
            )
        },
        modifier = modifier
            .minimumInteractiveComponentSize()
            .defaultMinSize(minHeight = 36.dp)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = if (checked) accentColor else KimoPalette.TimelineToggleTextOff,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (checked) "ON" else "OFF",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = if (checked) accentColor else KimoPalette.TextMuted
            )
        }
    }
}

@Composable
private fun TimelinePopoverActionChip(
    label: String,
    icon: ImageVector,
    accentColor: Color,
    hapticsEnabled: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    Surface(
        onClick = {
            KimoHaptics.performConfirm(view, hapticsEnabled)
            onClick()
        },
        shape = RoundedCornerShape(10.dp),
        color = KimoPalette.StudioSurfaceElevated,
        border = if (LocalStudioBorderless.current) null else BorderStroke(1.dp, accentColor.copy(alpha = 0.28f)),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .defaultMinSize(minHeight = 36.dp)
            .testTag(testTag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = accentColor,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.size(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = accentColor,
                maxLines = 1
            )
        }
    }
}
