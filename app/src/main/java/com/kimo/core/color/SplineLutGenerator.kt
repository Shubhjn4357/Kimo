package com.kimo.core.color

import android.content.Context
import android.graphics.Bitmap
import android.opengl.GLES20
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import com.kimo.core.model.ColorGradeSpec
import com.kimo.core.model.CurveControlPoint
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Per-channel 256-entry 1D Look-Up Tables compiled from multi-point Fritsch-Carlson
 * monotonic cubic Hermite spline tone curves (Phase 8).
 */
data class ToneCurveLuts(
    val master: FloatArray,
    val red: FloatArray,
    val green: FloatArray,
    val blue: FloatArray,
    val isIdentity: Boolean
) {
    fun sampleChannel(lut: FloatArray, value: Float): Float {
        val scaled = value.coerceIn(0f, 1f) * 255f
        val i0 = scaled.toInt().coerceIn(0, 255)
        val i1 = (i0 + 1).coerceAtMost(255)
        val frac = scaled - i0
        return (lut[i0] + (lut[i1] - lut[i0]) * frac).coerceIn(0f, 1f)
    }

    fun applyToRgb(r: Float, g: Float, b: Float): Triple<Float, Float, Float> {
        if (isIdentity) return Triple(r.coerceIn(0f, 1f), g.coerceIn(0f, 1f), b.coerceIn(0f, 1f))
        val rc = sampleChannel(master, sampleChannel(red, r))
        val gc = sampleChannel(master, sampleChannel(green, g))
        val bc = sampleChannel(master, sampleChannel(blue, b))
        return Triple(rc, gc, bc)
    }
}

/**
 * Pure Fritsch-Carlson monotonic cubic Hermite spline generator & 256-entry 1D LUT compiler.
 * Guarantees exact pass-through of every user control point `f(x_i) == y_i` and eliminates
 * unnatural ringing/overshoot between neighboring curve anchors.
 */
object SplineLutGenerator {

    val DEFAULT_CURVE_POINTS: List<CurveControlPoint> = listOf(
        CurveControlPoint(0f, 0f),
        CurveControlPoint(1f, 1f)
    )

    fun normalizePoints(rawPoints: List<CurveControlPoint>): List<CurveControlPoint> {
        if (rawPoints.isEmpty()) return DEFAULT_CURVE_POINTS
        val sorted = rawPoints
            .map { CurveControlPoint(it.x.coerceIn(0f, 1f), it.y.coerceIn(0f, 1f)) }
            .sortedBy { it.x }

        val deduped = mutableListOf<CurveControlPoint>()
        sorted.forEach { pt ->
            if (deduped.isEmpty()) {
                deduped.add(pt)
            } else if (abs(pt.x - deduped.last().x) < 0.002f) {
                deduped[deduped.lastIndex] = pt
            } else {
                deduped.add(pt)
            }
        }

        if (deduped.first().x > 0.002f) {
            deduped.add(0, CurveControlPoint(0f, deduped.first().y))
        } else {
            deduped[0] = deduped[0].copy(x = 0f)
        }
        if (deduped.last().x < 0.998f) {
            deduped.add(CurveControlPoint(1f, deduped.last().y))
        } else {
            deduped[deduped.lastIndex] = deduped.last().copy(x = 1f)
        }
        return deduped
    }

    fun isIdentityCurve(points: List<CurveControlPoint>): Boolean {
        if (points.isEmpty()) return true
        return points.all { abs(it.y - it.x) < 0.004f }
    }

