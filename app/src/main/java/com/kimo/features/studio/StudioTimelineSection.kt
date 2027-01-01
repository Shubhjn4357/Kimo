package com.kimo.features.studio
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.AudioIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.core.ui.icons.MediaIcons

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.key
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.launch
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.defaultMinSize
import coil.request.ImageRequest
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.PointerInputChange
import kotlinx.coroutines.withTimeoutOrNull
import com.kimo.core.model.EasingSpec
import com.kimo.core.model.EasingType
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.TimelineMarker
import com.kimo.core.model.TimelineMarkerType
import com.kimo.core.model.TimelineTrimMode
import com.kimo.core.model.EditorTrack
import com.kimo.core.model.KeyframeButtonState
import com.kimo.core.model.KeyframeProperty
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import com.kimo.core.model.TrackType
import com.kimo.core.motion.MotionCurveEvaluator
import com.kimo.core.timeline.TimelineEngine
import com.kimo.design.components.StudioBorderlessButton
import com.kimo.design.components.StudioExpressiveButtonGroup
import com.kimo.design.components.StudioIconButton
import com.kimo.design.components.StudioOdometerText
import com.kimo.design.components.StudioSurfaceCard
import com.kimo.design.tokens.KimoDesign
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoSpacing
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt


internal fun playheadUsToScrollPx(playheadUs: Long, pxPerSecPx: Float): Int =
    ((playheadUs.coerceAtLeast(0L) / 1_000_000f) * pxPerSecPx.coerceAtLeast(1f))
        .roundToInt()
        .coerceAtLeast(0)

internal fun scrollPxToPlayheadUs(
    scrollPx: Int,
    pxPerSecPx: Float,
    totalDurationUs: Long
): Long {
    if (pxPerSecPx <= 0.01f) return 0L
    return ((scrollPx.coerceAtLeast(0) / pxPerSecPx) * 1_000_000f)
        .toLong()
        .coerceIn(0L, totalDurationUs.coerceAtLeast(0L))
}

/**
 * Pure decision rule controlling whether the timeline's horizontal scroll position should be
 * programmatically locked to [anchorPlayheadUs]. Prevents fighting active user drags/flings
 * and avoids ±1–3px rounding snap-backs right after the user lifts their finger.
 */
internal fun shouldProgrammaticallyLockTimelineScroll(
    hasActiveClipDrag: Boolean,
    isClipTrimming: Boolean,
    isFilmstripScrolling: Boolean,
    isScrollInProgress: Boolean,
    isPlaying: Boolean,
    isPlayheadScrubbing: Boolean,
    isHoldPrecisionExpanded: Boolean,
    isFramePrecisionExpanded: Boolean,
    isExpandingOrCollapsing: Boolean,
    anchorPlayheadUs: Long,
    lastFilmstripEmittedUs: Long
): Boolean {
    if (hasActiveClipDrag || isClipTrimming) return false
    if (isHoldPrecisionExpanded || isExpandingOrCollapsing) return true
    if (isPlayheadScrubbing && isFramePrecisionExpanded) return true
    if (isPlayheadScrubbing) return false
    if (isPlaying) return true
    if (isFilmstripScrolling || isScrollInProgress) return false
    // Do not echo a scrollTo back onto the ScrollState for a playhead value that originated
    // from the user's own filmstrip scroll — prevents rounding snap-backs and frame jumps on finger lift.
    if (lastFilmstripEmittedUs != Long.MIN_VALUE && anchorPlayheadUs == lastFilmstripEmittedUs) {
        return false
    }
    return true
}

internal fun computeVerticalCenterPadDp(
    viewportHeightDp: Float,
    contentHeightDp: Float
): Float = ((viewportHeightDp - contentHeightDp) * 0.5f).coerceAtLeast(0f)

internal data class DynamicTimelineRulerSpec(
    val contentDurationSec: Float,
    val canvasDurationSec: Float,
    val rulerEndSec: Int,
    val majorStepSec: Int,
    val showHalfSecondTicks: Boolean
)

/**
 * Computes a truly dynamic timeline ruler range derived strictly from [totalDurationUs].
 * Never pads short clips (< 6s) out to a fixed 8s/10s floor, so a 4.2s clip renders a crisp
 * 0s..5s ruler and stops scrolling/playing at the exact clip end.
 */
internal fun computeDynamicTimelineRulerSpec(
    totalDurationUs: Long,
    timelineZoom: Float
): DynamicTimelineRulerSpec {
    if (totalDurationUs <= 0L) {
        return DynamicTimelineRulerSpec(
            contentDurationSec = 0f,
            canvasDurationSec = 3f,
            rulerEndSec = 3,
            majorStepSec = 1,
            showHalfSecondTicks = true
        )
    }
    val contentSec = (totalDurationUs / 1_000_000f).coerceAtLeast(0.25f)
    val endSec = kotlin.math.ceil(contentSec.toDouble()).toInt().coerceAtLeast(1)
    val majorStep = when {
        contentSec <= 6f -> 1
        timelineZoom >= 1.8f -> 1
        timelineZoom >= 0.90f -> 2
        else -> 5
    }
    val halfTicks = timelineZoom >= 1.15f || contentSec <= 6f
    return DynamicTimelineRulerSpec(
        contentDurationSec = contentSec,
        canvasDurationSec = contentSec,
        rulerEndSec = endSec,
        majorStepSec = majorStep,
        showHalfSecondTicks = halfTicks
    )
}

internal fun frameDurationUsForFps(frameRate: Int): Long =
    (1_000_000L / frameRate.coerceIn(24, 60)).coerceAtLeast(16_667L)

internal fun snapUsToFrame(
    timeUs: Long,
    frameRate: Int,
    totalDurationUs: Long
): Long {
    val maxUs = totalDurationUs.coerceAtLeast(0L)
    if (maxUs == 0L) return 0L
    val frameUs = frameDurationUsForFps(frameRate)
    val clamped = timeUs.coerceIn(0L, maxUs)
    val frameIdx = kotlin.math.round(clamped.toDouble() / frameUs.toDouble()).toLong()
    return (frameIdx * frameUs).coerceIn(0L, maxUs)
}

internal fun stepFramesUs(
    anchorUs: Long,
    deltaFrames: Int,
    frameRate: Int,
    totalDurationUs: Long
): Long {
    val maxUs = totalDurationUs.coerceAtLeast(0L)
    if (maxUs == 0L) return 0L
    val frameUs = frameDurationUsForFps(frameRate)
    val anchorFrameIdx = kotlin.math.round(anchorUs.coerceIn(0L, maxUs).toDouble() / frameUs.toDouble()).toLong()
    val targetFrameIdx = (anchorFrameIdx + deltaFrames.toLong()).coerceAtLeast(0L)
    return (targetFrameIdx * frameUs).coerceIn(0L, maxUs)
}

