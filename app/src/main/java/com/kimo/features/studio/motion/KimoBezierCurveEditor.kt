package com.kimo.features.studio.motion

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kimo.core.model.EasingSpec
import com.kimo.core.model.EasingType
import com.kimo.core.motion.MotionCurveEvaluator
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.design.components.StudioBorderlessButton
import com.kimo.design.components.StudioSelectableChip
import com.kimo.design.tokens.KimoDesign
import com.kimo.design.tokens.KimoHaptics
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

private data class BezierPresetOption(
    val id: String,
    val label: String,
    val p1x: Float,
    val p1y: Float,
    val p2x: Float,
    val p2y: Float
)

private val BEZIER_PRESETS = listOf(
    BezierPresetOption("linear", "Linear", 0.00f, 0.00f, 1.00f, 1.00f),
    BezierPresetOption("ease_out", "Ease Out", 0.16f, 1.00f, 0.30f, 1.00f),
    BezierPresetOption("ease_in", "Ease In", 0.42f, 0.00f, 1.00f, 1.00f),
    BezierPresetOption("smooth", "Smooth", 0.42f, 0.00f, 0.58f, 1.00f),
    BezierPresetOption("snappy", "Snappy", 0.20f, 0.90f, 0.20f, 1.00f),
    BezierPresetOption("whip_pan", "Whip Pan", 0.12f, 0.98f, 0.16f, 1.00f),
    BezierPresetOption("spring_pop", "Spring Pop", 0.28f, 1.44f, 0.56f, 1.00f),
    BezierPresetOption("ease_expo", "Ease Expo", 0.87f, 0.00f, 0.13f, 1.00f),
    BezierPresetOption("overshoot", "Overshoot", 0.34f, 1.42f, 0.64f, 1.00f),
    BezierPresetOption("anticipate", "Anticipate", 0.36f, -0.35f, 0.66f, 1.00f)
)

/**
 * Phase 8 Interactive Cubic Bezier Easing Editor:
 * - Drag `P1(x1, y1)` and `P2(x2, y2)` handles directly with real-time tangent arms.
 * - Supports full overshoot headroom (`y` from `-0.45..1.45`) for springy & anticipation motion curves.
 * - Live animated velocity dot traverses the curve continuously so creators feel timing immediately.
 */
