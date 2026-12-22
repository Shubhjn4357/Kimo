package com.kimo.core.color

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.kimo.core.model.ColorGradeSpec
import java.io.File
import kotlin.math.sqrt

/**
 * Per-frame color statistics extracted from a real thumbnail or sampled video frame.
 */
data class FrameColorStats(
    val meanLuma: Float,
    val stdLuma: Float,
    val meanR: Float,
    val meanG: Float,
    val meanB: Float,
    val meanSaturation: Float
)

/**
 * Shot-to-shot Color Match engine that matches exposure, contrast, white balance,
 * tint, and saturation from any reference clip to a target clip.
 */
object ColorMatchEngine {

    /**
     * Pure JVM-testable stats extraction over packed ARGB_8888 pixels.
     */
    fun computeFrameColorStats(pixelsArgb: IntArray): FrameColorStats {
        if (pixelsArgb.isEmpty()) {
            return FrameColorStats(
                meanLuma = 0.5f,
                stdLuma = 0.2f,
                meanR = 0.5f,
                meanG = 0.5f,
                meanB = 0.5f,
                meanSaturation = 0.3f
            )
        }
        var sumR = 0.0
        var sumG = 0.0
        var sumB = 0.0
        var sumL = 0.0
        var sumL2 = 0.0
        var sumSat = 0.0
        val count = pixelsArgb.size.toDouble()

        for (px in pixelsArgb) {
            val r = ((px shr 16) and 0xFF) / 255.0
            val g = ((px shr 8) and 0xFF) / 255.0
            val b = (px and 0xFF) / 255.0
            val luma = 0.2126 * r + 0.7152 * g + 0.0722 * b
            val maxC = maxOf(r, g, b)
            val minC = minOf(r, g, b)
            val sat = if (maxC > 1e-4) (maxC - minC) / maxC else 0.0
            sumR += r
            sumG += g
            sumB += b
            sumL += luma
            sumL2 += luma * luma
            sumSat += sat
        }

        val meanL = (sumL / count).toFloat()
        val variance = ((sumL2 / count) - (meanL * meanL)).coerceAtLeast(0.0)
        return FrameColorStats(
            meanLuma = meanL.coerceIn(0f, 1f),
            stdLuma = sqrt(variance).toFloat().coerceIn(0.01f, 0.5f),
            meanR = (sumR / count).toFloat().coerceIn(0f, 1f),
            meanG = (sumG / count).toFloat().coerceIn(0f, 1f),
            meanB = (sumB / count).toFloat().coerceIn(0f, 1f),
            meanSaturation = (sumSat / count).toFloat().coerceIn(0f, 1f)
        )
    }

    /**
     * Computes clamped [ColorGradeSpec] adjustments that shift [sourceStats] toward [referenceStats].
     */
    fun computeColorMatchGrade(
        sourceStats: FrameColorStats,
        referenceStats: FrameColorStats,
        strength: Float = 0.85f
    ): ColorGradeSpec {
        val k = strength.coerceIn(0f, 1f)
        val rawExposureEv = ((referenceStats.meanLuma - sourceStats.meanLuma) * 2.4f).coerceIn(-1.2f, 1.2f)
        val contrastRatio = (referenceStats.stdLuma / sourceStats.stdLuma.coerceAtLeast(0.05f)) - 1.0f
        val rawContrast = (contrastRatio * 0.55f).coerceIn(-0.40f, 0.55f)

        val srcRb = (sourceStats.meanR - sourceStats.meanB)
        val refRb = (referenceStats.meanR - referenceStats.meanB)
        val rawTemp = ((refRb - srcRb) * 2.2f).coerceIn(-0.75f, 0.75f)

        val srcGm = sourceStats.meanG - 0.5f * (sourceStats.meanR + sourceStats.meanB)
        val refGm = referenceStats.meanG - 0.5f * (referenceStats.meanR + referenceStats.meanB)
        val rawTint = ((srcGm - refGm) * 2.6f).coerceIn(-0.65f, 0.65f)

        val rawSat = ((referenceStats.meanSaturation - sourceStats.meanSaturation) * 1.4f).coerceIn(-0.55f, 0.65f)

        return ColorGradeSpec(
            enabled = true,
            presetId = "color_match",
            intensity = 1.0f,
            exposure = rawExposureEv * k,
            contrast = rawContrast * k,
            temperature = rawTemp * k,
            tint = rawTint * k,
            saturation = rawSat * k,
            vibrance = (rawSat * 0.35f * k).coerceIn(-0.4f, 0.4f)
        )
    }

    /**
     * Loads downscaled RGB stats from a local file path or content URI.
     */
    fun extractStatsFromModel(context: Context, model: Any?): FrameColorStats? {
        val bitmap = decodeSmallBitmap(context, model) ?: return null
        return try {
            val w = bitmap.width
            val h = bitmap.height
            val pixels = IntArray(w * h)
            bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
            computeFrameColorStats(pixels)
        } catch (_: Exception) {
            null
        } finally {
            bitmap.recycle()
        }
    }

    private fun decodeSmallBitmap(context: Context, model: Any?): Bitmap? {
        val opts = BitmapFactory.Options().apply {
            inSampleSize = 4
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return runCatching {
            when (model) {
                is File -> if (model.exists()) BitmapFactory.decodeFile(model.absolutePath, opts) else null
                is String -> {
                    val file = File(model)
                    if (file.exists()) BitmapFactory.decodeFile(file.absolutePath, opts)
                    else {
                        context.contentResolver.openInputStream(Uri.parse(model))?.use { stream ->
                            BitmapFactory.decodeStream(stream, null, opts)
                        }
                    }
                }
                is Uri -> context.contentResolver.openInputStream(model)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, opts)
                }
                else -> null
            }
        }.getOrNull()
    }
}
