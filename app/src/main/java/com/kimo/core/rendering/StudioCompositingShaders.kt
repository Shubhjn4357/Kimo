package com.kimo.core.rendering

import android.content.Context
import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.opengl.GLES20
import android.os.Build
import androidx.annotation.OptIn
import androidx.compose.ui.graphics.BlendMode
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import com.kimo.core.model.ChromaKeySpec
import com.kimo.core.model.ClipBlendMode
import com.kimo.core.model.ColorGradeSpec
import com.kimo.core.model.EditorClip
import com.kimo.core.model.VideoMaskShape
import com.kimo.core.model.VideoMaskSpec
import com.kimo.core.motion.MotionCurveEvaluator
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Shared compositing math, Media3 OpenGL ES 2.0 GlEffects (Transformer export + CompositionPlayer),
 * and Android 13+ AGSL RuntimeShader live preview effects for Phase 1 Pro Compositing:
 * - Blend Modes (Normal, Screen, Multiply, Overlay, Add, Soft Light, Darken, Lighten)
 * - Parametric 6-shape Video Masking with feather, rotation, invert, and animated keyframes
 * - YCbCr Chroma Keying with edge feathering, spill suppression, and B&W alpha matte check
 * - Global Adjustment Layer grade merging across tracks
 */
object StudioCompositingEngine {

    fun ClipBlendMode.toComposeBlendMode(): BlendMode = when (this) {
        ClipBlendMode.NORMAL -> BlendMode.SrcOver
        ClipBlendMode.SCREEN -> BlendMode.Screen
        ClipBlendMode.MULTIPLY -> BlendMode.Multiply
        ClipBlendMode.OVERLAY -> BlendMode.Overlay
        ClipBlendMode.ADD -> BlendMode.Plus
        ClipBlendMode.SOFT_LIGHT -> BlendMode.Softlight
        ClipBlendMode.DARKEN -> BlendMode.Darken
        ClipBlendMode.LIGHTEN -> BlendMode.Lighten
    }

    fun shapeToShaderCode(shape: VideoMaskShape): Int = when (shape) {
        VideoMaskShape.NONE -> 0
        VideoMaskShape.LINEAR -> 1
        VideoMaskShape.MIRROR -> 2
        VideoMaskShape.CIRCLE -> 3
        VideoMaskShape.RECTANGLE -> 4
        VideoMaskShape.HEART -> 5
        VideoMaskShape.STAR -> 6
    }

    /**
     * Pure CPU reference of the YCbCr chroma-plane keying equation used identically in both
     * OpenGL ES export shaders and AGSL live preview shaders (deterministic & unit-testable).
     */
    fun evaluateChromaKeyAlpha(
        r: Float,
        g: Float,
        b: Float,
        keyR: Float,
        keyG: Float,
        keyB: Float,
        strength: Float,
        feather: Float
    ): Float {
        val cb = -0.168736f * r - 0.331264f * g + 0.5f * b
        val cr = 0.5f * r - 0.418688f * g - 0.081312f * b
        val keyCb = -0.168736f * keyR - 0.331264f * keyG + 0.5f * keyB
        val keyCr = 0.5f * keyR - 0.418688f * keyG - 0.081312f * keyB
        val dist = hypot((cb - keyCb).toDouble(), (cr - keyCr).toDouble()).toFloat()
        val threshold = (strength.coerceIn(0.01f, 1f) * 0.48f).coerceAtLeast(0.015f)
        val softness = (feather.coerceIn(0f, 1f) * 0.28f).coerceAtLeast(0.008f)
        return smoothstep(threshold, threshold + softness, dist)
    }

