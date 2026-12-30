package com.kimo.core.motion

import com.kimo.core.model.EasingSpec
import com.kimo.core.model.EasingType
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.EditorTrack
import com.kimo.core.model.EffectSpec
import com.kimo.core.model.Keyframe
import com.kimo.core.model.KeyframeProperty
import com.kimo.core.model.KenBurnsPreset
import com.kimo.core.model.MotionTemplatePreset
import com.kimo.core.model.NoiseCleanPreset
import com.kimo.core.model.TrackType
import com.kimo.core.model.TransformSpec
import com.kimo.core.timeline.TimelineEngine
import java.util.UUID

enum class MotionPresetId(val label: String, val subtitle: String) {
    KEN_BURNS("Ken Burns", "Slow push-in + drift"),
    ZOOM_IN_FOCUS("Zoom Focus", "Ease-out subject push"),
    ZOOM_OUT_REVEAL("Pull Reveal", "Wide pullback reveal"),
    PAN_LEFT("Pan Left", "Horizontal glide"),
    SPRING_POP("Spring Pop", "Bouncy entrance"),
    TILT_FLOAT("3D Float", "Subtle tilt + hover"),
    PULSE_SPOTLIGHT("Pulse", "Rhythmic beat pop"),
    NONE("Clear Motion", "Remove keyframes")
}

enum class VisualEffectPresetId(val effectType: String, val label: String) {
    CINEMA_CONTRAST("cinema_contrast", "Cinema Contrast"),
    WARM_BLOOM("warm_bloom", "Warm Glow"),
    COOL_STUDIO("cool_studio", "Cool Studio"),
    VIVID_POP("vivid_pop", "Vivid Pop"),
    SOFT_BLUR("soft_blur", "Soft Focus"),
    MONO_NOIR("mono_noir", "Mono Noir"),
    FILM_HALATION("film_halation", "Film Halation"),
    FILM_GRAIN_35MM("film_grain_35mm", "35mm Grain"),
    CINEMA_VIGNETTE("cinema_vignette", "Cinema Vignette"),
    SPLIT_TONE("split_tone", "Split Tone"),
    CINE_MIST("cine_mist", "Cine Mist"),
    SKIN_RETOUCH("skin_retouch", "Skin Smooth")
}

object MotionPresetEngine {

    fun generateKeyframesForPreset(
        presetId: MotionPresetId,
        clipDurationUs: Long,
        easingOverride: EasingSpec? = null
    ): List<Keyframe> {
        val dur = clipDurationUs.coerceAtLeast(TimelineEngine.MIN_CLIP_DURATION_US)
        val mid = dur / 2L
        val smooth = easingOverride ?: EasingSpec(EasingType.EASE_IN_OUT, 0.25f, 0.1f, 0.25f, 1f)
        val spring = easingOverride ?: EasingSpec(EasingType.SPRING, stiffness = 210f, damping = 14f, mass = 1f)
        val easeOut = easingOverride ?: EasingSpec(EasingType.CUBIC_BEZIER, 0.16f, 1f, 0.3f, 1f)

        return when (presetId) {
            MotionPresetId.KEN_BURNS -> listOf(
                kf(0L, KeyframeProperty.SCALE, 1.0f, smooth),
                kf(dur, KeyframeProperty.SCALE, 1.18f, smooth),
                kf(0L, KeyframeProperty.TRANSLATE_X, -0.04f, smooth),
                kf(dur, KeyframeProperty.TRANSLATE_X, 0.04f, smooth),
                kf(0L, KeyframeProperty.TRANSLATE_Y, 0.02f, smooth),
                kf(dur, KeyframeProperty.TRANSLATE_Y, -0.02f, smooth)
            )
            MotionPresetId.ZOOM_IN_FOCUS -> listOf(
                kf(0L, KeyframeProperty.SCALE, 1.0f, easeOut),
                kf(dur, KeyframeProperty.SCALE, 1.24f, easeOut)
            )
            MotionPresetId.ZOOM_OUT_REVEAL -> listOf(
                kf(0L, KeyframeProperty.SCALE, 1.26f, easeOut),
                kf(dur, KeyframeProperty.SCALE, 1.0f, easeOut)
            )
            MotionPresetId.PAN_LEFT -> listOf(
                kf(0L, KeyframeProperty.SCALE, 1.12f, smooth),
                kf(0L, KeyframeProperty.TRANSLATE_X, 0.06f, smooth),
                kf(dur, KeyframeProperty.TRANSLATE_X, -0.06f, smooth)
            )
            MotionPresetId.SPRING_POP -> listOf(
                kf(0L, KeyframeProperty.SCALE, 0.72f, spring),
                kf((dur * 0.45f).toLong().coerceAtLeast(300_000L), KeyframeProperty.SCALE, 1.0f, spring),
                kf(0L, KeyframeProperty.OPACITY, 0.40f, easeOut),
                kf((dur * 0.25f).toLong().coerceAtLeast(200_000L), KeyframeProperty.OPACITY, 1f, easeOut)
            )
            MotionPresetId.TILT_FLOAT -> listOf(
                kf(0L, KeyframeProperty.SCALE, 1.08f, smooth),
                kf(0L, KeyframeProperty.ROTATION, -2.5f, smooth),
                kf(mid, KeyframeProperty.ROTATION, 2.5f, smooth),
                kf(dur, KeyframeProperty.ROTATION, -1.0f, smooth)
            )
            MotionPresetId.PULSE_SPOTLIGHT -> listOf(
                kf(0L, KeyframeProperty.SCALE, 1.0f, spring),
                kf(mid, KeyframeProperty.SCALE, 1.12f, spring),
                kf(dur, KeyframeProperty.SCALE, 1.0f, spring)
            )
            MotionPresetId.NONE -> emptyList()
        }
    }

