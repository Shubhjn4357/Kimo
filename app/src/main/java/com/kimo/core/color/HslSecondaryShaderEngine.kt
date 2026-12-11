package com.kimo.core.color

import android.content.Context
import android.graphics.Bitmap
import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.opengl.GLES20
import android.os.Build
import androidx.annotation.OptIn
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import com.kimo.core.model.CanvasBackgroundMode
import com.kimo.core.model.CanvasBackgroundSpec
import com.kimo.core.model.ColorGradeSpec
import com.kimo.core.model.HslBandAdjustment
import com.kimo.core.model.HslColorBand
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Unified Phase 3 Pro Finishing Shader & Math Engine:
 * - Pure-Kotlin 8-Channel Selective Secondary HSL evaluation (smooth raised-cosine angular
 *   band weighting across Red..Magenta so skin tones and skies never suffer hard seams)
 * - Live Android 13+ AGSL RenderEffect for 60fps preview in StudioInteractiveCanvas
 * - Shared Media3 OpenGL ES 2.0 GlEffects for 8-Channel HSL & Canvas Blur/Solid/Gradient
 *   Backdrop Fill during Media3 Transformer MP4 export
 * - Dominant frame color extractor for 1-tap Canvas Fill matching
 */
object HslSecondaryShaderEngine {

    private val BAND_CENTERS_DEG = floatArrayOf(0f, 30f, 60f, 120f, 180f, 240f, 280f, 325f)
    private val BAND_HALF_WIDTHS_DEG = floatArrayOf(30f, 30f, 45f, 60f, 60f, 45f, 42f, 38f)

    fun hasActiveHslBands(grade: ColorGradeSpec?): Boolean {
        if (grade == null || !grade.enabled || grade.hslBands.isEmpty()) return false
        return grade.hslBands.values.any { !it.isNeutral }
    }

    fun packBandUniforms(hslBands: Map<HslColorBand, HslBandAdjustment>): Triple<FloatArray, FloatArray, FloatArray> {
        val hues = FloatArray(8)
        val sats = FloatArray(8)
        val lums = FloatArray(8)
        HslColorBand.entries.forEachIndexed { idx, band ->
            val adj = hslBands[band] ?: HslBandAdjustment()
            hues[idx] = adj.hueShiftDeg.coerceIn(-60f, 60f)
            sats[idx] = adj.saturationDelta.coerceIn(-1f, 1f)
            lums[idx] = adj.luminanceDelta.coerceIn(-1f, 1f)
        }
        return Triple(hues, sats, lums)
    }

    fun rgbToHsl(r: Float, g: Float, b: Float): Triple<Float, Float, Float> {
        val rc = r.coerceIn(0f, 1f)
        val gc = g.coerceIn(0f, 1f)
        val bc = b.coerceIn(0f, 1f)
        val maxC = max(rc, max(gc, bc))
        val minC = min(rc, min(gc, bc))
        val delta = maxC - minC
        val l = (maxC + minC) * 0.5f
        if (delta < 1e-5f) {
            return Triple(0f, 0f, l)
        }
        val s = delta / (1f - abs(2f * l - 1f)).coerceAtLeast(1e-5f)
        var h = when (maxC) {
            rc -> ((gc - bc) / delta) % 6f
            gc -> ((bc - rc) / delta) + 2f
            else -> ((rc - gc) / delta) + 4f
        } * 60f
        if (h < 0f) h += 360f
        return Triple(h % 360f, s.coerceIn(0f, 1f), l.coerceIn(0f, 1f))
    }

