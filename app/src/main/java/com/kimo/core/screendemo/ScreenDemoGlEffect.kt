package com.kimo.core.screendemo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.PorterDuff
import android.opengl.GLES20
import androidx.annotation.OptIn
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import androidx.media3.effect.OverlayEffect
import com.kimo.core.model.ScreenDemoSpec
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Hardware-accelerated OpenGL ES 2.0 Media3 GlEffect that renders the OpenScreen-style
 * Screen Demo presentation during MP4 export:
 * - 3-stop angled studio wallpaper/gradient backdrop
 * - Soft SDF drop shadow behind an inset rounded screen frame
 * - Optional frosted glass bezel highlight
 * - Per-frame smooth auto-zoom + clamped focal pan
 * - Velocity-reactive directional/radial motion blur during fast zoom & pan transitions
 */
@OptIn(UnstableApi::class)
class ScreenDemoGlEffect(
    private val spec: ScreenDemoSpec,
    private val targetWidth: Int,
    private val targetHeight: Int
) : GlEffect {

    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram {
        return ScreenDemoGlShaderProgram(spec, targetWidth, targetHeight, useHdr)
    }

    override fun isNoOp(inputWidth: Int, inputHeight: Int): Boolean {
        return !spec.enabled || targetWidth <= 0 || targetHeight <= 0
    }
}