    fun detectAppliedPreset(keyframes: List<Keyframe>): MotionPresetId {
        if (keyframes.isEmpty()) return MotionPresetId.NONE
        val scaleKfs = keyframes.filter { it.property == KeyframeProperty.SCALE }.sortedBy { it.timeOffsetUs }
        val txKfs = keyframes.filter { it.property == KeyframeProperty.TRANSLATE_X }.sortedBy { it.timeOffsetUs }
        val tyKfs = keyframes.filter { it.property == KeyframeProperty.TRANSLATE_Y }.sortedBy { it.timeOffsetUs }
        val rotKfs = keyframes.filter { it.property == KeyframeProperty.ROTATION }.sortedBy { it.timeOffsetUs }
        val opacityKfs = keyframes.filter { it.property == KeyframeProperty.OPACITY }.sortedBy { it.timeOffsetUs }

        return when {
            opacityKfs.size >= 2 && scaleKfs.firstOrNull()?.value?.let { it < 0.9f } == true -> MotionPresetId.SPRING_POP
            rotKfs.size >= 3 -> MotionPresetId.TILT_FLOAT
            scaleKfs.size >= 3 && txKfs.isEmpty() -> MotionPresetId.PULSE_SPOTLIGHT
            txKfs.size >= 2 && tyKfs.size >= 2 -> MotionPresetId.KEN_BURNS
            txKfs.size >= 2 && tyKfs.isEmpty() -> MotionPresetId.PAN_LEFT
            scaleKfs.size == 2 && (scaleKfs.last().value > scaleKfs.first().value + 0.05f) -> MotionPresetId.ZOOM_IN_FOCUS
            scaleKfs.size == 2 && (scaleKfs.first().value > scaleKfs.last().value + 0.05f) -> MotionPresetId.ZOOM_OUT_REVEAL
            else -> MotionPresetId.KEN_BURNS
        }
    }

    fun applyMotionPresetToClip(
        project: EditorProject,
        trackId: String,
        clipId: String,
        presetId: MotionPresetId
    ): EditorProject {
        val updatedTracks = project.tracks.map { track ->
            if (track.id != trackId || track.locked) track
            else track.copy(
                clips = track.clips.map { clip ->
                    if (clip.id != clipId) clip
                    else {
                        val durUs = TimelineEngine.clipDurationUs(clip)
                        clip.copy(
                            keyframes = generateKeyframesForPreset(presetId, durUs)
                        )
                    }
                }
            )
        }
        return project.copy(tracks = updatedTracks)
    }