    fun hslToRgb(hDeg: Float, s: Float, l: Float): Triple<Float, Float, Float> {
        val h = ((hDeg % 360f) + 360f) % 360f
        val sc = s.coerceIn(0f, 1f)
        val lc = l.coerceIn(0f, 1f)
        val c = (1f - abs(2f * lc - 1f)) * sc
        val x = c * (1f - abs(((h / 60f) % 2f) - 1f))
        val m = lc - c * 0.5f
        val (r1, g1, b1) = when {
            h < 60f -> Triple(c, x, 0f)
            h < 120f -> Triple(x, c, 0f)
            h < 180f -> Triple(0f, c, x)
            h < 240f -> Triple(0f, x, c)
            h < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        return Triple(
            (r1 + m).coerceIn(0f, 1f),
            (g1 + m).coerceIn(0f, 1f),
            (b1 + m).coerceIn(0f, 1f)
        )
    }

    /**
     * Maps any sampled RGB pixel (0..1) to the closest of the 8 HSL secondary bands.
     * Used by the interactive On-Canvas Color Touch Picker!
     */
    fun nearestBandForRgb(r: Float, g: Float, b: Float): HslColorBand {
        val (hueDeg, sat, _) = rgbToHsl(r, g, b)
        if (sat < 0.04f) return HslColorBand.ORANGE // Warm skin/neutral fallback
        return HslColorBand.entries.minBy { band ->
            angularDistanceDeg(hueDeg, band.centerHueDeg)
        }
    }

    fun angularDistanceDeg(h1: Float, h2: Float): Float {
        val d = abs(((h1 - h2 + 540f) % 360f) - 180f)
        return d.coerceIn(0f, 180f)
    }

    /**
     * Exact CPU 8-Channel HSL secondary transform matching our AGSL and GLSL ES 2.0 shaders.
     */
    fun apply8ChannelHsl(
        r: Float,
        g: Float,
        b: Float,
        hslBands: Map<HslColorBand, HslBandAdjustment>,
        intensity: Float = 1.0f
    ): Triple<Float, Float, Float> {
        if (hslBands.isEmpty() || intensity <= 0.001f) return Triple(r, g, b)
        val (h, s, l) = rgbToHsl(r, g, b)
        if (s < 0.02f) return Triple(r, g, b)
        // Protect neutral grays smoothly
        val chromaGate = ((s - 0.02f) / 0.12f).coerceIn(0f, 1f)
        var dHue = 0f
        var dSat = 0f
        var dLum = 0f

        HslColorBand.entries.forEachIndexed { idx, band ->
            val adj = hslBands[band] ?: return@forEachIndexed
            if (adj.isNeutral) return@forEachIndexed
            val dist = angularDistanceDeg(h, BAND_CENTERS_DEG[idx])
            val halfW = BAND_HALF_WIDTHS_DEG[idx]
            if (dist < halfW) {
                val t = 1f - (dist / halfW)
                val weight = (0.5f - 0.5f * cos(t * PI).toFloat()) * chromaGate
                dHue += adj.hueShiftDeg * weight
                dSat += adj.saturationDelta * weight
                dLum += adj.luminanceDelta * weight
            }
        }
        if (abs(dHue) < 0.05f && abs(dSat) < 0.002f && abs(dLum) < 0.002f) {
            return Triple(r, g, b)
        }
        val nextH = (h + dHue * intensity + 360f) % 360f
        val nextS = (s * (1f + dSat * intensity)).coerceIn(0f, 1f)
        val nextL = (l + dLum * 0.35f * intensity * (1f - abs(2f * l - 1f) * 0.5f)).coerceIn(0f, 1f)
        return hslToRgb(nextH, nextS, nextL)
    }

    /**
     * Extracts a visually pleasing dominant color from a decoded frame bitmap (fast 24x24 grid)
     * for 1-tap Canvas Background Fill matching.
     */
    fun extractDominantColorHex(bitmap: Bitmap?): Long {
        if (bitmap == null || bitmap.width <= 0 || bitmap.height <= 0) return 0xFF141B29L
        val cols = 16
        val rows = 16
        var rSum = 0.0
        var gSum = 0.0
        var bSum = 0.0
        var wSum = 0.0
        for (y in 0 until rows) {
            val py = ((y + 0.5f) / rows * bitmap.height).toInt().coerceIn(0, bitmap.height - 1)
            for (x in 0 until cols) {
                val px = ((x + 0.5f) / cols * bitmap.width).toInt().coerceIn(0, bitmap.width - 1)
                val argb = bitmap.getPixel(px, py)
                val r = ((argb ushr 16) and 0xFF) / 255f
                val g = ((argb ushr 8) and 0xFF) / 255f
                val b = (argb and 0xFF) / 255f
                val (_, sat, luma) = rgbToHsl(r, g, b)
                // Weight mid-luminance, moderately saturated pixels higher for cinematic backdrops
                val weight = (0.35 + sat * 1.4) * (1.0 - abs(luma - 0.45) * 0.9).coerceAtLeast(0.15)
                rSum += r * weight
                gSum += g * weight
                bSum += b * weight
                wSum += weight
            }
        }
        if (wSum <= 0.0) return 0xFF141B29L
        // Slightly deepen luminance (~0.68x) so foreground video pops crisply against the backdrop
        val rr = ((rSum / wSum) * 0.68 * 255.0).toInt().coerceIn(10, 235)
        val gg = ((gSum / wSum) * 0.68 * 255.0).toInt().coerceIn(10, 235)
        val bb = ((bSum / wSum) * 0.68 * 255.0).toInt().coerceIn(10, 235)
        return (0xFFL shl 24) or (rr.toLong() shl 16) or (gg.toLong() shl 8) or bb.toLong()
    }

    /**
     * Builds an Android 13+ AGSL RuntimeShader RenderEffect for 60fps live preview of
     * 8-Channel Selective HSL adjustments inside StudioInteractiveCanvas.
     */
    fun buildLiveHslRenderEffect(grade: ColorGradeSpec?): AndroidRenderEffect? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        if (!hasActiveHslBands(grade)) return null
        val activeGrade = grade ?: return null
        val (hues, sats, lums) = packBandUniforms(activeGrade.hslBands)
        return runCatching {
            val shader = RuntimeShader(AGSL_HSL_8BAND_SHADER)
            shader.setFloatUniform("uIntensity", activeGrade.intensity.coerceIn(0f, 1.5f))
            shader.setFloatUniform("uBandHue", hues)
            shader.setFloatUniform("uBandSat", sats)
            shader.setFloatUniform("uBandLum", lums)
            AndroidRenderEffect.createRuntimeShaderEffect(shader, "uContent")
        }.getOrNull()
    }

