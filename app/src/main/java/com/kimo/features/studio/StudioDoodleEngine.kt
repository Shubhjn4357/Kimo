package com.kimo.features.studio

import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import com.kimo.core.model.DoodleAnimationType
import com.kimo.core.model.DoodleBrushStyle
import com.kimo.core.model.DoodleLayerSpec
import com.kimo.core.model.DoodlePoint
import com.kimo.core.model.DoodleStrokeSpec
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Pure deterministic animation & rendering engine for Kimo Animated Doodles.
 * Drives both live 60fps Jetpack Compose Canvas rendering (while drawing and during playback)
 * and exact frame-accurate Android Canvas burn-in during MP4 export.
 */
enum class DoodleQuickStamp(val label: String) {
    ARROW("Arrow"),
    CIRCLE("Circle"),
    UNDERLINE("Underline"),
    STAR("Star"),
    HEART("Heart"),
    CHECK("Check"),
    SPARKLE("Sparkle"),
    BRACKET("Bracket")
}

object StudioDoodleEngine {

    /**
     * Generates smooth normalized [0..1] polyline points for instant hand-drawn animated
     * vector stamps (matching Instagram Edits / Procreate callout graphics).
     */
    fun generateStampPoints(
        stamp: DoodleQuickStamp,
        centerX: Float = 0.5f,
        centerY: Float = 0.5f,
        radius: Float = 0.19f
    ): List<DoodlePoint> {
        val cx = centerX.coerceIn(0.18f, 0.82f)
        val cy = centerY.coerceIn(0.18f, 0.82f)
        val r = radius.coerceIn(0.08f, 0.34f)
        fun pt(dx: Float, dy: Float) = DoodlePoint(
            x = (cx + dx * r).coerceIn(0.02f, 0.98f),
            y = (cy + dy * r).coerceIn(0.02f, 0.98f)
        )
        return when (stamp) {
            DoodleQuickStamp.ARROW -> listOf(
                pt(-0.95f, 0.45f),
                pt(-0.55f, 0.15f),
                pt(-0.10f, -0.08f),
                pt(0.40f, -0.24f),
                pt(0.88f, -0.34f),
                pt(0.46f, -0.64f),
                pt(0.88f, -0.34f),
                pt(0.58f, 0.14f)
            )

            DoodleQuickStamp.CIRCLE -> {
                val steps = 28
                (0..steps).map { i ->
                    // Slightly organic hand-drawn overshoot past 360 deg
                    val t = i.toFloat() / steps.toFloat()
                    val angle = -PI.toFloat() * 0.5f + t * 2.12f * PI.toFloat()
                    val wobble = 1f + 0.045f * sin(angle * 3f)
                    pt(cos(angle) * wobble, sin(angle) * 0.78f * wobble)
                }
            }

            DoodleQuickStamp.UNDERLINE -> {
                val steps = 18
                (0..steps).map { i ->
                    val t = i.toFloat() / steps.toFloat()
                    val x = -1.1f + 2.2f * t
                    val y = 0.16f * sin(t * PI.toFloat() * 2.2f) - 0.08f * t
                    pt(x, y)
                }
            }

            DoodleQuickStamp.STAR -> {
                val spikes = 5
                val out = ArrayList<DoodlePoint>(spikes * 2 + 2)
                for (i in 0..(spikes * 2)) {
                    val angle = -PI.toFloat() * 0.5f + i * (PI.toFloat() / spikes)
                    val mag = if (i % 2 == 0) 1.0f else 0.42f
                    out.add(pt(cos(angle) * mag, sin(angle) * mag))
                }
                out
            }

            DoodleQuickStamp.HEART -> {
                val steps = 28
                (0..steps).map { i ->
                    val t = (i.toFloat() / steps.toFloat()) * 2f * PI.toFloat()
                    val hx = 16f * sin(t) * sin(t) * sin(t)
                    val hy = -(13f * cos(t) - 5f * cos(2f * t) - 2f * cos(3f * t) - cos(4f * t))
                    pt(hx / 17f, hy / 17f)
                }
            }

            DoodleQuickStamp.CHECK -> listOf(
                pt(-0.85f, 0.05f),
                pt(-0.55f, 0.34f),
                pt(-0.24f, 0.62f),
                pt(0.14f, 0.14f),
                pt(0.52f, -0.34f),
                pt(0.92f, -0.76f)
            )

            DoodleQuickStamp.SPARKLE -> {
                val steps = 24
                (0..steps).map { i ->
                    val t = (i.toFloat() / steps.toFloat()) * 2f * PI.toFloat()
                    val c = cos(t)
                    val s = sin(t)
                    // 4-point astroid sparkle curve
                    pt(c * c * c * 1.08f, s * s * s * 1.08f)
                }
            }

            DoodleQuickStamp.BRACKET -> listOf(
                pt(-0.42f, -0.92f),
                pt(-0.88f, -0.92f),
                pt(-0.88f, 0.0f),
                pt(-0.88f, 0.92f),
                pt(-0.42f, 0.92f)
            )
        }
    }