@OptIn(UnstableApi::class)
private class ScreenDemoGlShaderProgram(
    private val spec: ScreenDemoSpec,
    private val targetWidth: Int,
    private val targetHeight: Int,
    useHdr: Boolean
) : BaseGlShaderProgram(useHdr, 1) {

    private val glProgram: GlProgram = try {
        GlProgram(SCREEN_DEMO_VERTEX_SHADER_ES2, SCREEN_DEMO_FRAGMENT_SHADER_ES2).apply {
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

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        return Size(targetWidth.coerceAtLeast(16), targetHeight.coerceAtLeast(16))
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        try {
            val state = ScreenDemoEngine.evaluateAt(spec, presentationTimeUs)
            val (primaryHex, secondaryHex, accentHex) = ScreenDemoEngine.resolveWallpaperColors(spec)
            val (gx, gy) = ScreenDemoEngine.gradientDirection(spec.gradientAngleDeg)

            val outW = targetWidth.toFloat().coerceAtLeast(16f)
            val outH = targetHeight.toFloat().coerceAtLeast(16f)
            val shortEdge = min(outW, outH)
            val cornerPx = (spec.cornerRadiusDp.coerceIn(0f, 44f) * (shortEdge / 360f))
                .coerceIn(0f, shortEdge * 0.22f)

            glProgram.use()
            glProgram.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
            glProgram.setFloatsUniform("uOutSize", floatArrayOf(outW, outH))
            glProgram.setFloatUniform("uPadding", spec.paddingFraction.coerceIn(0f, 0.28f))
            glProgram.setFloatUniform("uCornerPx", cornerPx)
            glProgram.setFloatUniform("uShadowElevation", spec.shadowElevation.coerceIn(0f, 1f))
            glProgram.setFloatUniform("uShowBezel", if (spec.showDeviceBezel) 1f else 0f)
            glProgram.setFloatUniform("uZoomScale", state.scale.coerceIn(1f, 3.5f))
            // GL UV Y is bottom-up, whereas Compose translateYFraction is top-down
            glProgram.setFloatsUniform(
                "uTranslate",
                floatArrayOf(state.translateXFraction, -state.translateYFraction)
            )
            glProgram.setFloatUniform("uMotionBlur", (state.motionBlurDp / 14f).coerceIn(0f, 1f))
            glProgram.setFloatsUniform("uPrimaryColor", argbToRgb(primaryHex))
            glProgram.setFloatsUniform("uSecondaryColor", argbToRgb(secondaryHex))
            glProgram.setFloatsUniform("uAccentColor", argbToRgb(accentHex))
            glProgram.setFloatsUniform("uGradDir", floatArrayOf(gx, -gy))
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

    private fun argbToRgb(hex: Long): FloatArray = floatArrayOf(
        (((hex ushr 16) and 0xFF) / 255f).coerceIn(0f, 1f),
        (((hex ushr 8) and 0xFF) / 255f).coerceIn(0f, 1f),
        ((hex and 0xFF) / 255f).coerceIn(0f, 1f)
    )
}

/**
 * Hardware-accelerated Media3 [BitmapOverlay] that renders the animated virtual cursor
 * and expanding tap highlight ripples on top of exported MP4 frames with exact preview parity.
 */
@OptIn(UnstableApi::class)
class ScreenDemoCursorOverlay(
    private val spec: ScreenDemoSpec,
    private val targetWidth: Int,
    private val targetHeight: Int
) : BitmapOverlay() {

    private val overlayScale: Float = run {
        val maxEdge = maxOf(targetWidth, targetHeight).coerceAtLeast(320)
        if (maxEdge > 960) 960f / maxEdge.toFloat() else 1f
    }
    private val renderWidth: Int = (targetWidth * overlayScale).roundToInt().coerceAtLeast(320)
    private val renderHeight: Int = (targetHeight * overlayScale).roundToInt().coerceAtLeast(320)

    private val frameBitmap: Bitmap = Bitmap.createBitmap(
        renderWidth,
        renderHeight,
        Bitmap.Config.ARGB_8888
    )
    private val canvas = Canvas(frameBitmap).apply {
        scale(overlayScale, overlayScale)
    }

    override fun getBitmap(presentationTimeUs: Long): Bitmap {
        canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
        val state = ScreenDemoEngine.evaluateAt(spec, presentationTimeUs)
        ScreenDemoEngine.drawCursorAndRipplesOnCanvas(
            canvas = canvas,
            width = targetWidth,
            height = targetHeight,
            spec = spec,
            frameState = state
        )
        return frameBitmap
    }

    override fun release() {
        super.release()
        if (!frameBitmap.isRecycled) {
            frameBitmap.recycle()
        }
    }

    companion object {
        fun createOverlayEffect(
            spec: ScreenDemoSpec,
            targetWidth: Int,
            targetHeight: Int
        ): OverlayEffect? {
            if (!spec.enabled || !spec.cursorEnabled) return null
            if (spec.tapEvents.isEmpty() && spec.zoomRegions.isEmpty()) return null
            return OverlayEffect(
                listOf(ScreenDemoCursorOverlay(spec, targetWidth, targetHeight))
            )
        }
    }
}

private const val SCREEN_DEMO_VERTEX_SHADER_ES2 = """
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

private const val SCREEN_DEMO_FRAGMENT_SHADER_ES2 = """
    precision mediump float;
    uniform sampler2D uTexSampler;
    uniform vec2 uOutSize;
    uniform float uPadding;
    uniform float uCornerPx;
    uniform float uShadowElevation;
    uniform float uShowBezel;
    uniform float uZoomScale;
    uniform vec2 uTranslate;
    uniform float uMotionBlur;
    uniform vec3 uPrimaryColor;
    uniform vec3 uSecondaryColor;
    uniform vec3 uAccentColor;
    uniform vec2 uGradDir;
    varying vec2 vTexSamplingCoord;

    float roundedBoxSdf(vec2 p, vec2 halfSize, float radius) {
        vec2 q = abs(p) - (halfSize - vec2(radius));
        return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - radius;
    }

    vec3 sampleWallpaper(vec2 uv) {
        vec2 centered = uv - vec2(0.5);
        float t = clamp(dot(centered, uGradDir) + 0.5, 0.0, 1.0);
        vec3 baseGrad = (t < 0.52)
            ? mix(uPrimaryColor, uSecondaryColor, t / 0.52)
            : mix(uSecondaryColor, uAccentColor, (t - 0.52) / 0.48);
        // Subtle radial ambient studio sheen
        float sheen = exp(-dot(uv - vec2(0.28, 0.78), uv - vec2(0.28, 0.78)) * 2.8) * 0.14;
        return clamp(baseGrad + uAccentColor * sheen, 0.0, 1.0);
    }

    vec3 sampleScreenVideo(vec2 frameUv) {
        // Inverse of Compose transform: screen = (src - 0.5) * scale + translate + 0.5
        vec2 srcUv = (frameUv - vec2(0.5) - uTranslate) / max(uZoomScale, 1.0) + vec2(0.5);
        srcUv = clamp(srcUv, vec2(0.001), vec2(0.999));

        if (uMotionBlur <= 0.015) {
            return texture2D(uTexSampler, srcUv).rgb;
        }
        // 7-tap radial + directional zoom/pan velocity motion blur
        vec2 radialDir = (srcUv - vec2(0.5)) * (0.028 * uMotionBlur);
        vec2 panDir = uTranslate * (0.018 * uMotionBlur);
        vec2 blurVec = radialDir + panDir;
        vec3 acc = texture2D(uTexSampler, srcUv).rgb * 0.28;
        acc += texture2D(uTexSampler, clamp(srcUv + blurVec * 0.33, 0.001, 0.999)).rgb * 0.16;
        acc += texture2D(uTexSampler, clamp(srcUv - blurVec * 0.33, 0.001, 0.999)).rgb * 0.16;
        acc += texture2D(uTexSampler, clamp(srcUv + blurVec * 0.68, 0.001, 0.999)).rgb * 0.12;
        acc += texture2D(uTexSampler, clamp(srcUv - blurVec * 0.68, 0.001, 0.999)).rgb * 0.12;
        acc += texture2D(uTexSampler, clamp(srcUv + blurVec, 0.001, 0.999)).rgb * 0.08;
        acc += texture2D(uTexSampler, clamp(srcUv - blurVec, 0.001, 0.999)).rgb * 0.08;
        return acc;
    }

    void main() {
        vec2 uv = vTexSamplingCoord;
        vec3 bg = sampleWallpaper(uv);

        float pad = clamp(uPadding, 0.0, 0.28);
        vec2 frameHalfPx = uOutSize * (0.5 - pad);
        vec2 pixelCentered = (uv - vec2(0.5)) * uOutSize;
        float radius = min(uCornerPx, min(frameHalfPx.x, frameHalfPx.y) * 0.95);

        // Soft studio drop shadow slightly offset downwards in GL space (-Y)
        vec2 shadowOffsetPx = vec2(0.0, uOutSize.y * 0.018 * uShadowElevation);
        float shadowDist = roundedBoxSdf(pixelCentered + shadowOffsetPx, frameHalfPx, radius);
        float shadowSpread = max(12.0, min(uOutSize.x, uOutSize.y) * 0.075 * uShadowElevation);
        float shadowAlpha = (1.0 - smoothstep(-2.0, shadowSpread, shadowDist)) * 0.56 * uShadowElevation;
        vec3 composited = mix(bg, vec3(0.02, 0.03, 0.05), clamp(shadowAlpha, 0.0, 0.65));

        float dist = roundedBoxSdf(pixelCentered, frameHalfPx, radius);
        float insideMask = 1.0 - smoothstep(-1.2, 1.2, dist);

        if (insideMask > 0.002) {
            vec2 frameUv = (uv - vec2(pad)) / max(1.0 - 2.0 * pad, 0.1);
            vec3 videoColor = sampleScreenVideo(frameUv);

            // Subtle frosted glass bezel rim along the inside edge of the rounded frame
            if (uShowBezel > 0.5) {
                float rimWidth = max(2.0, min(uOutSize.x, uOutSize.y) * 0.0038);
                float bezelMask = smoothstep(-rimWidth * 1.6, -rimWidth * 0.2, dist) * insideMask;
                videoColor = mix(videoColor, vec3(0.92, 0.96, 1.0), bezelMask * 0.32);
            }
            composited = mix(composited, videoColor, insideMask);
        }

        gl_FragColor = vec4(composited, 1.0);
    }
"""