    fun upsertKeyframeAtPlayhead(
        project: EditorProject,
        trackId: String,
        clipId: String,
        playheadUs: Long,
        property: KeyframeProperty,
        value: Float,
        easing: EasingSpec
    ): EditorProject {
        val updatedTracks = project.tracks.map { track ->
            if (track.id != trackId || track.locked) track
            else track.copy(
                clips = track.clips.map { clip ->
                    if (clip.id != clipId) clip
                    else {
                        val clipDur = TimelineEngine.clipDurationUs(clip)
                        val offsetUs = (playheadUs - clip.timelineStartUs).coerceIn(0L, clipDur)
                        val threshold = 120_000L
                        val filtered = clip.keyframes.filterNot {
                            it.property == property && kotlin.math.abs(it.timeOffsetUs - offsetUs) <= threshold
                        }
                        val next = (filtered + Keyframe(
                            id = "kf_${UUID.randomUUID().toString().take(6)}",
                            timeOffsetUs = offsetUs,
                            property = property,
                            value = value,
                            easing = easing,
                            layerId = clip.id,
                            enabled = true
                        )).sortedBy { it.timeOffsetUs }
                        clip.copy(keyframes = next)
                    }
                }
            )
        }
        return project.copy(tracks = updatedTracks)
    }

    fun snapshotTransformKeyframesAtPlayhead(
        project: EditorProject,
        trackId: String,
        clipId: String,
        playheadUs: Long,
        easing: EasingSpec = EasingSpec(EasingType.EASE_IN_OUT)
    ): EditorProject {
        val updatedTracks = project.tracks.map { track ->
            if (track.id != trackId || track.locked) track
            else track.copy(
                clips = track.clips.map { clip ->
                    if (clip.id != clipId) clip
                    else {
                        val clipDur = TimelineEngine.clipDurationUs(clip)
                        val offsetUs = (playheadUs - clip.timelineStartUs).coerceIn(0L, clipDur)
                        val eval = MotionCurveEvaluator.evaluateTransformAt(clip, offsetUs)
                        val propsToCapture = mutableListOf(
                            KeyframeProperty.TRANSLATE_X to eval.translateX,
                            KeyframeProperty.TRANSLATE_Y to eval.translateY,
                            KeyframeProperty.SCALE to eval.scaleX,
                            KeyframeProperty.ROTATION to eval.rotationDegrees,
                            KeyframeProperty.OPACITY to eval.opacity
                        )
                        if (eval.cropLeft > 0f || eval.cropTop > 0f || eval.cropRight > 0f || eval.cropBottom > 0f) {
                            propsToCapture.add(KeyframeProperty.CROP_LEFT to eval.cropLeft)
                            propsToCapture.add(KeyframeProperty.CROP_TOP to eval.cropTop)
                            propsToCapture.add(KeyframeProperty.CROP_RIGHT to eval.cropRight)
                            propsToCapture.add(KeyframeProperty.CROP_BOTTOM to eval.cropBottom)
                        }
                        val threshold = 120_000L
                        val capturedProps = propsToCapture.map { it.first }.toSet()
                        val preserved = clip.keyframes.filterNot {
                            it.property in capturedProps && kotlin.math.abs(it.timeOffsetUs - offsetUs) <= threshold
                        }
                        val added = propsToCapture.map { (prop, value) ->
                            Keyframe(
                                id = "kf_${UUID.randomUUID().toString().take(6)}",
                                timeOffsetUs = offsetUs,
                                property = prop,
                                value = value,
                                easing = easing,
                                layerId = clip.id,
                                enabled = true
                            )
                        }
                        clip.copy(keyframes = (preserved + added).sortedBy { it.timeOffsetUs })
                    }
                }
            )
        }
        return project.copy(tracks = updatedTracks)
    }