    data class StrokeRenderWindow(
        val startFraction: Float,
        val endFraction: Float,
        val scaleFactor: Float,
        val alphaMultiplier: Float,
        val glowPulse: Float,
        val dashPhaseNorm: Float,
        val hueShiftDegrees: Float,
        val boilStep: Int,
        val showSparkleTip: Boolean
    )

    /**
     * Evaluates deterministic animation window for a doodle layer at [localUs] within [clipDurationUs].
     * When [previewElapsedSec] is provided (e.g. while drawing or previewing tiles), loops cleanly.
     */
    fun evaluateAnimationWindow(
        animation: DoodleAnimationType,
        localUs: Long,
        clipDurationUs: Long,
        speed: Float = 1.0f,
        loopAnimation: Boolean = true,
        isPausedAtZero: Boolean = false
    ): StrokeRenderWindow {
        val safeSpeed = speed.coerceIn(0.25f, 3.0f)
        val safeDur = clipDurationUs.coerceAtLeast(300_000L)
        val sec = (localUs.coerceAtLeast(0L) / 1_000_000f) * safeSpeed
        val rawProgress = (localUs.coerceAtLeast(0L).toFloat() / safeDur.toFloat()) * safeSpeed

        if (isPausedAtZero && animation != DoodleAnimationType.STATIC) {
            return StrokeRenderWindow(
                startFraction = 0f,
                endFraction = 1f,
                scaleFactor = 1f,
                alphaMultiplier = 1f,
                glowPulse = 0.7f,
                dashPhaseNorm = 0f,
                hueShiftDegrees = 0f,
                boilStep = 0,
                showSparkleTip = false
            )
        }

        val cycleProgress = if (loopAnimation) (sec % 2.4f) / 2.4f else rawProgress.coerceIn(0f, 1f)

        return when (animation) {
            DoodleAnimationType.STATIC -> StrokeRenderWindow(
                startFraction = 0f,
                endFraction = 1f,
                scaleFactor = 1f,
                alphaMultiplier = 1f,
                glowPulse = 0.5f,
                dashPhaseNorm = 0f,
                hueShiftDegrees = 0f,
                boilStep = 0,
                showSparkleTip = false
            )

            DoodleAnimationType.DRAW_ON -> {
                val drawDurationSec = (1.35f / safeSpeed).coerceIn(0.35f, 3.5f)
                val p = if (loopAnimation) {
                    val phase = (sec % (drawDurationSec + 0.9f)) / drawDurationSec
                    easeOutCubic(phase.coerceIn(0f, 1f))
                } else {
                    easeOutCubic((localUs / 1_000_000f / drawDurationSec).coerceIn(0f, 1f))
                }
                StrokeRenderWindow(
                    startFraction = 0f,
                    endFraction = p.coerceIn(0.02f, 1f),
                    scaleFactor = 1f,
                    alphaMultiplier = 1f,
                    glowPulse = 0.55f,
                    dashPhaseNorm = 0f,
                    hueShiftDegrees = 0f,
                    boilStep = 0,
                    showSparkleTip = false
                )
            }

            DoodleAnimationType.WIGGLE_BOIL -> {
                val boilStep = (sec * 8f).toInt()
                StrokeRenderWindow(
                    startFraction = 0f,
                    endFraction = 1f,
                    scaleFactor = 1f,
                    alphaMultiplier = 1f,
                    glowPulse = 0.5f,
                    dashPhaseNorm = 0f,
                    hueShiftDegrees = 0f,
                    boilStep = boilStep,
                    showSparkleTip = false
                )
            }

            DoodleAnimationType.NEON_PULSE -> {
                val pulse = 0.5f + 0.5f * sin(sec * 2f * PI.toFloat() * 1.4f)
                StrokeRenderWindow(
                    startFraction = 0f,
                    endFraction = 1f,
                    scaleFactor = 1f + 0.025f * pulse,
                    alphaMultiplier = 0.78f + 0.22f * pulse,
                    glowPulse = 0.35f + 0.65f * pulse,
                    dashPhaseNorm = 0f,
                    hueShiftDegrees = 0f,
                    boilStep = 0,
                    showSparkleTip = false
                )
            }

            DoodleAnimationType.SPARKLE_TRAIL -> {
                val drawDur = (1.5f / safeSpeed).coerceIn(0.4f, 3.5f)
                val phase = (sec % (drawDur + 0.75f)) / drawDur
                val endFrac = easeOutCubic(phase.coerceIn(0f, 1f))
                StrokeRenderWindow(
                    startFraction = 0f,
                    endFraction = endFrac.coerceIn(0.03f, 1f),
                    scaleFactor = 1f,
                    alphaMultiplier = 1f,
                    glowPulse = 0.85f,
                    dashPhaseNorm = 0f,
                    hueShiftDegrees = 0f,
                    boilStep = 0,
                    showSparkleTip = phase <= 1.08f
                )
            }

            DoodleAnimationType.BOUNCE_POP -> {
                val p = (cycleProgress * 2.2f).coerceIn(0f, 1f)
                val elastic = if (p < 0.6f) {
                    val t = p / 0.6f
                    0.25f + 0.90f * easeOutCubic(t)
                } else {
                    val t = (p - 0.6f) / 0.4f
                    1.15f - 0.15f * easeOutCubic(t)
                }
                StrokeRenderWindow(
                    startFraction = 0f,
                    endFraction = 1f,
                    scaleFactor = elastic.coerceIn(0.2f, 1.25f),
                    alphaMultiplier = (p * 2.4f).coerceIn(0.1f, 1f),
                    glowPulse = 0.6f,
                    dashPhaseNorm = 0f,
                    hueShiftDegrees = 0f,
                    boilStep = 0,
                    showSparkleTip = false
                )
            }

            DoodleAnimationType.DASH_FLOW -> StrokeRenderWindow(
                startFraction = 0f,
                endFraction = 1f,
                scaleFactor = 1f,
                alphaMultiplier = 1f,
                glowPulse = 0.55f,
                dashPhaseNorm = (sec * 1.6f) % 1f,
                hueShiftDegrees = 0f,
                boilStep = 0,
                showSparkleTip = false
            )

            DoodleAnimationType.DRAW_AND_ERASE -> {
                val phase = (sec % 2.8f) / 2.8f
                val (startF, endF) = when {
                    phase < 0.42f -> 0f to easeOutCubic(phase / 0.42f)
                    phase < 0.64f -> 0f to 1f
                    else -> easeOutCubic((phase - 0.64f) / 0.36f) to 1f
                }
                StrokeRenderWindow(
                    startFraction = startF.coerceIn(0f, 0.98f),
                    endFraction = endF.coerceIn((startF + 0.02f).coerceAtMost(1f), 1f),
                    scaleFactor = 1f,
                    alphaMultiplier = 1f,
                    glowPulse = 0.6f,
                    dashPhaseNorm = 0f,
                    hueShiftDegrees = 0f,
                    boilStep = 0,
                    showSparkleTip = phase < 0.45f
                )
            }

            DoodleAnimationType.RAINBOW_SHIFT -> StrokeRenderWindow(
                startFraction = 0f,
                endFraction = 1f,
                scaleFactor = 1f,
                alphaMultiplier = 1f,
                glowPulse = 0.72f,
                dashPhaseNorm = 0f,
                hueShiftDegrees = (sec * 135f) % 360f,
                boilStep = 0,
                showSparkleTip = false
            )
        }
    }

