package com.kimo.core.rendering

import android.graphics.Matrix
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.OverlaySettings
import androidx.media3.common.VideoCompositorSettings
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Brightness
import androidx.media3.effect.Contrast
import androidx.media3.effect.Crop
import androidx.media3.effect.GaussianBlur
import androidx.media3.effect.HslAdjustment
import androidx.media3.effect.MatrixTransformation
import androidx.media3.effect.Presentation
import androidx.media3.effect.RgbAdjustment
import androidx.media3.effect.RgbFilter
import androidx.media3.effect.RgbMatrix
import androidx.media3.effect.StaticOverlaySettings
import com.kimo.core.model.CutoutMode
import com.kimo.core.model.EditorClip
import com.kimo.core.model.KeyframeProperty
import com.kimo.core.motion.MotionCurveEvaluator
import com.kimo.core.motion.VisualEffectPresetId
import com.kimo.core.timeline.TimelineEngine

/**
 * Shared Media3 GL Effect and VideoCompositorSettings pipeline used identically by both
 * live preview (CompositionPlayer) and final MP4 export (Transformer) for strict visual parity.
 */
@OptIn(UnstableApi::class)
object StudioEffectBuilder {

    fun buildClipVideoEffects(
        clip: EditorClip,
        targetWidth: Int? = null,
        targetHeight: Int? = null,
        includeSingleTrackOpacity: Boolean = true,
        adjustmentClips: List<EditorClip> = emptyList(),
        canvasBackground: com.kimo.core.model.CanvasBackgroundSpec = com.kimo.core.model.CanvasBackgroundSpec()
    ): List<Effect> {
        val effects = mutableListOf<Effect>()

        // Apply non-destructive crop in NDC [-1, 1] when configured on base transform
        val cropLeft = clip.transform.cropLeft.coerceIn(0f, 0.45f)
        val cropRight = clip.transform.cropRight.coerceIn(0f, 0.45f)
        val cropTop = clip.transform.cropTop.coerceIn(0f, 0.45f)
        val cropBottom = clip.transform.cropBottom.coerceIn(0f, 0.45f)
        if (cropLeft > 0.001f || cropRight > 0.001f || cropTop > 0.001f || cropBottom > 0.001f) {
            val ndcLeft = (-1f + cropLeft * 2f).coerceIn(-1f, 0.9f)
            val ndcRight = (1f - cropRight * 2f).coerceIn(ndcLeft + 0.05f, 1f)
            val ndcBottom = (-1f + cropBottom * 2f).coerceIn(-1f, 0.9f)
            val ndcTop = (1f - cropTop * 2f).coerceIn(ndcBottom + 0.05f, 1f)
            effects.add(Crop(ndcLeft, ndcRight, ndcBottom, ndcTop))
        }

        val hasMotion = clip.keyframes.any { it.enabled } ||
            clip.transform.translateX != 0f ||
            clip.transform.translateY != 0f ||
            clip.transform.scaleX != 1f ||
            clip.transform.scaleY != 1f ||
            clip.transform.rotationDegrees != 0f ||
            clip.transform.anchorX != 0.5f ||
            clip.transform.anchorY != 0.5f ||
            clip.transform.flipHorizontal ||
            clip.transform.flipVertical

        if (hasMotion) {
            effects.add(
                MatrixTransformation { presentationTimeUs ->
                    val t = MotionCurveEvaluator.evaluateTransformAt(clip, presentationTimeUs)
                    val matrix = Matrix()
                    val pivotX = (t.anchorX - 0.5f) * 2f
                    val pivotY = (0.5f - t.anchorY) * 2f
                    val sx = if (t.flipHorizontal) -t.scaleX else t.scaleX
                    val sy = if (t.flipVertical) -t.scaleY else t.scaleY
                    matrix.postScale(sx, sy, pivotX, pivotY)
                    if (t.rotationDegrees != 0f) {
                        matrix.postRotate(-t.rotationDegrees, pivotX, pivotY)
                    }
                    if (t.translateX != 0f || t.translateY != 0f) {
                        // Media3 MatrixTransformation operates in NDC [-1, 1]
                        matrix.postTranslate(t.translateX * 2f, -t.translateY * 2f)
                    }
                    matrix
                }
            )
        }

        // Single-track opacity & fade transition rendering (matches live Canvas alpha)
        val hasOpacityMod = clip.transform.opacity < 0.999f ||
            clip.keyframes.any { it.enabled && it.property == KeyframeProperty.OPACITY } ||
            clip.effects.any { it.enabled && it.effectType.startsWith("transition_") }
        if (includeSingleTrackOpacity && hasOpacityMod) {
            val clipDurUs = TimelineEngine.clipDurationUs(clip)
            effects.add(
                RgbMatrix { presentationTimeUs, _ ->
                    val alpha = MotionCurveEvaluator.evaluateEffectiveOpacityAt(
                        clip = clip,
                        localTimeOffsetUs = presentationTimeUs.coerceAtLeast(0L),
                        clipDurationUs = clipDurUs
                    ).coerceIn(0f, 1f)
                    floatArrayOf(
                        alpha, 0f, 0f, 0f,
                        0f, alpha, 0f, 0f,
                        0f, 0f, alpha, 0f,
                        0f, 0f, 0f, 1f
                    )
                }
            )
        }

        val allClipEffects = clip.effects + adjustmentClips.flatMap { it.effects }
        allClipEffects.filter { it.enabled }.forEach { spec ->
            val intensity = spec.intensity.coerceIn(0f, 1f)
            when (spec.effectType) {
                VisualEffectPresetId.CINEMA_CONTRAST.effectType -> {
                    effects.add(Contrast(0.28f * intensity))
                    effects.add(Brightness(-0.04f * intensity))
                }
                VisualEffectPresetId.WARM_BLOOM.effectType -> {
                    effects.add(
                        RgbAdjustment.Builder()
                            .setRedScale(1f + 0.22f * intensity)
                            .setGreenScale(1f + 0.06f * intensity)
                            .setBlueScale((1f - 0.14f * intensity).coerceAtLeast(0.6f))
                            .build()
                    )
                    effects.add(Brightness(0.08f * intensity))
                }
                VisualEffectPresetId.COOL_STUDIO.effectType -> {
                    effects.add(
                        RgbAdjustment.Builder()
                            .setRedScale((1f - 0.14f * intensity).coerceAtLeast(0.6f))
                            .setGreenScale(1f + 0.06f * intensity)
                            .setBlueScale(1f + 0.24f * intensity)
                            .build()
                    )
                }
                VisualEffectPresetId.VIVID_POP.effectType -> {
                    effects.add(
                        HslAdjustment.Builder()
                            .adjustSaturation(45f * intensity)
                            .build()
                    )
                    effects.add(Contrast(0.14f * intensity))
                }
                VisualEffectPresetId.SOFT_BLUR.effectType -> {
                    effects.add(GaussianBlur(1.5f + 6.5f * intensity))
                }
                VisualEffectPresetId.MONO_NOIR.effectType -> {
                    effects.add(RgbFilter.createGrayscaleFilter())
                    effects.add(Contrast(0.22f * intensity))
                }
                VisualEffectPresetId.FILM_HALATION.effectType -> {
                    effects.add(
                        com.kimo.feature.camera.effects.CameraLookRetouchGlEffect(
                            filter = com.kimo.feature.camera.domain.model.CameraFilterCatalog.NONE,
                            filterIntensity = 0f,
                            retouch = com.kimo.feature.camera.domain.model.RetouchConfig(),
                            effect = com.kimo.feature.camera.domain.model.CameraEffectSpec(
                                id = VisualEffectPresetId.FILM_HALATION.effectType,
                                kind = com.kimo.feature.camera.domain.model.CameraEffectKind.GLOW_HALATION,
                                enabled = true,
                                intensity = intensity
                            )
                        )
                    )
                }
                VisualEffectPresetId.FILM_GRAIN_35MM.effectType -> {
                    effects.add(
                        com.kimo.feature.camera.effects.CameraLookRetouchGlEffect(
                            filter = com.kimo.feature.camera.domain.model.CameraFilterCatalog.NONE,
                            filterIntensity = 0f,
                            retouch = com.kimo.feature.camera.domain.model.RetouchConfig(),
                            effect = com.kimo.feature.camera.domain.model.CameraEffectSpec(
                                id = VisualEffectPresetId.FILM_GRAIN_35MM.effectType,
                                kind = com.kimo.feature.camera.domain.model.CameraEffectKind.SUBTLE_GRAIN,
                                enabled = true,
                                intensity = intensity
                            )
                        )
                    )
                }
                VisualEffectPresetId.CINEMA_VIGNETTE.effectType -> {
                    effects.add(
                        com.kimo.feature.camera.effects.CameraLookRetouchGlEffect(
                            filter = com.kimo.feature.camera.domain.model.CameraFilterCatalog.NONE,
                            filterIntensity = 0f,
                            retouch = com.kimo.feature.camera.domain.model.RetouchConfig(),
                            effect = com.kimo.feature.camera.domain.model.CameraEffectSpec(
                                id = VisualEffectPresetId.CINEMA_VIGNETTE.effectType,
                                kind = com.kimo.feature.camera.domain.model.CameraEffectKind.SOFT_VIGNETTE,
                                enabled = true,
                                intensity = intensity
                            )
                        )
                    )
                }
                VisualEffectPresetId.SPLIT_TONE.effectType -> {
                    effects.add(
                        com.kimo.feature.camera.effects.CameraLookRetouchGlEffect(
                            filter = com.kimo.feature.camera.domain.model.CameraFilterCatalog.NONE,
                            filterIntensity = 0f,
                            retouch = com.kimo.feature.camera.domain.model.RetouchConfig(),
                            effect = com.kimo.feature.camera.domain.model.CameraEffectSpec(
                                id = VisualEffectPresetId.SPLIT_TONE.effectType,
                                kind = com.kimo.feature.camera.domain.model.CameraEffectKind.SPLIT_TONE,
                                enabled = true,
                                intensity = intensity
                            )
                        )
                    )
                }
                VisualEffectPresetId.CINE_MIST.effectType -> {
                    effects.add(
                        com.kimo.feature.camera.effects.CameraLookRetouchGlEffect(
                            filter = com.kimo.feature.camera.domain.model.CameraFilterCatalog.NONE,
                            filterIntensity = 0f,
                            retouch = com.kimo.feature.camera.domain.model.RetouchConfig(),
                            effect = com.kimo.feature.camera.domain.model.CameraEffectSpec(),
                            cineMistIntensity = intensity
                        )
                    )
                }
                VisualEffectPresetId.SKIN_RETOUCH.effectType -> {
                    effects.add(
                        com.kimo.feature.camera.effects.CameraLookRetouchGlEffect(
                            filter = com.kimo.feature.camera.domain.model.CameraFilterCatalog.NONE,
                            filterIntensity = 0f,
                            retouch = com.kimo.feature.camera.domain.model.RetouchConfig(
                                enabled = true,
                                skinSmoothing = intensity
                            ),
                            effect = com.kimo.feature.camera.domain.model.CameraEffectSpec()
                        )
                    )
                }
                "golden_hour" -> {
                    effects.add(
                        RgbAdjustment.Builder()
                            .setRedScale(1f + 0.18f * intensity)
                            .setGreenScale(1f + 0.08f * intensity)
                            .setBlueScale((1f - 0.18f * intensity).coerceAtLeast(0.55f))
                            .build()
                    )
                    effects.add(Contrast(0.12f * intensity))
                }
                "teal_orange" -> {
                    effects.add(
                        RgbAdjustment.Builder()
                            .setRedScale(1f + 0.14f * intensity)
                            .setGreenScale(1f + 0.03f * intensity)
                            .setBlueScale(1f + 0.16f * intensity)
                            .build()
                    )
                    effects.add(Contrast(0.18f * intensity))
                }
                "clean_studio" -> {
                    effects.add(Brightness(0.05f * intensity))
                    effects.add(Contrast(0.10f * intensity))
                }
                "ken_burns_auto" -> {
                    effects.add(Contrast(0.08f * intensity))
                }
            }
        }

        // Merge Global Adjustment Layer color grades & restyle cleanly on top of this clip
        val mergedColorGrade = StudioCompositingEngine.mergeAdjustmentColorGrades(
            base = clip.colorGrade,
            adjustments = adjustmentClips.map { it.colorGrade }
        )
        val activeRestylePresetId = adjustmentClips.lastOrNull { !it.restylePresetId.isNullOrBlank() }?.restylePresetId
            ?: clip.restylePresetId
        val activeRestyleIntensity = adjustmentClips.lastOrNull { !it.restylePresetId.isNullOrBlank() }?.restyleIntensity
            ?: clip.restyleIntensity

        if (mergedColorGrade.enabled) {
            effects.addAll(com.kimo.core.color.ColorGradingEngine.buildMedia3ColorEffects(mergedColorGrade))
            if (com.kimo.core.color.HslSecondaryShaderEngine.hasActiveHslBands(mergedColorGrade)) {
                effects.add(com.kimo.core.color.HslSecondaryGlEffect(mergedColorGrade))
            }
            if (com.kimo.core.color.LensAndDeflickerShaderEngine.hasActiveOpticalCleanup(mergedColorGrade)) {
                effects.add(com.kimo.core.color.LensAndDeflickerGlEffect(mergedColorGrade))
            }
            if (com.kimo.core.color.FilmFinishShaderEngine.hasActiveFilmFinish(mergedColorGrade)) {
                effects.add(com.kimo.core.color.FilmFinishGlEffect(mergedColorGrade))
            }
        }

        if (!activeRestylePresetId.isNullOrBlank()) {
            val ri = activeRestyleIntensity.coerceIn(0.05f, 1f)
            when (activeRestylePresetId) {
                "cyber_anime" -> {
                    effects.add(HslAdjustment.Builder().adjustSaturation(48f * ri).build())
                    effects.add(Contrast(0.30f * ri))
                    effects.add(
                        RgbAdjustment.Builder()
                            .setRedScale((1f - 0.06f * ri).coerceAtLeast(0.75f))
                            .setGreenScale(1f + 0.04f * ri)
                            .setBlueScale(1f + 0.18f * ri)
                            .build()
                    )
                }
                "clay_3d" -> {
                    effects.add(HslAdjustment.Builder().adjustSaturation(-14f * ri).build())
                    effects.add(
                        RgbAdjustment.Builder()
                            .setRedScale(1f + 0.12f * ri)
                            .setGreenScale(1f + 0.06f * ri)
                            .setBlueScale((1f - 0.06f * ri).coerceAtLeast(0.75f))
                            .build()
                    )
                    effects.add(GaussianBlur(0.8f * ri))
                }
                "ink_noir" -> {
                    effects.add(RgbFilter.createGrayscaleFilter())
                    effects.add(Contrast(0.55f * ri))
                    effects.add(Brightness(-0.08f * ri))
                }
                "vhs_dream" -> {
                    effects.add(HslAdjustment.Builder().adjustSaturation(22f * ri).build())
                    effects.add(
                        RgbAdjustment.Builder()
                            .setRedScale(1f + 0.16f * ri)
                            .setGreenScale((1f - 0.06f * ri).coerceAtLeast(0.75f))
                            .setBlueScale(1f + 0.18f * ri)
                            .build()
                    )
                    effects.add(GaussianBlur(1.2f * ri))
                }
                "oil_sketch" -> {
                    effects.add(HslAdjustment.Builder().adjustSaturation(38f * ri).build())
                    effects.add(Contrast(0.24f * ri))
                    effects.add(
                        RgbAdjustment.Builder()
                            .setRedScale(1f + 0.12f * ri)
                            .setGreenScale(1f + 0.04f * ri)
                            .setBlueScale((1f - 0.12f * ri).coerceAtLeast(0.7f))
                            .build()
                    )
                }
                "watercolor" -> {
                    effects.add(HslAdjustment.Builder().adjustSaturation(28f * ri).build())
                    effects.add(Brightness(0.08f * ri))
                    effects.add(GaussianBlur(1.5f * ri))
                }
                "holo_chrome" -> {
                    effects.add(HslAdjustment.Builder().adjustSaturation(-32f * ri).build())
                    effects.add(Contrast(0.28f * ri))
                    effects.add(
                        RgbAdjustment.Builder()
                            .setRedScale((1f - 0.08f * ri).coerceAtLeast(0.75f))
                            .setGreenScale(1f + 0.05f * ri)
                            .setBlueScale(1f + 0.22f * ri)
                            .build()
                    )
                }
                "poster_pop" -> {
                    effects.add(HslAdjustment.Builder().adjustSaturation(65f * ri).build())
                    effects.add(Contrast(0.42f * ri))
                }
            }
        }

        if (clip.cutout.enabled && clip.cutout.mode != CutoutMode.NONE) {
            val sens = clip.cutout.sensitivity.coerceIn(0.1f, 1f)
            when (clip.cutout.mode) {
                CutoutMode.AUTO_SUBJECT, CutoutMode.MANUAL_BRUSH, CutoutMode.NONE -> Unit
                CutoutMode.CHROMA_GREEN -> {
                    effects.add(
                        RgbAdjustment.Builder()
                            .setRedScale(1f + 0.14f * sens)
                            .setGreenScale((1f - 0.34f * sens).coerceAtLeast(0.55f))
                            .setBlueScale(1f + 0.12f * sens)
                            .build()
                    )
                }
                CutoutMode.CHROMA_BLUE -> {
                    effects.add(
                        RgbAdjustment.Builder()
                            .setRedScale(1f + 0.14f * sens)
                            .setGreenScale(1f + 0.10f * sens)
                            .setBlueScale((1f - 0.36f * sens).coerceAtLeast(0.55f))
                            .build()
                    )
                }
                CutoutMode.LUMA_DARK -> {
                    effects.add(Contrast(0.28f * sens))
                    effects.add(Brightness(-0.10f * sens))
                }
            }
        }

        clip.blendTintHex?.let { argb ->
            val r = (((argb ushr 16) and 0xFF) / 255f).coerceIn(0f, 1f)
            val g = (((argb ushr 8) and 0xFF) / 255f).coerceIn(0f, 1f)
            val b = ((argb and 0xFF) / 255f).coerceIn(0f, 1f)
            effects.add(
                RgbAdjustment.Builder()
                    .setRedScale((0.78f + r * 0.42f).coerceIn(0.6f, 1.35f))
                    .setGreenScale((0.78f + g * 0.42f).coerceIn(0.6f, 1.35f))
                    .setBlueScale((0.78f + b * 0.42f).coerceIn(0.6f, 1.35f))
                    .build()
            )
        }

        if (clip.privacyBlurRegions.any { it.enabled }) {
            effects.add(PrivacyBlurGlEffect(clip))
        }

        if (clip.chromaKey.enabled || clip.videoMask.isActive || clip.blendMode != com.kimo.core.model.ClipBlendMode.NORMAL) {
            effects.add(StudioCompositingGlEffect(clip))
        }

        if (targetWidth != null && targetHeight != null) {
            if (canvasBackground.mode != com.kimo.core.model.CanvasBackgroundMode.BLACK) {
                effects.add(
                    com.kimo.core.color.CanvasBackgroundFillGlEffect(
                        background = canvasBackground,
                        targetWidth = targetWidth,
                        targetHeight = targetHeight
                    )
                )
            } else {
                effects.add(
                    Presentation.createForWidthAndHeight(
                        targetWidth,
                        targetHeight,
                        Presentation.LAYOUT_SCALE_TO_FIT
                    )
                )
            }
        }

        return effects
    }

