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
import kotlin.math.max

/**
 * Unified GPU Shader Engine for Lens Distortion Correction & LED Rolling-Band Deflicker.
 * - Pure-Kotlin radial UV math helper for deterministic unit tests
 * - Live Android 13+ AGSL RenderEffect chained in StudioInteractiveCanvas preview
 * - Media3 OpenGL ES 2.0 GlEffect chained in StudioEffectBuilder for Transformer MP4 export
 */
object LensAndDeflickerShaderEngine {

    private const val ACTIVE_EPSILON = 0.01f

    fun hasActiveOpticalCleanup(grade: ColorGradeSpec?): Boolean {
        if (grade == null || !grade.enabled) return false
        return abs(grade.lensDistortion) > ACTIVE_EPSILON || grade.deflickerStrength > ACTIVE_EPSILON
    }

    /**
     * Pure CPU mirror of the radial barrel/pincushion UV undistortion in both shaders.
     * Negative distortion flattens wide-angle barrel warp and slightly zooms to avoid dark corners.
     */
    fun computeUndistortedUv(u: Float, v: Float, distortion: Float): Pair<Float, Float> {
        val k = distortion.coerceIn(-1f, 1f) * 0.35f
        val zoomComp = 1f - max(0f, -k) * 0.32f
        val cx = (u - 0.5f) * zoomComp
        val cy = (v - 0.5f) * zoomComp
        val r2 = cx * cx + cy * cy
        val factor = 1f + k * r2
        val outU = (cx * factor + 0.5f).coerceIn(0f, 1f)
        val outV = (cy * factor + 0.5f).coerceIn(0f, 1f)
        return outU to outV
    }

    fun buildLiveLensAndDeflickerRenderEffect(
        grade: ColorGradeSpec?,
        surfaceWidthPx: Float,
        surfaceHeightPx: Float
    ): AndroidRenderEffect? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        if (!hasActiveOpticalCleanup(grade)) return null
        val active = grade ?: return null
        val safeW = surfaceWidthPx.coerceAtLeast(1f)
        val safeH = surfaceHeightPx.coerceAtLeast(1f)
        return runCatching {
            val shader = RuntimeShader(AGSL_LENS_DEFLICKER_SHADER)
            shader.setFloatUniform("uResolution", safeW, safeH)
            shader.setFloatUniform("uLensDistortion", active.lensDistortion.coerceIn(-1f, 1f))
            shader.setFloatUniform("uDeflicker", active.deflickerStrength.coerceIn(0f, 1f))
            AndroidRenderEffect.createRuntimeShaderEffect(shader, "uContent")
        }.getOrNull()
    }

    private const val AGSL_LENS_DEFLICKER_SHADER = """
        uniform shader uContent;
        uniform float2 uResolution;
        uniform float uLensDistortion;
        uniform float uDeflicker;

        float2 undistortUv(float2 uv, float distortion) {
            float k = clamp(distortion, -1.0, 1.0) * 0.35;
            float zoomComp = 1.0 - max(0.0, -k) * 0.32;
            float2 c = (uv - float2(0.5)) * zoomComp;
            float r2 = dot(c, c);
            return clamp(c * (1.0 + k * r2) + float2(0.5), float2(0.0), float2(1.0));
        }

        float luma(float3 rgb) {
            return dot(rgb, float3(0.2126, 0.7152, 0.0722));
        }

        half4 main(float2 fragCoord) {
            float2 res = max(uResolution, float2(1.0));
            float2 uv = fragCoord / res;
            float2 mappedUv = abs(uLensDistortion) > 0.01 ? undistortUv(uv, uLensDistortion) : uv;
            float2 basePos = mappedUv * res;
            half4 src = uContent.eval(basePos);
            float a = float(src.a);
            float3 rgb = a > 0.001 ? float3(src.rgb) / a : float3(src.rgb);

            if (uDeflicker > 0.01) {
                float stepY = max(2.0, res.y * 0.014);
                float3 n1 = float3(uContent.eval(float2(basePos.x, clamp(basePos.y - stepY, 0.0, res.y - 1.0))).rgb);
                float3 n2 = float3(uContent.eval(float2(basePos.x, clamp(basePos.y + stepY, 0.0, res.y - 1.0))).rgb);
                float3 n3 = float3(uContent.eval(float2(basePos.x, clamp(basePos.y - stepY * 2.0, 0.0, res.y - 1.0))).rgb);
                float3 n4 = float3(uContent.eval(float2(basePos.x, clamp(basePos.y + stepY * 2.0, 0.0, res.y - 1.0))).rgb);
                float lCenter = luma(rgb);
                float lAvg = (luma(n1) + luma(n2) + luma(n3) + luma(n4)) * 0.25;
                float diff = abs(lCenter - lAvg);
                // Edge-aware gate: only smooth subtle rolling-band luma ripples, protect crisp edges
                float gate = clamp(1.0 - diff / 0.14, 0.0, 1.0);
                float targetL = mix(lCenter, lAvg, uDeflicker * 0.72 * gate);
                float gain = lCenter > 0.001 ? clamp(targetL / lCenter, 0.75, 1.28) : 1.0;
                rgb = clamp(rgb * gain, 0.0, 1.0);
            }

            return half4(half3(rgb * a), half(a));
        }
    """
}

