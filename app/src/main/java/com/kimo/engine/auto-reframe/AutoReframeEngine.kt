package com.kimo.engine.autoreframe

import com.kimo.core.model.TransformSpec
import com.kimo.domain.analysis.AssetIntelligenceBundle
import com.kimo.domain.analysis.DetectedSubjectKind
import com.kimo.domain.analysis.NormalizedRect
import com.kimo.domain.analysis.ObjectTrack
import com.kimo.engine.AutoReframeEnginePort
import com.kimo.engine.ReframeCropKeyframe
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

enum class ReframeMode(val label: String) {
    FACE_CENTERED("Focus on Face"),
    PERSON_CENTERED("Follow Person"),
    ACTIVE_SPEAKER("Follow Speaker"),
    TWO_PERSON_STACKED("Split Two People"),
    PICTURE_IN_PICTURE("Picture-in-Picture"),
    MANUAL_OVERRIDE("Custom Framing")
}

data class ReframeOptions(
    val targetAspectWidth: Int = 9,
    val targetAspectHeight: Int = 16,
    val mode: ReframeMode = ReframeMode.ACTIVE_SPEAKER,
    val smoothingAlpha: Float = 0.22f,
    val deadZoneFraction: Float = 0.035f,
    val safeMarginFraction: Float = 0.05f,
    val reserveSubtitleSafeZone: Boolean = true,
    val subtitleBottomMarginFraction: Float = 0.14f,
    val sampleIntervalMs: Long = 250L,
    val manualOverrides: Map<Long, NormalizedRect> = emptyMap()
)

/**
 * Phase 11 Deterministic Local Auto-Reframe Engine.
 * Computes smooth, anti-jitter normalized crop paths for 9:16, 16:9, 1:1, 4:5, 3:4, or custom
 * aspect ratios with active-speaker weighting, two-person stacked/PiP layout detection,
 * subtitle safe-zone headroom, and manual override preservation.
 */
class AutoReframeEngine : AutoReframeEnginePort {

    override fun computeCropPath(
        bundle: AssetIntelligenceBundle,
        targetAspectWidth: Int,
        targetAspectHeight: Int,
        startMs: Long,
        endMs: Long,
        preferTwoPersonStacked: Boolean
    ): List<ReframeCropKeyframe> {
        val mode = if (preferTwoPersonStacked) {
            ReframeMode.TWO_PERSON_STACKED
        } else {
            ReframeMode.ACTIVE_SPEAKER
        }
        return computeDetailedCropPath(
            bundle = bundle,
            startMs = startMs,
            endMs = endMs,
            options = ReframeOptions(
                targetAspectWidth = targetAspectWidth.coerceAtLeast(1),
                targetAspectHeight = targetAspectHeight.coerceAtLeast(1),
                mode = mode
            )
        )
    }

