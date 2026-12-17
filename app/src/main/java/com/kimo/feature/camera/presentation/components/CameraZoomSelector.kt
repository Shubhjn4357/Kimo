package com.kimo.feature.camera.presentation.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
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
import com.kimo.feature.camera.data.camera.CameraLensOption
import com.kimo.feature.camera.data.camera.formatNothingZoomBadge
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
 * Single radial tick on the circular zoom dial, aligned mathematically with numeric zoom stops.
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
 * zoom stop (`0.6`, `1`, `2`, `3`, `5`, etc.) with clean evenly subdivided minor ticks between stops.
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
 * Nothing OS-style monochrome floating Zoom Pill Bar accepting sealed [CameraLensOption] lenses.
 */
@Composable
fun ZoomSelectorPill(
    lenses: List<CameraLensOption>,
    currentZoom: Float,
    hapticsEnabled: Boolean = true,
    onSelectLens: (CameraLensOption) -> Unit,
    modifier: Modifier = Modifier
) {
    if (lenses.isEmpty()) return
    val stops = remember(lenses) {
        lenses.map { lens ->
            CameraZoomStop(
                label = lens.label,
                ratio = lens.zoomRatio,
                isOpticalEquivalent = lens.isOptical
            )
        }
    }
    ZoomSelectorPill(
        stops = stops,
        currentZoom = currentZoom,
        hapticsEnabled = hapticsEnabled,
        onSelectStop = { stop ->
            val matched = lenses.firstOrNull { abs(it.zoomRatio - stop.ratio) < 0.05f } ?: lenses.first()
            onSelectLens(matched)
        },
        modifier = modifier
    )
}

/**
 * Nothing OS-style floating monochrome lens selector pill (`0.6`, `1`, `2`, ...) with:
 * - High-contrast inverted white/black circular active badge
 * - Geometric/monospace tabular typography (`JetBrainsMonoFontFamily`)
 * - `HapticFeedbackType.TextHandleMove` + `CLOCK_TICK` tactile feedback
 * - Concentric hairline rim & dot-matrix micro ticks above the shutter row
 */