    /**
     * Evaluates the Fritsch-Carlson monotonic cubic Hermite spline at normalized input [x] in [0f, 1f].
     */
    fun evaluateSpline(rawPoints: List<CurveControlPoint>, x: Float): Float {
        val pts = normalizePoints(rawPoints)
        val clampedX = x.coerceIn(0f, 1f)
        val n = pts.size
        if (n < 2) return clampedX
        if (clampedX <= pts.first().x) return pts.first().y
        if (clampedX >= pts.last().x) return pts.last().y

        val tangents = computeMonotonicTangents(pts)

        // Locate bracketing interval [i, i + 1]
        var idx = 0
        for (i in 0 until n - 1) {
            if (clampedX >= pts[i].x && clampedX <= pts[i + 1].x) {
                idx = i
                break
            }
        }
        val p0 = pts[idx]
        val p1 = pts[idx + 1]
        val h = (p1.x - p0.x).coerceAtLeast(1e-6f)
        val t = ((clampedX - p0.x) / h).coerceIn(0f, 1f)
        val t2 = t * t
        val t3 = t2 * t

        val h00 = 2f * t3 - 3f * t2 + 1f
        val h10 = t3 - 2f * t2 + t
        val h01 = -2f * t3 + 3f * t2
        val h11 = t3 - t2

        val y = h00 * p0.y + h10 * h * tangents[idx] + h01 * p1.y + h11 * h * tangents[idx + 1]
        return y.coerceIn(0f, 1f)
    }

    /**
     * Builds a 256-entry normalized 1D LUT (`[0f..1f]`) from arbitrary spline control points.
     */
    fun buildLut256(rawPoints: List<CurveControlPoint>): FloatArray {
        val pts = normalizePoints(rawPoints)
        val out = FloatArray(256)
        if (isIdentityCurve(pts)) {
            for (i in 0 until 256) out[i] = i / 255f
            return out
        }
        val tangents = computeMonotonicTangents(pts)
        val n = pts.size
        var seg = 0
        for (i in 0 until 256) {
            val x = i / 255f
            while (seg < n - 2 && x > pts[seg + 1].x) {
                seg++
            }
            val p0 = pts[seg]
            val p1 = pts[seg + 1]
            val h = (p1.x - p0.x).coerceAtLeast(1e-6f)
            val t = ((x - p0.x) / h).coerceIn(0f, 1f)
            val t2 = t * t
            val t3 = t2 * t
            val h00 = 2f * t3 - 3f * t2 + 1f
            val h10 = t3 - 2f * t2 + t
            val h01 = -2f * t3 + 3f * t2
            val h11 = t3 - t2
            out[i] = (h00 * p0.y + h10 * h * tangents[seg] + h01 * p1.y + h11 * h * tangents[seg + 1])
                .coerceIn(0f, 1f)
        }
        return out
    }

    fun computeChannelLuts(spec: ColorGradeSpec): ToneCurveLuts {
        val masterId = isIdentityCurve(spec.masterCurvePoints)
        val redId = isIdentityCurve(spec.redCurvePoints)
        val greenId = isIdentityCurve(spec.greenCurvePoints)
        val blueId = isIdentityCurve(spec.blueCurvePoints)
        return ToneCurveLuts(
            master = buildLut256(spec.masterCurvePoints),
            red = buildLut256(spec.redCurvePoints),
            green = buildLut256(spec.greenCurvePoints),
            blue = buildLut256(spec.blueCurvePoints),
            isIdentity = masterId && redId && greenId && blueId
        )
    }

    /**
     * Least-squares linear slope & intercept summary of a 1D curve for Compose ColorMatrix preview sync.
     * Returns `Pair(gainMultiplier, offsetIn0To1)` where identity curve yields `(1f, 0f)`.
     */
    fun approximateLinearTransform(rawPoints: List<CurveControlPoint>): Pair<Float, Float> {
        if (isIdentityCurve(rawPoints)) return 1f to 0f
        val lut = buildLut256(rawPoints)
        val yLow = lut[32]
        val yMid = lut[128]
        val yHigh = lut[224]
        val slope = ((yHigh - yLow) / (192f / 255f)).coerceIn(0.35f, 2.2f)
        val intercept = (yMid - slope * 0.5f).coerceIn(-0.45f, 0.45f)
        return slope to intercept
    }

