package com.kimo.core.rendering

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
import com.kimo.core.model.EditorClip
import com.kimo.core.model.PrivacyBlurRegion
import com.kimo.core.model.PrivacyBlurShape
import com.kimo.core.model.PrivacyBlurStyle
import com.kimo.core.motion.MotionCurveEvaluator
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Unified Phase 4 Tracked Privacy Blur & Mosaic Engine:
 * - Pure-Kotlin Rect / Ellipse feathered SDF coverage evaluation (unit-testable)
 * - Android 13+ (API 33+) AGSL RuntimeShader RenderEffect for 60fps live canvas preview
 * - Media3 OpenGL ES 2.0 BaseGlShaderProgram for 1:1 MP4 export parity with keyframe interpolation
 */
object PrivacyBlurShaderEngine {

    const val MAX_SHADER_REGIONS = 6

    /**
     * Evaluates normalized feather coverage [0..1] for a [PrivacyBlurRegion] at top-left UI
     * UV coordinates `(u, v)` in [0..1].
     */
    fun evaluateRegionMask(u: Float, v: Float, region: PrivacyBlurRegion): Float {
        if (!region.enabled) return 0f
        val halfW = (region.width * 0.5f).coerceAtLeast(0.02f)
        val halfH = (region.height * 0.5f).coerceAtLeast(0.02f)
        val dx = u - region.centerX
        val dy = v - region.centerY
        val minHalf = min(halfW, halfH)
        val sdf = when (region.shape) {
            PrivacyBlurShape.ELLIPSE -> {
                val nx = dx / halfW
                val ny = dy / halfH
                (sqrt((nx * nx + ny * ny).toDouble()).toFloat() - 1f) * minHalf
            }
            PrivacyBlurShape.RECTANGLE -> {
                val qx = abs(dx) - halfW
                val qy = abs(dy) - halfH
                hypot(max(qx, 0f).toDouble(), max(qy, 0f).toDouble()).toFloat() + min(max(qx, qy), 0f)
            }
        }
        val featherWidth = (region.feather.coerceIn(0f, 1f) * 0.14f).coerceAtLeast(0.004f)
        return 1f - smoothstep(-featherWidth * 0.5f, featherWidth * 0.5f, sdf)
    }

    /**
     * Builds an Android 13+ GPU AGSL RenderEffect applying Mosaic or Soft Gaussian Privacy Blur
     * across up to [MAX_SHADER_REGIONS] active tracked regions simultaneously.
     */
    fun buildLivePrivacyBlurRenderEffect(
        regions: List<PrivacyBlurRegion>,
        surfaceWidthPx: Float,
        surfaceHeightPx: Float
    ): AndroidRenderEffect? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        val active = regions.filter { it.enabled }.take(MAX_SHADER_REGIONS)
        if (active.isEmpty()) return null

