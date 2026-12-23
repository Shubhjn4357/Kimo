package com.kimo.features.studio
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.AudioIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.core.ui.icons.MediaIcons

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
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

private val TIMELINE_QUICK_PROPERTIES = listOf(
    KeyframeProperty.OPACITY to "Opacity",
    KeyframeProperty.SCALE to "Scale",
    KeyframeProperty.ROTATION to "Rotate",
    KeyframeProperty.TRANSLATE_X to "Pos X",
    KeyframeProperty.TRANSLATE_Y to "Pos Y"
)

private val COMPACT_TRACK_HEIGHT = 44.dp
private val EXPANDED_TRACK_HEIGHT = 56.dp
private val TRACK_ROW_SPACING = 3.dp
private val TRACK_HEADER_WIDTH = 44.dp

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
private fun trackAccentColor(type: TrackType): Color = when (type) {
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

private data class ActiveClipDragState(
    val sourceTrackId: String,
    val sourceRowIndex: Int,
    val clipId: String,
    val clipLabel: String,
    val previewModel: Any?,
    val targetRowIndex: Int, // -1 = new layer above, -2 = new lane below, >= 0 = existing track row
    val previewStartUs: Long,
    val willAutoStackOverlap: Boolean = false
)

private enum class TimelineGestureOwner {
    NONE,
    POSITION_BAR,
    RULER_DRAG
}

@Composable
fun StudioTimelineSection(
    project: EditorProject,
    playheadUs: Long,
    totalDurationUs: Long,
    selectedTrackId: String?,
    selectedClipId: String?,
    timelineZoom: Float,
    thumbnailsByAssetId: Map<String, List<String>>,
    hapticsEnabled: Boolean,
    onZoomChange: (Float) -> Unit,
    onSeekToUs: (Long) -> Unit,
    onSelectClip: (trackId: String, clipId: String, seekStartUs: Long?) -> Unit,
    onMoveClipAcrossTracks: (
        sourceTrackId: String,
        clipId: String,
        targetTrackId: String,
        newStartUs: Long,
        createNewStackAbove: Boolean
    ) -> Boolean,
    onReorderClipInTrack: (trackId: String, fromIndex: Int, toIndex: Int) -> Unit,
    onTrimClipStart: (trackId: String, clipId: String, deltaUs: Long) -> Unit,
    onTrimClipEnd: (trackId: String, clipId: String, deltaUs: Long) -> Unit,
    onAddKeyframeAtPlayhead: (KeyframeProperty, Float, EasingSpec) -> Unit,
    onRemoveKeyframesNearPlayhead: () -> Unit,
    onToggleKeyframeAtPlayhead: () -> Unit = {},
    onToggleTrackVisibility: (String) -> Unit,
    onToggleTrackMute: (String) -> Unit,
    onToggleTrackLock: (String) -> Unit,
    onAddInlineMediaToTrack: (trackId: String) -> Unit,
    onStackMediaOnNewLayer: () -> Unit,
    onAddTextClick: () -> Unit,
    onOpenAudioDrawer: () -> Unit,
    isPlaying: Boolean = false,
    waveformsByKey: Map<String, List<Float>> = emptyMap(),
    coverPreviewModel: Any? = null,
    onOpenCoverOptions: () -> Unit = {},
    onOpenTransitionForClip: ((trackId: String, clipId: String) -> Unit)? = null,
    onClearSelection: () -> Unit = {},
    selectionActionBar: (@Composable () -> Unit)? = null,
    splitPulseNonce: Int = 0,
    splitCutUs: Long = -1L,
    onPauseForScrub: () -> Unit = {},
    onScrubStart: () -> Unit = { onPauseForScrub() },
    onScrubToUs: (Long) -> Unit = onSeekToUs,
    onScrubEnd: (Long) -> Unit = { finalUs ->
        onPauseForScrub()
        onSeekToUs(finalUs)
    },
    onClipDragActiveChanged: (Boolean) -> Unit = {},
    playheadUsProvider: () -> Long = { playheadUs },
    snapEnabled: Boolean = true,
    onToggleSnap: ((Boolean) -> Unit)? = null,
    rippleEnabled: Boolean = false,
    onToggleRipple: ((Boolean) -> Unit)? = null,
    isAudioEnvelopeEditMode: Boolean = false,
    reversingProgressByClipId: Map<String, Float> = emptyMap(),
    onToggleAudioEnvelopeEditMode: ((Boolean) -> Unit)? = null,
    onAddMarkerAtUs: ((Long) -> Unit)? = null,
    onUpdateMarker: ((markerId: String, label: String, colorHex: Long, type: TimelineMarkerType) -> Unit)? = null,
    onDeleteMarker: ((markerId: String) -> Unit)? = null,
    onUpsertVolumeEnvelopePoint: ((trackId: String, clipId: String, pointId: String?, timeOffsetUs: Long, gainLinear: Float, recordUndo: Boolean) -> Unit)? = null,
    onDeleteVolumeEnvelopePoint: ((trackId: String, clipId: String, pointId: String) -> Unit)? = null,
    trimMode: TimelineTrimMode = TimelineTrimMode.NORMAL,
    onTrimModeChange: ((TimelineTrimMode) -> Unit)? = null,
    isCompoundMultiSelectMode: Boolean = false,
    selectedMultiClipIds: Set<String> = emptySet(),
    onToggleCompoundMultiSelectMode: ((Boolean) -> Unit)? = null,
    onToggleMultiSelectClipId: ((String) -> Unit)? = null,
    onCreateCompoundFromMultiSelect: (() -> Unit)? = null,
    onEnterCompoundClip: ((trackId: String, clipId: String) -> Unit)? = null,
    onUngroupCompoundClip: ((trackId: String, clipId: String) -> Unit)? = null,
    compoundBreadcrumbLabels: List<Pair<String, String>> = emptyList(),
    onJumpToCompoundBreadcrumb: ((Int) -> Unit)? = null,
    onExitCompoundScope: (() -> Unit)? = null,
    onUngroupActiveCompound: (() -> Unit)? = null,
    onSlipDragPreview: ((trackId: String, clipId: String, deltaUs: Long) -> Unit)? = null,
    onSlipDragCommit: ((trackId: String, clipId: String, deltaUs: Long) -> Unit)? = null,
    onSlipDragCancel: (() -> Unit)? = null,
    onSlideDragPreview: ((trackId: String, clipId: String, deltaUs: Long) -> Unit)? = null,
    onSlideDragCommit: ((trackId: String, clipId: String, deltaUs: Long) -> Unit)? = null,
    onSlideDragCancel: (() -> Unit)? = null,
    onDuplicateSelectedClip: (() -> Unit)? = null,
    onReplaceSelectedClip: (() -> Unit)? = null,
    onShiftClipLayerOrder: ((Boolean) -> Unit)? = null,
    onDeleteSelectedClip: (() -> Unit)? = null,
    beatSnapEnabled: Boolean = true,
    onToggleBeatSnap: ((Boolean) -> Unit)? = null,
    onToggleBeatMarkerAtPlayhead: ((Long) -> Unit)? = null,
    onMoveBeatMarker: ((String, String, Int, Long) -> Unit)? = null,
    simpleStudioMode: Boolean = false,
    isStoryboardMode: Boolean = false,
    onToggleStoryboardMode: (() -> Unit)? = null,
    externalLockedFramePrecision: Boolean? = null,
    onToggleExternalLockedFramePrecision: (() -> Unit)? = null,
    showInlineModesButton: Boolean = false,
    isDepthTextSelected: Boolean = false,
    selectedVisualElementId: String? = null,
    onSelectDepthTextLayer: (() -> Unit)? = null,
    onUpdateDepthTypography: ((com.kimo.core.model.DepthTypographySpec) -> Unit)? = null,
    onSelectVisualElementLayer: ((com.kimo.core.visualelements.VisualElement) -> Unit)? = null,
    onOpenPropsLayerDrawer: (() -> Unit)? = null,
    onUpdateVisualElements: ((List<com.kimo.core.visualelements.VisualElement>, String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()
    var editingMarker by remember { mutableStateOf<TimelineMarker?>(null) }
    val latestOnAddMarkerAtUs by rememberUpdatedState(onAddMarkerAtUs)
    val snapFlashAlpha = remember { Animatable(0f) }
    val splitFlashAlpha = remember { Animatable(0f) }
    val splitRecoilProgress = remember { Animatable(0f) }

    LaunchedEffect(splitPulseNonce) {
        if (splitPulseNonce > 0) {
            coroutineScope.launch {
                splitFlashAlpha.snapTo(1f)
                splitFlashAlpha.animateTo(0f, animationSpec = tween(durationMillis = 320))
            }
            splitRecoilProgress.snapTo(1f)
            splitRecoilProgress.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = 0.52f,
                    stiffness = Spring.StiffnessMedium
                )
            )
        }
    }
    val frameRate = (project.frameRateNumerator / project.frameRateDenominator.coerceAtLeast(1)).coerceIn(24, 60)
    val frameDurationUs = remember(frameRate) { frameDurationUsForFps(frameRate) }
    var isHoldPrecisionExpanded by remember { mutableStateOf(false) }
    var internalLockedFramePrecision by remember { mutableStateOf(false) }
    val isLockedFramePrecision = externalLockedFramePrecision ?: internalLockedFramePrecision
    val toggleLockedFramePrecision: () -> Unit = {
        if (onToggleExternalLockedFramePrecision != null) {
            onToggleExternalLockedFramePrecision()
        } else {
            internalLockedFramePrecision = !internalLockedFramePrecision
        }
    }
    val isFramePrecisionExpanded = isHoldPrecisionExpanded || isLockedFramePrecision
    val precisionExpandFraction by animateFloatAsState(
        targetValue = if (isFramePrecisionExpanded) 1f else 0f,
        animationSpec = spring(
            dampingRatio = 0.82f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "timeline_frame_precision_expand"
    )
    val basePxPerSecDp = (48f * timelineZoom).dp
    val expandedPxPerSecDp = computePrecisionExpandedPxPerSecDp(frameRate).dp
    val pxPerSecDp = lerp(basePxPerSecDp, expandedPxPerSecDp, precisionExpandFraction)
    val pxPerSecPx = with(density) { pxPerSecDp.toPx() }
    val rowStepPx = with(density) { (COMPACT_TRACK_HEIGHT + TRACK_ROW_SPACING).toPx() }
    val timelineScrollState = rememberScrollState()
    val verticalRowsScroll = rememberScrollState()
    val latestZoom by rememberUpdatedState(timelineZoom)
    val latestOnZoomChange by rememberUpdatedState(onZoomChange)
    val latestPlayheadUs by rememberUpdatedState(playheadUs)
    val latestPlayheadUsProvider by rememberUpdatedState(playheadUsProvider)
    val latestTotalDurationUs by rememberUpdatedState(totalDurationUs)
    val latestPxPerSecPx by rememberUpdatedState(pxPerSecPx)
    val latestOnSeekToUs by rememberUpdatedState(onSeekToUs)
    val latestIsPlaying by rememberUpdatedState(isPlaying)
    val latestIsLockedFramePrecision by rememberUpdatedState(isLockedFramePrecision)
    val latestIsHoldPrecisionExpanded by rememberUpdatedState(isHoldPrecisionExpanded)

    var activeDrag by remember { mutableStateOf<ActiveClipDragState?>(null) }
    var activeMagneticSnapUs by remember { mutableStateOf<Long?>(null) }
    var pinnedTrackIds by remember(project.id) { mutableStateOf<Set<String>>(emptySet()) }
    val latestProject by rememberUpdatedState(project)
    val latestSnapEnabled by rememberUpdatedState(snapEnabled)
    var isRulerZooming by remember { mutableStateOf(false) }
    var gestureOwner by remember { mutableStateOf(TimelineGestureOwner.NONE) }
    var isPlayheadScrubbing by remember { mutableStateOf(false) }
    var scrubbingPlayheadUs by remember { mutableLongStateOf(playheadUs) }
    var programmaticScrollDepth by remember { mutableIntStateOf(0) }
    var lastFilmstripEmittedUs by remember { mutableLongStateOf(Long.MIN_VALUE) }

    val assetMap = remember(project.assets) { project.assets.associateBy { it.id } }

    // Dynamic layer-by-layer rows: ONLY populated tracks ordered top-to-bottom via unified TimelineEngine hierarchy
    val dynamicTracks = remember(project.tracks) {
        val populated = project.tracks.filter { it.clips.isNotEmpty() }
        val sorted = TimelineEngine.sortTracksForTimelineHierarchy(populated)
        if (sorted.isNotEmpty()) {
            sorted
        } else {
            listOfNotNull(project.tracks.firstOrNull { it.type == TrackType.VIDEO } ?: project.tracks.firstOrNull())
        }
    }
    val showDepthTextLayer = project.depthTypography.enabled
    val visualElementLanes = remember(project.visualElements) {
        packVisualElementLanes(project.visualElements)
    }
    val extraOverlayLayerCount = (if (showDepthTextLayer) 1 else 0) + visualElementLanes.size
    val extraOverlayLayersHeightDp = if (extraOverlayLayerCount > 0) {
        (OVERLAY_LAYER_TRACK_HEIGHT + TRACK_ROW_SPACING) * extraOverlayLayerCount
    } else {
        0.dp
    }

    val rulerSpec = remember(totalDurationUs, timelineZoom) {
        computeDynamicTimelineRulerSpec(totalDurationUs = totalDurationUs, timelineZoom = timelineZoom)
    }
    val totalSec = rulerSpec.canvasDurationSec

    val selectedTrack = remember(project.tracks, selectedTrackId) {
        project.tracks.firstOrNull { it.id == selectedTrackId }
    }
    val selectedClip = remember(selectedTrack, selectedClipId) {
        selectedTrack?.clips?.firstOrNull { it.id == selectedClipId }
    }
    val visibleKeyframeTimestampsUs = remember(project.tracks, selectedClip) {
        val sourceClips = if (selectedClip != null) {
            listOf(selectedClip)
        } else {
            project.tracks.flatMap { it.clips }
        }
        sourceClips
            .flatMap { clip ->
                MotionCurveEvaluator.distinctKeyframeTimesUs(clip).map { offsetUs ->
                    clip.timelineStartUs + offsetUs
                }
            }
            .distinct()
            .sorted()
    }
    val latestKeyframeTimestampsUs by rememberUpdatedState(visibleKeyframeTimestampsUs)
    var quickKfProperty by remember(selectedClipId) { mutableStateOf(TIMELINE_QUICK_PROPERTIES.first()) }
    var showKeyframeStrip by remember(project.id) { mutableStateOf(false) }

    val latestOnPauseForScrub by rememberUpdatedState(onPauseForScrub)
    val latestOnScrubStart by rememberUpdatedState(onScrubStart)
    val latestOnScrubToUs by rememberUpdatedState(onScrubToUs)
    val latestOnScrubEnd by rememberUpdatedState(onScrubEnd)
    val latestOnClipDragActiveChanged by rememberUpdatedState(onClipDragActiveChanged)
    var isFilmstripScrolling by remember { mutableStateOf(false) }
    var isClipTrimming by remember { mutableStateOf(false) }

    LaunchedEffect(activeDrag != null) {
        latestOnClipDragActiveChanged(activeDrag != null)
    }

    // Safety guard: guarantee ExoPlayer Scrubbing Mode always exits cleanly if timeline disposes mid-drag
    DisposableEffect(Unit) {
        onDispose {
            if (isFilmstripScrolling || isPlayheadScrubbing || isClipTrimming || isHoldPrecisionExpanded) {
                latestOnScrubEnd(latestPlayheadUs)
            }
        }
    }

    // Keep the sliding filmstrip symmetrically locked to the centered white playhead during playback,
    // external seeks, long-press precision stepping, AND smooth open/close spread spring transitions.
    // Strictly never fights active user filmstrip scrolling/flinging or echoes rounding snap-backs on finger lift.
    val anchorPlayheadUs = if (isPlayheadScrubbing || isHoldPrecisionExpanded) scrubbingPlayheadUs else playheadUs
    val isExpandingOrCollapsing = precisionExpandFraction > 0.001f && precisionExpandFraction < 0.999f
    LaunchedEffect(pxPerSecPx) {
        // Zooming or precision-expanding changes pixel scale, so allow re-centering around current playhead.
        lastFilmstripEmittedUs = Long.MIN_VALUE
    }
    LaunchedEffect(
        anchorPlayheadUs,
        pxPerSecPx,
        isPlaying,
        isPlayheadScrubbing,
        isHoldPrecisionExpanded,
        isExpandingOrCollapsing,
        isFilmstripScrolling,
        isClipTrimming,
        activeDrag
    ) {
        val shouldLockToPlayhead = shouldProgrammaticallyLockTimelineScroll(
            hasActiveClipDrag = activeDrag != null,
            isClipTrimming = isClipTrimming,
            isFilmstripScrolling = isFilmstripScrolling,
            isScrollInProgress = timelineScrollState.isScrollInProgress,
            isPlaying = isPlaying,
            isPlayheadScrubbing = isPlayheadScrubbing,
            isHoldPrecisionExpanded = isHoldPrecisionExpanded,
            isFramePrecisionExpanded = isFramePrecisionExpanded,
            isExpandingOrCollapsing = isExpandingOrCollapsing,
            anchorPlayheadUs = anchorPlayheadUs,
            lastFilmstripEmittedUs = lastFilmstripEmittedUs
        )
        if (shouldLockToPlayhead) {
            if (lastFilmstripEmittedUs != Long.MIN_VALUE && anchorPlayheadUs != lastFilmstripEmittedUs) {
                lastFilmstripEmittedUs = Long.MIN_VALUE
            }
            val maxScroll = timelineScrollState.maxValue.coerceAtLeast(0)
            val targetScroll = playheadUsToScrollPx(anchorPlayheadUs, pxPerSecPx).coerceIn(0, maxScroll)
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

    // Live frame-paced scrubbing: activates Media3 Scrubbing Mode on scroll start,
    // streams frames smoothly as user drags/flings the filmstrip, and settles cleanly with zero snap-back jump.
    LaunchedEffect(timelineScrollState, frameRate) {
        var wasUserScrolling = false
        var lastSteppedFrameUs = Long.MIN_VALUE
        var lastFilmstripMagnetUs = Long.MIN_VALUE
        snapshotFlow { timelineScrollState.value to timelineScrollState.isScrollInProgress }
            .collect { (scrollPx, inProgress) ->
                val isProgrammaticNow = programmaticScrollDepth > 0
                if (inProgress && !isProgrammaticNow && !isPlayheadScrubbing && !latestIsHoldPrecisionExpanded && activeDrag == null) {
                    if (!wasUserScrolling) {
                        wasUserScrolling = true
                        isFilmstripScrolling = true
                        lastSteppedFrameUs = Long.MIN_VALUE
                        lastFilmstripMagnetUs = Long.MIN_VALUE
                        latestOnScrubStart()
                    }
                    val rawTargetUs = scrollPxToPlayheadUs(scrollPx, latestPxPerSecPx, latestTotalDurationUs)
                    if (latestIsLockedFramePrecision) {
                        val snappedUs = snapUsToFrame(rawTargetUs, frameRate, latestTotalDurationUs)
                        if (snappedUs != lastSteppedFrameUs) {
                            lastSteppedFrameUs = snappedUs
                            lastFilmstripEmittedUs = snappedUs
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            latestOnScrubToUs(snappedUs)
                        }
                    } else {
                        if (latestSnapEnabled) {
                            val targets = collectTimelineSnapTargetsUs(
                                project = latestProject,
                                playheadUs = rawTargetUs,
                                includePlayhead = false
                            )
                            val thr = computeMagneticSnapThresholdUs(latestPxPerSecPx, density.density, magnetDp = 8f)
                            val snap = snapEdgeMagneticallyUs(rawTargetUs, targets, thr)
                            if (snap.didSnap && snap.snapLineUs != lastFilmstripMagnetUs) {
                                lastFilmstripMagnetUs = snap.snapLineUs ?: Long.MIN_VALUE
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                coroutineScope.launch {
                                    snapFlashAlpha.snapTo(1f)
                                    snapFlashAlpha.animateTo(0f, animationSpec = tween(durationMillis = 200))
                                }
                            } else if (!snap.didSnap) {
                                lastFilmstripMagnetUs = Long.MIN_VALUE
                            }
                        }
                        lastFilmstripEmittedUs = rawTargetUs
                        latestOnScrubToUs(rawTargetUs)
                    }
                } else if (!inProgress && wasUserScrolling) {
                    wasUserScrolling = false
                    lastSteppedFrameUs = Long.MIN_VALUE
                    lastFilmstripMagnetUs = Long.MIN_VALUE
                    if (!isProgrammaticNow && !isPlayheadScrubbing && !latestIsHoldPrecisionExpanded && activeDrag == null) {
                        val rawFinalUs = scrollPxToPlayheadUs(scrollPx, latestPxPerSecPx, latestTotalDurationUs)
                        val finalUs = if (latestIsLockedFramePrecision) {
                            snapUsToFrame(rawFinalUs, frameRate, latestTotalDurationUs)
                        } else {
                            rawFinalUs
                        }
                        lastFilmstripEmittedUs = finalUs
                        latestOnScrubEnd(finalUs)
                    }
                    isFilmstripScrolling = false
                }
            }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clipToBounds()
            .background(Color(0xFF0A0B0E))
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (compoundBreadcrumbLabels.isNotEmpty() && activeDrag == null) {
                StudioCompoundBreadcrumbBar(
                    breadcrumbLabels = compoundBreadcrumbLabels,
                    hapticsEnabled = hapticsEnabled,
                    onJumpToLevel = { levelIdx -> onJumpToCompoundBreadcrumb?.invoke(levelIdx) },
                    onUngroupCurrent = {
                        onUngroupActiveCompound?.invoke() ?: onExitCompoundScope?.invoke()
                    },
                    onDone = { onExitCompoundScope?.invoke() }
                )
            }
            if (activeDrag == null) {
                val projectBeatEntries = remember(project.tracks) {
                    collectProjectBeatMarkers(project)
                }
                var internalStoryboardMode by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
                val effectiveStoryboardMode = if (onToggleStoryboardMode != null) isStoryboardMode else internalStoryboardMode
                val toggleStoryboard: () -> Unit = {
                    if (onToggleStoryboardMode != null) onToggleStoryboardMode()
                    else internalStoryboardMode = !internalStoryboardMode
                }

                StudioSlimTimelineControlStrip(
                    selectedClip = selectedClip,
                    selectedTrackId = selectedTrackId,
                    isSelectedTrackLocked = selectedTrack?.locked == true,
                    markerCount = project.markers.size,
                    trimMode = trimMode,
                    isFramePrecisionExpanded = isFramePrecisionExpanded,
                    isLockedFramePrecision = isLockedFramePrecision,
                    snapEnabled = snapEnabled,
                    rippleEnabled = rippleEnabled,
                    isAudioEnvelopeEditMode = isAudioEnvelopeEditMode,
                    isCompoundMultiSelectMode = isCompoundMultiSelectMode,
                    selectedMultiCount = selectedMultiClipIds.size,
                    hapticsEnabled = hapticsEnabled,
                    onTrimModeChange = onTrimModeChange,
                    onToggleLockedFramePrecision = toggleLockedFramePrecision,
                    onToggleSnap = onToggleSnap,
                    onToggleRipple = onToggleRipple,
                    onToggleAudioEnvelopeEditMode = onToggleAudioEnvelopeEditMode,
                    onAddMarkerAtPlayhead = onAddMarkerAtUs?.let { addFn ->
                        { addFn(playheadUs) }
                    },
                    onToggleCompoundMultiSelectMode = onToggleCompoundMultiSelectMode,
                    onCreateCompoundFromMultiSelect = onCreateCompoundFromMultiSelect,
                    onEnterSelectedCompound = if (selectedTrackId != null && selectedClip != null && selectedClip.compoundSpecId != null) {
                        { onEnterCompoundClip?.invoke(selectedTrackId, selectedClip.id) }
                    } else null,
                    onUngroupSelectedCompound = if (selectedTrackId != null && selectedClip != null && selectedClip.compoundSpecId != null) {
                        { onUngroupCompoundClip?.invoke(selectedTrackId, selectedClip.id) }
                    } else null,
                    onClearSelection = onClearSelection,
                    onDuplicateSelectedClip = onDuplicateSelectedClip,
                    onReplaceSelectedClip = onReplaceSelectedClip,
                    onShiftClipLayerOrder = onShiftClipLayerOrder,
                    onToggleSelectedTrackLock = selectedTrackId?.let { tid ->
                        { onToggleTrackLock(tid) }
                    },
                    onDeleteSelectedClip = onDeleteSelectedClip,
                    showModesButton = showInlineModesButton,
                    isStoryboardMode = effectiveStoryboardMode,
                    onToggleStoryboardMode = toggleStoryboard,
                    beatSnapEnabled = beatSnapEnabled,
                    beatMarkerCount = projectBeatEntries.size,
                    onToggleBeatSnap = onToggleBeatSnap,
                    onToggleBeatMarkerAtPlayhead = onToggleBeatMarkerAtPlayhead?.let { fn ->
                        { fn(playheadUs) }
                    },
                    onJumpToPrevBeat = projectBeatEntries.lastOrNull { it.globalTimeUs < playheadUs - 30_000L }?.let { prev ->
                        {
                            onPauseForScrub()
                            onSeekToUs(prev.globalTimeUs)
                        }
                    },
                    onJumpToNextBeat = projectBeatEntries.firstOrNull { it.globalTimeUs > playheadUs + 30_000L }?.let { next ->
                        {
                            onPauseForScrub()
                            onSeekToUs(next.globalTimeUs)
                        }
                    }
                )

                if (effectiveStoryboardMode) {
                    StudioStoryboardReorderBar(
                        project = project,
                        selectedTrackId = selectedTrackId,
                        selectedClipId = selectedClipId,
                        thumbnailsByAssetId = thumbnailsByAssetId,
                        hapticsEnabled = hapticsEnabled,
                        onSelectAndSeekClip = { trackId, clipId, startUs ->
                            onPauseForScrub()
                            onSelectClip(trackId, clipId, startUs)
                            onSeekToUs(startUs)
                        },
                        onReorderClipInTrack = onReorderClipInTrack,
                        onExitStoryboard = {
                            if (effectiveStoryboardMode) toggleStoryboard()
                        }
                    )
                }
            }

            if (selectionActionBar != null && activeDrag == null) {
                selectionActionBar()
            }

            // Full-bleed Multi-Track Grid (Vertically & Horizontally Centered like Instagram Edits Ref 2)
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = true)
                    .clipToBounds()
                    .background(Color(0xFF0E1014))
            ) {
                val viewportHeightDp = maxHeight.coerceAtLeast(156.dp)
                // Smooth per-track animated heights: ONLY active (selected) track expands unless pinned
                val animatedTrackHeights: List<Dp> = dynamicTracks.mapIndexed { rowIdx, track ->
                    key(track.id) {
                        val shouldExpand = track.id == selectedTrackId ||
                            track.id in pinnedTrackIds ||
                            activeDrag?.targetRowIndex == rowIdx
                        val targetHeight = if (shouldExpand) EXPANDED_TRACK_HEIGHT else COMPACT_TRACK_HEIGHT
                        animateDpAsState(
                            targetValue = targetHeight,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMediumLow
                            ),
                            label = "track_height_${track.id}"
                        ).value
                    }
                }
                val rowSpacingPx = with(density) { TRACK_ROW_SPACING.toPx() }
                val animatedRowHeightsPx: List<Float> = with(density) {
                    animatedTrackHeights.map { it.toPx() }
                }
                val rowsSumDp = animatedTrackHeights.fold(0.dp) { acc, h -> acc + h } +
                    extraOverlayLayersHeightDp +
                    (TRACK_ROW_SPACING * (dynamicTracks.size - 1).coerceAtLeast(0)) + 20.dp +
                    if (activeDrag != null) 68.dp else 0.dp
                val verticalCenterPadDp = computeVerticalCenterPadDp(
                    viewportHeightDp = viewportHeightDp.value,
                    contentHeightDp = rowsSumDp.value
                ).dp
                val fullViewportTrackHeightDp = maxOf(rowsSumDp + verticalCenterPadDp * 2f, viewportHeightDp)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(verticalRowsScroll),
                verticalArrangement = Arrangement.spacedBy(TRACK_ROW_SPACING)
            ) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    // Minimal Icon-Only Left Sticky Track Gutter (vertically aligned with centered tracks)
                    Column(
                        modifier = Modifier
                            .width(TRACK_HEADER_WIDTH)
                            .background(Color(0xFF111318))
                            .padding(vertical = verticalCenterPadDp),
                        verticalArrangement = Arrangement.spacedBy(TRACK_ROW_SPACING)
                    ) {
                        // Clean blank spacer aligning with slim timecode ruler
                        Spacer(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(20.dp)
                        )

                        // Non-destructive Props & B-Roll layer headers (stacked above Depth Text & Video)
                        visualElementLanes.forEachIndexed { laneIdx, laneItems ->
                            VisualElementsTimelineLayerHeader(
                                laneIndex = laneIdx,
                                isSelected = laneItems.any { it.id == selectedVisualElementId },
                                hapticsEnabled = hapticsEnabled,
                                onClick = {
                                    val first = laneItems.firstOrNull()
                                    if (first != null && onSelectVisualElementLayer != null) {
                                        onSelectVisualElementLayer(first)
                                    } else {
                                        onOpenPropsLayerDrawer?.invoke()
                                    }
                                }
                            )
                        }

                        // Non-destructive Depth Text layer header
                        if (showDepthTextLayer) {
                            DepthTextTimelineLayerHeader(
                                isSelected = isDepthTextSelected,
                                hapticsEnabled = hapticsEnabled,
                                onClick = { onSelectDepthTextLayer?.invoke() }
                            )
                        }

                        dynamicTracks.forEachIndexed { rowIdx, track ->
                            key(track.id) {
                                val isHoveredTarget = activeDrag?.targetRowIndex == rowIdx
                                val isExpanded = track.id == selectedTrackId ||
                                    track.id in pinnedTrackIds ||
                                    isHoveredTarget
                                val isPinned = track.id in pinnedTrackIds
                                CompactTrackHeaderBadge(
                                track = track,
                                rowHeight = animatedTrackHeights[rowIdx],
                                isExpanded = isExpanded,
                                isPinned = isPinned,
                                isHighlighted = isHoveredTarget || track.id == selectedTrackId,
                                hapticsEnabled = hapticsEnabled,
                                onSelectTrack = {
                                    val leadClip = track.clips.firstOrNull()
                                    if (leadClip != null) {
                                        onSelectClip(track.id, leadClip.id, null)
                                    }
                                },
                                onTogglePin = {
                                    pinnedTrackIds = if (track.id in pinnedTrackIds) {
                                        pinnedTrackIds - track.id
                                    } else {
                                        pinnedTrackIds + track.id
                                    }
                                },
                                onToggleLock = { onToggleTrackLock(track.id) },
                                onToggleVis = { onToggleTrackVisibility(track.id) },
                                onToggleMute = { onToggleTrackMute(track.id) }
                            )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .width(0.8.dp)
                            .height(fullViewportTrackHeightDp)
                            .background(Color.White.copy(alpha = 0.08f))
                    )

                    // Centered-Playhead Sliding Multi-Track Viewport:
                    // Time 0.0s sits dead-center at scroll=0; during playback the entire strip slides beneath the fixed center white playhead.
                    val latestDynamicTracks by rememberUpdatedState(dynamicTracks)
                    val latestGestureOwner by rememberUpdatedState(gestureOwner)
                    BoxWithConstraints(
                        modifier = Modifier
                            .weight(1f)
                            .clipToBounds()
                    ) {
                        val viewportWidthDp = maxWidth.coerceAtLeast(220.dp)
                        val halfViewportDp = viewportWidthDp / 2f
                        val leadOffsetDp = halfViewportDp
                        val trailOffsetDp = halfViewportDp
                        val trackCanvasWidthDp: Dp = leadOffsetDp +
                            (pxPerSecDp * totalSec).coerceAtLeast(24.dp) +
                            trailOffsetDp

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(
                                    state = timelineScrollState,
                                    enabled = gestureOwner == TimelineGestureOwner.NONE && activeDrag == null
                                )
                                // Two-finger pinch-only zoom so single-finger horizontal drags flow straight to horizontalScroll
                                .pointerInput(Unit) {
                                    awaitEachGesture {
                                        awaitFirstDown(requireUnconsumed = false)
                                        do {
                                            val event = awaitPointerEvent()
                                            val pressedCount = event.changes.count { it.pressed }
                                            if (pressedCount >= 2 && latestGestureOwner == TimelineGestureOwner.NONE) {
                                                val zoomChange = event.calculateZoom()
                                                if (abs(zoomChange - 1f) > 0.008f) {
                                                    if (latestIsLockedFramePrecision) {
                                                        toggleLockedFramePrecision()
                                                    }
                                                    val nextZoom = (latestZoom * zoomChange).coerceIn(0.35f, 4.0f)
                                                    latestOnZoomChange(nextZoom)
                                                    val nextPxPerSec = with(density) { (48f * nextZoom).dp.toPx() }
                                                    val anchoredScroll = playheadUsToScrollPx(
                                                        latestPlayheadUsProvider(),
                                                        nextPxPerSec
                                                    ).coerceIn(0, timelineScrollState.maxValue.coerceAtLeast(0))
                                                    coroutineScope.launch {
                                                        lastFilmstripEmittedUs = Long.MIN_VALUE
                                                        programmaticScrollDepth += 1
                                                        try {
                                                            timelineScrollState.scrollTo(anchoredScroll)
                                                        } finally {
                                                            programmaticScrollDepth = (programmaticScrollDepth - 1).coerceAtLeast(0)
                                                        }
                                                    }
                                                }
                                                event.changes.forEach { it.consume() }
                                            }
                                        } while (event.changes.any { it.pressed })
                                    }
                                }
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(trackCanvasWidthDp)
                                    .padding(vertical = verticalCenterPadDp)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(TRACK_ROW_SPACING)) {
                                    // Dynamic Seconds Ruler: fades cleanly out when long-press Frame Precision Ruler expands in
                                    val stepCount = rulerSpec.rulerEndSec
                                    val majorStepSec = rulerSpec.majorStepSec
                                    val showHalfTicks = rulerSpec.showHalfSecondTicks
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(20.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Spacer(modifier = Modifier.width(leadOffsetDp))

                                        Row(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(20.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(
                                                    when (gestureOwner) {
                                                        TimelineGestureOwner.RULER_DRAG ->
                                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                                        TimelineGestureOwner.POSITION_BAR ->
                                                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
                                                        TimelineGestureOwner.NONE -> Color.Transparent
                                                    }
                                                )
                                                .graphicsLayer {
                                                    val baseAlpha = if (gestureOwner == TimelineGestureOwner.POSITION_BAR) 0.45f else 1f
                                                    alpha = baseAlpha * (1f - precisionExpandFraction * 1.15f).coerceIn(0f, 1f)
                                                },
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            for (sec in 0..stepCount) {
                                                val isLastTick = sec == stepCount
                                                val slotWidthDp = if (isLastTick) 28.dp else pxPerSecDp
                                                Box(
                                                    modifier = Modifier.width(slotWidthDp),
                                                    contentAlignment = Alignment.CenterStart
                                                ) {
                                                    if (sec % majorStepSec == 0 || isLastTick) {
                                                        Text(
                                                            text = "${sec}s",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = if (isRulerZooming) {
                                                                MaterialTheme.colorScheme.primary
                                                            } else {
                                                                MaterialTheme.colorScheme.onSurfaceVariant
                                                            },
                                                            maxLines = 1,
                                                            softWrap = false
                                                        )
                                                    } else {
                                                        Box(
                                                            modifier = Modifier
                                                                .width(1.5.dp)
                                                                .height(7.dp)
                                                                .clip(RoundedCornerShape(1.dp))
                                                                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.50f))
                                                        )
                                                    }
                                                    if (!isLastTick && showHalfTicks && sec + 0.5f <= totalSec + 0.15f) {
                                                        Box(
                                                            modifier = Modifier
                                                                .align(Alignment.Center)
                                                                .width(1.dp)
                                                                .height(4.dp)
                                                                .clip(RoundedCornerShape(1.dp))
                                                                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.34f))
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    // Auto-revealed New Overlay / Layer Above drop lane during clip drag
                                    activeDrag?.let { drag ->
                                        val aboveActive = drag.targetRowIndex == DRAG_TARGET_NEW_LAYER_ABOVE
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(30.dp)
                                                .padding(start = leadOffsetDp, end = trailOffsetDp)
                                                .clip(RoundedCornerShape(7.dp))
                                                .background(
                                                    if (aboveActive) KimoDesign.colors.info.copy(alpha = 0.28f)
                                                    else Color.White.copy(alpha = 0.05f)
                                                )
                                                .then(
                                                    if (aboveActive) Modifier.padding(0.dp) else Modifier
                                                )
                                                .testTag("timeline_drop_lane_above"),
                                            contentAlignment = Alignment.CenterStart
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 10.dp)
                                            ) {
                                                Icon(
                                                    imageVector = AppIcons.Add,
                                                    contentDescription = "New layer above",
                                                    tint = if (aboveActive) KimoDesign.colors.info else Color.White.copy(alpha = 0.56f),
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Text(
                                                    text = if (aboveActive) "Release to place on new layer above" else "Drag up for new overlay layer",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = if (aboveActive) FontWeight.Bold else FontWeight.Medium,
                                                    color = if (aboveActive) Color.White else Color.White.copy(alpha = 0.52f),
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }

                                    // Non-destructive Props & B-Roll layer rows (draggable & trimmable above video)
                                    visualElementLanes.forEachIndexed { laneIdx, laneItems ->
                                        key("props_lane_$laneIdx") {
                                            val laneSnapTargetsProvider = remember(latestProject, latestPlayheadUsProvider) {
                                                { excludeElementId: String ->
                                                    collectTimelineSnapTargetsUs(
                                                        project = latestProject,
                                                        playheadUs = latestPlayheadUsProvider(),
                                                        includePlayhead = true,
                                                        excludeVisualElementId = excludeElementId
                                                    )
                                                }
                                            }
                                            VisualElementTimelineLayerRow(
                                                laneElements = laneItems,
                                                allElements = project.visualElements,
                                                selectedElementId = selectedVisualElementId,
                                                totalDurationUs = totalDurationUs,
                                                canvasWidth = trackCanvasWidthDp,
                                                leadOffsetDp = leadOffsetDp,
                                                pxPerSecDp = pxPerSecDp,
                                                pxPerSecPx = pxPerSecPx,
                                                hapticsEnabled = hapticsEnabled,
                                                snapEnabled = snapEnabled,
                                                snapTargetsProvider = laneSnapTargetsProvider,
                                                onMagneticSnapChanged = { activeMagneticSnapUs = it },
                                                onSelectElement = { el ->
                                                    onSelectVisualElementLayer?.invoke(el)
                                                },
                                                onUpdateElements = { updated, desc ->
                                                    onUpdateVisualElements?.invoke(updated, desc)
                                                }
                                            )
                                        }
                                    }

                                    // Non-destructive Depth Text layer row (draggable & trimmable above video)
                                    if (showDepthTextLayer) {
                                        key("depth_text_layer") {
                                            val depthSnapTargets = remember(project, playheadUs) {
                                                collectTimelineSnapTargetsUs(
                                                    project = project,
                                                    playheadUs = playheadUs,
                                                    includePlayhead = true,
                                                    excludeDepthText = true
                                                )
                                            }
                                            DepthTextTimelineLayerRow(
                                                depthTypography = project.depthTypography,
                                                totalDurationUs = totalDurationUs,
                                                canvasWidth = trackCanvasWidthDp,
                                                leadOffsetDp = leadOffsetDp,
                                                pxPerSecDp = pxPerSecDp,
                                                pxPerSecPx = pxPerSecPx,
                                                isSelected = isDepthTextSelected,
                                                hapticsEnabled = hapticsEnabled,
                                                snapEnabled = snapEnabled,
                                                snapTargetsUs = depthSnapTargets,
                                                onMagneticSnapChanged = { activeMagneticSnapUs = it },
                                                onSelect = { onSelectDepthTextLayer?.invoke() },
                                                onUpdateDepthTypography = { nextSpec ->
                                                    onUpdateDepthTypography?.invoke(nextSpec)
                                                }
                                            )
                                        }
                                    }

                                    // Dynamic Track Rows (collapsible/expandable with centered-playhead time-to-pixel mapping)
                                    dynamicTracks.forEachIndexed { rowIndex, track ->
                                        key(track.id) {
                                            val isDraggingFromThisRow = activeDrag?.sourceTrackId == track.id
                                            val isDropHighlighted = activeDrag?.targetRowIndex == rowIndex &&
                                                activeDrag?.sourceTrackId != track.id
                                            val rowExpanded = track.id == selectedTrackId ||
                                                track.id in pinnedTrackIds ||
                                                activeDrag?.targetRowIndex == rowIndex
                                            TimelineTrackRow(
                                                track = track,
                                                rowHeight = animatedTrackHeights[rowIndex],
                                                isExpanded = rowExpanded,
                                                assetMap = assetMap,
                                                rowIndex = rowIndex,
                                                totalRows = dynamicTracks.size,
                                                rowStepPx = rowStepPx,
                                                rowHeightsPx = animatedRowHeightsPx,
                                                rowSpacingPx = rowSpacingPx,
                                                canvasWidth = trackCanvasWidthDp,
                                                leadOffsetDp = leadOffsetDp,
                                                coverPreviewModel = if (track.type == TrackType.VIDEO) coverPreviewModel else null,
                                                showCoverSlot = track.type == TrackType.VIDEO,
                                                onOpenCoverOptions = onOpenCoverOptions,
                                                onOpenTransitionForClip = onOpenTransitionForClip,
                                                pxPerSecDp = pxPerSecDp,
                                                pxPerSecPx = pxPerSecPx,
                                                playheadUsProvider = { latestPlayheadUsProvider() },
                                                splitCutUs = splitCutUs,
                                                splitRecoilDp = (splitRecoilProgress.value * 4.5f).dp,
                                                selectedClipId = selectedClipId,
                                                isDropHighlighted = isDropHighlighted,
                                                thumbnailsByAssetId = thumbnailsByAssetId,
                                                waveformsByKey = waveformsByKey,
                                                hapticsEnabled = hapticsEnabled,
                                                snapEnabled = snapEnabled,
                                                snapTargetsProvider = { excludeClipId ->
                                                    collectTimelineSnapTargetsUs(
                                                        project = latestProject,
                                                        playheadUs = latestPlayheadUsProvider(),
                                                        includePlayhead = true,
                                                        excludeClipId = excludeClipId
                                                    )
                                                },
                                                onMagneticSnapChanged = { activeMagneticSnapUs = it },
                                                onSelectClip = { clip ->
                                                    if (clip.id == selectedClipId) {
                                                        onClearSelection()
                                                    } else {
                                                        val clipEndUs = clip.timelineStartUs + TimelineEngine.clipDurationUs(clip)
                                                        val curPlayhead = latestPlayheadUsProvider()
                                                        // Match Instagram Edits & CapCut: select in-place when playhead is already inside the clip
                                                        val seekTarget = if (curPlayhead in clip.timelineStartUs..clipEndUs) null else clip.timelineStartUs
                                                        onSelectClip(track.id, clip.id, seekTarget)
                                                    }
                                                },
                                                onClearSelection = onClearSelection,
                                                onEnsureSelected = { clip ->
                                                    if (clip.id != selectedClipId) {
                                                        onSelectClip(track.id, clip.id, null)
                                                    }
                                                },
                                                onJumpToKeyframe = { clip, kfOffsetUs ->
                                                    onSelectClip(track.id, clip.id, clip.timelineStartUs + kfOffsetUs)
                                                },
                                                onDragUpdate = { clip, previewStartUs, targetRowIdx ->
                                                    val clipAsset = assetMap[clip.assetId]
                                                    val thumbModel: Any? = thumbnailsByAssetId[clip.assetId]
                                                        ?.firstOrNull()?.let { File(it) }?.takeIf { it.exists() }
                                                        ?: clipAsset?.localPath?.let { File(it) }?.takeIf { it.exists() }
                                                        ?: clipAsset?.takeIf { it.mediaType != MediaType.AUDIO }?.uri?.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
                                                    val candidateTrack = dynamicTracks.getOrNull(targetRowIdx)
                                                    val willStackOverlap = candidateTrack != null &&
                                                        candidateTrack.id != track.id &&
                                                        !candidateTrack.locked &&
                                                        TimelineEngine.areTrackTypesCompatible(track.type, candidateTrack.type) &&
                                                        TimelineEngine.hasTimeOverlap(
                                                            track = candidateTrack,
                                                            startUs = previewStartUs,
                                                            durationUs = TimelineEngine.clipDurationUs(clip),
                                                            excludeClipId = clip.id
                                                        )
                                                    activeDrag = ActiveClipDragState(
                                                        sourceTrackId = track.id,
                                                        sourceRowIndex = rowIndex,
                                                        clipId = clip.id,
                                                        clipLabel = clip.label.ifBlank { "Clip" },
                                                        previewModel = thumbModel,
                                                        targetRowIndex = targetRowIdx,
                                                        previewStartUs = previewStartUs,
                                                        willAutoStackOverlap = willStackOverlap
                                                    )
                                                },
                                                onDragCommit = { clip, finalStartUs, targetRowIdx ->
                                                    activeDrag = null
                                                    val createStackAbove = targetRowIdx == DRAG_TARGET_NEW_LAYER_ABOVE
                                                    val createLaneBelow = targetRowIdx == DRAG_TARGET_NEW_LANE_BELOW
                                                    val resolvedTargetId = when {
                                                        createStackAbove -> track.id
                                                        createLaneBelow -> TimelineEngine.AUTO_NEW_LANE_BELOW_TRACK_ID
                                                        else -> dynamicTracks
                                                            .getOrNull(targetRowIdx.coerceIn(0, dynamicTracks.lastIndex))
                                                            ?.id ?: track.id
                                                    }
                                                    val snapped = onMoveClipAcrossTracks(
                                                        track.id,
                                                        clip.id,
                                                        resolvedTargetId,
                                                        finalStartUs,
                                                        createStackAbove
                                                    )
                                                    if (snapped) {
                                                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                                                    }
                                                    snapped
                                                },
                                                onDragCancel = {
                                                    activeDrag = null
                                                },
                                                modifier = Modifier.zIndex(if (isDraggingFromThisRow) 50f else 1f),
                                                onReorderClip = { fromIdx, toIdx ->
                                                    onReorderClipInTrack(track.id, fromIdx, toIdx)
                                                },
                                                onTrimStart = { clip, deltaUs ->
                                                    latestOnPauseForScrub()
                                                    onTrimClipStart(track.id, clip.id, deltaUs)
                                                },
                                                onTrimEnd = { clip, deltaUs ->
                                                    latestOnPauseForScrub()
                                                    onTrimClipEnd(track.id, clip.id, deltaUs)
                                                },
                                                onScrubStart = {
                                                    isClipTrimming = true
                                                    latestOnScrubStart()
                                                },
                                                onScrubToUs = { targetUs -> latestOnScrubToUs(targetUs) },
                                                onScrubEnd = { finalUs ->
                                                    isClipTrimming = false
                                                    latestOnScrubEnd(finalUs)
                                                },
                                                isAudioEnvelopeEditMode = isAudioEnvelopeEditMode,
                                                reversingProgressByClipId = reversingProgressByClipId,
                                                onUpsertVolumeEnvelopePoint = { clip, pointId, timeOffsetUs, gainLinear, recordUndo ->
                                                    onUpsertVolumeEnvelopePoint?.invoke(
                                                        track.id,
                                                        clip.id,
                                                        pointId,
                                                        timeOffsetUs,
                                                        gainLinear,
                                                        recordUndo
                                                    )
                                                },
                                                onDeleteVolumeEnvelopePoint = { clip, pointId ->
                                                    onDeleteVolumeEnvelopePoint?.invoke(track.id, clip.id, pointId)
                                                },
                                                trimMode = trimMode,
                                                isCompoundMultiSelectMode = isCompoundMultiSelectMode,
                                                selectedMultiClipIds = selectedMultiClipIds,
                                                onToggleMultiSelectClipId = { clipId ->
                                                    onToggleMultiSelectClipId?.invoke(clipId)
                                                },
                                                onDoubleTapCompoundClip = { clip ->
                                                    if (clip.compoundSpecId != null) {
                                                        onEnterCompoundClip?.invoke(track.id, clip.id)
                                                    }
                                                },
                                                onSlipDragPreview = { clip, deltaUs ->
                                                    onSlipDragPreview?.invoke(track.id, clip.id, deltaUs)
                                                },
                                                onSlipDragCommit = { clip, deltaUs ->
                                                    onSlipDragCommit?.invoke(track.id, clip.id, deltaUs)
                                                },
                                                onSlipDragCancel = { onSlipDragCancel?.invoke() },
                                                onSlideDragPreview = { clip, deltaUs ->
                                                    onSlideDragPreview?.invoke(track.id, clip.id, deltaUs)
                                                },
                                                onSlideDragCommit = { clip, deltaUs ->
                                                    onSlideDragCommit?.invoke(track.id, clip.id, deltaUs)
                                                },
                                                onSlideDragCancel = { onSlideDragCancel?.invoke() },
                                                onAddInlineClick = {
                                                    when (track.type) {
                                                        TrackType.TEXT -> onAddTextClick()
                                                        TrackType.VOICEOVER -> onOpenAudioDrawer()
                                                        else -> onAddInlineMediaToTrack(track.id)
                                                    }
                                                }
                                            )
                                        }
                                    }

                                    // Auto-revealed New Lane Below drop lane during clip drag
                                    activeDrag?.let { drag ->
                                        val belowActive = drag.targetRowIndex == DRAG_TARGET_NEW_LANE_BELOW
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(30.dp)
                                                .padding(start = leadOffsetDp, end = trailOffsetDp)
                                                .clip(RoundedCornerShape(7.dp))
                                                .background(
                                                    if (belowActive) KimoDesign.colors.info.copy(alpha = 0.28f)
                                                    else Color.White.copy(alpha = 0.05f)
                                                )
                                                .testTag("timeline_drop_lane_below"),
                                            contentAlignment = Alignment.CenterStart
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 10.dp)
                                            ) {
                                                Icon(
                                                    imageVector = AppIcons.Add,
                                                    contentDescription = "New lane below",
                                                    tint = if (belowActive) KimoDesign.colors.info else Color.White.copy(alpha = 0.56f),
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Text(
                                                    text = if (belowActive) "Release to place on new lane below" else "Drag down for new lane",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = if (belowActive) FontWeight.Bold else FontWeight.Medium,
                                                    color = if (belowActive) Color.White else Color.White.copy(alpha = 0.52f),
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                }
                                // Full-height glowing magnetic snap guide line across all timeline lanes
                                activeMagneticSnapUs?.let { snapUs ->
                                    val snapLeftDp = leadOffsetDp + (pxPerSecDp * (snapUs / 1_000_000f))
                                    val snapLeftPx = with(density) { snapLeftDp.roundToPx() }
                                    Box(
                                        modifier = Modifier
                                            .offset { IntOffset(snapLeftPx - 1, 0) }
                                            .width(2.dp)
                                            .height(fullViewportTrackHeightDp)
                                            .background(Color(0xFFFACC15))
                                            .zIndex(85f)
                                            .testTag("timeline_magnetic_snap_guide")
                                    )
                                }
                            }
                        }

                        // VIEWPORT-FIXED RULER GESTURE LAYER + EXPANDED FRAME-BY-FRAME PRECISION RULER CANVAS
                        val displayedPlayheadUs = if (isPlayheadScrubbing || isHoldPrecisionExpanded) scrubbingPlayheadUs else playheadUs
                        val halfViewportPx = with(density) { halfViewportDp.toPx() }
                        val latestHalfViewportPx by rememberUpdatedState(halfViewportPx)
                        val primaryColor = MaterialTheme.colorScheme.primary
                        val labelPaint = remember(density) {
                            android.graphics.Paint().apply {
                                isAntiAlias = true
                                textAlign = android.graphics.Paint.Align.CENTER
                                textSize = with(density) { 8.5.dp.toPx() }
                                typeface = android.graphics.Typeface.create(
                                    android.graphics.Typeface.MONOSPACE,
                                    android.graphics.Typeface.BOLD
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = verticalCenterPadDp)
                                .fillMaxWidth()
                                .height(22.dp)
                                .zIndex(30f)
                                .pointerInput(frameRate) {
                                    val touchSlop = viewConfiguration.touchSlop
                                    val frameStepPx = with(density) { 14.dp.toPx() }.coerceAtLeast(8f)
                                    val doubleTapSlopPx = with(density) { 26.dp.toPx() }
                                    var lastRulerTapMs = 0L
                                    var lastRulerTapX = Float.NaN
                                    awaitEachGesture {
                                        val down = awaitFirstDown(requireUnconsumed = false)
                                        if (latestGestureOwner == TimelineGestureOwner.POSITION_BAR) return@awaitEachGesture
                                        val pointerId = down.id
                                        val startX = down.position.x
                                        var currentX = startX
                                        var releasedEarly = false

                                        // Decide gesture: quick tap (<260ms), immediate drag (ruler zoom),
                                        // or long-press hold (>=260ms) -> Expanded Frame-by-Frame Precision Mode!
                                        val firstMove: PointerInputChange? = withTimeoutOrNull(260L) {
                                            var moved: PointerInputChange? = null
                                            while (moved == null) {
                                                val event = awaitPointerEvent()
                                                val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                                                currentX = change.position.x
                                                if (!change.pressed) {
                                                    releasedEarly = true
                                                    break
                                                }
                                                if (abs(currentX - startX) > touchSlop) {
                                                    moved = change
                                                }
                                            }
                                            moved
                                        }

                                        val maxUs = latestTotalDurationUs.coerceAtLeast(0L)
                                        if (releasedEarly) {
                                            // Quick tap on ruler -> seek directly to tapped timestamp;
                                            // double-tap on ruler -> drop a Timeline Chapter/Beat Marker!
                                            if (latestGestureOwner == TimelineGestureOwner.NONE) {
                                                val contentPx = startX - latestHalfViewportPx + timelineScrollState.value
                                                val rawTargetUs = ((contentPx / latestPxPerSecPx.coerceAtLeast(1f)) * 1_000_000f)
                                                    .toLong()
                                                    .coerceIn(0L, maxUs)
                                                val targetUs = if (latestIsLockedFramePrecision) {
                                                    snapUsToFrame(rawTargetUs, frameRate, maxUs)
                                                } else {
                                                    rawTargetUs
                                                }
                                                val nowMs = System.currentTimeMillis()
                                                val isDoubleTap = (nowMs - lastRulerTapMs) <= 340L &&
                                                    !lastRulerTapX.isNaN() &&
                                                    abs(startX - lastRulerTapX) <= doubleTapSlopPx
                                                if (isDoubleTap && latestOnAddMarkerAtUs != null) {
                                                    lastRulerTapMs = 0L
                                                    lastRulerTapX = Float.NaN
                                                    KimoHaptics.performConfirm(view, hapticsEnabled)
                                                    latestOnAddMarkerAtUs?.invoke(targetUs)
                                                } else {
                                                    lastRulerTapMs = nowMs
                                                    lastRulerTapX = startX
                                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                                    latestOnSeekToUs(targetUs)
                                                }
                                            }
                                            return@awaitEachGesture
                                        }

                                        if (firstMove != null) {
                                            // Immediate horizontal drag on ruler -> smooth zoom (existing behavior preserved)
                                            if (latestIsLockedFramePrecision) {
                                                toggleLockedFramePrecision()
                                            }
                                            gestureOwner = TimelineGestureOwner.RULER_DRAG
                                            isRulerZooming = true
                                            var lastX = firstMove.position.x
                                            var lastTickQuarter = (latestZoom * 4f).roundToInt()
                                            firstMove.consume()
                                            try {
                                                while (true) {
                                                    val event = awaitPointerEvent()
                                                    val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                                                    if (!change.pressed) break
                                                    val dx = change.position.x - lastX
                                                    lastX = change.position.x
                                                    if (abs(dx) > 0.01f && latestGestureOwner == TimelineGestureOwner.RULER_DRAG) {
                                                        change.consume()
                                                        val factor = (1f + dx / 200f).coerceIn(0.85f, 1.15f)
                                                        val nextZoom = (latestZoom * factor).coerceIn(0.35f, 4.0f)
                                                        val quarter = (nextZoom * 4f).roundToInt()
                                                        if (quarter != lastTickQuarter) {
                                                            lastTickQuarter = quarter
                                                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                                                        }
                                                        latestOnZoomChange(nextZoom)
                                                    }
                                                }
                                            } finally {
                                                isRulerZooming = false
                                                if (latestGestureOwner == TimelineGestureOwner.RULER_DRAG) {
                                                    gestureOwner = TimelineGestureOwner.NONE
                                                }
                                            }
                                        } else {
                                            // Long-press (>= 260ms) on ruler -> spread timeline wide open & scrub frame-by-frame!
                                            gestureOwner = TimelineGestureOwner.POSITION_BAR
                                            isHoldPrecisionExpanded = true
                                            isPlayheadScrubbing = true
                                            latestOnScrubStart()
                                            val precisionAnchorUs = snapUsToFrame(latestPlayheadUs, frameRate, maxUs)
                                            scrubbingPlayheadUs = precisionAnchorUs
                                            var lastPrecisionUs = precisionAnchorUs
                                            var precisionAccumulatedX = 0f
                                            var lastX = currentX
                                            KimoHaptics.performConfirm(view, hapticsEnabled)
                                            latestOnScrubToUs(precisionAnchorUs)
                                            try {
                                                while (true) {
                                                    val event = awaitPointerEvent()
                                                    val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                                                    if (!change.pressed) break
                                                    val dx = change.position.x - lastX
                                                    lastX = change.position.x
                                                    if (abs(dx) > 0.01f) {
                                                        change.consume()
                                                        // Direct manipulation: sliding the ruler left pulls later frames under the center playhead
                                                        precisionAccumulatedX -= dx
                                                        val deltaFrames = (precisionAccumulatedX / frameStepPx).roundToInt()
                                                        val nextFrameUs = stepFramesUs(
                                                            anchorUs = precisionAnchorUs,
                                                            deltaFrames = deltaFrames,
                                                            frameRate = frameRate,
                                                            totalDurationUs = latestTotalDurationUs.coerceAtLeast(0L)
                                                        )
                                                        if (nextFrameUs != lastPrecisionUs) {
                                                            lastPrecisionUs = nextFrameUs
                                                            scrubbingPlayheadUs = nextFrameUs
                                                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                                                            val hitKeyframe = latestKeyframeTimestampsUs.any { kfUs ->
                                                                abs(kfUs - nextFrameUs) <= frameDurationUs / 2L
                                                            }
                                                            if (hitKeyframe) {
                                                                coroutineScope.launch {
                                                                    snapFlashAlpha.snapTo(1f)
                                                                    snapFlashAlpha.animateTo(0f, animationSpec = tween(durationMillis = 220))
                                                                }
                                                            }
                                                            latestOnScrubToUs(nextFrameUs)
                                                        }
                                                    }
                                                }
                                            } finally {
                                                val settledUs = scrubbingPlayheadUs.coerceIn(0L, latestTotalDurationUs.coerceAtLeast(0L))
                                                isHoldPrecisionExpanded = false
                                                isPlayheadScrubbing = false
                                                latestOnScrubEnd(settledUs)
                                                if (latestGestureOwner == TimelineGestureOwner.POSITION_BAR) {
                                                    gestureOwner = TimelineGestureOwner.NONE
                                                }
                                            }
                                        }
                                    }
                                }
                                .testTag("timeline_ruler_scrub")
                        ) {
                            if (precisionExpandFraction > 0.05f) {
                                Canvas(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer { alpha = precisionExpandFraction }
                                        .testTag("timeline_precision_frame_ruler")
                                ) {
                                    val w = size.width
                                    val h = size.height
                                    val centerX = w * 0.5f
                                    // Clean tinted glass backing so frame ticks & keyframes pop crisply
                                    drawRect(
                                        color = Color(0xFF121620).copy(alpha = 0.92f),
                                        topLeft = Offset.Zero,
                                        size = size
                                    )
                                    drawLine(
                                        color = primaryColor.copy(alpha = 0.35f),
                                        start = Offset(0f, h - 1f),
                                        end = Offset(w, h - 1f),
                                        strokeWidth = 1.dp.toPx()
                                    )

                                    val pxPerUs = pxPerSecPx / 1_000_000f
                                    if (pxPerUs > 0f) {
                                        val halfWindowUs = ((centerX / pxPerUs) + frameDurationUs * 2L).toLong()
                                        val maxUs = totalDurationUs.coerceAtLeast(0L)
                                        val startFrame = ((displayedPlayheadUs - halfWindowUs).coerceAtLeast(0L) / frameDurationUs)
                                        val endFrame = ((displayedPlayheadUs + halfWindowUs).coerceAtMost(maxUs) / frameDurationUs) + 1L
                                        val currentFrameIdx = kotlin.math.round(displayedPlayheadUs.toDouble() / frameDurationUs.toDouble()).toLong()

                                        for (f in startFrame..endFrame) {
                                            val fUs = f * frameDurationUs
                                            if (fUs > maxUs + frameDurationUs / 2L) break
                                            val x = centerX + (fUs - displayedPlayheadUs) * pxPerUs
                                            if (x < -12f || x > w + 12f) continue

                                            val frameInSec = (f % frameRate.toLong()).toInt()
                                            val isWholeSec = frameInSec == 0
                                            val isFifthFrame = frameInSec % 5 == 0
                                            val isCurrent = f == currentFrameIdx

                                            val tickH = when {
                                                isWholeSec -> 10.dp.toPx()
                                                isFifthFrame -> 7.dp.toPx()
                                                else -> 4.dp.toPx()
                                            }
                                            val tickColor = when {
                                                isCurrent -> primaryColor
                                                isWholeSec -> Color.White.copy(alpha = 0.90f)
                                                isFifthFrame -> Color.White.copy(alpha = 0.58f)
                                                else -> Color.White.copy(alpha = 0.28f)
                                            }
                                            val strokeW = when {
                                                isCurrent -> 2.dp.toPx()
                                                isWholeSec -> 1.4.dp.toPx()
                                                else -> 1.dp.toPx()
                                            }
                                            drawLine(
                                                color = tickColor,
                                                start = Offset(x, h - tickH),
                                                end = Offset(x, h - 1.dp.toPx()),
                                                strokeWidth = strokeW,
                                                cap = StrokeCap.Round
                                            )

                                            if (isWholeSec || isFifthFrame) {
                                                val label = if (isWholeSec) "${f / frameRate.toLong()}s" else "F$frameInSec"
                                                labelPaint.color = if (isWholeSec) {
                                                    android.graphics.Color.argb(235, 255, 255, 255)
                                                } else {
                                                    android.graphics.Color.argb(165, 200, 210, 228)
                                                }
                                                drawContext.canvas.nativeCanvas.drawText(
                                                    label,
                                                    x,
                                                    9.5.dp.toPx(),
                                                    labelPaint
                                                )
                                            }
                                        }

                                        // Highlight spread-out keyframe diamonds on the expanded ruler
                                        val diamondR = 3.2.dp.toPx()
                                        val diamondY = h - 4.5.dp.toPx()
                                        for (kfUs in visibleKeyframeTimestampsUs) {
                                            val x = centerX + (kfUs - displayedPlayheadUs) * pxPerUs
                                            if (x < -8f || x > w + 8f) continue
                                            val diamondPath = Path().apply {
                                                moveTo(x, diamondY - diamondR)
                                                lineTo(x + diamondR, diamondY)
                                                lineTo(x, diamondY + diamondR)
                                                lineTo(x - diamondR, diamondY)
                                                close()
                                            }
                                            drawPath(path = diamondPath, color = Color(0xFFF5C451))
                                        }
                                    }
                                }
                            }
                        }

                        // INTERACTIVE TIMELINE CHAPTER & BEAT MARKER FLAGS OVERLAY
                        if (project.markers.isNotEmpty()) {
                            @OptIn(ExperimentalFoundationApi::class)
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(top = verticalCenterPadDp)
                                    .fillMaxWidth()
                                    .height(24.dp)
                                    .zIndex(34f)
                            ) {
                                val viewportWidthPx = with(density) { viewportWidthDp.toPx() }
                                val flagHalfPx = with(density) { 8.dp.toPx() }
                                project.markers.forEach { marker ->
                                    key(marker.id) {
                                        val xPx = halfViewportPx +
                                            (marker.timeUs / 1_000_000f) * pxPerSecPx -
                                            timelineScrollState.value
                                        if (xPx in -60f..(viewportWidthPx + 60f)) {
                                            val flagColor = Color(marker.colorHex)
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                                modifier = Modifier
                                                    .offset { IntOffset((xPx - flagHalfPx).roundToInt(), 0) }
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(Color(0xD90E1117))
                                                    .combinedClickable(
                                                        onClick = {
                                                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                                                            onSeekToUs(marker.timeUs)
                                                        },
                                                        onLongClick = {
                                                            KimoHaptics.performConfirm(view, hapticsEnabled)
                                                            editingMarker = marker
                                                        }
                                                    )
                                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                                                    .testTag("timeline_marker_flag_${marker.id}")
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(8.dp)
                                                        .rotate(45f)
                                                        .clip(RoundedCornerShape(1.5.dp))
                                                        .background(flagColor)
                                                )
                                                if (marker.label.isNotBlank()) {
                                                    Text(
                                                        text = marker.label,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = flagColor,
                                                        maxLines = 1,
                                                        softWrap = false,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // INTERACTIVE AUDIO WAVEFORM BEAT-DROP PINS & MAGNETIC SNAP LASER
                        val interactiveBeats = remember(project.tracks) {
                            collectProjectBeatMarkers(project)
                        }
                        if (interactiveBeats.isNotEmpty()) {
                            val viewportWidthPx = with(density) { viewportWidthDp.toPx() }
                            InteractiveTimelineBeatPinsOverlay(
                                beatEntries = interactiveBeats,
                                playheadUs = playheadUs,
                                beatSnapEnabled = beatSnapEnabled,
                                halfViewportPx = halfViewportPx,
                                viewportWidthPx = viewportWidthPx,
                                pxPerSecPx = pxPerSecPx,
                                scrollXPx = timelineScrollState.value,
                                topPaddingDp = verticalCenterPadDp,
                                hapticsEnabled = hapticsEnabled,
                                onSeekToUs = { targetUs ->
                                    onPauseForScrub()
                                    onSeekToUs(targetUs)
                                },
                                onMoveBeatMarker = { trackId, clipId, beatIdx, nextOffsetUs ->
                                    onMoveBeatMarker?.invoke(trackId, clipId, beatIdx, nextOffsetUs)
                                },
                                modifier = Modifier.align(Alignment.TopCenter)
                            )
                        }

                        // FIXED ALWAYS-CENTERED PLAYHEAD LINE + DIRECT-DRAG & LONG-PRESS 1F HANDLE OVERLAY
                        val handleScale by animateFloatAsState(
                            targetValue = when {
                                isHoldPrecisionExpanded -> 1.32f
                                isPlayheadScrubbing -> 1.24f
                                else -> 1f
                            },
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMedium
                            ),
                            label = "playhead_handle_scale"
                        )
                        val playheadAccent = if (isPlayheadScrubbing || isFramePrecisionExpanded) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            Color.White
                        }

                        Column(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .width(48.dp)
                                .zIndex(35f)
                                .graphicsLayer {
                                    alpha = if (gestureOwner == TimelineGestureOwner.RULER_DRAG) 0.42f else 1f
                                },
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            // Direct-drag handle on the fixed center playhead:
                            // - Quick drag -> smooth real-time scrubbing with magnetic clip-edge snapping
                            // - Long-press (hold >= 260ms) -> spreads timeline wide open for frame-by-frame stepping!
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(width = 48.dp, height = 20.dp)
                                    .pointerInput(frameRate) {
                                        val touchSlop = viewConfiguration.touchSlop
                                        val frameStepPx = with(density) { 14.dp.toPx() }.coerceAtLeast(8f)
                                        awaitEachGesture {
                                            val down = awaitFirstDown(requireUnconsumed = false)
                                            if (latestGestureOwner == TimelineGestureOwner.RULER_DRAG) return@awaitEachGesture
                                            val pointerId = down.id
                                            val startX = down.position.x
                                            var currentX = startX
                                            var releasedEarly = false

                                            val firstMove: PointerInputChange? = withTimeoutOrNull(260L) {
                                                var moved: PointerInputChange? = null
                                                while (moved == null) {
                                                    val event = awaitPointerEvent()
                                                    val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                                                    currentX = change.position.x
                                                    if (!change.pressed) {
                                                        releasedEarly = true
                                                        break
                                                    }
                                                    if (abs(currentX - startX) > touchSlop) {
                                                        moved = change
                                                    }
                                                }
                                                moved
                                            }
                                            if (releasedEarly) return@awaitEachGesture

                                            val maxUs = latestTotalDurationUs.coerceAtLeast(0L)
                                            val precisionMode = firstMove == null
                                            gestureOwner = TimelineGestureOwner.POSITION_BAR
                                            isPlayheadScrubbing = true
                                            latestOnScrubStart()

                                            var lastX = firstMove?.position?.x ?: currentX
                                            var lastSnappedBoundaryUs = Long.MIN_VALUE
                                            val precisionAnchorUs = snapUsToFrame(latestPlayheadUs, frameRate, maxUs)
                                            var lastPrecisionUs = precisionAnchorUs
                                            var precisionAccumulatedX = 0f

                                            if (precisionMode) {
                                                isHoldPrecisionExpanded = true
                                                scrubbingPlayheadUs = precisionAnchorUs
                                                KimoHaptics.performConfirm(view, hapticsEnabled)
                                                latestOnScrubToUs(precisionAnchorUs)
                                            } else {
                                                scrubbingPlayheadUs = latestPlayheadUs
                                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                                firstMove?.consume()
                                            }

                                            try {
                                                while (true) {
                                                    val event = awaitPointerEvent()
                                                    val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                                                    if (!change.pressed) break
                                                    val dx = change.position.x - lastX
                                                    lastX = change.position.x
                                                    if (abs(dx) > 0.01f && latestGestureOwner == TimelineGestureOwner.POSITION_BAR) {
                                                        change.consume()
                                                        val currentMaxUs = latestTotalDurationUs.coerceAtLeast(0L)
                                                        if (precisionMode || latestIsLockedFramePrecision) {
                                                            precisionAccumulatedX += dx
                                                            val deltaFrames = (precisionAccumulatedX / frameStepPx).roundToInt()
                                                            val nextFrameUs = stepFramesUs(
                                                                anchorUs = precisionAnchorUs,
                                                                deltaFrames = deltaFrames,
                                                                frameRate = frameRate,
                                                                totalDurationUs = currentMaxUs
                                                            )
                                                            if (nextFrameUs != lastPrecisionUs) {
                                                                lastPrecisionUs = nextFrameUs
                                                                scrubbingPlayheadUs = nextFrameUs
                                                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                                                val hitKeyframe = latestKeyframeTimestampsUs.any { kfUs ->
                                                                    abs(kfUs - nextFrameUs) <= frameDurationUs / 2L
                                                                }
                                                                if (hitKeyframe) {
                                                                    coroutineScope.launch {
                                                                        snapFlashAlpha.snapTo(1f)
                                                                        snapFlashAlpha.animateTo(0f, animationSpec = tween(durationMillis = 220))
                                                                    }
                                                                }
                                                                latestOnScrubToUs(nextFrameUs)
                                                            }
                                                        } else {
                                                            val deltaUs = ((dx / latestPxPerSecPx.coerceAtLeast(1f)) * 1_000_000f).toLong()
                                                            val rawUs = (scrubbingPlayheadUs + deltaUs).coerceIn(0L, currentMaxUs)

                                                            // Zoom-aware magnetic snap to playhead, 0s, clip edges, Depth Text, Props, and markers
                                                            val snapTargets = collectTimelineSnapTargetsUs(
                                                                project = latestProject,
                                                                playheadUs = rawUs,
                                                                includePlayhead = false
                                                            )
                                                            val snapThresholdUs = computeMagneticSnapThresholdUs(latestPxPerSecPx, density.density)
                                                            val snapResult = if (latestSnapEnabled) {
                                                                snapEdgeMagneticallyUs(rawUs, snapTargets, snapThresholdUs)
                                                            } else {
                                                                MagneticSnapResult(rawUs, null, false)
                                                            }
                                                            val snappedUs = if (snapResult.didSnap) snapResult.snappedUs else null
                                                            val resolvedUs = (snappedUs ?: rawUs).coerceIn(0L, currentMaxUs)
                                                            if (snappedUs != null && snappedUs != lastSnappedBoundaryUs) {
                                                                lastSnappedBoundaryUs = snappedUs
                                                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                                                coroutineScope.launch {
                                                                    snapFlashAlpha.snapTo(1f)
                                                                    snapFlashAlpha.animateTo(0f, animationSpec = tween(durationMillis = 240))
                                                                }
                                                            } else if (snappedUs == null) {
                                                                lastSnappedBoundaryUs = Long.MIN_VALUE
                                                            }
                                                            scrubbingPlayheadUs = rawUs
                                                            latestOnScrubToUs(resolvedUs)
                                                            val targetScroll = playheadUsToScrollPx(resolvedUs, latestPxPerSecPx)
                                                            coroutineScope.launch {
                                                                lastFilmstripEmittedUs = Long.MIN_VALUE
                                                                programmaticScrollDepth += 1
                                                                try {
                                                                    timelineScrollState.scrollTo(
                                                                        targetScroll.coerceIn(0, timelineScrollState.maxValue.coerceAtLeast(0))
                                                                    )
                                                                } finally {
                                                                    programmaticScrollDepth = (programmaticScrollDepth - 1).coerceAtLeast(0)
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            } finally {
                                                val settledUs = scrubbingPlayheadUs.coerceIn(0L, latestTotalDurationUs.coerceAtLeast(0L))
                                                isHoldPrecisionExpanded = false
                                                isPlayheadScrubbing = false
                                                latestOnScrubEnd(settledUs)
                                                if (latestGestureOwner == TimelineGestureOwner.POSITION_BAR) {
                                                    gestureOwner = TimelineGestureOwner.NONE
                                                }
                                            }
                                        }
                                    }
                                    .testTag("timeline_playhead_handle")
                            ) {
                                val dotWidth by animateDpAsState(
                                    targetValue = when {
                                        isHoldPrecisionExpanded -> 18.dp
                                        isPlayheadScrubbing -> 14.dp
                                        isFramePrecisionExpanded -> 12.dp
                                        else -> 8.dp
                                    },
                                    animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
                                    label = "playhead_dot_width"
                                )
                                val dotHeight by animateDpAsState(
                                    targetValue = when {
                                        isHoldPrecisionExpanded -> 9.dp
                                        isPlayheadScrubbing -> 8.dp
                                        isFramePrecisionExpanded -> 6.dp
                                        else -> 4.dp
                                    },
                                    animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
                                    label = "playhead_dot_height"
                                )
                                Box(
                                    modifier = Modifier
                                        .graphicsLayer {
                                            scaleX = handleScale
                                            scaleY = handleScale
                                        }
                                        .size(
                                            width = dotWidth,
                                            height = dotHeight
                                        )
                                        .clip(CircleShape)
                                        .background(playheadAccent)
                                )
                            }
                            Box(
                                contentAlignment = Alignment.TopCenter,
                                modifier = Modifier
                                    .width(12.dp)
                                    .height((fullViewportTrackHeightDp - 20.dp).coerceAtLeast(120.dp))
                            ) {
                                // Magnetic snap & split-cut laser glow seam behind playhead
                                val seamGlowAlpha = maxOf(
                                    snapFlashAlpha.value * 0.78f,
                                    splitFlashAlpha.value,
                                    if (isHoldPrecisionExpanded) 0.35f else 0f
                                )
                                if (seamGlowAlpha > 0.01f) {
                                    Box(
                                        modifier = Modifier
                                            .width(if (splitFlashAlpha.value > 0.05f) 7.dp else 5.dp)
                                            .fillMaxHeight()
                                            .graphicsLayer { alpha = seamGlowAlpha }
                                            .background(
                                                brush = androidx.compose.ui.graphics.Brush.horizontalGradient(
                                                    colors = listOf(
                                                        Color.Transparent,
                                                        if (splitFlashAlpha.value > 0.05f) Color.White else MaterialTheme.colorScheme.primary,
                                                        Color.Transparent
                                                    )
                                                )
                                            )
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .width(if (isPlayheadScrubbing || isFramePrecisionExpanded) 2.5.dp else 2.dp)
                                        .fillMaxHeight()
                                        .background(playheadAccent)
                                )
                            }
                        }

                        // Floating live odometer timecode pill anchored cleanly at center while scrubbing
                        if (isPlayheadScrubbing || (isFramePrecisionExpanded && isFilmstripScrolling)) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary,
                                shadowElevation = 4.dp,
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(top = 24.dp)
                                    .zIndex(40f)
                                    .testTag("timeline_playhead_scrub_badge")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 2.dp)
                                ) {
                                    StudioOdometerText(
                                        text = if (isFramePrecisionExpanded) {
                                            formatTimelineFrameClock(displayedPlayheadUs, frameRate)
                                        } else {
                                            formatTimelineClock(displayedPlayheadUs)
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                    if (isFramePrecisionExpanded) {
                                        Text(
                                            text = "1F",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.82f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Floating White Rounded `+` Add-Clip Button aligned dynamically to the primary VIDEO track center
            val primaryVideoRowIndex = dynamicTracks.indexOfFirst { it.type == TrackType.VIDEO }
            val primaryVideoTrackId = remember(project.tracks, dynamicTracks) {
                dynamicTracks.firstOrNull { it.type == TrackType.VIDEO }?.id
                    ?: project.tracks.firstOrNull { it.type == TrackType.VIDEO }?.id
            }
            if (primaryVideoTrackId != null && activeDrag == null) {
                val floatingAddBtnSize = 36.dp
                val scrollOffsetDp = with(density) { verticalRowsScroll.value.toDp() }
                val videoRowCenterDp = if (primaryVideoRowIndex in animatedTrackHeights.indices) {
                    var rowTopDp = verticalCenterPadDp + 20.dp + TRACK_ROW_SPACING + extraOverlayLayersHeightDp
                    for (idx in 0 until primaryVideoRowIndex) {
                        rowTopDp += animatedTrackHeights[idx] + TRACK_ROW_SPACING
                    }
                    rowTopDp + (animatedTrackHeights[primaryVideoRowIndex] / 2f) - scrollOffsetDp
                } else {
                    viewportHeightDp / 2f
                }
                val maxTopDp = (viewportHeightDp - floatingAddBtnSize - 4.dp).coerceAtLeast(4.dp)
                val floatingAddTopDp = (videoRowCenterDp - floatingAddBtnSize / 2f).coerceIn(4.dp, maxTopDp)
                val floatingAddOffsetYPx = with(density) { floatingAddTopDp.roundToPx() }

                Surface(
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onAddInlineMediaToTrack(primaryVideoTrackId)
                    },
                    shape = RoundedCornerShape(11.dp),
                    color = Color.White,
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset { IntOffset(0, floatingAddOffsetYPx) }
                        .padding(end = 10.dp)
                        .size(floatingAddBtnSize)
                        .zIndex(45f)
                        .testTag("timeline_floating_quick_add_btn")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = AppIcons.Add,
                            contentDescription = "Add media clip",
                            tint = Color(0xFF0A0B0E),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
            }
        }

        // Distraction-free floating directional drop hint while rearranging clips ↑↓←→
        activeDrag?.let { drag ->
            val targetTrack = dynamicTracks.getOrNull(drag.targetRowIndex)
            val targetLabel = when {
                drag.targetRowIndex == DRAG_TARGET_NEW_LAYER_ABOVE ->
                    "Release ↑ New overlay layer • ${formatTimelineClock(drag.previewStartUs)}"
                drag.targetRowIndex == DRAG_TARGET_NEW_LANE_BELOW ->
                    "Release ↓ New separate lane • ${formatTimelineClock(drag.previewStartUs)}"
                targetTrack != null && drag.willAutoStackOverlap ->
                    "Overlap on ${targetTrack.name} → Auto new layer • ${formatTimelineClock(drag.previewStartUs)}"
                targetTrack != null && targetTrack.id != drag.sourceTrackId ->
                    "Move to ${targetTrack.name} • ${formatTimelineClock(drag.previewStartUs)}"
                targetTrack != null ->
                    "↑↓ Change lane • ←→ ${formatTimelineClock(drag.previewStartUs)}"
                else -> "Move ↑↓ lane • ←→ ${formatTimelineClock(drag.previewStartUs)}"
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                shadowElevation = 0.dp,
                border = BorderStroke(1.dp, KimoDesign.colors.info.copy(alpha = 0.72f)),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .zIndex(98f)
                    .fillMaxWidth()
                    .testTag("timeline_drag_feedback_pill")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    if (drag.previewModel != null) {
                        AsyncImage(
                            model = drag.previewModel,
                            contentDescription = drag.clipLabel,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(22.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )
                    }
                    Text(
                        text = targetLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = KimoDesign.colors.info,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        // Marker rename / color / type / delete dialog triggered by long-pressing any ruler flag
        editingMarker?.let { marker ->
            StudioMarkerEditDialog(
                marker = marker,
                hapticsEnabled = hapticsEnabled,
                onSave = { label, colorHex, type ->
                    onUpdateMarker?.invoke(marker.id, label, colorHex, type)
                    editingMarker = null
                },
                onDelete = {
                    onDeleteMarker?.invoke(marker.id)
                    editingMarker = null
                },
                onDismiss = { editingMarker = null }
            )
        }
    }
}

@Composable
private fun CompactTrackHeaderBadge(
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
    onToggleMute: () -> Unit
) {
    val view = LocalView.current
    val accent = trackAccentColor(track.type)
    // Minimalist monochrome icon-only track gutter matching reference screenshots
    val rowBg = if (isHighlighted || isExpanded) Color(0xFF1A1D24) else Color(0xFF14161B)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .height(rowHeight)
            .background(rowBg)
            .clickable {
                KimoHaptics.performSnapTick(view, hapticsEnabled)
                onSelectTrack()
            }
            .testTag("track_header_${track.id}")
    ) {
        if (track.type.isAudioTrack || track.type == TrackType.VIDEO) {
            Icon(
                imageVector = if (track.muted) AudioIcons.VolumeMute else AudioIcons.VolumeOn,
                contentDescription = "Toggle ${track.name} mute",
                tint = if (track.muted) Color.White.copy(alpha = 0.42f) else Color.White.copy(alpha = 0.78f),
                modifier = Modifier
                    .size(18.dp)
                    .clickable {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onToggleMute()
                    }
                    .testTag("track_mute_${track.id}")
            )
        } else {
            Icon(
                imageVector = if (track.visible) EditorIcons.Visible else EditorIcons.Hidden,
                contentDescription = "Toggle ${track.name} visibility",
                tint = if (!track.visible) Color.White.copy(alpha = 0.34f) else Color.White.copy(alpha = 0.78f),
                modifier = Modifier
                    .size(18.dp)
                    .clickable {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onToggleVis()
                    }
                    .testTag("track_vis_${track.id}")
            )
        }
    }
}

@Composable
private fun TimelineTrackRow(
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

    // Flat full-bleed track lane matching reference screenshots (no outer card frame or Cover gap)
    Box(
        modifier = modifier
            .width(canvasWidth)
            .height(rowHeight)
            .background(
                when {
                    isDropHighlighted -> KimoDesign.colors.info.copy(alpha = 0.16f)
                    isExpanded -> Color(0xFF171A21)
                    else -> Color(0xFF13151B)
                }
            )
            .pointerInput(track.id) {
                detectTapGestures(onTap = { onClearSelection() })
            }
            .padding(vertical = 2.dp)
    ) {
            // Crisp Cover Card placed directly to the left of 0.0s on the primary video track
            if (showCoverSlot) {
                val coverWidthDp = 46.dp
                val coverOffsetDp = (leadOffsetDp - coverWidthDp - 6.dp).coerceAtLeast(4.dp)
                Surface(
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onOpenCoverOptions()
                    },
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFF1B1F2A),
                    border = BorderStroke(0.9.dp, Color.White.copy(alpha = 0.24f)),
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .offset(x = coverOffsetDp)
                        .width(coverWidthDp)
                        .height((rowHeight - 6.dp).coerceAtLeast(36.dp))
                        .testTag("timeline_cover_card")
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        if (coverPreviewModel != null) {
                            AsyncImage(
                                model = coverPreviewModel,
                                contentDescription = "Edit video cover",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color(0xFF202532)),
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

            track.clips.forEachIndexed { index, clip ->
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
                    val widthDp = (pxPerSecDp * (clipDurUs / 1_000_000f)).coerceAtLeast(66.dp)
                    val thumbs = thumbnailsByAssetId[clip.assetId].orEmpty()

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
                        clipCount = track.clips.size,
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

            // Crisp Edits-style transition junction pills ([|]) between adjacent video clips
            if (track.type == TrackType.VIDEO && !track.locked && onOpenTransitionForClip != null && track.clips.size > 1) {
                track.clips.forEachIndexed { index, clip ->
                    if (index > 0) {
                        val junctionDp = leadOffsetDp + pxPerSecDp * (clip.timelineStartUs / 1_000_000f)
                        val hasTransition = clip.inTransition.type != "none"
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .offset(x = (junctionDp - 14.dp).coerceAtLeast(0.dp))
                                .width(28.dp)
                                .height(44.dp)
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
                                        tint = if (hasTransition) MaterialTheme.colorScheme.onPrimary else Color(0xFF101318),
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Crisp white (+) Button at the end of the primary video track (matching reference screenshots)
            if (!track.locked && track.type == TrackType.VIDEO) {
                Surface(
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onAddInlineClick()
                    },
                    shape = RoundedCornerShape(9.dp),
                    color = Color.White,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .offset(x = inlineAddOffsetDp)
                        .size(34.dp)
                        .testTag("timeline_add_inline_${track.id}")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = AppIcons.Add,
                            contentDescription = "Add inline to ${track.name}",
                            tint = Color(0xFF101318),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
    }
}

@Composable
private fun TimelineDraggableClipItem(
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
    val context = LocalContext.current
    val density = LocalDensity.current
    val baseOffsetPx = with(density) { offsetX.toPx() }
    val baseWidthPx = with(density) { widthDp.toPx() }
    val minTrimWidthPx = with(density) { 42.dp.toPx() }
    val latestClipStartUs by rememberUpdatedState(clip.timelineStartUs)
    val latestRowIndex by rememberUpdatedState(rowIndex)
    val latestTotalRows by rememberUpdatedState(totalRows)
    val latestRowHeightsPx by rememberUpdatedState(rowHeightsPx)
    val latestRowSpacingPx by rememberUpdatedState(rowSpacingPx)
    val latestPxPerSec by rememberUpdatedState(pxPerSecPx)
    val latestTrackLocked by rememberUpdatedState(trackLocked)
    val latestIsSelected by rememberUpdatedState(isSelected)
    val latestIsEnvelopeMode by rememberUpdatedState(isAudioEnvelopeEditMode)
    val latestTrimMode by rememberUpdatedState(trimMode)
    val latestMultiSelectMode by rememberUpdatedState(isCompoundMultiSelectMode)
    val latestIsCompoundClip by rememberUpdatedState(clip.compoundSpecId != null)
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

    // Real-time 60fps visual feedback while dragging left/right trim handles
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
            // Keyed ONLY on clip.id so calling onEnsureSelected() on drag start NEVER cancels this coroutine mid-drag!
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
            // Instant Live Asset Preview per media/track type
            val validThumbs = remember(thumbnailPaths) {
                thumbnailPaths.map { File(it) }.filter { it.exists() && it.length() > 0L }
            }
            val directVisualModel: Any? = remember(asset?.localPath, asset?.uri, asset?.mediaType) {
                if (asset == null || asset.mediaType == MediaType.AUDIO) null
                else asset.localPath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
                    ?: asset.uri.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
            }

            when {
                clip.doodleSpec != null && clip.doodleSpec.strokes.isNotEmpty() -> {
                    // Crisp miniature doodle stroke preview on timeline clip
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
                    // Subtle checkerboard backdrop for Cutouts, stickers, and transparent overlays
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
                                            size = androidx.compose.ui.geometry.Size(cell, cell)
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
                                    val thumbModel = remember(validThumbs[thumbIdx].absolutePath) {
                                        ImageRequest.Builder(context)
                                            .data(validThumbs[thumbIdx])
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
                            val thumbModel = remember(validThumbs[thumbIdx].absolutePath) {
                                ImageRequest.Builder(context)
                                    .data(validThumbs[thumbIdx])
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
                                val top = size.height - h
                                drawLine(
                                    color = Color.White.copy(alpha = 0.34f),
                                    start = Offset(x, top),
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

            // Embedded Meta Edits purple waveform band along bottom 22% of Video track clips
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
                            (0.28f + 0.58f * kotlin.math.abs(kotlin.math.sin((i * 0.72f).toDouble())).toFloat())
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

            // Interactive On-Clip Audio Volume Envelope Rubber-Band (passive curve whenever VOLUME keyframes exist,
            // interactive touch-drag dots when Envelope edit mode is ON and clip is selected)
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

            // Sleek REV / FREEZE / COMPOUND micro-badges along top-left corner of clip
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

            // Multi-select checkmark indicator in top-right corner when Compound Multi-Select is active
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

            // Inline radial progress ring overlay while background hardware reverse is encoding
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

            // Reorder arrows container kept intact for expanded selected clips
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = if (isSelected && isTrackExpanded) 16.dp else 6.dp, vertical = 3.dp)
            ) {

                // Quick inline swap arrows when expanded, selected, and track has multiple clips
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

            // Beat Sync marker ticks along bottom edge of clip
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

            // OpenMotion Keyframe Diamond Markers (isolated playhead reader so clips without keyframes never recompose!)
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

            // Left & Right Trim Handles when Expanded & Selected (generous 28dp touch capture + live 60fps edge feedback!)
            if (isTrackExpanded && isSelected && !trackLocked && !isDragging) {
                val leftHandleWidth by animateDpAsState(
                    targetValue = if (isTrimmingLeft) 18.dp else 14.dp,
                    animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMedium),
                    label = "trim_left_width_${clip.id}"
                )
                val leftGripHeight by animateDpAsState(
                    targetValue = if (isTrimmingLeft) 26.dp else 20.dp,
                    animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMedium),
                    label = "trim_left_grip_${clip.id}"
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .width(28.dp)
                        .fillMaxHeight()
                        .pointerInput(clip.id, pxPerSecPx) {
                            var lastTrimSnapLineUs: Long? = null
                            detectHorizontalDragGestures(
                                onDragStart = {
                                    isTrimmingLeft = true
                                    liveLeftTrimPx = 0f
                                    lastTrimSnapLineUs = null
                                    latestOnScrubStart()
                                    KimoHaptics.performDragStart(view, hapticsEnabled)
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
                                    lastTrimSnapLineUs = null
                                    latestOnSnapChanged(null)
                                    latestOnScrubEnd(settledUs)
                                    if (snappedDeltaUs != 0L) latestOnTrimStart(snappedDeltaUs)
                                },
                                onDragCancel = {
                                    isTrimmingLeft = false
                                    liveLeftTrimPx = 0f
                                    lastTrimSnapLineUs = null
                                    latestOnSnapChanged(null)
                                    latestOnScrubEnd(latestClipStartUs)
                                },
                                onHorizontalDrag = { change, dragAmount ->
                                    change.consume()
                                    liveLeftTrimPx += dragAmount
                                    val previewDeltaUs = ((liveLeftTrimPx / latestPxPerSec) * 1_000_000f).toLong()
                                    val rawEdgeUs = (latestClipStartUs + previewDeltaUs)
                                        .coerceIn(0L, (latestClipStartUs + clipDurUs - 100_000L).coerceAtLeast(0L))
                                    val snappedEdgeUs = if (latestSnapEnabled) {
                                        val thr = computeMagneticSnapThresholdUs(latestPxPerSec, density.density)
                                        val snap = snapEdgeMagneticallyUs(rawEdgeUs, latestSnapTargetsProvider(), thr)
                                        if (snap.snapLineUs != lastTrimSnapLineUs) {
                                            lastTrimSnapLineUs = snap.snapLineUs
                                            latestOnSnapChanged(snap.snapLineUs)
                                            if (snap.didSnap) KimoHaptics.performSnapTick(view, hapticsEnabled)
                                        }
                                        snap.snappedUs.coerceIn(0L, (latestClipStartUs + clipDurUs - 100_000L).coerceAtLeast(0L))
                                    } else rawEdgeUs
                                    latestOnScrubToUs(snappedEdgeUs)
                                }
                            )
                        }
                        .testTag("trim_handle_left_${clip.id}"),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Box(
                        modifier = Modifier
                            .width(leftHandleWidth)
                            .fillMaxHeight()
                            .background(laneAccent),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .width(if (isTrimmingLeft) 3.dp else 2.5.dp)
                                .height(leftGripHeight)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surface)
                        )
                    }
                }

                val rightHandleWidth by animateDpAsState(
                    targetValue = if (isTrimmingRight) 18.dp else 14.dp,
                    animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMedium),
                    label = "trim_right_width_${clip.id}"
                )
                val rightGripHeight by animateDpAsState(
                    targetValue = if (isTrimmingRight) 26.dp else 20.dp,
                    animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMedium),
                    label = "trim_right_grip_${clip.id}"
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .width(28.dp)
                        .fillMaxHeight()
                        .pointerInput(clip.id, pxPerSecPx) {
                            var lastRightTrimSnapLineUs: Long? = null
                            detectHorizontalDragGestures(
                                onDragStart = {
                                    isTrimmingRight = true
                                    liveRightTrimPx = 0f
                                    lastRightTrimSnapLineUs = null
                                    latestOnScrubStart()
                                    KimoHaptics.performDragStart(view, hapticsEnabled)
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
                                    lastRightTrimSnapLineUs = null
                                    latestOnSnapChanged(null)
                                    latestOnScrubEnd(settledUs)
                                    if (snappedDeltaUs != 0L) latestOnTrimEnd(snappedDeltaUs)
                                },
                                onDragCancel = {
                                    isTrimmingRight = false
                                    liveRightTrimPx = 0f
                                    lastRightTrimSnapLineUs = null
                                    latestOnSnapChanged(null)
                                    latestOnScrubEnd(latestClipStartUs + clipDurUs)
                                },
                                onHorizontalDrag = { change, dragAmount ->
                                    change.consume()
                                    liveRightTrimPx += dragAmount
                                    val previewDeltaUs = ((liveRightTrimPx / latestPxPerSec) * 1_000_000f).toLong()
                                    val rawEdgeUs = (latestClipStartUs + clipDurUs + previewDeltaUs)
                                        .coerceAtLeast(latestClipStartUs + 100_000L)
                                    val snappedEdgeUs = if (latestSnapEnabled) {
                                        val thr = computeMagneticSnapThresholdUs(latestPxPerSec, density.density)
                                        val snap = snapEdgeMagneticallyUs(rawEdgeUs, latestSnapTargetsProvider(), thr)
                                        if (snap.snapLineUs != lastRightTrimSnapLineUs) {
                                            lastRightTrimSnapLineUs = snap.snapLineUs
                                            latestOnSnapChanged(snap.snapLineUs)
                                            if (snap.didSnap) KimoHaptics.performSnapTick(view, hapticsEnabled)
                                        }
                                        snap.snappedUs.coerceAtLeast(latestClipStartUs + 100_000L)
                                    } else rawEdgeUs
                                    latestOnScrubToUs(snappedEdgeUs)
                                }
                            )
                        }
                        .testTag("trim_handle_right_${clip.id}"),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    Box(
                        modifier = Modifier
                            .width(rightHandleWidth)
                            .fillMaxHeight()
                            .background(laneAccent),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .width(if (isTrimmingRight) 3.dp else 2.5.dp)
                                .height(rightGripHeight)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surface)
                        )
                    }
                }
            }
        }
    }
}

private fun formatTimelineClock(timeUs: Long): String {
    val totalMs = (timeUs / 1000L).coerceAtLeast(0L)
    val mins = totalMs / 60_000L
    val secs = (totalMs % 60_000L) / 1000L
    val tenths = (totalMs % 1000L) / 100L
    return String.format("%02d:%02d.%01d", mins, secs, tenths)
}