    private const val AGSL_HSL_8BAND_SHADER = """
        uniform shader uContent;
        uniform float uIntensity;
        uniform float uBandHue[8];
        uniform float uBandSat[8];
        uniform float uBandLum[8];

        float3 rgb2hsl(float3 c) {
            float maxC = max(c.r, max(c.g, c.b));
            float minC = min(c.r, min(c.g, c.b));
            float d = maxC - minC;
            float l = (maxC + minC) * 0.5;
            if (d < 0.0001) return float3(0.0, 0.0, l);
            float s = d / max(0.0001, 1.0 - abs(2.0 * l - 1.0));
            float h = 0.0;
            if (maxC == c.r) {
                h = mod((c.g - c.b) / d, 6.0);
            } else if (maxC == c.g) {
                h = ((c.b - c.r) / d) + 2.0;
            } else {
                h = ((c.r - c.g) / d) + 4.0;
            }
            h *= 60.0;
            if (h < 0.0) h += 360.0;
            return float3(h, clamp(s, 0.0, 1.0), clamp(l, 0.0, 1.0));
        }

        float3 hsl2rgb(float3 hsl) {
            float h = mod(hsl.x + 360.0, 360.0);
            float s = clamp(hsl.y, 0.0, 1.0);
            float l = clamp(hsl.z, 0.0, 1.0);
            float c = (1.0 - abs(2.0 * l - 1.0)) * s;
            float x = c * (1.0 - abs(mod(h / 60.0, 2.0) - 1.0));
            float m = l - c * 0.5;
            float3 rgb = float3(0.0);
            if (h < 60.0) rgb = float3(c, x, 0.0);
            else if (h < 120.0) rgb = float3(x, c, 0.0);
            else if (h < 180.0) rgb = float3(0.0, c, x);
            else if (h < 240.0) rgb = float3(0.0, x, c);
            else if (h < 300.0) rgb = float3(x, 0.0, c);
            else rgb = float3(c, 0.0, x);
            return clamp(rgb + m, 0.0, 1.0);
        }

        float bandWeight(float h, float center, float halfW) {
            float dist = abs(mod(h - center + 540.0, 360.0) - 180.0);
            float t = clamp(1.0 - dist / halfW, 0.0, 1.0);
            return 0.5 - 0.5 * cos(t * 3.14159265);
        }

        half4 main(float2 fragCoord) {
            half4 src = uContent.eval(fragCoord);
            float a = float(src.a);
            float3 rgb = a > 0.001 ? clamp(float3(src.rgb) / a, 0.0, 1.0) : float3(src.rgb);
            float3 hsl = rgb2hsl(rgb);
            float gate = clamp((hsl.y - 0.02) / 0.12, 0.0, 1.0);

            float w0 = bandWeight(hsl.x, 0.0, 30.0) * gate;
            float w1 = bandWeight(hsl.x, 30.0, 30.0) * gate;
            float w2 = bandWeight(hsl.x, 60.0, 45.0) * gate;
            float w3 = bandWeight(hsl.x, 120.0, 60.0) * gate;
            float w4 = bandWeight(hsl.x, 180.0, 60.0) * gate;
            float w5 = bandWeight(hsl.x, 240.0, 45.0) * gate;
            float w6 = bandWeight(hsl.x, 280.0, 42.0) * gate;
            float w7 = bandWeight(hsl.x, 325.0, 38.0) * gate;

            float dH = w0*uBandHue[0] + w1*uBandHue[1] + w2*uBandHue[2] + w3*uBandHue[3]
                     + w4*uBandHue[4] + w5*uBandHue[5] + w6*uBandHue[6] + w7*uBandHue[7];
            float dS = w0*uBandSat[0] + w1*uBandSat[1] + w2*uBandSat[2] + w3*uBandSat[3]
                     + w4*uBandSat[4] + w5*uBandSat[5] + w6*uBandSat[6] + w7*uBandSat[7];
            float dL = w0*uBandLum[0] + w1*uBandLum[1] + w2*uBandLum[2] + w3*uBandLum[3]
                     + w4*uBandLum[4] + w5*uBandLum[5] + w6*uBandLum[6] + w7*uBandLum[7];

            float nextH = mod(hsl.x + dH * uIntensity + 360.0, 360.0);
            float nextS = clamp(hsl.y * (1.0 + dS * uIntensity), 0.0, 1.0);
            float nextL = clamp(hsl.z + dL * 0.35 * uIntensity * (1.0 - abs(2.0 * hsl.z - 1.0) * 0.5), 0.0, 1.0);
            float3 outRgb = hsl2rgb(float3(nextH, nextS, nextL));
            return half4(half3(outRgb * a), half(a));
        }
    """
}