    /**
     * Pure CPU reference of the parametric 6-shape video mask SDF coverage at normalized UV [0..1].
     * Returns alpha coverage in [0f, 1f] after rotation, feathering, and optional inversion.
     */
    fun evaluateMaskCoverage(
        u: Float,
        v: Float,
        spec: VideoMaskSpec,
        aspectRatio: Float = 1f
    ): Float {
        if (!spec.isActive) return 1f
        val safeAspect = aspectRatio.coerceIn(0.3f, 3.0f)
        val dx = (u - spec.centerX) * safeAspect
        val dy = v - spec.centerY
        val rad = (-spec.rotationDegrees * PI / 180.0)
        val c = cos(rad).toFloat()
        val s = sin(rad).toFloat()
        val rx = dx * c - dy * s
        val ry = dx * s + dy * c

        val halfW = (spec.width.coerceIn(0.04f, 2f) * 0.5f * safeAspect).coerceAtLeast(0.02f)
        val halfH = (spec.height.coerceIn(0.04f, 2f) * 0.5f).coerceAtLeast(0.02f)

        // Signed distance: <= 0 inside mask, > 0 outside mask
        val sdf = when (spec.shape) {
            VideoMaskShape.NONE -> -1f
            VideoMaskShape.LINEAR -> ry
            VideoMaskShape.MIRROR -> abs(ry) - halfH
            VideoMaskShape.CIRCLE -> {
                val nx = rx / halfW
                val ny = ry / halfH
                (sqrt(nx * nx + ny * ny) - 1f) * min(halfW, halfH)
            }
            VideoMaskShape.RECTANGLE -> {
                val cr = (spec.cornerRadius.coerceIn(0f, 0.5f) * min(halfW, halfH) * 2f)
                    .coerceAtMost(min(halfW, halfH))
                val qx = abs(rx) - (halfW - cr)
                val qy = abs(ry) - (halfH - cr)
                hypot(max(qx, 0f).toDouble(), max(qy, 0f).toDouble()).toFloat() +
                    min(max(qx, qy), 0f) - cr
            }
            VideoMaskShape.HEART -> {
                val hx = rx / halfW * 1.18f
                val hy = (-ry / halfH * 1.18f) + 0.14f
                val a = hx * hx + hy * hy - 1f
                val implicit = a * a * a - hx * hx * hy * hy * hy
                implicit * 0.22f * min(halfW, halfH)
            }
            VideoMaskShape.STAR -> {
                val sx = rx / halfW
                val sy = -ry / halfH
                val r = sqrt(sx * sx + sy * sy)
                val angle = atan2(sy.toDouble(), sx.toDouble()).toFloat()
                val starRadius = 0.66f + 0.34f * cos(5f * angle - (PI / 2.0).toFloat())
                (r - starRadius) * min(halfW, halfH)
            }
        }

        val featherWidth = (spec.feather.coerceIn(0f, 1f) * 0.28f).coerceAtLeast(0.002f)
        val insideAlpha = 1f - smoothstep(-featherWidth * 0.5f, featherWidth * 0.5f, sdf)
        return if (spec.inverted) 1f - insideAlpha else insideAlpha
    }

