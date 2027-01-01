package com.kimo.features.studio

import android.net.Uri
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.kimo.core.model.EditorClip
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import com.kimo.core.model.TimelineTrimMode
import com.kimo.core.model.TrackType
import com.kimo.core.motion.MotionCurveEvaluator
import com.kimo.core.timeline.TimelineEngine
import com.kimo.core.ui.icons.AppIcons
import com.kimo.design.tokens.KimoDesign
import com.kimo.design.tokens.KimoHaptics
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
internal fun TimelineDraggableClipItem(
    clip: EditorClip,
    trackType: TrackType,
    clipHeight: Dp,
    isTrackExpanded: Boolean,
    asset: MediaAsset?,
    trackLocked: Boolean,
    rowIndex: Int,
    totalRows: Int,
    rowStepPx: Float,
    rowHeightsPx: List<Float>,
    rowSpacingPx: Float,
    clipIndex: Int,
    clipCount: Int,
    offsetX: Dp,
    widthDp: Dp,
    pxPerSecPx: Float,
    playheadUsProvider: () -> Long,
    laneAccent: Color,
    thumbnailPaths: List<String>,
    waveformPeaks: List<Float>,
    isSelected: Boolean,
    hapticsEnabled: Boolean,
    snapEnabled: Boolean = true,
    snapTargetsProvider: () -> List<Long> = { emptyList() },
    onMagneticSnapChanged: (Long?) -> Unit = {},
    onClick: () -> Unit,
    onEnsureSelected: () -> Unit,
    onJumpToKeyframe: (Long) -> Unit,
    onDragUpdate: (previewStartUs: Long, targetRowIdx: Int) -> Unit,
    onDragCommit: (finalStartUs: Long, targetRowIdx: Int) -> Boolean,
    onDragCancel: () -> Unit,
    onReorderClip: (Int) -> Unit,
    onTrimStart: (Long) -> Unit,
    onTrimEnd: (Long) -> Unit,
    minTrimStartUs: Long = 0L,
    maxTrimEndUs: Long = Long.MAX_VALUE,
    onScrubStart: () -> Unit = {},
    onScrubToUs: (Long) -> Unit = {},
    onScrubEnd: (Long) -> Unit = {},
    isAudioEnvelopeEditMode: Boolean = false,
    reverseProgress: Float? = null,
    onUpsertVolumeEnvelopePoint: (pointId: String?, timeOffsetUs: Long, gainLinear: Float, recordUndo: Boolean) -> Unit = { _, _, _, _ -> },
    onDeleteVolumeEnvelopePoint: (pointId: String) -> Unit = {},
    trimMode: TimelineTrimMode = TimelineTrimMode.NORMAL,
    isCompoundMultiSelectMode: Boolean = false,
    isMultiSelected: Boolean = false,
    onToggleMultiSelect: () -> Unit = {},
    onDoubleTapCompound: () -> Unit = {},
    onSlipDragPreview: (Long) -> Unit = {},
    onSlipDragCommit: (Long) -> Unit = {},
    onSlipDragCancel: () -> Unit = {},
    onSlideDragPreview: (Long) -> Unit = {},
    onSlideDragCommit: (Long) -> Unit = {},
    onSlideDragCancel: () -> Unit = {}
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val baseOffsetPx = with(density) { offsetX.toPx() }
    val baseWidthPx = with(density) { widthDp.toPx() }
    val minTrimWidthPx = with(density) { 42.dp.toPx() }
    val latestClipStartUs by rememberUpdatedState(clip.timelineStartUs)
    val latestRowIndex by rememberUpdatedState(rowIndex)
    val latestRowHeightsPx by rememberUpdatedState(rowHeightsPx)
    val latestRowSpacingPx by rememberUpdatedState(rowSpacingPx)
    val latestPxPerSec by rememberUpdatedState(pxPerSecPx)
    val latestTrackLocked by rememberUpdatedState(trackLocked)
    val latestIsSelected by rememberUpdatedState(isSelected)
    val latestIsEnvelopeMode by rememberUpdatedState(isAudioEnvelopeEditMode)
    val latestTrimMode by rememberUpdatedState(trimMode)
    val latestMultiSelectMode by rememberUpdatedState(isCompoundMultiSelectMode)
    val latestOnClick by rememberUpdatedState(onClick)
    val latestOnEnsureSelected by rememberUpdatedState(onEnsureSelected)
    val latestOnToggleMultiSelect by rememberUpdatedState(onToggleMultiSelect)
    val latestOnDoubleTapCompound by rememberUpdatedState(onDoubleTapCompound)
    val latestOnDragUpdate by rememberUpdatedState(onDragUpdate)
    val latestOnDragCommit by rememberUpdatedState(onDragCommit)
    val latestOnDragCancel by rememberUpdatedState(onDragCancel)
    val latestOnScrubStart by rememberUpdatedState(onScrubStart)
    val latestOnScrubToUs by rememberUpdatedState(onScrubToUs)
    val latestOnScrubEnd by rememberUpdatedState(onScrubEnd)
    val latestOnTrimStart by rememberUpdatedState(onTrimStart)
    val latestOnTrimEnd by rememberUpdatedState(onTrimEnd)
    val latestMinTrimStartUs by rememberUpdatedState(minTrimStartUs)
    val latestMaxTrimEndUs by rememberUpdatedState(maxTrimEndUs)
    val latestSnapEnabled by rememberUpdatedState(snapEnabled)
    val latestSnapTargetsProvider by rememberUpdatedState(snapTargetsProvider)
    val latestOnSnapChanged by rememberUpdatedState(onMagneticSnapChanged)
    val latestClip by rememberUpdatedState(clip)
    val latestHapticsEnabled by rememberUpdatedState(hapticsEnabled)
    val latestPlayheadUsProvider by rememberUpdatedState(playheadUsProvider)
    val latestOnSlipDragPreview by rememberUpdatedState(onSlipDragPreview)
    val latestOnSlipDragCommit by rememberUpdatedState(onSlipDragCommit)
    val latestOnSlipDragCancel by rememberUpdatedState(onSlipDragCancel)
    val latestOnSlideDragPreview by rememberUpdatedState(onSlideDragPreview)
    val latestOnSlideDragCommit by rememberUpdatedState(onSlideDragCommit)
    val latestOnSlideDragCancel by rememberUpdatedState(onSlideDragCancel)

    var isDragging by remember(clip.id) { mutableStateOf(false) }
    var dragDeltaX by remember(clip.id) { mutableFloatStateOf(0f) }
    var dragDeltaY by remember(clip.id) { mutableFloatStateOf(0f) }
    var dragStartAnchorUs by remember(clip.id) { mutableLongStateOf(clip.timelineStartUs) }
    var lastNotifiedTargetRow by remember(clip.id) { mutableIntStateOf(rowIndex) }
    var isSlipSliding by remember(clip.id) { mutableStateOf(false) }

    var liveLeftTrimPx by remember(clip.id) { mutableFloatStateOf(0f) }
    var liveRightTrimPx by remember(clip.id) { mutableFloatStateOf(0f) }
    var isTrimmingLeft by remember(clip.id) { mutableStateOf(false) }
    var isTrimmingRight by remember(clip.id) { mutableStateOf(false) }

    val clipDurUs = TimelineEngine.clipDurationUs(clip).coerceAtLeast(1L)
    val latestClipDurUs by rememberUpdatedState(clipDurUs)
    val minLeftBoundUs = minTrimStartUs.coerceIn(0L, (clip.timelineStartUs + clipDurUs - 100_000L).coerceAtLeast(0L))
    val maxRightBoundUs = if (maxTrimEndUs == Long.MAX_VALUE) {
        Long.MAX_VALUE
    } else {
        maxOf(clip.timelineStartUs + 100_000L, maxTrimEndUs)
    }
    val minLeftTrimPx = maxOf(
        -baseOffsetPx,
        ((minLeftBoundUs - clip.timelineStartUs) / 1_000_000f) * pxPerSecPx
    ).coerceAtMost(0f)
    val clampedLeftTrimPx = if (isTrimmingLeft) {
        liveLeftTrimPx.coerceIn(minLeftTrimPx, (baseWidthPx - minTrimWidthPx).coerceAtLeast(0f))
    } else 0f
    val maxRightTrimPx = if (maxRightBoundUs == Long.MAX_VALUE) {
        Float.MAX_VALUE
    } else {
        (((maxRightBoundUs - (clip.timelineStartUs + clipDurUs)) / 1_000_000f) * pxPerSecPx).coerceAtLeast(0f)
    }
    val clampedRightTrimPx = if (isTrimmingRight) {
        liveRightTrimPx.coerceIn(-(baseWidthPx - minTrimWidthPx).coerceAtLeast(0f), maxRightTrimPx)
    } else 0f
    val effectiveWidthDp = with(density) {
        (baseWidthPx - clampedLeftTrimPx + clampedRightTrimPx).coerceAtLeast(minTrimWidthPx).toDp()
    }

    val baseOffsetRoundedPx = baseOffsetPx.coerceAtLeast(0f).roundToInt()
    val renderOffsetX = (baseOffsetPx + clampedLeftTrimPx + if (isDragging) dragDeltaX else 0f).coerceAtLeast(0f).roundToInt()
    val renderOffsetY = if (isDragging) dragDeltaY.roundToInt() else 0
    val visualShiftX = renderOffsetX - baseOffsetRoundedPx
    val visualShiftY = renderOffsetY
    val keyframeOffsets = remember(clip.keyframes) { MotionCurveEvaluator.distinctKeyframeTimesUs(clip) }
    val isCompoundClip = clip.compoundSpecId != null

    // Stationary outer hit container prevents pointer coordinate oscillation when visual Surface moves/resizes.
    Box(
        modifier = Modifier
            .zIndex(if (isDragging || isSlipSliding || isTrimmingLeft || isTrimmingRight) 30f else if (isSelected) 10f else 1f)
            .offset { IntOffset(baseOffsetRoundedPx, 0) }
            .width(widthDp)
            .height(clipHeight)
            .pointerInput(clip.id, isCompoundClip, isCompoundMultiSelectMode) {
                val enableDoubleTap = !isCompoundMultiSelectMode && isCompoundClip
                detectTapGestures(
                    onTap = {
                        KimoHaptics.performSnapTick(view, latestHapticsEnabled)
                        if (latestMultiSelectMode) {
                            latestOnToggleMultiSelect()
                        } else {
                            latestOnClick()
                        }
                    },
                    onDoubleTap = if (enableDoubleTap) {
                        {
                            KimoHaptics.performConfirm(view, latestHapticsEnabled)
                            latestOnDoubleTapCompound()
                        }
                    } else null
                )
            }
            .pointerInput(clip.id, trackLocked, trimMode, isSelected, isAudioEnvelopeEditMode, isCompoundMultiSelectMode, clip.audioEnhancement.muted) {
                val envelopeInteractive = isAudioEnvelopeEditMode &&
                    isSelected &&
                    (trackType.isAudioTrack || (trackType == TrackType.VIDEO && !latestClip.audioEnhancement.muted))
                if (trackLocked || !isSelected || trimMode == TimelineTrimMode.NORMAL || envelopeInteractive || isCompoundMultiSelectMode) {
                    return@pointerInput
                }
                var slipSlideAccumPx = 0f
                detectHorizontalDragGestures(
                    onDragStart = {
                        slipSlideAccumPx = 0f
                        isSlipSliding = true
                        KimoHaptics.performDragStart(view, latestHapticsEnabled)
                        latestOnScrubStart()
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        slipSlideAccumPx += dragAmount
                        val deltaUs = ((slipSlideAccumPx / latestPxPerSec) * 1_000_000f).toLong()
                        if (trimMode == TimelineTrimMode.SLIP) {
                            latestOnSlipDragPreview(deltaUs)
                        } else {
                            latestOnSlideDragPreview(deltaUs)
                        }
                    },
                    onDragEnd = {
                        val deltaUs = ((slipSlideAccumPx / latestPxPerSec) * 1_000_000f).toLong()
                        isSlipSliding = false
                        if (trimMode == TimelineTrimMode.SLIP) {
                            latestOnSlipDragCommit(deltaUs)
                        } else {
                            latestOnSlideDragCommit(deltaUs)
                        }
                        latestOnScrubEnd(latestPlayheadUsProvider().coerceAtLeast(0L))
                    },
                    onDragCancel = {
                        isSlipSliding = false
                        if (trimMode == TimelineTrimMode.SLIP) {
                            latestOnSlipDragCancel()
                        } else {
                            latestOnSlideDragCancel()
                        }
                        latestOnScrubEnd(latestPlayheadUsProvider().coerceAtLeast(0L))
                    }
                )
            }
            .pointerInput(clip.id) {
                var lastSnappedLineUs: Long? = null
                var cachedSnapTargets: List<Long> = emptyList()
                detectDragGesturesAfterLongPress(
                    onDragStart = {
                        val currentClip = latestClip
                        val envelopeInteractive = latestIsEnvelopeMode &&
                            latestIsSelected &&
                            (trackType.isAudioTrack || (trackType == TrackType.VIDEO && !currentClip.audioEnhancement.muted))
                        if (latestTrackLocked || envelopeInteractive || latestTrimMode != TimelineTrimMode.NORMAL || latestMultiSelectMode) {
                            return@detectDragGesturesAfterLongPress
                        }
                        KimoHaptics.performDragStart(view, latestHapticsEnabled)
                        isDragging = true
                        dragStartAnchorUs = latestClipStartUs
                        dragDeltaX = 0f
                        dragDeltaY = 0f
                        lastSnappedLineUs = null
                        cachedSnapTargets = latestSnapTargetsProvider()
                        lastNotifiedTargetRow = latestRowIndex
                        latestOnEnsureSelected()
                        latestOnDragUpdate(dragStartAnchorUs, latestRowIndex)
                    },
                    onDragEnd = {
                        if (!isDragging) return@detectDragGesturesAfterLongPress
                        val deltaUs = ((dragDeltaX / latestPxPerSec) * 1_000_000f).toLong()
                        val rawStartUs = (dragStartAnchorUs + deltaUs).coerceAtLeast(0L)
                        val durUs = TimelineEngine.clipDurationUs(latestClip).coerceAtLeast(1L)
                        val finalStartUs = if (latestSnapEnabled) {
                            val thr = computeMagneticSnapThresholdUs(latestPxPerSec, density.density)
                            snapSpanMoveMagneticallyUs(rawStartUs, durUs, cachedSnapTargets, thr).snappedUs
                        } else rawStartUs
                        val targetRow = computeDragTargetRow(
                            sourceRowIndex = latestRowIndex,
                            dragDeltaY = dragDeltaY,
                            rowHeightsPx = latestRowHeightsPx,
                            rowSpacingPx = latestRowSpacingPx,
                            fallbackRowStepPx = rowStepPx
                        )
                        isDragging = false
                        dragDeltaX = 0f
                        dragDeltaY = 0f
                        lastSnappedLineUs = null
                        cachedSnapTargets = emptyList()
                        latestOnSnapChanged(null)
                        latestOnDragCommit(finalStartUs, targetRow)
                    },
                    onDragCancel = {
                        if (!isDragging) return@detectDragGesturesAfterLongPress
                        isDragging = false
                        dragDeltaX = 0f
                        dragDeltaY = 0f
                        lastSnappedLineUs = null
                        cachedSnapTargets = emptyList()
                        latestOnSnapChanged(null)
                        latestOnDragCancel()
                    },
                    onDrag = { change, dragAmount ->
                        if (!isDragging) return@detectDragGesturesAfterLongPress
                        change.consume()
                        dragDeltaX += dragAmount.x
                        dragDeltaY += dragAmount.y
                        val deltaUs = ((dragDeltaX / latestPxPerSec) * 1_000_000f).toLong()
                        val rawStartUs = (dragStartAnchorUs + deltaUs).coerceAtLeast(0L)
                        val durUs = TimelineEngine.clipDurationUs(latestClip).coerceAtLeast(1L)
                        val previewStartUs = if (latestSnapEnabled) {
                            val thr = computeMagneticSnapThresholdUs(latestPxPerSec, density.density)
                            val snap = snapSpanMoveMagneticallyUs(rawStartUs, durUs, cachedSnapTargets, thr)
                            if (snap.snapLineUs != lastSnappedLineUs) {
                                lastSnappedLineUs = snap.snapLineUs
                                latestOnSnapChanged(snap.snapLineUs)
                                if (snap.didSnap) KimoHaptics.performSnapTick(view, latestHapticsEnabled)
                            }
                            snap.snappedUs
                        } else {
                            if (lastSnappedLineUs != null) {
                                lastSnappedLineUs = null
                                latestOnSnapChanged(null)
                            }
                            rawStartUs
                        }
                        val targetRow = computeDragTargetRow(
                            sourceRowIndex = latestRowIndex,
                            dragDeltaY = dragDeltaY,
                            rowHeightsPx = latestRowHeightsPx,
                            rowSpacingPx = latestRowSpacingPx,
                            fallbackRowStepPx = rowStepPx
                        )
                        if (targetRow != lastNotifiedTargetRow) {
                            lastNotifiedTargetRow = targetRow
                            KimoHaptics.performSnapTick(view, latestHapticsEnabled)
                        }
                        latestOnDragUpdate(previewStartUs, targetRow)
                    }
                )
            }
            .semantics {
                contentDescription = latestClip.label.ifBlank { "Timeline clip" }
            }
            .testTag("timeline_clip_${clip.id}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .wrapContentWidth(align = Alignment.Start, unbounded = true)
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (isCompoundClip) Color(0xFF102223) else Color(0xFF1B1E26),
                border = BorderStroke(
                    width = when {
                        isDragging || isTrimmingLeft || isTrimmingRight || isSlipSliding -> 2.dp
                        isCompoundMultiSelectMode && isMultiSelected -> 2.dp
                        isSelected -> 1.8.dp
                        isCompoundClip -> 1.2.dp
                        else -> 0.5.dp
                    },
                    color = when {
                        isSlipSliding && trimMode == TimelineTrimMode.SLIP -> Color(0xFF38BDF8)
                        isSlipSliding && trimMode == TimelineTrimMode.SLIDE -> Color(0xFFF59E0B)
                        isDragging || isTrimmingLeft || isTrimmingRight -> KimoDesign.colors.info
                        isCompoundMultiSelectMode && isMultiSelected -> Color(0xFF14B8A6)
                        isSelected && trimMode == TimelineTrimMode.SLIP -> Color(0xFF38BDF8)
                        isSelected && trimMode == TimelineTrimMode.SLIDE -> Color(0xFFF59E0B)
                        isSelected -> Color.White
                        isCompoundClip -> Color(0xFF14B8A6).copy(alpha = 0.72f)
                        else -> Color.White.copy(alpha = 0.12f)
                    }
                ),
                shadowElevation = 0.dp,
                modifier = Modifier
                    .offset { IntOffset(visualShiftX, visualShiftY) }
                    .width(effectiveWidthDp)
                    .height(clipHeight)
                    .graphicsLayer {
                        if (isDragging) {
                            scaleX = 1.04f
                            scaleY = 1.06f
                            alpha = 0.94f
                        }
                    }
                    .clip(RoundedCornerShape(8.dp))
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    TimelineClipVisualContent(
                        clip = clip,
                        trackType = trackType,
                        asset = asset,
                        thumbnailPaths = thumbnailPaths,
                        waveformPeaks = waveformPeaks,
                        widthDp = effectiveWidthDp,
                        clipDurUs = clipDurUs,
                        isSelected = isSelected,
                        isTrackExpanded = isTrackExpanded
                    )

                    val supportsAudioEnvelope = trackType.isAudioTrack ||
                        (trackType == TrackType.VIDEO && !clip.audioEnhancement.muted)
                    if (supportsAudioEnvelope) {
                        val envelopeInteractive = isAudioEnvelopeEditMode && isSelected && !trackLocked && !isDragging
                        StudioAudioEnvelopeOverlay(
                            clip = clip,
                            clipDurationUs = clipDurUs,
                            interactive = envelopeInteractive,
                            hapticsEnabled = hapticsEnabled,
                            onUpsertPoint = onUpsertVolumeEnvelopePoint,
                            onDeletePoint = onDeleteVolumeEnvelopePoint,
                            modifier = Modifier
                                .fillMaxSize()
                                .zIndex(if (envelopeInteractive) 24f else 6f)
                        )
                    }

                    TimelineClipStatusOverlays(
                        clip = clip,
                        isCompoundClip = isCompoundClip,
                        isSelected = isSelected,
                        isTrackExpanded = isTrackExpanded,
                        isCompoundMultiSelectMode = isCompoundMultiSelectMode,
                        isMultiSelected = isMultiSelected,
                        reverseProgress = reverseProgress,
                        clipIndex = clipIndex,
                        clipCount = clipCount,
                        trackLocked = trackLocked,
                        isDragging = isDragging,
                        hapticsEnabled = hapticsEnabled,
                        onReorderClip = onReorderClip
                    )

                    TimelineClipMarkerTicks(
                        clip = clip,
                        clipDurUs = clipDurUs,
                        baseWidthDp = widthDp,
                        effectiveWidthDp = effectiveWidthDp,
                        clampedLeftTrimPx = clampedLeftTrimPx
                    )

                    if (isTrackExpanded && isSelected && !trackLocked && !isDragging) {
                        TimelineClipTrimVisualEdge(
                            isLeft = true,
                            clipId = clip.id,
                            isTrimming = isTrimmingLeft,
                            laneAccent = laneAccent
                        )
                        TimelineClipTrimVisualEdge(
                            isLeft = false,
                            clipId = clip.id,
                            isTrimming = isTrimmingRight,
                            laneAccent = laneAccent
                        )
                    }
                }
            }
        }

        if (keyframeOffsets.isNotEmpty() && !isDragging) {
            Box(
                modifier = Modifier
                    .offset { IntOffset(visualShiftX, visualShiftY) }
                    .width(effectiveWidthDp)
                    .height(clipHeight)
                    .zIndex(if (isTrackExpanded) 25f else 5f)
            ) {
                TimelineClipKeyframeTicks(
                    clipId = clip.id,
                    clipStartUs = clip.timelineStartUs,
                    clipDurUs = clipDurUs,
                    baseWidthDp = widthDp,
                    effectiveWidthDp = effectiveWidthDp,
                    clampedLeftTrimPx = clampedLeftTrimPx,
                    keyframeOffsets = keyframeOffsets,
                    playheadUsProvider = playheadUsProvider,
                    isSelected = isSelected,
                    isTrackExpanded = isTrackExpanded,
                    hapticsEnabled = latestHapticsEnabled,
                    onJumpToKeyframe = onJumpToKeyframe
                )
            }
        }

        if (isTrackExpanded && isSelected && !trackLocked && !isDragging) {
            var cachedTrimTargets by remember(clip.id) { mutableStateOf<List<Long>>(emptyList()) }
            val trimHitWidthDp = when {
                widthDp >= 96.dp -> 48.dp
                widthDp >= 64.dp -> 32.dp
                else -> 22.dp
            }
            TimelineClipTrimHitHandle(
                isLeft = true,
                clipId = clip.id,
                hitWidthDp = trimHitWidthDp,
                pxPerSecPx = pxPerSecPx,
                onDragStart = {
                    isTrimmingLeft = true
                    liveLeftTrimPx = 0f
                    cachedTrimTargets = latestSnapTargetsProvider()
                    latestOnScrubStart()
                    KimoHaptics.performDragStart(view, latestHapticsEnabled)
                },
                onDragDelta = { dragAmount, lastSnapUs, updateLastSnap ->
                    liveLeftTrimPx += dragAmount
                    val curClipDurUs = latestClipDurUs
                    val curMinStart = latestMinTrimStartUs.coerceIn(
                        0L,
                        (latestClipStartUs + curClipDurUs - 100_000L).coerceAtLeast(0L)
                    )
                    val curMaxStart = (latestClipStartUs + curClipDurUs - 100_000L).coerceAtLeast(curMinStart)
                    val previewDeltaUs = ((liveLeftTrimPx / latestPxPerSec) * 1_000_000f).toLong()
                    val rawEdgeUs = (latestClipStartUs + previewDeltaUs).coerceIn(curMinStart, curMaxStart)
                    val snappedEdgeUs = if (latestSnapEnabled) {
                        val thr = computeMagneticSnapThresholdUs(latestPxPerSec, density.density)
                        val snap = snapEdgeMagneticallyUs(rawEdgeUs, cachedTrimTargets, thr)
                        if (snap.snapLineUs != lastSnapUs) {
                            updateLastSnap(snap.snapLineUs)
                            latestOnSnapChanged(snap.snapLineUs)
                            if (snap.didSnap) KimoHaptics.performSnapTick(view, latestHapticsEnabled)
                        }
                        snap.snappedUs.coerceIn(curMinStart, curMaxStart)
                    } else rawEdgeUs
                    latestOnScrubToUs(snappedEdgeUs)
                },
                onDragEnd = {
                    val curClipDurUs = latestClipDurUs
                    val curMinStart = latestMinTrimStartUs.coerceIn(
                        0L,
                        (latestClipStartUs + curClipDurUs - 100_000L).coerceAtLeast(0L)
                    )
                    val curMaxStart = (latestClipStartUs + curClipDurUs - 100_000L).coerceAtLeast(curMinStart)
                    val rawDeltaUs = ((liveLeftTrimPx / latestPxPerSec) * 1_000_000f).toLong()
                    val rawEdgeUs = (latestClipStartUs + rawDeltaUs).coerceIn(curMinStart, curMaxStart)
                    val settledUs = if (latestSnapEnabled) {
                        val thr = computeMagneticSnapThresholdUs(latestPxPerSec, density.density)
                        snapEdgeMagneticallyUs(rawEdgeUs, cachedTrimTargets, thr).snappedUs
                            .coerceIn(curMinStart, curMaxStart)
                    } else rawEdgeUs
                    val snappedDeltaUs = settledUs - latestClipStartUs
                    isTrimmingLeft = false
                    liveLeftTrimPx = 0f
                    cachedTrimTargets = emptyList()
                    latestOnSnapChanged(null)
                    latestOnScrubEnd(settledUs)
                    if (snappedDeltaUs != 0L) latestOnTrimStart(snappedDeltaUs)
                },
                onDragCancel = {
                    isTrimmingLeft = false
                    liveLeftTrimPx = 0f
                    cachedTrimTargets = emptyList()
                    latestOnSnapChanged(null)
                    latestOnScrubEnd(latestClipStartUs)
                }
            )

            TimelineClipTrimHitHandle(
                isLeft = false,
                clipId = clip.id,
                hitWidthDp = trimHitWidthDp,
                pxPerSecPx = pxPerSecPx,
                onDragStart = {
                    isTrimmingRight = true
                    liveRightTrimPx = 0f
                    cachedTrimTargets = latestSnapTargetsProvider()
                    latestOnScrubStart()
                    KimoHaptics.performDragStart(view, latestHapticsEnabled)
                },
                onDragDelta = { dragAmount, lastSnapUs, updateLastSnap ->
                    liveRightTrimPx += dragAmount
                    val curClipDurUs = latestClipDurUs
                    val curMinEnd = latestClipStartUs + 100_000L
                    val curMaxEnd = if (latestMaxTrimEndUs == Long.MAX_VALUE) {
                        Long.MAX_VALUE
                    } else {
                        maxOf(curMinEnd, latestMaxTrimEndUs)
                    }
                    val previewDeltaUs = ((liveRightTrimPx / latestPxPerSec) * 1_000_000f).toLong()
                    val rawEdgeUs = (latestClipStartUs + curClipDurUs + previewDeltaUs).coerceIn(curMinEnd, curMaxEnd)
                    val snappedEdgeUs = if (latestSnapEnabled) {
                        val thr = computeMagneticSnapThresholdUs(latestPxPerSec, density.density)
                        val snap = snapEdgeMagneticallyUs(rawEdgeUs, cachedTrimTargets, thr)
                        if (snap.snapLineUs != lastSnapUs) {
                            updateLastSnap(snap.snapLineUs)
                            latestOnSnapChanged(snap.snapLineUs)
                            if (snap.didSnap) KimoHaptics.performSnapTick(view, latestHapticsEnabled)
                        }
                        snap.snappedUs.coerceIn(curMinEnd, curMaxEnd)
                    } else rawEdgeUs
                    latestOnScrubToUs(snappedEdgeUs)
                },
                onDragEnd = {
                    val curClipDurUs = latestClipDurUs
                    val curMinEnd = latestClipStartUs + 100_000L
                    val curMaxEnd = if (latestMaxTrimEndUs == Long.MAX_VALUE) {
                        Long.MAX_VALUE
                    } else {
                        maxOf(curMinEnd, latestMaxTrimEndUs)
                    }
                    val rawDeltaUs = ((liveRightTrimPx / latestPxPerSec) * 1_000_000f).toLong()
                    val rawEdgeUs = (latestClipStartUs + curClipDurUs + rawDeltaUs).coerceIn(curMinEnd, curMaxEnd)
                    val settledUs = if (latestSnapEnabled) {
                        val thr = computeMagneticSnapThresholdUs(latestPxPerSec, density.density)
                        snapEdgeMagneticallyUs(rawEdgeUs, cachedTrimTargets, thr).snappedUs
                            .coerceIn(curMinEnd, curMaxEnd)
                    } else rawEdgeUs
                    val snappedDeltaUs = settledUs - (latestClipStartUs + curClipDurUs)
                    isTrimmingRight = false
                    liveRightTrimPx = 0f
                    cachedTrimTargets = emptyList()
                    latestOnSnapChanged(null)
                    latestOnScrubEnd(settledUs)
                    if (snappedDeltaUs != 0L) latestOnTrimEnd(snappedDeltaUs)
                },
                onDragCancel = {
                    isTrimmingRight = false
                    liveRightTrimPx = 0f
                    cachedTrimTargets = emptyList()
                    latestOnSnapChanged(null)
                    latestOnScrubEnd(latestClipStartUs + latestClipDurUs)
                }
            )
        }
    }
}