/**
 * Media3 OpenGL ES 2.0 GlEffect applying radial lens distortion cleanup and edge-aware
 * rolling-band deflicker identically during Transformer MP4 export and CompositionPlayer preview.
 */
@OptIn(UnstableApi::class)
class LensAndDeflickerGlEffect(
    private val colorGrade: ColorGradeSpec
) : GlEffect {

    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram {
        return LensAndDeflickerGlShaderProgram(colorGrade, useHdr)
    }

    override fun isNoOp(inputWidth: Int, inputHeight: Int): Boolean {
        return !LensAndDeflickerShaderEngine.hasActiveOpticalCleanup(colorGrade)
    }
}

@OptIn(UnstableApi::class)
private class LensAndDeflickerGlShaderProgram(
    private val colorGrade: ColorGradeSpec,
    useHdr: Boolean
) : BaseGlShaderProgram(useHdr, 1) {

    private val glProgram: GlProgram = try {
        GlProgram(VERTEX_SHADER_OPTICAL_ES2, FRAGMENT_SHADER_OPTICAL_ES2).apply {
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

    private var frameHeightPx = 1080f

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        frameHeightPx = inputHeight.coerceAtLeast(1).toFloat()
        return Size(inputWidth.coerceAtLeast(1), inputHeight.coerceAtLeast(1))
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        try {
            glProgram.use()
            glProgram.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
            glProgram.setFloatUniform("uLensDistortion", colorGrade.lensDistortion.coerceIn(-1f, 1f))
            glProgram.setFloatUniform("uDeflicker", colorGrade.deflickerStrength.coerceIn(0f, 1f))
            glProgram.setFloatUniform("uBandStepY", (0.014f).coerceAtLeast(2f / frameHeightPx))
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

private const val VERTEX_SHADER_OPTICAL_ES2 = """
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

private const val FRAGMENT_SHADER_OPTICAL_ES2 = """
    precision mediump float;
    uniform sampler2D uTexSampler;
    uniform float uLensDistortion;
    uniform float uDeflicker;
    uniform float uBandStepY;
    varying vec2 vTexSamplingCoord;

    vec2 undistortUv(vec2 uv, float distortion) {
        float k = clamp(distortion, -1.0, 1.0) * 0.35;
        float zoomComp = 1.0 - max(0.0, -k) * 0.32;
        vec2 c = (uv - vec2(0.5)) * zoomComp;
        float r2 = dot(c, c);
        return clamp(c * (1.0 + k * r2) + vec2(0.5), vec2(0.0), vec2(1.0));
    }

    float luma(vec3 rgb) {
        return dot(rgb, vec3(0.2126, 0.7152, 0.0722));
    }

    void main() {
        vec2 mappedUv = abs(uLensDistortion) > 0.01
            ? undistortUv(vTexSamplingCoord, uLensDistortion)
            : vTexSamplingCoord;
        vec4 src = texture2D(uTexSampler, mappedUv);
        vec3 rgb = src.rgb;

        if (uDeflicker > 0.01) {
            vec3 n1 = texture2D(uTexSampler, vec2(mappedUv.x, clamp(mappedUv.y - uBandStepY, 0.0, 1.0))).rgb;
            vec3 n2 = texture2D(uTexSampler, vec2(mappedUv.x, clamp(mappedUv.y + uBandStepY, 0.0, 1.0))).rgb;
            vec3 n3 = texture2D(uTexSampler, vec2(mappedUv.x, clamp(mappedUv.y - uBandStepY * 2.0, 0.0, 1.0))).rgb;
            vec3 n4 = texture2D(uTexSampler, vec2(mappedUv.x, clamp(mappedUv.y + uBandStepY * 2.0, 0.0, 1.0))).rgb;
            float lCenter = luma(rgb);
            float lAvg = (luma(n1) + luma(n2) + luma(n3) + luma(n4)) * 0.25;
            float diff = abs(lCenter - lAvg);
            float gate = clamp(1.0 - diff / 0.14, 0.0, 1.0);
            float targetL = mix(lCenter, lAvg, uDeflicker * 0.72 * gate);
            float gain = lCenter > 0.001 ? clamp(targetL / lCenter, 0.75, 1.28) : 1.0;
            rgb = clamp(rgb * gain, 0.0, 1.0);
        }

        gl_FragColor = vec4(rgb, src.a);
    }
"""