    /**
     * Records direct-manipulation transform edits at [playheadUs] as keyframes whenever
     * keyframe mode is active or the clip already has keyframes. Updates only changed properties
     * (plus seeding an anchor start keyframe at offset 0 if a property had no prior keyframes).
     */
    fun recordTransformEditAtPlayhead(
        project: EditorProject,
        trackId: String,
        clipId: String,
        playheadUs: Long,
        newTransform: TransformSpec,
        easing: EasingSpec = EasingSpec(EasingType.EASE_IN_OUT)
    ): EditorProject {
        val updatedTracks = project.tracks.map { track ->
            if (track.id != trackId || track.locked) track
            else track.copy(
                clips = track.clips.map { clip ->
                    if (clip.id != clipId) clip
                    else {
                        val clipDur = TimelineEngine.clipDurationUs(clip)
                        val offsetUs = (playheadUs - clip.timelineStartUs).coerceIn(0L, clipDur)
                        val prevEval = MotionCurveEvaluator.evaluateTransformAt(clip, offsetUs)
                        val threshold = 120_000L
                        val changed = buildList {
                            if (kotlin.math.abs(newTransform.translateX - prevEval.translateX) > 0.001f) {
                                add(Triple(KeyframeProperty.TRANSLATE_X, newTransform.translateX, clip.transform.translateX))
                            }
                            if (kotlin.math.abs(newTransform.translateY - prevEval.translateY) > 0.001f) {
                                add(Triple(KeyframeProperty.TRANSLATE_Y, newTransform.translateY, clip.transform.translateY))
                            }
                            if (kotlin.math.abs(newTransform.scaleX - prevEval.scaleX) > 0.002f) {
                                add(Triple(KeyframeProperty.SCALE, newTransform.scaleX, clip.transform.scaleX))
                            }
                            if (kotlin.math.abs(newTransform.rotationDegrees - prevEval.rotationDegrees) > 0.1f) {
                                add(Triple(KeyframeProperty.ROTATION, newTransform.rotationDegrees, clip.transform.rotationDegrees))
                            }
                            if (kotlin.math.abs(newTransform.opacity - prevEval.opacity) > 0.005f) {
                                add(Triple(KeyframeProperty.OPACITY, newTransform.opacity, clip.transform.opacity))
                            }
                            if (kotlin.math.abs(newTransform.cropLeft - prevEval.cropLeft) > 0.002f) {
                                add(Triple(KeyframeProperty.CROP_LEFT, newTransform.cropLeft, clip.transform.cropLeft))
                            }
                            if (kotlin.math.abs(newTransform.cropTop - prevEval.cropTop) > 0.002f) {
                                add(Triple(KeyframeProperty.CROP_TOP, newTransform.cropTop, clip.transform.cropTop))
                            }
                            if (kotlin.math.abs(newTransform.cropRight - prevEval.cropRight) > 0.002f) {
                                add(Triple(KeyframeProperty.CROP_RIGHT, newTransform.cropRight, clip.transform.cropRight))
                            }
                            if (kotlin.math.abs(newTransform.cropBottom - prevEval.cropBottom) > 0.002f) {
                                add(Triple(KeyframeProperty.CROP_BOTTOM, newTransform.cropBottom, clip.transform.cropBottom))
                            }
                            if (kotlin.math.abs(newTransform.anchorX - prevEval.anchorX) > 0.005f) {
                                add(Triple(KeyframeProperty.ANCHOR_X, newTransform.anchorX, clip.transform.anchorX))
                            }
                            if (kotlin.math.abs(newTransform.anchorY - prevEval.anchorY) > 0.005f) {
                                add(Triple(KeyframeProperty.ANCHOR_Y, newTransform.anchorY, clip.transform.anchorY))
                            }
                        }
                        if (changed.isEmpty()) {
                            clip.copy(
                                transform = clip.transform.copy(
                                    flipHorizontal = newTransform.flipHorizontal,
                                    flipVertical = newTransform.flipVertical
                                )
                            )
                        } else {
                            var nextKfs = clip.keyframes
                            changed.forEach { (prop, newVal, baseVal) ->
                                // If this property has zero prior keyframes and playhead is past 150ms,
                                // seed a starting keyframe at 0L with its prior base value so interpolation works!
                                val hasAnyForProp = nextKfs.any { it.enabled && it.property == prop }
                                if (!hasAnyForProp && offsetUs > threshold) {
                                    nextKfs = nextKfs + Keyframe(
                                        id = "kf_${UUID.randomUUID().toString().take(6)}",
                                        timeOffsetUs = 0L,
                                        property = prop,
                                        value = baseVal,
                                        easing = easing,
                                        layerId = clip.id,
                                        enabled = true
                                    )
                                }
                                nextKfs = nextKfs.filterNot {
                                    it.property == prop && kotlin.math.abs(it.timeOffsetUs - offsetUs) <= threshold
                                } + Keyframe(
                                    id = "kf_${UUID.randomUUID().toString().take(6)}",
                                    timeOffsetUs = offsetUs,
                                    property = prop,
                                    value = newVal,
                                    easing = easing,
                                    layerId = clip.id,
                                    enabled = true
                                )
                            }
                            clip.copy(
                                transform = clip.transform.copy(
                                    flipHorizontal = newTransform.flipHorizontal,
                                    flipVertical = newTransform.flipVertical
                                ),
                                keyframes = nextKfs.sortedBy { it.timeOffsetUs }
                            )
                        }
                    }
                }
            )
        }
        return project.copy(tracks = updatedTracks)
    }