@Composable
private fun BoxScope.TimelineClipVisualContent(
    clip: EditorClip,
    trackType: TrackType,
    asset: MediaAsset?,
    thumbnailPaths: List<String>,
    waveformPeaks: List<Float>,
    widthDp: Dp,
    clipDurUs: Long,
    isSelected: Boolean,
    isTrackExpanded: Boolean
) {
    val context = LocalContext.current
    val validThumbs = remember(thumbnailPaths) {
        thumbnailPaths.asSequence().filter { it.isNotBlank() }.map { File(it) }.toList()
    }
    val directVisualModel: Any? = remember(asset?.localPath, asset?.uri, asset?.mediaType) {
        if (asset == null || asset.mediaType == MediaType.AUDIO) {
            null
        } else {
            val localPath = asset.localPath?.takeIf { it.isNotBlank() }
            if (localPath != null) {
                File(localPath)
            } else {
                val uriStr = asset.uri
                if (uriStr.isNotBlank()) {
                    try {
                        Uri.parse(uriStr)
                    } catch (_: Throwable) {
                        null
                    }
                } else {
                    null
                }
            }
        }
    }

    when {
        clip.doodleSpec != null && clip.doodleSpec.strokes.isNotEmpty() -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF191D29))
            ) {
                Canvas(modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp, vertical = 3.dp)) {
                    with(StudioDoodleEngine) {
                        drawAnimatedDoodleLayer(
                            spec = clip.doodleSpec,
                            localUs = 0L,
                            clipDurationUs = clipDurUs,
                            isPausedAtZero = true
                        )
                    }
                }
            }
        }
        clip.cutout.enabled || trackType == TrackType.STICKER || trackType == TrackType.GRAPHIC -> {
            val density = LocalDensity.current
            val checkerBrush = remember(density.density) {
                val cellPx = with(density) { 7.dp.toPx() }.roundToInt().coerceAtLeast(4)
                val tileSize = cellPx * 2
                val tile = ImageBitmap(tileSize, tileSize)
                val tileCanvas = androidx.compose.ui.graphics.Canvas(tile)
                val bgPaint = Paint().apply { color = Color(0xFF1B1D23) }
                val altPaint = Paint().apply { color = Color(0xFF282B33) }
                tileCanvas.drawRect(0f, 0f, tileSize.toFloat(), tileSize.toFloat(), bgPaint)
                tileCanvas.drawRect(0f, 0f, cellPx.toFloat(), cellPx.toFloat(), altPaint)
                tileCanvas.drawRect(cellPx.toFloat(), cellPx.toFloat(), tileSize.toFloat(), tileSize.toFloat(), altPaint)
                ShaderBrush(ImageShader(tile, TileMode.Repeated, TileMode.Repeated))
            }
            Box(modifier = Modifier.fillMaxSize()) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawRect(brush = checkerBrush)
                }
                if (validThumbs.isNotEmpty()) {
                    val frameCount = (widthDp.value / 36f).toInt().coerceIn(1, 14)
                    Row(modifier = Modifier.fillMaxSize()) {
                        for (slotIdx in 0 until frameCount) {
                            val thumbIdx = ((slotIdx.toFloat() / frameCount.coerceAtLeast(1)) * validThumbs.size)
                                .toInt()
                                .coerceIn(0, validThumbs.lastIndex)
                            val thumbFile = validThumbs[thumbIdx]
                            key(slotIdx, thumbFile.absolutePath) {
                                val thumbModel = remember(thumbFile.absolutePath) {
                                    ImageRequest.Builder(context)
                                        .data(thumbFile)
                                        .size(96, 96)
                                        .crossfade(false)
                                        .build()
                                }
                                AsyncImage(
                                    model = thumbModel,
                                    contentDescription = clip.label,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .padding(1.dp)
                                )
                            }
                        }
                    }
                } else if (directVisualModel != null) {
                    val directModel = remember(directVisualModel) {
                        ImageRequest.Builder(context)
                            .data(directVisualModel)
                            .size(96, 96)
                            .crossfade(false)
                            .build()
                    }
                    AsyncImage(
                        model = directModel,
                        contentDescription = clip.label,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(3.dp)
                    )
                }
            }
        }
        validThumbs.isNotEmpty() -> {
            val frameCount = (widthDp.value / 36f).toInt().coerceIn(1, 14)
            Row(modifier = Modifier.fillMaxSize()) {
                for (slotIdx in 0 until frameCount) {
                    val thumbIdx = ((slotIdx.toFloat() / frameCount.coerceAtLeast(1)) * validThumbs.size)
                        .toInt()
                        .coerceIn(0, validThumbs.lastIndex)
                    val thumbFile = validThumbs[thumbIdx]
                    key(slotIdx, thumbFile.absolutePath) {
                        val thumbModel = remember(thumbFile.absolutePath) {
                            ImageRequest.Builder(context)
                                .data(thumbFile)
                                .size(96, 96)
                                .crossfade(false)
                                .build()
                        }
                        AsyncImage(
                            model = thumbModel,
                            contentDescription = clip.label,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    }
                }
            }
        }
        directVisualModel != null -> {
            val directModel = remember(directVisualModel) {
                ImageRequest.Builder(context)
                    .data(directVisualModel)
                    .size(96, 96)
                    .crossfade(false)
                    .build()
            }
            AsyncImage(
                model = directModel,
                contentDescription = clip.label,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        trackType.isAudioTrack -> {
            val audioFill = when (trackType) {
                TrackType.VOICEOVER -> Color(0xFFA81C7E)
                TrackType.MUSIC -> Color(0xFF8B1D7B)
                TrackType.SFX -> Color(0xFF0E7490)
                else -> Color(0xFF7E22CE)
            }
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .background(audioFill)
                    .padding(horizontal = 4.dp, vertical = 4.dp)
            ) {
                if (waveformPeaks.isNotEmpty()) {
                    val barCount = (size.width / 3.2.dp.toPx()).toInt().coerceIn(10, 96)
                    val step = size.width / barCount
                    for (i in 0 until barCount) {
                        val peakIdx = ((i.toFloat() / barCount.coerceAtLeast(1)) * waveformPeaks.size)
                            .toInt()
                            .coerceIn(0, waveformPeaks.lastIndex)
                        val amp = waveformPeaks[peakIdx].coerceIn(0.14f, 1.0f)
                        val h = size.height * amp
                        val x = i * step + step * 0.5f
                        drawLine(
                            color = Color.White.copy(alpha = 0.34f),
                            start = Offset(x, size.height - h),
                            end = Offset(x, size.height),
                            strokeWidth = 2.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                } else {
                    val midY = size.height * 0.65f
                    drawLine(
                        color = Color.White.copy(alpha = 0.25f),
                        start = Offset(0f, midY),
                        end = Offset(size.width, midY),
                        strokeWidth = 1.5.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }
        }
        trackType == TrackType.TEXT || trackType == TrackType.SUBTITLE -> {
            val textPillBg = if (trackType == TrackType.SUBTITLE) Color(0xFF3B82F6) else Color(0xFF7C4DFF)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(textPillBg)
            )
        }
        trackType.isEffectOrAdjustmentTrack -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF4F46E5))
            )
        }
    }

    if (trackType == TrackType.VIDEO && !clip.audioEnhancement.muted) {
        Canvas(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(0.22f)
                .background(Color(0xFF581C87).copy(alpha = 0.62f))
        ) {
            if (waveformPeaks.isNotEmpty()) {
                val sampleBars = (size.width / 3.4.dp.toPx()).toInt().coerceIn(8, 84)
                val step = size.width / sampleBars
                for (i in 0 until sampleBars) {
                    val peakIdx = ((i.toFloat() / sampleBars.coerceAtLeast(1)) * waveformPeaks.size)
                        .toInt()
                        .coerceIn(0, waveformPeaks.lastIndex)
                    val amp = waveformPeaks[peakIdx].coerceIn(0.18f, 1f)
                    val barH = size.height * amp
                    val x = i * step + step * 0.5f
                    drawLine(
                        color = Color(0xFFC084FC).copy(alpha = 0.72f),
                        start = Offset(x, size.height - barH),
                        end = Offset(x, size.height),
                        strokeWidth = 1.8.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            } else {
                val midY = size.height * 0.55f
                drawLine(
                    color = Color(0xFFC084FC).copy(alpha = 0.45f),
                    start = Offset(0f, midY),
                    end = Offset(size.width, midY),
                    strokeWidth = 1.4.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
        }
    }

    val hasVisualFilmstrip = validThumbs.isNotEmpty() || directVisualModel != null
    val showCleanLabel = !hasVisualFilmstrip || trackType == TrackType.TEXT || trackType == TrackType.SUBTITLE || trackType.isAudioTrack
    if (showCleanLabel) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = if (isSelected && isTrackExpanded) 16.dp else 8.dp, vertical = 4.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Text(
                text = clip.label.ifBlank { "Clip" },
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun BoxScope.TimelineClipStatusOverlays(
    clip: EditorClip,
    isCompoundClip: Boolean,
    isSelected: Boolean,
    isTrackExpanded: Boolean,
    isCompoundMultiSelectMode: Boolean,
    isMultiSelected: Boolean,
    reverseProgress: Float?,
    clipIndex: Int,
    clipCount: Int,
    trackLocked: Boolean,
    isDragging: Boolean,
    hapticsEnabled: Boolean,
    onReorderClip: (Int) -> Unit
) {
    val view = LocalView.current
    if (clip.isReversed || clip.isFreezeFrame || isCompoundClip) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = if (isSelected && isTrackExpanded) 18.dp else 4.dp, top = 3.dp)
                .zIndex(12f)
        ) {
            if (isCompoundClip) {
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = Color(0xE60F766E),
                    modifier = Modifier.testTag("clip_compound_badge_${clip.id}")
                ) {
                    Text(
                        text = "COMPOUND",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                }
            }
            if (clip.isReversed) {
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = Color(0xD90891B2),
                    modifier = Modifier.testTag("clip_rev_badge_${clip.id}")
                ) {
                    Text(
                        text = "REV",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                }
            }
            if (clip.isFreezeFrame) {
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = Color(0xD92563EB),
                    modifier = Modifier.testTag("clip_freeze_badge_${clip.id}")
                ) {
                    Text(
                        text = "FREEZE",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                }
            }
        }
    }

    if (isCompoundMultiSelectMode) {
        Surface(
            shape = CircleShape,
            color = if (isMultiSelected) Color(0xFF14B8A6) else Color(0xA60E1015),
            border = BorderStroke(
                1.2.dp,
                if (isMultiSelected) Color.White else Color.White.copy(alpha = 0.55f)
            ),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 4.dp, end = 4.dp)
                .size(18.dp)
                .zIndex(26f)
                .testTag("clip_multiselect_check_${clip.id}")
        ) {
            if (isMultiSelected) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = AppIcons.Check,
                        contentDescription = "Selected for compound",
                        tint = Color(0xFF061312),
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
        }
    }

    if (reverseProgress != null) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xB80A0B0E))
                .zIndex(28f)
                .testTag("clip_reverse_progress_${clip.id}")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CircularProgressIndicator(
                    progress = { reverseProgress.coerceIn(0f, 1f) },
                    strokeWidth = 2.2.dp,
                    color = Color(0xFF38BDF8),
                    trackColor = Color.White.copy(alpha = 0.2f),
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Rev ${(reverseProgress * 100f).roundToInt().coerceIn(0, 100)}%",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = if (isSelected && isTrackExpanded) 16.dp else 6.dp)
    ) {
        if (isTrackExpanded && isSelected && clipCount > 1 && !trackLocked && !isDragging) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 2.dp, end = if (isCompoundMultiSelectMode) 24.dp else 0.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (clipIndex > 0) {
                    Surface(
                        onClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onReorderClip(clipIndex - 1)
                        },
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.90f),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("clip_swap_left_${clip.id}")
                    ) {
                        Text(
                            text = "◀",
                            style = MaterialTheme.typography.labelSmall,
                            color = KimoDesign.colors.info,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }
                if (clipIndex < clipCount - 1) {
                    Surface(
                        onClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onReorderClip(clipIndex + 1)
                        },
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.90f),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("clip_swap_right_${clip.id}")
                    ) {
                        Text(
                            text = "▶",
                            style = MaterialTheme.typography.labelSmall,
                            color = KimoDesign.colors.info,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BoxScope.TimelineClipMarkerTicks(
    clip: EditorClip,
    clipDurUs: Long,
    baseWidthDp: Dp,
    effectiveWidthDp: Dp,
    clampedLeftTrimPx: Float
) {
    val density = LocalDensity.current

    if (clip.beatMarkersUs.isNotEmpty()) {
        val baseWidthPx = with(density) { baseWidthDp.toPx() }
        val effWidthPx = with(density) { effectiveWidthDp.toPx() }
        val dotHalfPx = with(density) { 2.5.dp.toPx() }
        val usableWidthPx = (baseWidthPx - 12f).coerceAtLeast(12f)
        clip.beatMarkersUs.forEachIndexed { beatIdx, beatUs ->
            val fraction = (beatUs.toFloat() / clipDurUs.toFloat()).coerceIn(0f, 1f)
            val centerXPx = 6f + fraction * usableWidthPx - clampedLeftTrimPx
            if (centerXPx < 0f || centerXPx > effWidthPx) return@forEachIndexed
            val xPx = (centerXPx - dotHalfPx).roundToInt()
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .offset { IntOffset(xPx, -2) }
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFFACC15))
                    .testTag("clip_beat_marker_${clip.id}_$beatIdx")
            )
        }
    }
}

