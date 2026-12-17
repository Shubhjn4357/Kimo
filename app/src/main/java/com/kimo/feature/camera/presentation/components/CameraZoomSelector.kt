package com.kimo.feature.camera.presentation.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kimo.design.components.StudioOdometerText
import com.kimo.design.tokens.JetBrainsMonoFontFamily
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoPalette
import com.kimo.feature.camera.domain.model.CameraZoomStop
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Single radial tick on the circular "Big D" zoom dial, aligned mathematically with numeric zoom stops.
 */
data class ZoomDialTick(
    val zoomRatio: Float,
    val normalizedPos: Float,
    val isMajor: Boolean
)

/**
 * Maps optical zoom ratio to 35mm-equivalent focal length where 1x = 24mm and 0.6x = 14mm
 * (and 0.5x = 12mm, 2x = 48mm, 3x = 72mm, 5x = 120mm).
 */
fun zoomRatioToFocalMm(zoomRatio: Float): Int =
    (zoomRatio * 24f).roundToInt().coerceAtLeast(10)

/**
 * Shared logarithmic zoom normalization mapping [minZoom..maxZoom] -> [0f..1f].
 * Used identically by radial tick placement, numeric stop labels, and gesture delta math.
 */
fun zoomRatioToNormalized(zoom: Float, minZoom: Float, maxZoom: Float): Float {
    val safeMin = minZoom.coerceAtLeast(0.1f)
    val safeMax = maxZoom.coerceAtLeast(safeMin + 0.1f)
    val logMin = ln(safeMin.toDouble())
    val logMax = ln(safeMax.toDouble())
    val clamped = zoom.coerceIn(safeMin, safeMax).toDouble()
    return ((ln(clamped) - logMin) / (logMax - logMin).coerceAtLeast(0.0001)).toFloat().coerceIn(0f, 1f)
}

/**
 * Generates radial dial ticks whose major ticks sit at the EXACT logarithmic angle of every optical
 * zoom stop (`0.5x`, `1x`, `2x`, `3x`, `5x`, etc.) with clean evenly subdivided minor ticks between stops.
 */
fun buildAlignedZoomDialTicks(
    minZoom: Float,
    maxZoom: Float,
    opticalStops: List<Float>
): List<ZoomDialTick> {
    val safeMin = minZoom.coerceAtLeast(0.1f)
    val safeMax = maxZoom.coerceAtLeast(safeMin + 0.1f)
    val anchors = buildList {
        add(safeMin)
        opticalStops.forEach { stop ->
            if (stop in safeMin..safeMax) add(stop)
        }
        add(safeMax)
    }.sorted().fold(mutableListOf<Float>()) { acc, z ->
        if (acc.isEmpty() || abs(acc.last() - z) > 0.03f) {
            acc.add(z)
        }
        acc
    }

    val stopSet = opticalStops.filter { it in safeMin..safeMax }
    val ticks = mutableListOf<ZoomDialTick>()
    anchors.forEachIndexed { idx, anchor ->
        val norm = zoomRatioToNormalized(anchor, safeMin, safeMax)
        val isStop = stopSet.any { abs(it - anchor) <= 0.04f } || idx == 0 || idx == anchors.lastIndex
        ticks += ZoomDialTick(zoomRatio = anchor, normalizedPos = norm, isMajor = isStop)

        if (idx < anchors.lastIndex) {
            val nextAnchor = anchors[idx + 1]
            val nextNorm = zoomRatioToNormalized(nextAnchor, safeMin, safeMax)
            val normSpan = (nextNorm - norm).coerceAtLeast(0f)
            val subDivisions = (normSpan * 36f).roundToInt().coerceIn(3, 10)
            for (s in 1 until subDivisions) {
                val frac = s.toFloat() / subDivisions.toFloat()
                val subNorm = norm + normSpan * frac
                val logMin = ln(safeMin.toDouble())
                val logMax = ln(safeMax.toDouble())
                val subZoom = exp(logMin + subNorm * (logMax - logMin)).toFloat()
                ticks += ZoomDialTick(zoomRatio = subZoom, normalizedPos = subNorm, isMajor = false)
            }
        }
    }
    return ticks
}