internal fun computePrecisionExpandedPxPerSecDp(frameRate: Int): Float {
    val fps = frameRate.coerceIn(24, 60)
    // Target ~14dp per frame at 30fps (420dp/s) and ~9dp per frame at 60fps (540dp/s)
    // so clips, keyframe diamonds, and single-frame ticks spread cleanly across the viewport.
    val dpPerFrame = if (fps <= 30) 14f else 9f
    return (fps * dpPerFrame).coerceIn(360f, 560f)
}

internal fun formatTimelineFrameClock(timeUs: Long, frameRate: Int): String {
    val fps = frameRate.coerceIn(24, 60)
    val clampedUs = timeUs.coerceAtLeast(0L)
    val totalSeconds = clampedUs / 1_000_000L
    val mins = totalSeconds / 60L
    val secs = totalSeconds % 60L
    val remUs = clampedUs % 1_000_000L
    val frameUs = frameDurationUsForFps(fps)
    val frameInSec = kotlin.math.round(remUs.toDouble() / frameUs.toDouble()).toInt().coerceIn(0, fps - 1)
    return String.format("%02d:%02d · F%02d", mins, secs, frameInSec)
}

@Composable
internal fun trackAccentColor(type: TrackType): Color = when (type) {
    TrackType.VIDEO -> KimoDesign.colors.trackVideo
    TrackType.IMAGE, TrackType.OVERLAY, TrackType.STICKER, TrackType.GRAPHIC -> KimoDesign.colors.trackOverlay
    TrackType.EFFECT, TrackType.ADJUSTMENT -> KimoDesign.colors.trackEffect
    TrackType.TEXT -> KimoDesign.colors.trackText
    TrackType.SUBTITLE -> KimoDesign.colors.trackSubtitle
    TrackType.AUDIO, TrackType.MUSIC, TrackType.SFX -> KimoDesign.colors.trackAudio
    TrackType.VOICEOVER -> KimoDesign.colors.trackVoiceover
}

internal const val DRAG_TARGET_NEW_LAYER_ABOVE = -1
internal const val DRAG_TARGET_NEW_LANE_BELOW = -2

/**
 * Computes which timeline lane a vertically dragged clip is targeting using actual row heights
 * (accounting for expanded selected tracks). Returns:
 * - [DRAG_TARGET_NEW_LAYER_ABOVE] (-1) when dragged above the topmost row
 * - [DRAG_TARGET_NEW_LANE_BELOW] (-2) when dragged below the bottommost row
 * - `0 until rowHeightsPx.size` when hovering over an existing lane
 */
internal fun computeDragTargetRow(
    sourceRowIndex: Int,
    dragDeltaY: Float,
    rowHeightsPx: List<Float>,
    rowSpacingPx: Float,
    fallbackRowStepPx: Float
): Int {
    if (rowHeightsPx.isEmpty()) return sourceRowIndex
    val clampedSource = sourceRowIndex.coerceIn(0, rowHeightsPx.lastIndex)
    // Build vertical center Y of each row relative to row 0 top
    var top = 0f
    var sourceCenterY = 0f
    val centers = FloatArray(rowHeightsPx.size) { idx ->
        val h = rowHeightsPx[idx].coerceAtLeast(1f)
        val center = top + h * 0.5f
        if (idx == clampedSource) sourceCenterY = center
        top += h + rowSpacingPx
        center
    }
    val totalHeight = (top - rowSpacingPx).coerceAtLeast(fallbackRowStepPx)
    val pointerY = sourceCenterY + dragDeltaY
    val edgeMargin = (fallbackRowStepPx * 0.42f).coerceAtLeast(18f)
    if (pointerY < -edgeMargin) return DRAG_TARGET_NEW_LAYER_ABOVE
    if (pointerY > totalHeight + edgeMargin) return DRAG_TARGET_NEW_LANE_BELOW

    var bestIdx = clampedSource
    var bestDist = Float.MAX_VALUE
    for (idx in centers.indices) {
        val dist = abs(pointerY - centers[idx])
        if (dist < bestDist) {
            bestDist = dist
            bestIdx = idx
        }
    }
    return bestIdx
}


