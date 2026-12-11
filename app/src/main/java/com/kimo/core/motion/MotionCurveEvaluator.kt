package com.kimo.core.motion

import com.kimo.core.model.EasingSpec
import com.kimo.core.model.EasingType
import com.kimo.core.model.EditorClip
import com.kimo.core.model.Keyframe
import com.kimo.core.model.KeyframeButtonState
import com.kimo.core.model.KeyframeProperty
import com.kimo.core.model.TransformSpec
import com.kimo.core.model.VideoMaskSpec
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class NamedMotionCurve(
    val id: String,
    val label: String,
    val easing: EasingSpec
)

/**
 * Clean-room Kotlin port of OpenMotion's keyframe evaluation, Newton-Raphson cubic-bezier solver,
 * and analytical damped harmonic spring evaluator. Operates purely on microsecond timeline offsets.
 */
object MotionCurveEvaluator {

    val namedCurves: List<NamedMotionCurve> = listOf(
        NamedMotionCurve("linear", "Linear", EasingSpec(EasingType.LINEAR)),
        NamedMotionCurve("ease_in", "Ease In", EasingSpec(EasingType.EASE_IN, 0.42f, 0f, 1f, 1f)),
        NamedMotionCurve("ease_out", "Ease Out", EasingSpec(EasingType.EASE_OUT, 0.16f, 1f, 0.3f, 1f)),
        NamedMotionCurve("ease_in_out", "Smooth", EasingSpec(EasingType.EASE_IN_OUT, 0.42f, 0f, 0.58f, 1f)),
        NamedMotionCurve("snappy", "Snappy", EasingSpec(EasingType.CUBIC_BEZIER, 0.2f, 0.9f, 0.2f, 1f)),
        NamedMotionCurve("back_out", "Overshoot", EasingSpec(EasingType.CUBIC_BEZIER, 0.34f, 1.56f, 0.64f, 1f)),
        NamedMotionCurve("cinematic", "Cinematic", EasingSpec(EasingType.CUBIC_BEZIER, 0.22f, 0.61f, 0.36f, 1f)),
        NamedMotionCurve("hold", "Hold / Step", EasingSpec(EasingType.HOLD)),
        NamedMotionCurve("spring_snappy", "Spring", EasingSpec(EasingType.SPRING, stiffness = 210f, damping = 18f, mass = 1f)),
        NamedMotionCurve("spring_bouncy", "Bounce", EasingSpec(EasingType.SPRING, stiffness = 260f, damping = 11f, mass = 1f))
    )

    fun evaluateEasing(spec: EasingSpec, progress: Float): Float {
        val t = progress.coerceIn(0f, 1f)
        if (t <= 0f) return 0f
        if (t >= 1f) return 1f

        return when (spec.type) {
            EasingType.LINEAR -> t
            EasingType.EASE_IN -> solveCubicBezier(0.42f, 0f, 1f, 1f, t)
            EasingType.EASE_OUT -> solveCubicBezier(0f, 0f, 0.58f, 1f, t)
            EasingType.EASE_IN_OUT -> solveCubicBezier(0.42f, 0f, 0.58f, 1f, t)
            EasingType.CUBIC_BEZIER -> solveCubicBezier(spec.p1x, spec.p1y, spec.p2x, spec.p2y, t)
            EasingType.HOLD -> if (t >= 1f) 1f else 0f
            EasingType.SPRING -> evaluateSpring(
                t = t,
                stiffness = spec.stiffness.coerceIn(20f, 1000f),
                damping = spec.damping.coerceIn(2f, 100f),
                mass = spec.mass.coerceIn(0.2f, 10f)
            )
        }
    }

