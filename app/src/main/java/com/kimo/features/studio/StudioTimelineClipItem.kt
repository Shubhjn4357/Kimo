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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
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
import kotlin.math.sin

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
    val latestSnapEnabled by rememberUpdatedState(snapEnabled)
    val latestSnapTargetsProvider by rememberUpdatedState(snapTargetsProvider)
    val latestOnSnapChanged by rememberUpdatedState(onMagneticSnapChanged)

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

    val clampedLeftTrimPx = if (isTrimmingLeft) {
        liveLeftTrimPx.coerceIn(-baseOffsetPx, (baseWidthPx - minTrimWidthPx).coerceAtLeast(0f))
    } else 0f
    val clampedRightTrimPx = if (isTrimmingRight) {
        liveRightTrimPx.coerceAtLeast(-(baseWidthPx - minTrimWidthPx).coerceAtLeast(0f))
    } else 0f
    val effectiveWidthDp = with(density) {
        (baseWidthPx - clampedLeftTrimPx + clampedRightTrimPx).coerceAtLeast(minTrimWidthPx).toDp()
    }

    val renderOffsetX = (baseOffsetPx + clampedLeftTrimPx + if (isDragging) dragDeltaX else 0f).coerceAtLeast(0f).roundToInt()
    val renderOffsetY = if (isDragging) dragDeltaY.roundToInt() else 0
    val clipDurUs = TimelineEngine.clipDurationUs(clip).coerceAtLeast(1L)
    val keyframeOffsets = remember(clip.keyframes) { MotionCurveEvaluator.distinctKeyframeTimesUs(clip) }
    val isCompoundClip = clip.compoundSpecId != null

    Surface(
        shape = RoundedCornerShape(7.dp),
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
            .zIndex(if (isDragging || isSlipSliding) 30f else if (isSelected) 10f else 1f)
            .offset { IntOffset(renderOffsetX, renderOffsetY) }
            .width(effectiveWidthDp)
            .height(clipHeight)
            .graphicsLayer {
                if (isDragging) {
                    scaleX = 1.04f
                    scaleY = 1.06f
                    alpha = 0.94f
                }
            }
            .clip(RoundedCornerShape(10.dp))
            .pointerInput(clip.id, isCompoundClip, isCompoundMultiSelectMode) {
                val enableDoubleTap = !isCompoundMultiSelectMode && isCompoundClip
                detectTapGestures(
                    onTap = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        if (latestMultiSelectMode) {
                            latestOnToggleMultiSelect()
                        } else {
                            latestOnClick()
                        }
                    },
                    onDoubleTap = if (enableDoubleTap) {
                        {
                            KimoHaptics.performConfirm(view, hapticsEnabled)
                            latestOnDoubleTapCompound()
                        }
                    } else null
                )
            }
            .pointerInput(clip.id, trackLocked, trimMode, isSelected, isAudioEnvelopeEditMode, isCompoundMultiSelectMode) {
                val envelopeInteractive = isAudioEnvelopeEditMode &&
                    isSelected &&
                    (trackType.isAudioTrack || (trackType == TrackType.VIDEO && !clip.audioEnhancement.muted))
                if (trackLocked || !isSelected || trimMode == TimelineTrimMode.NORMAL || envelopeInteractive || isCompoundMultiSelectMode) {
                    return@pointerInput
                }
                var slipSlideAccumPx = 0f
                detectHorizontalDragGestures(
                    onDragStart = {
                        slipSlideAccumPx = 0f
                        isSlipSliding = true
                        KimoHaptics.performDragStart(view, hapticsEnabled)
                        latestOnScrubStart()
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        slipSlideAccumPx += dragAmount
                        val deltaUs = ((slipSlideAccumPx / latestPxPerSec) * 1_000_000f).toLong()
                        if (trimMode == TimelineTrimMode.SLIP) {
                            onSlipDragPreview(deltaUs)
                        } else {
                            onSlideDragPreview(deltaUs)
                        }
                    },
                    onDragEnd = {
                        val deltaUs = ((slipSlideAccumPx / latestPxPerSec) * 1_000_000f).toLong()
                        isSlipSliding = false
                        if (trimMode == TimelineTrimMode.SLIP) {
                            onSlipDragCommit(deltaUs)
                        } else {
                            onSlideDragCommit(deltaUs)
                        }
                    },
                    onDragCancel = {
                        isSlipSliding = false
                        if (trimMode == TimelineTrimMode.SLIP) {
                            onSlipDragCancel()
                        } else {
                            onSlideDragCancel()
                        }
                    }
                )
            }
            .pointerInput(clip.id) {
                var lastSnappedLineUs: Long? = null
                detectDragGesturesAfterLongPress(
                    onDragStart = {
                        val envelopeInteractive = latestIsEnvelopeMode &&
                            latestIsSelected &&
                            (trackType.isAudioTrack || (trackType == TrackType.VIDEO && !clip.audioEnhancement.muted))
                        if (latestTrackLocked || envelopeInteractive || latestTrimMode != TimelineTrimMode.NORMAL || latestMultiSelectMode) {
                            return@detectDragGesturesAfterLongPress
                        }
                        KimoHaptics.performDragStart(view, hapticsEnabled)
                        isDragging = true
                        dragStartAnchorUs = latestClipStartUs
                        dragDeltaX = 0f
                        dragDeltaY = 0f
                        lastSnappedLineUs = null
                        lastNotifiedTargetRow = latestRowIndex
                        latestOnEnsureSelected()
                        latestOnDragUpdate(dragStartAnchorUs, latestRowIndex)
                    },
                    onDragEnd = {
                        if (!isDragging) return@detectDragGesturesAfterLongPress
                        val deltaUs = ((dragDeltaX / latestPxPerSec) * 1_000_000f).toLong()
                        val rawStartUs = (dragStartAnchorUs + deltaUs).coerceAtLeast(0L)
                        val durUs = TimelineEngine.clipDurationUs(clip).coerceAtLeast(1L)
                        val finalStartUs = if (latestSnapEnabled) {
                            val thr = computeMagneticSnapThresholdUs(latestPxPerSec, density.density)
                            snapSpanMoveMagneticallyUs(rawStartUs, durUs, latestSnapTargetsProvider(), thr).snappedUs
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
                        latestOnSnapChanged(null)
                        latestOnDragCommit(finalStartUs, targetRow)
                    },
                    onDragCancel = {
                        if (!isDragging) return@detectDragGesturesAfterLongPress
                        isDragging = false
                        dragDeltaX = 0f
                        dragDeltaY = 0f
                        lastSnappedLineUs = null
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
                        val durUs = TimelineEngine.clipDurationUs(clip).coerceAtLeast(1L)
                        val previewStartUs = if (latestSnapEnabled) {
                            val thr = computeMagneticSnapThresholdUs(latestPxPerSec, density.density)
                            val snap = snapSpanMoveMagneticallyUs(rawStartUs, durUs, latestSnapTargetsProvider(), thr)
                            if (snap.snapLineUs != lastSnappedLineUs) {
                                lastSnappedLineUs = snap.snapLineUs
                                latestOnSnapChanged(snap.snapLineUs)
                                if (snap.didSnap) KimoHaptics.performSnapTick(view, hapticsEnabled)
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
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                        }
                        latestOnDragUpdate(previewStartUs, targetRow)
                    }
                )
            }
            .testTag("timeline_clip_${clip.id}")
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            TimelineClipVisualContent(
                clip = clip,
                trackType = trackType,
                asset = asset,
                thumbnailPaths = thumbnailPaths,
                waveformPeaks = waveformPeaks,
                widthDp = widthDp,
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
                widthDp = widthDp,
                effectiveWidthDp = effectiveWidthDp,
                keyframeOffsets = keyframeOffsets,
                playheadUsProvider = playheadUsProvider,
                isTrackExpanded = isTrackExpanded,
                hapticsEnabled = hapticsEnabled,
                onJumpToKeyframe = onJumpToKeyframe
            )

            if (isTrackExpanded && isSelected && !trackLocked && !isDragging) {
                TimelineClipTrimHandle(
                    isLeft = true,
                    clipId = clip.id,
                    isTrimming = isTrimmingLeft,
                    laneAccent = laneAccent,
                    pxPerSecPx = pxPerSecPx,
                    onDragStart = {
                        isTrimmingLeft = true
                        liveLeftTrimPx = 0f
                        latestOnScrubStart()
                        KimoHaptics.performDragStart(view, hapticsEnabled)
                    },
                    onDragDelta = { dragAmount, lastSnapUs, updateLastSnap ->
                        liveLeftTrimPx += dragAmount
                        val previewDeltaUs = ((liveLeftTrimPx / latestPxPerSec) * 1_000_000f).toLong()
                        val rawEdgeUs = (latestClipStartUs + previewDeltaUs)
                            .coerceIn(0L, (latestClipStartUs + clipDurUs - 100_000L).coerceAtLeast(0L))
                        val snappedEdgeUs = if (latestSnapEnabled) {
                            val thr = computeMagneticSnapThresholdUs(latestPxPerSec, density.density)
                            val snap = snapEdgeMagneticallyUs(rawEdgeUs, latestSnapTargetsProvider(), thr)
                            if (snap.snapLineUs != lastSnapUs) {
                                updateLastSnap(snap.snapLineUs)
                                latestOnSnapChanged(snap.snapLineUs)
                                if (snap.didSnap) KimoHaptics.performSnapTick(view, hapticsEnabled)
                            }
                            snap.snappedUs.coerceIn(0L, (latestClipStartUs + clipDurUs - 100_000L).coerceAtLeast(0L))
                        } else rawEdgeUs
                        latestOnScrubToUs(snappedEdgeUs)
                    },
                    onDragEnd = {
                        val rawDeltaUs = ((liveLeftTrimPx / latestPxPerSec) * 1_000_000f).toLong()
                        val rawEdgeUs = (latestClipStartUs + rawDeltaUs)
                            .coerceIn(0L, (latestClipStartUs + clipDurUs - 100_000L).coerceAtLeast(0L))
                        val settledUs = if (latestSnapEnabled) {
                            val thr = computeMagneticSnapThresholdUs(latestPxPerSec, density.density)
                            snapEdgeMagneticallyUs(rawEdgeUs, latestSnapTargetsProvider(), thr).snappedUs
                                .coerceIn(0L, (latestClipStartUs + clipDurUs - 100_000L).coerceAtLeast(0L))
                        } else rawEdgeUs
                        val snappedDeltaUs = settledUs - latestClipStartUs
                        isTrimmingLeft = false
                        liveLeftTrimPx = 0f
                        latestOnSnapChanged(null)
                        latestOnScrubEnd(settledUs)
                        if (snappedDeltaUs != 0L) latestOnTrimStart(snappedDeltaUs)
                    },
                    onDragCancel = {
                        isTrimmingLeft = false
                        liveLeftTrimPx = 0f
                        latestOnSnapChanged(null)
                        latestOnScrubEnd(latestClipStartUs)
                    }
                )

                TimelineClipTrimHandle(
                    isLeft = false,
                    clipId = clip.id,
                    isTrimming = isTrimmingRight,
                    laneAccent = laneAccent,
                    pxPerSecPx = pxPerSecPx,
                    onDragStart = {
                        isTrimmingRight = true
                        liveRightTrimPx = 0f
                        latestOnScrubStart()
                        KimoHaptics.performDragStart(view, hapticsEnabled)
                    },
                    onDragDelta = { dragAmount, lastSnapUs, updateLastSnap ->
                        liveRightTrimPx += dragAmount
                        val previewDeltaUs = ((liveRightTrimPx / latestPxPerSec) * 1_000_000f).toLong()
                        val rawEdgeUs = (latestClipStartUs + clipDurUs + previewDeltaUs)
                            .coerceAtLeast(latestClipStartUs + 100_000L)
                        val snappedEdgeUs = if (latestSnapEnabled) {
                            val thr = computeMagneticSnapThresholdUs(latestPxPerSec, density.density)
                            val snap = snapEdgeMagneticallyUs(rawEdgeUs, latestSnapTargetsProvider(), thr)
                            if (snap.snapLineUs != lastSnapUs) {
                                updateLastSnap(snap.snapLineUs)
                                latestOnSnapChanged(snap.snapLineUs)
                                if (snap.didSnap) KimoHaptics.performSnapTick(view, hapticsEnabled)
                            }
                            snap.snappedUs.coerceAtLeast(latestClipStartUs + 100_000L)
                        } else rawEdgeUs
                        latestOnScrubToUs(snappedEdgeUs)
                    },
                    onDragEnd = {
                        val rawDeltaUs = ((liveRightTrimPx / latestPxPerSec) * 1_000_000f).toLong()
                        val rawEdgeUs = (latestClipStartUs + clipDurUs + rawDeltaUs)
                            .coerceAtLeast(latestClipStartUs + 100_000L)
                        val settledUs = if (latestSnapEnabled) {
                            val thr = computeMagneticSnapThresholdUs(latestPxPerSec, density.density)
                            snapEdgeMagneticallyUs(rawEdgeUs, latestSnapTargetsProvider(), thr).snappedUs
                                .coerceAtLeast(latestClipStartUs + 100_000L)
                        } else rawEdgeUs
                        val snappedDeltaUs = settledUs - (latestClipStartUs + clipDurUs)
                        isTrimmingRight = false
                        liveRightTrimPx = 0f
                        latestOnSnapChanged(null)
                        latestOnScrubEnd(settledUs)
                        if (snappedDeltaUs != 0L) latestOnTrimEnd(snappedDeltaUs)
                    },
                    onDragCancel = {
                        isTrimmingRight = false
                        liveRightTrimPx = 0f
                        latestOnSnapChanged(null)
                        latestOnScrubEnd(latestClipStartUs + clipDurUs)
                    }
                )
            }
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
        thumbnailPaths.map { File(it) }.filter { it.exists() && it.length() > 0L }
    }
    val directVisualModel: Any? = remember(asset?.localPath, asset?.uri, asset?.mediaType) {
        if (asset == null || asset.mediaType == MediaType.AUDIO) {
            null
        } else {
            val pathFile = asset.localPath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
            if (pathFile != null) {
                pathFile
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
            Box(modifier = Modifier.fillMaxSize()) {
                Canvas(modifier = Modifier.fillMaxSize().background(Color(0xFF1B1D23))) {
                    val cell = 7.dp.toPx()
                    val cols = (size.width / cell).toInt() + 1
                    val rows = (size.height / cell).toInt() + 1
                    for (r in 0 until rows) {
                        for (c in 0 until cols) {
                            if ((r + c) % 2 == 0) {
                                drawRect(
                                    color = Color(0xFF282B33),
                                    topLeft = Offset(c * cell, r * cell),
                                    size = Size(cell, cell)
                                )
                            }
                        }
                    }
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
            val sampleBars = (size.width / 3.4.dp.toPx()).toInt().coerceIn(8, 84)
            val step = size.width / sampleBars
            for (i in 0 until sampleBars) {
                val amp = if (waveformPeaks.isNotEmpty()) {
                    val peakIdx = ((i.toFloat() / sampleBars.coerceAtLeast(1)) * waveformPeaks.size)
                        .toInt()
                        .coerceIn(0, waveformPeaks.lastIndex)
                    waveformPeaks[peakIdx].coerceIn(0.18f, 1f)
                } else {
                    0.28f + 0.58f * abs(sin((i * 0.72f).toDouble())).toFloat()
                }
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
            .padding(horizontal = if (isSelected && isTrackExpanded) 16.dp else 6.dp, vertical = 3.dp)
    ) {
        if (isTrackExpanded && isSelected && clipCount > 1 && !trackLocked && !isDragging) {
            Row(
                modifier = Modifier.align(Alignment.BottomEnd),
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
                        modifier = Modifier.testTag("clip_swap_left_${clip.id}")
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
                        modifier = Modifier.testTag("clip_swap_right_${clip.id}")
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
    widthDp: Dp,
    effectiveWidthDp: Dp,
    keyframeOffsets: List<Long>,
    playheadUsProvider: () -> Long,
    isTrackExpanded: Boolean,
    hapticsEnabled: Boolean,
    onJumpToKeyframe: (Long) -> Unit
) {
    val density = LocalDensity.current
    val view = LocalView.current

    if (clip.beatMarkersUs.isNotEmpty()) {
        val clipWidthPx = with(density) { widthDp.toPx() }
        val usableWidthPx = (clipWidthPx - 12f).coerceAtLeast(12f)
        clip.beatMarkersUs.forEachIndexed { beatIdx, beatUs ->
            val fraction = (beatUs.toFloat() / clipDurUs.toFloat()).coerceIn(0f, 1f)
            val xPx = (6f + fraction * usableWidthPx - 2.5f).roundToInt()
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

    if (keyframeOffsets.isNotEmpty()) {
        val clipWidthPx = with(density) { effectiveWidthDp.toPx() }
        val usableWidthPx = (clipWidthPx - 28f).coerceAtLeast(16f)
        val currentPlayheadUs = playheadUsProvider()
        keyframeOffsets.forEachIndexed { kfIndex, offsetUs ->
            val fraction = (offsetUs.toFloat() / clipDurUs.toFloat()).coerceIn(0f, 1f)
            val xPx = (14f + fraction * usableWidthPx - 5f).roundToInt()
            val isNearPlayhead = abs((clip.timelineStartUs + offsetUs) - currentPlayheadUs) <= 120_000L
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .offset { IntOffset(xPx, -4) }
                    .size(if (isTrackExpanded) 11.dp else 7.dp)
                    .rotate(45f)
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (isNearPlayhead) KimoDesign.colors.keyframeActive else KimoDesign.colors.keyframeIdle)
                    .clickable(enabled = isTrackExpanded) {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onJumpToKeyframe(offsetUs)
                    }
                    .testTag("clip_kf_diamond_${clip.id}_$kfIndex")
            )
        }
    }
}

@Composable
private fun BoxScope.TimelineClipTrimHandle(
    isLeft: Boolean,
    clipId: String,
    isTrimming: Boolean,
    laneAccent: Color,
    pxPerSecPx: Float,
    onDragStart: () -> Unit,
    onDragDelta: (dragAmount: Float, lastSnapUs: Long?, updateLastSnap: (Long?) -> Unit) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit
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
            .width(28.dp)
            .fillMaxHeight()
            .pointerInput(clipId, pxPerSecPx, isLeft) {
                var lastTrimSnapLineUs: Long? = null
                detectHorizontalDragGestures(
                    onDragStart = {
                        lastTrimSnapLineUs = null
                        onDragStart()
                    },
                    onDragEnd = {
                        lastTrimSnapLineUs = null
                        onDragEnd()
                    },
                    onDragCancel = {
                        lastTrimSnapLineUs = null
                        onDragCancel()
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        onDragDelta(dragAmount, lastTrimSnapLineUs) { lastTrimSnapLineUs = it }
                    }
                )
            }
            .testTag(if (isLeft) "trim_handle_left_$clipId" else "trim_handle_right_$clipId"),
        contentAlignment = if (isLeft) Alignment.CenterStart else Alignment.CenterEnd
    ) {
        Box(
            modifier = Modifier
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
}