/**
 * Media3 OpenGL ES 2.0 GlEffect applying 8-Channel Selective Secondary HSL adjustments
 * identically during Transformer MP4 export and CompositionPlayer preview.
 */
@OptIn(UnstableApi::class)
class HslSecondaryGlEffect(
    private val colorGrade: ColorGradeSpec
) : GlEffect {

    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram {
        return HslSecondaryGlShaderProgram(colorGrade, useHdr)
    }

    override fun isNoOp(inputWidth: Int, inputHeight: Int): Boolean {
        return !HslSecondaryShaderEngine.hasActiveHslBands(colorGrade)
    }
}

@OptIn(UnstableApi::class)
private class HslSecondaryGlShaderProgram(
    private val colorGrade: ColorGradeSpec,
    useHdr: Boolean
) : BaseGlShaderProgram(useHdr, 1) {

    private val glProgram: GlProgram = try {
        GlProgram(VERTEX_SHADER_ES2, FRAGMENT_SHADER_HSL_ES2).apply {
            setBufferAttribute(
                "aFramePosition",
                GlUtil.getNormalizedCoordinateBounds(),
                GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE
            )
            setFloatsUniform("uTransformationMatrix", GlUtil.create4x4IdentityMatrix())
            setFloatsUniform("uTexTransformationMatrix", GlUtil.create4x4IdentityMatrix())
        }
    } catch (e: Exception) {
        throw VideoFrameProcessingException(e)
    }

    private val packed = HslSecondaryShaderEngine.packBandUniforms(colorGrade.hslBands)

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        return Size(inputWidth.coerceAtLeast(1), inputHeight.coerceAtLeast(1))
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        try {
            glProgram.use()
            glProgram.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
            glProgram.setFloatUniform("uIntensity", colorGrade.intensity.coerceIn(0f, 1.5f))
            glProgram.setFloatsUniform("uBandHue", packed.first)
            glProgram.setFloatsUniform("uBandSat", packed.second)
            glProgram.setFloatsUniform("uBandLum", packed.third)
            glProgram.bindAttributesAndUniforms()
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            GlUtil.checkGlError()
        } catch (e: Exception) {
            throw VideoFrameProcessingException(e)
        }
    }

    override fun release() {
        super.release()
        runCatching { glProgram.delete() }
    }
}