    private fun computeMonotonicTangents(pts: List<CurveControlPoint>): FloatArray {
        val n = pts.size
        val deltas = FloatArray(n - 1)
        val h = FloatArray(n - 1)
        for (i in 0 until n - 1) {
            h[i] = (pts[i + 1].x - pts[i].x).coerceAtLeast(1e-6f)
            deltas[i] = (pts[i + 1].y - pts[i].y) / h[i]
        }

        val m = FloatArray(n)
        m[0] = deltas[0]
        m[n - 1] = deltas[n - 2]
        for (i in 1 until n - 1) {
            if (deltas[i - 1] * deltas[i] <= 0f) {
                m[i] = 0f
            } else {
                val w1 = 2f * h[i] + h[i - 1]
                val w2 = h[i] + 2f * h[i - 1]
                m[i] = (w1 + w2) / (w1 / deltas[i - 1] + w2 / deltas[i])
            }
        }

        // Fritsch-Carlson overshoot prevention clamp: alpha^2 + beta^2 <= 9
        for (i in 0 until n - 1) {
            val d = deltas[i]
            if (abs(d) < 1e-6f) {
                m[i] = 0f
                m[i + 1] = 0f
            } else {
                val alpha = m[i] / d
                val beta = m[i + 1] / d
                val radius = hypot(alpha.toDouble(), beta.toDouble()).toFloat()
                if (radius > 3f) {
                    val tau = 3f / radius
                    m[i] = tau * alpha * d
                    m[i + 1] = tau * beta * d
                }
            }
        }
        return m
    }
}

/**
 * Hardware-accelerated OpenGL ES 2.0 1D Tone-Curve LUT shader for Media3 preview & export parity.
 * Packs `[Red, Green, Blue, Master]` 256-entry curves into a single 256x1 RGBA texture.
 */
@UnstableApi
class ToneCurveLutGlEffect(
    private val luts: ToneCurveLuts
) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram {
        return ToneCurveLutShaderProgram(luts, useHdr)
    }

    override fun isNoOp(inputWidth: Int, inputHeight: Int): Boolean = luts.isIdentity
}

@UnstableApi
private class ToneCurveLutShaderProgram(
    private val luts: ToneCurveLuts,
    useHdr: Boolean
) : BaseGlShaderProgram(useHdr, 1) {

    private var glProgram: GlProgram? = null
    private var lutTexId: Int = 0

    init {
        try {
            val program = GlProgram(VERTEX_SHADER, FRAGMENT_SHADER)
            program.setBufferAttribute(
                "aFramePosition",
                GlUtil.getNormalizedCoordinateBounds(),
                GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE
            )
            glProgram = program
            uploadLutTexture()
        } catch (e: Exception) {
            throw VideoFrameProcessingException(e)
        }
    }

    private fun uploadLutTexture() {
        val tex = IntArray(1)
        GLES20.glGenTextures(1, tex, 0)
        lutTexId = tex[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, lutTexId)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)

        val buf = ByteBuffer.allocateDirect(256 * 4)
        for (i in 0 until 256) {
            buf.put((luts.red[i] * 255f).roundToInt().coerceIn(0, 255).toByte())
            buf.put((luts.green[i] * 255f).roundToInt().coerceIn(0, 255).toByte())
            buf.put((luts.blue[i] * 255f).roundToInt().coerceIn(0, 255).toByte())
            buf.put((luts.master[i] * 255f).roundToInt().coerceIn(0, 255).toByte())
        }
        buf.position(0)
        GLES20.glTexImage2D(
            GLES20.GL_TEXTURE_2D,
            0,
            GLES20.GL_RGBA,
            256,
            1,
            0,
            GLES20.GL_RGBA,
            GLES20.GL_UNSIGNED_BYTE,
            buf
        )
    }

    override fun configure(inputWidth: Int, inputHeight: Int): Size = Size(inputWidth, inputHeight)

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        val program = glProgram ?: return
        try {
            program.use()
            program.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
            program.setSamplerTexIdUniform("uLutSampler", lutTexId, 1)
            program.bindAttributesAndUniforms()
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        } catch (e: Exception) {
            throw VideoFrameProcessingException(e, presentationTimeUs)
        }
    }

    override fun release() {
        super.release()
        runCatching { glProgram?.delete() }
        if (lutTexId != 0) {
            GLES20.glDeleteTextures(1, intArrayOf(lutTexId), 0)
            lutTexId = 0
        }
    }

    companion object {
        private const val VERTEX_SHADER = """
            attribute vec4 aFramePosition;
            varying vec2 vTexSamplingCoord;
            void main() {
                gl_Position = aFramePosition;
                vTexSamplingCoord = vec2(aFramePosition.x * 0.5 + 0.5, aFramePosition.y * 0.5 + 0.5);
            }
        """

        private const val FRAGMENT_SHADER = """
            precision mediump float;
            uniform sampler2D uTexSampler;
            uniform sampler2D uLutSampler;
            varying vec2 vTexSamplingCoord;

            void main() {
                vec4 src = texture2D(uTexSampler, vTexSamplingCoord);
                // Step 1: Per-channel R/G/B 1D spline LUT
                float rCh = texture2D(uLutSampler, vec2(clamp(src.r, 0.0, 1.0), 0.5)).r;
                float gCh = texture2D(uLutSampler, vec2(clamp(src.g, 0.0, 1.0), 0.5)).g;
                float bCh = texture2D(uLutSampler, vec2(clamp(src.b, 0.0, 1.0), 0.5)).b;
                // Step 2: Master Luma spline LUT stored in alpha channel
                float rOut = texture2D(uLutSampler, vec2(rCh, 0.5)).a;
                float gOut = texture2D(uLutSampler, vec2(gCh, 0.5)).a;
                float bOut = texture2D(uLutSampler, vec2(bCh, 0.5)).a;
                gl_FragColor = vec4(rOut, gOut, bOut, src.a);
            }
        """
    }
}

