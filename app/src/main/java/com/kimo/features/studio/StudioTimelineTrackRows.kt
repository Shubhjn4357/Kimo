package com.kimo.features.studio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSizeIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorTrack
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.TimelineTrimMode
import com.kimo.design.components.LocalStudioBorderless
import com.kimo.core.model.TrackType
import com.kimo.core.timeline.TimelineEngine
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.AudioIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.core.ui.icons.MediaIcons
import com.kimo.design.tokens.KimoDesign
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoPalette
import kotlin.math.abs

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CompactTrackHeaderBadge(
    track: EditorTrack,
    rowHeight: Dp,
    isExpanded: Boolean,
    isPinned: Boolean,
    isHighlighted: Boolean,
    hapticsEnabled: Boolean,
    onSelectTrack: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleLock: () -> Unit,
    onToggleVis: () -> Unit,
    onToggleMute: () -> Unit,
    canMoveUp: Boolean = false,
    canMoveDown: Boolean = false,
    onMoveUp: () -> Unit = {},
    onMoveDown: () -> Unit = {}
) {
    val view = LocalView.current
    var showTrackMenu by remember { mutableStateOf(false) }
    val rowBg = if (isHighlighted || isExpanded) KimoPalette.StudioSurfaceElevated else KimoPalette.StudioSurface
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .height(rowHeight)
            .background(rowBg)
            .combinedClickable(
                onClick = {
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                    onSelectTrack()
                    showTrackMenu = true
                },
                onLongClick = {
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                    showTrackMenu = true
                }
            )
            .testTag("track_header_${track.id}")
    ) {
        if (track.type.isAudioTrack || track.type == TrackType.VIDEO) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .requiredSizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .combinedClickable(
                        onClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onToggleMute()
                        },
                        onLongClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            showTrackMenu = true
                        }
                    )
                    .testTag("track_mute_${track.id}")
            ) {
                Icon(
                    imageVector = if (track.muted) AudioIcons.VolumeMute else AudioIcons.VolumeOn,
                    contentDescription = "Toggle ${track.name} mute",
                    tint = if (track.muted) Color.White.copy(alpha = 0.42f) else Color.White.copy(alpha = 0.82f),
                    modifier = Modifier.size(18.dp)
                )
            }
        } else {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .requiredSizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .combinedClickable(
                        onClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onToggleVis()
                        },
                        onLongClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            showTrackMenu = true
                        }
                    )
                    .testTag("track_vis_${track.id}")
            ) {
                Icon(
                    imageVector = if (track.visible) EditorIcons.Visible else EditorIcons.Hidden,
                    contentDescription = "Toggle ${track.name} visibility",
                    tint = if (!track.visible) Color.White.copy(alpha = 0.34f) else Color.White.copy(alpha = 0.82f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        // Subtle status dot when locked, hidden, or pinned so users spot track state immediately
        if (track.locked || !track.visible || isPinned) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 5.dp, end = 5.dp)
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            track.locked -> KimoPalette.TimelineSlideAmber
                            !track.visible -> KimoPalette.TextSecondary
                            else -> MaterialTheme.colorScheme.primary
                        }
                    )
            )
        }

        DropdownMenu(
            expanded = showTrackMenu,
            onDismissRequest = { showTrackMenu = false },
            modifier = Modifier
                .background(KimoPalette.CameraTraySurface)
                .testTag("track_menu_${track.id}")
        ) {
            if (canMoveUp) {
                DropdownMenuItem(
                    text = { Text("Move layer up", color = Color.White) },
                    leadingIcon = { Icon(AppIcons.ArrowUp, contentDescription = null, tint = Color.White.copy(alpha = 0.85f)) },
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        showTrackMenu = false
                        onMoveUp()
                    },
                    modifier = Modifier.testTag("track_move_up_${track.id}")
                )
            }
            if (canMoveDown) {
                DropdownMenuItem(
                    text = { Text("Move layer down", color = Color.White) },
                    leadingIcon = { Icon(AppIcons.ArrowDown, contentDescription = null, tint = Color.White.copy(alpha = 0.85f)) },
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        showTrackMenu = false
                        onMoveDown()
                    },
                    modifier = Modifier.testTag("track_move_down_${track.id}")
                )
            }
            DropdownMenuItem(
                text = { Text(if (isPinned) "Unpin row height" else "Pin row expanded", color = Color.White) },
                leadingIcon = {
                    Icon(
                        AppIcons.Pin,
                        contentDescription = null,
                        tint = if (isPinned) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.85f)
                    )
                },
                onClick = {
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                    showTrackMenu = false
                    onTogglePin()
                },
                modifier = Modifier.testTag("track_pin_${track.id}")
            )
            DropdownMenuItem(
                text = { Text(if (track.locked) "Unlock layer" else "Lock layer", color = Color.White) },
                leadingIcon = {
                    Icon(
                        if (track.locked) EditorIcons.LockOpen else EditorIcons.Lock,
                        contentDescription = null,
                        tint = if (track.locked) KimoPalette.TimelineSlideAmber else Color.White.copy(alpha = 0.85f)
                    )
                },
                onClick = {
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                    showTrackMenu = false
                    onToggleLock()
                },
                modifier = Modifier.testTag("track_lock_${track.id}")
            )
            if (track.type.isVisualTrack || track.type == TrackType.TEXT || track.type == TrackType.SUBTITLE) {
                DropdownMenuItem(
                    text = { Text(if (track.visible) "Hide layer" else "Show layer", color = Color.White) },
                    leadingIcon = {
                        Icon(
                            if (track.visible) EditorIcons.Hidden else EditorIcons.Visible,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.85f)
                        )
                    },
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        showTrackMenu = false
                        onToggleVis()
                    }
                )
            }
            if (track.type.isAudioTrack || track.type == TrackType.VIDEO) {
                DropdownMenuItem(
                    text = { Text(if (track.muted) "Unmute audio" else "Mute audio", color = Color.White) },
                    leadingIcon = {
                        Icon(
                            if (track.muted) AudioIcons.VolumeOn else AudioIcons.VolumeMute,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.85f)
                        )
                    },
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        showTrackMenu = false
                        onToggleMute()
                    }
                )
            }
        }
    }
}

