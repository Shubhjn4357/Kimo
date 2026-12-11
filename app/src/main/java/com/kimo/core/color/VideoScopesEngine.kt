package com.kimo.core.color

import android.graphics.Bitmap
import com.kimo.core.model.ColorGradeSpec
import kotlin.math.max
import kotlin.math.roundToInt

enum class FloatingScopeMode(val label: String) {
    WAVEFORM("Waveform"),
    RGB_PARADE("Parade"),
    VECTORSCOPE("Vector"),
    ALL_IN_ONE("All 3")
}

data class VectorscopeDot(
    val cb: Float, // -0.5f..+0.5f (X axis)
    val cr: Float, // -0.5f..+0.5f (Y axis, inverted upward on canvas)
    val argb: Int
)

/**
 * Lightweight broadcast video telemetry snapshot computed off-thread from real preview frames
 * (with active ColorGradeSpec matrix + 8-Channel HSL adjustments evaluated per pixel).
 */
data class VideoScopeTelemetry(
    val waveformCols: Int,
    val paradeCols: Int,
    val verticalBins: Int,
    val lumaGrid: FloatArray,
    val redGrid: FloatArray,
    val greenGrid: FloatArray,
    val blueGrid: FloatArray,
    val vectorDots: List<VectorscopeDot>,
    val peakLumaIre: Int,
    val avgLumaIre: Int,
    val clippedHighlightsPct: Float,
    val crushedShadowsPct: Float
)

object VideoScopesEngine {

    const val WAVEFORM_COLS = 48
    const val PARADE_COLS = 24
    const val VERTICAL_BINS = 24

    fun analyzeBitmap(
        bitmap: Bitmap?,
        colorGrade: ColorGradeSpec
    ): VideoScopeTelemetry {
        if (bitmap == null || bitmap.width <= 0 || bitmap.height <= 0) {
            return analyzeCalibratedColorBars(colorGrade)
        }
        val sampleW = 64
        val sampleH = 36
        val pixels = IntArray(sampleW * sampleH)
        val bw = bitmap.width
        val bh = bitmap.height
        for (y in 0 until sampleH) {
            val py = ((y + 0.5f) / sampleH * bh).toInt().coerceIn(0, bh - 1)
            for (x in 0 until sampleW) {
                val px = ((x + 0.5f) / sampleW * bw).toInt().coerceIn(0, bw - 1)
                pixels[y * sampleW + x] = bitmap.getPixel(px, py)
            }
        }
        return analyzeArgbPixels(pixels, sampleW, sampleH, colorGrade)
    }

    /**
     * Generates a SMPTE-inspired color bar + luma ramp reference frame when no decoded bitmap
     * is available yet, passed through the exact same grade + 8-band HSL pipeline.
     */
    fun analyzeCalibratedColorBars(colorGrade: ColorGradeSpec): VideoScopeTelemetry {
        val w = 48
        val h = 24
        val pixels = IntArray(w * h)
        val bars = intArrayOf(
            0xFFD8D8D8.toInt(),
            0xFFD8D828.toInt(),
            0xFF28D8D8.toInt(),
            0xFF28D828.toInt(),
            0xFFD828D8.toInt(),
            0xFFD82828.toInt(),
            0xFF2828D8.toInt(),
            0xFF181818.toInt()
        )
        for (y in 0 until h) {
            val isRampRow = y >= (h * 2) / 3
            for (x in 0 until w) {
                pixels[y * w + x] = if (isRampRow) {
                    val v = ((x.toFloat() / (w - 1).toFloat()) * 255f).roundToInt().coerceIn(0, 255)
                    (0xFF shl 24) or (v shl 16) or (v shl 8) or v
                } else {
                    val barIdx = ((x * bars.size) / w).coerceIn(0, bars.lastIndex)
                    bars[barIdx]
                }
            }
        }
        return analyzeArgbPixels(pixels, w, h, colorGrade)
    }