    fun removeKeyframesNearPlayhead(
        project: EditorProject,
        trackId: String,
        clipId: String,
        playheadUs: Long
    ): EditorProject {
        val updatedTracks = project.tracks.map { track ->
            if (track.id != trackId || track.locked) track
            else track.copy(
                clips = track.clips.map { clip ->
                    if (clip.id != clipId) clip
                    else {
                        val offsetUs = (playheadUs - clip.timelineStartUs).coerceAtLeast(0L)
                        clip.copy(
                            keyframes = clip.keyframes.filterNot {
                                kotlin.math.abs(it.timeOffsetUs - offsetUs) <= 180_000L
                            }
                        )
                    }
                }
            )
        }
        return project.copy(tracks = updatedTracks)
    }

    fun removeKeyframeById(
        project: EditorProject,
        trackId: String,
        clipId: String,
        keyframeId: String
    ): EditorProject {
        val updatedTracks = project.tracks.map { track ->
            if (track.id != trackId || track.locked) track
            else track.copy(
                clips = track.clips.map { clip ->
                    if (clip.id != clipId) clip
                    else clip.copy(keyframes = clip.keyframes.filterNot { it.id == keyframeId })
                }
            )
        }
        return project.copy(tracks = updatedTracks)
    }

    fun resetPropertyKeyframes(
        project: EditorProject,
        trackId: String,
        clipId: String,
        property: KeyframeProperty
    ): EditorProject {
        val updatedTracks = project.tracks.map { track ->
            if (track.id != trackId || track.locked) track
            else track.copy(
                clips = track.clips.map { clip ->
                    if (clip.id != clipId) clip
                    else {
                        val resetTransform = when (property) {
                            KeyframeProperty.TRANSLATE_X -> clip.transform.copy(translateX = 0f)
                            KeyframeProperty.TRANSLATE_Y -> clip.transform.copy(translateY = 0f)
                            KeyframeProperty.SCALE -> clip.transform.copy(scaleX = 1f, scaleY = 1f)
                            KeyframeProperty.SCALE_X -> clip.transform.copy(scaleX = 1f)
                            KeyframeProperty.SCALE_Y -> clip.transform.copy(scaleY = 1f)
                            KeyframeProperty.ROTATION -> clip.transform.copy(rotationDegrees = 0f)
                            KeyframeProperty.OPACITY -> clip.transform.copy(opacity = 1f)
                            KeyframeProperty.CROP_LEFT -> clip.transform.copy(cropLeft = 0f)
                            KeyframeProperty.CROP_TOP -> clip.transform.copy(cropTop = 0f)
                            KeyframeProperty.CROP_RIGHT -> clip.transform.copy(cropRight = 0f)
                            KeyframeProperty.CROP_BOTTOM -> clip.transform.copy(cropBottom = 0f)
                            KeyframeProperty.ANCHOR_X -> clip.transform.copy(anchorX = 0.5f)
                            KeyframeProperty.ANCHOR_Y -> clip.transform.copy(anchorY = 0.5f)
                            else -> clip.transform
                        }
                        clip.copy(
                            transform = resetTransform,
                            keyframes = clip.keyframes.filterNot { it.property == property }
                        )
                    }
                }
            )
        }
        return project.copy(tracks = updatedTracks)
    }

    fun pasteKeyframesAtPlayhead(
        project: EditorProject,
        trackId: String,
        clipId: String,
        playheadUs: Long,
        copiedKeyframes: List<Keyframe>
    ): EditorProject {
        if (copiedKeyframes.isEmpty()) return project
        val updatedTracks = project.tracks.map { track ->
            if (track.id != trackId || track.locked) track
            else track.copy(
                clips = track.clips.map { clip ->
                    if (clip.id != clipId) clip
                    else {
                        val clipDur = TimelineEngine.clipDurationUs(clip)
                        val offsetUs = (playheadUs - clip.timelineStartUs).coerceIn(0L, clipDur)
                        val threshold = 120_000L
                        val copiedProps = copiedKeyframes.map { it.property }.toSet()
                        val remaining = clip.keyframes.filterNot {
                            it.property in copiedProps && kotlin.math.abs(it.timeOffsetUs - offsetUs) <= threshold
                        }
                        val pasted = copiedKeyframes.map { src ->
                            src.copy(
                                id = "kf_${UUID.randomUUID().toString().take(6)}",
                                timeOffsetUs = offsetUs,
                                layerId = clip.id,
                                enabled = true
                            )
                        }
                        clip.copy(keyframes = (remaining + pasted).sortedBy { it.timeOffsetUs })
                    }
                }
            )
        }
        return project.copy(tracks = updatedTracks)
    }

