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
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
 * Silky iPhone-grade Curved Arc Zoom Selector & Semicircular Radial Zoom Wheel:
 * - Single persistent outer gesture container so long-press + slide or horizontal swipe NEVER cancels mid-gesture
 *   when expanding from the compact arc pill into the semicircular radial dial.
 * - Tap discrete stops (`0.5x`, `1x`, `2x`, `3x`, `5x`) for smooth logarithmic optical zoom glide (`onAnimateZoomTo`).
 * - Long-press or slide horizontally for instant 120Hz continuous logarithmic zoom with magnetic optical detents.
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
            delay(1800L)
            dialExpanded = false
        }
    }

    // Spring-smoothed visual zoom for silky dial needle motion (instant tracking when dragging)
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
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 480f),
        label = "zoom_dial_expand"
    )
    val containerHeight by animateDpAsState(
        targetValue = if (dialExpanded) 114.dp else 60.dp,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 480f),
        label = "zoom_container_height"
    )

    fun applyContinuousZoomDelta(dragDxPx: Float) {
        lastInteractionMs = System.currentTimeMillis()
        val logMin = ln(safeMin.toDouble())
        val logMax = ln(safeMax.toDouble())
        val currentLog = ln(activeZoom.coerceIn(safeMin, safeMax).toDouble())
        val norm = ((currentLog - logMin) / (logMax - logMin).coerceAtLeast(0.01)).toFloat()
        // Container-proportional logarithmic drag span so feel is identical on compact phones and tablets
        val normalizedSpanPx = (containerWidthPx * 0.78f).coerceAtLeast(220f)
        val nextNorm = (norm - dragDxPx / normalizedSpanPx).coerceIn(0f, 1f)
        val rawNextZoom = exp(logMin + nextNorm * (logMax - logMin)).toFloat().coerceIn(safeMin, safeMax)

        // Subtle magnetic detent haptic when crossing major optical stops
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
        // Layer 1: Compact Curved Arc Pill (fades & scales down smoothly as dial expands)
        if (expandProgress < 0.98f) {
            androidx.compose.foundation.layout.BoxWithConstraints(
                modifier = Modifier
                    .width(236.dp)
                    .height(62.dp)
                    .graphicsLayer {
                        val inv = 1f - expandProgress
                        alpha = inv
                        scaleX = 0.88f + 0.12f * inv
                        scaleY = 0.88f + 0.12f * inv
                    }
            ) {
                val density = androidx.compose.ui.platform.LocalDensity.current
                val boxWidthDp = maxWidth
                val boxHeightDp = maxHeight
                val boxWidthPx = with(density) { boxWidthDp.toPx() }
                val boxHeightPx = with(density) { boxHeightDp.toPx() }

                // Exact circle geometry shared by BOTH the background curved pill track and the stop labels
                val arcRadiusPx = boxWidthPx * 0.82f
                val arcCenterX = boxWidthPx / 2f
                val arcCenterY = arcRadiusPx + boxHeightPx * 0.28f
                val startDeg = -22f
                val endDeg = 22f

                Canvas(modifier = Modifier.fillMaxSize()) {
                    val topLeft = Offset(arcCenterX - arcRadiusPx, arcCenterY - arcRadiusPx)
                    val arcSize = Size(arcRadiusPx * 2f, arcRadiusPx * 2f)
                    drawArc(
                        color = KimoPalette.CameraHudSurface.copy(alpha = 0.84f),
                        startAngle = 270f + startDeg - 4f,
                        sweepAngle = (endDeg - startDeg) + 8f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = 32.dp.toPx(), cap = StrokeCap.Round)
                    )
                    drawArc(
                        color = Color.White.copy(alpha = 0.16f),
                        startAngle = 270f + startDeg - 4f,
                        sweepAngle = (endDeg - startDeg) + 8f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = 1.dp.toPx(), cap = StrokeCap.Round)
                    )
                }

                val count = stops.size
                val closestStop = stops.minByOrNull { abs(it.ratio - displayedZoom) }
                val pillHalfW = with(density) { 18.dp.toPx() }
                val pillHalfH = with(density) { 13.dp.toPx() }

                stops.forEachIndexed { index, stop ->
                    val frac = if (count <= 1) 0.5f else index.toFloat() / (count - 1).toFloat()
                    val angleDeg = if (count <= 1) 0f else startDeg + frac * (endDeg - startDeg)
                    val rad = angleDeg * (PI / 180.0)
                    val cx = arcCenterX + (sin(rad) * arcRadiusPx).toFloat()
                    val cy = arcCenterY - (cos(rad) * arcRadiusPx).toFloat()

                    val isSelected = stop == closestStop
                    val pillScale by animateFloatAsState(
                        targetValue = if (isSelected) 1.06f else 1f,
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
                                androidx.compose.ui.unit.IntOffset(
                                    (cx - pillHalfW).roundToInt(),
                                    (cy - pillHalfH).roundToInt()
                                )
                            }
                            .width(36.dp)
                            .height(26.dp)
                            .graphicsLayer {
                                rotationZ = angleDeg * 0.45f
                                scaleX = pillScale
                                scaleY = pillScale
                            }
                            .clip(RoundedCornerShape(13.dp))
                            .background(if (isSelected) Color.White else Color.Transparent)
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
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold
                            ),
                            color = if (isSelected) KimoPalette.CameraTrayBackground else Color.White.copy(alpha = 0.90f),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        // Layer 2: Expanded iPhone-Style Semicircular Radial Zoom Wheel
        if (expandProgress > 0.02f) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .graphicsLayer {
                        alpha = expandProgress
                        scaleX = 0.92f + 0.08f * expandProgress
                        scaleY = 0.92f + 0.08f * expandProgress
                        translationY = (1f - expandProgress) * 18f
                    }
                    .testTag("camera_zoom_circular_dial")
            ) {
                Surface(
                    shape = CircleShape,
                    color = KimoPalette.CameraHudSurface.copy(alpha = 0.92f),
                    modifier = Modifier.clickable { dialExpanded = false }
                ) {
                    Text(
                        text = String.format(Locale.US, "%.1fx", displayedZoom),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = KimoPalette.FocusGold,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }

                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(86.dp),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    val dialSpreadDp = (maxWidth * 0.72f).coerceIn(148.dp, 280.dp)
                    val logMin = ln(safeMin.toDouble())
                    val logMax = ln(safeMax.toDouble())
                    val curNorm = ((ln(displayedZoom.coerceIn(safeMin, safeMax).toDouble()) - logMin) /
                        (logMax - logMin).coerceAtLeast(0.01)).toFloat().coerceIn(0f, 1f)

                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val w = size.width
                        val h = size.height
                        val wheelRadius = w * 0.56f
                        val center = Offset(w / 2f, wheelRadius + h * 0.24f)

                        drawCircle(
                            color = KimoPalette.CameraHudChip.copy(alpha = 0.88f),
                            radius = wheelRadius,
                            center = center
                        )
                        drawCircle(
                            color = Color.White.copy(alpha = 0.14f),
                            radius = wheelRadius,
                            center = center,
                            style = Stroke(width = 1.dp.toPx())
                        )

                        // 40 crisp radial tick marks
                        val tickCount = 40
                        val spanDeg = 108f
                        for (i in 0..tickCount) {
                            val tickNorm = i.toFloat() / tickCount.toFloat()
                            val relDeg = (tickNorm - curNorm) * spanDeg
                            if (abs(relDeg) > 48f) continue
                            val angleRad = (relDeg - 90f) * (PI / 180.0)
                            val isMajor = i % 5 == 0
                            val outerR = wheelRadius - 7.dp.toPx()
                            val innerR = outerR - if (isMajor) 14.dp.toPx() else 8.dp.toPx()
                            val start = Offset(
                                x = center.x + (cos(angleRad) * innerR).toFloat(),
                                y = center.y + (sin(angleRad) * innerR).toFloat()
                            )
                            val end = Offset(
                                x = center.x + (cos(angleRad) * outerR).toFloat(),
                                y = center.y + (sin(angleRad) * outerR).toFloat()
                            )
                            val alpha = (1f - (abs(relDeg) / 48f) * 0.72f).coerceIn(0.18f, 1f)
                            drawLine(
                                color = if (isMajor) Color.White.copy(alpha = alpha) else Color.White.copy(alpha = alpha * 0.52f),
                                start = start,
                                end = end,
                                strokeWidth = if (isMajor) 2.dp.toPx() else 1.2.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        }

                        // Fixed gold center needle
                        val needleTop = Offset(center.x, center.y - wheelRadius + 2.dp.toPx())
                        val needleBottom = Offset(center.x, center.y - wheelRadius + 24.dp.toPx())
                        drawLine(
                            color = KimoPalette.FocusGold,
                            start = needleTop,
                            end = needleBottom,
                            strokeWidth = 2.6.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }

                    // Container-proportional quick tap optical stops along bottom edge of dial
                    stops.forEachIndexed { idx, stop ->
                        val frac = if (stops.size <= 1) 0.5f else idx.toFloat() / (stops.size - 1).toFloat()
                        val xOff = dialSpreadDp * (frac - 0.5f)
                        val isNear = abs(stop.ratio - displayedZoom) < 0.16f
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .offset(x = xOff, y = (-6).dp)
                                .clip(CircleShape)
                                .background(if (isNear) Color.White else Color.Transparent)
                                .clickable(enabled = dialExpanded) {
                                    KimoHaptics.performSnapTick(view, latestHaptics)
                                    activeZoom = stop.ratio
                                    lastInteractionMs = System.currentTimeMillis()
                                    latestOnAnimateZoom(stop.ratio)
                                }
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = stop.label,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                fontWeight = FontWeight.Bold,
                                color = if (isNear) Color.Black else Color.White.copy(alpha = 0.78f),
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