/**
 * Concentric Curved Zoom Crescent Pill & Smooth Big "D" Semicircular Radial Zoom Wheel:
 * - Collapsed state hugs the top outline of the circular capture button concentrically with zero
 *   internal divider lines, crisp white tangentially tilted active pill, and smooth tap selection.
 * - Long-press or horizontal drag expands cleanly into a clipped concentric semicircular radial
 *   dial with mathematically stop-aligned ticks, 35mm focal labels, and zero overflow artifacts.
 */
@Composable
fun CameraZoomSelector(
    stops: List<CameraZoomStop>,
    currentZoom: Float,
    minZoom: Float = stops.minOfOrNull { it.ratio } ?: 1.0f,
    maxZoom: Float = stops.maxOfOrNull { it.ratio } ?: 5.0f,
    hapticsEnabled: Boolean,
    onSelectZoom: (Float) -> Unit,
    onAnimateZoomTo: (Float) -> Unit = onSelectZoom,
    modifier: Modifier = Modifier
) {
    if (stops.isEmpty()) return
    val view = LocalView.current

    var dialExpanded by remember { mutableStateOf(false) }
    var isDragging by remember { mutableStateOf(false) }
    var lastInteractionMs by remember { mutableLongStateOf(0L) }
    var activeZoom by remember { mutableFloatStateOf(currentZoom) }

    val safeMin = minZoom.coerceAtLeast(0.1f)
    val safeMax = maxZoom.coerceAtLeast(safeMin + 0.5f)
    var containerWidthPx by remember { mutableFloatStateOf(360f) }
    val latestOnSelectZoom by rememberUpdatedState(onSelectZoom)
    val latestOnAnimateZoom by rememberUpdatedState(onAnimateZoomTo)
    val latestStops by rememberUpdatedState(stops)
    val latestHaptics by rememberUpdatedState(hapticsEnabled)

    LaunchedEffect(currentZoom, isDragging) {
        if (!isDragging) {
            activeZoom = currentZoom.coerceIn(safeMin, safeMax)
        }
    }

    // Auto-collapse radial zoom wheel cleanly after idle (never while finger is actively dragging)
    LaunchedEffect(dialExpanded, isDragging, lastInteractionMs) {
        if (dialExpanded && !isDragging) {
            delay(2000L)
            dialExpanded = false
        }
    }

    val displayedZoom by animateFloatAsState(
        targetValue = activeZoom,
        animationSpec = if (isDragging) {
            spring(dampingRatio = 1f, stiffness = 2400f)
        } else {
            spring(dampingRatio = 0.86f, stiffness = 420f)
        },
        label = "zoom_visual_ratio"
    )

    val expandProgress by animateFloatAsState(
        targetValue = if (dialExpanded) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 460f),
        label = "zoom_dial_expand"
    )
    val containerHeight by animateDpAsState(
        targetValue = if (dialExpanded) 156.dp else 58.dp,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 460f),
        label = "zoom_container_height"
    )

    fun applyContinuousZoomDelta(dragDxPx: Float) {
        lastInteractionMs = System.currentTimeMillis()
        val logMin = ln(safeMin.toDouble())
        val logMax = ln(safeMax.toDouble())
        val currentLog = ln(activeZoom.coerceIn(safeMin, safeMax).toDouble())
        val norm = ((currentLog - logMin) / (logMax - logMin).coerceAtLeast(0.01)).toFloat()
        val normalizedSpanPx = (containerWidthPx * 0.78f).coerceAtLeast(220f)
        val nextNorm = (norm - dragDxPx / normalizedSpanPx).coerceIn(0f, 1f)
        val rawNextZoom = exp(logMin + nextNorm * (logMax - logMin)).toFloat().coerceIn(safeMin, safeMax)

        val crossedStop = latestStops.firstOrNull { stop ->
            (activeZoom < stop.ratio && rawNextZoom >= stop.ratio) ||
                (activeZoom > stop.ratio && rawNextZoom <= stop.ratio)
        }
        val crossedWideThreshold = (activeZoom < 0.92f && rawNextZoom >= 0.92f) ||
            (activeZoom >= 0.92f && rawNextZoom < 0.92f)
        val prevStep = (activeZoom * 10f).roundToInt()
        val nextStep = (rawNextZoom * 10f).roundToInt()
        activeZoom = rawNextZoom

        if ((crossedStop != null && crossedStop.isOpticalEquivalent) || crossedWideThreshold) {
            KimoHaptics.performConfirm(view, latestHaptics)
        } else if (crossedStop != null) {
            KimoHaptics.performSegmentSelect(view, latestHaptics)
        } else if (prevStep != nextStep) {
            KimoHaptics.performSnapTick(view, latestHaptics)
        }
        latestOnSelectZoom(rawNextZoom)
    }

    // Single persistent outer Box owns pointerInput — NEVER cancelled when dial expands!
    Box(
        contentAlignment = Alignment.BottomCenter,
        modifier = modifier
            .fillMaxWidth()
            .height(containerHeight)
            .onSizeChanged { size ->
                if (size.width > 0) containerWidthPx = size.width.toFloat()
            }
            .pointerInput(safeMin, safeMax) {
                detectDragGesturesAfterLongPress(
                    onDragStart = {
                        isDragging = true
                        dialExpanded = true
                        lastInteractionMs = System.currentTimeMillis()
                        KimoHaptics.performConfirm(view, latestHaptics)
                    },
                    onDragEnd = {
                        isDragging = false
                        lastInteractionMs = System.currentTimeMillis()
                    },
                    onDragCancel = {
                        isDragging = false
                        lastInteractionMs = System.currentTimeMillis()
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        applyContinuousZoomDelta(dragAmount.x)
                    }
                )
            }
            .pointerInput(safeMin, safeMax) {
                detectHorizontalDragGestures(
                    onDragStart = {
                        isDragging = true
                        dialExpanded = true
                        lastInteractionMs = System.currentTimeMillis()
                    },
                    onDragEnd = {
                        isDragging = false
                        lastInteractionMs = System.currentTimeMillis()
                    },
                    onDragCancel = {
                        isDragging = false
                        lastInteractionMs = System.currentTimeMillis()
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        applyContinuousZoomDelta(dragAmount)
                    }
                )
            }
            .testTag("camera_zoom_selector")
    ) {
        // Layer 1: Concentric Curved Crescent Zoom Pill & Curved Number Line hugging the circular capture button
        if (expandProgress < 0.98f) {
            val closestStop = stops.minByOrNull { abs(it.ratio - displayedZoom) }
            val textShadow = remember {
                Shadow(
                    color = Color.Black.copy(alpha = 0.72f),
                    offset = Offset(0f, 1f),
                    blurRadius = 3f
                )
            }
            val basePillStyle = MaterialTheme.typography.labelSmall
            val selectedPillTextStyle = remember(basePillStyle, textShadow) {
                basePillStyle.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontFeatureSettings = "tnum",
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    lineHeight = 12.sp,
                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                    lineHeightStyle = LineHeightStyle(
                        alignment = LineHeightStyle.Alignment.Center,
                        trim = LineHeightStyle.Trim.Both
                    ),
                    shadow = textShadow
                )
            }
            val unselectedPillTextStyle = remember(basePillStyle, textShadow) {
                basePillStyle.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontFeatureSettings = "tnum",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 12.sp,
                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                    lineHeightStyle = LineHeightStyle(
                        alignment = LineHeightStyle.Alignment.Center,
                        trim = LineHeightStyle.Trim.Both
                    ),
                    shadow = textShadow
                )
            }

            val pillWidthDp = (stops.size * 40 + 28).coerceIn(136, 268).dp
            val frostedFillBrush = remember {
                Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.22f),
                        Color.White.copy(alpha = 0.10f),
                        Color.White.copy(alpha = 0.16f)
                    )
                )
            }
            val frostedRimBrush = remember {
                Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.56f),
                        Color.White.copy(alpha = 0.16f)
                    )
                )
            }
            val frostedActivePillBrush = remember {
                Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.30f),
                        Color.White.copy(alpha = 0.15f),
                        Color.White.copy(alpha = 0.22f)
                    )
                )
            }
            val frostedActiveGoldBorder = remember {
                Brush.verticalGradient(
                    colors = listOf(
                        KimoPalette.FocusGold.copy(alpha = 0.96f),
                        Color.White.copy(alpha = 0.42f)
                    )
                )
            }
            BoxWithConstraints(
                contentAlignment = Alignment.TopCenter,
                modifier = Modifier
                    .width(pillWidthDp)
                    .height(58.dp)
                    .graphicsLayer {
                        val inv = 1f - expandProgress
                        alpha = inv
                        scaleX = 0.90f + 0.10f * inv
                        scaleY = 0.90f + 0.10f * inv
                    }
                    .testTag("camera_zoom_curved_pill")
            ) {
                val density = LocalDensity.current
                val wPx = with(density) { maxWidth.toPx() }
                // Concentric arc with generous chord spacing so pills never overlap or clip
                val arcRadiusPx = with(density) { 180.dp.toPx() }
                val crestYPx = with(density) { 18.dp.toPx() }
                val centerX = wPx / 2f
                val centerY = crestYPx + arcRadiusPx
                val stepDeg = when {
                    stops.size <= 2 -> 16.5f
                    stops.size == 3 -> 15.5f
                    stops.size == 4 -> 14.5f
                    else -> 13.5f
                }
                val midIdx = (stops.size - 1) / 2f
                val totalSweepDeg = ((stops.size - 1).coerceAtLeast(1) * stepDeg) + 12.5f
                val startAngleDeg = 270f - totalSweepDeg / 2f

                // Frosted curved crescent pill track + curved number-line micro-ticks
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val bandStrokePx = 30.dp.toPx()
                    val topLeft = Offset(centerX - arcRadiusPx, centerY - arcRadiusPx)
                    val arcSize = Size(arcRadiusPx * 2f, arcRadiusPx * 2f)
                    val arcTopY = centerY - arcRadiusPx - bandStrokePx / 2f
                    val arcBotY = arcTopY + bandStrokePx + 14.dp.toPx()

                    // Soft ambient depth shadow beneath frosted glass track
                    drawArc(
                        color = Color.Black.copy(alpha = 0.18f),
                        startAngle = startAngleDeg,
                        sweepAngle = totalSweepDeg,
                        useCenter = false,
                        topLeft = Offset(topLeft.x, topLeft.y + 1.5.dp.toPx()),
                        size = arcSize,
                        style = Stroke(width = bandStrokePx + 1.5.dp.toPx(), cap = StrokeCap.Round)
                    )
                    // Translucent frosted smoky base
                    drawArc(
                        color = Color.Black.copy(alpha = 0.26f),
                        startAngle = startAngleDeg,
                        sweepAngle = totalSweepDeg,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = bandStrokePx, cap = StrokeCap.Round)
                    )
                    // Multi-stop vertical translucent frosted glass sheen
                    drawArc(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.24f),
                                Color.White.copy(alpha = 0.10f),
                                Color.White.copy(alpha = 0.16f)
                            ),
                            startY = arcTopY,
                            endY = arcBotY
                        ),
                        startAngle = startAngleDeg,
                        sweepAngle = totalSweepDeg,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = bandStrokePx, cap = StrokeCap.Round)
                    )
                    // Specular outer glass hairline rim
                    val outerRimR = arcRadiusPx + bandStrokePx / 2f - 0.5.dp.toPx()
                    drawArc(
                        brush = frostedRimBrush,
                        startAngle = startAngleDeg + 1f,
                        sweepAngle = (totalSweepDeg - 2f).coerceAtLeast(8f),
                        useCenter = false,
                        topLeft = Offset(centerX - outerRimR, centerY - outerRimR),
                        size = Size(outerRimR * 2f, outerRimR * 2f),
                        style = Stroke(width = 1.dp.toPx(), cap = StrokeCap.Round)
                    )
                    // Crisp inner glass hairline rim
                    val innerRimR = arcRadiusPx - bandStrokePx / 2f + 0.5.dp.toPx()
                    drawArc(
                        color = Color.White.copy(alpha = 0.22f),
                        startAngle = startAngleDeg + 1f,
                        sweepAngle = (totalSweepDeg - 2f).coerceAtLeast(8f),
                        useCenter = false,
                        topLeft = Offset(centerX - innerRimR, centerY - innerRimR),
                        size = Size(innerRimR * 2f, innerRimR * 2f),
                        style = Stroke(width = 0.8.dp.toPx(), cap = StrokeCap.Round)
                    )

                    // Subtle curved number-line tick dots along the inner rim hugging the shutter button
                    val tickCount = ((stops.size - 1).coerceAtLeast(1) * 4)
                    val innerTickR = arcRadiusPx + 11.dp.toPx()
                    for (t in 0..tickCount) {
                        val frac = t.toFloat() / tickCount.coerceAtLeast(1).toFloat()
                        val aDeg = (startAngleDeg + 6.25f) + frac * (totalSweepDeg - 12.5f)
                        val aRad = aDeg * (PI / 180.0)
                        val isMajor = t % 4 == 0
                        val tx = centerX + (cos(aRad) * innerTickR).toFloat()
                        val ty = centerY + (sin(aRad) * innerTickR).toFloat()
                        drawCircle(
                            color = if (isMajor) KimoPalette.FocusGold.copy(alpha = 0.78f) else Color.White.copy(alpha = 0.34f),
                            radius = if (isMajor) 1.35.dp.toPx() else 0.85.dp.toPx(),
                            center = Offset(tx, ty)
                        )
                    }
                }

                // Curved frosted stop medallions positioned and tangentially rotated along the arc with clean separation
                val touchSlotPx = with(density) { 48.dp.toPx() }
                stops.forEachIndexed { idx, stop ->
                    val isSelected = stop == closestStop
                    val isFractional = isSelected && abs(displayedZoom - stop.ratio) >= 0.12f
                    val displayLabel = if (isFractional) {
                        String.format(Locale.US, "%.1fx", displayedZoom)
                    } else {
                        stop.label
                    }
                    val angleOffsetDeg = (idx - midIdx) * stepDeg
                    val angleRad = (angleOffsetDeg - 90f) * (PI / 180.0)
                    val sx = centerX + (cos(angleRad) * arcRadiusPx).toFloat()
                    val sy = centerY + (sin(angleRad) * arcRadiusPx).toFloat()
                    val pillW = if (isFractional) 38.dp else 32.dp
                    val pillH = 24.dp
                    val halfTouchPx = touchSlotPx / 2f

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .offset {
                                IntOffset((sx - halfTouchPx).roundToInt(), (sy - halfTouchPx).roundToInt())
                            }
                            .width(48.dp)
                            .height(48.dp)
                            .clickable(enabled = !dialExpanded) {
                                KimoHaptics.performSnapTick(view, latestHaptics)
                                activeZoom = stop.ratio
                                latestOnAnimateZoom(stop.ratio)
                            }
                            .testTag("camera_zoom_stop_${stop.label}")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .width(pillW)
                                .height(pillH)
                                .graphicsLayer { rotationZ = angleOffsetDeg }
                                .clip(CircleShape)
                                .background(
                                    if (isSelected) Color.Black.copy(alpha = 0.28f)
                                    else Color.Transparent
                                )
                                .then(
                                    if (isSelected) {
                                        Modifier
                                            .background(frostedActivePillBrush)
                                            .border(
                                                width = 1.dp,
                                                brush = frostedActiveGoldBorder,
                                                shape = CircleShape
                                            )
                                    } else {
                                        Modifier.background(frostedFillBrush.let {
                                            Color.White.copy(alpha = 0.05f)
                                        })
                                    }
                                )
                        ) {
                            Text(
                                text = displayLabel,
                                style = if (isSelected) selectedPillTextStyle else unselectedPillTextStyle,
                                textAlign = TextAlign.Center,
                                color = if (isSelected) KimoPalette.FocusGold else Color.White.copy(alpha = 0.90f),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }

        // Layer 2: Clipped Smooth Big "D" Concentric Semicircular Frosted Radial Zoom Wheel
        if (expandProgress > 0.02f) {
            val dialFrostedFill = remember {
                Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.24f),
                        Color.White.copy(alpha = 0.11f),
                        Color.White.copy(alpha = 0.16f)
                    )
                )
            }
            val dialFrostedBorder = remember {
                Brush.verticalGradient(
                    colors = listOf(
                        KimoPalette.FocusGold.copy(alpha = 0.72f),
                        Color.White.copy(alpha = 0.28f)
                    )
                )
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp)
                    .graphicsLayer {
                        alpha = expandProgress
                        scaleX = 0.92f + 0.08f * expandProgress
                        scaleY = 0.92f + 0.08f * expandProgress
                        translationY = (1f - expandProgress) * 18f
                    }
                    .testTag("camera_zoom_circular_dial")
            ) {
                val activeFocalMm = zoomRatioToFocalMm(displayedZoom)
                val isWideLensActive = displayedZoom < 0.92f
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(30.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.28f))
                        .background(dialFrostedFill)
                        .border(1.dp, dialFrostedBorder, CircleShape)
                        .clickable { dialExpanded = false }
                        .padding(horizontal = 14.dp, vertical = 4.dp)
                        .testTag("camera_zoom_dial_readout")
                ) {
                    StudioOdometerText(
                        text = if (isWideLensActive) {
                            String.format(Locale.US, "%.1fx • WIDE • %dMM", displayedZoom, activeFocalMm)
                        } else {
                            String.format(Locale.US, "%.1fx • %dMM", displayedZoom, activeFocalMm)
                        },
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            letterSpacing = 0.5.sp
                        ),
                        fontWeight = FontWeight.Bold,
                        color = KimoPalette.FocusGold
                    )
                }

                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(108.dp)
                        .clipToBounds(),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    val density = LocalDensity.current
                    val wPx = with(density) { maxWidth.toPx() }
                    val hPx = with(density) { maxHeight.toPx() }
                    val wheelRadiusPx = wPx * 0.56f
                    val centerX = wPx / 2f
                    val centerY = wheelRadiusPx + with(density) { 10.dp.toPx() }
                    val spanDeg = 112f

                    val curNorm = zoomRatioToNormalized(displayedZoom, safeMin, safeMax)
                    val alignedTicks = remember(safeMin, safeMax, stops) {
                        buildAlignedZoomDialTicks(
                            minZoom = safeMin,
                            maxZoom = safeMax,
                            opticalStops = stops.map { it.ratio }
                        )
                    }

                    val needlePath = remember { Path() }
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val center = Offset(centerX, centerY)
                        val bandThickness = 72.dp.toPx()
                        val midRadius = wheelRadiusPx - bandThickness / 2f
                        val arcTopLeft = Offset(center.x - midRadius, center.y - midRadius)
                        val arcSize = Size(midRadius * 2f, midRadius * 2f)

                        // Smooth concentric curved Frosted Glass band — zero horizontal bottom bar or spill
                        drawArc(
                            color = Color.Black.copy(alpha = 0.26f),
                            startAngle = 208f,
                            sweepAngle = 124f,
                            useCenter = false,
                            topLeft = arcTopLeft,
                            size = arcSize,
                            style = Stroke(width = bandThickness, cap = StrokeCap.Round)
                        )
                        drawArc(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = 0.22f),
                                    Color.White.copy(alpha = 0.10f),
                                    Color.Transparent
                                ),
                                startY = center.y - wheelRadiusPx,
                                endY = hPx
                            ),
                            startAngle = 208f,
                            sweepAngle = 124f,
                            useCenter = false,
                            topLeft = arcTopLeft,
                            size = arcSize,
                            style = Stroke(width = bandThickness, cap = StrokeCap.Round)
                        )

                        // Crisp specular frosted outer rim highlight along the top curve
                        drawArc(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = 0.54f),
                                    Color.White.copy(alpha = 0.14f)
                                ),
                                startY = center.y - wheelRadiusPx,
                                endY = hPx
                            ),
                            startAngle = 214f,
                            sweepAngle = 112f,
                            useCenter = false,
                            topLeft = Offset(center.x - wheelRadiusPx, center.y - wheelRadiusPx),
                            size = Size(wheelRadiusPx * 2f, wheelRadiusPx * 2f),
                            style = Stroke(width = 1.1.dp.toPx(), cap = StrokeCap.Round)
                        )

                        // Mathematically aligned radial tick marks: major ticks match optical stops 1:1
                        alignedTicks.forEach { tick ->
                            val relDeg = (tick.normalizedPos - curNorm) * spanDeg
                            if (abs(relDeg) > 50f) return@forEach
                            val angleRad = (relDeg - 90f) * (PI / 180.0)
                            val isMajor = tick.isMajor
                            val outerR = wheelRadiusPx - 6.dp.toPx()
                            val innerR = outerR - if (isMajor) 14.dp.toPx() else 6.5.dp.toPx()
                            val start = Offset(
                                x = center.x + (cos(angleRad) * innerR).toFloat(),
                                y = center.y + (sin(angleRad) * innerR).toFloat()
                            )
                            val end = Offset(
                                x = center.x + (cos(angleRad) * outerR).toFloat(),
                                y = center.y + (sin(angleRad) * outerR).toFloat()
                            )
                            val isNearCenter = isMajor && abs(relDeg) < 2.4f
                            val alpha = (1f - (abs(relDeg) / 50f) * 0.78f).coerceIn(0.14f, 1f)
                            drawLine(
                                color = when {
                                    isNearCenter -> KimoPalette.FocusGold
                                    isMajor -> Color.White.copy(alpha = alpha)
                                    else -> Color.White.copy(alpha = alpha * 0.45f)
                                },
                                start = start,
                                end = end,
                                strokeWidth = if (isMajor) 2.dp.toPx() else 1.1.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        }

                        // Fixed gold center needle + crisp triangle pointer above rim
                        val needleTop = Offset(center.x, center.y - wheelRadiusPx + 3.dp.toPx())
                        val needleBottom = Offset(center.x, center.y - wheelRadiusPx + 22.dp.toPx())
                        drawLine(
                            color = KimoPalette.FocusGold,
                            start = needleTop,
                            end = needleBottom,
                            strokeWidth = 2.6.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                        val tipY = center.y - wheelRadiusPx - 1.dp.toPx()
                        needlePath.reset()
                        needlePath.moveTo(center.x, tipY)
                        needlePath.lineTo(center.x - 4.2.dp.toPx(), tipY - 5.5.dp.toPx())
                        needlePath.lineTo(center.x + 4.2.dp.toPx(), tipY - 5.5.dp.toPx())
                        needlePath.close()
                        drawPath(needlePath, color = KimoPalette.FocusGold)
                    }

                    // Positioned curved optical stops (`0.6x / 14MM`, `1x / 24MM`, `2x / 48MM`, etc.)
                    // Aligned 1:1 radially along each stop's major tick ray with zero vertical font-padding drift
                    val baseDialStyle = MaterialTheme.typography.labelSmall
                    val stopRatioStyle = remember(baseDialStyle) {
                        baseDialStyle.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontFeatureSettings = "tnum",
                            fontSize = 10.5.sp,
                            lineHeight = 12.sp,
                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                            lineHeightStyle = LineHeightStyle(
                                alignment = LineHeightStyle.Alignment.Center,
                                trim = LineHeightStyle.Trim.Both
                            )
                        )
                    }
                    val stopFocalStyle = remember(baseDialStyle) {
                        baseDialStyle.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontFeatureSettings = "tnum",
                            fontSize = 8.sp,
                            lineHeight = 9.sp,
                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                            lineHeightStyle = LineHeightStyle(
                                alignment = LineHeightStyle.Alignment.Center,
                                trim = LineHeightStyle.Trim.Both
                            )
                        )
                    }
                    stops.forEach { stop ->
                        val stopNorm = zoomRatioToNormalized(stop.ratio, safeMin, safeMax)
                        val relDeg = (stopNorm - curNorm) * spanDeg
                        if (abs(relDeg) <= 44f) {
                            val angleRad = (relDeg - 90f) * (PI / 180.0)
                            val labelRadiusPx = wheelRadiusPx - with(density) { 40.dp.toPx() }
                            val lx = centerX + (cos(angleRad) * labelRadiusPx).toFloat()
                            val ly = centerY + (sin(angleRad) * labelRadiusPx).toFloat()
                            if (ly in 0f..(hPx + 6f)) {
                                val isNear = abs(stop.ratio - displayedZoom) < 0.14f
                                val focalMm = zoomRatioToFocalMm(stop.ratio)
                                val halfW = with(density) { 26.dp.toPx() }
                                val halfH = with(density) { 14.dp.toPx() }
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .offset {
                                            IntOffset((lx - halfW).roundToInt(), (ly - halfH).roundToInt())
                                        }
                                        .width(52.dp)
                                        .height(28.dp)
                                        .graphicsLayer { rotationZ = relDeg }
                                        .clip(CircleShape)
                                        .then(
                                            if (isNear) {
                                                Modifier
                                                    .background(Color.White.copy(alpha = 0.16f))
                                                    .border(
                                                        width = 0.8.dp,
                                                        color = KimoPalette.FocusGold.copy(alpha = 0.65f),
                                                        shape = CircleShape
                                                    )
                                            } else {
                                                Modifier
                                            }
                                        )
                                        .clickable(enabled = dialExpanded) {
                                            KimoHaptics.performSnapTick(view, latestHaptics)
                                            activeZoom = stop.ratio
                                            lastInteractionMs = System.currentTimeMillis()
                                            latestOnAnimateZoom(stop.ratio)
                                        }
                                        .testTag("camera_dial_focal_${stop.label}")
                                ) {
                                    Text(
                                        text = stop.label.uppercase(),
                                        style = stopRatioStyle,
                                        textAlign = TextAlign.Center,
                                        fontWeight = if (isNear) FontWeight.ExtraBold else FontWeight.SemiBold,
                                        color = if (isNear) KimoPalette.FocusGold else Color.White,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    Text(
                                        text = "${focalMm}MM",
                                        style = stopFocalStyle,
                                        textAlign = TextAlign.Center,
                                        fontWeight = FontWeight.Medium,
                                        color = if (isNear) KimoPalette.FocusGold.copy(alpha = 0.88f) else Color.White.copy(alpha = 0.62f),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