@Composable
fun ZoomSelectorPill(
    stops: List<CameraZoomStop>,
    currentZoom: Float,
    hapticsEnabled: Boolean = true,
    enabled: Boolean = true,
    onSelectStop: (CameraZoomStop) -> Unit,
    modifier: Modifier = Modifier
) {
    if (stops.isEmpty()) return
    val view = LocalView.current
    val haptic = LocalHapticFeedback.current
    val latestHaptics by rememberUpdatedState(hapticsEnabled)

    val closestStop = stops.minByOrNull { abs(it.ratio - currentZoom) }
    val textShadow = remember {
        Shadow(
            color = Color.Black.copy(alpha = 0.55f),
            offset = Offset(0f, 1f),
            blurRadius = 2.5f
        )
    }
    val basePillStyle = MaterialTheme.typography.labelSmall
    val selectedPillTextStyle = remember(basePillStyle) {
        basePillStyle.copy(
            fontFamily = JetBrainsMonoFontFamily,
            fontFeatureSettings = "tnum",
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            lineHeight = 12.sp,
            platformStyle = PlatformTextStyle(includeFontPadding = false),
            lineHeightStyle = LineHeightStyle(
                alignment = LineHeightStyle.Alignment.Center,
                trim = LineHeightStyle.Trim.Both
            )
        )
    }
    val unselectedPillTextStyle = remember(basePillStyle, textShadow) {
        basePillStyle.copy(
            fontFamily = JetBrainsMonoFontFamily,
            fontFeatureSettings = "tnum",
            fontSize = 10.5.sp,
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

    val pillWidthDp = (stops.size * 42 + 20).coerceIn(96, 240).dp
    val monochromeRimBrush = remember {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.44f),
                Color.White.copy(alpha = 0.14f)
            )
        )
    }

    BoxWithConstraints(
        contentAlignment = Alignment.TopCenter,
        modifier = modifier
            .width(pillWidthDp)
            .height(58.dp)
            .testTag("camera_zoom_curved_pill")
    ) {
        val density = LocalDensity.current
        val wPx = with(density) { maxWidth.toPx() }
        val arcRadiusPx = with(density) { 180.dp.toPx() }
        val crestYPx = with(density) { 18.dp.toPx() }
        val centerX = wPx / 2f
        val centerY = crestYPx + arcRadiusPx
        val stepDeg = when {
            stops.size <= 2 -> 15.0f
            stops.size == 3 -> 14.5f
            stops.size == 4 -> 13.5f
            else -> 12.5f
        }
        val midIdx = (stops.size - 1) / 2f
        val totalSweepDeg = ((stops.size - 1).coerceAtLeast(1) * stepDeg) + 12.0f
        val startAngleDeg = 270f - totalSweepDeg / 2f

        Canvas(modifier = Modifier.fillMaxSize()) {
            val bandStrokePx = 30.dp.toPx()
            val topLeft = Offset(centerX - arcRadiusPx, centerY - arcRadiusPx)
            val arcSize = Size(arcRadiusPx * 2f, arcRadiusPx * 2f)

            // Monochrome dark frosted Nothing pill capsule
            drawArc(
                color = Color.Black.copy(alpha = 0.68f),
                startAngle = startAngleDeg,
                sweepAngle = totalSweepDeg,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = bandStrokePx, cap = StrokeCap.Round)
            )
            drawArc(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.14f),
                        Color.White.copy(alpha = 0.04f)
                    ),
                    startY = centerY - arcRadiusPx - bandStrokePx / 2f,
                    endY = centerY - arcRadiusPx + bandStrokePx / 2f
                ),
                startAngle = startAngleDeg,
                sweepAngle = totalSweepDeg,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = bandStrokePx, cap = StrokeCap.Round)
            )

            val outerRimR = arcRadiusPx + bandStrokePx / 2f - 0.5.dp.toPx()
            drawArc(
                brush = monochromeRimBrush,
                startAngle = startAngleDeg + 1f,
                sweepAngle = (totalSweepDeg - 2f).coerceAtLeast(8f),
                useCenter = false,
                topLeft = Offset(centerX - outerRimR, centerY - outerRimR),
                size = Size(outerRimR * 2f, outerRimR * 2f),
                style = Stroke(width = 0.9.dp.toPx(), cap = StrokeCap.Round)
            )
            val innerRimR = arcRadiusPx - bandStrokePx / 2f + 0.5.dp.toPx()
            drawArc(
                color = Color.White.copy(alpha = 0.18f),
                startAngle = startAngleDeg + 1f,
                sweepAngle = (totalSweepDeg - 2f).coerceAtLeast(8f),
                useCenter = false,
                topLeft = Offset(centerX - innerRimR, centerY - innerRimR),
                size = Size(innerRimR * 2f, innerRimR * 2f),
                style = Stroke(width = 0.75.dp.toPx(), cap = StrokeCap.Round)
            )

            // Subtle Nothing dot-matrix micro ticks along the inner curve
            val tickCount = ((stops.size - 1).coerceAtLeast(1) * 4)
            val innerTickR = arcRadiusPx + 11.5.dp.toPx()
            for (t in 0..tickCount) {
                val frac = t.toFloat() / tickCount.coerceAtLeast(1).toFloat()
                val aDeg = (startAngleDeg + 6.0f) + frac * (totalSweepDeg - 12.0f)
                val aRad = aDeg * (PI / 180.0)
                val isMajor = t % 4 == 0
                val tx = centerX + (cos(aRad) * innerTickR).toFloat()
                val ty = centerY + (sin(aRad) * innerTickR).toFloat()
                drawCircle(
                    color = if (isMajor) Color.White.copy(alpha = 0.58f) else Color.White.copy(alpha = 0.24f),
                    radius = if (isMajor) 1.15.dp.toPx() else 0.75.dp.toPx(),
                    center = Offset(tx, ty)
                )
            }
        }

        val touchSlotPx = with(density) { 48.dp.toPx() }
        val halfTouchPx = touchSlotPx / 2f
        stops.forEachIndexed { idx, stop ->
            val isSelected = stop == closestStop
            val isFractional = isSelected && abs(currentZoom - stop.ratio) >= 0.12f
            val badgeText = if (isFractional) {
                formatNothingZoomBadge(currentZoom)
            } else {
                formatNothingZoomBadge(stop.ratio)
            }
            val angleOffsetDeg = (idx - midIdx) * stepDeg
            val angleRad = (angleOffsetDeg - 90f) * (PI / 180.0)
            val sx = centerX + (cos(angleRad) * arcRadiusPx).toFloat()
            val sy = centerY + (sin(angleRad) * arcRadiusPx).toFloat()
            val badgeWidth = if (badgeText.length >= 3) 34.dp else 26.dp
            val badgeHeight = 26.dp

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset {
                        IntOffset((sx - halfTouchPx).roundToInt(), (sy - halfTouchPx).roundToInt())
                    }
                    .width(48.dp)
                    .height(48.dp)
                    .clickable(enabled = enabled) {
                        if (latestHaptics) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            KimoHaptics.performSnapTick(view, true)
                        }
                        onSelectStop(stop)
                    }
                    .testTag("camera_zoom_stop_${stop.label}")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .width(badgeWidth)
                        .height(badgeHeight)
                        .graphicsLayer { rotationZ = angleOffsetDeg }
                        .clip(CircleShape)
                        .background(
                            if (isSelected) Color.White else Color.White.copy(alpha = 0.08f)
                        )
                ) {
                    Text(
                        text = badgeText,
                        style = if (isSelected) selectedPillTextStyle else unselectedPillTextStyle,
                        textAlign = TextAlign.Center,
                        color = if (isSelected) Color.Black else Color.White.copy(alpha = 0.90f),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

/**
 * Nothing OS-style Concentric Monochrome Zoom Pill & Smooth Semicircular Fine-Zoom Arc/Ruler:
 * - Collapsed state delegates to [ZoomSelectorPill] showing crisp inverted white/black badges (`0.6`, `1`, `2`).
 * - Long-press or horizontal drag expands cleanly into a clipped semicircular fine-zoom ruler with
 *   subtle Nothing crimson (`KimoPalette.HardwareRed`) needle & active dot accent, 35mm focal equivalents,
 *   and `TextHandleMove` + `CLOCK_TICK` haptic ticks when crossing the `1.0x` detent.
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
    val haptic = LocalHapticFeedback.current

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
        val crossedOneXDetent = (activeZoom < 1.0f && rawNextZoom >= 1.0f) ||
            (activeZoom >= 1.0f && rawNextZoom < 1.0f) ||
            (activeZoom < 0.92f && rawNextZoom >= 0.92f) ||
            (activeZoom >= 0.92f && rawNextZoom < 0.92f)
        val prevStep = (activeZoom * 10f).roundToInt()
        val nextStep = (rawNextZoom * 10f).roundToInt()
        activeZoom = rawNextZoom

        if (latestHaptics) {
            if ((crossedStop != null && crossedStop.isOpticalEquivalent) || crossedOneXDetent) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                KimoHaptics.performSnapTick(view, true)
            } else if (crossedStop != null) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                KimoHaptics.performSegmentSelect(view, true)
            } else if (prevStep != nextStep) {
                KimoHaptics.performSnapTick(view, true)
            }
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
                        if (latestHaptics) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            KimoHaptics.performConfirm(view, true)
                        }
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
        // Layer 1: Nothing OS Monochrome Zoom Pill Bar
        if (expandProgress < 0.98f) {
            ZoomSelectorPill(
                stops = stops,
                currentZoom = displayedZoom,
                hapticsEnabled = hapticsEnabled,
                enabled = !dialExpanded,
                onSelectStop = { stop ->
                    activeZoom = stop.ratio
                    latestOnAnimateZoom(stop.ratio)
                },
                modifier = Modifier.graphicsLayer {
                    val inv = 1f - expandProgress
                    alpha = inv
                    scaleX = 0.90f + 0.10f * inv
                    scaleY = 0.90f + 0.10f * inv
                }
            )
        }

        // Layer 2: Clipped Nothing OS Monochrome Semicircular Fine-Zoom Ruler with Crimson Accent
        if (expandProgress > 0.02f) {
            val dialBorderBrush = remember {
                Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.48f),
                        Color.White.copy(alpha = 0.18f)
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(30.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.78f))
                        .border(0.9.dp, dialBorderBrush, CircleShape)
                        .clickable { dialExpanded = false }
                        .padding(horizontal = 14.dp, vertical = 4.dp)
                        .testTag("camera_zoom_dial_readout")
                ) {
                    // Subtle Nothing crimson recording/calibration dot in expanded ruler
                    Box(
                        modifier = Modifier
                            .size(5.5.dp)
                            .clip(CircleShape)
                            .background(KimoPalette.HardwareRed)
                    )
                    StudioOdometerText(
                        text = if (isWideLensActive) {
                            String.format(Locale.US, "%.1fx • UW • %dMM", displayedZoom, activeFocalMm)
                        } else {
                            String.format(Locale.US, "%.1fx • %dMM", displayedZoom, activeFocalMm)
                        },
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            letterSpacing = 0.6.sp
                        ),
                        fontWeight = FontWeight.Bold,
                        color = Color.White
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

                        // Monochrome dark frosted dial arc
                        drawArc(
                            color = Color.Black.copy(alpha = 0.72f),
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
                                    Color.White.copy(alpha = 0.14f),
                                    Color.White.copy(alpha = 0.04f),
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

                        // Hairline monochrome outer rim
                        drawArc(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = 0.46f),
                                    Color.White.copy(alpha = 0.12f)
                                ),
                                startY = center.y - wheelRadiusPx,
                                endY = hPx
                            ),
                            startAngle = 214f,
                            sweepAngle = 112f,
                            useCenter = false,
                            topLeft = Offset(center.x - wheelRadiusPx, center.y - wheelRadiusPx),
                            size = Size(wheelRadiusPx * 2f, wheelRadiusPx * 2f),
                            style = Stroke(width = 1.dp.toPx(), cap = StrokeCap.Round)
                        )

                        // Mathematically aligned radial tick marks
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
                                    isNearCenter -> KimoPalette.HardwareRed
                                    isMajor -> Color.White.copy(alpha = alpha)
                                    else -> Color.White.copy(alpha = alpha * 0.42f)
                                },
                                start = start,
                                end = end,
                                strokeWidth = if (isMajor) 2.dp.toPx() else 1.1.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        }

                        // Nothing crimson center needle + triangle pointer above rim
                        val needleTop = Offset(center.x, center.y - wheelRadiusPx + 3.dp.toPx())
                        val needleBottom = Offset(center.x, center.y - wheelRadiusPx + 22.dp.toPx())
                        drawLine(
                            color = KimoPalette.HardwareRed,
                            start = needleTop,
                            end = needleBottom,
                            strokeWidth = 2.5.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                        val tipY = center.y - wheelRadiusPx - 1.dp.toPx()
                        needlePath.reset()
                        needlePath.moveTo(center.x, tipY)
                        needlePath.lineTo(center.x - 4.0.dp.toPx(), tipY - 5.2.dp.toPx())
                        needlePath.lineTo(center.x + 4.0.dp.toPx(), tipY - 5.2.dp.toPx())
                        needlePath.close()
                        drawPath(needlePath, color = KimoPalette.HardwareRed)
                    }

                    // Positioned curved optical stops along each major tick ray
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
                                                    .background(Color.White)
                                                    .border(
                                                        width = 0.8.dp,
                                                        color = KimoPalette.HardwareRed.copy(alpha = 0.85f),
                                                        shape = CircleShape
                                                    )
                                            } else {
                                                Modifier
                                            }
                                        )
                                        .clickable(enabled = dialExpanded) {
                                            if (latestHaptics) {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                KimoHaptics.performSnapTick(view, true)
                                            }
                                            activeZoom = stop.ratio
                                            lastInteractionMs = System.currentTimeMillis()
                                            latestOnAnimateZoom(stop.ratio)
                                        }
                                        .testTag("camera_dial_focal_${stop.label}")
                                ) {
                                    Text(
                                        text = formatNothingZoomBadge(stop.ratio),
                                        style = stopRatioStyle,
                                        textAlign = TextAlign.Center,
                                        fontWeight = if (isNear) FontWeight.ExtraBold else FontWeight.SemiBold,
                                        color = if (isNear) Color.Black else Color.White,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    Text(
                                        text = "${focalMm}MM",
                                        style = stopFocalStyle,
                                        textAlign = TextAlign.Center,
                                        fontWeight = FontWeight.Medium,
                                        color = if (isNear) Color.Black.copy(alpha = 0.78f) else Color.White.copy(alpha = 0.62f),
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