    fun updateAllKeyframesEasing(
        project: EditorProject,
        trackId: String,
        clipId: String,
        easing: EasingSpec
    ): EditorProject {
        val updatedTracks = project.tracks.map { track ->
            if (track.id != trackId || track.locked) track
            else track.copy(
                clips = track.clips.map { clip ->
                    if (clip.id != clipId) clip
                    else clip.copy(keyframes = clip.keyframes.map { it.copy(easing = easing) })
                }
            )
        }
        return project.copy(tracks = updatedTracks)
    }

    fun toggleEffectOnClip(
        project: EditorProject,
        trackId: String,
        clipId: String,
        preset: VisualEffectPresetId,
        intensity: Float = 0.6f
    ): EditorProject {
        val updatedTracks = project.tracks.map { track ->
            if (track.id != trackId || track.locked) track
            else track.copy(
                clips = track.clips.map { clip ->
                    if (clip.id != clipId) clip
                    else {
                        val existing = clip.effects.firstOrNull { it.effectType == preset.effectType }
                        val nextEffects = if (existing != null) {
                            clip.effects.filterNot { it.effectType == preset.effectType }
                        } else {
                            clip.effects + EffectSpec(
                                id = "eff_${UUID.randomUUID().toString().take(6)}",
                                effectType = preset.effectType,
                                intensity = intensity.coerceIn(0.1f, 1f),
                                enabled = true
                            )
                        }
                        clip.copy(effects = nextEffects)
                    }
                }
            )
        }
        return project.copy(tracks = updatedTracks)
    }

    fun updateEffectIntensity(
        project: EditorProject,
        trackId: String,
        clipId: String,
        effectType: String,
        intensity: Float
    ): EditorProject {
        val updatedTracks = project.tracks.map { track ->
            if (track.id != trackId || track.locked) track
            else track.copy(
                clips = track.clips.map { clip ->
                    if (clip.id != clipId) clip
                    else clip.copy(
                        effects = clip.effects.map { eff ->
                            if (eff.effectType == effectType) eff.copy(intensity = intensity.coerceIn(0.05f, 1f))
                            else eff
                        }
                    )
                }
            )
        }
        return project.copy(tracks = updatedTracks)
    }