@Composable
fun StudioTimelineSection(
    state: StudioTimelineCoreState,
    clipCallbacks: StudioTimelineClipCallbacks,
    hostCallbacks: StudioTimelineHostCallbacks,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()
    var editingMarker by remember { mutableStateOf<TimelineMarker?>(null) }
    val snapFlashAlpha = remember { Animatable(0f) }
    val splitFlashAlpha = remember { Animatable(0f) }
    val splitRecoilProgress = remember { Animatable(0f) }

    LaunchedEffect(state.splitPulseNonce) {
        if (state.splitPulseNonce > 0) {
            coroutineScope.launch {
                splitFlashAlpha.snapTo(1f)
                splitFlashAlpha.animateTo(0f, animationSpec = tween(durationMillis = 320))
            }
            splitRecoilProgress.snapTo(1f)
            splitRecoilProgress.animateTo(
                targetValue = 0f,
                animationSpec = spring(dampingRatio = 0.52f, stiffness = Spring.StiffnessMedium)
            )
        }
    }

    val frameRate = (state.project.frameRateNumerator / state.project.frameRateDenominator.coerceAtLeast(1)).coerceIn(24, 60)
    val frameDurationUs = remember(frameRate) { frameDurationUsForFps(frameRate) }
    var isHoldPrecisionExpanded by remember { mutableStateOf(false) }
    var internalLockedFramePrecision by remember { mutableStateOf(false) }
    val isLockedFramePrecision = state.externalLockedFramePrecision ?: internalLockedFramePrecision
    val toggleLockedFramePrecision: () -> Unit = {
        if (hostCallbacks.onToggleExternalLockedFramePrecision != null) {
            hostCallbacks.onToggleExternalLockedFramePrecision.invoke()
        } else {
            internalLockedFramePrecision = !internalLockedFramePrecision
        }
    }
    val isFramePrecisionExpanded = isHoldPrecisionExpanded || isLockedFramePrecision
    val precisionExpandFraction by animateFloatAsState(
        targetValue = if (isFramePrecisionExpanded) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow),
        label = "timeline_frame_precision_expand"
    )
    val basePxPerSecDp = (48f * state.timelineZoom).dp
    val expandedPxPerSecDp = computePrecisionExpandedPxPerSecDp(frameRate).dp
    val pxPerSecDp = lerp(basePxPerSecDp, expandedPxPerSecDp, precisionExpandFraction)
    val pxPerSecPx = with(density) { pxPerSecDp.toPx() }
    val rowStepPx = with(density) { (COMPACT_TRACK_HEIGHT + TRACK_ROW_SPACING).toPx() }
    val timelineScrollState = rememberScrollState()
    val verticalRowsScroll = rememberScrollState()
    val latestPlayheadUsProvider by rememberUpdatedState(state.playheadUsProvider)
    val latestTotalDurationUs by rememberUpdatedState(state.totalDurationUs)
    val latestPxPerSecPx by rememberUpdatedState(pxPerSecPx)
    val latestProject by rememberUpdatedState(state.project)
    val latestSnapEnabled by rememberUpdatedState(state.snapEnabled)
    val latestIsLockedFramePrecision by rememberUpdatedState(isLockedFramePrecision)
    val latestIsHoldPrecisionExpanded by rememberUpdatedState(isHoldPrecisionExpanded)
    val latestOnScrubStart by rememberUpdatedState(hostCallbacks.onScrubStart)
    val latestOnScrubToUs by rememberUpdatedState(hostCallbacks.onScrubToUs)
    val latestOnScrubEnd by rememberUpdatedState(hostCallbacks.onScrubEnd)
    val latestOnClipDragActiveChanged by rememberUpdatedState(hostCallbacks.onClipDragActiveChanged)

    var activeDrag by remember { mutableStateOf<ActiveClipDragState?>(null) }
    var activeMagneticSnapUs by remember { mutableStateOf<Long?>(null) }
    var pinnedTrackIds by remember(state.project.id) { mutableStateOf<Set<String>>(emptySet()) }
    var isRulerZooming by remember { mutableStateOf(false) }
    var gestureOwner by remember { mutableStateOf(TimelineGestureOwner.NONE) }
    var isPlayheadScrubbing by remember { mutableStateOf(false) }
    var scrubbingPlayheadUs by remember { mutableLongStateOf(state.playheadUsProvider()) }
    var programmaticScrollDepth by remember { mutableIntStateOf(0) }
    var lastFilmstripEmittedUs by remember { mutableLongStateOf(Long.MIN_VALUE) }
    var isFilmstripScrolling by remember { mutableStateOf(false) }
    var isClipTrimming by remember { mutableStateOf(false) }
    var isBeatPinDragging by remember { mutableStateOf(false) }
    var isOverlayItemDragging by remember { mutableStateOf(false) }
    var pendingPinchAnchorUs by remember { mutableStateOf<Long?>(null) }

    val assetMap = remember(state.project.assets) { state.project.assets.associateBy { it.id } }
    val dynamicTracks = remember(state.project.tracks) {
        val populated = state.project.tracks.filter { it.clips.isNotEmpty() }
        val sorted = TimelineEngine.sortTracksForTimelineHierarchy(populated)
        if (sorted.isNotEmpty()) {
            sorted
        } else {
            listOfNotNull(state.project.tracks.firstOrNull { it.type == TrackType.VIDEO } ?: state.project.tracks.firstOrNull())
        }
    }
    val depthTextLanes = remember(state.project.depthTypography, state.project.depthTypographyItems) {
        packDepthTextLanes(state.project.effectiveDepthTypographyItems())
    }
    val visualElementLanes = remember(state.project.visualElements) {
        packVisualElementLanes(state.project.visualElements)
    }
    val extraOverlayLayerCount = depthTextLanes.size + visualElementLanes.size
    val extraOverlayLayersHeightDp = if (extraOverlayLayerCount > 0) {
        (OVERLAY_LAYER_TRACK_HEIGHT + TRACK_ROW_SPACING) * extraOverlayLayerCount
    } else {
        0.dp
    }
    val rulerSpec = remember(state.totalDurationUs, state.timelineZoom) {
        computeDynamicTimelineRulerSpec(totalDurationUs = state.totalDurationUs, timelineZoom = state.timelineZoom)
    }
    val selectedTrack = remember(state.project.tracks, state.selectedTrackId) {
        state.project.tracks.firstOrNull { it.id == state.selectedTrackId }
    }
    val selectedClip = remember(selectedTrack, state.selectedClipId) {
        selectedTrack?.clips?.firstOrNull { it.id == state.selectedClipId }
    }
    val visibleKeyframeTimestampsUs = remember(state.project.tracks, selectedClip) {
        val sourceClips = if (selectedClip != null) listOf(selectedClip) else state.project.tracks.flatMap { it.clips }
        sourceClips
            .flatMap { clip ->
                MotionCurveEvaluator.distinctKeyframeTimesUs(clip).map { offsetUs -> clip.timelineStartUs + offsetUs }
            }
            .distinct()
            .sorted()
    }

    LaunchedEffect(activeDrag != null) {
        latestOnClipDragActiveChanged(activeDrag != null)
    }

    DisposableEffect(Unit) {
        onDispose {
            if (isFilmstripScrolling || isPlayheadScrubbing || isHoldPrecisionExpanded) {
                latestOnScrubEnd(latestPlayheadUsProvider())
            }
        }
    }

    val isExpandingOrCollapsing = precisionExpandFraction > 0.001f && precisionExpandFraction < 0.999f
    val latestIsPlaying by rememberUpdatedState(state.isPlaying)
    val latestIsPlayheadScrubbing by rememberUpdatedState(isPlayheadScrubbing)
    val latestIsFramePrecisionExpanded by rememberUpdatedState(isFramePrecisionExpanded)
    val latestIsExpandingOrCollapsing by rememberUpdatedState(isExpandingOrCollapsing)
    val latestIsFilmstripScrolling by rememberUpdatedState(isFilmstripScrolling)
    val latestIsClipTrimming by rememberUpdatedState(isClipTrimming)
    val latestActiveDrag by rememberUpdatedState(activeDrag)
    val latestIsBeatPinDragging by rememberUpdatedState(isBeatPinDragging)
    val latestIsOverlayItemDragging by rememberUpdatedState(isOverlayItemDragging)
    val latestBeatSnapEnabled by rememberUpdatedState(state.beatSnapEnabled)
    val latestHapticsEnabled by rememberUpdatedState(state.hapticsEnabled)

    LaunchedEffect(pxPerSecPx) {
        lastFilmstripEmittedUs = Long.MIN_VALUE
    }
    LaunchedEffect(timelineScrollState, pxPerSecPx) {
        snapshotFlow {
            val anchorUs = if (latestIsPlayheadScrubbing || latestIsHoldPrecisionExpanded) {
                scrubbingPlayheadUs
            } else {
                latestPlayheadUsProvider()
            }
            anchorUs to shouldProgrammaticallyLockTimelineScroll(
                hasActiveClipDrag = latestActiveDrag != null || latestIsBeatPinDragging || latestIsOverlayItemDragging,
                isClipTrimming = latestIsClipTrimming,
                isFilmstripScrolling = latestIsFilmstripScrolling,
                isScrollInProgress = timelineScrollState.isScrollInProgress,
                isPlaying = latestIsPlaying,
                isPlayheadScrubbing = latestIsPlayheadScrubbing,
                isHoldPrecisionExpanded = latestIsHoldPrecisionExpanded,
                isFramePrecisionExpanded = latestIsFramePrecisionExpanded,
                isExpandingOrCollapsing = latestIsExpandingOrCollapsing,
                anchorPlayheadUs = anchorUs,
                lastFilmstripEmittedUs = lastFilmstripEmittedUs
            )
        }.collect { (anchorUs, shouldLock) ->
            if (shouldLock) {
                if (lastFilmstripEmittedUs != Long.MIN_VALUE && anchorUs != lastFilmstripEmittedUs) {
                    lastFilmstripEmittedUs = Long.MIN_VALUE
                }
                val maxScroll = timelineScrollState.maxValue.coerceAtLeast(0)
                val targetScroll = playheadUsToScrollPx(anchorUs, latestPxPerSecPx).coerceIn(0, maxScroll)
                if (abs(timelineScrollState.value - targetScroll) >= 1) {
                    programmaticScrollDepth += 1
                    try {
                        timelineScrollState.scrollTo(targetScroll)
                    } finally {
                        programmaticScrollDepth = (programmaticScrollDepth - 1).coerceAtLeast(0)
                    }
                }
            }
        }
    }

    LaunchedEffect(state.timelineZoom, pxPerSecPx, timelineScrollState.maxValue) {
        val anchorUs = pendingPinchAnchorUs ?: return@LaunchedEffect
        val maxScroll = timelineScrollState.maxValue.coerceAtLeast(0)
        val targetScroll = playheadUsToScrollPx(anchorUs, pxPerSecPx).coerceIn(0, maxScroll)
        pendingPinchAnchorUs = null
        lastFilmstripEmittedUs = Long.MIN_VALUE
        programmaticScrollDepth += 1
        try {
            timelineScrollState.scrollTo(targetScroll)
        } finally {
            programmaticScrollDepth = (programmaticScrollDepth - 1).coerceAtLeast(0)
        }
    }

    LaunchedEffect(timelineScrollState, frameRate) {
        var wasUserScrolling = false
        var lastSteppedFrameUs = Long.MIN_VALUE
        var lastFilmstripMagnetUs = Long.MIN_VALUE
        var cachedFilmstripSnapTargets: List<Long> = emptyList()
        snapshotFlow { timelineScrollState.value to timelineScrollState.isScrollInProgress }
            .collect { (scrollPx, inProgress) ->
                val isProgrammaticNow = programmaticScrollDepth > 0
                if (inProgress && !isProgrammaticNow && !isPlayheadScrubbing && !latestIsHoldPrecisionExpanded && activeDrag == null) {
                    if (!wasUserScrolling) {
                        wasUserScrolling = true
                        isFilmstripScrolling = true
                        lastSteppedFrameUs = Long.MIN_VALUE
                        lastFilmstripMagnetUs = Long.MIN_VALUE
                        cachedFilmstripSnapTargets = when {
                            latestSnapEnabled -> collectTimelineSnapTargetsUs(
                                project = latestProject,
                                playheadUs = 0L,
                                includePlayhead = false
                            )
                            latestBeatSnapEnabled -> collectProjectBeatMarkers(latestProject)
                                .map { it.globalTimeUs }
                                .distinct()
                                .sorted()
                            else -> emptyList()
                        }
                        latestOnScrubStart()
                    }
                    val rawTargetUs = scrollPxToPlayheadUs(scrollPx, latestPxPerSecPx, latestTotalDurationUs)
                    if (latestIsLockedFramePrecision) {
                        val snappedUs = snapUsToFrame(rawTargetUs, frameRate, latestTotalDurationUs)
                        if (snappedUs != lastSteppedFrameUs) {
                            lastSteppedFrameUs = snappedUs
                            lastFilmstripEmittedUs = snappedUs
                            KimoHaptics.performSnapTick(view, latestHapticsEnabled)
                            latestOnScrubToUs(snappedUs)
                        }
                    } else {
                        val targetUs = if ((latestSnapEnabled || latestBeatSnapEnabled) && cachedFilmstripSnapTargets.isNotEmpty()) {
                            val thr = computeMagneticSnapThresholdUs(latestPxPerSecPx, density.density, magnetDp = 8f)
                            val snap = snapEdgeMagneticallyUs(rawTargetUs, cachedFilmstripSnapTargets, thr)
                            if (snap.didSnap && snap.snapLineUs != lastFilmstripMagnetUs) {
                                lastFilmstripMagnetUs = snap.snapLineUs ?: Long.MIN_VALUE
                                KimoHaptics.performSnapTick(view, latestHapticsEnabled)
                                coroutineScope.launch {
                                    snapFlashAlpha.snapTo(1f)
                                    snapFlashAlpha.animateTo(0f, animationSpec = tween(durationMillis = 200))
                                }
                            } else if (!snap.didSnap) {
                                lastFilmstripMagnetUs = Long.MIN_VALUE
                            }
                            snap.snappedUs.coerceIn(0L, latestTotalDurationUs)
                        } else {
                            rawTargetUs
                        }
                        lastFilmstripEmittedUs = targetUs
                        latestOnScrubToUs(targetUs)
                    }
                } else if (!inProgress && wasUserScrolling) {
                    wasUserScrolling = false
                    lastSteppedFrameUs = Long.MIN_VALUE
                    lastFilmstripMagnetUs = Long.MIN_VALUE
                    val releaseTargets = cachedFilmstripSnapTargets
                    cachedFilmstripSnapTargets = emptyList()
                    if (!isProgrammaticNow && !isPlayheadScrubbing && !latestIsHoldPrecisionExpanded && activeDrag == null) {
                        val rawFinalUs = scrollPxToPlayheadUs(scrollPx, latestPxPerSecPx, latestTotalDurationUs)
                        val finalUs = if (latestIsLockedFramePrecision) {
                            snapUsToFrame(rawFinalUs, frameRate, latestTotalDurationUs)
                        } else if ((latestSnapEnabled || latestBeatSnapEnabled) && releaseTargets.isNotEmpty()) {
                            val thr = computeMagneticSnapThresholdUs(latestPxPerSecPx, density.density, magnetDp = 8f)
                            snapEdgeMagneticallyUs(rawFinalUs, releaseTargets, thr).snappedUs
                                .coerceIn(0L, latestTotalDurationUs)
                        } else {
                            rawFinalUs
                        }
                        if (finalUs != rawFinalUs) {
                            val snappedScrollPx = playheadUsToScrollPx(finalUs, latestPxPerSecPx)
                                .coerceIn(0, timelineScrollState.maxValue.coerceAtLeast(0))
                            if (abs(timelineScrollState.value - snappedScrollPx) >= 1) {
                                programmaticScrollDepth += 1
                                try {
                                    timelineScrollState.scrollTo(snappedScrollPx)
                                } finally {
                                    programmaticScrollDepth = (programmaticScrollDepth - 1).coerceAtLeast(0)
                                }
                            }
                        }
                        lastFilmstripEmittedUs = finalUs
                        latestOnScrubEnd(finalUs)
                    }
                    isFilmstripScrolling = false
                }
            }
    }

    val overlayActions = remember(toggleLockedFramePrecision) {
        StudioTimelineOverlayActions(
            setGestureOwner = { gestureOwner = it },
            setRulerZooming = { isRulerZooming = it },
            setHoldPrecisionExpanded = { isHoldPrecisionExpanded = it },
            setPlayheadScrubbing = { isPlayheadScrubbing = it },
            setScrubbingPlayheadUs = { scrubbingPlayheadUs = it },
            getScrubbingPlayheadUs = { scrubbingPlayheadUs },
            toggleLockedFramePrecision = toggleLockedFramePrecision,
            onEditMarker = { editingMarker = it },
            onResetProgrammaticScroll = { delta ->
                if (delta > 0) {
                    lastFilmstripEmittedUs = Long.MIN_VALUE
                    programmaticScrollDepth += delta
                } else {
                    programmaticScrollDepth = (programmaticScrollDepth + delta).coerceAtLeast(0)
                }
            },
            onZoomAnchorRequested = { anchorUs ->
                lastFilmstripEmittedUs = Long.MIN_VALUE
                pendingPinchAnchorUs = anchorUs
            }
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clipToBounds()
            .background(Color(0xFF0A0B0E))
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (activeDrag == null) {
                StudioTimelineHeaderBars(
                    state = state,
                    clipCallbacks = clipCallbacks,
                    hostCallbacks = hostCallbacks,
                    selectedTrack = selectedTrack,
                    selectedClip = selectedClip,
                    isFramePrecisionExpanded = isFramePrecisionExpanded,
                    isLockedFramePrecision = isLockedFramePrecision,
                    toggleLockedFramePrecision = toggleLockedFramePrecision,
                    onEditMarker = { editingMarker = it }
                )
            }

            if (clipCallbacks.selectionActionBar != null && activeDrag == null) {
                clipCallbacks.selectionActionBar.invoke()
            }

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = true)
                    .clipToBounds()
                    .background(Color(0xFF0E1014))
            ) {
                val rulerHeightDp = 32.dp
                val tracksViewportHeightDp = (maxHeight - rulerHeightDp).coerceAtLeast(124.dp)
                val viewportWidthDp = (maxWidth - TRACK_HEADER_WIDTH - 1.dp).coerceAtLeast(220.dp)
                val halfViewportDp = viewportWidthDp / 2f
                val halfViewportPx = with(density) { halfViewportDp.toPx() }
                val trackCanvasWidthDp: Dp = halfViewportDp +
                    (pxPerSecDp * rulerSpec.canvasDurationSec).coerceAtLeast(24.dp) +
                    halfViewportDp

                val animatedTrackHeights: List<Dp> = rememberAnimatedTrackHeights(
                    dynamicTracks = dynamicTracks,
                    selectedTrackId = state.selectedTrackId,
                    pinnedTrackIds = pinnedTrackIds,
                    hoveredRowIndex = activeDrag?.targetRowIndex
                )
                val rowSpacingPx = with(density) { TRACK_ROW_SPACING.toPx() }
                val animatedRowHeightsPx: List<Float> = with(density) {
                    animatedTrackHeights.map { it.toPx() }
                }
                val totalTrackAndLayerCount = visualElementLanes.size +
                    depthTextLanes.size +
                    dynamicTracks.size +
                    if (activeDrag != null) 2 else 0
                val rowsSumDp = animatedTrackHeights.fold(0.dp) { acc, h -> acc + h } +
                    (OVERLAY_LAYER_TRACK_HEIGHT * (visualElementLanes.size + depthTextLanes.size)) +
                    (if (activeDrag != null) 60.dp else 0.dp) +
                    (TRACK_ROW_SPACING * (totalTrackAndLayerCount - 1).coerceAtLeast(0))
                val verticalCenterPadDp = computeVerticalCenterPadDp(
                    viewportHeightDp = tracksViewportHeightDp.value,
                    contentHeightDp = rowsSumDp.value
                ).dp
                val fullViewportTrackHeightDp = maxOf(rowsSumDp + verticalCenterPadDp * 2f, tracksViewportHeightDp)
                val displayedPlayheadUsProvider = remember {
                    {
                        if (latestIsPlayheadScrubbing || latestIsHoldPrecisionExpanded) {
                            scrubbingPlayheadUs
                        } else {
                            latestPlayheadUsProvider()
                        }
                    }
                }
                val overlayMetrics = StudioTimelineOverlayMetrics(
                    frameRate = frameRate,
                    frameDurationUs = frameDurationUs,
                    displayedPlayheadUsProvider = displayedPlayheadUsProvider,
                    precisionExpandFraction = precisionExpandFraction,
                    isHoldPrecisionExpanded = isHoldPrecisionExpanded,
                    isLockedFramePrecision = isLockedFramePrecision,
                    isFramePrecisionExpanded = isFramePrecisionExpanded,
                    isPlayheadScrubbing = isPlayheadScrubbing,
                    isFilmstripScrolling = isFilmstripScrolling,
                    isRulerZooming = isRulerZooming,
                    gestureOwner = gestureOwner,
                    pxPerSecPx = pxPerSecPx,
                    halfViewportPx = halfViewportPx,
                    viewportWidthDp = viewportWidthDp,
                    verticalCenterPadDp = verticalCenterPadDp,
                    fullViewportTrackHeightDp = fullViewportTrackHeightDp,
                    timelineScrollState = timelineScrollState,
                    visibleKeyframeTimestampsUs = visibleKeyframeTimestampsUs,
                    snapFlashAlpha = snapFlashAlpha,
                    splitFlashAlpha = splitFlashAlpha,
                    dynamicTracks = dynamicTracks
                )

                Box(modifier = Modifier.fillMaxSize()) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        // Sticky 32dp Time Ruler Header Row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(rulerHeightDp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(TRACK_HEADER_WIDTH)
                                    .fillMaxHeight()
                                    .background(Color(0xFF111318))
                            )
                            Box(
                                modifier = Modifier
                                    .width(0.8.dp)
                                    .fillMaxHeight()
                                    .background(Color.White.copy(alpha = 0.08f))
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clipToBounds()
                                    .background(Color(0xFF0E1014))
                            ) {
                                StudioTimelineSecondsRuler(
                                    rulerEndSec = rulerSpec.rulerEndSec,
                                    majorStepSec = rulerSpec.majorStepSec,
                                    showHalfTicks = rulerSpec.showHalfSecondTicks,
                                    totalSec = rulerSpec.canvasDurationSec,
                                    leadOffsetPx = halfViewportPx,
                                    pxPerSecPx = pxPerSecPx,
                                    scrollXPxProvider = { timelineScrollState.value },
                                    gestureOwner = gestureOwner,
                                    precisionExpandFraction = precisionExpandFraction,
                                    isRulerZooming = isRulerZooming
                                )

                                StudioTimelinePrecisionRulerOverlay(
                                    state = state,
                                    callbacks = hostCallbacks,
                                    metrics = overlayMetrics,
                                    actions = overlayActions,
                                    modifier = Modifier.align(Alignment.TopCenter)
                                )
                            }
                        }

                        // Vertically Scrollable Track & Gutter Area
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .clipToBounds()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .verticalScroll(verticalRowsScroll),
                                verticalArrangement = Arrangement.spacedBy(TRACK_ROW_SPACING)
                            ) {
                                Row(modifier = Modifier.fillMaxWidth()) {
                                    StudioTimelineTrackGutter(
                                        dynamicTracks = dynamicTracks,
                                        visualElementLanes = visualElementLanes,
                                        depthTextLanes = depthTextLanes,
                                        isDepthTextSelected = state.isDepthTextSelected,
                                        selectedDepthTextId = state.selectedDepthTextId,
                                        selectedTrackId = state.selectedTrackId,
                                        selectedVisualElementId = state.selectedVisualElementId,
                                        pinnedTrackIds = pinnedTrackIds,
                                        activeDragTargetRowIndex = activeDrag?.targetRowIndex,
                                        animatedTrackHeights = animatedTrackHeights,
                                        verticalCenterPadDp = verticalCenterPadDp,
                                        hapticsEnabled = state.hapticsEnabled,
                                        onSelectVisualElementLayer = hostCallbacks.onSelectVisualElementLayer,
                                        onOpenPropsLayerDrawer = hostCallbacks.onOpenPropsLayerDrawer,
                                        onSelectDepthTextLayer = hostCallbacks.onSelectDepthTextLayer,
                                        onSelectDepthTextItem = hostCallbacks.onSelectDepthTextItem,
                                        onSelectClip = clipCallbacks.onSelectClip,
                                        onTogglePinTrack = { tid ->
                                            pinnedTrackIds = if (tid in pinnedTrackIds) pinnedTrackIds - tid else pinnedTrackIds + tid
                                        },
                                        onToggleTrackLock = hostCallbacks.onToggleTrackLock,
                                        onToggleTrackVisibility = hostCallbacks.onToggleTrackVisibility,
                                        onToggleTrackMute = hostCallbacks.onToggleTrackMute,
                                        onMoveTrackLayer = hostCallbacks.onMoveTrackLayer,
                                        allVisualElements = state.project.visualElements,
                                        onUpdateVisualElements = hostCallbacks.onUpdateVisualElements,
                                        onUpdateDepthTypography = hostCallbacks.onUpdateDepthTypography,
                                        onDisableDepthTypographyItems = hostCallbacks.onDisableDepthTypographyItems,
                                        hasActiveDrag = activeDrag != null
                                    )

                                    Box(
                                        modifier = Modifier
                                            .width(0.8.dp)
                                            .height(fullViewportTrackHeightDp)
                                            .background(Color.White.copy(alpha = 0.08f))
                                    )

                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clipToBounds()
                                    ) {
                                        StudioTimelineScrollableTracks(
                                            state = state,
                                            clipCallbacks = clipCallbacks,
                                            hostCallbacks = hostCallbacks,
                                            dynamicTracks = dynamicTracks,
                                            visualElementLanes = visualElementLanes,
                                            assetMap = assetMap,
                                            rulerSpec = rulerSpec,
                                            animatedTrackHeights = animatedTrackHeights,
                                            animatedRowHeightsPx = animatedRowHeightsPx,
                                            pinnedTrackIds = pinnedTrackIds,
                                            activeDrag = activeDrag,
                                            activeMagneticSnapUs = activeMagneticSnapUs,
                                            trackCanvasWidthDp = trackCanvasWidthDp,
                                            leadOffsetDp = halfViewportDp,
                                            trailOffsetDp = halfViewportDp,
                                            verticalCenterPadDp = verticalCenterPadDp,
                                            fullViewportTrackHeightDp = fullViewportTrackHeightDp,
                                            pxPerSecDp = pxPerSecDp,
                                            pxPerSecPx = pxPerSecPx,
                                            rowStepPx = rowStepPx,
                                            rowSpacingPx = rowSpacingPx,
                                            splitRecoilDp = (splitRecoilProgress.value * 4.5f).dp,
                                            precisionExpandFraction = precisionExpandFraction,
                                            isRulerZooming = isRulerZooming,
                                            isLockedFramePrecision = isLockedFramePrecision,
                                            gestureOwner = gestureOwner,
                                            timelineScrollState = timelineScrollState,
                                            isChildDragLockingScroll = isClipTrimming || isBeatPinDragging || isOverlayItemDragging,
                                            onPinchZoomRequested = { _, anchorUs ->
                                                lastFilmstripEmittedUs = Long.MIN_VALUE
                                                pendingPinchAnchorUs = anchorUs
                                            },
                                            onToggleLockedFramePrecision = toggleLockedFramePrecision,
                                            onProgrammaticScrollDelta = overlayActions.onResetProgrammaticScroll,
                                            onActiveMagneticSnapChange = { activeMagneticSnapUs = it },
                                            onActiveDragChange = { activeDrag = it },
                                            onClipTrimmingChange = { isClipTrimming = it },
                                            onOverlayDragActiveChanged = { isOverlayItemDragging = it }
                                        )
                                    }
                                }
                            }

                            val primaryVideoRowIndex = dynamicTracks.indexOfFirst { it.type == TrackType.VIDEO }
                            val primaryVideoTrackId = remember(state.project.tracks, dynamicTracks) {
                                dynamicTracks.firstOrNull { it.type == TrackType.VIDEO }?.id
                                    ?: state.project.tracks.firstOrNull { it.type == TrackType.VIDEO }?.id
                            }
                            if (primaryVideoTrackId != null && activeDrag == null) {
                                StudioTimelineFloatingQuickAddButton(
                                    primaryVideoTrackId = primaryVideoTrackId,
                                    primaryVideoRowIndex = primaryVideoRowIndex,
                                    animatedTrackHeights = animatedTrackHeights,
                                    verticalCenterPadDp = verticalCenterPadDp,
                                    extraOverlayLayersHeightDp = extraOverlayLayersHeightDp,
                                    viewportHeightDp = tracksViewportHeightDp,
                                    verticalScrollPxProvider = { verticalRowsScroll.value },
                                    hapticsEnabled = state.hapticsEnabled,
                                    onAddInlineMediaToTrack = hostCallbacks.onAddInlineMediaToTrack,
                                    modifier = Modifier.align(Alignment.TopEnd)
                                )
                            }
                        }
                    }

                    // Viewport-pinned Flags, Beat Pins, Playhead Seam, and Scrub Odometer spanning sticky ruler + tracks
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(start = TRACK_HEADER_WIDTH + 0.8.dp)
                            .clipToBounds()
                    ) {
                        if (state.project.markers.isNotEmpty()) {
                            StudioTimelineMarkerFlagsOverlay(
                                markers = state.project.markers,
                                metrics = overlayMetrics,
                                hapticsEnabled = state.hapticsEnabled,
                                onSeekToUs = hostCallbacks.onSeekToUs,
                                onEditMarker = { editingMarker = it },
                                modifier = Modifier.align(Alignment.TopStart)
                            )
                        }

                        val interactiveBeats = remember(state.project.tracks) {
                            collectProjectBeatMarkers(state.project)
                        }
                        if (interactiveBeats.isNotEmpty()) {
                            val viewportWidthPx = with(density) { viewportWidthDp.toPx() }
                            val beatSnapTargetsProvider = remember {
                                {
                                    collectTimelineSnapTargetsUs(
                                        project = latestProject,
                                        playheadUs = latestPlayheadUsProvider(),
                                        includePlayhead = true
                                    )
                                }
                            }
                            InteractiveTimelineBeatPinsOverlay(
                                beatEntries = interactiveBeats,
                                playheadUsProvider = latestPlayheadUsProvider,
                                beatSnapEnabled = state.beatSnapEnabled,
                                frameRate = frameRate,
                                snapEnabled = state.snapEnabled,
                                snapTargetsProvider = beatSnapTargetsProvider,
                                onMagneticSnapChanged = { activeMagneticSnapUs = it },
                                halfViewportPx = halfViewportPx,
                                viewportWidthPx = viewportWidthPx,
                                pxPerSecPx = pxPerSecPx,
                                scrollXPxProvider = { timelineScrollState.value },
                                hapticsEnabled = state.hapticsEnabled,
                                onSeekToUs = { targetUs ->
                                    hostCallbacks.onPauseForScrub()
                                    hostCallbacks.onSeekToUs(targetUs)
                                },
                                onMoveBeatMarker = { trackId, clipId, beatIdx, nextOffsetUs ->
                                    hostCallbacks.onMoveBeatMarker?.invoke(trackId, clipId, beatIdx, nextOffsetUs)
                                },
                                onPinDragActiveChanged = { isBeatPinDragging = it },
                                modifier = Modifier.align(Alignment.TopCenter)
                            )
                        }

                        StudioTimelinePlayheadOverlay(
                            state = state,
                            callbacks = hostCallbacks,
                            metrics = overlayMetrics,
                            actions = overlayActions,
                            modifier = Modifier.align(Alignment.TopCenter)
                        )

                        if (isPlayheadScrubbing || (isFramePrecisionExpanded && isFilmstripScrolling)) {
                            StudioTimelineScrubOdometerBadge(
                                displayedPlayheadUsProvider = displayedPlayheadUsProvider,
                                frameRate = frameRate,
                                isFramePrecisionExpanded = isFramePrecisionExpanded,
                                modifier = Modifier.align(Alignment.TopCenter)
                            )
                        }
                    }
                }
            }
        }

        activeDrag?.let { drag ->
            StudioTimelineDragFeedbackPill(
                drag = drag,
                dynamicTracks = dynamicTracks,
                modifier = Modifier.align(Alignment.TopCenter)
            )
        }

        editingMarker?.let { marker ->
            StudioMarkerEditDialog(
                marker = marker,
                hapticsEnabled = state.hapticsEnabled,
                onSave = { label, colorHex, type ->
                    hostCallbacks.onUpdateMarker?.invoke(marker.id, label, colorHex, type)
                    editingMarker = null
                },
                onDelete = {
                    hostCallbacks.onDeleteMarker?.invoke(marker.id)
                    editingMarker = null
                },
                onDismiss = { editingMarker = null }
            )
        }
    }
}