/**
 * Media3 OpenGL ES 2.0 GlEffect rendering Canvas Background Fill (3-level Blurred Video Frame,
 * Solid Color, or Angled Dual-Stop Gradient) behind letterboxed/pillarboxed aspect-ratio frames
 * so mixed-orientation clips export cleanly without black bars!
 */
@OptIn(UnstableApi::class)
class CanvasBackgroundFillGlEffect(
    private val background: CanvasBackgroundSpec,
    private val targetWidth: Int,
    private val targetHeight: Int
) : GlEffect {

    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram {
        return CanvasBackgroundFillGlShaderProgram(background, targetWidth, targetHeight, useHdr)
    }

    override fun isNoOp(inputWidth: Int, inputHeight: Int): Boolean {
        if (background.mode == CanvasBackgroundMode.BLACK) return true
        if (targetWidth <= 0 || targetHeight <= 0) return true
        val inAspect = inputWidth.toFloat() / inputHeight.coerceAtLeast(1).toFloat()
        val outAspect = targetWidth.toFloat() / targetHeight.coerceAtLeast(1).toFloat()
        return abs(inAspect - outAspect) < 0.015f
    }
}

@OptIn(UnstableApi::class)
private class CanvasBackgroundFillGlShaderProgram(
    private val background: CanvasBackgroundSpec,
    private val targetWidth: Int,
    private val targetHeight: Int,
    useHdr: Boolean
) : BaseGlShaderProgram(useHdr, 1) {

    private val glProgram: GlProgram = try {
        GlProgram(VERTEX_SHADER_ES2, FRAGMENT_SHADER_CANVAS_FILL_ES2).apply {
            setBufferAttribute(
                "aFramePosition",
                GlUtil.getNormalizedCoordinateBounds(),
                GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE
            )
            setFloatsUniform("uTransformationMatrix", GlUtil.create4x4IdentityMatrix())
            setFloatsUniform("uTexTransformationMatrix", GlUtil.create4x4IdentityMatrix())
        }
    } catch (e: Exception) {
        throw VideoFrameProcessingException(e)
    }

    private var inWidth = 1080
    private var inHeight = 1920

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        inWidth = inputWidth.coerceAtLeast(1)
        inHeight = inputHeight.coerceAtLeast(1)
        return Size(targetWidth.coerceAtLeast(16), targetHeight.coerceAtLeast(16))
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        try {
            glProgram.use()
            glProgram.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
            val inAspect = inWidth.toFloat() / inHeight.toFloat()
            val outAspect = targetWidth.toFloat() / targetHeight.toFloat()
            // Compute foreground fit scale in normalized output UV space
            val fgScaleX: Float
            val fgScaleY: Float
            if (inAspect > outAspect) {
                fgScaleX = 1.0f
                fgScaleY = (outAspect / inAspect).coerceIn(0.1f, 1.0f)
            } else {
                fgScaleX = (inAspect / outAspect).coerceIn(0.1f, 1.0f)
                fgScaleY = 1.0f
            }
            glProgram.setFloatsUniform("uFgScale", floatArrayOf(fgScaleX, fgScaleY))
            val modeCode = when (background.mode) {
                CanvasBackgroundMode.BLACK -> 0f
                CanvasBackgroundMode.SOLID -> 1f
                CanvasBackgroundMode.GRADIENT -> 2f
                CanvasBackgroundMode.BLUR_LIGHT,
                CanvasBackgroundMode.BLUR_MEDIUM,
                CanvasBackgroundMode.BLUR_STRONG -> 3f
            }
            val blurStep = when (background.mode) {
                CanvasBackgroundMode.BLUR_LIGHT -> 0.014f
                CanvasBackgroundMode.BLUR_MEDIUM -> 0.028f
                CanvasBackgroundMode.BLUR_STRONG -> 0.048f
                else -> 0.02f
            }
            glProgram.setFloatUniform("uBgMode", modeCode)
            glProgram.setFloatUniform("uBlurStep", blurStep)
            glProgram.setFloatsUniform("uPrimaryColor", argbToRgbFloat3(background.primaryColorHex))
            glProgram.setFloatsUniform("uSecondaryColor", argbToRgbFloat3(background.secondaryColorHex))
            val rad = (background.gradientAngleDeg * PI / 180.0)
            glProgram.setFloatsUniform("uGradDir", floatArrayOf(cos(rad).toFloat(), sin(rad).toFloat()))
            glProgram.bindAttributesAndUniforms()
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            GlUtil.checkGlError()
        } catch (e: Exception) {
            throw VideoFrameProcessingException(e)
        }
    }

    override fun release() {
        super.release()
        runCatching { glProgram.delete() }
    }

    private fun argbToRgbFloat3(hex: Long): FloatArray = floatArrayOf(
        (((hex ushr 16) and 0xFF) / 255f).coerceIn(0f, 1f),
        (((hex ushr 8) and 0xFF) / 255f).coerceIn(0f, 1f),
        ((hex and 0xFF) / 255f).coerceIn(0f, 1f)
    )
}