    /**
     * Hydrates a newly created template project with editable OpenMotion text callouts,
     * Brand Kit alignment, and preset-specific noise/effect defaults.
     */
    fun hydrateTemplateProject(
        project: EditorProject,
        preset: MotionTemplatePreset
    ): EditorProject {
        val durUs = preset.defaultDurationSec * 1_000_000L
        val titleText = when (preset.id) {
            "preset_brand_reveal" -> project.brandKit.brandName.ifBlank { "KIMO STUDIO" }
            else -> preset.headlineSample.ifBlank { preset.name }
        }
        val resolvedMotionPreset = runCatching { MotionPresetId.valueOf(preset.motionPresetId) }
            .getOrDefault(MotionPresetId.KEN_BURNS)
        val resolvedColorGrade = com.kimo.core.color.ColorGradingEngine.builtInPresets
            .firstOrNull { it.id == preset.colorPresetId }
            ?.grade
            ?: com.kimo.core.model.ColorGradeSpec()
        val resolvedSubtitlePreset = com.kimo.core.subtitles.SubtitleStyleEngine.resolveTemplatePreset(preset.subtitleTemplateId)
        val resolvedSubtitleStyle = com.kimo.core.subtitles.SubtitleStyleEngine.presetSpec(
            preset = resolvedSubtitlePreset,
            brandKit = project.brandKit,
            preserveBurnIn = true
        )
        val templateTransition = com.kimo.core.model.ClipTransitionSpec(
            type = preset.transitionType.ifBlank { "cross_dissolve" },
            durationMs = 450L
        )

        val textClipId = "clip_${UUID.randomUUID().toString().take(8)}"
        val textKeyframes = generateKeyframesForPreset(
            presetId = when (resolvedMotionPreset) {
                MotionPresetId.SPRING_POP, MotionPresetId.PULSE_SPOTLIGHT -> resolvedMotionPreset
                else -> MotionPresetId.SPRING_POP
            },
            clipDurationUs = durUs.coerceAtMost(4_500_000L)
        )
        val textClip = EditorClip(
            id = textClipId,
            assetId = "text_$textClipId",
            label = titleText,
            timelineStartUs = 0L,
            sourceStartUs = 0L,
            sourceEndUs = durUs.coerceAtMost(4_500_000L),
            transform = TransformSpec(translateY = if (preset.category == "Documentary") 0.25f else 0f),
            keyframes = textKeyframes,
            textStyle = com.kimo.core.model.TextOverlayStyleSpec(
                textColorHex = 0xFFFFFFFFL,
                accentColorHex = preset.accentHex,
                uppercase = titleText == titleText.uppercase()
            )
        )

        val seededSubtitles = if (project.subtitles.isNotEmpty()) {
            project.subtitles
        } else {
            val totalSubDur = project.durationUs.coerceAtLeast(durUs).coerceAtLeast(4_000_000L)
            val cue1End = (totalSubDur / 2L).coerceIn(1_800_000L, 4_200_000L)
            val line1 = preset.captionSample.ifBlank { preset.name }
            val line2 = preset.headlineSample.ifBlank { "Tap to edit captions" }
            buildList {
                add(
                    com.kimo.core.model.SubtitleCue(
                        id = "sub_${UUID.randomUUID().toString().take(8)}",
                        startUs = 200_000L,
                        endUs = cue1End,
                        originalText = line1,
                        sourceLanguage = "en",
                        templateId = resolvedSubtitlePreset.id
                    )
                )
                if (totalSubDur > cue1End + 900_000L && !line2.equals(line1, ignoreCase = true)) {
                    add(
                        com.kimo.core.model.SubtitleCue(
                            id = "sub_${UUID.randomUUID().toString().take(8)}",
                            startUs = cue1End + 150_000L,
                            endUs = (cue1End + 2_600_000L).coerceAtMost(totalSubDur),
                            originalText = line2,
                            sourceLanguage = "en",
                            templateId = resolvedSubtitlePreset.id
                        )
                    )
                }
            }
        }

        val subtitleClips = seededSubtitles.map { cue ->
            EditorClip(
                id = "subclip_${cue.id}",
                assetId = "sub_${cue.id}",
                label = cue.originalText,
                timelineStartUs = cue.startUs,
                sourceStartUs = 0L,
                sourceEndUs = (cue.endUs - cue.startUs).coerceAtLeast(TimelineEngine.MIN_CLIP_DURATION_US)
            )
        }

        val unlockedMappedTracks = project.tracks.map { track ->
            when (track.type) {
                TrackType.TEXT -> track.copy(
                    visible = true,
                    locked = false,
                    clips = if (track.clips.isEmpty()) listOf(textClip) else track.clips
                )
                TrackType.SUBTITLE -> track.copy(
                    visible = true,
                    locked = false,
                    clips = if (track.clips.isEmpty()) subtitleClips else track.clips
                )
                TrackType.VIDEO, TrackType.IMAGE -> track.copy(
                    visible = true,
                    locked = false,
                    clips = track.clips.mapIndexed { idx, clip ->
                        val noisePreset = if (preset.category == "Documentary") {
                            NoiseCleanPreset.MAX_CROWD_CUT
                        } else {
                            NoiseCleanPreset.STUDIO_SPEECH
                        }
                        clip.copy(
                            colorGrade = resolvedColorGrade,
                            inTransition = if (idx > 0) templateTransition else clip.inTransition,
                            keyframes = generateKeyframesForPreset(resolvedMotionPreset, TimelineEngine.clipDurationUs(clip)),
                            audioEnhancement = clip.audioEnhancement.copy(
                                noiseCleanEnabled = true,
                                preset = noisePreset,
                                suppressionStrength = noisePreset.suppressionStrength,
                                voiceIsolationLevel = noisePreset.voiceIsolation
                            )
                        )
                    }
                )
                else -> track.copy(visible = true, locked = false)
            }
        }.toMutableList()

        if (unlockedMappedTracks.none { it.type == TrackType.TEXT }) {
            unlockedMappedTracks += EditorTrack(
                id = "track_text_${UUID.randomUUID().toString().take(6)}",
                name = "Text",
                type = TrackType.TEXT,
                clips = listOf(textClip),
                visible = true,
                locked = false
            )
        }
        if (unlockedMappedTracks.none { it.type == TrackType.SUBTITLE }) {
            unlockedMappedTracks += EditorTrack(
                id = "track_sub_${UUID.randomUUID().toString().take(6)}",
                name = "Subtitles",
                type = TrackType.SUBTITLE,
                clips = subtitleClips,
                visible = true,
                locked = false
            )
        }

        val resolvedCanvasBg = if (project.canvasBackground.mode == com.kimo.core.model.CanvasBackgroundMode.BLACK) {
            val stop1 = if ((preset.secondaryHex ushr 24) == 0L) (preset.secondaryHex or 0xFF000000L) else preset.secondaryHex
            val stop2 = blendArgbDark(preset.accentHex, 0.35f)
            com.kimo.core.model.CanvasBackgroundSpec(
                mode = com.kimo.core.model.CanvasBackgroundMode.GRADIENT,
                primaryColorHex = stop1,
                secondaryColorHex = stop2,
                gradientAngleDeg = 135f
            )
        } else {
            project.canvasBackground
        }

        val resolvedAspect = preset.defaultAspect
        val next = project.copy(
            aspectRatio = resolvedAspect,
            width = resolvedAspect.width,
            height = resolvedAspect.height,
            tracks = unlockedMappedTracks,
            subtitles = seededSubtitles,
            subtitleStyle = resolvedSubtitleStyle,
            canvasBackground = resolvedCanvasBg,
            appliedPresetId = preset.id
        )
        return next.copy(durationUs = TimelineEngine.computeProjectDurationUs(next).coerceAtLeast(durUs))
    }