@Composable
private fun StudioTimelineHeaderBars(
    state: StudioTimelineCoreState,
    clipCallbacks: StudioTimelineClipCallbacks,
    hostCallbacks: StudioTimelineHostCallbacks,
    selectedTrack: EditorTrack?,
    selectedClip: EditorClip?,
    isFramePrecisionExpanded: Boolean,
    isLockedFramePrecision: Boolean,
    toggleLockedFramePrecision: () -> Unit,
    onEditMarker: (TimelineMarker) -> Unit
) {
    if (state.compoundBreadcrumbLabels.isNotEmpty()) {
        StudioCompoundBreadcrumbBar(
            breadcrumbLabels = state.compoundBreadcrumbLabels,
            hapticsEnabled = state.hapticsEnabled,
            onJumpToLevel = { levelIdx -> clipCallbacks.onJumpToCompoundBreadcrumb?.invoke(levelIdx) },
            onUngroupCurrent = {
                clipCallbacks.onUngroupActiveCompound?.invoke() ?: clipCallbacks.onExitCompoundScope?.invoke()
            },
            onDone = { clipCallbacks.onExitCompoundScope?.invoke() }
        )
    }

    val projectBeatEntries = remember(state.project.tracks) {
        collectProjectBeatMarkers(state.project)
    }
    var internalStoryboardMode by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val effectiveStoryboardMode = if (hostCallbacks.onToggleStoryboardMode != null) state.isStoryboardMode else internalStoryboardMode
    val toggleStoryboard: () -> Unit = {
        if (hostCallbacks.onToggleStoryboardMode != null) hostCallbacks.onToggleStoryboardMode.invoke()
        else internalStoryboardMode = !internalStoryboardMode
    }

    val latestPlayheadUsProvider by rememberUpdatedState(state.playheadUsProvider)
    val prevBeatEntry by remember(projectBeatEntries) {
        derivedStateOf {
            val nowUs = latestPlayheadUsProvider()
            projectBeatEntries.lastOrNull { it.globalTimeUs < nowUs - 30_000L }
        }
    }
    val nextBeatEntry by remember(projectBeatEntries) {
        derivedStateOf {
            val nowUs = latestPlayheadUsProvider()
            projectBeatEntries.firstOrNull { it.globalTimeUs > nowUs + 30_000L }
        }
    }

    StudioSlimTimelineControlStrip(
        selectedClip = selectedClip,
        selectedTrackId = state.selectedTrackId,
        isSelectedTrackLocked = selectedTrack?.locked == true,
        markerCount = state.project.markers.size,
        trimMode = state.trimMode,
        isFramePrecisionExpanded = isFramePrecisionExpanded,
        isLockedFramePrecision = isLockedFramePrecision,
        snapEnabled = state.snapEnabled,
        rippleEnabled = state.rippleEnabled,
        isAudioEnvelopeEditMode = state.isAudioEnvelopeEditMode,
        isCompoundMultiSelectMode = state.isCompoundMultiSelectMode,
        selectedMultiCount = state.selectedMultiClipIds.size,
        hapticsEnabled = state.hapticsEnabled,
        onTrimModeChange = hostCallbacks.onTrimModeChange,
        onToggleLockedFramePrecision = toggleLockedFramePrecision,
        onToggleSnap = hostCallbacks.onToggleSnap,
        onToggleRipple = hostCallbacks.onToggleRipple,
        onToggleAudioEnvelopeEditMode = hostCallbacks.onToggleAudioEnvelopeEditMode,
        onAddMarkerAtPlayhead = if (state.compoundBreadcrumbLabels.isEmpty()) {
            hostCallbacks.onAddMarkerAtUs?.let { addFn -> { addFn(latestPlayheadUsProvider()) } }
        } else null,
        onToggleCompoundMultiSelectMode = clipCallbacks.onToggleCompoundMultiSelectMode,
        onCreateCompoundFromMultiSelect = clipCallbacks.onCreateCompoundFromMultiSelect,
        onEnterSelectedCompound = if (state.selectedTrackId != null && selectedClip != null && selectedClip.compoundSpecId != null) {
            { clipCallbacks.onEnterCompoundClip?.invoke(state.selectedTrackId, selectedClip.id) }
        } else null,
        onUngroupSelectedCompound = if (state.selectedTrackId != null && selectedClip != null && selectedClip.compoundSpecId != null) {
            { clipCallbacks.onUngroupCompoundClip?.invoke(state.selectedTrackId, selectedClip.id) }
        } else null,
        onClearSelection = clipCallbacks.onClearSelection,
        onDuplicateSelectedClip = clipCallbacks.onDuplicateSelectedClip,
        onReplaceSelectedClip = clipCallbacks.onReplaceSelectedClip,
        onShiftClipLayerOrder = clipCallbacks.onShiftClipLayerOrder,
        onToggleSelectedTrackLock = state.selectedTrackId?.let { tid -> { hostCallbacks.onToggleTrackLock(tid) } },
        onDeleteSelectedClip = clipCallbacks.onDeleteSelectedClip,
        showModesButton = state.showInlineModesButton,
        isStoryboardMode = effectiveStoryboardMode,
        onToggleStoryboardMode = toggleStoryboard,
        beatSnapEnabled = state.beatSnapEnabled,
        beatMarkerCount = projectBeatEntries.size,
        onToggleBeatSnap = hostCallbacks.onToggleBeatSnap,
        onToggleBeatMarkerAtPlayhead = hostCallbacks.onToggleBeatMarkerAtPlayhead?.let { fn -> { fn(latestPlayheadUsProvider()) } },
        onJumpToPrevBeat = prevBeatEntry?.let { prev ->
            {
                hostCallbacks.onPauseForScrub()
                hostCallbacks.onSeekToUs(prev.globalTimeUs)
            }
        },
        onJumpToNextBeat = nextBeatEntry?.let { next ->
            {
                hostCallbacks.onPauseForScrub()
                hostCallbacks.onSeekToUs(next.globalTimeUs)
            }
        },
        markers = state.project.markers,
        onSeekToMarker = { marker ->
            hostCallbacks.onPauseForScrub()
            hostCallbacks.onSeekToUs(marker.timeUs)
        },
        onEditMarker = onEditMarker
    )

    if (effectiveStoryboardMode) {
        StudioStoryboardReorderBar(
            project = state.project,
            selectedTrackId = state.selectedTrackId,
            selectedClipId = state.selectedClipId,
            thumbnailsByAssetId = state.thumbnailsByAssetId,
            hapticsEnabled = state.hapticsEnabled,
            onSelectAndSeekClip = { trackId, clipId, startUs ->
                hostCallbacks.onPauseForScrub()
                clipCallbacks.onSelectClip(trackId, clipId, startUs)
                hostCallbacks.onSeekToUs(startUs)
            },
            onReorderClipInTrack = clipCallbacks.onReorderClipInTrack,
            onExitStoryboard = {
                if (effectiveStoryboardMode) toggleStoryboard()
            }
        )
    }
}