    /**
     * Composes one or more active Global Adjustment Layer color grades cleanly on top of a clip's
     * own ColorGradeSpec so both live preview and Transformer export stay 100% in sync.
     */
    fun mergeAdjustmentColorGrades(
        base: ColorGradeSpec,
        adjustments: List<ColorGradeSpec>
    ): ColorGradeSpec {
        val active = adjustments.filter { it.enabled }
        if (active.isEmpty()) return base
        var merged = base
        active.forEach { adj ->
            merged = merged.copy(
                enabled = true,
                exposure = (merged.exposure + adj.exposure).coerceIn(-2f, 2f),
                brightness = (merged.brightness + adj.brightness).coerceIn(-0.5f, 0.5f),
                contrast = (merged.contrast + adj.contrast).coerceIn(-0.5f, 0.8f),
                highlights = (merged.highlights + adj.highlights).coerceIn(-1f, 1f),
                shadows = (merged.shadows + adj.shadows).coerceIn(-1f, 1f),
                whites = (merged.whites + adj.whites).coerceIn(-1f, 1f),
                blacks = (merged.blacks + adj.blacks).coerceIn(-1f, 1f),
                saturation = (merged.saturation + adj.saturation).coerceIn(-1f, 1f),
                vibrance = (merged.vibrance + adj.vibrance).coerceIn(-1f, 1f),
                temperature = (merged.temperature + adj.temperature).coerceIn(-1f, 1f),
                tint = (merged.tint + adj.tint).coerceIn(-1f, 1f),
                sharpness = (merged.sharpness + adj.sharpness).coerceIn(0f, 1f),
                vignette = (merged.vignette + adj.vignette).coerceIn(0f, 1f),
                fade = (merged.fade + adj.fade).coerceIn(0f, 1f),
                redGain = (merged.redGain * adj.redGain).coerceIn(0.5f, 1.6f),
                greenGain = (merged.greenGain * adj.greenGain).coerceIn(0.5f, 1.6f),
                blueGain = (merged.blueGain * adj.blueGain).coerceIn(0.5f, 1.6f),
                rgbCurveGamma = (merged.rgbCurveGamma * adj.rgbCurveGamma).coerceIn(0.6f, 1.6f),
                lumaLift = (merged.lumaLift + adj.lumaLift).coerceIn(-0.25f, 0.25f),
                lumaGain = (merged.lumaGain * adj.lumaGain).coerceIn(0.6f, 1.5f),
                hslHueShift = (merged.hslHueShift + adj.hslHueShift).coerceIn(-180f, 180f),
                hslSaturation = (merged.hslSaturation + adj.hslSaturation).coerceIn(-1f, 1f),
                hslLuminance = (merged.hslLuminance + adj.hslLuminance).coerceIn(-0.5f, 0.5f),
                hslBands = if (adj.hslBands.isEmpty()) {
                    merged.hslBands
                } else {
                    val combined = merged.hslBands.toMutableMap()
                    adj.hslBands.forEach { (band, bandAdj) ->
                        val prev = combined[band] ?: com.kimo.core.model.HslBandAdjustment()
                        val sum = com.kimo.core.model.HslBandAdjustment(
                            hueShiftDeg = (prev.hueShiftDeg + bandAdj.hueShiftDeg).coerceIn(-60f, 60f),
                            saturationDelta = (prev.saturationDelta + bandAdj.saturationDelta).coerceIn(-1f, 1f),
                            luminanceDelta = (prev.luminanceDelta + bandAdj.luminanceDelta).coerceIn(-1f, 1f)
                        )
                        if (sum.isNeutral) combined.remove(band) else combined[band] = sum
                    }
                    combined
                },
                lutPath = adj.lutPath ?: merged.lutPath,
                lutName = adj.lutName ?: merged.lutName,
                lutIntensity = if (adj.lutPath != null) adj.lutIntensity else merged.lutIntensity,
                lutRedGain = (merged.lutRedGain * adj.lutRedGain).coerceIn(0.4f, 1.8f),
                lutGreenGain = (merged.lutGreenGain * adj.lutGreenGain).coerceIn(0.4f, 1.8f),
                lutBlueGain = (merged.lutBlueGain * adj.lutBlueGain).coerceIn(0.4f, 1.8f)
            )
        }
        return merged
    }