    /**
     * Evaluates a 1D cubic Bezier curve defined by P0=(0,0), P1=(x1,y1), P2=(x2,y2), P3=(1,1)
     * using Newton-Raphson iteration followed by bisection fallback for guaranteed convergence.
     */
    fun solveCubicBezier(x1: Float, y1: Float, x2: Float, y2: Float, targetX: Float): Float {
        val cx1 = x1.coerceIn(0f, 1f)
        val cx2 = x2.coerceIn(0f, 1f)
        val x = targetX.coerceIn(0f, 1f)

        var u = x
        for (i in 0 until 8) {
            val currentX = sampleBezierComponent(cx1, cx2, u) - x
            if (abs(currentX) < 1e-5f) {
                return sampleBezierComponent(y1, y2, u)
            }
            val d = sampleBezierDerivative(cx1, cx2, u)
            if (abs(d) < 1e-6f) break
            u -= currentX / d
            u = u.coerceIn(0f, 1f)
        }

        // Bisection fallback
        var lo = 0f
        var hi = 1f
        u = x
        for (i in 0 until 14) {
            val currentX = sampleBezierComponent(cx1, cx2, u)
            if (abs(currentX - x) < 1e-5f) break
            if (x > currentX) lo = u else hi = u
            u = 0.5f * (lo + hi)
        }
        return sampleBezierComponent(y1, y2, u)
    }

    private fun sampleBezierComponent(p1: Float, p2: Float, t: Float): Float {
        val inv = 1f - t
        return 3f * inv * inv * t * p1 + 3f * inv * t * t * p2 + t * t * t
    }

    private fun sampleBezierDerivative(p1: Float, p2: Float, t: Float): Float {
        val inv = 1f - t
        return 3f * inv * inv * p1 + 6f * inv * t * (p2 - p1) + 3f * t * t * (1f - p2)
    }

    /**
     * Analytical damped harmonic oscillator mapped over normalized duration [0, 1] (~0.9s settling window).
     */
    fun evaluateSpring(t: Float, stiffness: Float, damping: Float, mass: Float): Float {
        val durationSec = 0.9f
        val elapsed = t * durationSec
        val omega0 = sqrt(stiffness / mass)
        val zeta = damping / (2f * sqrt(stiffness * mass))

        val displacement = when {
            zeta < 1f -> {
                val omegaD = omega0 * sqrt(1f - zeta * zeta)
                val envelope = exp(-zeta * omega0 * elapsed)
                val cosPart = cos(omegaD * elapsed)
                val sinPart = ((zeta * omega0) / omegaD) * sin(omegaD * elapsed)
                envelope * (cosPart + sinPart)
            }
            abs(zeta - 1f) < 1e-4f -> {
                exp(-omega0 * elapsed) * (1f + omega0 * elapsed)
            }
            else -> {
                val r = sqrt(zeta * zeta - 1f)
                val s1 = -omega0 * (zeta - r)
                val s2 = -omega0 * (zeta + r)
                val c2 = -s1 / (s2 - s1)
                val c1 = 1f - c2
                c1 * exp(s1 * elapsed) + c2 * exp(s2 * elapsed)
            }
        }
        val raw = 1f - displacement
        // Smoothly settle exact endpoint at t -> 1
        val blendEnd = ((t - 0.92f) / 0.08f).coerceIn(0f, 1f)
        return raw * (1f - blendEnd) + 1f * blendEnd
    }

    fun evaluateProperty(
        keyframes: List<Keyframe>,
        property: KeyframeProperty,
        timeOffsetUs: Long,
        defaultValue: Float
    ): Float {
        val matching = keyframes
            .filter { it.enabled && it.property == property }
            .sortedBy { it.timeOffsetUs }
        if (matching.isEmpty()) return defaultValue
        if (timeOffsetUs <= matching.first().timeOffsetUs) return matching.first().value
        if (timeOffsetUs >= matching.last().timeOffsetUs) return matching.last().value

        for (i in 0 until matching.lastIndex) {
            val k0 = matching[i]
            val k1 = matching[i + 1]
            if (timeOffsetUs in k0.timeOffsetUs..k1.timeOffsetUs) {
                val span = (k1.timeOffsetUs - k0.timeOffsetUs).coerceAtLeast(1L)
                val linearT = ((timeOffsetUs - k0.timeOffsetUs).toFloat() / span.toFloat()).coerceIn(0f, 1f)
                val easedT = evaluateEasing(k1.easing, linearT)
                return k0.value + (k1.value - k0.value) * easedT
            }
        }
        return matching.last().value
    }