/**
 * Flattened 2D-Strip representation of a 3D `.cube` LUT (`(N * N) x N` RGBA texture)
 * for budget-friendly OpenGL ES 2.0 sampling without requiring 3D texture extensions.
 */
data class CubeLutSpec(
    val title: String,
    val size: Int,
    val rgbTriplets: FloatArray
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is CubeLutSpec) return false
        return title == other.title && size == other.size && rgbTriplets.contentEquals(other.rgbTriplets)
    }

    override fun hashCode(): Int {
        var result = title.hashCode()
        result = 31 * result + size
        result = 31 * result + rgbTriplets.contentHashCode()
        return result
    }
}

object CubeLut2DStrip {

    fun parseCube(text: String): CubeLutSpec? {
        var title = "Custom LUT"
        var size = 0
        val floats = ArrayList<Float>(17 * 17 * 17 * 3)
        text.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#")) return@forEach
            when {
                line.startsWith("TITLE", ignoreCase = true) -> {
                    title = line.substringAfter("TITLE").trim().trim('"').ifBlank { "Custom LUT" }
                }
                line.startsWith("LUT_3D_SIZE", ignoreCase = true) -> {
                    size = line.substringAfter("LUT_3D_SIZE").trim().toIntOrNull()?.coerceIn(2, 64) ?: 0
                }
                line.startsWith("DOMAIN_", ignoreCase = true) || line.startsWith("LUT_1D_", ignoreCase = true) -> Unit
                else -> {
                    val parts = line.split(Regex("\\s+"))
                    if (parts.size >= 3) {
                        val r = parts[0].toFloatOrNull()
                        val g = parts[1].toFloatOrNull()
                        val b = parts[2].toFloatOrNull()
                        if (r != null && g != null && b != null) {
                            floats.add(r.coerceIn(0f, 1f))
                            floats.add(g.coerceIn(0f, 1f))
                            floats.add(b.coerceIn(0f, 1f))
                        }
                    }
                }
            }
        }
        val expected = size * size * size * 3
        if (size < 2 || floats.size < expected) return null
        return CubeLutSpec(
            title = title,
            size = size,
            rgbTriplets = FloatArray(expected) { floats[it] }
        )
    }

    /**
     * Flattens `R` along intra-tile X, `B` across horizontal tiles `(N * N)` width, and `G` along Y (`N` height).
     */
    fun flattenTo2DStripRgbaBytes(spec: CubeLutSpec): ByteArray {
        val n = spec.size
        val width = n * n
        val height = n
        val bytes = ByteArray(width * height * 4)
        for (bIdx in 0 until n) {
            for (gIdx in 0 until n) {
                for (rIdx in 0 until n) {
                    val srcBase = ((bIdx * n + gIdx) * n + rIdx) * 3
                    val x = bIdx * n + rIdx
                    val dstBase = (gIdx * width + x) * 4
                    bytes[dstBase] = (spec.rgbTriplets[srcBase].coerceIn(0f, 1f) * 255f).roundToInt().toByte()
                    bytes[dstBase + 1] = (spec.rgbTriplets[srcBase + 1].coerceIn(0f, 1f) * 255f).roundToInt().toByte()
                    bytes[dstBase + 2] = (spec.rgbTriplets[srcBase + 2].coerceIn(0f, 1f) * 255f).roundToInt().toByte()
                    bytes[dstBase + 3] = 255.toByte()
                }
            }
        }
        return bytes
    }

    fun build2DStripBitmap(spec: CubeLutSpec): Bitmap {
        val n = spec.size
        val width = n * n
        val height = n
        val bytes = flattenTo2DStripRgbaBytes(spec)
        val pixels = IntArray(width * height)
        for (i in pixels.indices) {
            val idx = i * 4
            val r = bytes[idx].toInt() and 0xFF
            val g = bytes[idx + 1].toInt() and 0xFF
            val b = bytes[idx + 2].toInt() and 0xFF
            val a = bytes[idx + 3].toInt() and 0xFF
            pixels[i] = (a shl 24) or (r shl 16) or (g shl 8) or b
        }
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
    }

    fun sampleTrilinear(spec: CubeLutSpec, r: Float, g: Float, b: Float): Triple<Float, Float, Float> {
        val n = spec.size
        val maxIdx = (n - 1).toFloat()
        val rf = r.coerceIn(0f, 1f) * maxIdx
        val gf = g.coerceIn(0f, 1f) * maxIdx
        val bf = b.coerceIn(0f, 1f) * maxIdx
        val r0 = rf.toInt().coerceIn(0, n - 1)
        val g0 = gf.toInt().coerceIn(0, n - 1)
        val b0 = bf.toInt().coerceIn(0, n - 1)
        val r1 = (r0 + 1).coerceAtMost(n - 1)
        val g1 = (g0 + 1).coerceAtMost(n - 1)
        val b1 = (b0 + 1).coerceAtMost(n - 1)
        val fr = rf - r0
        val fg = gf - g0
        val fb = bf - b0

        fun read(ri: Int, gi: Int, bi: Int, ch: Int): Float {
            return spec.rgbTriplets[((bi * n + gi) * n + ri) * 3 + ch]
        }

        fun lerpChannel(ch: Int): Float {
            val c000 = read(r0, g0, b0, ch)
            val c100 = read(r1, g0, b0, ch)
            val c010 = read(r0, g1, b0, ch)
            val c110 = read(r1, g1, b0, ch)
            val c001 = read(r0, g0, b1, ch)
            val c101 = read(r1, g0, b1, ch)
            val c011 = read(r0, g1, b1, ch)
            val c111 = read(r1, g1, b1, ch)
            val c00 = c000 + (c100 - c000) * fr
            val c10 = c010 + (c110 - c010) * fr
            val c01 = c001 + (c101 - c001) * fr
            val c11 = c011 + (c111 - c011) * fr
            val c0 = c00 + (c10 - c00) * fg
            val c1 = c01 + (c11 - c01) * fg
            return (c0 + (c1 - c0) * fb).coerceIn(0f, 1f)
        }

        return Triple(lerpChannel(0), lerpChannel(1), lerpChannel(2))
    }
}
