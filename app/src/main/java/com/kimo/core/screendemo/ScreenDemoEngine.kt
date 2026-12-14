package com.kimo.core.screendemo

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import com.kimo.core.model.CursorHighlightStyle
import com.kimo.core.model.ScreenDemoSpec
import com.kimo.core.model.ScreenDemoTapEvent
import com.kimo.core.model.ScreenDemoWallpaperPreset
import com.kimo.core.model.ScreenDemoZoomRegion
import java.util.UUID
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

data class ActiveTapRipple(
    val x: Float,
    val y: Float,
    val progress: Float,
    val alpha: Float,
    val style: CursorHighlightStyle
)

data class ScreenDemoFrameState(
    val active: Boolean = false,
    val scale: Float = 1f,
    val focusX: Float = 0.5f,
    val focusY: Float = 0.5f,
    /** Normalized translation fraction of the zoomed video inside the clipped screen frame. */
    val translateXFraction: Float = 0f,
    val translateYFraction: Float = 0f,
    /** Dynamic motion blur radius in dp driven by instantaneous zoom/pan velocity. */
    val motionBlurDp: Float = 0f,
    val cursorVisible: Boolean = false,
    val cursorX: Float = 0.5f,
    val cursorY: Float = 0.5f,
    val cursorPressProgress: Float = 0f,
    val activeRipples: List<ActiveTapRipple> = emptyList(),
    val activeZoomRegionId: String? = null
) {
    companion object {
        val Identity = ScreenDemoFrameState()
    }
}

/**
 * Pure deterministic animation & rendering engine for OpenScreen-style native demo videos:
 * - Smooth spring/cubic-eased Auto-Zoom Regions with clamped focal framing (never exposes black gaps)
 * - Velocity-reactive Motion Blur during fast zooms & pans
 * - Smooth interpolated Cursor path + animated Tap/Click highlight ripples
 * - Curated 3-stop wallpaper/gradient palettes shared between live canvas & Media3 export
 */
object ScreenDemoEngine {

    /** Returns (primaryHex, secondaryHex, accentHex) ARGB colors for the wallpaper backdrop. */
    fun resolveWallpaperColors(spec: ScreenDemoSpec): Triple<Long, Long, Long> = when (spec.wallpaperPreset) {
        ScreenDemoWallpaperPreset.NONE -> Triple(0xFF0A0B0EL, 0xFF0A0B0EL, 0xFF0A0B0EL)
        ScreenDemoWallpaperPreset.AURORA_MIST -> Triple(0xFF0E1B3AL, 0xFF1E3A5FL, 0xFF2DD4BFL)
        ScreenDemoWallpaperPreset.SUNSET_MESH -> Triple(0xFF2D1436L, 0xFF9A3448L, 0xFFF59E0BL)
        ScreenDemoWallpaperPreset.MIDNIGHT_CARBON -> Triple(0xFF090B10L, 0xFF171C28L, 0xFF334155L)
        ScreenDemoWallpaperPreset.OCEAN_GLASS -> Triple(0xFF071B2EL, 0xFF0C4A6EL, 0xFF38BDF8L)
        ScreenDemoWallpaperPreset.EMERALD_STUDIO -> Triple(0xFF06211BL, 0xFF0F4C3AL, 0xFF34D399L)
        ScreenDemoWallpaperPreset.WARM_SAND -> Triple(0xFF2B2118L, 0xFF6B4F3BL, 0xFFE6C79CL)
        ScreenDemoWallpaperPreset.NEON_CYBER -> Triple(0xFF120B29L, 0xFF4C1D95L, 0xFFEC4899L)
        ScreenDemoWallpaperPreset.CUSTOM_GRADIENT -> Triple(
            spec.customPrimaryHex,
            spec.customSecondaryHex,
            spec.customAccentHex
        )
    }