@Composable
internal fun TimelineTrackRow(
    track: EditorTrack,
    rowHeight: Dp,
    isExpanded: Boolean,
    assetMap: Map<String, MediaAsset>,
    rowIndex: Int,
    totalRows: Int,
    rowStepPx: Float,
    rowHeightsPx: List<Float>,
    rowSpacingPx: Float,
    canvasWidth: Dp,
    pxPerSecDp: Dp,
    pxPerSecPx: Float,
    leadOffsetDp: Dp,
    coverPreviewModel: Any?,
    showCoverSlot: Boolean,
    onOpenCoverOptions: () -> Unit,
    onOpenTransitionForClip: ((trackId: String, clipId: String) -> Unit)?,
    playheadUsProvider: () -> Long,
    splitCutUs: Long = -1L,
    splitRecoilDp: Dp = 0.dp,
    selectedClipId: String?,
    isDropHighlighted: Boolean,
    thumbnailsByAssetId: Map<String, List<String>>,
    waveformsByKey: Map<String, List<Float>>,
    hapticsEnabled: Boolean,
    snapEnabled: Boolean = true,
    rippleEnabled: Boolean = false,
    snapTargetsProvider: (excludeClipId: String) -> List<Long> = { emptyList() },
    onMagneticSnapChanged: (Long?) -> Unit = {},
    onSelectClip: (EditorClip) -> Unit,
    onClearSelection: () -> Unit,
    onEnsureSelected: (EditorClip) -> Unit,
    onJumpToKeyframe: (EditorClip, Long) -> Unit,
    onDragUpdate: (clip: EditorClip, previewStartUs: Long, targetRowIdx: Int) -> Unit,
    onDragCommit: (clip: EditorClip, finalStartUs: Long, targetRowIdx: Int) -> Boolean,
    onDragCancel: () -> Unit,
    onReorderClip: (fromIndex: Int, toIndex: Int) -> Unit,
    onTrimStart: (EditorClip, Long) -> Unit,
    onTrimEnd: (EditorClip, Long) -> Unit,
    onScrubStart: () -> Unit = {},
    onScrubToUs: (Long) -> Unit = {},
    onScrubEnd: (Long) -> Unit = {},
    isAudioEnvelopeEditMode: Boolean = false,
    reversingProgressByClipId: Map<String, Float> = emptyMap(),
    onUpsertVolumeEnvelopePoint: ((EditorClip, String?, Long, Float, Boolean) -> Unit)? = null,
    onDeleteVolumeEnvelopePoint: ((EditorClip, String) -> Unit)? = null,
    trimMode: TimelineTrimMode = TimelineTrimMode.NORMAL,
    isCompoundMultiSelectMode: Boolean = false,
    selectedMultiClipIds: Set<String> = emptySet(),
    onToggleMultiSelectClipId: ((String) -> Unit)? = null,
    onDoubleTapCompoundClip: ((EditorClip) -> Unit)? = null,
    onSlipDragPreview: ((EditorClip, Long) -> Unit)? = null,
    onSlipDragCommit: ((EditorClip, Long) -> Unit)? = null,
    onSlipDragCancel: (() -> Unit)? = null,
    onSlideDragPreview: ((EditorClip, Long) -> Unit)? = null,
    onSlideDragCommit: ((EditorClip, Long) -> Unit)? = null,
    onSlideDragCancel: (() -> Unit)? = null,
    onAddInlineClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val laneAccent = trackAccentColor(track.type)

    val rowEndUs = track.clips.maxOfOrNull { it.timelineStartUs + TimelineEngine.clipDurationUs(it) } ?: 0L
    val inlineAddOffsetDp = leadOffsetDp + pxPerSecDp * (rowEndUs / 1_000_000f) + 6.dp

    Box(
        modifier = modifier
            .width(canvasWidth)
            .height(rowHeight)
            .background(
                when {
                    isDropHighlighted -> KimoDesign.colors.info.copy(alpha = 0.16f)
                    isExpanded -> KimoPalette.CameraTraySurface
                    else -> KimoPalette.StudioCharcoal
                }
            )
            .pointerInput(track.id) {
                detectTapGestures(onTap = { onClearSelection() })
            }
            .padding(vertical = 2.dp)
    ) {
        if (showCoverSlot) {
            val coverWidthDp = 46.dp
            val coverOffsetDp = (leadOffsetDp - coverWidthDp - 6.dp).coerceAtLeast(4.dp)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .offset(x = (coverOffsetDp - 1.dp).coerceAtLeast(2.dp))
                    .minimumInteractiveComponentSize()
                    .requiredSizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onOpenCoverOptions()
                    }
                    .testTag("timeline_cover_card")
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = KimoPalette.StudioSurfaceElevated,
                    border = if (!LocalStudioBorderless.current) BorderStroke(0.9.dp, Color.White.copy(alpha = 0.24f)) else null,
                    modifier = Modifier
                        .width(coverWidthDp)
                        .height((rowHeight - 6.dp).coerceAtLeast(36.dp))
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                    if (coverPreviewModel != null) {
                        StudioPreviewModelImage(
                            model = coverPreviewModel,
                            contentDescription = "Edit video cover",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(KimoPalette.StudioSurfaceBright),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = MediaIcons.Image,
                                contentDescription = "Edit video cover",
                                tint = Color.White.copy(alpha = 0.72f),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .background(Color.Black.copy(alpha = 0.62f))
                            .padding(vertical = 1.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Cover",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    }
                }
            }
        }

        val orderedClips = remember(track.clips) { track.clips.sortedBy { it.timelineStartUs } }
        orderedClips.forEachIndexed { index, clip ->
            key(clip.id) {
                val isSelected = clip.id == selectedClipId
                val clipDurUs = TimelineEngine.clipDurationUs(clip)
                val clipEndUs = clip.timelineStartUs + clipDurUs
                val splitNudgeDp = when {
                    splitRecoilDp.value <= 0.05f || splitCutUs < 0L -> 0.dp
                    abs(clipEndUs - splitCutUs) <= 120_000L -> -splitRecoilDp
                    abs(clip.timelineStartUs - splitCutUs) <= 120_000L -> splitRecoilDp
                    else -> 0.dp
                }
                val startDp = leadOffsetDp + pxPerSecDp * (clip.timelineStartUs / 1_000_000f) + splitNudgeDp
                val rawWidthDp = pxPerSecDp * (clipDurUs / 1_000_000f)
                val nextClip = orderedClips.getOrNull(index + 1)
                val spanToNextDp = if (nextClip != null && nextClip.timelineStartUs > clip.timelineStartUs) {
                    pxPerSecDp * ((nextClip.timelineStartUs - clip.timelineStartUs) / 1_000_000f)
                } else {
                    Dp.Unspecified
                }
                val minFloorDp = if (spanToNextDp != Dp.Unspecified) {
                    minOf(66.dp, spanToNextDp.coerceAtLeast(24.dp))
                } else {
                    66.dp
                }
                val widthDp = rawWidthDp.coerceAtLeast(minFloorDp)
                val thumbs = thumbnailsByAssetId[clip.assetId].orEmpty()

                val prevNeighborEndUs = if (!rippleEnabled) {
                    track.clips
                        .filter { it.id != clip.id }
                        .mapNotNull { c ->
                            val cEnd = c.timelineStartUs + TimelineEngine.clipDurationUs(c)
                            if (cEnd <= clip.timelineStartUs + 1_000L) cEnd else null
                        }
                        .maxOrNull() ?: 0L
                } else 0L
                val nextNeighborStartUs = if (!rippleEnabled) {
                    track.clips
                        .filter { it.id != clip.id }
                        .mapNotNull { c ->
                            if (c.timelineStartUs >= clipEndUs - 1_000L) c.timelineStartUs else null
                        }
                        .minOrNull() ?: Long.MAX_VALUE
                } else Long.MAX_VALUE

                TimelineDraggableClipItem(
                    clip = clip,
                    trackType = track.type,
                    clipHeight = (rowHeight - 6.dp).coerceAtLeast(40.dp),
                    isTrackExpanded = isExpanded,
                    asset = assetMap[clip.assetId],
                    trackLocked = track.locked,
                    rowIndex = rowIndex,
                    totalRows = totalRows,
                    rowStepPx = rowStepPx,
                    rowHeightsPx = rowHeightsPx,
                    rowSpacingPx = rowSpacingPx,
                    clipIndex = index,
                    clipCount = orderedClips.size,
                    offsetX = startDp,
                    widthDp = widthDp,
                    pxPerSecPx = pxPerSecPx,
                    playheadUsProvider = playheadUsProvider,
                    laneAccent = laneAccent,
                    thumbnailPaths = thumbs,
                    waveformPeaks = waveformsByKey[clip.waveformCacheKey]
                        ?: waveformsByKey["wf_${clip.assetId}"]
                        ?: emptyList(),
                    isSelected = isSelected,
                    hapticsEnabled = hapticsEnabled,
                    snapEnabled = snapEnabled,
                    snapTargetsProvider = { snapTargetsProvider(clip.id) },
                    onMagneticSnapChanged = onMagneticSnapChanged,
                    onClick = { onSelectClip(clip) },
                    onEnsureSelected = { onEnsureSelected(clip) },
                    onJumpToKeyframe = { kfOffsetUs -> onJumpToKeyframe(clip, kfOffsetUs) },
                    onDragUpdate = { previewStartUs, targetRowIdx ->
                        onDragUpdate(clip, previewStartUs, targetRowIdx)
                    },
                    onDragCommit = { finalStartUs, targetRowIdx ->
                        onDragCommit(clip, finalStartUs, targetRowIdx)
                    },
                    onDragCancel = onDragCancel,
                    onReorderClip = { targetIdx -> onReorderClip(index, targetIdx) },
                    onTrimStart = { deltaUs -> onTrimStart(clip, deltaUs) },
                    onTrimEnd = { deltaUs -> onTrimEnd(clip, deltaUs) },
                    minTrimStartUs = prevNeighborEndUs,
                    maxTrimEndUs = nextNeighborStartUs,
                    onScrubStart = onScrubStart,
                    onScrubToUs = onScrubToUs,
                    onScrubEnd = onScrubEnd,
                    isAudioEnvelopeEditMode = isAudioEnvelopeEditMode,
                    reverseProgress = reversingProgressByClipId[clip.id],
                    onUpsertVolumeEnvelopePoint = { pointId, timeOffsetUs, gainLinear, recordUndo ->
                        onUpsertVolumeEnvelopePoint?.invoke(clip, pointId, timeOffsetUs, gainLinear, recordUndo)
                    },
                    onDeleteVolumeEnvelopePoint = { pointId ->
                        onDeleteVolumeEnvelopePoint?.invoke(clip, pointId)
                    },
                    trimMode = trimMode,
                    isCompoundMultiSelectMode = isCompoundMultiSelectMode,
                    isMultiSelected = clip.id in selectedMultiClipIds,
                    onToggleMultiSelect = { onToggleMultiSelectClipId?.invoke(clip.id) },
                    onDoubleTapCompound = { onDoubleTapCompoundClip?.invoke(clip) },
                    onSlipDragPreview = { deltaUs -> onSlipDragPreview?.invoke(clip, deltaUs) },
                    onSlipDragCommit = { deltaUs -> onSlipDragCommit?.invoke(clip, deltaUs) },
                    onSlipDragCancel = { onSlipDragCancel?.invoke() },
                    onSlideDragPreview = { deltaUs -> onSlideDragPreview?.invoke(clip, deltaUs) },
                    onSlideDragCommit = { deltaUs -> onSlideDragCommit?.invoke(clip, deltaUs) },
                    onSlideDragCancel = { onSlideDragCancel?.invoke() }
                )
            }
        }

        if (track.type == TrackType.VIDEO && !track.locked && onOpenTransitionForClip != null && orderedClips.size > 1) {
            orderedClips.forEachIndexed { index, clip ->
                val prevClip = orderedClips.getOrNull(index - 1)
                val adjacentTrimHandleActive = isExpanded && (clip.id == selectedClipId || prevClip?.id == selectedClipId)
                if (index > 0 && !adjacentTrimHandleActive) {
                    val junctionDp = leadOffsetDp + pxPerSecDp * (clip.timelineStartUs / 1_000_000f)
                    val hasTransition = clip.inTransition.type != "none"
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .offset(x = (junctionDp - 24.dp).coerceAtLeast(0.dp))
                            .minimumInteractiveComponentSize()
                            .zIndex(14f)
                            .clickable {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                onOpenTransitionForClip(track.id, clip.id)
                            }
                            .testTag("timeline_transition_pill_${clip.id}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = RoundedCornerShape(7.dp),
                            color = if (hasTransition) MaterialTheme.colorScheme.primary else Color.White,
                            modifier = Modifier.size(22.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (hasTransition) AppIcons.Sparkle else AppIcons.Swap,
                                    contentDescription = "Edit transition before ${clip.label}",
                                    tint = if (hasTransition) MaterialTheme.colorScheme.onPrimary else KimoPalette.OnAccentDark,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        if (!track.locked && track.type == TrackType.VIDEO) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .offset(x = (inlineAddOffsetDp - 7.dp).coerceAtLeast(0.dp))
                    .minimumInteractiveComponentSize()
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onAddInlineClick()
                    }
                    .testTag("timeline_add_inline_${track.id}")
            ) {
                Surface(
                    shape = RoundedCornerShape(9.dp),
                    color = Color.White,
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = AppIcons.Add,
                            contentDescription = "Add inline to ${track.name}",
                            tint = KimoPalette.OnAccentDark,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}
