package com.kimo.core.color

import android.content.Context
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
import com.kimo.core.model.ColorGradeSpec
import kotlin.math.abs

/**
 * Unified GPU Shader Engine for analog Film Grain & warm crimson-amber Highlight Halation bloom.
 * - Pure-Kotlin helpers for deterministic unit tests
 * - Live Android 13+ AGSL RenderEffect chained in StudioInteractiveCanvas preview
 * - Media3 OpenGL ES 2.0 GlEffect chained in StudioEffectBuilder for Transformer MP4 export
 */
object FilmFinishShaderEngine {

    private const val ACTIVE_EPSILON = 0.01f

    fun hasActiveFilmFinish(grade: ColorGradeSpec?): Boolean {
        if (grade == null || !grade.enabled) return false
        return grade.filmGrain > ACTIVE_EPSILON || grade.halation > ACTIVE_EPSILON
    }

    /**
     * Pure CPU mirror of the film grain midtone weighting: peaks in midtones and tapers off
     * in pure black shadows and clipped whites so footage keeps clean dynamic range.
     */
    fun computeGrainWeight(luma: Float): Float {
        val l = luma.coerceIn(0f, 1f)
        return (1f - abs(l - 0.48f) * 1.45f).coerceIn(0.18f, 1f)
    }

    /**
     * Pure CPU mirror of the warm highlight halation threshold mask (smooth ramp above ~0.68 luma).
     */
    fun computeHalationMask(luma: Float): Float {
        val l = luma.coerceIn(0f, 1f)
        val t = ((l - 0.68f) / 0.28f).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    fun buildLiveFilmFinishRenderEffect(
        grade: ColorGradeSpec?,
        surfaceWidthPx: Float,
        surfaceHeightPx: Float,
        timeSeedSeconds: Float = 0f
    ): AndroidRenderEffect? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        if (!hasActiveFilmFinish(grade)) return null
        val active = grade ?: return null
        return runCatching {
            val shader = RuntimeShader(AGSL_FILM_FINISH_SHADER)
            shader.setFloatUniform("uResolution", surfaceWidthPx.coerceAtLeast(1f), surfaceHeightPx.coerceAtLeast(1f))
            shader.setFloatUniform("uGrain", active.filmGrain.coerceIn(0f, 1f))
            shader.setFloatUniform("uHalation", active.halation.coerceIn(0f, 1f))
            shader.setFloatUniform("uSeed", timeSeedSeconds)
            AndroidRenderEffect.createRuntimeShaderEffect(shader, "uContent")
        }.getOrNull()
    }

    private const val AGSL_FILM_FINISH_SHADER = """
        uniform shader uContent;
        uniform float2 uResolution;
        uniform float uGrain;
        uniform float uHalation;
        uniform float uSeed;

        float luma(float3 rgb) {
            return dot(rgb, float3(0.2126, 0.7152, 0.0722));
        }

        float hash12(float2 p) {
            float3 p3 = fract(float3(p.xyx) * 0.1031);
            p3 += dot(p3, p3.yzx + 33.33);
            return fract((p3.x + p3.y) * p3.z);
        }

        half4 main(float2 fragCoord) {
            float2 res = max(uResolution, float2(1.0));
            half4 src = uContent.eval(fragCoord);
            float a = float(src.a);
            float3 rgb = a > 0.001 ? clamp(float3(src.rgb) / a, 0.0, 1.0) : float3(src.rgb);

            if (uHalation > 0.01) {
                float r1 = max(2.5, min(res.x, res.y) * 0.008);
                float r2 = r1 * 2.1;
                float3 s0 = float3(uContent.eval(clamp(fragCoord + float2( r1, 0.0), float2(0.0), res - 1.0)).rgb);
                float3 s1 = float3(uContent.eval(clamp(fragCoord + float2(-r1, 0.0), float2(0.0), res - 1.0)).rgb);
                float3 s2 = float3(uContent.eval(clamp(fragCoord + float2(0.0,  r1), float2(0.0), res - 1.0)).rgb);
                float3 s3 = float3(uContent.eval(clamp(fragCoord + float2(0.0, -r1), float2(0.0), res - 1.0)).rgb);
                float3 s4 = float3(uContent.eval(clamp(fragCoord + float2( r2,  r2), float2(0.0), res - 1.0)).rgb);
                float3 s5 = float3(uContent.eval(clamp(fragCoord + float2(-r2,  r2), float2(0.0), res - 1.0)).rgb);
                float3 s6 = float3(uContent.eval(clamp(fragCoord + float2( r2, -r2), float2(0.0), res - 1.0)).rgb);
                float3 s7 = float3(uContent.eval(clamp(fragCoord + float2(-r2, -r2), float2(0.0), res - 1.0)).rgb);
                float3 blurRgb = (s0 + s1 + s2 + s3 + s4 + s5 + s6 + s7) * 0.125;
                float bl = luma(blurRgb);
                float t = clamp((bl - 0.68) / 0.28, 0.0, 1.0);
                float glowMask = t * t * (3.0 - 2.0 * t);
                // Warm red-amber cinema halation bleed around bright edges
                float3 halationTint = float3(1.0, 0.34, 0.14);
                rgb = clamp(rgb + halationTint * glowMask * uHalation * 0.42, 0.0, 1.0);
            }

            if (uGrain > 0.01) {
                float lum = luma(rgb);
                float weight = clamp(1.0 - abs(lum - 0.48) * 1.45, 0.18, 1.0);
                float n = hash12(floor(fragCoord * 0.65) + float2(uSeed * 17.3, uSeed * 9.7)) - 0.5;
                rgb = clamp(rgb + float3(n * uGrain * 0.16 * weight), 0.0, 1.0);
            }

            return half4(half3(rgb * a), half(a));
        }
    """
}