    fun evaluateTransformAt(clip: EditorClip, localTimeOffsetUs: Long): TransformSpec {
        val base = clip.transform
        val activeKfs = clip.keyframes.filter { it.enabled }
        if (activeKfs.isEmpty()) return base
        val t = localTimeOffsetUs.coerceAtLeast(0L)
        val hasScaleUniform = activeKfs.any { it.property == KeyframeProperty.SCALE }
        val hasScaleX = activeKfs.any { it.property == KeyframeProperty.SCALE_X }
        val hasScaleY = activeKfs.any { it.property == KeyframeProperty.SCALE_Y }
        val uniformScale = evaluateProperty(activeKfs, KeyframeProperty.SCALE, t, base.scaleX)
        val resolvedScaleX = when {
            hasScaleX -> evaluateProperty(activeKfs, KeyframeProperty.SCALE_X, t, base.scaleX)
            hasScaleUniform -> uniformScale
            else -> base.scaleX
        }
        val resolvedScaleY = when {
            hasScaleY -> evaluateProperty(activeKfs, KeyframeProperty.SCALE_Y, t, base.scaleY)
            hasScaleUniform -> uniformScale * (base.scaleY / base.scaleX.coerceAtLeast(0.01f))
            else -> base.scaleY
        }
        return base.copy(
            translateX = evaluateProperty(activeKfs, KeyframeProperty.TRANSLATE_X, t, base.translateX),
            translateY = evaluateProperty(activeKfs, KeyframeProperty.TRANSLATE_Y, t, base.translateY),
            scaleX = resolvedScaleX.coerceIn(0.1f, 5.0f),
            scaleY = resolvedScaleY.coerceIn(0.1f, 5.0f),
            rotationDegrees = evaluateProperty(activeKfs, KeyframeProperty.ROTATION, t, base.rotationDegrees),
            opacity = evaluateProperty(activeKfs, KeyframeProperty.OPACITY, t, base.opacity).coerceIn(0f, 1f),
            cropLeft = evaluateProperty(activeKfs, KeyframeProperty.CROP_LEFT, t, base.cropLeft).coerceIn(0f, 0.45f),
            cropTop = evaluateProperty(activeKfs, KeyframeProperty.CROP_TOP, t, base.cropTop).coerceIn(0f, 0.45f),
            cropRight = evaluateProperty(activeKfs, KeyframeProperty.CROP_RIGHT, t, base.cropRight).coerceIn(0f, 0.45f),
            cropBottom = evaluateProperty(activeKfs, KeyframeProperty.CROP_BOTTOM, t, base.cropBottom).coerceIn(0f, 0.45f),
            anchorX = evaluateProperty(activeKfs, KeyframeProperty.ANCHOR_X, t, base.anchorX).coerceIn(0f, 1f),
            anchorY = evaluateProperty(activeKfs, KeyframeProperty.ANCHOR_Y, t, base.anchorY).coerceIn(0f, 1f)
        )
    }

    fun evaluateBlurAt(clip: EditorClip, localTimeOffsetUs: Long, defaultBlur: Float = 0f): Float {
        if (clip.keyframes.isEmpty()) return defaultBlur
        return evaluateProperty(clip.keyframes, KeyframeProperty.BLUR, localTimeOffsetUs.coerceAtLeast(0L), defaultBlur)
            .coerceIn(0f, 25f)
    }