    fun computeDetailedCropPath(
        bundle: AssetIntelligenceBundle,
        startMs: Long,
        endMs: Long,
        options: ReframeOptions = ReframeOptions()
    ): List<ReframeCropKeyframe> {
        val safeStart = startMs.coerceAtLeast(0L)
        val safeEnd = endMs.coerceAtLeast(safeStart + 200L)
        val sourceAspect = resolveSourceAspect(bundle)
        val targetAspect = (options.targetAspectWidth.toFloat() / options.targetAspectHeight.toFloat())
            .coerceIn(0.25f, 4.0f)

        val (cropW, cropH) = computeNormalizedCropDimensions(sourceAspect, targetAspect)
        val stepMs = options.sampleIntervalMs.coerceIn(100L, 1000L)

        val keyframes = mutableListOf<ReframeCropKeyframe>()
        var smoothedCenterX = 0.5f
        var smoothedCenterY = 0.5f
        var hasPrevious = false

        var t = safeStart
        while (t <= safeEnd) {
            // 1. Check exact or nearby manual override first (manual overrides always win)
            val manualBox = findManualOverride(options.manualOverrides, t, stepMs / 2L)
            if (manualBox != null) {
                val clamped = clampRect(manualBox)
                smoothedCenterX = clamped.centerX
                smoothedCenterY = clamped.centerY
                hasPrevious = true
                keyframes.add(
                    ReframeCropKeyframe(
                        timestampMs = t,
                        cropBox = clamped,
                        secondaryBox = null,
                        layoutMode = ReframeMode.MANUAL_OVERRIDE.name
                    )
                )
                if (t == safeEnd) break
                t = minOf(safeEnd, t + stepMs)
                continue
            }

            // 2. Collect visible subjects at timestamp t
            val visibleSubjects = collectVisibleSubjects(bundle.tracks, t)
            val isSpeechNow = isSpeechActiveAt(bundle, t)

            // 3. Handle two-person stacked or PiP layouts when 2+ distinct faces/persons are present
            val distinctPeople = selectDistinctSubjects(
                visibleSubjects.filter {
                    it.kind == DetectedSubjectKind.FACE || it.kind == DetectedSubjectKind.PERSON
                },
                maxCount = 2
            )

            if (
                (options.mode == ReframeMode.TWO_PERSON_STACKED || options.mode == ReframeMode.PICTURE_IN_PICTURE) &&
                distinctPeople.size >= 2
            ) {
                val primary = distinctPeople[0].box
                val secondary = distinctPeople[1].box
                val subH = if (options.mode == ReframeMode.TWO_PERSON_STACKED) (cropH * 0.55f).coerceIn(0.25f, 1f) else cropH
                val primaryCrop = buildBoxAroundPoint(
                    centerX = primary.centerX,
                    centerY = applySubtitleHeadroom(primary.centerY, options),
                    width = cropW,
                    height = subH,
                    safeMargin = options.safeMarginFraction
                )
                val secondaryCrop = buildBoxAroundPoint(
                    centerX = secondary.centerX,
                    centerY = secondary.centerY,
                    width = if (options.mode == ReframeMode.PICTURE_IN_PICTURE) (cropW * 0.65f).coerceIn(0.2f, 1f) else cropW,
                    height = if (options.mode == ReframeMode.PICTURE_IN_PICTURE) (cropH * 0.45f).coerceIn(0.2f, 1f) else subH,
                    safeMargin = options.safeMarginFraction
                )
                smoothedCenterX = primaryCrop.centerX
                smoothedCenterY = primaryCrop.centerY
                hasPrevious = true
                keyframes.add(
                    ReframeCropKeyframe(
                        timestampMs = t,
                        cropBox = primaryCrop,
                        secondaryBox = secondaryCrop,
                        layoutMode = options.mode.name
                    )
                )
                if (t == safeEnd) break
                t = minOf(safeEnd, t + stepMs)
                continue
            }

            // 4. Pick single primary target point (face / person / active speaker / salient fallback)
            val targetPoint = selectTargetPoint(
                bundle = bundle,
                subjects = visibleSubjects,
                mode = options.mode,
                isSpeechActive = isSpeechNow
            )

            val desiredX = targetPoint.first
            val desiredY = applySubtitleHeadroom(targetPoint.second, options)

            // 5. Anti-jitter smoothing: dead-zone + exponential moving average
            if (!hasPrevious) {
                smoothedCenterX = desiredX
                smoothedCenterY = desiredY
                hasPrevious = true
            } else {
                val dx = desiredX - smoothedCenterX
                val dy = desiredY - smoothedCenterY
                val alpha = options.smoothingAlpha.coerceIn(0.05f, 0.85f)
                if (abs(dx) > options.deadZoneFraction) {
                    smoothedCenterX += dx * alpha
                }
                if (abs(dy) > options.deadZoneFraction) {
                    smoothedCenterY += dy * alpha
                }
            }

            val cropBox = buildBoxAroundPoint(
                centerX = smoothedCenterX,
                centerY = smoothedCenterY,
                width = cropW,
                height = cropH,
                safeMargin = options.safeMarginFraction
            )

            keyframes.add(
                ReframeCropKeyframe(
                    timestampMs = t,
                    cropBox = cropBox,
                    secondaryBox = null,
                    layoutMode = if (visibleSubjects.isEmpty()) "CENTER_FALLBACK" else options.mode.name
                )
            )

            if (t == safeEnd) break
            t = minOf(safeEnd, t + stepMs)
        }

        return simplifyRedundantKeyframes(keyframes)
    }

    /**
     * Converts a normalized crop box into a non-destructive [TransformSpec] usable by both
     * the live Compose preview and Media3 Transformer export pipeline.
     */
    fun cropToTransformSpec(
        cropBox: NormalizedRect,
        baseTransform: TransformSpec = TransformSpec()
    ): TransformSpec {
        val w = cropBox.width.coerceIn(0.25f, 1.0f)
        val h = cropBox.height.coerceIn(0.25f, 1.0f)
        val zoom = max(1f / w, 1f / h).coerceIn(1f, 3.0f)
        val offsetX = (0.5f - cropBox.centerX) * zoom
        val offsetY = (0.5f - cropBox.centerY) * zoom
        return baseTransform.copy(
            scaleX = zoom,
            scaleY = zoom,
            translateX = offsetX.coerceIn(-0.90f, 0.90f),
            translateY = offsetY.coerceIn(-0.90f, 0.90f)
        )
    }

    private data class VisibleSubject(
        val trackId: String,
        val kind: DetectedSubjectKind,
        val box: NormalizedRect,
        val confidence: Float,
        val motionIntensity: Float,
        val speed: Float
    )