@Composable
private fun BoxScope.TimelineClipKeyframeTicks(
    clipId: String,
    clipStartUs: Long,
    clipDurUs: Long,
    baseWidthDp: Dp,
    effectiveWidthDp: Dp,
    clampedLeftTrimPx: Float,
    keyframeOffsets: List<Long>,
    playheadUsProvider: () -> Long,
    isSelected: Boolean,
    isTrackExpanded: Boolean,
    hapticsEnabled: Boolean,
    onJumpToKeyframe: (Long) -> Unit
) {
    val density = LocalDensity.current
    val view = LocalView.current
    val latestOnJumpToKeyframe by rememberUpdatedState(onJumpToKeyframe)
    val latestHapticsEnabled by rememberUpdatedState(hapticsEnabled)

    val baseWidthPx = with(density) { baseWidthDp.toPx() }
    val effWidthPx = with(density) { effectiveWidthDp.toPx() }
    val desiredInsetPx = with(density) { (if (isSelected && isTrackExpanded) 18.dp else 8.dp).toPx() }
    val edgeInsetPx = desiredInsetPx.coerceAtMost(((baseWidthPx - 8f).coerceAtLeast(0f)) * 0.5f)
    val usableWidthPx = (baseWidthPx - edgeInsetPx * 2f).coerceAtLeast(8f)
    val currentPlayheadUs = playheadUsProvider()
    val halfTouchPx = with(density) { (if (isTrackExpanded) 24.dp else 3.5.dp).toPx() }.roundToInt()
    keyframeOffsets.forEachIndexed { kfIndex, offsetUs ->
        val fraction = (offsetUs.toFloat() / clipDurUs.toFloat()).coerceIn(0f, 1f)
        val centerXPx = edgeInsetPx + fraction * usableWidthPx - clampedLeftTrimPx
        if (centerXPx < 0f || centerXPx > effWidthPx) return@forEachIndexed
        val xPx = centerXPx.roundToInt()
        val isNearPlayhead = abs((clipStartUs + offsetUs) - currentPlayheadUs) <= 120_000L
        val hitMod = if (isTrackExpanded) {
            Modifier
                .align(Alignment.BottomStart)
                .offset { IntOffset(xPx - halfTouchPx, 0) }
                .minimumInteractiveComponentSize()
                .clickable {
                    KimoHaptics.performSnapTick(view, latestHapticsEnabled)
                    latestOnJumpToKeyframe(offsetUs)
                }
                .testTag("clip_kf_diamond_${clipId}_$kfIndex")
        } else {
            Modifier
                .align(Alignment.BottomStart)
                .offset { IntOffset(xPx - halfTouchPx, 0) }
                .testTag("clip_kf_diamond_${clipId}_$kfIndex")
        }
        Box(
            modifier = hitMod,
            contentAlignment = Alignment.BottomCenter
        ) {
            Box(
                modifier = Modifier
                    .padding(bottom = 4.dp)
                    .size(if (isTrackExpanded) 11.dp else 7.dp)
                    .rotate(45f)
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (isNearPlayhead) KimoDesign.colors.keyframeActive else KimoDesign.colors.keyframeIdle)
            )
        }
    }
}

