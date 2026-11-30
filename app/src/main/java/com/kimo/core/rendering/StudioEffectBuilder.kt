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
        includeSingleTrackOpacity: Boolean = true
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

        clip.effects.filter { it.enabled }.forEach { spec ->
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

        if (clip.colorGrade.enabled) {
            effects.addAll(com.kimo.core.color.ColorGradingEngine.buildMedia3ColorEffects(clip.colorGrade))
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

        if (targetWidth != null && targetHeight != null) {
            effects.add(
                Presentation.createForWidthAndHeight(
                    targetWidth,
                    targetHeight,
                    Presentation.LAYOUT_SCALE_TO_FIT
                )
            )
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
                val alpha = if (activeClip != null) {
                    val durUs = TimelineEngine.clipDurationUs(activeClip)
                    MotionCurveEvaluator.evaluateEffectiveOpacityAt(
                        clip = activeClip,
                        localTimeOffsetUs = (presentationTimeUs - activeClip.timelineStartUs).coerceAtLeast(0L),
                        clipDurationUs = durUs
                    )
                } else {
                    if (inputId == 0) 1f else 0f
                }

                // Secondary overlay tracks default to a clean 50% PiP frame if unscaled
                val builder = StaticOverlaySettings.Builder()
                    .setAlphaScale(alpha)
                if (inputId > 0 && activeClip != null && activeClip.transform.scaleX == 1f && activeClip.keyframes.isEmpty()) {
                    builder.setScale(0.5f, 0.5f)
                }
                return builder.build()
            }
        }
    }
}
