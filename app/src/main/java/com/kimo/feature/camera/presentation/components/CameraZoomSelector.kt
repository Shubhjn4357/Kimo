package com.kimo.feature.camera.presentation.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kimo.design.components.GlassMaterialVariant
import com.kimo.design.components.LiquidGlassSpec
import com.kimo.design.components.kimoLiquidGlassSurface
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
        targetValue = if (dialExpanded) 140.dp else 56.dp,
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
        val prevStep = (activeZoom * 10f).roundToInt()
        val nextStep = (rawNextZoom * 10f).roundToInt()
        activeZoom = rawNextZoom

        if (crossedStop != null) {
            if (crossedStop.isOpticalEquivalent) {
                KimoHaptics.performConfirm(view, latestHaptics)
            } else {
                KimoHaptics.performSegmentSelect(view, latestHaptics)
            }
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
        // Layer 1: Clean Concentric Curved Crescent Pill hugging the shutter ring (zero center line)
        if (expandProgress < 0.98f) {
            val stopCount = stops.size
            val arcRadiusDp = when {
                stopCount >= 5 -> 104.dp
                stopCount == 4 -> 96.dp
                stopCount == 3 -> 88.dp
                else -> 82.dp
            }
            val halfSpanDeg = when {
                stopCount >= 5 -> 46f
                stopCount == 4 -> 38f
                stopCount == 3 -> 27f
                stopCount == 2 -> 16f
                else -> 0f
            }
            val startDeg = -halfSpanDeg
            val endDeg = halfSpanDeg
            val capPadDeg = if (stopCount <= 1) 12f else 6.5f

            BoxWithConstraints(
                modifier = Modifier
                    .width(256.dp)
                    .height(66.dp)
                    .offset(y = (10f * (1f - expandProgress)).dp)
                    .graphicsLayer {
                        val inv = 1f - expandProgress
                        alpha = inv
                        scaleX = 0.88f + 0.12f * inv
                        scaleY = 0.88f + 0.12f * inv
                    }
            ) {
                val density = LocalDensity.current
                val boxWidthPx = with(density) { maxWidth.toPx() }
                val arcRadiusPx = with(density) { arcRadiusDp.toPx() }
                val ribbonThicknessPx = with(density) { 33.dp.toPx() }
                val topInsetPx = with(density) { 3.dp.toPx() }

                val arcCenterX = boxWidthPx / 2f
                val arcCenterY = topInsetPx + (ribbonThicknessPx / 2f) + arcRadiusPx

                // Pure smooth concentric dark crescent ribbon — ZERO internal center stroke line
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val topLeft = Offset(arcCenterX - arcRadiusPx, arcCenterY - arcRadiusPx)
                    val arcSize = Size(arcRadiusPx * 2f, arcRadiusPx * 2f)
                    drawArc(
                        color = Color(0xC21D2127),
                        startAngle = 270f + startDeg - capPadDeg,
                        sweepAngle = (endDeg - startDeg) + (capPadDeg * 2f),
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = ribbonThicknessPx, cap = StrokeCap.Round)
                    )
                }

                val closestStop = stops.minByOrNull { abs(it.ratio - displayedZoom) }
                val pillHalfW = with(density) { 18.dp.toPx() }
                val pillHalfH = with(density) { 12.dp.toPx() }

                stops.forEachIndexed { index, stop ->
                    val frac = if (stopCount <= 1) 0.5f else index.toFloat() / (stopCount - 1).toFloat()
                    val angleDeg = if (stopCount <= 1) 0f else startDeg + frac * (endDeg - startDeg)
                    val rad = angleDeg * (PI / 180.0)
                    val cx = arcCenterX + (sin(rad) * arcRadiusPx).toFloat()
                    val cy = arcCenterY - (cos(rad) * arcRadiusPx).toFloat()

                    val isSelected = stop == closestStop
                    val pillScale by animateFloatAsState(
                        targetValue = if (isSelected) 1.04f else 1f,
                        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                        label = "zoom_stop_scale"
                    )
                    val displayLabel = if (isSelected && abs(displayedZoom - stop.ratio) >= 0.12f) {
                        String.format(Locale.US, "%.1fx", displayedZoom)
                    } else {
                        stop.label
                    }

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .offset {
                                IntOffset(
                                    (cx - pillHalfW).roundToInt(),
                                    (cy - pillHalfH).roundToInt()
                                )
                            }
                            .width(36.dp)
                            .height(24.dp)
                            .graphicsLayer {
                                rotationZ = angleDeg * 0.85f
                                scaleX = pillScale
                                scaleY = pillScale
                            }
                            .then(
                                if (isSelected) {
                                    Modifier.kimoLiquidGlassSurface(
                                        spec = LiquidGlassSpec(
                                            variant = GlassMaterialVariant.REGULAR,
                                            cornerRadius = 12.dp,
                                            tintColor = Color.White.copy(alpha = 0.92f),
                                            darkBackdrop = false,
                                            rimLightStrength = 1.15f
                                        ),
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                } else {
                                    Modifier.clip(RoundedCornerShape(12.dp))
                                }
                            )
                            .clickable(enabled = !dialExpanded) {
                                KimoHaptics.performSnapTick(view, latestHaptics)
                                activeZoom = stop.ratio
                                latestOnAnimateZoom(stop.ratio)
                            }
                            .testTag("camera_zoom_stop_${stop.label}")
                    ) {
                        Text(
                            text = displayLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = if (isSelected) 11.sp else 10.5.sp,
                                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold
                            ),
                            color = if (isSelected) Color(0xFF14171B) else Color.White.copy(alpha = 0.92f),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        // Layer 2: Clipped Smooth Big "D" Concentric Semicircular Radial Zoom Wheel
        if (expandProgress > 0.02f) {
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
                val activeFocalMm = (displayedZoom * 26f).roundToInt().coerceAtLeast(10)
                Box(
                    modifier = Modifier
                        .kimoLiquidGlassSurface(
                            spec = LiquidGlassSpec(
                                variant = GlassMaterialVariant.REGULAR,
                                cornerRadius = 999.dp,
                                tintColor = Color(0xD91A1E24),
                                darkBackdrop = true,
                                rimLightStrength = 0.95f
                            ),
                            shape = CircleShape
                        )
                        .clickable { dialExpanded = false }
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = String.format(Locale.US, "%.1fx • %dMM", displayedZoom, activeFocalMm),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = KimoPalette.FocusGold,
                        maxLines = 1,
                        softWrap = false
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

                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val center = Offset(centerX, centerY)
                        val bandThickness = 72.dp.toPx()
                        val midRadius = wheelRadiusPx - bandThickness / 2f
                        val arcTopLeft = Offset(center.x - midRadius, center.y - midRadius)
                        val arcSize = Size(midRadius * 2f, midRadius * 2f)

                        // Smooth concentric curved translucent band — zero horizontal bottom bar or spill
                        drawArc(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    Color(0xC8181C22),
                                    Color(0x9E181C22),
                                    Color(0x00181C22)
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

                        // Crisp subtle outer rim highlight along the top curve only
                        drawArc(
                            color = Color.White.copy(alpha = 0.14f),
                            startAngle = 216f,
                            sweepAngle = 108f,
                            useCenter = false,
                            topLeft = Offset(center.x - wheelRadiusPx, center.y - wheelRadiusPx),
                            size = Size(wheelRadiusPx * 2f, wheelRadiusPx * 2f),
                            style = Stroke(width = 1.dp.toPx(), cap = StrokeCap.Round)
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
                        val tri = Path().apply {
                            moveTo(center.x, tipY)
                            lineTo(center.x - 4.2.dp.toPx(), tipY - 5.5.dp.toPx())
                            lineTo(center.x + 4.2.dp.toPx(), tipY - 5.5.dp.toPx())
                            close()
                        }
                        drawPath(tri, color = KimoPalette.FocusGold)
                    }

                    // Positioned curved optical stops (`0.5x / 13MM`, `1x / 26MM`, `2x / 52MM`, etc.)
                    stops.forEach { stop ->
                        val stopNorm = zoomRatioToNormalized(stop.ratio, safeMin, safeMax)
                        val relDeg = (stopNorm - curNorm) * spanDeg
                        if (abs(relDeg) <= 44f) {
                            val angleRad = (relDeg - 90f) * (PI / 180.0)
                            val labelRadiusPx = wheelRadiusPx - with(density) { 38.dp.toPx() }
                            val lx = centerX + (cos(angleRad) * labelRadiusPx).toFloat()
                            val ly = centerY + (sin(angleRad) * labelRadiusPx).toFloat()
                            if (ly in 0f..(hPx + 6f)) {
                                val isNear = abs(stop.ratio - displayedZoom) < 0.14f
                                val focalMm = (stop.ratio * 26f).roundToInt().coerceAtLeast(10)
                                val halfW = with(density) { 26.dp.toPx() }
                                val halfH = with(density) { 14.dp.toPx() }
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .offset {
                                            IntOffset((lx - halfW).roundToInt(), (ly - halfH).roundToInt())
                                        }
                                        .width(52.dp)
                                        .graphicsLayer { rotationZ = relDeg * 0.55f }
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable(enabled = dialExpanded) {
                                            KimoHaptics.performSnapTick(view, latestHaptics)
                                            activeZoom = stop.ratio
                                            lastInteractionMs = System.currentTimeMillis()
                                            latestOnAnimateZoom(stop.ratio)
                                        }
                                        .padding(vertical = 2.dp)
                                        .testTag("camera_dial_focal_${stop.label}")
                                ) {
                                    Text(
                                        text = stop.label.uppercase(),
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                        fontWeight = if (isNear) FontWeight.ExtraBold else FontWeight.SemiBold,
                                        color = if (isNear) KimoPalette.FocusGold else Color.White,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    Text(
                                        text = "${focalMm}MM",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
                                        fontWeight = FontWeight.Medium,
                                        color = if (isNear) KimoPalette.FocusGold.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.56f),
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