@Composable
private fun BoxScope.TimelineClipTrimVisualEdge(
    isLeft: Boolean,
    clipId: String,
    isTrimming: Boolean,
    laneAccent: Color
) {
    val handleWidth by animateDpAsState(
        targetValue = if (isTrimming) 18.dp else 14.dp,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMedium),
        label = if (isLeft) "trim_left_width_$clipId" else "trim_right_width_$clipId"
    )
    val gripHeight by animateDpAsState(
        targetValue = if (isTrimming) 26.dp else 20.dp,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMedium),
        label = if (isLeft) "trim_left_grip_$clipId" else "trim_right_grip_$clipId"
    )
    Box(
        modifier = Modifier
            .align(if (isLeft) Alignment.CenterStart else Alignment.CenterEnd)
            .width(handleWidth)
            .fillMaxHeight()
            .background(laneAccent),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .width(if (isTrimming) 3.dp else 2.5.dp)
                .height(gripHeight)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface)
        )
    }
}

@Composable
private fun BoxScope.TimelineClipTrimHitHandle(
    isLeft: Boolean,
    clipId: String,
    hitWidthDp: Dp,
    pxPerSecPx: Float,
    onDragStart: () -> Unit,
    onDragDelta: (dragAmount: Float, lastSnapUs: Long?, updateLastSnap: (Long?) -> Unit) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit
) {
    val latestOnDragStart by rememberUpdatedState(onDragStart)
    val latestOnDragDelta by rememberUpdatedState(onDragDelta)
    val latestOnDragEnd by rememberUpdatedState(onDragEnd)
    val latestOnDragCancel by rememberUpdatedState(onDragCancel)

    Box(
        modifier = Modifier
            .align(if (isLeft) Alignment.CenterStart else Alignment.CenterEnd)
            .width(hitWidthDp)
            .fillMaxHeight()
            .zIndex(24f)
            .pointerInput(clipId, pxPerSecPx, isLeft) {
                var lastTrimSnapLineUs: Long? = null
                detectHorizontalDragGestures(
                    onDragStart = {
                        lastTrimSnapLineUs = null
                        latestOnDragStart()
                    },
                    onDragEnd = {
                        lastTrimSnapLineUs = null
                        latestOnDragEnd()
                    },
                    onDragCancel = {
                        lastTrimSnapLineUs = null
                        latestOnDragCancel()
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        latestOnDragDelta(dragAmount, lastTrimSnapLineUs) { lastTrimSnapLineUs = it }
                    }
                )
            }
            .testTag(if (isLeft) "trim_handle_left_$clipId" else "trim_handle_right_$clipId")
    )
}