    /**
     * Evaluates zoom scale, focal pan, velocity-driven motion blur, cursor position, and active tap ripples
     * at any timeline timestamp [timeUs].
     */
    fun evaluateAt(spec: ScreenDemoSpec, timeUs: Long): ScreenDemoFrameState {
        if (!spec.enabled) return ScreenDemoFrameState.Identity

        val sampleNow = sampleCameraTransform(spec.zoomRegions, timeUs)
        val deltaUs = 24_000L
        val samplePrev = sampleCameraTransform(spec.zoomRegions, (timeUs - deltaUs).coerceAtLeast(0L))

        val scaleVel = abs(sampleNow.scale - samplePrev.scale) / (deltaUs / 1_000_000f)
        val panVel = hypot(
            (sampleNow.translateX - samplePrev.translateX).toDouble(),
            (sampleNow.translateY - samplePrev.translateY).toDouble()
        ).toFloat() / (deltaUs / 1_000_000f)

        val motionEnergy = (scaleVel * 0.45f + panVel * 2.2f).coerceIn(0f, 3.2f)
        val motionBlurDp = if (spec.motionBlurStrength > 0.01f && motionEnergy > 0.08f) {
            (motionEnergy * spec.motionBlurStrength.coerceIn(0f, 1f) * 6.5f).coerceIn(0f, 14f)
        } else {
            0f
        }

        // Active tap/click ripples
        val activeRipples = if (spec.cursorEnabled && spec.tapEvents.isNotEmpty()) {
            spec.tapEvents.mapNotNull { tap ->
                val durUs = (tap.durationMs.coerceIn(180L, 2000L)) * 1000L
                val elapsed = timeUs - tap.timeUs
                if (elapsed in 0L..durUs) {
                    val p = (elapsed.toFloat() / durUs.toFloat()).coerceIn(0f, 1f)
                    val easedP = 1f - (1f - p).pow(3)
                    val alpha = (1f - p).pow(1.4f).coerceIn(0f, 1f)
                    ActiveTapRipple(
                        x = tap.x.coerceIn(0.02f, 0.98f),
                        y = tap.y.coerceIn(0.02f, 0.98f),
                        progress = easedP,
                        alpha = alpha,
                        style = spec.cursorStyle
                    )
                } else null
            }
        } else {
            emptyList()
        }

        // Smooth cursor trajectory interpolated across tap events & zoom focal points
        val waypoints = buildCursorWaypoints(spec)
        val cursorVisible = spec.cursorEnabled && waypoints.isNotEmpty()
        val (cursorX, cursorY, pressProgress) = if (cursorVisible) {
            interpolateCursorPosition(waypoints, spec.tapEvents, timeUs)
        } else {
            Triple(0.5f, 0.5f, 0f)
        }

        return ScreenDemoFrameState(
            active = true,
            scale = sampleNow.scale,
            focusX = sampleNow.focusX,
            focusY = sampleNow.focusY,
            translateXFraction = sampleNow.translateX,
            translateYFraction = sampleNow.translateY,
            motionBlurDp = motionBlurDp,
            cursorVisible = cursorVisible,
            cursorX = cursorX,
            cursorY = cursorY,
            cursorPressProgress = pressProgress,
            activeRipples = activeRipples,
            activeZoomRegionId = sampleNow.regionId
        )
    }

    /**
     * Generates smooth, non-overlapping auto-zoom regions + tap highlights for a screen recording
     * or demo clip of [durationUs].
     */
    fun generateAutoZoomRegions(
        durationUs: Long,
        existingTaps: List<ScreenDemoTapEvent> = emptyList()
    ): Pair<List<ScreenDemoZoomRegion>, List<ScreenDemoTapEvent>> {
        val safeDur = durationUs.coerceAtLeast(3_000_000L)
        if (existingTaps.isNotEmpty()) {
            val sortedTaps = existingTaps.sortedBy { it.timeUs }
            val regions = mutableListOf<ScreenDemoZoomRegion>()
            var lastEndUs = 0L
            sortedTaps.forEachIndexed { idx, tap ->
                val startUs = (tap.timeUs - 320_000L).coerceAtLeast(lastEndUs + 220_000L)
                val endUs = (startUs + 2_400_000L).coerceAtMost(safeDur - 180_000L)
                if (endUs - startUs >= 900_000L) {
                    regions += ScreenDemoZoomRegion(
                        id = "zoom_${UUID.randomUUID().toString().take(8)}",
                        startUs = startUs,
                        endUs = endUs,
                        scale = 1.85f,
                        focusX = tap.x.coerceIn(0.15f, 0.85f),
                        focusY = tap.y.coerceIn(0.15f, 0.85f),
                        label = "Focus ${idx + 1}"
                    )
                    lastEndUs = endUs
                }
            }
            return regions to sortedTaps
        }

        // Smart 2–3 beat cinematic demo choreography when no explicit taps exist yet
        val count = when {
            safeDur >= 14_000_000L -> 3
            safeDur >= 6_500_000L -> 2
            else -> 1
        }
        val anchors = listOf(
            0.34f to 0.36f,
            0.66f to 0.56f,
            0.48f to 0.30f
        )
        val regions = mutableListOf<ScreenDemoZoomRegion>()
        val taps = mutableListOf<ScreenDemoTapEvent>()
        val segmentUs = safeDur / (count + 1)
        for (i in 0 until count) {
            val centerUs = segmentUs * (i + 1)
            val halfSpan = min(1_350_000L, (segmentUs * 0.42).toLong().coerceAtLeast(650_000L))
            val startUs = (centerUs - halfSpan).coerceIn(250_000L, (safeDur - 1_200_000L).coerceAtLeast(250_000L))
            val endUs = (centerUs + halfSpan).coerceIn(startUs + 900_000L, safeDur)
            val (fx, fy) = anchors[i % anchors.size]
            regions += ScreenDemoZoomRegion(
                id = "zoom_${UUID.randomUUID().toString().take(8)}",
                startUs = startUs,
                endUs = endUs,
                scale = if (i == 0) 1.80f else if (i == 1) 2.05f else 1.75f,
                focusX = fx,
                focusY = fy,
                label = "Auto Zoom ${i + 1}"
            )
            taps += ScreenDemoTapEvent(
                id = "tap_${UUID.randomUUID().toString().take(8)}",
                timeUs = (startUs + 320_000L).coerceAtMost(endUs - 200_000L),
                x = fx,
                y = fy
            )
        }
        return regions to taps
    }