    /**
     * Extracts sub-polyline between [startFrac] and [endFrac] along a normalized stroke,
     * applying optional indie hand-drawn boil jitter when [boilStep] != 0.
     */
    fun sliceStrokePoints(
        points: List<DoodlePoint>,
        startFrac: Float,
        endFrac: Float,
        boilStep: Int = 0,
        strokeSeed: Int = 0
    ): List<DoodlePoint> {
        if (points.size < 2) return points
        val clampedStart = startFrac.coerceIn(0f, 1f)
        val clampedEnd = endFrac.coerceIn(clampedStart, 1f)
        val totalSegs = points.lastIndex
        val startPos = clampedStart * totalSegs
        val endPos = clampedEnd * totalSegs
        val startIdx = startPos.toInt().coerceIn(0, totalSegs)
        val endIdx = endPos.toInt().coerceIn(startIdx, totalSegs)

        val out = ArrayList<DoodlePoint>((endIdx - startIdx) + 3)
        // Interpolated start point
        if (startIdx < totalSegs) {
            val frac = startPos - startIdx
            out.add(lerpPoint(points[startIdx], points[startIdx + 1], frac))
        } else {
            out.add(points[startIdx])
        }
        for (i in (startIdx + 1)..endIdx) {
            out.add(points[i])
        }
        if (endIdx < totalSegs) {
            val frac = endPos - endIdx
            if (frac > 0.001f) {
                out.add(lerpPoint(points[endIdx], points[endIdx + 1], frac))
            }
        }

        if (boilStep == 0 || out.size < 2) return out
        return out.mapIndexed { idx, pt ->
            val h1 = sin((idx * 12.9898f + boilStep * 78.233f + strokeSeed * 3.17f).toDouble()).toFloat()
            val h2 = cos((idx * 39.346f + boilStep * 11.135f + strokeSeed * 5.29f).toDouble()).toFloat()
            DoodlePoint(
                x = (pt.x + h1 * 0.0042f).coerceIn(0f, 1f),
                y = (pt.y + h2 * 0.0042f).coerceIn(0f, 1f)
            )
        }
    }