private const val VERTEX_SHADER_ES2 = """
    attribute vec4 aFramePosition;
    uniform mat4 uTransformationMatrix;
    uniform mat4 uTexTransformationMatrix;
    varying vec2 vTexSamplingCoord;
    void main() {
        gl_Position = uTransformationMatrix * aFramePosition;
        vec4 texCoord = vec4(aFramePosition.x * 0.5 + 0.5, aFramePosition.y * 0.5 + 0.5, 0.0, 1.0);
        vTexSamplingCoord = (uTexTransformationMatrix * texCoord).xy;
    }
"""

private const val FRAGMENT_SHADER_HSL_ES2 = """
    precision mediump float;
    uniform sampler2D uTexSampler;
    uniform float uIntensity;
    uniform float uBandHue[8];
    uniform float uBandSat[8];
    uniform float uBandLum[8];
    varying vec2 vTexSamplingCoord;

    vec3 rgb2hsl(vec3 c) {
        float maxC = max(c.r, max(c.g, c.b));
        float minC = min(c.r, min(c.g, c.b));
        float d = maxC - minC;
        float l = (maxC + minC) * 0.5;
        if (d < 0.0001) return vec3(0.0, 0.0, l);
        float s = d / max(0.0001, 1.0 - abs(2.0 * l - 1.0));
        float h = 0.0;
        if (maxC == c.r) {
            h = mod((c.g - c.b) / d, 6.0);
        } else if (maxC == c.g) {
            h = ((c.b - c.r) / d) + 2.0;
        } else {
            h = ((c.r - c.g) / d) + 4.0;
        }
        h *= 60.0;
        if (h < 0.0) h += 360.0;
        return vec3(h, clamp(s, 0.0, 1.0), clamp(l, 0.0, 1.0));
    }

    vec3 hsl2rgb(vec3 hsl) {
        float h = mod(hsl.x + 360.0, 360.0);
        float s = clamp(hsl.y, 0.0, 1.0);
        float l = clamp(hsl.z, 0.0, 1.0);
        float c = (1.0 - abs(2.0 * l - 1.0)) * s;
        float x = c * (1.0 - abs(mod(h / 60.0, 2.0) - 1.0));
        float m = l - c * 0.5;
        vec3 rgb = vec3(0.0);
        if (h < 60.0) rgb = vec3(c, x, 0.0);
        else if (h < 120.0) rgb = vec3(x, c, 0.0);
        else if (h < 180.0) rgb = vec3(0.0, c, x);
        else if (h < 240.0) rgb = vec3(0.0, x, c);
        else if (h < 300.0) rgb = vec3(x, 0.0, c);
        else rgb = vec3(c, 0.0, x);
        return clamp(rgb + m, 0.0, 1.0);
    }

    float bandWeight(float h, float center, float halfW) {
        float dist = abs(mod(h - center + 540.0, 360.0) - 180.0);
        float t = clamp(1.0 - dist / halfW, 0.0, 1.0);
        return 0.5 - 0.5 * cos(t * 3.14159265);
    }

    void main() {
        vec4 src = texture2D(uTexSampler, vTexSamplingCoord);
        vec3 hsl = rgb2hsl(src.rgb);
        float gate = clamp((hsl.y - 0.02) / 0.12, 0.0, 1.0);

        float w0 = bandWeight(hsl.x, 0.0, 30.0) * gate;
        float w1 = bandWeight(hsl.x, 30.0, 30.0) * gate;
        float w2 = bandWeight(hsl.x, 60.0, 45.0) * gate;
        float w3 = bandWeight(hsl.x, 120.0, 60.0) * gate;
        float w4 = bandWeight(hsl.x, 180.0, 60.0) * gate;
        float w5 = bandWeight(hsl.x, 240.0, 45.0) * gate;
        float w6 = bandWeight(hsl.x, 280.0, 42.0) * gate;
        float w7 = bandWeight(hsl.x, 325.0, 38.0) * gate;

        float dH = w0*uBandHue[0] + w1*uBandHue[1] + w2*uBandHue[2] + w3*uBandHue[3]
                 + w4*uBandHue[4] + w5*uBandHue[5] + w6*uBandHue[6] + w7*uBandHue[7];
        float dS = w0*uBandSat[0] + w1*uBandSat[1] + w2*uBandSat[2] + w3*uBandSat[3]
                 + w4*uBandSat[4] + w5*uBandSat[5] + w6*uBandSat[6] + w7*uBandSat[7];
        float dL = w0*uBandLum[0] + w1*uBandLum[1] + w2*uBandLum[2] + w3*uBandLum[3]
                 + w4*uBandLum[4] + w5*uBandLum[5] + w6*uBandLum[6] + w7*uBandLum[7];

        float nextH = mod(hsl.x + dH * uIntensity + 360.0, 360.0);
        float nextS = clamp(hsl.y * (1.0 + dS * uIntensity), 0.0, 1.0);
        float nextL = clamp(hsl.z + dL * 0.35 * uIntensity * (1.0 - abs(2.0 * hsl.z - 1.0) * 0.5), 0.0, 1.0);
        gl_FragColor = vec4(hsl2rgb(vec3(nextH, nextS, nextL)), src.a);
    }
"""