    /**
     * Builds an Android 13+ (API 33+) GPU AGSL RenderEffect for 60fps real-time Chroma Keying
     * and Parametric Feathered Video Masking directly on Compose PlayerSurface / AsyncImage layers.
     */
    fun buildLiveCompositingRenderEffect(
        chromaKey: ChromaKeySpec,
        mask: VideoMaskSpec,
        surfaceWidthPx: Float,
        surfaceHeightPx: Float
    ): AndroidRenderEffect? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        if (!chromaKey.enabled && !mask.isActive) return null
        val safeW = surfaceWidthPx.coerceAtLeast(1f)
        val safeH = surfaceHeightPx.coerceAtLeast(1f)
        return runCatching {
            val shader = RuntimeShader(AGSL_COMPOSITING_SHADER)
            shader.setFloatUniform("uResolution", safeW, safeH)
            // Chroma key uniforms
            shader.setFloatUniform("uChromaEnabled", if (chromaKey.enabled) 1f else 0f)
            val keyR = (((chromaKey.keyColorHex ushr 16) and 0xFF) / 255f).coerceIn(0f, 1f)
            val keyG = (((chromaKey.keyColorHex ushr 8) and 0xFF) / 255f).coerceIn(0f, 1f)
            val keyB = ((chromaKey.keyColorHex and 0xFF) / 255f).coerceIn(0f, 1f)
            shader.setFloatUniform("uKeyColor", keyR, keyG, keyB)
            shader.setFloatUniform("uChromaStrength", chromaKey.strength.coerceIn(0.01f, 1f))
            shader.setFloatUniform("uChromaFeather", chromaKey.feather.coerceIn(0f, 1f))
            shader.setFloatUniform("uChromaSpill", chromaKey.spillSuppression.coerceIn(0f, 1f))
            shader.setFloatUniform("uChromaMatteView", if (chromaKey.showAlphaMatte) 1f else 0f)
            // Mask uniforms
            shader.setFloatUniform("uMaskShape", shapeToShaderCode(mask.shape).toFloat())
            shader.setFloatUniform("uMaskCenter", mask.centerX, mask.centerY)
            shader.setFloatUniform("uMaskSize", mask.width.coerceIn(0.04f, 2f), mask.height.coerceIn(0.04f, 2f))
            shader.setFloatUniform("uMaskCorner", mask.cornerRadius.coerceIn(0f, 0.5f))
            shader.setFloatUniform("uMaskRotationRad", (-mask.rotationDegrees * PI / 180.0).toFloat())
            shader.setFloatUniform("uMaskFeather", mask.feather.coerceIn(0f, 1f))
            shader.setFloatUniform("uMaskInverted", if (mask.inverted) 1f else 0f)
            AndroidRenderEffect.createRuntimeShaderEffect(shader, "uContent")
        }.getOrNull()
    }

    private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        val denom = (edge1 - edge0).coerceAtLeast(1e-5f)
        val t = ((x - edge0) / denom).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private const val AGSL_COMPOSITING_SHADER = """
        uniform shader uContent;
        uniform float2 uResolution;
        uniform float uChromaEnabled;
        uniform float3 uKeyColor;
        uniform float uChromaStrength;
        uniform float uChromaFeather;
        uniform float uChromaSpill;
        uniform float uChromaMatteView;
        uniform float uMaskShape;
        uniform float2 uMaskCenter;
        uniform float2 uMaskSize;
        uniform float uMaskCorner;
        uniform float uMaskRotationRad;
        uniform float uMaskFeather;
        uniform float uMaskInverted;

        half4 main(float2 fragCoord) {
            half4 src = uContent.eval(fragCoord);
            float3 rgb = float3(src.rgb);
            float outAlpha = float(src.a);

            if (uChromaEnabled > 0.5) {
                float cb = -0.168736 * rgb.r - 0.331264 * rgb.g + 0.5 * rgb.b;
                float cr = 0.5 * rgb.r - 0.418688 * rgb.g - 0.081312 * rgb.b;
                float kCb = -0.168736 * uKeyColor.r - 0.331264 * uKeyColor.g + 0.5 * uKeyColor.b;
                float kCr = 0.5 * uKeyColor.r - 0.418688 * uKeyColor.g - 0.081312 * uKeyColor.b;
                float dist = length(float2(cb - kCb, cr - kCr));
                float thresh = max(0.015, uChromaStrength * 0.48);
                float soft = max(0.008, uChromaFeather * 0.28);
                float keyAlpha = smoothstep(thresh, thresh + soft, dist);

                if (uChromaMatteView > 0.5) {
                    rgb = float3(keyAlpha, keyAlpha, keyAlpha);
                    outAlpha = 1.0;
                } else {
                    // Spill suppression: pull fringe pixels toward neutral luminance
                    float spillZone = 1.0 - smoothstep(thresh, thresh + soft * 2.4 + 0.06, dist);
                    float luma = dot(rgb, float3(0.299, 0.587, 0.114));
                    rgb = mix(rgb, float3(luma), clamp(spillZone * uChromaSpill, 0.0, 0.92));
                    outAlpha *= keyAlpha;
                }
            }

            if (uMaskShape > 0.5) {
                float2 uv = fragCoord / max(uResolution, float2(1.0));
                float aspect = clamp(uResolution.x / max(uResolution.y, 1.0), 0.3, 3.0);
                float2 d = float2((uv.x - uMaskCenter.x) * aspect, uv.y - uMaskCenter.y);
                float c = cos(uMaskRotationRad);
                float s = sin(uMaskRotationRad);
                float2 p = float2(d.x * c - d.y * s, d.x * s + d.y * c);
                float halfW = max(0.02, uMaskSize.x * 0.5 * aspect);
                float halfH = max(0.02, uMaskSize.y * 0.5);
                float minHalf = min(halfW, halfH);
                float sdf = -1.0;

                if (uMaskShape < 1.5) {
                    // LINEAR split
                    sdf = p.y;
                } else if (uMaskShape < 2.5) {
                    // MIRROR strip
                    sdf = abs(p.y) - halfH;
                } else if (uMaskShape < 3.5) {
                    // CIRCLE / ELLIPSE
                    float2 q = float2(p.x / halfW, p.y / halfH);
                    sdf = (length(q) - 1.0) * minHalf;
                } else if (uMaskShape < 4.5) {
                    // ROUNDED RECT
                    float cr = min(minHalf, uMaskCorner * minHalf * 2.0);
                    float2 q = abs(p) - float2(halfW - cr, halfH - cr);
                    sdf = length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - cr;
                } else if (uMaskShape < 5.5) {
                    // HEART
                    float hx = (p.x / halfW) * 1.18;
                    float hy = (-p.y / halfH) * 1.18 + 0.14;
                    float a = hx * hx + hy * hy - 1.0;
                    sdf = (a * a * a - hx * hx * hy * hy * hy) * 0.22 * minHalf;
                } else {
                    // 5-POINT STAR
                    float sx = p.x / halfW;
                    float sy = -p.y / halfH;
                    float r = length(float2(sx, sy));
                    float ang = atan(sy, sx);
                    float starR = 0.66 + 0.34 * cos(5.0 * ang - 1.5707963);
                    sdf = (r - starR) * minHalf;
                }

                float fw = max(0.002, uMaskFeather * 0.28);
                float maskAlpha = 1.0 - smoothstep(-fw * 0.5, fw * 0.5, sdf);
                if (uMaskInverted > 0.5) {
                    maskAlpha = 1.0 - maskAlpha;
                }
                outAlpha *= maskAlpha;
            }

            return half4(half3(rgb * outAlpha), half(outAlpha));
        }
    """
}