    /**
     * Simplifies raw pointer strokes slightly to keep serialized JSON tiny & silky smooth.
     */
    fun simplifyStroke(raw: List<DoodlePoint>, minDistNorm: Float = 0.0045f): List<DoodlePoint> {
        if (raw.size <= 2) return raw
        val out = ArrayList<DoodlePoint>(raw.size)
        out.add(raw.first())
        var last = raw.first()
        for (i in 1 until raw.lastIndex) {
            val p = raw[i]
            val d = hypot((p.x - last.x).toDouble(), (p.y - last.y).toDouble()).toFloat()
            if (d >= minDistNorm) {
                out.add(p)
                last = p
            }
        }
        out.add(raw.last())
        return out
    }

    /**
     * Renders an animated [DoodleLayerSpec] into a Compose [DrawScope].
     */
    fun DrawScope.drawAnimatedDoodleLayer(
        spec: DoodleLayerSpec,
        localUs: Long,
        clipDurationUs: Long,
        isPausedAtZero: Boolean = false
    ) {
        if (spec.strokes.isEmpty()) return
        val window = evaluateAnimationWindow(
            animation = spec.animation,
            localUs = localUs,
            clipDurationUs = clipDurationUs,
            speed = spec.animationSpeed,
            loopAnimation = spec.loopAnimation,
            isPausedAtZero = isPausedAtZero
        )
        val totalStrokes = spec.strokes.size.coerceAtLeast(1)
        val minDim = size.minDimension.coerceAtLeast(1f)
        val centerX = size.width * 0.5f
        val centerY = size.height * 0.5f

        spec.strokes.forEachIndexed { strokeIdx, stroke ->
            if (stroke.points.size < 2) return@forEachIndexed

            // Distribute progressive Draw-On / Draw-and-Erase across strokes in sequence
            val segSpan = 1f / totalStrokes.toFloat()
            val segStart = strokeIdx * segSpan
            val segEnd = (strokeIdx + 1) * segSpan
            val localStart = ((window.startFraction - segStart) / segSpan).coerceIn(0f, 1f)
            val localEnd = ((window.endFraction - segStart) / segSpan).coerceIn(0f, 1f)
            if (localEnd <= localStart + 0.002f) return@forEachIndexed

            val sliced = sliceStrokePoints(
                points = stroke.points,
                startFrac = localStart,
                endFrac = localEnd,
                boilStep = window.boilStep,
                strokeSeed = strokeIdx * 17 + stroke.id.hashCode()
            )
            if (sliced.size < 2) return@forEachIndexed

            val baseColor = if (window.hueShiftDegrees > 0.1f) {
                shiftHue(Color(stroke.colorHex), window.hueShiftDegrees + strokeIdx * 36f)
            } else {
                Color(stroke.colorHex)
            }
            val effectiveAlpha = (stroke.opacity * window.alphaMultiplier * when (stroke.brushStyle) {
                DoodleBrushStyle.HIGHLIGHTER -> 0.48f
                else -> 1f
            }).coerceIn(0.05f, 1f)

            val strokePx = (stroke.strokeWidthNorm * minDim).coerceIn(2.5f, minDim * 0.12f)
            val path = Path().apply {
                val first = scalePoint(sliced.first(), centerX, centerY, size.width, size.height, window.scaleFactor)
                moveTo(first.x, first.y)
                for (i in 1 until sliced.size) {
                    val prev = scalePoint(sliced[i - 1], centerX, centerY, size.width, size.height, window.scaleFactor)
                    val curr = scalePoint(sliced[i], centerX, centerY, size.width, size.height, window.scaleFactor)
                    val midX = (prev.x + curr.x) * 0.5f
                    val midY = (prev.y + curr.y) * 0.5f
                    quadraticTo(prev.x, prev.y, midX, midY)
                }
                val last = scalePoint(sliced.last(), centerX, centerY, size.width, size.height, window.scaleFactor)
                lineTo(last.x, last.y)
            }

            val dashEffect = when {
                spec.animation == DoodleAnimationType.DASH_FLOW -> {
                    val dashLen = max(strokePx * 2.4f, 10f)
                    val gapLen = max(strokePx * 1.5f, 7f)
                    PathEffect.dashPathEffect(
                        intervals = floatArrayOf(dashLen, gapLen),
                        phase = -window.dashPhaseNorm * (dashLen + gapLen) * 2f
                    )
                }
                stroke.brushStyle == DoodleBrushStyle.DOTTED -> {
                    PathEffect.dashPathEffect(
                        intervals = floatArrayOf(strokePx * 0.3f, strokePx * 2.1f),
                        phase = 0f
                    )
                }
                else -> null
            }

            // Neon outer halo glow
            if (stroke.brushStyle == DoodleBrushStyle.NEON || spec.animation == DoodleAnimationType.NEON_PULSE) {
                drawPath(
                    path = path,
                    color = baseColor.copy(alpha = (effectiveAlpha * 0.24f * window.glowPulse).coerceIn(0.05f, 0.45f)),
                    style = Stroke(
                        width = strokePx * 3.1f,
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                        pathEffect = dashEffect
                    )
                )
                drawPath(
                    path = path,
                    color = baseColor.copy(alpha = (effectiveAlpha * 0.48f * window.glowPulse).coerceIn(0.1f, 0.7f)),
                    style = Stroke(
                        width = strokePx * 1.85f,
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                        pathEffect = dashEffect
                    )
                )
            }

            // Calligraphy dual offset nib
            if (stroke.brushStyle == DoodleBrushStyle.CALLIGRAPHY) {
                drawPath(
                    path = path,
                    color = baseColor.copy(alpha = effectiveAlpha * 0.72f),
                    style = Stroke(
                        width = strokePx * 1.45f,
                        cap = StrokeCap.Butt,
                        join = StrokeJoin.Miter,
                        pathEffect = dashEffect
                    )
                )
            }

            // Natural round adds a softer organic pressure halo + crisp center nib
            if (stroke.brushStyle == DoodleBrushStyle.NATURAL_ROUND) {
                drawPath(
                    path = path,
                    color = baseColor.copy(alpha = (effectiveAlpha * 0.34f).coerceIn(0.05f, 1f)),
                    style = Stroke(
                        width = strokePx * 1.42f,
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                        pathEffect = dashEffect
                    )
                )
            }

            // Core crisp stroke
            drawPath(
                path = path,
                color = if (stroke.brushStyle == DoodleBrushStyle.NEON) {
                    Color.White.copy(alpha = (effectiveAlpha * 0.92f).coerceIn(0.2f, 1f))
                } else {
                    baseColor.copy(alpha = effectiveAlpha)
                },
                style = Stroke(
                    width = when (stroke.brushStyle) {
                        DoodleBrushStyle.HIGHLIGHTER -> strokePx * 1.75f
                        DoodleBrushStyle.NATURAL_ROUND -> strokePx * 0.78f
                        DoodleBrushStyle.SIMPLE_ROUND -> strokePx * 1.05f
                        else -> strokePx
                    },
                    cap = if (stroke.brushStyle == DoodleBrushStyle.HIGHLIGHTER) StrokeCap.Square else StrokeCap.Round,
                    join = StrokeJoin.Round,
                    pathEffect = dashEffect
                )
            )

            // Sparkle tip at the leading stroke head
            if (window.showSparkleTip && localEnd < 0.995f && localEnd > 0.02f) {
                val tip = scalePoint(sliced.last(), centerX, centerY, size.width, size.height, window.scaleFactor)
                val starR = strokePx * 1.9f
                drawCircle(
                    color = baseColor.copy(alpha = 0.42f),
                    radius = starR * 1.45f,
                    center = tip
                )
                drawLine(
                    color = Color.White,
                    start = Offset(tip.x - starR, tip.y),
                    end = Offset(tip.x + starR, tip.y),
                    strokeWidth = (strokePx * 0.42f).coerceAtLeast(1.8f),
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = Color.White,
                    start = Offset(tip.x, tip.y - starR),
                    end = Offset(tip.x, tip.y + starR),
                    strokeWidth = (strokePx * 0.42f).coerceAtLeast(1.8f),
                    cap = StrokeCap.Round
                )
                drawCircle(
                    color = Color.White,
                    radius = strokePx * 0.6f,
                    center = tip
                )
            }
        }
    }