    fun evaluateMaskAt(clip: EditorClip, localTimeOffsetUs: Long): VideoMaskSpec {
        val base = clip.videoMask
        if (!base.isActive) return base
        val activeKfs = clip.keyframes.filter { it.enabled }
        if (activeKfs.isEmpty()) return base
        val t = localTimeOffsetUs.coerceAtLeast(0L)
        return base.copy(
            centerX = evaluateProperty(activeKfs, KeyframeProperty.MASK_CENTER_X, t, base.centerX).coerceIn(-0.5f, 1.5f),
            centerY = evaluateProperty(activeKfs, KeyframeProperty.MASK_CENTER_Y, t, base.centerY).coerceIn(-0.5f, 1.5f),
            width = evaluateProperty(activeKfs, KeyframeProperty.MASK_WIDTH, t, base.width).coerceIn(0.05f, 2.0f),
            height = evaluateProperty(activeKfs, KeyframeProperty.MASK_HEIGHT, t, base.height).coerceIn(0.05f, 2.0f),
            rotationDegrees = evaluateProperty(activeKfs, KeyframeProperty.MASK_ROTATION, t, base.rotationDegrees),
            feather = evaluateProperty(activeKfs, KeyframeProperty.MASK_FEATHER, t, base.feather).coerceIn(0f, 1f)
        )
    }

    fun evaluatePrivacyBlurRegionAt(
        region: com.kimo.core.model.PrivacyBlurRegion,
        localTimeOffsetUs: Long
    ): com.kimo.core.model.PrivacyBlurRegion {
        if (!region.enabled || region.keyframes.isEmpty()) return region
        val sorted = region.keyframes.sortedBy { it.timeOffsetUs }
        val t = localTimeOffsetUs.coerceAtLeast(0L)
        if (t <= sorted.first().timeOffsetUs) {
            val k = sorted.first()
            return region.copy(
                centerX = k.centerX.coerceIn(0f, 1f),
                centerY = k.centerY.coerceIn(0f, 1f),
                width = k.width.coerceIn(0.04f, 1f),
                height = k.height.coerceIn(0.04f, 1f)
            )
        }
        if (t >= sorted.last().timeOffsetUs) {
            val k = sorted.last()
            return region.copy(
                centerX = k.centerX.coerceIn(0f, 1f),
                centerY = k.centerY.coerceIn(0f, 1f),
                width = k.width.coerceIn(0.04f, 1f),
                height = k.height.coerceIn(0.04f, 1f)
            )
        }
        for (i in 0 until sorted.lastIndex) {
            val a = sorted[i]
            val b = sorted[i + 1]
            if (t in a.timeOffsetUs..b.timeOffsetUs) {
                val span = (b.timeOffsetUs - a.timeOffsetUs).coerceAtLeast(1L)
                val f = ((t - a.timeOffsetUs).toFloat() / span.toFloat()).coerceIn(0f, 1f)
                return region.copy(
                    centerX = (a.centerX + (b.centerX - a.centerX) * f).coerceIn(0f, 1f),
                    centerY = (a.centerY + (b.centerY - a.centerY) * f).coerceIn(0f, 1f),
                    width = (a.width + (b.width - a.width) * f).coerceIn(0.04f, 1f),
                    height = (a.height + (b.height - a.height) * f).coerceIn(0.04f, 1f)
                )
            }
        }
        return region
    }

    fun evaluatePrivacyBlurRegionsAt(
        clip: EditorClip,
        localTimeOffsetUs: Long
    ): List<com.kimo.core.model.PrivacyBlurRegion> {
        if (clip.privacyBlurRegions.isEmpty()) return emptyList()
        return clip.privacyBlurRegions
            .filter { it.enabled }
            .map { evaluatePrivacyBlurRegionAt(it, localTimeOffsetUs) }
    }

    val maskKeyframeProperties: Set<KeyframeProperty> = setOf(
        KeyframeProperty.MASK_CENTER_X,
        KeyframeProperty.MASK_CENTER_Y,
        KeyframeProperty.MASK_WIDTH,
        KeyframeProperty.MASK_HEIGHT,
        KeyframeProperty.MASK_ROTATION,
        KeyframeProperty.MASK_FEATHER
    )