/**
 * Media3 OpenGL ES 2.0 GlEffect executing Chroma Keying + Parametric Animated Video Masking
 * identically inside Media3 Transformer export and CompositionPlayer preview.
 */
@OptIn(UnstableApi::class)
class StudioCompositingGlEffect(
    private val clip: EditorClip
) : GlEffect {

    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram {
        return StudioCompositingGlShaderProgram(clip = clip, useHdr = useHdr)
    }

    override fun isNoOp(inputWidth: Int, inputHeight: Int): Boolean {
        return !clip.chromaKey.enabled && !clip.videoMask.isActive && clip.blendMode == ClipBlendMode.NORMAL
    }
}

@OptIn(UnstableApi::class)
private class StudioCompositingGlShaderProgram(
    private val clip: EditorClip,
    useHdr: Boolean
) : BaseGlShaderProgram(useHdr, 1) {

    private val glProgram: GlProgram = try {
        GlProgram(VERTEX_SHADER_ES2, FRAGMENT_SHADER_ES2).apply {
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

    private var currentWidth = 1080
    private var currentHeight = 1920

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        currentWidth = inputWidth.coerceAtLeast(1)
        currentHeight = inputHeight.coerceAtLeast(1)
        return Size(currentWidth, currentHeight)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        try {
            glProgram.use()
            glProgram.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
            val aspect = (currentWidth.toFloat() / currentHeight.toFloat()).coerceIn(0.3f, 3.0f)
            glProgram.setFloatUniform("uAspect", aspect)

            val chroma = clip.chromaKey
            glProgram.setFloatUniform("uChromaEnabled", if (chroma.enabled) 1f else 0f)
            val keyR = (((chroma.keyColorHex ushr 16) and 0xFF) / 255f).coerceIn(0f, 1f)
            val keyG = (((chroma.keyColorHex ushr 8) and 0xFF) / 255f).coerceIn(0f, 1f)
            val keyB = ((chroma.keyColorHex and 0xFF) / 255f).coerceIn(0f, 1f)
            glProgram.setFloatsUniform("uKeyColor", floatArrayOf(keyR, keyG, keyB))
            glProgram.setFloatUniform("uChromaStrength", chroma.strength.coerceIn(0.01f, 1f))
            glProgram.setFloatUniform("uChromaFeather", chroma.feather.coerceIn(0f, 1f))
            glProgram.setFloatUniform("uChromaSpill", chroma.spillSuppression.coerceIn(0f, 1f))
            glProgram.setFloatUniform("uChromaMatteView", if (chroma.showAlphaMatte) 1f else 0f)

            val evalMask = MotionCurveEvaluator.evaluateMaskAt(clip, presentationTimeUs.coerceAtLeast(0L))
            glProgram.setFloatUniform("uMaskShape", StudioCompositingEngine.shapeToShaderCode(evalMask.shape).toFloat())
            glProgram.setFloatsUniform("uMaskCenter", floatArrayOf(evalMask.centerX, evalMask.centerY))
            glProgram.setFloatsUniform(
                "uMaskSize",
                floatArrayOf(evalMask.width.coerceIn(0.04f, 2f), evalMask.height.coerceIn(0.04f, 2f))
            )
            glProgram.setFloatUniform("uMaskCorner", evalMask.cornerRadius.coerceIn(0f, 0.5f))
            glProgram.setFloatUniform("uMaskRotationRad", (-evalMask.rotationDegrees * PI / 180.0).toFloat())
            glProgram.setFloatUniform("uMaskFeather", evalMask.feather.coerceIn(0f, 1f))
            glProgram.setFloatUniform("uMaskInverted", if (evalMask.inverted) 1f else 0f)
            glProgram.setFloatUniform("uBlendMode", clip.blendMode.ordinal.toFloat())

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
            uniform float uAspect;
            uniform float uChromaEnabled;
            uniform vec3 uKeyColor;
            uniform float uChromaStrength;
            uniform float uChromaFeather;
            uniform float uChromaSpill;
            uniform float uChromaMatteView;
            uniform float uMaskShape;
            uniform vec2 uMaskCenter;
            uniform vec2 uMaskSize;
            uniform float uMaskCorner;
            uniform float uMaskRotationRad;
            uniform float uMaskFeather;
            uniform float uMaskInverted;
            uniform float uBlendMode;
            varying vec2 vTexSamplingCoord;

            void main() {
                vec4 src = texture2D(uTexSampler, vTexSamplingCoord);
                vec3 rgb = src.rgb;
                float outAlpha = src.a;

                if (uChromaEnabled > 0.5) {
                    float cb = -0.168736 * rgb.r - 0.331264 * rgb.g + 0.5 * rgb.b;
                    float cr = 0.5 * rgb.r - 0.418688 * rgb.g - 0.081312 * rgb.b;
                    float kCb = -0.168736 * uKeyColor.r - 0.331264 * uKeyColor.g + 0.5 * uKeyColor.b;
                    float kCr = 0.5 * uKeyColor.r - 0.418688 * uKeyColor.g - 0.081312 * uKeyColor.b;
                    float dist = length(vec2(cb - kCb, cr - kCr));
                    float thresh = max(0.015, uChromaStrength * 0.48);
                    float soft = max(0.008, uChromaFeather * 0.28);
                    float keyAlpha = smoothstep(thresh, thresh + soft, dist);

                    if (uChromaMatteView > 0.5) {
                        rgb = vec3(keyAlpha);
                        outAlpha = 1.0;
                    } else {
                        float spillZone = 1.0 - smoothstep(thresh, thresh + soft * 2.4 + 0.06, dist);
                        float luma = dot(rgb, vec3(0.299, 0.587, 0.114));
                        rgb = mix(rgb, vec3(luma), clamp(spillZone * uChromaSpill, 0.0, 0.92));
                        outAlpha *= keyAlpha;
                    }
                }

                if (uMaskShape > 0.5) {
                    // Convert GL bottom-left UV to top-left normalized UI coordinates
                    vec2 uv = vec2(vTexSamplingCoord.x, 1.0 - vTexSamplingCoord.y);
                    vec2 d = vec2((uv.x - uMaskCenter.x) * uAspect, uv.y - uMaskCenter.y);
                    float c = cos(uMaskRotationRad);
                    float s = sin(uMaskRotationRad);
                    vec2 p = vec2(d.x * c - d.y * s, d.x * s + d.y * c);
                    float halfW = max(0.02, uMaskSize.x * 0.5 * uAspect);
                    float halfH = max(0.02, uMaskSize.y * 0.5);
                    float minHalf = min(halfW, halfH);
                    float sdf = -1.0;

                    if (uMaskShape < 1.5) {
                        sdf = p.y;
                    } else if (uMaskShape < 2.5) {
                        sdf = abs(p.y) - halfH;
                    } else if (uMaskShape < 3.5) {
                        vec2 q = vec2(p.x / halfW, p.y / halfH);
                        sdf = (length(q) - 1.0) * minHalf;
                    } else if (uMaskShape < 4.5) {
                        float cr = min(minHalf, uMaskCorner * minHalf * 2.0);
                        vec2 q = abs(p) - vec2(halfW - cr, halfH - cr);
                        sdf = length(max(q, vec2(0.0))) + min(max(q.x, q.y), 0.0) - cr;
                    } else if (uMaskShape < 5.5) {
                        float hx = (p.x / halfW) * 1.18;
                        float hy = (-p.y / halfH) * 1.18 + 0.14;
                        float a = hx * hx + hy * hy - 1.0;
                        sdf = (a * a * a - hx * hx * hy * hy * hy) * 0.22 * minHalf;
                    } else {
                        float sx = p.x / halfW;
                        float sy = -p.y / halfH;
                        float r = length(vec2(sx, sy));
                        float ang = atan(sy, sx);
                        float starR = 0.66 + 0.34 * cos(5.0 * ang - 1.5707963);
                        sdf = (r - starR) * minHalf;
                    }

                    float fw = max(0.002, uMaskFeather * 0.28);
                    float maskAlpha = 1.0 - smoothstep(-fw * 0.5, fw * 0.5, sdf);
                    if (uMaskInverted > 0.5) {
                        maskAlpha = 1.0 - maskAlpha;
                    }
                    outAlpha *= maskAlpha;
                }

                // Blend-mode luma-alpha adaptation for Media3 multi-sequence overlay compositing
                if (uBlendMode > 0.5) {
                    float luma = dot(rgb, vec3(0.299, 0.587, 0.114));
                    if (uBlendMode < 1.5 || (uBlendMode > 3.5 && uBlendMode < 4.5) || uBlendMode > 6.5) {
                        // Screen / Add / Lighten: dark background drops out smoothly
                        outAlpha *= smoothstep(0.04, 0.42, luma);
                    } else if (uBlendMode < 2.5 || (uBlendMode > 5.5 && uBlendMode < 6.5)) {
                        // Multiply / Darken: bright areas attenuate cleanly
                        outAlpha *= (0.35 + 0.65 * (1.0 - luma));
                    } else {
                        // Overlay / Soft Light: contrast punch with balanced alpha
                        rgb = clamp((rgb - 0.5) * 1.18 + 0.5, 0.0, 1.0);
                        outAlpha *= 0.85;
                    }
                }

                gl_FragColor = vec4(rgb * outAlpha, outAlpha);
            }
        """
    }
}