    /**
     * Exact parity renderer for MP4 export burn-in using [android.graphics.Canvas].
     */
    fun drawAnimatedDoodleToAndroidCanvas(
        canvas: android.graphics.Canvas,
        width: Float,
        height: Float,
        spec: DoodleLayerSpec,
        localUs: Long,
        clipDurationUs: Long
    ) {
        if (spec.strokes.isEmpty() || width <= 1f || height <= 1f) return
        val window = evaluateAnimationWindow(
            animation = spec.animation,
            localUs = localUs,
            clipDurationUs = clipDurationUs,
            speed = spec.animationSpeed,
            loopAnimation = spec.loopAnimation,
            isPausedAtZero = false
        )
        val totalStrokes = spec.strokes.size.coerceAtLeast(1)
        val minDim = minOf(width, height).coerceAtLeast(1f)
        val cx = width * 0.5f
        val cy = height * 0.5f

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeJoin = Paint.Join.ROUND
        }

        spec.strokes.forEachIndexed { strokeIdx, stroke ->
            if (stroke.points.size < 2) return@forEachIndexed
            val segSpan = 1f / totalStrokes.toFloat()
            val segStart = strokeIdx * segSpan
            val localStart = ((window.startFraction - segStart) / segSpan).coerceIn(0f, 1f)
            val localEnd = ((window.endFraction - segStart) / segSpan).coerceIn(0f, 1f)
            if (localEnd <= localStart + 0.002f) return@forEachIndexed

            val sliced = sliceStrokePoints(
                points = stroke.points,
                startFrac = localStart,
                endFrac = localEnd,
                boilStep = window.boilStep,
                strokeSeed = strokeIdx * 17 + stroke.id.hashCode()
            )
            if (sliced.size < 2) return@forEachIndexed

            val baseColor = if (window.hueShiftDegrees > 0.1f) {
                shiftHue(Color(stroke.colorHex), window.hueShiftDegrees + strokeIdx * 36f)
            } else {
                Color(stroke.colorHex)
            }
            val effectiveAlpha = (stroke.opacity * window.alphaMultiplier * when (stroke.brushStyle) {
                DoodleBrushStyle.HIGHLIGHTER -> 0.48f
                else -> 1f
            }).coerceIn(0.05f, 1f)

            val strokePx = (stroke.strokeWidthNorm * minDim).coerceIn(3f, minDim * 0.12f)
            val aPath = AndroidPath().apply {
                val first = scalePoint(sliced.first(), cx, cy, width, height, window.scaleFactor)
                moveTo(first.x, first.y)
                for (i in 1 until sliced.size) {
                    val prev = scalePoint(sliced[i - 1], cx, cy, width, height, window.scaleFactor)
                    val curr = scalePoint(sliced[i], cx, cy, width, height, window.scaleFactor)
                    quadTo(prev.x, prev.y, (prev.x + curr.x) * 0.5f, (prev.y + curr.y) * 0.5f)
                }
                val last = scalePoint(sliced.last(), cx, cy, width, height, window.scaleFactor)
                lineTo(last.x, last.y)
            }

            paint.pathEffect = when {
                spec.animation == DoodleAnimationType.DASH_FLOW -> {
                    val dashLen = max(strokePx * 2.4f, 12f)
                    val gapLen = max(strokePx * 1.5f, 8f)
                    DashPathEffect(floatArrayOf(dashLen, gapLen), -window.dashPhaseNorm * (dashLen + gapLen) * 2f)
                }
                stroke.brushStyle == DoodleBrushStyle.DOTTED -> {
                    DashPathEffect(floatArrayOf(strokePx * 0.3f, strokePx * 2.1f), 0f)
                }
                else -> null
            }
            paint.strokeCap = if (stroke.brushStyle == DoodleBrushStyle.HIGHLIGHTER) Paint.Cap.SQUARE else Paint.Cap.ROUND

            if (stroke.brushStyle == DoodleBrushStyle.NEON || spec.animation == DoodleAnimationType.NEON_PULSE) {
                paint.color = baseColor.copy(alpha = (effectiveAlpha * 0.28f * window.glowPulse).coerceIn(0.05f, 0.5f)).toArgb()
                paint.strokeWidth = strokePx * 3.0f
                canvas.drawPath(aPath, paint)
                paint.color = baseColor.copy(alpha = (effectiveAlpha * 0.52f * window.glowPulse).coerceIn(0.1f, 0.72f)).toArgb()
                paint.strokeWidth = strokePx * 1.85f
                canvas.drawPath(aPath, paint)
            }

            if (stroke.brushStyle == DoodleBrushStyle.NATURAL_ROUND) {
                paint.color = baseColor.copy(alpha = (effectiveAlpha * 0.34f).coerceIn(0.05f, 1f)).toArgb()
                paint.strokeWidth = strokePx * 1.42f
                canvas.drawPath(aPath, paint)
            }

            paint.color = if (stroke.brushStyle == DoodleBrushStyle.NEON) {
                Color.White.copy(alpha = effectiveAlpha).toArgb()
            } else {
                baseColor.copy(alpha = effectiveAlpha).toArgb()
            }
            paint.strokeWidth = when (stroke.brushStyle) {
                DoodleBrushStyle.HIGHLIGHTER -> strokePx * 1.75f
                DoodleBrushStyle.NATURAL_ROUND -> strokePx * 0.78f
                DoodleBrushStyle.SIMPLE_ROUND -> strokePx * 1.05f
                else -> strokePx
            }
            canvas.drawPath(aPath, paint)
        }
    }

    private fun easeOutCubic(t: Float): Float {
        val u = 1f - t.coerceIn(0f, 1f)
        return 1f - u * u * u
    }

    private fun lerpPoint(a: DoodlePoint, b: DoodlePoint, f: Float): DoodlePoint =
        DoodlePoint(
            x = a.x + (b.x - a.x) * f,
            y = a.y + (b.y - a.y) * f
        )

    private fun scalePoint(
        pt: DoodlePoint,
        cx: Float,
        cy: Float,
        width: Float,
        height: Float,
        scale: Float
    ): Offset {
        val px = pt.x * width
        val py = pt.y * height
        if (abs(scale - 1f) < 0.001f) return Offset(px, py)
        return Offset(
            x = cx + (px - cx) * scale,
            y = cy + (py - cy) * scale
        )
    }

    private fun shiftHue(color: Color, shiftDeg: Float): Color {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(color.toArgb(), hsv)
        if (hsv[1] < 0.18f) hsv[1] = 0.88f
        if (hsv[2] < 0.35f) hsv[2] = 0.96f
        hsv[0] = (hsv[0] + shiftDeg) % 360f
        return Color(android.graphics.Color.HSVToColor((color.alpha * 255f).roundToInt(), hsv))
    }
}