@Composable
private fun rememberAnimatedTrackHeights(
    dynamicTracks: List<EditorTrack>,
    selectedTrackId: String?,
    pinnedTrackIds: Set<String>,
    hoveredRowIndex: Int?
): List<Dp> {
    val animatables = remember { mutableMapOf<String, Animatable<Dp, AnimationVector1D>>() }
    val targets = dynamicTracks.mapIndexed { rowIdx, track ->
        val shouldExpand = track.id == selectedTrackId ||
            track.id in pinnedTrackIds ||
            hoveredRowIndex == rowIdx
        track.id to if (shouldExpand) EXPANDED_TRACK_HEIGHT else COMPACT_TRACK_HEIGHT
    }
    targets.forEach { (id, target) ->
        if (id !in animatables) {
            animatables[id] = Animatable(target, Dp.VectorConverter)
        }
    }
    LaunchedEffect(targets) {
        val activeIds = targets.mapTo(mutableSetOf()) { it.first }
        animatables.keys.retainAll(activeIds)
        val spec = spring<Dp>(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        )
        targets.forEach { (id, target) ->
            val anim = animatables[id] ?: return@forEach
            if (anim.targetValue != target) {
                launch { anim.animateTo(target, spec) }
            }
        }
    }
    return targets.map { (id, target) -> animatables[id]?.value ?: target }
}