    private fun collectVisibleSubjects(
        tracks: List<ObjectTrack>,
        timestampMs: Long
    ): List<VisibleSubject> {
        val results = mutableListOf<VisibleSubject>()
        for (track in tracks) {
            if (track.observations.isEmpty()) continue
            val obs = interpolateObservation(track, timestampMs) ?: continue
            results.add(
                VisibleSubject(
                    trackId = track.trackId,
                    kind = track.kind,
                    box = obs.first,
                    confidence = obs.second,
                    motionIntensity = track.motionIntensity,
                    speed = obs.third
                )
            )
        }
        return results
    }

    private fun interpolateObservation(
        track: ObjectTrack,
        timestampMs: Long
    ): Triple<NormalizedRect, Float, Float>? {
        val obs = track.observations.sortedBy { it.timestampMs }
        val maxGapMs = 1_500L
        if (timestampMs < obs.first().timestampMs - maxGapMs || timestampMs > obs.last().timestampMs + maxGapMs) {
            return null
        }
        if (timestampMs <= obs.first().timestampMs) {
            val first = obs.first()
            return Triple(first.box, first.confidence, abs(first.velocityX) + abs(first.velocityY))
        }
        if (timestampMs >= obs.last().timestampMs) {
            val last = obs.last()
            return Triple(last.box, last.confidence, abs(last.velocityX) + abs(last.velocityY))
        }
        for (i in 0 until obs.lastIndex) {
            val a = obs[i]
            val b = obs[i + 1]
            if (timestampMs in a.timestampMs..b.timestampMs) {
                val span = (b.timestampMs - a.timestampMs).coerceAtLeast(1L)
                val t = ((timestampMs - a.timestampMs).toFloat() / span.toFloat()).coerceIn(0f, 1f)
                val box = NormalizedRect(
                    left = a.box.left + (b.box.left - a.box.left) * t,
                    top = a.box.top + (b.box.top - a.box.top) * t,
                    right = a.box.right + (b.box.right - a.box.right) * t,
                    bottom = a.box.bottom + (b.box.bottom - a.box.bottom) * t
                )
                val conf = a.confidence + (b.confidence - a.confidence) * t
                val spd = abs(b.velocityX) + abs(b.velocityY)
                return Triple(box, conf, spd)
            }
        }
        return null
    }

    private fun selectTargetPoint(
        bundle: AssetIntelligenceBundle,
        subjects: List<VisibleSubject>,
        mode: ReframeMode,
        isSpeechActive: Boolean
    ): Pair<Float, Float> {
        if (subjects.isEmpty()) {
            val dom = bundle.visualQuality.dominantSubjectBox
            return if (dom != null) dom.centerX to dom.centerY else 0.5f to 0.45f
        }

        val scored = subjects.map { sub ->
            val area = (sub.box.width * sub.box.height).coerceIn(0.001f, 1f)
            val centerBias = 1f - abs(sub.box.centerX - 0.5f)
            val kindBonus = when (mode) {
                ReframeMode.FACE_CENTERED -> when (sub.kind) {
                    DetectedSubjectKind.FACE -> 2.0f
                    DetectedSubjectKind.PERSON -> 1.1f
                    else -> 0.5f
                }
                ReframeMode.PERSON_CENTERED -> when (sub.kind) {
                    DetectedSubjectKind.PERSON -> 1.8f
                    DetectedSubjectKind.FACE -> 1.4f
                    else -> 0.6f
                }
                ReframeMode.ACTIVE_SPEAKER,
                ReframeMode.TWO_PERSON_STACKED,
                ReframeMode.PICTURE_IN_PICTURE,
                ReframeMode.MANUAL_OVERRIDE -> when (sub.kind) {
                    DetectedSubjectKind.FACE -> if (isSpeechActive) 2.2f else 1.7f
                    DetectedSubjectKind.PERSON -> 1.2f
                    else -> 0.6f
                }
            }
            val speakerMotionBonus = if (isSpeechActive && sub.kind == DetectedSubjectKind.FACE) {
                (sub.motionIntensity * 0.4f + sub.speed * 0.3f).coerceIn(0f, 0.5f)
            } else {
                0f
            }
            val score = (sub.confidence * 0.45f + area * 0.30f + centerBias * 0.25f) * kindBonus + speakerMotionBonus
            sub to score
        }

        val best = scored.maxByOrNull { it.second }?.first ?: return 0.5f to 0.45f
        // For faces, aim slightly below center of face so shoulders & framing stay natural
        val yBias = if (best.kind == DetectedSubjectKind.FACE) 0.04f else 0f
        return best.box.centerX to (best.box.centerY + yBias).coerceIn(0.15f, 0.85f)
    }