/**
 * Media3 OpenGL ES 2.0 GlEffect applying analog Film Grain & warm Highlight Halation
 * identically during Transformer MP4 export and CompositionPlayer preview.
 */
@OptIn(UnstableApi::class)
class FilmFinishGlEffect(
    private val colorGrade: ColorGradeSpec
) : GlEffect {

    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram {
        return FilmFinishGlShaderProgram(colorGrade, useHdr)
    }

    override fun isNoOp(inputWidth: Int, inputHeight: Int): Boolean {
        return !FilmFinishShaderEngine.hasActiveFilmFinish(colorGrade)
    }
}

@OptIn(UnstableApi::class)
private class FilmFinishGlShaderProgram(
    private val colorGrade: ColorGradeSpec,
    useHdr: Boolean
) : BaseGlShaderProgram(useHdr, 1) {

    private val glProgram: GlProgram = try {
        GlProgram(VERTEX_SHADER_FILM_ES2, FRAGMENT_SHADER_FILM_ES2).apply {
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

    private var texelStepX = 1f / 1080f
    private var texelStepY = 1f / 1920f

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        val w = inputWidth.coerceAtLeast(1)
        val h = inputHeight.coerceAtLeast(1)
        val radiusPx = (minOf(w, h) * 0.008f).coerceAtLeast(2.5f)
        texelStepX = radiusPx / w.toFloat()
        texelStepY = radiusPx / h.toFloat()
        return Size(w, h)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        try {
            glProgram.use()
            glProgram.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
            glProgram.setFloatUniform("uGrain", colorGrade.filmGrain.coerceIn(0f, 1f))
            glProgram.setFloatUniform("uHalation", colorGrade.halation.coerceIn(0f, 1f))
            glProgram.setFloatsUniform("uStep", floatArrayOf(texelStepX, texelStepY))
            glProgram.setFloatUniform("uSeed", ((presentationTimeUs / 41_666L) % 997L).toFloat())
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

private const val VERTEX_SHADER_FILM_ES2 = """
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

private const val FRAGMENT_SHADER_FILM_ES2 = """
    precision mediump float;
    uniform sampler2D uTexSampler;
    uniform float uGrain;
    uniform float uHalation;
    uniform vec2 uStep;
    uniform float uSeed;
    varying vec2 vTexSamplingCoord;

    float luma(vec3 rgb) {
        return dot(rgb, vec3(0.2126, 0.7152, 0.0722));
    }

    float hash12(vec2 p) {
        vec3 p3 = fract(vec3(p.xyx) * 0.1031);
        p3 += dot(p3, p3.yzx + 33.33);
        return fract((p3.x + p3.y) * p3.z);
    }

    void main() {
        vec4 src = texture2D(uTexSampler, vTexSamplingCoord);
        vec3 rgb = src.rgb;

        if (uHalation > 0.01) {
            vec2 s = uStep;
            vec2 s2 = uStep * 2.1;
            vec3 acc = vec3(0.0);
            acc += texture2D(uTexSampler, clamp(vTexSamplingCoord + vec2( s.x, 0.0), 0.0, 1.0)).rgb;
            acc += texture2D(uTexSampler, clamp(vTexSamplingCoord + vec2(-s.x, 0.0), 0.0, 1.0)).rgb;
            acc += texture2D(uTexSampler, clamp(vTexSamplingCoord + vec2(0.0,  s.y), 0.0, 1.0)).rgb;
            acc += texture2D(uTexSampler, clamp(vTexSamplingCoord + vec2(0.0, -s.y), 0.0, 1.0)).rgb;
            acc += texture2D(uTexSampler, clamp(vTexSamplingCoord + vec2( s2.x,  s2.y), 0.0, 1.0)).rgb;
            acc += texture2D(uTexSampler, clamp(vTexSamplingCoord + vec2(-s2.x,  s2.y), 0.0, 1.0)).rgb;
            acc += texture2D(uTexSampler, clamp(vTexSamplingCoord + vec2( s2.x, -s2.y), 0.0, 1.0)).rgb;
            acc += texture2D(uTexSampler, clamp(vTexSamplingCoord + vec2(-s2.x, -s2.y), 0.0, 1.0)).rgb;
            float bl = luma(acc * 0.125);
            float t = clamp((bl - 0.68) / 0.28, 0.0, 1.0);
            float glowMask = t * t * (3.0 - 2.0 * t);
            rgb = clamp(rgb + vec3(1.0, 0.34, 0.14) * glowMask * uHalation * 0.42, 0.0, 1.0);
        }

        if (uGrain > 0.01) {
            float lum = luma(rgb);
            float weight = clamp(1.0 - abs(lum - 0.48) * 1.45, 0.18, 1.0);
            float n = hash12(floor(vTexSamplingCoord * 480.0) + vec2(uSeed * 17.3, uSeed * 9.7)) - 0.5;
            rgb = clamp(rgb + vec3(n * uGrain * 0.16 * weight), 0.0, 1.0);
        }

        gl_FragColor = vec4(rgb, src.a);
    }
"""
