package com.kimo.design.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kimo.design.tokens.KimoHaptics
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Pure logarithmic rubber-band overscroll math for resizable bottom drawers & floating tool trays.
 * Allows gentle elastic pull beyond [maxDp] while dragging so the drawer feels physically anchored,
 * then springs smoothly back to [maxDp] on release.
 */
fun computeDrawerRubberBandHeightDp(
    rawTargetDp: Float,
    minDp: Float,
    maxDp: Float,
    maxOvershootDp: Float = 38f
): Float {
    if (rawTargetDp <= maxDp) return rawTargetDp.coerceAtLeast(minDp)
    val excess = rawTargetDp - maxDp
    val damped = (maxOvershootDp * excess) / (excess + maxOvershootDp * 2.2f)
    return maxDp + damped
}

/**
 * Rolling mechanical odometer counter for timecodes (`00:14.2`), zoom readouts (`1.5x`),
 * countdowns, and percentages. Individual digits roll vertically up when increasing and down when
 * decreasing, while punctuation stays fixed with tabular figures (`tnum`) to prevent layout jitter.
 */
@Composable
fun StudioOdometerText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    fontWeight: FontWeight? = null
) {
    val tabularStyle = remember(style, fontWeight) {
        style.copy(
            fontWeight = fontWeight ?: style.fontWeight,
            fontFeatureSettings = "tnum"
        )
    }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        text.forEachIndexed { index, ch ->
            if (ch.isDigit()) {
                AnimatedContent(
                    targetState = ch,
                    transitionSpec = {
                        val increasing = targetState > initialState || (initialState == '9' && targetState == '0')
                        val enterOffset: (Int) -> Int = { h -> if (increasing) h else -h }
                        val exitOffset: (Int) -> Int = { h -> if (increasing) -h else h }
                        (slideInVertically(
                            animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
                            initialOffsetY = enterOffset
                        ) + fadeIn(tween(110))) togetherWith (slideOutVertically(
                            animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
                            targetOffsetY = exitOffset
                        ) + fadeOut(tween(100)))
                    },
                    label = "odometer_digit_$index"
                ) { digit ->
                    Text(
                        text = digit.toString(),
                        style = tabularStyle,
                        color = color,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            } else {
                Text(
                    text = ch.toString(),
                    style = tabularStyle,
                    color = color,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

/**
 * Cinema-grade recording tally dot with a softly breathing perimeter halo while [active].
 */
@Composable
fun StudioTallyDot(
    active: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
    dotSize: Dp = 9.dp
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(dotSize + 6.dp)
    ) {
        if (active) {
            val infinite = rememberInfiniteTransition(label = "studio_tally_pulse")
            val pulse by infinite.animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 1050, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "studio_tally_halo"
            )
            Box(
                modifier = Modifier
                    .size(dotSize + 6.dp)
                    .graphicsLayer {
                        val s = 0.72f + 0.42f * pulse
                        scaleX = s
                        scaleY = s
                        alpha = (1f - pulse) * 0.48f
                    }
                    .clip(CircleShape)
                    .background(color)
            )
            Box(
                modifier = Modifier
                    .size(dotSize)
                    .graphicsLayer { alpha = 0.72f + 0.28f * pulse }
                    .clip(CircleShape)
                    .background(color)
            )
        } else {
            Box(
                modifier = Modifier
                    .size(dotSize)
                    .graphicsLayer { alpha = 0.78f }
                    .clip(CircleShape)
                    .background(color)
            )
        }
    }
}

/**
 * Live reactive audio spectrum with damped spring-like attack and smooth gravity decay so
 * voiceover and mic meters feel organic and fluid instead of jittery.
 *
 * Frame-clock loop automatically stops once bars settle when [active] is false so idle views
 * consume zero CPU/GPU frames.
 */
@Composable
fun StudioReactiveWaveform(
    peaks: List<Float>,
    active: Boolean,
    activeColor: Color,
    idleColor: Color,
    modifier: Modifier = Modifier,
    barCount: Int = 32,
    peakCapColor: Color = activeColor.copy(alpha = 0.75f)
) {
    val latestPeaks by rememberUpdatedState(peaks)
    val latestActive by rememberUpdatedState(active)

    val smoothedLevels = remember(barCount) { FloatArray(barCount) { 0.08f } }
    val peakCaps = remember(barCount) { FloatArray(barCount) { 0.08f } }
    var renderTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(barCount, active, peaks) {
        var lastNanos = 0L
        var keepRunning = true
        while (keepRunning) {
            withFrameNanos { now ->
                val dt = if (lastNanos == 0L) 0.016f else ((now - lastNanos) / 1_000_000_000f).coerceIn(0.004f, 0.05f)
                lastNanos = now
                val src = latestPeaks
                var anyChanged = false
                val attackRate = (dt * 24f).coerceIn(0.12f, 0.85f)
                val decayRate = (dt * 7.5f).coerceIn(0.05f, 0.45f)
                val capGravity = dt * 0.42f

                for (i in 0 until barCount) {
                    val srcIdx = src.size - barCount + i
                    val target = if (srcIdx in src.indices) {
                        src[srcIdx].coerceIn(0.06f, 1f)
                    } else if (latestActive) {
                        0.09f
                    } else {
                        0.07f
                    }
                    val cur = smoothedLevels[i]
                    val next = if (target > cur) {
                        cur + (target - cur) * attackRate
                    } else {
                        cur + (target - cur) * decayRate
                    }
                    if (abs(next - target) > 0.004f) {
                        smoothedLevels[i] = next
                        anyChanged = true
                    } else if (abs(cur - target) > 0.0005f) {
                        smoothedLevels[i] = target
                        anyChanged = true
                    }

                    val prevCap = peakCaps[i]
                    val nextCap = if (smoothedLevels[i] >= prevCap) {
                        smoothedLevels[i]
                    } else {
                        (prevCap - capGravity).coerceAtLeast(smoothedLevels[i])
                    }
                    if (abs(nextCap - prevCap) > 0.002f) {
                        peakCaps[i] = nextCap
                        anyChanged = true
                    } else {
                        peakCaps[i] = smoothedLevels[i]
                    }
                }
                if (anyChanged || latestActive) {
                    renderTick = (renderTick + 1) and 0x7FFFFFFF
                }
                keepRunning = latestActive || anyChanged
            }
        }
    }

    Canvas(modifier = modifier) {
        // Read frame tick so Canvas invalidates strictly when bar physics move
        val tickRead = renderTick
        if (tickRead < 0) return@Canvas

        val count = barCount.coerceAtLeast(4)
        val slotW = size.width / count
        val barW = (slotW * 0.56f).coerceAtLeast(2.5f)
        val centerY = size.height / 2f
        val srcSize = peaks.size

        for (i in 0 until count) {
            val hasData = (srcSize - count + i) in 0 until srcSize
            val level = smoothedLevels[i]
            val cap = peakCaps[i]
            val barH = (level * size.height * 0.88f).coerceAtLeast(3.5f)
            val x = i * slotW + (slotW - barW) / 2f
            val color = if (hasData) activeColor else idleColor

            drawRoundRect(
                color = color,
                topLeft = Offset(x, centerY - barH / 2f),
                size = Size(barW, barH),
                cornerRadius = CornerRadius(barW / 2f, barW / 2f)
            )

            // Crisp floating peak-hold dot when active audio exceeds baseline
            if (hasData && active && cap > 0.22f) {
                val capOffset = (cap * size.height * 0.46f).coerceIn(4f, centerY - 2f)
                drawCircle(
                    color = peakCapColor,
                    radius = (barW * 0.36f).coerceIn(1.2f, 2.2f),
                    center = Offset(x + barW / 2f, centerY - capOffset)
                )
                drawCircle(
                    color = peakCapColor,
                    radius = (barW * 0.36f).coerceIn(1.2f, 2.2f),
                    center = Offset(x + barW / 2f, centerY + capOffset)
                )
            }
        }
    }
}

/**
 * Subtle radial amplitude ripple rings behind live mic capture buttons synced directly to real
 * microphone amplitude (`0f..1f`).
 */
@Composable
fun StudioMicAmplitudeRipple(
    active: Boolean,
    amplitude: Float,
    color: Color,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val smoothAmp by animateFloatAsState(
        targetValue = if (active) amplitude.coerceIn(0.05f, 1f) else 0f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        label = "mic_ripple_amp"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
    ) {
        if (active || smoothAmp > 0.02f) {
            val infinite = rememberInfiniteTransition(label = "mic_ripple_phase")
            val phase by infinite.animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 1250, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart
                ),
                label = "mic_ripple_wave"
            )
            Canvas(modifier = Modifier.matchParentSize()) {
                val baseRadius = (size.minDimension * 0.36f).coerceAtLeast(18f)
                val maxExpand = (size.minDimension * 0.20f) * (0.45f + 0.55f * smoothAmp)
                for (ring in 0..1) {
                    val p = (phase + ring * 0.5f) % 1f
                    val r = baseRadius + maxExpand * p
                    val a = ((1f - p) * (0.28f + 0.38f * smoothAmp)).coerceIn(0f, 0.66f)
                    drawCircle(
                        color = color.copy(alpha = a),
                        radius = r,
                        style = Stroke(width = (2.2f - 1.2f * p).dp.toPx())
                    )
                }
            }
        }
        content()
    }
}

/**
 * Tactile fisheye rotary tick-mark ruler wheel for precision adjustments (Rotation, Speed,
 * Exposure, Zoom) where ticks compress perspectivally toward the edges and illuminate near center.
 */
@Composable
fun StudioTactileRotaryDial(
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    step: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    onValueChangeFinished: () -> Unit = {},
    label: String = "",
    valueFormatter: (Float) -> String = { "${it.roundToInt()}" },
    majorEverySteps: Int = 5,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    hapticsEnabled: Boolean = true,
    testTag: String = "studio_tactile_rotary_dial"
) {
    val view = LocalView.current
    val scheme = MaterialTheme.colorScheme
    val minV = valueRange.start
    val maxV = valueRange.endInclusive.coerceAtLeast(minV + step)
    val safeStep = step.coerceAtLeast(0.01f)
    val latestOnChange by rememberUpdatedState(onValueChange)
    val latestOnFinished by rememberUpdatedState(onValueChangeFinished)
    val latestHaptics by rememberUpdatedState(hapticsEnabled)

    var workingValue by remember { mutableFloatStateOf(value.coerceIn(minV, maxV)) }
    var isDragging by remember { mutableStateOf(false) }

    LaunchedEffect(value, isDragging) {
        if (!isDragging) {
            workingValue = value.coerceIn(minV, maxV)
        }
    }

    val displayedValue by animateFloatAsState(
        targetValue = workingValue,
        animationSpec = if (isDragging) {
            spring(dampingRatio = 1f, stiffness = 2200f)
        } else {
            spring(dampingRatio = 0.85f, stiffness = 520f)
        },
        label = "rotary_dial_value"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag(testTag),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (label.isNotBlank()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant
                )
                StudioOdometerText(
                    text = valueFormatter(displayedValue),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = accentColor
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp)
                .pointerInput(minV, maxV, safeStep) {
                    var lastTickIndex = ((workingValue - minV) / safeStep).roundToInt()
                    detectHorizontalDragGestures(
                        onDragStart = {
                            isDragging = true
                            lastTickIndex = ((workingValue - minV) / safeStep).roundToInt()
                        },
                        onDragEnd = {
                            isDragging = false
                            latestOnFinished()
                        },
                        onDragCancel = {
                            isDragging = false
                            latestOnFinished()
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            val pxPerStep = 14f
                            val deltaVal = -(dragAmount / pxPerStep) * safeStep
                            val nextVal = (workingValue + deltaVal).coerceIn(minV, maxV)
                            workingValue = nextVal
                            val nextTick = ((nextVal - minV) / safeStep).roundToInt()
                            if (nextTick != lastTickIndex) {
                                lastTickIndex = nextTick
                                if (nextTick % majorEverySteps == 0) {
                                    KimoHaptics.performSegmentSelect(view, latestHaptics)
                                } else {
                                    KimoHaptics.performSnapTick(view, latestHaptics)
                                }
                            }
                            latestOnChange(nextVal)
                        }
                    )
                }
        ) {
            val tickColor = scheme.onSurface
            Canvas(modifier = Modifier.fillMaxSize()) {
                val centerX = size.width / 2f
                val halfSpanPx = size.width * 0.46f
                val visibleStepsEachSide = 18
                val currentStepFloat = (displayedValue - minV) / safeStep
                val totalSteps = ((maxV - minV) / safeStep).roundToInt().coerceAtLeast(1)
                val minVisibleStep = (currentStepFloat.roundToInt() - visibleStepsEachSide).coerceAtLeast(0)
                val maxVisibleStep = (currentStepFloat.roundToInt() + visibleStepsEachSide).coerceAtMost(totalSteps)

                for (s in minVisibleStep..maxVisibleStep) {
                    val deltaSteps = s - currentStepFloat
                    val norm = (deltaSteps / visibleStepsEachSide.toFloat()).coerceIn(-1f, 1f)
                    // Fisheye cylindrical projection: ticks compress gracefully near edges
                    val theta = norm * (PI.toFloat() * 0.46f)
                    val x = centerX + sin(theta) * halfSpanPx
                    val edgeFalloff = cos(theta).coerceIn(0.15f, 1f)
                    val isMajor = s % majorEverySteps == 0
                    val nearCenter = abs(deltaSteps) < 0.55f

                    val tickHeight = when {
                        nearCenter -> size.height * 0.62f
                        isMajor -> size.height * 0.48f * (0.65f + 0.35f * edgeFalloff)
                        else -> size.height * 0.28f * (0.60f + 0.40f * edgeFalloff)
                    }
                    val topY = (size.height - tickHeight) / 2f
                    val color = when {
                        nearCenter -> accentColor
                        isMajor -> tickColor.copy(alpha = 0.78f * edgeFalloff)
                        else -> tickColor.copy(alpha = 0.36f * edgeFalloff)
                    }

                    drawLine(
                        color = color,
                        start = Offset(x, topY),
                        end = Offset(x, topY + tickHeight),
                        strokeWidth = if (isMajor || nearCenter) 2.dp.toPx() else 1.2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }

                // Crisp fixed center indicator hairline + soft glow
                drawLine(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            accentColor.copy(alpha = 0.2f),
                            accentColor,
                            accentColor.copy(alpha = 0.2f)
                        )
                    ),
                    start = Offset(centerX, 2.dp.toPx()),
                    end = Offset(centerX, size.height - 2.dp.toPx()),
                    strokeWidth = 2.6.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
        }
    }
}

/**
 * Lightweight staggered fade + scale + vertical-lift reveal for the first visible cards when a
 * grid/drawer opens. Capped strictly to `index < 6` so fast scrolling down large lists stays 60fps.
 */
@Composable
fun StudioStaggeredReveal(
    index: Int,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val shouldAnimate = index in 0..5
    val progress = remember { Animatable(if (shouldAnimate) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (shouldAnimate) {
            kotlinx.coroutines.delay((index * 26L).coerceAtMost(130L))
            progress.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.82f,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }
    }

    Box(
        modifier = modifier.graphicsLayer {
            val p = progress.value
            alpha = p
            val s = 0.94f + 0.06f * p
            scaleX = s
            scaleY = s
            translationY = (1f - p) * 14f
        }
    ) {
        content()
    }
}