    /**
     * Converts a normalized screen-content point [nx, ny] (0..1) into canvas coordinates
     * after applying padding inset and active zoom/pan transform.
     */
    fun mapContentPointToCanvas(
        nx: Float,
        ny: Float,
        canvasWidth: Float,
        canvasHeight: Float,
        paddingFraction: Float,
        frameState: ScreenDemoFrameState
    ): Pair<Float, Float> {
        val pad = paddingFraction.coerceIn(0f, 0.28f)
        val frameW = canvasWidth * (1f - pad * 2f)
        val frameH = canvasHeight * (1f - pad * 2f)
        val frameLeft = canvasWidth * pad
        val frameTop = canvasHeight * pad

        val relX = (nx - 0.5f) * frameState.scale + frameState.translateXFraction + 0.5f
        val relY = (ny - 0.5f) * frameState.scale + frameState.translateYFraction + 0.5f
        return (frameLeft + relX * frameW) to (frameTop + relY * frameH)
    }

    /**
     * Draws virtual cursor + animated tap highlight ripples onto an Android [Canvas]
     * (used by Media3 export [BitmapOverlay] and matching Compose live preview).
     */
    fun drawCursorAndRipplesOnCanvas(
        canvas: Canvas,
        width: Int,
        height: Int,
        spec: ScreenDemoSpec,
        frameState: ScreenDemoFrameState
    ) {
        if (!spec.enabled || !spec.cursorEnabled) return
        val w = width.toFloat().coerceAtLeast(1f)
        val h = height.toFloat().coerceAtLeast(1f)
        val baseUnit = min(w, h) / 420f
        val cursorPx = (spec.cursorSizeDp.coerceIn(14f, 48f) * baseUnit).coerceAtLeast(14f)
        val accentRgb = spec.cursorColorHex.toInt()

        // 1. Tap highlight ripples & spotlights
        frameState.activeRipples.forEach { ripple ->
            val (rx, ry) = mapContentPointToCanvas(
                nx = ripple.x,
                ny = ripple.y,
                canvasWidth = w,
                canvasHeight = h,
                paddingFraction = spec.paddingFraction,
                frameState = frameState
            )
            if (ripple.style == CursorHighlightStyle.SPOTLIGHT_GLOW || ripple.style == CursorHighlightStyle.RING_AND_CURSOR) {
                val glowR = cursorPx * (1.5f + ripple.progress * 1.8f)
                val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(
                        rx,
                        ry,
                        glowR.coerceAtLeast(2f),
                        intArrayOf(
                            Color.argb((ripple.alpha * 160f).toInt().coerceIn(0, 255), Color.red(accentRgb), Color.green(accentRgb), Color.blue(accentRgb)),
                            Color.TRANSPARENT
                        ),
                        floatArrayOf(0f, 1f),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawCircle(rx, ry, glowR, glowPaint)
            }
            if (ripple.style != CursorHighlightStyle.DOT_CURSOR) {
                val ringR = cursorPx * (0.45f + ripple.progress * 2.15f)
                val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = (3.2f * baseUnit * (1.15f - ripple.progress * 0.55f)).coerceAtLeast(2f)
                    color = Color.argb(
                        (ripple.alpha * 235f).toInt().coerceIn(0, 255),
                        Color.red(accentRgb),
                        Color.green(accentRgb),
                        Color.blue(accentRgb)
                    )
                }
                canvas.drawCircle(rx, ry, ringR, strokePaint)
            }
        }

        // 2. Smooth pointer cursor / glowing touch dot
        if (frameState.cursorVisible && spec.cursorStyle != CursorHighlightStyle.RIPPLE_RING) {
            val (cx, cy) = mapContentPointToCanvas(
                nx = frameState.cursorX,
                ny = frameState.cursorY,
                canvasWidth = w,
                canvasHeight = h,
                paddingFraction = spec.paddingFraction,
                frameState = frameState
            )
            val pressScale = 1f - frameState.cursorPressProgress * 0.16f
            val r = cursorPx * 0.44f * pressScale

            if (spec.cursorStyle == CursorHighlightStyle.SPOTLIGHT_GLOW) {
                val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(
                        cx, cy, (r * 2.8f).coerceAtLeast(2f),
                        intArrayOf(
                            Color.argb(130, Color.red(accentRgb), Color.green(accentRgb), Color.blue(accentRgb)),
                            Color.TRANSPARENT
                        ),
                        floatArrayOf(0f, 1f),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawCircle(cx, cy, r * 2.8f, haloPaint)
            }

            // Crisp pointer arrow with dark drop outline for maximum legibility over any UI
            val arrowLen = cursorPx * 1.05f * pressScale
            val path = Path().apply {
                moveTo(cx, cy)
                lineTo(cx, cy + arrowLen)
                lineTo(cx + arrowLen * 0.30f, cy + arrowLen * 0.74f)
                lineTo(cx + arrowLen * 0.54f, cy + arrowLen * 1.08f)
                lineTo(cx + arrowLen * 0.68f, cy + arrowLen * 0.99f)
                lineTo(cx + arrowLen * 0.46f, cy + arrowLen * 0.66f)
                lineTo(cx + arrowLen * 0.80f, cy + arrowLen * 0.62f)
                close()
            }
            val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = Color.argb(120, 0, 0, 0)
            }
            canvas.save()
            canvas.translate(2f * baseUnit, 3f * baseUnit)
            canvas.drawPath(path, shadowPaint)
            canvas.restore()

            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = Color.WHITE
            }
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = (2.1f * baseUnit).coerceAtLeast(1.8f)
                strokeJoin = Paint.Join.ROUND
                color = Color.argb(235, 12, 16, 24)
            }
            canvas.drawPath(path, fillPaint)
            canvas.drawPath(path, borderPaint)
        }
    }

    private data class CameraSample(
        val scale: Float,
        val focusX: Float,
        val focusY: Float,
        val translateX: Float,
        val translateY: Float,
        val regionId: String?
    )

    private fun sampleCameraTransform(
        regions: List<ScreenDemoZoomRegion>,
        timeUs: Long
    ): CameraSample {
        if (regions.isEmpty()) {
            return CameraSample(1f, 0.5f, 0.5f, 0f, 0f, null)
        }
        var bestWeight = 0f
        var bestRegion: ScreenDemoZoomRegion? = null
        regions.forEach { r ->
            val w = regionEnvelopeWeight(r, timeUs)
            if (w > bestWeight) {
                bestWeight = w
                bestRegion = r
            }
        }
        val active = bestRegion ?: return CameraSample(1f, 0.5f, 0.5f, 0f, 0f, null)
        val targetScale = active.scale.coerceIn(1.05f, 3.2f)
        val scale = 1f + (targetScale - 1f) * bestWeight
        val fx = active.focusX.coerceIn(0.05f, 0.95f)
        val fy = active.focusY.coerceIn(0.05f, 0.95f)

        // Clamp translation so zoomed content never reveals empty borders inside the rounded screen frame
        val maxShift = ((scale - 1f) * 0.5f).coerceAtLeast(0f)
        val rawTx = (0.5f - fx) * scale * bestWeight
        val rawTy = (0.5f - fy) * scale * bestWeight
        return CameraSample(
            scale = scale,
            focusX = 0.5f + (fx - 0.5f) * bestWeight,
            focusY = 0.5f + (fy - 0.5f) * bestWeight,
            translateX = rawTx.coerceIn(-maxShift, maxShift),
            translateY = rawTy.coerceIn(-maxShift, maxShift),
            regionId = if (bestWeight > 0.01f) active.id else null
        )
    }

    private fun regionEnvelopeWeight(region: ScreenDemoZoomRegion, timeUs: Long): Float {
        val start = region.startUs
        val end = region.endUs
        if (end <= start || timeUs < start || timeUs > end) return 0f
        val dur = (end - start).toFloat()
        val easeInUs = min((region.easeInMs.coerceIn(80L, 1200L) * 1000L).toFloat(), dur * 0.45f)
        val easeOutUs = min((region.easeOutMs.coerceIn(80L, 1200L) * 1000L).toFloat(), dur * 0.45f)
        val elapsed = (timeUs - start).toFloat()
        val remaining = (end - timeUs).toFloat()
        return when {
            easeInUs > 1f && elapsed < easeInUs -> smoothCubicInOut(elapsed / easeInUs)
            easeOutUs > 1f && remaining < easeOutUs -> smoothCubicInOut(remaining / easeOutUs)
            else -> 1f
        }
    }

    private fun smoothCubicInOut(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        return if (x < 0.5f) {
            4f * x * x * x
        } else {
            1f - ((-2f * x + 2f).pow(3) / 2f)
        }
    }

    private data class CursorWaypoint(
        val timeUs: Long,
        val x: Float,
        val y: Float
    )

    private fun buildCursorWaypoints(spec: ScreenDemoSpec): List<CursorWaypoint> {
        val pts = mutableListOf<CursorWaypoint>()
        spec.tapEvents.forEach { tap ->
            pts += CursorWaypoint(tap.timeUs, tap.x.coerceIn(0.04f, 0.96f), tap.y.coerceIn(0.04f, 0.96f))
        }
        spec.zoomRegions.forEach { z ->
            val midUs = z.startUs + ((z.endUs - z.startUs) * 0.25f).toLong()
            val hasNearTap = spec.tapEvents.any { abs(it.timeUs - midUs) < 450_000L }
            if (!hasNearTap) {
                pts += CursorWaypoint(midUs, z.focusX.coerceIn(0.06f, 0.94f), z.focusY.coerceIn(0.06f, 0.94f))
            }
        }
        return pts.sortedBy { it.timeUs }
    }

    private fun interpolateCursorPosition(
        waypoints: List<CursorWaypoint>,
        taps: List<ScreenDemoTapEvent>,
        timeUs: Long
    ): Triple<Float, Float, Float> {
        val first = waypoints.first()
        val last = waypoints.last()
        val (cx, cy) = when {
            timeUs <= first.timeUs -> first.x to first.y
            timeUs >= last.timeUs -> last.x to last.y
            else -> {
                val nextIdx = waypoints.indexOfFirst { it.timeUs >= timeUs }.coerceAtLeast(1)
                val p0 = waypoints[nextIdx - 1]
                val p1 = waypoints[nextIdx]
                val span = (p1.timeUs - p0.timeUs).coerceAtLeast(1L)
                // Hold cursor smoothly near p0, then glide naturally over the last 450ms before p1
                val glideWindow = min(span, 480_000L)
                val glideStart = p1.timeUs - glideWindow
                if (timeUs <= glideStart) {
                    p0.x to p0.y
                } else {
                    val rawT = ((timeUs - glideStart).toFloat() / glideWindow.toFloat()).coerceIn(0f, 1f)
                    val eased = smoothCubicInOut(rawT)
                    // Subtle natural arc offset during cursor glide
                    val arc = sin(eased * PI).toFloat() * 0.014f
                    val x = p0.x + (p1.x - p0.x) * eased
                    val y = p0.y + (p1.y - p0.y) * eased - arc
                    x.coerceIn(0.03f, 0.97f) to y.coerceIn(0.03f, 0.97f)
                }
            }
        }
        val pressProgress = taps.maxOfOrNull { tap ->
            val dt = timeUs - tap.timeUs
            if (dt in 0L..220_000L) {
                sin((dt / 220_000f) * PI).toFloat().coerceIn(0f, 1f)
            } else 0f
        } ?: 0f
        return Triple(cx, cy, pressProgress)
    }

    fun gradientDirection(angleDeg: Float): Pair<Float, Float> {
        val rad = angleDeg.toDouble() * PI / 180.0
        return cos(rad).toFloat() to sin(rad).toFloat()
    }
}