    fun hasMaskKeyframeNear(
        clip: EditorClip?,
        playheadUs: Long,
        toleranceUs: Long = 150_000L
    ): Boolean {
        if (clip == null) return false
        val localUs = (playheadUs - clip.timelineStartUs).coerceAtLeast(0L)
        return clip.keyframes.any { kf ->
            kf.enabled && kf.property in maskKeyframeProperties && abs(kf.timeOffsetUs - localUs) <= toleranceUs
        }
    }

    fun evaluateVolumeAt(clip: EditorClip, localTimeOffsetUs: Long): Float {
        val base = clip.audioEnhancement.volume
        if (clip.keyframes.isEmpty()) return base
        return evaluateProperty(clip.keyframes, KeyframeProperty.VOLUME, localTimeOffsetUs.coerceAtLeast(0L), base)
            .coerceIn(0f, 2f)
    }

    fun evaluateAudioEnvelopeVolumeAt(
        clip: EditorClip,
        localTimeOffsetUs: Long,
        clipDurationUs: Long
    ): Float {
        if (clip.audioEnhancement.muted) return 0f
        val safeDur = clipDurationUs.coerceAtLeast(1L)
        val t = localTimeOffsetUs.coerceIn(0L, safeDur)
        val kfVol = evaluateVolumeAt(clip, t)
        val fadeInUs = clip.audioEnhancement.fadeInUs.coerceIn(0L, safeDur / 2L)
        val fadeOutUs = clip.audioEnhancement.fadeOutUs.coerceIn(0L, safeDur / 2L)
        var fadeGain = 1f
        if (fadeInUs > 10_000L && t < fadeInUs) {
            fadeGain *= (t.toFloat() / fadeInUs.toFloat()).coerceIn(0f, 1f)
        }
        val remaining = safeDur - t
        if (fadeOutUs > 10_000L && remaining < fadeOutUs) {
            fadeGain *= (remaining.toFloat() / fadeOutUs.toFloat()).coerceIn(0f, 1f)
        }
        return (kfVol * fadeGain).coerceIn(0f, 2f)
    }

    /**
     * Evaluates state-aware keyframe control state for the active clip at [playheadUs].
     */
    fun evaluateKeyframeButtonState(
        clip: EditorClip?,
        playheadUs: Long,
        toleranceUs: Long = 150_000L
    ): KeyframeButtonState {
        if (clip == null) return KeyframeButtonState.NO_KEYFRAME
        val activeKfs = clip.keyframes.filter { it.enabled }
        if (activeKfs.isEmpty()) return KeyframeButtonState.NO_KEYFRAME
        val localUs = (playheadUs - clip.timelineStartUs).coerceAtLeast(0L)
        val hasAtCurrent = activeKfs.any { abs(it.timeOffsetUs - localUs) <= toleranceUs }
        return if (hasAtCurrent) {
            KeyframeButtonState.KEYFRAME_AT_CURRENT_TIME
        } else {
            KeyframeButtonState.KEYFRAME_EXISTS_ELSEWHERE
        }
    }

    fun keyframesNearPlayhead(
        clip: EditorClip,
        playheadUs: Long,
        toleranceUs: Long = 150_000L
    ): List<Keyframe> {
        val localUs = (playheadUs - clip.timelineStartUs).coerceAtLeast(0L)
        return clip.keyframes.filter { it.enabled && abs(it.timeOffsetUs - localUs) <= toleranceUs }
    }

    /**
     * Returns deduplicated sorted local keyframe timestamps (in microseconds) for rendering
     * keyframe diamond markers directly on timeline clips.
     */
    fun distinctKeyframeTimesUs(clip: EditorClip, mergeWindowUs: Long = 50_000L): List<Long> {
        val activeKfs = clip.keyframes.filter { it.enabled }
        if (activeKfs.isEmpty()) return emptyList()
        val sorted = activeKfs.map { it.timeOffsetUs.coerceAtLeast(0L) }.sorted()
        val distinct = mutableListOf<Long>()
        for (t in sorted) {
            if (distinct.isEmpty() || (t - distinct.last()) > mergeWindowUs) {
                distinct.add(t)
            }
        }
        return distinct
    }