    fun analyzeArgbPixels(
        argbPixels: IntArray,
        width: Int,
        height: Int,
        colorGrade: ColorGradeSpec
    ): VideoScopeTelemetry {
        val safeW = width.coerceAtLeast(1)
        val safeH = height.coerceAtLeast(1)
        val matrix = if (colorGrade.enabled) {
            ColorGradingEngine.computeColorMatrixArray(colorGrade)
        } else null
        val applyHsl = HslSecondaryShaderEngine.hasActiveHslBands(colorGrade)
        val hslBands = colorGrade.hslBands
        val hslIntensity = colorGrade.intensity.coerceIn(0f, 1.5f)

        val lumaCounts = IntArray(WAVEFORM_COLS * VERTICAL_BINS)
        val rCounts = IntArray(PARADE_COLS * VERTICAL_BINS)
        val gCounts = IntArray(PARADE_COLS * VERTICAL_BINS)
        val bCounts = IntArray(PARADE_COLS * VERTICAL_BINS)
        val vectorDots = ArrayList<VectorscopeDot>(320)

        var totalPixels = 0
        var lumaSum = 0.0
        var peakLuma = 0f
        var clippedCount = 0
        var crushedCount = 0
        val vectorStride = max(1, (safeW * safeH) / 280)

        for (y in 0 until safeH) {
            val rowOff = y * safeW
            for (x in 0 until safeW) {
                val idx = rowOff + x
                if (idx >= argbPixels.size) break
                val px = argbPixels[idx]
                var r = ((px ushr 16) and 0xFF) / 255f
                var g = ((px ushr 8) and 0xFF) / 255f
                var b = (px and 0xFF) / 255f

                if (matrix != null) {
                    val ro = (matrix[0] * r + matrix[1] * g + matrix[2] * b + matrix[4] / 255f).coerceIn(0f, 1f)
                    val go = (matrix[5] * r + matrix[6] * g + matrix[7] * b + matrix[9] / 255f).coerceIn(0f, 1f)
                    val bo = (matrix[10] * r + matrix[11] * g + matrix[12] * b + matrix[14] / 255f).coerceIn(0f, 1f)
                    r = ro
                    g = go
                    b = bo
                }
                if (applyHsl) {
                    val (hr, hg, hb) = HslSecondaryShaderEngine.apply8ChannelHsl(r, g, b, hslBands, hslIntensity)
                    r = hr
                    g = hg
                    b = hb
                }

                // Rec.709 Luma & Cb/Cr chroma
                val luma = (0.2126f * r + 0.7152f * g + 0.0722f * b).coerceIn(0f, 1f)
                lumaSum += luma
                if (luma > peakLuma) peakLuma = luma
                if (luma >= 0.975f) clippedCount++
                if (luma <= 0.025f) crushedCount++
                totalPixels++

                val wfCol = ((x * WAVEFORM_COLS) / safeW).coerceIn(0, WAVEFORM_COLS - 1)
                val wfBin = (luma * (VERTICAL_BINS - 1)).roundToInt().coerceIn(0, VERTICAL_BINS - 1)
                lumaCounts[wfCol * VERTICAL_BINS + wfBin]++

                val pCol = ((x * PARADE_COLS) / safeW).coerceIn(0, PARADE_COLS - 1)
                val rBin = (r * (VERTICAL_BINS - 1)).roundToInt().coerceIn(0, VERTICAL_BINS - 1)
                val gBin = (g * (VERTICAL_BINS - 1)).roundToInt().coerceIn(0, VERTICAL_BINS - 1)
                val bBin = (b * (VERTICAL_BINS - 1)).roundToInt().coerceIn(0, VERTICAL_BINS - 1)
                rCounts[pCol * VERTICAL_BINS + rBin]++
                gCounts[pCol * VERTICAL_BINS + gBin]++
                bCounts[pCol * VERTICAL_BINS + bBin]++

                if (idx % vectorStride == 0) {
                    val cb = ((b - luma) / 1.8556f).coerceIn(-0.5f, 0.5f)
                    val cr = ((r - luma) / 1.5748f).coerceIn(-0.5f, 0.5f)
                    val outArgb = (0xFF shl 24) or
                        ((r * 255f).roundToInt().coerceIn(0, 255) shl 16) or
                        ((g * 255f).roundToInt().coerceIn(0, 255) shl 8) or
                        (b * 255f).roundToInt().coerceIn(0, 255)
                    vectorDots.add(VectorscopeDot(cb = cb, cr = cr, argb = outArgb))
                }
            }
        }

        val denom = totalPixels.coerceAtLeast(1).toFloat()
        return VideoScopeTelemetry(
            waveformCols = WAVEFORM_COLS,
            paradeCols = PARADE_COLS,
            verticalBins = VERTICAL_BINS,
            lumaGrid = normalizeGrid(lumaCounts),
            redGrid = normalizeGrid(rCounts),
            greenGrid = normalizeGrid(gCounts),
            blueGrid = normalizeGrid(bCounts),
            vectorDots = vectorDots,
            peakLumaIre = (peakLuma * 100f).roundToInt().coerceIn(0, 100),
            avgLumaIre = ((lumaSum / denom) * 100.0).roundToInt().coerceIn(0, 100),
            clippedHighlightsPct = (clippedCount / denom) * 100f,
            crushedShadowsPct = (crushedCount / denom) * 100f
        )
    }

    private fun normalizeGrid(counts: IntArray): FloatArray {
        val maxVal = counts.maxOrNull()?.coerceAtLeast(1) ?: 1
        val out = FloatArray(counts.size)
        val inv = 1f / maxVal.toFloat()
        for (i in counts.indices) {
            // Boost faint trace visibility cleanly with sqrt curve
            val norm = (counts[i] * inv).coerceIn(0f, 1f)
            out[i] = kotlin.math.sqrt(norm)
        }
        return out
    }
}