    /**
     * Builds a synchronized Media3 VideoCompositorSettings evaluating per-track clip opacity
     * (including transition fades/dissolves and overlay PiP defaults) at any presentationTimeUs
     * across parallel visual sequences.
     */
    fun buildVideoCompositorSettings(
        sequenceClipsByInputId: List<List<EditorClip>>,
        targetWidth: Int? = null,
        targetHeight: Int? = null
    ): VideoCompositorSettings {
        return object : VideoCompositorSettings {
            override fun getOutputSize(inputSizes: List<Size>): Size {
                if (targetWidth != null && targetHeight != null) {
                    return Size(targetWidth, targetHeight)
                }
                return inputSizes.firstOrNull() ?: Size(1080, 1920)
            }

            override fun getOverlaySettings(inputId: Int, presentationTimeUs: Long): OverlaySettings {
                val clips = sequenceClipsByInputId.getOrNull(inputId).orEmpty()
                val activeClip = clips.firstOrNull { clip ->
                    val end = clip.timelineStartUs + TimelineEngine.clipDurationUs(clip)
                    presentationTimeUs in clip.timelineStartUs until end
                }
                val (alpha, trScaleX, trScaleY, trOffsetX) = if (activeClip != null) {
                    val durUs = TimelineEngine.clipDurationUs(activeClip)
                    val localUs = (presentationTimeUs - activeClip.timelineStartUs).coerceAtLeast(0L)
                    val baseAlpha = MotionCurveEvaluator.evaluateEffectiveOpacityAt(
                        clip = activeClip,
                        localTimeOffsetUs = localUs,
                        clipDurationUs = durUs
                    )
                    val tr = com.kimo.core.motion.TimelineTransitionLibrary.evaluateClipTransitions(
                        inTransition = activeClip.inTransition,
                        outTransition = activeClip.outTransition,
                        localUs = localUs,
                        clipDurationUs = durUs
                    )
                    listOf(
                        (baseAlpha * tr.alpha).coerceIn(0f, 1f),
                        tr.scaleX.coerceIn(0.2f, 2.5f),
                        tr.scaleY.coerceIn(0.2f, 2.5f),
                        tr.translateXFraction.coerceIn(-1f, 1f)
                    )
                } else {
                    listOf(if (inputId == 0) 1f else 0f, 1f, 1f, 0f)
                }

                // Secondary overlay tracks default to a clean 50% PiP frame if unscaled
                val baseScaleX = if (inputId > 0 && activeClip != null && activeClip.transform.scaleX == 1f && activeClip.keyframes.isEmpty()) 0.5f else 1f
                val baseScaleY = if (inputId > 0 && activeClip != null && activeClip.transform.scaleX == 1f && activeClip.keyframes.isEmpty()) 0.5f else 1f
                val builder = StaticOverlaySettings.Builder()
                    .setAlphaScale(alpha)
                    .setScale(baseScaleX * trScaleX, baseScaleY * trScaleY)
                if (kotlin.math.abs(trOffsetX) > 0.001f) {
                    builder.setBackgroundFrameAnchor(trOffsetX, 0f)
                }
                return builder.build()
            }
        }
    }
}
