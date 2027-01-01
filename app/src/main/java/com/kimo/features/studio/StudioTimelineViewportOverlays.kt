package com.kimo.features.studio

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.kimo.core.model.TimelineMarker
import com.kimo.design.components.StudioOdometerText
import com.kimo.design.tokens.KimoHaptics
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
internal fun StudioTimelinePrecisionRulerOverlay(
    state: StudioTimelineCoreState,
    callbacks: StudioTimelineHostCallbacks,
    metrics: StudioTimelineOverlayMetrics,
    actions: StudioTimelineOverlayActions,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()
    val primaryColor = MaterialTheme.colorScheme.primary
    val latestZoom by rememberUpdatedState(state.timelineZoom)
    val latestPlayheadUsProvider by rememberUpdatedState(state.playheadUsProvider)
    val latestTotalDurationUs by rememberUpdatedState(state.totalDurationUs)
    val latestPxPerSecPx by rememberUpdatedState(metrics.pxPerSecPx)
    val latestHalfViewportPx by rememberUpdatedState(metrics.halfViewportPx)
    val latestGestureOwner by rememberUpdatedState(metrics.gestureOwner)
    val latestIsLockedFramePrecision by rememberUpdatedState(metrics.isLockedFramePrecision)
    val latestKeyframeTimestampsUs by rememberUpdatedState(metrics.visibleKeyframeTimestampsUs)
    val latestOnAddMarkerAtUs by rememberUpdatedState(callbacks.onAddMarkerAtUs)
    val latestOnSeekToUs by rememberUpdatedState(callbacks.onSeekToUs)
    val latestOnZoomChange by rememberUpdatedState(callbacks.onZoomChange)
    val latestOnScrubStart by rememberUpdatedState(callbacks.onScrubStart)
    val latestOnScrubToUs by rememberUpdatedState(callbacks.onScrubToUs)
    val latestOnScrubEnd by rememberUpdatedState(callbacks.onScrubEnd)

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

    val latestHapticsEnabled by rememberUpdatedState(state.hapticsEnabled)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(32.dp)
            .zIndex(30f)
            .pointerInput(metrics.frameRate) {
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
                        if (latestGestureOwner == TimelineGestureOwner.NONE) {
                            val contentPx = startX - latestHalfViewportPx + metrics.timelineScrollState.value
                            val rawTargetUs = ((contentPx / latestPxPerSecPx.coerceAtLeast(1f)) * 1_000_000f)
                                .toLong()
                                .coerceIn(0L, maxUs)
                            val targetUs = if (latestIsLockedFramePrecision) {
                                snapUsToFrame(rawTargetUs, metrics.frameRate, maxUs)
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
                                KimoHaptics.performConfirm(view, latestHapticsEnabled)
                                latestOnAddMarkerAtUs?.invoke(targetUs)
                            } else {
                                lastRulerTapMs = nowMs
                                lastRulerTapX = startX
                                KimoHaptics.performSnapTick(view, latestHapticsEnabled)
                                latestOnSeekToUs(targetUs)
                            }
                        }
                        return@awaitEachGesture
                    }

                    if (firstMove != null) {
                        if (latestIsLockedFramePrecision) {
                            actions.toggleLockedFramePrecision()
                        }
                        actions.setGestureOwner(TimelineGestureOwner.RULER_DRAG)
                        actions.setRulerZooming(true)
                        val zoomAnchorUs = latestPlayheadUsProvider()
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
                                        KimoHaptics.performSnapTick(view, latestHapticsEnabled)
                                    }
                                    actions.onZoomAnchorRequested(zoomAnchorUs)
                                    latestOnZoomChange(nextZoom)
                                }
                            }
                        } finally {
                            actions.setRulerZooming(false)
                            if (latestGestureOwner == TimelineGestureOwner.RULER_DRAG) {
                                actions.setGestureOwner(TimelineGestureOwner.NONE)
                            }
                        }
                    } else {
                        actions.setGestureOwner(TimelineGestureOwner.POSITION_BAR)
                        actions.setHoldPrecisionExpanded(true)
                        actions.setPlayheadScrubbing(true)
                        latestOnScrubStart()
                        val precisionAnchorUs = snapUsToFrame(latestPlayheadUsProvider(), metrics.frameRate, maxUs)
                        actions.setScrubbingPlayheadUs(precisionAnchorUs)
                        var lastPrecisionUs = precisionAnchorUs
                        var precisionAccumulatedX = 0f
                        var lastX = currentX
                        KimoHaptics.performConfirm(view, latestHapticsEnabled)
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
                                    precisionAccumulatedX -= dx
                                    val deltaFrames = (precisionAccumulatedX / frameStepPx).roundToInt()
                                    val nextFrameUs = stepFramesUs(
                                        anchorUs = precisionAnchorUs,
                                        deltaFrames = deltaFrames,
                                        frameRate = metrics.frameRate,
                                        totalDurationUs = latestTotalDurationUs.coerceAtLeast(0L)
                                    )
                                    if (nextFrameUs != lastPrecisionUs) {
                                        lastPrecisionUs = nextFrameUs
                                        actions.setScrubbingPlayheadUs(nextFrameUs)
                                        KimoHaptics.performSnapTick(view, latestHapticsEnabled)
                                        val hitKeyframe = latestKeyframeTimestampsUs.any { kfUs ->
                                            abs(kfUs - nextFrameUs) <= metrics.frameDurationUs / 2L
                                        }
                                        if (hitKeyframe) {
                                            coroutineScope.launch {
                                                metrics.snapFlashAlpha.snapTo(1f)
                                                metrics.snapFlashAlpha.animateTo(0f, animationSpec = tween(durationMillis = 220))
                                            }
                                        }
                                        latestOnScrubToUs(nextFrameUs)
                                    }
                                }
                            }
                        } finally {
                            val settledUs = actions.getScrubbingPlayheadUs().coerceIn(0L, latestTotalDurationUs.coerceAtLeast(0L))
                            actions.setHoldPrecisionExpanded(false)
                            actions.setPlayheadScrubbing(false)
                            latestOnScrubEnd(settledUs)
                            if (latestGestureOwner == TimelineGestureOwner.POSITION_BAR) {
                                actions.setGestureOwner(TimelineGestureOwner.NONE)
                            }
                        }
                    }
                }
            }
            .testTag("timeline_ruler_scrub")
    ) {
        if (metrics.precisionExpandFraction > 0.05f) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = metrics.precisionExpandFraction }
                    .testTag("timeline_precision_frame_ruler")
            ) {
                val w = size.width
                val h = size.height
                val centerX = w * 0.5f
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
                val pxPerUs = metrics.pxPerSecPx / 1_000_000f
                if (pxPerUs > 0f) {
                    val displayedUs = metrics.displayedPlayheadUsProvider()
                    val halfWindowUs = ((centerX / pxPerUs) + metrics.frameDurationUs * 2L).toLong()
                    val maxUs = state.totalDurationUs.coerceAtLeast(0L)
                    val startFrame = ((displayedUs - halfWindowUs).coerceAtLeast(0L) / metrics.frameDurationUs)
                    val endFrame = ((displayedUs + halfWindowUs).coerceAtMost(maxUs) / metrics.frameDurationUs) + 1L
                    val currentFrameIdx = kotlin.math.round(displayedUs.toDouble() / metrics.frameDurationUs.toDouble()).toLong()

                    for (f in startFrame..endFrame) {
                        val fUs = f * metrics.frameDurationUs
                        if (fUs > maxUs + metrics.frameDurationUs / 2L) break
                        val x = centerX + (fUs - displayedUs) * pxPerUs
                        if (x < -12f || x > w + 12f) continue
                        val frameInSec = (f % metrics.frameRate.toLong()).toInt()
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
                            val label = if (isWholeSec) "${f / metrics.frameRate.toLong()}s" else "F$frameInSec"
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

                    val diamondR = 3.2.dp.toPx()
                    val diamondY = h - 4.5.dp.toPx()
                    for (kfUs in metrics.visibleKeyframeTimestampsUs) {
                        val x = centerX + (kfUs - displayedUs) * pxPerUs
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
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun StudioTimelineMarkerFlagsOverlay(
    markers: List<TimelineMarker>,
    metrics: StudioTimelineOverlayMetrics,
    hapticsEnabled: Boolean,
    onSeekToUs: (Long) -> Unit,
    onEditMarker: (TimelineMarker) -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val scrollState = metrics.timelineScrollState
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .zIndex(35.5f)
    ) {
        val viewportWidthPx = with(density) { metrics.viewportWidthDp.toPx() }
        val flagHalfPx = with(density) { 24.dp.toPx() }
        markers.forEach { marker ->
            key(marker.id) {
                val isVisible by androidx.compose.runtime.remember(
                    marker.timeUs,
                    metrics.halfViewportPx,
                    metrics.pxPerSecPx,
                    viewportWidthPx
                ) {
                    androidx.compose.runtime.derivedStateOf {
                        val xPx = metrics.halfViewportPx +
                            (marker.timeUs / 1_000_000f) * metrics.pxPerSecPx -
                            scrollState.value
                        xPx in -60f..(viewportWidthPx + 60f)
                    }
                }
                if (isVisible) {
                    val flagColor = Color(marker.colorHex)
                    Box(
                        contentAlignment = Alignment.TopStart,
                        modifier = Modifier
                            .offset {
                                val xPx = metrics.halfViewportPx +
                                    (marker.timeUs / 1_000_000f) * metrics.pxPerSecPx -
                                    scrollState.value
                                IntOffset((xPx - flagHalfPx).roundToInt(), 0)
                            }
                            .minimumInteractiveComponentSize()
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .combinedClickable(
                                onClick = {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    onSeekToUs(marker.timeUs)
                                },
                                onLongClick = {
                                    KimoHaptics.performConfirm(view, hapticsEnabled)
                                    onEditMarker(marker)
                                }
                            )
                            .testTag("timeline_marker_flag_${marker.id}")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier
                                .padding(start = 16.dp, top = 8.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(0xD90E1117))
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .rotate(45f)
                                    .clip(RoundedCornerShape(1.5.dp))
                                    .background(flagColor)
                                    .testTag("timeline_marker_flag_diamond_${marker.id}")
                            )
                            if (marker.label.isNotBlank()) {
                                Text(
                                    text = marker.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = flagColor,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.widthIn(max = 112.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun StudioTimelinePlayheadOverlay(
    state: StudioTimelineCoreState,
    callbacks: StudioTimelineHostCallbacks,
    metrics: StudioTimelineOverlayMetrics,
    actions: StudioTimelineOverlayActions,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()
    val latestProject by rememberUpdatedState(state.project)
    val latestSnapEnabled by rememberUpdatedState(state.snapEnabled)
    val latestBeatSnapEnabled by rememberUpdatedState(state.beatSnapEnabled)
    val latestPlayheadUsProvider by rememberUpdatedState(state.playheadUsProvider)
    val latestTotalDurationUs by rememberUpdatedState(state.totalDurationUs)
    val latestPxPerSecPx by rememberUpdatedState(metrics.pxPerSecPx)
    val latestGestureOwner by rememberUpdatedState(metrics.gestureOwner)
    val latestIsLockedFramePrecision by rememberUpdatedState(metrics.isLockedFramePrecision)
    val latestKeyframeTimestampsUs by rememberUpdatedState(metrics.visibleKeyframeTimestampsUs)
    val latestOnScrubStart by rememberUpdatedState(callbacks.onScrubStart)
    val latestOnScrubToUs by rememberUpdatedState(callbacks.onScrubToUs)
    val latestOnScrubEnd by rememberUpdatedState(callbacks.onScrubEnd)
    val latestHapticsEnabled by rememberUpdatedState(state.hapticsEnabled)

    val handleScale by animateFloatAsState(
        targetValue = when {
            metrics.isHoldPrecisionExpanded -> 1.32f
            metrics.isPlayheadScrubbing -> 1.24f
            else -> 1f
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "playhead_handle_scale"
    )
    val playheadAccent = if (metrics.isPlayheadScrubbing || metrics.isFramePrecisionExpanded) {
        MaterialTheme.colorScheme.primary
    } else {
        Color.White
    }

    Box(
        modifier = modifier
            .width(48.dp)
            .fillMaxHeight()
            .zIndex(if (metrics.isPlayheadScrubbing || metrics.isHoldPrecisionExpanded) 37f else 33.5f)
            .graphicsLayer {
                alpha = if (metrics.gestureOwner == TimelineGestureOwner.RULER_DRAG) 0.42f else 1f
            }
    ) {
        Box(
            contentAlignment = Alignment.TopCenter,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 18.dp)
                .width(12.dp)
                .fillMaxHeight()
        ) {
            val seamGlowAlpha = maxOf(
                metrics.snapFlashAlpha.value * 0.78f,
                metrics.splitFlashAlpha.value,
                if (metrics.isHoldPrecisionExpanded) 0.35f else 0f
            )
            if (seamGlowAlpha > 0.01f) {
                Box(
                    modifier = Modifier
                        .width(if (metrics.splitFlashAlpha.value > 0.05f) 7.dp else 5.dp)
                        .fillMaxHeight()
                        .graphicsLayer { alpha = seamGlowAlpha }
                        .background(
                            brush = Brush.horizontalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    if (metrics.splitFlashAlpha.value > 0.05f) Color.White else MaterialTheme.colorScheme.primary,
                                    Color.Transparent
                                )
                            )
                        )
                )
            }
            Box(
                modifier = Modifier
                    .width(if (metrics.isPlayheadScrubbing || metrics.isFramePrecisionExpanded) 2.5.dp else 2.dp)
                    .fillMaxHeight()
                    .background(playheadAccent)
            )
        }
        Box(
            contentAlignment = Alignment.TopCenter,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .size(48.dp)
                .padding(top = 10.dp)
                .pointerInput(metrics.frameRate) {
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
                        actions.setGestureOwner(TimelineGestureOwner.POSITION_BAR)
                        actions.setPlayheadScrubbing(true)
                        latestOnScrubStart()

                        var lastX = firstMove?.position?.x ?: currentX
                        var lastSnappedBoundaryUs = Long.MIN_VALUE
                        val initialPlayheadUs = latestPlayheadUsProvider()
                        var rawScrubUs = initialPlayheadUs
                        val precisionAnchorUs = snapUsToFrame(initialPlayheadUs, metrics.frameRate, maxUs)
                        var lastPrecisionUs = precisionAnchorUs
                        var precisionAccumulatedX = 0f
                        val cachedSnapTargets = when {
                            precisionMode -> emptyList()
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

                        if (precisionMode) {
                            actions.setHoldPrecisionExpanded(true)
                            actions.setScrubbingPlayheadUs(precisionAnchorUs)
                            KimoHaptics.performConfirm(view, latestHapticsEnabled)
                            latestOnScrubToUs(precisionAnchorUs)
                        } else {
                            actions.setScrubbingPlayheadUs(initialPlayheadUs)
                            KimoHaptics.performSnapTick(view, latestHapticsEnabled)
                            firstMove.consume()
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
                                            frameRate = metrics.frameRate,
                                            totalDurationUs = currentMaxUs
                                        )
                                        if (nextFrameUs != lastPrecisionUs) {
                                            lastPrecisionUs = nextFrameUs
                                            actions.setScrubbingPlayheadUs(nextFrameUs)
                                            KimoHaptics.performSnapTick(view, latestHapticsEnabled)
                                            val hitKeyframe = latestKeyframeTimestampsUs.any { kfUs ->
                                                abs(kfUs - nextFrameUs) <= metrics.frameDurationUs / 2L
                                            }
                                            if (hitKeyframe) {
                                                coroutineScope.launch {
                                                    metrics.snapFlashAlpha.snapTo(1f)
                                                    metrics.snapFlashAlpha.animateTo(0f, animationSpec = tween(durationMillis = 220))
                                                }
                                            }
                                            latestOnScrubToUs(nextFrameUs)
                                        }
                                    } else {
                                        val deltaUs = ((dx / latestPxPerSecPx.coerceAtLeast(1f)) * 1_000_000f).toLong()
                                        rawScrubUs = (rawScrubUs + deltaUs).coerceIn(0L, currentMaxUs)
                                        val snapThresholdUs = computeMagneticSnapThresholdUs(latestPxPerSecPx, density.density)
                                        val snapResult = if ((latestSnapEnabled || latestBeatSnapEnabled) && cachedSnapTargets.isNotEmpty()) {
                                            snapEdgeMagneticallyUs(rawScrubUs, cachedSnapTargets, snapThresholdUs)
                                        } else {
                                            MagneticSnapResult(rawScrubUs, null, false)
                                        }
                                        val snappedUs = if (snapResult.didSnap) snapResult.snappedUs else null
                                        val resolvedUs = (snappedUs ?: rawScrubUs).coerceIn(0L, currentMaxUs)
                                        if (snappedUs != null && snappedUs != lastSnappedBoundaryUs) {
                                            lastSnappedBoundaryUs = snappedUs
                                            KimoHaptics.performSnapTick(view, latestHapticsEnabled)
                                            coroutineScope.launch {
                                                metrics.snapFlashAlpha.snapTo(1f)
                                                metrics.snapFlashAlpha.animateTo(0f, animationSpec = tween(durationMillis = 240))
                                            }
                                        } else if (snappedUs == null) {
                                            lastSnappedBoundaryUs = Long.MIN_VALUE
                                        }
                                        actions.setScrubbingPlayheadUs(resolvedUs)
                                        latestOnScrubToUs(resolvedUs)
                                        val targetScroll = playheadUsToScrollPx(resolvedUs, latestPxPerSecPx)
                                            .coerceIn(0, metrics.timelineScrollState.maxValue.coerceAtLeast(0))
                                        val scrollDelta = (targetScroll - metrics.timelineScrollState.value).toFloat()
                                        if (abs(scrollDelta) >= 1f) {
                                            actions.onResetProgrammaticScroll(1)
                                            try {
                                                metrics.timelineScrollState.dispatchRawDelta(scrollDelta)
                                            } finally {
                                                actions.onResetProgrammaticScroll(-1)
                                            }
                                        }
                                    }
                                }
                            }
                        } finally {
                            val settledUs = actions.getScrubbingPlayheadUs().coerceIn(0L, latestTotalDurationUs.coerceAtLeast(0L))
                            actions.setHoldPrecisionExpanded(false)
                            actions.setPlayheadScrubbing(false)
                            latestOnScrubEnd(settledUs)
                            if (latestGestureOwner == TimelineGestureOwner.POSITION_BAR) {
                                actions.setGestureOwner(TimelineGestureOwner.NONE)
                            }
                        }
                    }
                }
                .testTag("timeline_playhead_handle")
        ) {
            val dotWidth by animateDpAsState(
                targetValue = when {
                    metrics.isHoldPrecisionExpanded -> 18.dp
                    metrics.isPlayheadScrubbing -> 14.dp
                    metrics.isFramePrecisionExpanded -> 12.dp
                    else -> 8.dp
                },
                animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
                label = "playhead_dot_width"
            )
            val dotHeight by animateDpAsState(
                targetValue = when {
                    metrics.isHoldPrecisionExpanded -> 9.dp
                    metrics.isPlayheadScrubbing -> 8.dp
                    metrics.isFramePrecisionExpanded -> 6.dp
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
                    .size(width = dotWidth, height = dotHeight)
                    .clip(CircleShape)
                    .background(playheadAccent)
            )
        }
    }
}

@Composable
internal fun StudioTimelineScrubOdometerBadge(
    displayedPlayheadUsProvider: () -> Long,
    frameRate: Int,
    isFramePrecisionExpanded: Boolean,
    modifier: Modifier = Modifier
) {
    val displayedPlayheadUs = displayedPlayheadUsProvider()
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primary,
        shadowElevation = 4.dp,
        modifier = modifier
            .padding(top = 34.dp)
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
