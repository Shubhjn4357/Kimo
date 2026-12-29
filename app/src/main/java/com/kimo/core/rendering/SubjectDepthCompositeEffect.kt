package com.kimo.core.rendering

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import java.io.File
import java.security.MessageDigest
import kotlin.math.exp
import kotlin.math.roundToInt

/**
 * High-precision subject alpha-mask refinement and `.r8` disk caching for behind-subject depth text
 * and Barsol high-contrast silhouette flip cards.
 *
 * Applies:
 * 1. 3×3 spatial Gaussian smoothing (`[1,2,1; 2,4,2; 1,2,1] / 16`)
 * 2. Steep sigmoid anti-halo sharpening: `alpha = 1 / (1 + exp(-12 * (m - 0.5)))`
 * 3. 3-frame temporal ring buffer blend (`0.2 * prev2 + 0.3 * prev1 + 0.5 * curr`)
 * 4. Optional `uSilhouetteMode` (`#0A0A0A` obsidian or custom subject cutout silhouette)
 */
object SubjectDepthCompositeEffect {

    private const val SIGMOID_STEEPNESS = 12f

    fun smoothMask3x3(raw: FloatArray, width: Int, height: Int): FloatArray {
        if (width <= 2 || height <= 2 || raw.size < width * height) return raw.copyOf()
        val out = FloatArray(width * height)
        for (y in 0 until height) {
            val ym = (y - 1).coerceAtLeast(0)
            val yp = (y + 1).coerceAtMost(height - 1)
            val rowOffset = y * width
            for (x in 0 until width) {
                val xm = (x - 1).coerceAtLeast(0)
                val xp = (x + 1).coerceAtMost(width - 1)
                val sum =
                    raw[ym * width + xm] * 1f + raw[ym * width + x] * 2f + raw[ym * width + xp] * 1f +
                        raw[rowOffset + xm] * 2f + raw[rowOffset + x] * 4f + raw[rowOffset + xp] * 2f +
                        raw[yp * width + xm] * 1f + raw[yp * width + x] * 2f + raw[yp * width + xp] * 1f
                out[rowOffset + x] = (sum / 16f).coerceIn(0f, 1f)
            }
        }
        return out
    }

    fun applySteepSigmoid(
        smoothed: FloatArray,
        steepness: Float = SIGMOID_STEEPNESS,
        midpoint: Float = 0.5f
    ): FloatArray {
        val out = FloatArray(smoothed.size)
        for (i in smoothed.indices) {
            val m = smoothed[i].coerceIn(0f, 1f)
            val sig = (1.0 / (1.0 + exp((-steepness * (m - midpoint)).toDouble()))).toFloat()
            out[i] = when {
                sig < 0.02f -> 0f
                sig > 0.98f -> 1f
                else -> sig
            }
        }
        return out
    }

    fun blendTemporalRingBuffer(
        prev2: FloatArray?,
        prev1: FloatArray?,
        current: FloatArray
    ): FloatArray {
        if (prev1 == null || prev1.size != current.size) return current.copyOf()
        val hasPrev2 = prev2 != null && prev2.size == current.size
        val out = FloatArray(current.size)
        for (i in current.indices) {
            val v = if (hasPrev2) {
                0.2f * prev2!![i] + 0.3f * prev1[i] + 0.5f * current[i]
            } else {
                0.35f * prev1[i] + 0.65f * current[i]
            }
            out[i] = v.coerceIn(0f, 1f)
        }
        return out
    }

    /**
     * Produces a crisp solid silhouette bitmap (`#0A0A0A` by default) from a normalized alpha mask
     * for Barsol high-contrast crimson/cream silhouette cards (`uSilhouetteMode`).
     */
    fun buildSilhouetteBitmap(
        width: Int,
        height: Int,
        maskAlpha: FloatArray,
        silhouetteColorArgb: Int = Color.parseColor("#0A0A0A")
    ): Bitmap {
        val w = width.coerceAtLeast(1)
        val h = height.coerceAtLeast(1)
        val pixels = IntArray(w * h)
        val r = Color.red(silhouetteColorArgb)
        val g = Color.green(silhouetteColorArgb)
        val b = Color.blue(silhouetteColorArgb)
        val limit = minOf(pixels.size, maskAlpha.size)
        for (i in 0 until limit) {
            val a = (maskAlpha[i].coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255)
            pixels[i] = Color.argb(a, r, g, b)
        }
        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }

    /**
     * Stateful 3-frame temporal smoother + `.r8` single-channel cache helper per clip/timestamp bucket.
     */
    class TemporalMaskStabilizer {
        private var prev2: FloatArray? = null
        private var prev1: FloatArray? = null

        fun reset() {
            prev2 = null
            prev1 = null
        }

        fun process(rawConfidence: FloatArray, width: Int, height: Int): FloatArray {
            val smoothed = smoothMask3x3(rawConfidence, width, height)
            val sharp = applySteepSigmoid(smoothed)
            val stabilized = blendTemporalRingBuffer(prev2, prev1, sharp)
            prev2 = prev1
            prev1 = stabilized
            return stabilized
        }
    }

    object MaskDiskCache {
        fun computeClipMaskHash(sourceKey: String, bucketMs: Long, w: Int, h: Int): String {
            val raw = "$sourceKey@$bucketMs@${w}x$h"
            val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray())
            return digest.take(12).joinToString("") { "%02x".format(it) }
        }

        fun saveR8Mask(context: Context, clipHash: String, alpha: FloatArray): File? {
            return runCatching {
                val dir = File(context.cacheDir, "masks").apply { mkdirs() }
                val file = File(dir, "$clipHash.r8")
                val bytes = ByteArray(alpha.size) { i ->
                    (alpha[i].coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255).toByte()
                }
                file.writeBytes(bytes)
                file
            }.getOrNull()
        }

        fun loadR8Mask(context: Context, clipHash: String, expectedSize: Int): FloatArray? {
            return runCatching {
                val file = File(File(context.cacheDir, "masks"), "$clipHash.r8")
                if (!file.exists() || file.length() != expectedSize.toLong()) return@runCatching null
                val bytes = file.readBytes()
                FloatArray(bytes.size) { i -> (bytes[i].toInt() and 0xFF) / 255f }
            }.getOrNull()
        }
    }
}