        val safeW = surfaceWidthPx.coerceAtLeast(1f)
        val safeH = surfaceHeightPx.coerceAtLeast(1f)
        return runCatching {
            val shader = RuntimeShader(AGSL_PRIVACY_BLUR_SHADER)
            shader.setFloatUniform("uResolution", safeW, safeH)
            shader.setFloatUniform("uRegionCount", active.size.toFloat())

            val bounds = FloatArray(MAX_SHADER_REGIONS * 4)
            val params = FloatArray(MAX_SHADER_REGIONS * 4)
            active.forEachIndexed { idx, reg ->
                bounds[idx * 4 + 0] = reg.centerX.coerceIn(0f, 1f)
                bounds[idx * 4 + 1] = reg.centerY.coerceIn(0f, 1f)
                bounds[idx * 4 + 2] = reg.width.coerceIn(0.04f, 1f)
                bounds[idx * 4 + 3] = reg.height.coerceIn(0.04f, 1f)

                params[idx * 4 + 0] = if (reg.shape == PrivacyBlurShape.ELLIPSE) 1f else 0f
                params[idx * 4 + 1] = if (reg.style == PrivacyBlurStyle.MOSAIC) 1f else 0f
                params[idx * 4 + 2] = reg.intensity.coerceIn(0.05f, 1f)
                params[idx * 4 + 3] = reg.feather.coerceIn(0f, 1f)
            }
            shader.setFloatUniform("uRegionBounds", bounds)
            shader.setFloatUniform("uRegionParams", params)
            AndroidRenderEffect.createRuntimeShaderEffect(shader, "uContent")
        }.getOrNull()
    }

    private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        val denom = (edge1 - edge0).coerceAtLeast(1e-5f)
        val t = ((x - edge0) / denom).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private const val AGSL_PRIVACY_BLUR_SHADER = """
        uniform shader uContent;
        uniform float2 uResolution;
        uniform float uRegionCount;
        uniform float4 uRegionBounds[6];
        uniform float4 uRegionParams[6];

        float regionAlpha(float2 uv, float4 b, float shapeType, float feather) {
            float halfW = max(0.02, b.z * 0.5);
            float halfH = max(0.02, b.w * 0.5);
            float2 d = uv - b.xy;
            float minHalf = min(halfW, halfH);
            float sdf;
            if (shapeType > 0.5) {
                float2 q = float2(d.x / halfW, d.y / halfH);
                sdf = (length(q) - 1.0) * minHalf;
            } else {
                float2 q = abs(d) - float2(halfW, halfH);
                sdf = length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0);
            }
            float fw = max(0.004, feather * 0.14);
            return 1.0 - smoothstep(-fw * 0.5, fw * 0.5, sdf);
        }

        half4 sampleMosaic(float2 coord, float intensity) {
            float cellPx = mix(6.0, 34.0, clamp(intensity, 0.0, 1.0));
            float2 quantized = (floor(coord / cellPx) + 0.5) * cellPx;
            quantized = clamp(quantized, float2(0.5), uResolution - float2(0.5));
            return uContent.eval(quantized);
        }

        half4 sampleGaussian(float2 coord, float intensity) {
            float r = mix(4.0, 26.0, clamp(intensity, 0.0, 1.0));
            half4 acc = uContent.eval(coord) * 2.0;
            float total = 2.0;
            // 12-tap dual-ring kernel
            for (int i = 0; i < 8; i++) {
                float a = float(i) * 0.78539816;
                float2 dir = float2(cos(a), sin(a));
                acc += uContent.eval(clamp(coord + dir * (r * 0.48), float2(0.5), uResolution - float2(0.5))) * 1.2;
                acc += uContent.eval(clamp(coord + dir * r, float2(0.5), uResolution - float2(0.5))) * 0.8;
                total += 2.0;
            }
            return acc / total;
        }

        half4 main(float2 fragCoord) {
            half4 base = uContent.eval(fragCoord);
            int count = int(clamp(uRegionCount + 0.1, 0.0, 6.0));
            if (count <= 0) {
                return base;
            }
            float2 uv = fragCoord / max(uResolution, float2(1.0));
            half4 result = base;
            for (int i = 0; i < 6; i++) {
                if (i >= count) break;
                float4 b = uRegionBounds[i];
                float4 p = uRegionParams[i];
                float m = regionAlpha(uv, b, p.x, p.w);
                if (m > 0.002) {
                    half4 blurred = (p.y > 0.5)
                        ? sampleMosaic(fragCoord, p.z)
                        : sampleGaussian(fragCoord, p.z);
                    result = mix(result, blurred, m);
                }
            }
            return result;
        }
    """
}

/**
 * Media3 OpenGL ES 2.0 GlEffect evaluating tracked [PrivacyBlurRegion]s at every exported frame
 * (`presentationTimeUs`) so exported MP4s mirror live Mosaic & Gaussian Privacy Blur 1:1.
 */
@UnstableApi
class PrivacyBlurGlEffect(
    private val clip: EditorClip
) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram {
        return PrivacyBlurGlShaderProgram(clip, useHdr)
    }

    override fun isNoOp(inputWidth: Int, inputHeight: Int): Boolean {
        return clip.privacyBlurRegions.none { it.enabled }
    }
}