    private fun selectDistinctSubjects(
        subjects: List<VisibleSubject>,
        maxCount: Int
    ): List<VisibleSubject> {
        val sorted = subjects.sortedByDescending { it.confidence * (it.box.width * it.box.height + 0.1f) }
        val chosen = mutableListOf<VisibleSubject>()
        for (candidate in sorted) {
            val overlapsExisting = chosen.any { existing ->
                abs(existing.box.centerX - candidate.box.centerX) < 0.18f &&
                    abs(existing.box.centerY - candidate.box.centerY) < 0.18f
            }
            if (!overlapsExisting) {
                chosen.add(candidate)
                if (chosen.size >= maxCount) break
            }
        }
        return chosen
    }

    private fun isSpeechActiveAt(bundle: AssetIntelligenceBundle, timestampMs: Long): Boolean {
        val audio = bundle.audio ?: return false
        return audio.segments.any { seg ->
            seg.isSpeech && timestampMs in seg.startMs..seg.endMs
        }
    }

    private fun resolveSourceAspect(bundle: AssetIntelligenceBundle): Float {
        val probe = bundle.probe
        if (probe.aspectRatio > 0.1f) return probe.aspectRatio
        if (probe.width > 0 && probe.height > 0) {
            return probe.width.toFloat() / probe.height.toFloat()
        }
        return 16f / 9f
    }

    private fun computeNormalizedCropDimensions(
        sourceAspect: Float,
        targetAspect: Float
    ): Pair<Float, Float> {
        return if (targetAspect < sourceAspect) {
            // Vertical/narrower crop inside wider source (e.g. 16:9 -> 9:16)
            val cropW = (targetAspect / sourceAspect).coerceIn(0.25f, 1.0f)
            cropW to 1.0f
        } else {
            // Horizontal/wider crop inside taller source (e.g. 9:16 -> 16:9)
            val cropH = (sourceAspect / targetAspect).coerceIn(0.25f, 1.0f)
            1.0f to cropH
        }
    }

    private fun applySubtitleHeadroom(centerY: Float, options: ReframeOptions): Float {
        if (!options.reserveSubtitleSafeZone) return centerY
        // Nudge crop slightly upward so bottom subtitle band stays clear of faces
        val maxY = (1f - options.subtitleBottomMarginFraction - 0.10f).coerceIn(0.35f, 0.85f)
        return min(centerY, maxY)
    }

    private fun buildBoxAroundPoint(
        centerX: Float,
        centerY: Float,
        width: Float,
        height: Float,
        safeMargin: Float
    ): NormalizedRect {
        val w = width.coerceIn(0.2f, 1.0f)
        val h = height.coerceIn(0.2f, 1.0f)
        val marginX = if (w < 1f - safeMargin * 2f) safeMargin else 0f
        val marginY = if (h < 1f - safeMargin * 2f) safeMargin else 0f

        val halfW = w * 0.5f
        val halfH = h * 0.5f
        val cx = centerX.coerceIn(halfW + marginX, 1f - halfW - marginX)
        val cy = centerY.coerceIn(halfH + marginY, 1f - halfH - marginY)

        return clampRect(
            NormalizedRect(
                left = cx - halfW,
                top = cy - halfH,
                right = cx + halfW,
                bottom = cy + halfH
            )
        )
    }

    private fun clampRect(rect: NormalizedRect): NormalizedRect {
        val l = rect.left.coerceIn(0f, 0.99f)
        val t = rect.top.coerceIn(0f, 0.99f)
        val r = rect.right.coerceIn(l + 0.01f, 1f)
        val b = rect.bottom.coerceIn(t + 0.01f, 1f)
        return NormalizedRect(l, t, r, b)
    }

    private fun findManualOverride(
        overrides: Map<Long, NormalizedRect>,
        timestampMs: Long,
        toleranceMs: Long
    ): NormalizedRect? {
        if (overrides.isEmpty()) return null
        return overrides.entries.minByOrNull { abs(it.key - timestampMs) }
            ?.takeIf { abs(it.key - timestampMs) <= toleranceMs }
            ?.value
    }

    private fun simplifyRedundantKeyframes(
        keyframes: List<ReframeCropKeyframe>
    ): List<ReframeCropKeyframe> {
        if (keyframes.size <= 2) return keyframes
        val compact = mutableListOf(keyframes.first())
        for (i in 1 until keyframes.lastIndex) {
            val prev = compact.last()
            val cur = keyframes[i]
            val moved = abs(cur.cropBox.centerX - prev.cropBox.centerX) > 0.008f ||
                abs(cur.cropBox.centerY - prev.cropBox.centerY) > 0.008f ||
                abs(cur.cropBox.width - prev.cropBox.width) > 0.008f ||
                cur.layoutMode != prev.layoutMode
            if (moved) {
                compact.add(cur)
            }
        }
        compact.add(keyframes.last())
        return compact
    }
}