private const val FRAGMENT_SHADER_CANVAS_FILL_ES2 = """
    precision mediump float;
    uniform sampler2D uTexSampler;
    uniform vec2 uFgScale;
    uniform float uBgMode;
    uniform float uBlurStep;
    uniform vec3 uPrimaryColor;
    uniform vec3 uSecondaryColor;
    uniform vec2 uGradDir;
    varying vec2 vTexSamplingCoord;

    void main() {
        vec2 fgUv = (vTexSamplingCoord - vec2(0.5)) / max(uFgScale, vec2(0.05)) + vec2(0.5);
        if (fgUv.x >= 0.0 && fgUv.x <= 1.0 && fgUv.y >= 0.0 && fgUv.y <= 1.0) {
            gl_FragColor = texture2D(uTexSampler, fgUv);
            return;
        }
        if (uBgMode < 0.5) {
            gl_FragColor = vec4(0.0, 0.0, 0.0, 1.0);
        } else if (uBgMode < 1.5) {
            gl_FragColor = vec4(uPrimaryColor, 1.0);
        } else if (uBgMode < 2.5) {
            vec2 centered = vTexSamplingCoord - vec2(0.5);
            float t = clamp(dot(centered, uGradDir) + 0.5, 0.0, 1.0);
            gl_FragColor = vec4(mix(uPrimaryColor, uSecondaryColor, t), 1.0);
        } else {
            // 9-tap soft zoomed video backdrop blur
            vec2 bgUv = clamp((vTexSamplingCoord - vec2(0.5)) * 0.72 + vec2(0.5), 0.01, 0.99);
            float s = uBlurStep;
            vec3 acc = texture2D(uTexSampler, bgUv).rgb * 0.24;
            acc += texture2D(uTexSampler, clamp(bgUv + vec2( s, 0.0), 0.01, 0.99)).rgb * 0.11;
            acc += texture2D(uTexSampler, clamp(bgUv + vec2(-s, 0.0), 0.01, 0.99)).rgb * 0.11;
            acc += texture2D(uTexSampler, clamp(bgUv + vec2(0.0,  s), 0.01, 0.99)).rgb * 0.11;
            acc += texture2D(uTexSampler, clamp(bgUv + vec2(0.0, -s), 0.01, 0.99)).rgb * 0.11;
            acc += texture2D(uTexSampler, clamp(bgUv + vec2( s,  s), 0.01, 0.99)).rgb * 0.08;
            acc += texture2D(uTexSampler, clamp(bgUv + vec2(-s,  s), 0.01, 0.99)).rgb * 0.08;
            acc += texture2D(uTexSampler, clamp(bgUv + vec2( s, -s), 0.01, 0.99)).rgb * 0.08;
            acc += texture2D(uTexSampler, clamp(bgUv + vec2(-s, -s), 0.01, 0.99)).rgb * 0.08;
            gl_FragColor = vec4(acc * 0.76, 1.0);
        }
    }
"""