    fun findPrevKeyframeTimelineUs(clip: EditorClip, currentPlayheadUs: Long): Long? {
        val times = distinctKeyframeTimesUs(clip).map { clip.timelineStartUs + it }
        return times.lastOrNull { it < currentPlayheadUs - 40_000L }
    }

    fun findNextKeyframeTimelineUs(clip: EditorClip, currentPlayheadUs: Long): Long? {
        val times = distinctKeyframeTimesUs(clip).map { clip.timelineStartUs + it }
        return times.firstOrNull { it > currentPlayheadUs + 40_000L }
    }

    fun sampleCurve(easing: EasingSpec, samples: Int = 36): List<Pair<Float, Float>> {
        val count = samples.coerceAtLeast(8)
        return (0..count).map { idx ->
            val x = idx.toFloat() / count.toFloat()
            x to evaluateEasing(easing, x)
        }
    }

    /**
     * Shared fade-in / fade-out / dissolve transition alpha multiplier used by both
     * Compose preview and Media3 export compositor.
     */
    fun evaluateTransitionAlpha(
        clip: EditorClip,
        localTimeOffsetUs: Long,
        clipDurationUs: Long
    ): Float {
        if (clipDurationUs <= 0L) return 1f
        val t = localTimeOffsetUs.coerceIn(0L, clipDurationUs)
        var alpha = 1f
        val transitionSpec = clip.effects.firstOrNull {
            it.enabled && (it.effectType == "transition_dissolve" || it.effectType == "transition_fade_black")
        }
        val fadeDurationUs = ((transitionSpec?.parameters?.get("durationSec") ?: 0f) * 1_000_000f)
            .toLong()
            .coerceIn(0L, clipDurationUs / 2L)
        if (fadeDurationUs > 0L) {
            if (t < fadeDurationUs) {
                val p = (t.toFloat() / fadeDurationUs.toFloat()).coerceIn(0f, 1f)
                alpha *= evaluateEasing(EasingSpec(EasingType.EASE_OUT), p)
            }
            val remaining = clipDurationUs - t
            if (remaining < fadeDurationUs) {
                val p = (remaining.toFloat() / fadeDurationUs.toFloat()).coerceIn(0f, 1f)
                alpha *= evaluateEasing(EasingSpec(EasingType.EASE_OUT), p)
            }
        }
        return alpha.coerceIn(0f, 1f)
    }

    fun evaluateEffectiveOpacityAt(
        clip: EditorClip,
        localTimeOffsetUs: Long,
        clipDurationUs: Long
    ): Float {
        val baseAlpha = evaluateTransformAt(clip, localTimeOffsetUs).opacity
        val transAlpha = evaluateTransitionAlpha(clip, localTimeOffsetUs, clipDurationUs)
        return (baseAlpha * transAlpha).coerceIn(0f, 1f)
    }

    /**
     * Maps a timeline offset inside a clip to source media offset using smooth speed ramp
     * interpolation between [startSpeed] and [endSpeed].
     */
    fun mapSpeedRampOffsetUs(
        localTimelineUs: Long,
        clipTimelineDurationUs: Long,
        startSpeed: Float,
        endSpeed: Float
    ): Long {
        if (clipTimelineDurationUs <= 0L) return 0L
        val t = (localTimelineUs.toFloat() / clipTimelineDurationUs.toFloat()).coerceIn(0f, 1f)
        val s0 = startSpeed.coerceIn(0.25f, 4.0f)
        val s1 = endSpeed.coerceIn(0.25f, 4.0f)
        // Analytical integral of linear speed ramp s(u) = s0 + (s1 - s0)*u from 0..t
        val integral = s0 * t + 0.5f * (s1 - s0) * t * t
        return (integral * clipTimelineDurationUs).toLong().coerceAtLeast(0L)
    }
}