@Composable
fun KimoBezierCurveEditor(
    easing: EasingSpec,
    curveLabel: String,
    hapticsEnabled: Boolean,
    onEasingChange: (EasingSpec, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.24f)

    // Extract editable cubic Bezier control points from any EasingSpec
    val p1x = when (easing.type) {
        EasingType.LINEAR -> 0f
        EasingType.EASE_IN -> 0.42f
        EasingType.EASE_OUT -> 0f
        EasingType.EASE_IN_OUT -> 0.42f
        else -> easing.p1x.coerceIn(0f, 1f)
    }
    val p1y = when (easing.type) {
        EasingType.LINEAR -> 0f
        EasingType.EASE_IN -> 0f
        EasingType.EASE_OUT -> 0f
        EasingType.EASE_IN_OUT -> 0f
        else -> easing.p1y.coerceIn(-0.45f, 1.45f)
    }
    val p2x = when (easing.type) {
        EasingType.LINEAR -> 1f
        EasingType.EASE_IN -> 1f
        EasingType.EASE_OUT -> 0.58f
        EasingType.EASE_IN_OUT -> 0.58f
        else -> easing.p2x.coerceIn(0f, 1f)
    }
    val p2y = when (easing.type) {
        EasingType.LINEAR -> 1f
        EasingType.EASE_IN -> 1f
        EasingType.EASE_OUT -> 1f
        EasingType.EASE_IN_OUT -> 1f
        else -> easing.p2y.coerceIn(-0.45f, 1.45f)
    }

    val latestP1x by rememberUpdatedState(p1x)
    val latestP1y by rememberUpdatedState(p1y)
    val latestP2x by rememberUpdatedState(p2x)
    val latestP2y by rememberUpdatedState(p2y)
    val latestOnEasingChange by rememberUpdatedState(onEasingChange)
    var activeHandle by remember { mutableIntStateOf(0) } // 0=none, 1=P1, 2=P2

    val transition = rememberInfiniteTransition(label = "bezier_editor_dot")
    val animProgress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1550, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "bezier_dot_t"
    )
    val liveBezierSpec = remember(p1x, p1y, p2x, p2y) {
        EasingSpec(
            type = EasingType.CUBIC_BEZIER,
            p1x = p1x,
            p1y = p1y,
            p2x = p2x,
            p2y = p2y
        )
    }
    val easedDotY = remember(liveBezierSpec, animProgress) {
        MotionCurveEvaluator.evaluateEasing(liveBezierSpec, animProgress)
    }

    val yMin = -0.45f
    val yMax = 1.45f
    val ySpan = yMax - yMin
    val padX = with(density) { 18.dp.toPx() }
    val padY = with(density) { 14.dp.toPx() }
    val hitRadiusPx = with(density) { 30.dp.toPx() }
    val stageBgColor = KimoDesign.colors.mediaStageBackground

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = KimoDesign.colors.mediaStageBackground,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("motion_bezier_editor")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(12.dp)
        ) {
            // Header + Live cubic-bezier(...) coordinates + Reset
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = EditorIcons.Motion,
                        contentDescription = null,
                        tint = primaryColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Column {
                        Text(
                            text = curveLabel,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = KimoDesign.colors.mediaStageOnSurface
                        )
                        Text(
                            text = String.format(
                                Locale.US,
                                "cubic-bezier(%.2f, %.2f, %.2f, %.2f)",
                                p1x, p1y, p2x, p2y
                            ),
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = primaryColor
                        )
                    }
                }
                StudioBorderlessButton(
                    text = "Reset",
                    leadingIcon = AppIcons.Reset,
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onEasingChange(
                            EasingSpec(EasingType.CUBIC_BEZIER, 0.42f, 0f, 0.58f, 1f),
                            "Smooth"
                        )
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "bezier_reset_button"
                )
            }

            // Interactive Draggable Bezier Graph with Overshoot Headroom
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp)
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = { start ->
                                val plotW = (size.width - padX * 2f).coerceAtLeast(1f)
                                val plotH = (size.height - padY * 2f).coerceAtLeast(1f)
                                val p1Off = Offset(
                                    padX + latestP1x * plotW,
                                    padY + ((yMax - latestP1y) / ySpan) * plotH
                                )
                                val p2Off = Offset(
                                    padX + latestP2x * plotW,
                                    padY + ((yMax - latestP2y) / ySpan) * plotH
                                )
                                val d1 = hypot((start.x - p1Off.x).toDouble(), (start.y - p1Off.y).toDouble()).toFloat()
                                val d2 = hypot((start.x - p2Off.x).toDouble(), (start.y - p2Off.y).toDouble()).toFloat()
                                activeHandle = when {
                                    d1 <= hitRadiusPx && d1 <= d2 -> 1
                                    d2 <= hitRadiusPx -> 2
                                    d1 < d2 -> 1
                                    else -> 2
                                }
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                            },
                            onDragEnd = { activeHandle = 0 },
                            onDragCancel = { activeHandle = 0 },
                            onDrag = { change, _ ->
                                if (activeHandle == 0) return@detectDragGestures
                                change.consume()
                                val plotW = (size.width - padX * 2f).coerceAtLeast(1f)
                                val plotH = (size.height - padY * 2f).coerceAtLeast(1f)
                                val nx = ((change.position.x - padX) / plotW).coerceIn(0f, 1f)
                                val rawY = yMax - ((change.position.y - padY) / plotH) * ySpan
                                // Gentle magnetic snap near y=0.0 and y=1.0 baselines
                                val snappedY = when {
                                    abs(rawY) < 0.03f -> 0f
                                    abs(rawY - 1f) < 0.03f -> 1f
                                    else -> rawY.coerceIn(yMin, yMax)
                                }
                                val roundX = (nx * 100f).roundToInt() / 100f
                                val roundY = (snappedY * 100f).roundToInt() / 100f
                                val nextSpec = if (activeHandle == 1) {
                                    EasingSpec(
                                        type = EasingType.CUBIC_BEZIER,
                                        p1x = roundX,
                                        p1y = roundY,
                                        p2x = latestP2x,
                                        p2y = latestP2y
                                    )
                                } else {
                                    EasingSpec(
                                        type = EasingType.CUBIC_BEZIER,
                                        p1x = latestP1x,
                                        p1y = latestP1y,
                                        p2x = roundX,
                                        p2y = roundY
                                    )
                                }
                                latestOnEasingChange(nextSpec, "Custom Bezier")
                            }
                        )
                    }
                    .testTag("motion_bezier_canvas")
            ) {
                val plotW = (size.width - padX * 2f).coerceAtLeast(1f)
                val plotH = (size.height - padY * 2f).coerceAtLeast(1f)
                fun mapX(nx: Float): Float = padX + nx * plotW
                fun mapY(ny: Float): Float = padY + ((yMax - ny) / ySpan) * plotH

                val p0 = Offset(mapX(0f), mapY(0f))
                val p3 = Offset(mapX(1f), mapY(1f))
                val p1 = Offset(mapX(p1x), mapY(p1y))
                val p2 = Offset(mapX(p2x), mapY(p2y))

                // 0.0 & 1.0 baseline guides + 0.5 centerline + overshoot zone boundaries
                listOf(0f, 0.5f, 1f).forEach { yVal ->
                    val yPx = mapY(yVal)
                    drawLine(
                        color = if (yVal == 0.5f) gridColor.copy(alpha = 0.45f) else gridColor,
                        start = Offset(padX, yPx),
                        end = Offset(padX + plotW, yPx),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = if (yVal == 0.5f) PathEffect.dashPathEffect(floatArrayOf(6f, 6f)) else null
                    )
                }
                // Vertical 0, 0.5, 1 guides
                listOf(0f, 0.5f, 1f).forEach { xVal ->
                    drawLine(
                        color = gridColor.copy(alpha = 0.55f),
                        start = Offset(mapX(xVal), mapY(1f)),
                        end = Offset(mapX(xVal), mapY(0f)),
                        strokeWidth = 1.dp.toPx()
                    )
                }
                // Linear diagonal reference
                drawLine(
                    color = gridColor.copy(alpha = 0.65f),
                    start = p0,
                    end = p3,
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))
                )

                // Tangent arms from P0->P1 and P3->P2
                drawLine(
                    color = primaryColor.copy(alpha = 0.65f),
                    start = p0,
                    end = p1,
                    strokeWidth = 1.8.dp.toPx(),
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = secondaryColor.copy(alpha = 0.65f),
                    start = p3,
                    end = p2,
                    strokeWidth = 1.8.dp.toPx(),
                    cap = StrokeCap.Round
                )

                // Sampled Cubic Bezier Curve Path
                val curvePath = Path()
                val steps = 60
                for (i in 0..steps) {
                    val x = i / steps.toFloat()
                    val y = MotionCurveEvaluator.solveCubicBezier(p1x, p1y, p2x, p2y, x)
                    val cx = mapX(x)
                    val cy = mapY(y)
                    if (i == 0) curvePath.moveTo(cx, cy) else curvePath.lineTo(cx, cy)
                }
                drawPath(
                    path = curvePath,
                    color = primaryColor,
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )

                // Endpoints P0 & P3
                drawCircle(color = Color.White.copy(alpha = 0.72f), radius = 4.dp.toPx(), center = p0)
                drawCircle(color = Color.White.copy(alpha = 0.72f), radius = 4.dp.toPx(), center = p3)

                // Animated motion dot traveling along the curve
                val dotCenter = Offset(mapX(animProgress), mapY(easedDotY))
                drawCircle(color = Color.White.copy(alpha = 0.25f), radius = 9.dp.toPx(), center = dotCenter)
                drawCircle(color = Color.White, radius = 4.5.dp.toPx(), center = dotCenter)

                // Draggable P1 Handle
                if (activeHandle == 1) {
                    drawCircle(color = primaryColor.copy(alpha = 0.28f), radius = 16.dp.toPx(), center = p1)
                }
                drawCircle(color = stageBgColor, radius = 8.dp.toPx(), center = p1)
                drawCircle(color = primaryColor, radius = 8.dp.toPx(), center = p1, style = Stroke(width = 2.6.dp.toPx()))

                // Draggable P2 Handle
                if (activeHandle == 2) {
                    drawCircle(color = secondaryColor.copy(alpha = 0.28f), radius = 16.dp.toPx(), center = p2)
                }
                drawCircle(color = stageBgColor, radius = 8.dp.toPx(), center = p2)
                drawCircle(color = secondaryColor, radius = 8.dp.toPx(), center = p2, style = Stroke(width = 2.6.dp.toPx()))
            }

            // Quick Easing Presets Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                BEZIER_PRESETS.forEach { preset ->
                    val isMatched = abs(p1x - preset.p1x) < 0.03f &&
                        abs(p1y - preset.p1y) < 0.03f &&
                        abs(p2x - preset.p2x) < 0.03f &&
                        abs(p2y - preset.p2y) < 0.03f
                    StudioSelectableChip(
                        label = preset.label,
                        selected = isMatched,
                        darkChrome = true,
                        onClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onEasingChange(
                                EasingSpec(
                                    type = EasingType.CUBIC_BEZIER,
                                    p1x = preset.p1x,
                                    p1y = preset.p1y,
                                    p2x = preset.p2x,
                                    p2y = preset.p2y
                                ),
                                preset.label
                            )
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "bezier_preset_${preset.id}"
                    )
                }
            }
        }
    }
}