    private fun blendArgbDark(argb: Long, factor: Float): Long {
        val r = ((((argb ushr 16) and 0xFFL).toFloat()) * factor).toLong().coerceIn(8L, 255L)
        val g = ((((argb ushr 8) and 0xFFL).toFloat()) * factor).toLong().coerceIn(8L, 255L)
        val b = (((argb and 0xFFL).toFloat()) * factor).toLong().coerceIn(10L, 255L)
        return (0xFFL shl 24) or (r shl 16) or (g shl 8) or b
    }

    fun generateKeyframesForKenBurns(
        preset: KenBurnsPreset,
        clipDurationUs: Long
    ): List<Keyframe> {
        val dur = clipDurationUs.coerceAtLeast(TimelineEngine.MIN_CLIP_DURATION_US)
        val smooth = EasingSpec(EasingType.EASE_IN_OUT, 0.25f, 0.1f, 0.25f, 1f)
        return when (preset) {
            KenBurnsPreset.NONE -> emptyList()
            KenBurnsPreset.ZOOM_IN_SLOW -> listOf(
                kf(0L, KeyframeProperty.SCALE, 1.0f, smooth),
                kf(dur, KeyframeProperty.SCALE, 1.22f, smooth)
            )
            KenBurnsPreset.ZOOM_OUT_SLOW -> listOf(
                kf(0L, KeyframeProperty.SCALE, 1.24f, smooth),
                kf(dur, KeyframeProperty.SCALE, 1.0f, smooth)
            )
            KenBurnsPreset.PAN_LEFT_TO_RIGHT -> listOf(
                kf(0L, KeyframeProperty.SCALE, 1.14f, smooth),
                kf(dur, KeyframeProperty.SCALE, 1.14f, smooth),
                kf(0L, KeyframeProperty.TRANSLATE_X, -0.08f, smooth),
                kf(dur, KeyframeProperty.TRANSLATE_X, 0.08f, smooth)
            )
            KenBurnsPreset.PAN_RIGHT_TO_LEFT -> listOf(
                kf(0L, KeyframeProperty.SCALE, 1.14f, smooth),
                kf(dur, KeyframeProperty.SCALE, 1.14f, smooth),
                kf(0L, KeyframeProperty.TRANSLATE_X, 0.08f, smooth),
                kf(dur, KeyframeProperty.TRANSLATE_X, -0.08f, smooth)
            )
        }
    }

    fun applyKenBurnsPresetToClip(
        project: EditorProject,
        trackId: String,
        clipId: String,
        preset: KenBurnsPreset
    ): EditorProject {
        val updatedTracks = project.tracks.map { track ->
            if (track.id != trackId || track.locked) track
            else track.copy(
                clips = track.clips.map { clip ->
                    if (clip.id != clipId) clip
                    else {
                        val durUs = TimelineEngine.clipDurationUs(clip)
                        clip.copy(
                            kenBurnsPreset = preset,
                            keyframes = generateKeyframesForKenBurns(preset, durUs)
                        )
                    }
                }
            )
        }
        return project.copy(tracks = updatedTracks)
    }

    private fun kf(timeOffsetUs: Long, property: KeyframeProperty, value: Float, easing: EasingSpec): Keyframe {
        return Keyframe(
            id = "kf_${UUID.randomUUID().toString().take(6)}",
            timeOffsetUs = timeOffsetUs,
            property = property,
            value = value,
            easing = easing
        )
    }
}