@OptIn(UnstableApi::class)
private class PrivacyBlurGlShaderProgram(
    private val clip: EditorClip,
    useHdr: Boolean
) : BaseGlShaderProgram(useHdr, 1) {

    private val glProgram: GlProgram = GlProgram(VERTEX_SHADER_ES2, FRAGMENT_SHADER_ES2)
    private var outputWidth: Int = 1080
    private var outputHeight: Int = 1920

    init {
        glProgram.setBufferAttribute(
            "aFramePosition",
            GlUtil.getNormalizedCoordinateBounds(),
            GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE
        )
    }

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        outputWidth = inputWidth.coerceAtLeast(1)
        outputHeight = inputHeight.coerceAtLeast(1)
        return Size(outputWidth, outputHeight)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        try {
            glProgram.use()
            glProgram.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
            glProgram.setFloatsUniform(
                "uTransformationMatrix",
                GlUtil.create4x4IdentityMatrix()
            )
            glProgram.setFloatsUniform(
                "uTexTransformationMatrix",
                GlUtil.create4x4IdentityMatrix()
            )
            glProgram.setFloatsUniform(
                "uResolution",
                floatArrayOf(outputWidth.toFloat(), outputHeight.toFloat())
            )

            val activeRegions = MotionCurveEvaluator.evaluatePrivacyBlurRegionsAt(
                clip = clip,
                localTimeOffsetUs = presentationTimeUs.coerceAtLeast(0L)
            ).take(PrivacyBlurShaderEngine.MAX_SHADER_REGIONS)

            glProgram.setFloatUniform("uRegionCount", activeRegions.size.toFloat())
            val bounds = FloatArray(PrivacyBlurShaderEngine.MAX_SHADER_REGIONS * 4)
            val params = FloatArray(PrivacyBlurShaderEngine.MAX_SHADER_REGIONS * 4)
            activeRegions.forEachIndexed { idx, reg ->
                bounds[idx * 4 + 0] = reg.centerX.coerceIn(0f, 1f)
                bounds[idx * 4 + 1] = reg.centerY.coerceIn(0f, 1f)
                bounds[idx * 4 + 2] = reg.width.coerceIn(0.04f, 1f)
                bounds[idx * 4 + 3] = reg.height.coerceIn(0.04f, 1f)

                params[idx * 4 + 0] = if (reg.shape == PrivacyBlurShape.ELLIPSE) 1f else 0f
                params[idx * 4 + 1] = if (reg.style == PrivacyBlurStyle.MOSAIC) 1f else 0f
                params[idx * 4 + 2] = reg.intensity.coerceIn(0.05f, 1f)
                params[idx * 4 + 3] = reg.feather.coerceIn(0f, 1f)
            }
            glProgram.setFloatsUniform("uRegionBounds", bounds)
            glProgram.setFloatsUniform("uRegionParams", params)

            glProgram.bindAttributesAndUniforms()
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            GlUtil.checkGlError()
        } catch (e: Exception) {
            throw VideoFrameProcessingException(e, presentationTimeUs)
        }
    }

    override fun release() {
        super.release()
        try {
            glProgram.delete()
        } catch (e: Exception) {
            throw VideoFrameProcessingException(e)
        }
    }

    companion object {
        private const val VERTEX_SHADER_ES2 = """
            attribute vec4 aFramePosition;
            uniform mat4 uTransformationMatrix;
            uniform mat4 uTexTransformationMatrix;
            varying vec2 vTexSamplingCoord;
            void main() {
                gl_Position = uTransformationMatrix * aFramePosition;
                vec4 texturePosition = vec4(aFramePosition.x * 0.5 + 0.5, aFramePosition.y * 0.5 + 0.5, 0.0, 1.0);
                vTexSamplingCoord = (uTexTransformationMatrix * texturePosition).xy;
            }
        """

        private const val FRAGMENT_SHADER_ES2 = """
            precision mediump float;
            uniform sampler2D uTexSampler;
            uniform vec2 uResolution;
            uniform float uRegionCount;
            uniform vec4 uRegionBounds[6];
            uniform vec4 uRegionParams[6];
            varying vec2 vTexSamplingCoord;

            float evalRegionMask(vec2 uiUv, vec4 b, float shapeType, float feather) {
                float halfW = max(0.02, b.z * 0.5);
                float halfH = max(0.02, b.w * 0.5);
                vec2 d = uiUv - b.xy;
                float minHalf = min(halfW, halfH);
                float sdf;
                if (shapeType > 0.5) {
                    vec2 q = vec2(d.x / halfW, d.y / halfH);
                    sdf = (length(q) - 1.0) * minHalf;
                } else {
                    vec2 q = abs(d) - vec2(halfW, halfH);
                    sdf = length(max(q, vec2(0.0))) + min(max(q.x, q.y), 0.0);
                }
                float fw = max(0.004, feather * 0.14);
                return 1.0 - smoothstep(-fw * 0.5, fw * 0.5, sdf);
            }

            vec4 sampleMosaicGl(vec2 texUv, float intensity) {
                float cellPx = mix(6.0, 34.0, clamp(intensity, 0.0, 1.0));
                vec2 stepUv = cellPx / max(uResolution, vec2(1.0));
                vec2 qUv = (floor(texUv / stepUv) + 0.5) * stepUv;
                return texture2D(uTexSampler, clamp(qUv, vec2(0.001), vec2(0.999)));
            }

            vec4 sampleGaussianGl(vec2 texUv, float intensity) {
                float rPx = mix(4.0, 26.0, clamp(intensity, 0.0, 1.0));
                vec2 rUv = rPx / max(uResolution, vec2(1.0));
                vec4 acc = texture2D(uTexSampler, texUv) * 2.0;
                float total = 2.0;
                for (int i = 0; i < 8; i++) {
                    float a = float(i) * 0.78539816;
                    vec2 dir = vec2(cos(a), sin(a));
                    acc += texture2D(uTexSampler, clamp(texUv + dir * rUv * 0.48, vec2(0.001), vec2(0.999))) * 1.2;
                    acc += texture2D(uTexSampler, clamp(texUv + dir * rUv, vec2(0.001), vec2(0.999))) * 0.8;
                    total += 2.0;
                }
                return acc / total;
            }

            void main() {
                vec4 base = texture2D(uTexSampler, vTexSamplingCoord);
                int count = int(clamp(uRegionCount + 0.1, 0.0, 6.0));
                if (count <= 0) {
                    gl_FragColor = base;
                    return;
                }
                vec2 uiUv = vec2(vTexSamplingCoord.x, 1.0 - vTexSamplingCoord.y);
                vec4 result = base;
                for (int i = 0; i < 6; i++) {
                    if (i >= count) break;
                    vec4 b = uRegionBounds[i];
                    vec4 p = uRegionParams[i];
                    float m = evalRegionMask(uiUv, b, p.x, p.w);
                    if (m > 0.002) {
                        vec4 blurred = (p.y > 0.5)
                            ? sampleMosaicGl(vTexSamplingCoord, p.z)
                            : sampleGaussianGl(vTexSamplingCoord, p.z);
                        result = mix(result, blurred, m);
                    }
                }
                gl_FragColor = result;
            }
        """
    }
}
