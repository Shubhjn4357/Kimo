package com.kimo.feature.camera.effects

import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.GLUtils
import android.opengl.Matrix
import android.os.Handler
import android.os.HandlerThread
import android.os.Process
import android.os.SystemClock
import android.util.Log
import android.view.Surface
import androidx.camera.core.CameraEffect
import androidx.camera.core.SurfaceOutput
import androidx.camera.core.SurfaceProcessor
import androidx.camera.core.SurfaceRequest
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.util.Consumer
import com.kimo.core.color.ColorGradingEngine
import com.kimo.core.model.ColorGradeSpec
import com.kimo.feature.camera.domain.model.BuiltInGreenScreenBackdrops
import com.kimo.feature.camera.domain.model.CameraCaptureMode
import com.kimo.feature.camera.domain.model.CameraEffectKind
import com.kimo.feature.camera.domain.model.CameraEffectSpec
import com.kimo.feature.camera.domain.model.CameraFilterCatalog
import com.kimo.feature.camera.domain.model.CameraFilterPreset
import com.kimo.feature.camera.domain.model.GreenScreenConfig
import com.kimo.feature.camera.domain.model.RetouchConfig
import com.kimo.feature.camera.domain.model.StudioPortraitMode
import com.kimo.feature.camera.sensors.HorizonRollTrack
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Immutable snapshot of all GPU shader parameters for zero-copy live camera preview rendering.
 * Updated atomically from UI state without ever rebinding CameraX or stalling the UI thread.
 */
data class LiveCameraRenderParams(
    val applyColorMatrix: Boolean = false,
    val rowR: FloatArray = floatArrayOf(1f, 0f, 0f, 0f),
    val rowG: FloatArray = floatArrayOf(0f, 1f, 0f, 0f),
    val rowB: FloatArray = floatArrayOf(0f, 0f, 1f, 0f),
    val skinSmooth: Float = 0f,
    val blurRadius: Float = 0f,
    val radialDepthBlur: Boolean = false,
    val glowIntensity: Float = 0f,
    val vignetteStrength: Float = 0f,
    val grainIntensity: Float = 0f,
    val studioSpotlightActive: Boolean = false,
    val studioSpotlightFalloff: Float = 0f,
    val studioHighKey: Boolean = false,
    val chromaEnabled: Boolean = false,
    val smartCutoutMode: Boolean = false,
    val keyR: Float = 0f,
    val keyG: Float = 0.82f,
    val keyB: Float = 0.22f,
    val chromaThreshold: Float = 0.36f,
    val chromaSoftness: Float = 0.14f,
    val chromaSpill: Float = 0.45f,
    val bgTopR: Float = 0f,
    val bgTopG: Float = 0.69f,
    val bgTopB: Float = 0.25f,
    val bgBotR: Float = 0f,
    val bgBotG: Float = 0.69f,
    val bgBotB: Float = 0.25f,
    val bgScale: Float = 1f,
    val bgOffsetX: Float = 0f,
    val bgOffsetY: Float = 0f,
    val subjectScale: Float = 1f,
    val subjectOffsetX: Float = 0f,
    val subjectOffsetY: Float = 0f
) {
    /**
     * True when NO filter, retouch, blur, studio lighting, glow, vignette, grain, or chroma key
     * is active — activates the 1-instruction OES passthrough shader (~0.2ms/frame on mobile GPUs).
     */
    val isIdentity: Boolean
        get() = !applyColorMatrix &&
            skinSmooth <= 0.01f &&
            blurRadius <= 0.01f &&
            glowIntensity <= 0.01f &&
            vignetteStrength <= 0.02f &&
            grainIntensity <= 0.02f &&
            !studioSpotlightActive &&
            !chromaEnabled &&
            abs(subjectScale - 1f) <= 0.005f &&
            abs(subjectOffsetX) <= 0.001f &&
            abs(subjectOffsetY) <= 0.001f

    companion object {
        val IDENTITY = LiveCameraRenderParams()

        /**
         * Builds the single-pass GPU render parameter snapshot from current camera state.
         * Guarantees [isIdentity] == true in default unfiltered camera mode.
         */
        fun fromCameraState(
            activeGrade: ColorGradeSpec?,
            activeFilter: CameraFilterPreset,
            filterIntensity: Float,
            retouch: RetouchConfig,
            activeEffect: CameraEffectSpec,
            captureMode: CameraCaptureMode,
            studioPortraitMode: StudioPortraitMode,
            studioBlurIntensity: Float,
            greenScreen: GreenScreenConfig,
            useNeuralPersonCutout: Boolean
        ): LiveCameraRenderParams {
            val hasGrade = activeGrade != null
            val rowR = FloatArray(4)
            val rowG = FloatArray(4)
            val rowB = FloatArray(4)
            if (hasGrade) {
                val m = ColorGradingEngine.computeColorMatrixArray(activeGrade)
                rowR[0] = m[0]; rowR[1] = m[1]; rowR[2] = m[2]; rowR[3] = m[4] / 255f
                rowG[0] = m[5]; rowG[1] = m[6]; rowG[2] = m[7]; rowG[3] = m[9] / 255f
                rowB[0] = m[10]; rowB[1] = m[11]; rowB[2] = m[12]; rowB[3] = m[14] / 255f
            } else {
                rowR[0] = 1f; rowG[1] = 1f; rowB[2] = 1f
            }

            val isStudio = captureMode == CameraCaptureMode.STUDIO
            val fi = if (activeFilter.id == CameraFilterCatalog.NONE.id) 0f else filterIntensity.coerceIn(0f, 1f)
            val effectActive = activeEffect.enabled && activeEffect.kind != CameraEffectKind.NONE && activeEffect.intensity > 0.01f

            val vignette = (
                activeFilter.vignette * fi +
                    if (effectActive && activeEffect.kind == CameraEffectKind.SOFT_VIGNETTE) activeEffect.intensity * 0.55f else 0f
                ).coerceIn(0f, 0.85f)

            val glow = if (effectActive && activeEffect.kind == CameraEffectKind.GLOW_HALATION) {
                activeEffect.intensity.coerceIn(0f, 1f)
            } else 0f

            val grain = if (effectActive && activeEffect.kind == CameraEffectKind.SUBTLE_GRAIN) {
                activeEffect.intensity.coerceIn(0f, 1f)
            } else 0f

            val skinSmooth = if (retouch.enabled && retouch.skinSmoothing > 0.02f) {
                retouch.skinSmoothing.coerceIn(0f, 1f)
            } else 0f

            val (blurNorm, radialBlur) = when {
                effectActive && activeEffect.kind == CameraEffectKind.BG_BLUR ->
                    activeEffect.intensity.coerceIn(0.1f, 1f) to false
                isStudio && studioBlurIntensity > 0.12f ->
                    (studioBlurIntensity * 0.72f).coerceIn(0f, 0.85f) to true
                else -> 0f to false
            }

            val studioSpotlight = isStudio && (studioPortraitMode.spotlightFalloff > 0.02f || studioBlurIntensity > 0.12f)
            val studioFalloff = if (studioSpotlight) {
                (studioPortraitMode.spotlightFalloff + studioBlurIntensity * 0.22f).coerceIn(0.10f, 0.92f)
            } else 0f

            val chromaOn = greenScreen.enabled && !useNeuralPersonCutout
            val smartCutout = chromaOn && greenScreen.useOfflinePersonSegmentation
            val (keyR, keyG, keyB) = greenScreen.effectiveKeyRgb()
            val preset = BuiltInGreenScreenBackdrops.byId(greenScreen.backdropPresetId)
            val topHex = greenScreen.customBackdropColorHex ?: preset.topHex
            val botHex = greenScreen.customBackdropColorHex ?: preset.bottomHex

            return LiveCameraRenderParams(
                applyColorMatrix = hasGrade,
                rowR = rowR,
                rowG = rowG,
                rowB = rowB,
                skinSmooth = skinSmooth,
                blurRadius = blurNorm,
                radialDepthBlur = radialBlur,
                glowIntensity = glow,
                vignetteStrength = vignette,
                grainIntensity = grain,
                studioSpotlightActive = studioSpotlight,
                studioSpotlightFalloff = studioFalloff,
                studioHighKey = isStudio && studioPortraitMode.highKey,
                chromaEnabled = chromaOn,
                smartCutoutMode = smartCutout,
                keyR = keyR,
                keyG = keyG,
                keyB = keyB,
                chromaThreshold = greenScreen.threshold.coerceIn(0.05f, 0.85f),
                chromaSoftness = greenScreen.edgeSoftness.coerceIn(0.01f, 0.45f),
                chromaSpill = greenScreen.spillSuppression.coerceIn(0f, 1f),
                bgTopR = ((topHex shr 16) and 0xFF) / 255f,
                bgTopG = ((topHex shr 8) and 0xFF) / 255f,
                bgTopB = (topHex and 0xFF) / 255f,
                bgBotR = ((botHex shr 16) and 0xFF) / 255f,
                bgBotG = ((botHex shr 8) and 0xFF) / 255f,
                bgBotB = (botHex and 0xFF) / 255f,
                bgScale = greenScreen.backgroundScale.coerceIn(0.5f, 2.5f),
                bgOffsetX = greenScreen.backgroundOffsetX,
                bgOffsetY = greenScreen.backgroundOffsetY,
                subjectScale = if (greenScreen.enabled) greenScreen.subjectScale.coerceIn(0.5f, 2.2f) else 1f,
                subjectOffsetX = if (greenScreen.enabled) greenScreen.subjectOffsetX else 0f,
                subjectOffsetY = if (greenScreen.enabled) greenScreen.subjectOffsetY else 0f
            )
        }
    }
}

/**
 * Lock-free live motion transform for 60/120Hz Horizon Lock & gyro shake stabilization
 * applied directly on the GPU without recomposing Compose or forcing TextureView.
 */
data class LiveCameraMotionTransform(
    val horizonLockEnabled: Boolean = false,
    val rollDegrees: Float = 0f,
    val shakeOffsetX: Float = 0f,
    val shakeOffsetY: Float = 0f
) {
    val hasTransform: Boolean
        get() = horizonLockEnabled && (abs(rollDegrees) > 0.08f || abs(shakeOffsetX) > 0.0005f || abs(shakeOffsetY) > 0.0005f)

    companion object {
        val IDENTITY = LiveCameraMotionTransform()
    }
}

/**
 * CameraX [CameraEffect] wrapper binding [CameraLiveGlSurfaceProcessor] to the live PREVIEW pipeline.
 */
class LivePreviewGlCameraEffect(
    executor: Executor,
    surfaceProcessor: SurfaceProcessor,
    errorListener: Consumer<Throwable>
) : CameraEffect(PREVIEW, executor, surfaceProcessor, errorListener)

/**
 * Zero-copy OpenGL ES 2.0 CameraX [SurfaceProcessor] modeled after flagship OEM camera engines
 * (Nothing Camera / Pixel Camera):
 *
 * 1. Camera ISP writes YUV directly into an external OES GPU texture ([GLES11Ext.GL_TEXTURE_EXTERNAL_OES])
 *    on a dedicated high-priority display GL thread ([HandlerThread] at [Process.THREAD_PRIORITY_DISPLAY]).
 * 2. Renders directly into hardware [android.view.SurfaceView] (`PreviewView.ImplementationMode.PERFORMANCE`)
 *    with 0 UI-thread involvement, 0 TextureView blending overhead, and 0 stacked RenderEffects.
 * 3. Uses a 1-instruction passthrough shader when idle (no filter/retouch/studio/chroma active),
 *    and fuses color grading, Studio portrait lighting/bokeh, retouch skin smoothing, vignette,
 *    film grain, Horizon Lock rotation, and Green Screen Chroma Key (gradient, photo, OR live video!)
 *    into a single GPU pass when active.
 * 4. Samples tiny 128x160 live filter thumbnails asynchronously on the GL thread via an offscreen FBO
 *    at ~4.5fps when filter/effects trays are open — eliminating blocking `PreviewView.getBitmap()` stalls.
 */
class CameraLiveGlSurfaceProcessor : SurfaceProcessor {

    companion object {
        private const val TAG = "KimoCameraLiveGL"
        private const val TILE_WIDTH = 72
        private const val TILE_HEIGHT = 90
        private const val MATTE_WIDTH = 160
        private const val MATTE_HEIGHT = 284

        private val FULLSCREEN_QUAD_POS = floatArrayOf(
            -1f, -1f,
            1f, -1f,
            -1f, 1f,
            1f, 1f
        )
        private val FULLSCREEN_QUAD_UV = floatArrayOf(
            0f, 0f,
            1f, 0f,
            0f, 1f,
            1f, 1f
        )

        private const val VERTEX_SHADER = """
            attribute vec2 aPosition;
            attribute vec2 aTexCoord;
            uniform mat4 uTexMatrix;
            varying vec2 vQuadUv;
            varying vec2 vCamUv;
            void main() {
                gl_Position = vec4(aPosition, 0.0, 1.0);
                vQuadUv = aTexCoord;
                vCamUv = (uTexMatrix * vec4(aTexCoord, 0.0, 1.0)).xy;
            }
        """

        // Ultra-minimal 1-instruction passthrough shader used whenever no effect/filter/transform is active.
        private const val PASSTHROUGH_FRAGMENT_SHADER = """
            #extension GL_OES_EGL_image_external : require
            precision mediump float;
            uniform samplerExternalOES uTexSampler;
            varying vec2 vCamUv;
            void main() {
                gl_FragColor = texture2D(uTexSampler, vCamUv);
            }
        """

        // Pure-GPU zero-AI Smart Subject Cutout matte generator with temporal EMA smoothing.
        // Works instantaneously in any room via perimeter background color modeling + skin/portrait prior,
        // and upgrades to shadow-invariant Difference Matting when the user locks an empty background plate.
        private const val MATTE_FRAGMENT_SHADER = """
            #extension GL_OES_EGL_image_external : require
            precision mediump float;

            uniform samplerExternalOES uTexSampler;
            uniform sampler2D uPrevMaskSampler;
            uniform sampler2D uBgPlateSampler;
            uniform mat4 uTexMatrix;
            uniform float uHasBgPlate;
            uniform float uMaskInit;
            uniform float uThreshold;
            uniform float uSoftness;

            varying vec2 vQuadUv;
            varying vec2 vCamUv;

            vec2 rgbToCbCr(vec3 rgb) {
                float cb = -0.168736 * rgb.r - 0.331264 * rgb.g + 0.5 * rgb.b;
                float cr = 0.5 * rgb.r - 0.418688 * rgb.g - 0.081312 * rgb.b;
                return vec2(cb, cr);
            }

            vec3 sampleCam(vec2 uv) {
                vec2 cUv = (uTexMatrix * vec4(clamp(uv, vec2(0.01), vec2(0.99)), 0.0, 1.0)).xy;
                return max(texture2D(uTexSampler, cUv).rgb, vec3(0.0));
            }

            float colorDist(vec3 a, vec3 b) {
                vec2 ca = rgbToCbCr(a);
                vec2 cb = rgbToCbCr(b);
                float chromaD = distance(ca, cb) * 2.15;
                float lumaA = dot(a, vec3(0.299, 0.587, 0.114));
                float lumaB = dot(b, vec3(0.299, 0.587, 0.114));
                float lumaD = abs(lumaA - lumaB) * 0.52;
                float rgbD = length(a - b) * 0.42;
                return max(chromaD + lumaD * 0.55, rgbD);
            }

            void main() {
                vec3 rgb = max(texture2D(uTexSampler, vCamUv).rgb, vec3(0.0));
                // 5-tap denoised camera sample for smooth noise-free matte boundaries
                vec2 stepUv = vec2(1.0 / 160.0, 1.0 / 284.0) * 1.4;
                vec3 smoothRgb = (
                    rgb * 0.40 +
                    sampleCam(vQuadUv + vec2(stepUv.x, 0.0)) * 0.15 +
                    sampleCam(vQuadUv - vec2(stepUv.x, 0.0)) * 0.15 +
                    sampleCam(vQuadUv + vec2(0.0, stepUv.y)) * 0.15 +
                    sampleCam(vQuadUv - vec2(0.0, stepUv.y)) * 0.15
                );

                float rawAlpha = 0.0;
                float soft = max(uSoftness, 0.06);

                if (uHasBgPlate > 0.5) {
                    vec3 plate = texture2D(uBgPlateSampler, vQuadUv).rgb;
                    float d = colorDist(smoothRgb, plate);
                    float thresh = mix(0.09, 0.36, uThreshold);
                    rawAlpha = smoothstep(thresh, thresh + soft * 0.65, d);
                } else {
                    // Perimeter background model (8 border taps around top/left/right margins)
                    vec3 b0 = sampleCam(vec2(0.04, 0.94));
                    vec3 b1 = sampleCam(vec2(0.50, 0.96));
                    vec3 b2 = sampleCam(vec2(0.96, 0.94));
                    vec3 b3 = sampleCam(vec2(0.04, 0.72));
                    vec3 b4 = sampleCam(vec2(0.96, 0.72));
                    vec3 b5 = sampleCam(vec2(0.04, 0.46));
                    vec3 b6 = sampleCam(vec2(0.96, 0.46));
                    vec3 b7 = sampleCam(vec2(0.05, 0.20));
                    vec3 b8 = sampleCam(vec2(0.95, 0.20));

                    float minD = colorDist(smoothRgb, b0);
                    minD = min(minD, colorDist(smoothRgb, b1));
                    minD = min(minD, colorDist(smoothRgb, b2));
                    minD = min(minD, colorDist(smoothRgb, b3));
                    minD = min(minD, colorDist(smoothRgb, b4));
                    minD = min(minD, colorDist(smoothRgb, b5));
                    minD = min(minD, colorDist(smoothRgb, b6));
                    minD = min(minD, colorDist(smoothRgb, b7));
                    minD = min(minD, colorDist(smoothRgb, b8));

                    // Soft head-and-shoulders foreground silhouette prior (OpenGL Y=0 bottom, Y=1 top)
                    vec2 headDelta = (vQuadUv - vec2(0.50, 0.60)) / vec2(0.24, 0.26);
                    float headPrior = 1.0 - smoothstep(0.65, 1.38, length(headDelta));
                    vec2 torsoDelta = (vQuadUv - vec2(0.50, 0.14)) / vec2(0.44, 0.42);
                    float torsoPrior = 1.0 - smoothstep(0.72, 1.35, length(torsoDelta));
                    float spatialPrior = max(headPrior, torsoPrior);

                    // Smooth skin-tone likelihood in YCbCr space to protect faces & hands
                    vec2 cbcr = rgbToCbCr(smoothRgb);
                    float skinCb = 1.0 - smoothstep(0.06, 0.17, abs(cbcr.x + 0.085));
                    float skinCr = 1.0 - smoothstep(0.06, 0.17, abs(cbcr.y - 0.145));
                    float luma = dot(smoothRgb, vec3(0.299, 0.587, 0.114));
                    float skinScore = skinCb * skinCr * smoothstep(0.12, 0.28, luma) * smoothstep(0.97, 0.84, luma);

                    // Clear outer frame border suppression so background walls stay clean
                    float borderX = smoothstep(0.02, 0.14, vQuadUv.x) * smoothstep(0.02, 0.14, 1.0 - vQuadUv.x);
                    float borderTop = smoothstep(0.02, 0.12, 1.0 - vQuadUv.y);
                    float interior = borderX * borderTop;

                    float baseThresh = mix(0.11, 0.40, uThreshold);
                    float adaptiveThresh = baseThresh * mix(1.28, 0.62, spatialPrior) * mix(1.0, 0.65, skinScore);
                    float colorFg = smoothstep(adaptiveThresh, adaptiveThresh + soft * 0.72, minD);

                    float combined = max(colorFg * mix(0.32, 1.0, interior), skinScore * spatialPrior * 0.92);
                    // Clean outer corners & top edge
                    rawAlpha = clamp(combined * smoothstep(0.0, 0.06, min(vQuadUv.x, 1.0 - vQuadUv.x) + (1.0 - vQuadUv.y) * 0.25), 0.0, 1.0);
                }

                float finalAlpha = rawAlpha;
                if (uMaskInit > 0.5) {
                    float prev = texture2D(uPrevMaskSampler, vQuadUv).r;
                    // Adaptive temporal EMA: fast response on real motion, silky-smooth stabilization on edges
                    float diff = abs(rawAlpha - prev);
                    float temporalWeight = mix(0.48, 0.14, smoothstep(0.18, 0.55, diff));
                    finalAlpha = mix(rawAlpha, prev, temporalWeight);
                }

                gl_FragColor = vec4(finalAlpha, finalAlpha, finalAlpha, 1.0);
            }
        """

        // Single-pass unified flagship live camera shader (Color Matrix + Retouch + Studio Portrait + Glow + Vignette + Grain + Smart Cutout / Chroma Key + Horizon Lock)
        private const val UNIFIED_FRAGMENT_SHADER = """
            #extension GL_OES_EGL_image_external : require
            precision mediump float;

            uniform samplerExternalOES uTexSampler;
            uniform sampler2D uBgPhotoSampler;
            uniform samplerExternalOES uBgVideoSampler;
            uniform sampler2D uMatteSampler;
            uniform mat4 uTexMatrix;
            uniform mat4 uBgVideoMatrix;

            uniform float uHasMotion;
            uniform float uRollCos;
            uniform float uRollSin;
            uniform float uTotalScale;
            uniform float uAspect;
            uniform vec2 uCombinedOffset;

            uniform float uApplyMatrix;
            uniform vec4 uRowR;
            uniform vec4 uRowG;
            uniform vec4 uRowB;

            uniform float uSkinSmooth;
            uniform float uBlurRadius;
            uniform float uRadialDepthBlur;
            uniform float uGlow;
            uniform float uVignette;
            uniform float uGrain;
            uniform float uGrainSeed;

            uniform float uStudioSpotlight;
            uniform float uStudioFalloff;
            uniform float uStudioHighKey;

            uniform float uChromaEnabled;
            uniform float uSmartCutout;
            uniform vec3 uKeyColor;
            uniform float uChromaThreshold;
            uniform float uChromaSoftness;
            uniform float uChromaSpill;
            uniform float uBgMode; // 0 = gradient/solid, 1 = photo, 2 = video
            uniform vec3 uBgTopColor;
            uniform vec3 uBgBotColor;
            uniform float uBgScale;
            uniform vec2 uBgOffset;

            varying vec2 vQuadUv;
            varying vec2 vCamUv;

            vec2 rgbToCbCr(vec3 rgb) {
                float cb = -0.168736 * rgb.r - 0.331264 * rgb.g + 0.5 * rgb.b;
                float cr = 0.5 * rgb.r - 0.418688 * rgb.g - 0.081312 * rgb.b;
                return vec2(cb, cr);
            }

            float fastHash(vec2 p) {
                vec3 p3 = fract(vec3(p.xyx) * 0.1031);
                p3 += dot(p3, p3.yzx + 33.33);
                return fract((p3.x + p3.y) * p3.z);
            }

            void main() {
                vec2 quadUv = vQuadUv;
                vec2 camUv = vCamUv;
                float inBounds = 1.0;

                if (uHasMotion > 0.5) {
                    vec2 centered = (quadUv - vec2(0.5) - uCombinedOffset) / max(uTotalScale, 0.5);
                    vec2 metric = vec2(centered.x * uAspect, centered.y);
                    vec2 rot = vec2(
                        metric.x * uRollCos - metric.y * uRollSin,
                        metric.x * uRollSin + metric.y * uRollCos
                    );
                    vec2 warped = vec2(rot.x / max(uAspect, 0.1), rot.y) + vec2(0.5);
                    inBounds = step(0.0, warped.x) * step(warped.x, 1.0) * step(0.0, warped.y) * step(warped.y, 1.0);
                    camUv = (uTexMatrix * vec4(clamp(warped, vec2(0.0), vec2(1.0)), 0.0, 1.0)).xy;
                }

                vec4 baseSample = texture2D(uTexSampler, camUv);
                vec3 rgb = max(baseSample.rgb, vec3(0.0));

                // 1. Optional single-pass 5-tap blur (Studio radial depth bokeh OR BG Blur)
                if (uBlurRadius > 0.01) {
                    float blurWeight = uBlurRadius;
                    if (uRadialDepthBlur > 0.5) {
                        vec2 focusCenter = vec2(0.5, 0.56);
                        float dFocus = distance(quadUv, focusCenter);
                        blurWeight *= smoothstep(0.18, 0.62, dFocus);
                    }
                    if (blurWeight > 0.015) {
                        float stepDist = blurWeight * 0.0075;
                        vec3 blurSum = rgb * 0.24
                            + texture2D(uTexSampler, camUv + vec2(stepDist, stepDist)).rgb * 0.19
                            + texture2D(uTexSampler, camUv + vec2(-stepDist, stepDist)).rgb * 0.19
                            + texture2D(uTexSampler, camUv + vec2(stepDist, -stepDist)).rgb * 0.19
                            + texture2D(uTexSampler, camUv + vec2(-stepDist, -stepDist)).rgb * 0.19;
                        rgb = mix(rgb, blurSum, clamp(blurWeight * 1.15, 0.0, 1.0));
                    }
                }

                // 2. Optional edge-preserving skin smoothing (Retouch)
                if (uSkinSmooth > 0.01) {
                    float s = 0.0026;
                    vec3 avg = (
                        texture2D(uTexSampler, camUv + vec2(s, 0.0)).rgb +
                        texture2D(uTexSampler, camUv - vec2(s, 0.0)).rgb +
                        texture2D(uTexSampler, camUv + vec2(0.0, s)).rgb +
                        texture2D(uTexSampler, camUv - vec2(0.0, s)).rgb
                    ) * 0.25;
                    float edgeDiff = length(rgb - avg);
                    float skinLike = smoothstep(0.02, 0.14, rgb.r - rgb.b);
                    float w = clamp(1.0 - edgeDiff * 6.0, 0.0, 1.0) * skinLike * uSkinSmooth * 0.55;
                    rgb = mix(rgb, avg, w);
                }

                // 3. Optional Green Screen Subject Cutout (Pure-GPU Smart Cutout OR YCbCr Chroma Key)
                float chromaMask = 1.0;
                if (uChromaEnabled > 0.5) {
                    if (uSmartCutout > 0.5) {
                        // Sample temporally smoothed quarter-res matte with 5-tap micro-feathering for silky edges
                        vec2 matteUv = quadUv;
                        if (uHasMotion > 0.5) {
                            vec2 centeredM = (quadUv - vec2(0.5) - uCombinedOffset) / max(uTotalScale, 0.5);
                            vec2 metricM = vec2(centeredM.x * uAspect, centeredM.y);
                            vec2 rotM = vec2(
                                metricM.x * uRollCos - metricM.y * uRollSin,
                                metricM.x * uRollSin + metricM.y * uRollCos
                            );
                            matteUv = clamp(vec2(rotM.x / max(uAspect, 0.1), rotM.y) + vec2(0.5), vec2(0.0), vec2(1.0));
                        }
                        vec2 fStep = vec2(1.0 / 160.0, 1.0 / 284.0) * (0.75 + uChromaSoftness * 2.2);
                        float m0 = texture2D(uMatteSampler, matteUv).r;
                        float m1 = texture2D(uMatteSampler, clamp(matteUv + vec2(fStep.x, 0.0), vec2(0.0), vec2(1.0))).r;
                        float m2 = texture2D(uMatteSampler, clamp(matteUv - vec2(fStep.x, 0.0), vec2(0.0), vec2(1.0))).r;
                        float m3 = texture2D(uMatteSampler, clamp(matteUv + vec2(0.0, fStep.y), vec2(0.0), vec2(1.0))).r;
                        float m4 = texture2D(uMatteSampler, clamp(matteUv - vec2(0.0, fStep.y), vec2(0.0), vec2(1.0))).r;
                        float mAvg = m0 * 0.44 + (m1 + m2 + m3 + m4) * 0.14;
                        float edgeW = clamp(0.10 + uChromaSoftness * 0.45, 0.08, 0.32);
                        chromaMask = smoothstep(0.42 - edgeW, 0.52 + edgeW, mAvg) * inBounds;
                    } else {
                        vec2 fgChroma = rgbToCbCr(rgb);
                        vec2 keyChroma = rgbToCbCr(uKeyColor);
                        float dist = distance(fgChroma, keyChroma);
                        chromaMask = smoothstep(uChromaThreshold, uChromaThreshold + uChromaSoftness, dist) * inBounds;
                        vec3 keyNorm = normalize(max(uKeyColor, vec3(0.001)));
                        float keyDom = max(0.0, dot(rgb, keyNorm) - max(rgb.r, min(rgb.g, rgb.b)));
                        float keyLuma = dot(rgb, vec3(0.299, 0.587, 0.114));
                        rgb = mix(rgb, vec3(keyLuma), keyDom * uChromaSpill * (1.0 - chromaMask * 0.6));
                    }
                }

                // 4. Unified Filter / Retouch / Effect / Studio 3x4 color matrix
                if (uApplyMatrix > 0.5) {
                    rgb = vec3(
                        dot(rgb, uRowR.xyz) + uRowR.w,
                        dot(rgb, uRowG.xyz) + uRowG.w,
                        dot(rgb, uRowB.xyz) + uRowB.w
                    );
                }

                // 5. Optional halation glow
                if (uGlow > 0.01) {
                    float luma = dot(rgb, vec3(0.2126, 0.7152, 0.0722));
                    float bright = smoothstep(0.62, 1.0, luma);
                    rgb += vec3(1.0, 0.88, 0.76) * bright * uGlow * 0.20;
                }

                // 6. Composite Green Screen backdrop directly on GPU (gradient, photo, or live video OES)
                if (uChromaEnabled > 0.5) {
                    vec2 bgUv = clamp((quadUv - vec2(0.5)) / max(uBgScale, 0.5) + vec2(0.5) - uBgOffset, vec2(0.0), vec2(1.0));
                    vec3 bgCol;
                    if (uBgMode > 1.5) {
                        vec2 vidUv = (uBgVideoMatrix * vec4(bgUv, 0.0, 1.0)).xy;
                        bgCol = texture2D(uBgVideoSampler, clamp(vidUv, vec2(0.0), vec2(1.0))).rgb;
                    } else if (uBgMode > 0.5) {
                        bgCol = texture2D(uBgPhotoSampler, vec2(bgUv.x, 1.0 - bgUv.y)).rgb;
                    } else {
                        bgCol = mix(uBgBotColor, uBgTopColor, quadUv.y);
                    }
                    rgb = mix(bgCol, clamp(rgb, 0.0, 1.0), chromaMask);
                }

                // 7. Studio Portrait radial spotlight / high-key lighting falloff (0 Compose Canvas overdraw!)
                if (uStudioSpotlight > 0.5) {
                    vec2 spotCenter = vec2(0.5, 0.58);
                    float d = distance(quadUv, spotCenter) / 0.72;
                    float fall = smoothstep(0.25, 1.05, d);
                    if (uStudioHighKey > 0.5) {
                        float alpha = clamp(fall * uStudioFalloff * 0.65, 0.0, 0.55);
                        rgb = mix(rgb, vec3(1.0), alpha);
                    } else {
                        float alpha = clamp(fall * uStudioFalloff, 0.0, 0.92);
                        rgb *= (1.0 - alpha);
                    }
                }

                // 8. Optical cinema vignette
                if (uVignette > 0.01) {
                    float dv = distance(quadUv, vec2(0.5));
                    float v = smoothstep(0.36, 0.88, dv);
                    rgb *= (1.0 - v * uVignette);
                }

                // 9. Procedural animated GPU film grain (replaces 220-circle Compose Canvas loop)
                if (uGrain > 0.01) {
                    float n = fastHash(quadUv * vec2(420.0, 740.0) + vec2(uGrainSeed, uGrainSeed * 1.37)) - 0.5;
                    rgb += vec3(n * uGrain * 0.14);
                }

                gl_FragColor = vec4(clamp(rgb, 0.0, 1.0), 1.0);
            }
        """
    }

    private var glThread: HandlerThread? = null
    private var glHandler: Handler? = null
    private val mainHandler = Handler(android.os.Looper.getMainLooper())
    private val released = AtomicBoolean(false)

    val executor: Executor = Executor { runnable ->
        ensureThreadStarted()
        val h = glHandler
        if (h != null && !released.get()) {
            h.post(runnable)
        }
    }

    @Volatile
    private var currentParams: LiveCameraRenderParams = LiveCameraRenderParams.IDENTITY

    @Volatile
    private var currentMotion: LiveCameraMotionTransform = LiveCameraMotionTransform.IDENTITY

    @Volatile
    private var tileSamplingEnabled: Boolean = false

    @Volatile
    private var tileCallback: ((ImageBitmap) -> Unit)? = null

    @Volatile
    private var tileSnapshotCaptured: Boolean = false

    @Volatile
    private var recordingActive: Boolean = false

    @Volatile
    private var effectErrorCallback: ((Throwable) -> Unit)? = null

    // EGL / GL state — accessed exclusively on glThread (nullable for safe lifecycle + JVM tests)
    private var eglDisplay: EGLDisplay? = null
    private var eglContext: EGLContext? = null
    private var eglConfig: EGLConfig? = null
    private var pbufferSurface: EGLSurface? = null
    private var outputEglSurface: EGLSurface? = null
    private var activeSurfaceOutput: SurfaceOutput? = null
    private var outputWidth: Int = 1
    private var outputHeight: Int = 1

    private var cameraTexId: Int = 0
    private var inputSurfaceTexture: SurfaceTexture? = null
    private var inputSurface: Surface? = null

    // Green screen photo backdrop (GL_TEXTURE_2D)
    private var bgPhotoTexId: Int = 0
    private var hasBgPhoto: Boolean = false

    // Green screen live video backdrop (second GL_TEXTURE_EXTERNAL_OES fed directly by ExoPlayer!)
    private var bgVideoTexId: Int = 0
    private var bgVideoSurfaceTexture: SurfaceTexture? = null
    private var bgVideoSurface: Surface? = null
    private var hasBgVideo: Boolean = false
    private val bgVideoMatrix = FloatArray(16).apply { Matrix.setIdentityM(this, 0) }
    private var bgVideoFrameDirty: Boolean = false

    // Quarter-res ping-pong temporal EMA matte FBOs + optional locked empty-room background plate FBO
    private val maskFboIds = IntArray(2)
    private val maskTexIds = IntArray(2)
    private var maskPingPong: Int = 0
    private var maskInitialized: Boolean = false
    private var bgPlateFboId: Int = 0
    private var bgPlateTexId: Int = 0
    @Volatile
    private var hasBgPlate: Boolean = false
    @Volatile
    private var pendingCaptureBgPlate: Boolean = false

    // Tiny 72x90 FBO + 2-slot pooled bitmaps for zero-churn one-shot filter thumbnail readback on GL thread
    private var tileFboId: Int = 0
    private var tileFboTexId: Int = 0
    private var tileReadBuffer: ByteBuffer? = null
    private var tileIntPixels: IntArray? = null
    private val tileBitmapPool: Array<Bitmap?> = arrayOfNulls(2)
    private var tilePoolSlot: Int = 0

    private var passthroughProgram: Int = 0
    private var unifiedProgram: Int = 0
    private var matteProgram: Int = 0
    private val quadPosBuf: FloatBuffer = createFloatBuffer(FULLSCREEN_QUAD_POS)
    private val quadUvBuf: FloatBuffer = createFloatBuffer(FULLSCREEN_QUAD_UV)
    private val stMatrix = FloatArray(16).apply { Matrix.setIdentityM(this, 0) }
    private val texMatrix = FloatArray(16).apply { Matrix.setIdentityM(this, 0) }
    private var frameCounter: Int = 0

    // Cached uniform & attribute locations (zero per-frame glGetUniformLocation calls!)
    private var ptPosLoc = -1
    private var ptUvLoc = -1
    private var ptTexMatLoc = -1
    private var ptSamplerLoc = -1

    private var matPosLoc = -1
    private var matUvLoc = -1
    private var matTexMatLoc = -1
    private var matSamplerLoc = -1
    private var matPrevMaskLoc = -1
    private var matBgPlateLoc = -1
    private var matHasBgPlateLoc = -1
    private var matMaskInitLoc = -1
    private var matThresholdLoc = -1
    private var matSoftnessLoc = -1

    private var uniPosLoc = -1
    private var uniUvLoc = -1
    private var uniTexMatLoc = -1
    private var uniBgVidMatLoc = -1
    private var uniSamplerLoc = -1
    private var uniBgPhotoLoc = -1
    private var uniBgVideoLoc = -1
    private var uniMatteSamplerLoc = -1
    private var uniHasMotionLoc = -1
    private var uniRollCosLoc = -1
    private var uniRollSinLoc = -1
    private var uniTotalScaleLoc = -1
    private var uniAspectLoc = -1
    private var uniCombinedOffsetLoc = -1
    private var uniApplyMatrixLoc = -1
    private var uniRowRLoc = -1
    private var uniRowGLoc = -1
    private var uniRowBLoc = -1
    private var uniSkinSmoothLoc = -1
    private var uniBlurRadiusLoc = -1
    private var uniRadialDepthBlurLoc = -1
    private var uniGlowLoc = -1
    private var uniVignetteLoc = -1
    private var uniGrainLoc = -1
    private var uniGrainSeedLoc = -1
    private var uniStudioSpotlightLoc = -1
    private var uniStudioFalloffLoc = -1
    private var uniStudioHighKeyLoc = -1
    private var uniChromaEnabledLoc = -1
    private var uniSmartCutoutLoc = -1
    private var uniKeyColorLoc = -1
    private var uniChromaThresholdLoc = -1
    private var uniChromaSoftnessLoc = -1
    private var uniChromaSpillLoc = -1
    private var uniBgModeLoc = -1
    private var uniBgTopColorLoc = -1
    private var uniBgBotColorLoc = -1
    private var uniBgScaleLoc = -1
    private var uniBgOffsetLoc = -1

    @Synchronized
    private fun ensureThreadStarted() {
        if (released.get()) {
            released.set(false)
        }
        val existing = glThread
        if (existing != null && existing.isAlive && glHandler != null) return
        val thread = HandlerThread("KimoCameraLiveGL", Process.THREAD_PRIORITY_DISPLAY).apply { start() }
        glThread = thread
        glHandler = Handler(thread.looper)
    }

    fun updateRenderParams(params: LiveCameraRenderParams) {
        currentParams = params
    }

    fun updateMotionTransform(
        horizonLockEnabled: Boolean,
        rollDegrees: Float,
        shakeOffsetX: Float,
        shakeOffsetY: Float
    ) {
        currentMotion = if (horizonLockEnabled) {
            LiveCameraMotionTransform(
                horizonLockEnabled = true,
                rollDegrees = rollDegrees,
                shakeOffsetX = shakeOffsetX,
                shakeOffsetY = shakeOffsetY
            )
        } else {
            LiveCameraMotionTransform.IDENTITY
        }
    }

    fun setLiveTileSampling(enabled: Boolean, onTileReady: ((ImageBitmap) -> Unit)?) {
        tileSamplingEnabled = enabled
        tileCallback = if (enabled) onTileReady else null
        tileSnapshotCaptured = false
    }

    /**
     * Captures the next live camera frame into a GPU background-plate FBO (0ms CPU stall)
     * for crisp shadow-invariant Difference Matting in Green Screen Smart Cutout mode.
     */
    fun captureGreenScreenBackgroundPlate() {
        pendingCaptureBgPlate = true
        maskInitialized = false
    }

    /**
     * Clears any locked empty-room background plate and returns Smart Cutout to instant auto mode.
     */
    fun clearGreenScreenBackgroundPlate() {
        pendingCaptureBgPlate = false
        hasBgPlate = false
        maskInitialized = false
    }

    fun setRecordingActive(active: Boolean) {
        recordingActive = active
    }

    /**
     * Uploads a custom Green Screen photo backdrop once on the GL thread (zero per-frame uploads).
     */
    fun setGreenScreenPhotoBackdrop(bitmap: Bitmap?) {
        if (bitmap == null || bitmap.isRecycled) {
            if (!hasBgPhoto && bgPhotoTexId == 0) return
            val h = glHandler ?: return
            h.post { hasBgPhoto = false }
            return
        }
        val copy = runCatching { bitmap.copy(Bitmap.Config.ARGB_8888, false) }.getOrNull() ?: return
        executor.execute {
            if (!ensureEglInitialized()) {
                copy.recycle()
                return@execute
            }
            makeCurrent(pbufferSurface)
            try {
                if (bgPhotoTexId == 0) {
                    val tex = IntArray(1)
                    GLES20.glGenTextures(1, tex, 0)
                    bgPhotoTexId = tex[0]
                    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, bgPhotoTexId)
                    GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
                    GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
                    GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
                    GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
                } else {
                    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, bgPhotoTexId)
                }
                GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, copy, 0)
                hasBgPhoto = true
            } catch (t: Throwable) {
                Log.w(TAG, "Failed uploading green screen photo texture", t)
                hasBgPhoto = false
            } finally {
                copy.recycle()
            }
        }
    }

    /**
     * Provisions a zero-copy GPU [Surface] backed by a secondary OES texture so ExoPlayer can decode
     * looping Green Screen video backdrops directly into the live camera fragment shader.
     */
    fun acquireGreenScreenVideoSurface(onSurfaceReady: (Surface?) -> Unit) {
        executor.execute {
            if (!ensureEglInitialized()) {
                onSurfaceReady(null)
                return@execute
            }
            makeCurrent(pbufferSurface)
            if (bgVideoSurface == null || bgVideoSurface?.isValid != true) {
                releaseBgVideoResources()
                bgVideoTexId = createExternalOesTexture()
                val st = SurfaceTexture(bgVideoTexId).apply {
                    setOnFrameAvailableListener({ bgVideoFrameDirty = true }, glHandler)
                }
                bgVideoSurfaceTexture = st
                bgVideoSurface = Surface(st)
            }
            hasBgVideo = true
            onSurfaceReady(bgVideoSurface)
        }
    }

    fun clearGreenScreenVideoBackdrop() {
        if (!hasBgVideo && bgVideoTexId == 0) return
        val h = glHandler ?: return
        h.post {
            hasBgVideo = false
            bgVideoFrameDirty = false
        }
    }

    fun createCameraEffect(onError: (Throwable) -> Unit): CameraEffect {
        effectErrorCallback = onError
        ensureThreadStarted()
        return LivePreviewGlCameraEffect(
            executor = executor,
            surfaceProcessor = this,
            errorListener = Consumer { err -> onError(err) }
        )
    }

    override fun onInputSurface(request: SurfaceRequest) {
        if (released.get() || !ensureEglInitialized()) {
            request.willNotProvideSurface()
            if (!released.get()) {
                effectErrorCallback?.invoke(IllegalStateException("Live preview EGL initialization unavailable"))
            }
            return
        }
        makeCurrent(pbufferSurface)
        releaseInputSurfaceResources()
        tileSnapshotCaptured = false
        maskInitialized = false
        hasBgPlate = false
        pendingCaptureBgPlate = false

        cameraTexId = createExternalOesTexture()
        val st = SurfaceTexture(cameraTexId).apply {
            setDefaultBufferSize(request.resolution.width, request.resolution.height)
            setOnFrameAvailableListener({ renderLatestFrame() }, glHandler)
        }
        val surface = Surface(st)
        inputSurfaceTexture = st
        inputSurface = surface

        request.provideSurface(surface, executor) {
            if (inputSurface === surface) {
                releaseInputSurfaceResources()
            } else {
                runCatching { surface.release() }
                runCatching { st.release() }
            }
        }
    }

    override fun onOutputSurface(surfaceOutput: SurfaceOutput) {
        if (released.get() || !ensureEglInitialized()) {
            surfaceOutput.close()
            if (!released.get()) {
                effectErrorCallback?.invoke(IllegalStateException("Live preview EGL output initialization unavailable"))
            }
            return
        }
        closeCurrentOutputSurface()
        activeSurfaceOutput = surfaceOutput
        outputWidth = surfaceOutput.size.width.coerceAtLeast(1)
        outputHeight = surfaceOutput.size.height.coerceAtLeast(1)

        val outSurface = surfaceOutput.getSurface(executor) { event ->
            if (event.eventCode == SurfaceOutput.Event.EVENT_REQUEST_CLOSE) {
                if (activeSurfaceOutput === surfaceOutput) {
                    closeCurrentOutputSurface()
                } else {
                    runCatching { surfaceOutput.close() }
                }
            }
        }

        val cfg = eglConfig
        val display = eglDisplay
        if (cfg == null || display == null || display == EGL14.EGL_NO_DISPLAY || !outSurface.isValid) {
            closeCurrentOutputSurface()
            return
        }
        val eglSurface = EGL14.eglCreateWindowSurface(
            display,
            cfg,
            outSurface,
            intArrayOf(EGL14.EGL_NONE),
            0
        )
        if (eglSurface == null || eglSurface == EGL14.EGL_NO_SURFACE) {
            val errCode = EGL14.eglGetError()
            Log.w(TAG, "eglCreateWindowSurface failed: 0x${Integer.toHexString(errCode)}")
            closeCurrentOutputSurface()
            effectErrorCallback?.invoke(IllegalStateException("eglCreateWindowSurface failed: 0x${Integer.toHexString(errCode)}"))
            return
        }
        outputEglSurface = eglSurface
    }

    private fun renderLatestFrame() {
        val st = inputSurfaceTexture ?: return
        val display = eglDisplay
        val ctx = eglContext
        if (display == null || display == EGL14.EGL_NO_DISPLAY || ctx == null || ctx == EGL14.EGL_NO_CONTEXT) return

        val targetSurface = outputEglSurface
        val surfaceOut = activeSurfaceOutput
        if (targetSurface == null || targetSurface == EGL14.EGL_NO_SURFACE || surfaceOut == null) {
            // Drain camera queue even while output surface is transitioning so CameraX never stalls
            makeCurrent(pbufferSurface)
            runCatching { st.updateTexImage() }
            return
        }

        if (!makeCurrent(targetSurface)) return
        try {
            st.updateTexImage()
        } catch (t: Throwable) {
            Log.w(TAG, "updateTexImage failed", t)
            return
        }
        st.getTransformMatrix(stMatrix)
        surfaceOut.updateTransformMatrix(texMatrix, stMatrix)

        if (hasBgVideo && bgVideoFrameDirty) {
            bgVideoFrameDirty = false
            bgVideoSurfaceTexture?.let { bgSt ->
                runCatching {
                    bgSt.updateTexImage()
                    bgSt.getTransformMatrix(bgVideoMatrix)
                }
            }
        }

        val params = currentParams
        val motion = currentMotion

        // Optional one-tap empty-room background plate capture (pure GPU FBO blit, 0ms CPU stall)
        if (pendingCaptureBgPlate) {
            pendingCaptureBgPlate = false
            captureBackgroundPlateOnGlThread(texMatrix)
        }

        // Pure-GPU quarter-res temporal EMA matte pass whenever Smart Cutout is active
        if (params.chromaEnabled && params.smartCutoutMode) {
            renderSmartCutoutMatte(params, texMatrix)
        } else if (maskInitialized) {
            maskInitialized = false
        }

        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        GLES20.glViewport(0, 0, outputWidth, outputHeight)

        if (params.isIdentity && !motion.hasTransform) {
            drawPassthrough(texMatrix)
        } else {
            drawUnified(params, motion, texMatrix)
        }

        runCatching {
            EGLExt.eglPresentationTimeANDROID(display, targetSurface, st.timestamp)
        }
        EGL14.eglSwapBuffers(display, targetSurface)

        // One-shot zero-lag thumbnail capture when opening Filter/Effects tray (Nothing/Pixel pattern:
        // zero periodic glReadPixels() stalls during 60fps viewfinder rendering or browsing!)
        if (tileSamplingEnabled && !tileSnapshotCaptured && !recordingActive && tileCallback != null) {
            tileSnapshotCaptured = true
            captureTinyTileOnGlThread(texMatrix)
        }
    }

    private fun drawPassthrough(matrix: FloatArray) {
        GLES20.glUseProgram(passthroughProgram)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, cameraTexId)
        GLES20.glUniform1i(ptSamplerLoc, 0)
        GLES20.glUniformMatrix4fv(ptTexMatLoc, 1, false, matrix, 0)

        GLES20.glEnableVertexAttribArray(ptPosLoc)
        GLES20.glVertexAttribPointer(ptPosLoc, 2, GLES20.GL_FLOAT, false, 0, quadPosBuf)
        GLES20.glEnableVertexAttribArray(ptUvLoc)
        GLES20.glVertexAttribPointer(ptUvLoc, 2, GLES20.GL_FLOAT, false, 0, quadUvBuf)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)

        GLES20.glDisableVertexAttribArray(ptPosLoc)
        GLES20.glDisableVertexAttribArray(ptUvLoc)
    }

    private fun drawUnified(
        params: LiveCameraRenderParams,
        motion: LiveCameraMotionTransform,
        matrix: FloatArray
    ) {
        frameCounter = (frameCounter + 1) and 0x7FFF

        GLES20.glUseProgram(unifiedProgram)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, cameraTexId)
        GLES20.glUniform1i(uniSamplerLoc, 0)

        if (params.chromaEnabled) {
            if (hasBgPhoto && bgPhotoTexId != 0) {
                GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, bgPhotoTexId)
                GLES20.glUniform1i(uniBgPhotoLoc, 1)
            }
            if (hasBgVideo && bgVideoTexId != 0) {
                GLES20.glActiveTexture(GLES20.GL_TEXTURE2)
                GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, bgVideoTexId)
                GLES20.glUniform1i(uniBgVideoLoc, 2)
            }
            if (params.smartCutoutMode && maskTexIds[maskPingPong] != 0) {
                GLES20.glActiveTexture(GLES20.GL_TEXTURE3)
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, maskTexIds[maskPingPong])
                GLES20.glUniform1i(uniMatteSamplerLoc, 3)
            }
        }

        GLES20.glUniformMatrix4fv(uniTexMatLoc, 1, false, matrix, 0)
        GLES20.glUniformMatrix4fv(uniBgVidMatLoc, 1, false, bgVideoMatrix, 0)

        val aspect = outputWidth.toFloat() / outputHeight.coerceAtLeast(1).toFloat()
        val hasSubjectMotion = abs(params.subjectScale - 1f) > 0.005f ||
            abs(params.subjectOffsetX) > 0.001f ||
            abs(params.subjectOffsetY) > 0.001f
        val hasMotion = motion.hasTransform || hasSubjectMotion
        GLES20.glUniform1f(uniHasMotionLoc, if (hasMotion) 1f else 0f)
        if (hasMotion) {
            val rollDeg = if (motion.horizonLockEnabled) motion.rollDegrees else 0f
            val rad = -rollDeg * PI / 180.0
            val cropScale = if (motion.horizonLockEnabled) {
                HorizonRollTrack.computeAdaptiveCropScale(rollDeg, aspect) * 1.06f * params.subjectScale
            } else {
                params.subjectScale
            }
            val offX = params.subjectOffsetX + if (motion.horizonLockEnabled) motion.shakeOffsetX else 0f
            // Screen Y is top-down while OpenGL quad Y is bottom-up
            val offY = -(params.subjectOffsetY + if (motion.horizonLockEnabled) motion.shakeOffsetY else 0f)
            GLES20.glUniform1f(uniRollCosLoc, cos(rad).toFloat())
            GLES20.glUniform1f(uniRollSinLoc, sin(rad).toFloat())
            GLES20.glUniform1f(uniTotalScaleLoc, cropScale)
            GLES20.glUniform1f(uniAspectLoc, aspect)
            GLES20.glUniform2f(uniCombinedOffsetLoc, offX, offY)
        } else {
            GLES20.glUniform1f(uniRollCosLoc, 1f)
            GLES20.glUniform1f(uniRollSinLoc, 0f)
            GLES20.glUniform1f(uniTotalScaleLoc, 1f)
            GLES20.glUniform1f(uniAspectLoc, aspect)
            GLES20.glUniform2f(uniCombinedOffsetLoc, 0f, 0f)
        }

        GLES20.glUniform1f(uniApplyMatrixLoc, if (params.applyColorMatrix) 1f else 0f)
        GLES20.glUniform4fv(uniRowRLoc, 1, params.rowR, 0)
        GLES20.glUniform4fv(uniRowGLoc, 1, params.rowG, 0)
        GLES20.glUniform4fv(uniRowBLoc, 1, params.rowB, 0)

        GLES20.glUniform1f(uniSkinSmoothLoc, params.skinSmooth)
        GLES20.glUniform1f(uniBlurRadiusLoc, params.blurRadius)
        GLES20.glUniform1f(uniRadialDepthBlurLoc, if (params.radialDepthBlur) 1f else 0f)
        GLES20.glUniform1f(uniGlowLoc, params.glowIntensity)
        GLES20.glUniform1f(uniVignetteLoc, params.vignetteStrength)
        GLES20.glUniform1f(uniGrainLoc, params.grainIntensity)
        GLES20.glUniform1f(uniGrainSeedLoc, (frameCounter % 97) * 0.37f)

        GLES20.glUniform1f(uniStudioSpotlightLoc, if (params.studioSpotlightActive) 1f else 0f)
        GLES20.glUniform1f(uniStudioFalloffLoc, params.studioSpotlightFalloff)
        GLES20.glUniform1f(uniStudioHighKeyLoc, if (params.studioHighKey) 1f else 0f)

        GLES20.glUniform1f(uniChromaEnabledLoc, if (params.chromaEnabled) 1f else 0f)
        val smartActive = params.chromaEnabled && params.smartCutoutMode && maskTexIds[maskPingPong] != 0
        GLES20.glUniform1f(uniSmartCutoutLoc, if (smartActive) 1f else 0f)
        GLES20.glUniform3f(uniKeyColorLoc, params.keyR, params.keyG, params.keyB)
        GLES20.glUniform1f(uniChromaThresholdLoc, params.chromaThreshold)
        GLES20.glUniform1f(uniChromaSoftnessLoc, params.chromaSoftness)
        GLES20.glUniform1f(uniChromaSpillLoc, params.chromaSpill)
        val bgMode = when {
            hasBgVideo && bgVideoTexId != 0 -> 2f
            hasBgPhoto && bgPhotoTexId != 0 -> 1f
            else -> 0f
        }
        GLES20.glUniform1f(uniBgModeLoc, bgMode)
        GLES20.glUniform3f(uniBgTopColorLoc, params.bgTopR, params.bgTopG, params.bgTopB)
        GLES20.glUniform3f(uniBgBotColorLoc, params.bgBotR, params.bgBotG, params.bgBotB)
        GLES20.glUniform1f(uniBgScaleLoc, params.bgScale)
        GLES20.glUniform2f(uniBgOffsetLoc, params.bgOffsetX, -params.bgOffsetY)

        GLES20.glEnableVertexAttribArray(uniPosLoc)
        GLES20.glVertexAttribPointer(uniPosLoc, 2, GLES20.GL_FLOAT, false, 0, quadPosBuf)
        GLES20.glEnableVertexAttribArray(uniUvLoc)
        GLES20.glVertexAttribPointer(uniUvLoc, 2, GLES20.GL_FLOAT, false, 0, quadUvBuf)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)

        GLES20.glDisableVertexAttribArray(uniPosLoc)
        GLES20.glDisableVertexAttribArray(uniUvLoc)
    }

    /**
     * Captures a tiny 128x160 raw camera thumbnail into an offscreen FBO on the GL thread (<0.4ms)
     * so Filter & Effects trays show live frames with ZERO UI-thread `TextureView.getBitmap()` stalls.
     */
    private fun captureTinyTileOnGlThread(matrix: FloatArray) {
        val cb = tileCallback ?: return
        ensureTileFboInitialized()
        if (tileFboId == 0) return

        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, tileFboId)
        GLES20.glViewport(0, 0, TILE_WIDTH, TILE_HEIGHT)
        drawPassthrough(matrix)

        val buf = tileReadBuffer ?: ByteBuffer.allocateDirect(TILE_WIDTH * TILE_HEIGHT * 4)
            .order(ByteOrder.nativeOrder())
            .also { tileReadBuffer = it }
        buf.rewind()
        GLES20.glReadPixels(0, 0, TILE_WIDTH, TILE_HEIGHT, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, buf)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)

        val pixels = tileIntPixels ?: IntArray(TILE_WIDTH * TILE_HEIGHT).also { tileIntPixels = it }
        buf.rewind()
        // Flip Y while converting RGBA bytes to ARGB ints for Android Bitmap
        for (row in 0 until TILE_HEIGHT) {
            val dstRowOffset = (TILE_HEIGHT - 1 - row) * TILE_WIDTH
            for (col in 0 until TILE_WIDTH) {
                val r = buf.get().toInt() and 0xFF
                val g = buf.get().toInt() and 0xFF
                val b = buf.get().toInt() and 0xFF
                val a = buf.get().toInt() and 0xFF
                pixels[dstRowOffset + col] = (a shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        val existingBmp = tileBitmapPool[tilePoolSlot]
        val bmp = if (existingBmp != null && !existingBmp.isRecycled && existingBmp.isMutable) {
            existingBmp
        } else {
            Bitmap.createBitmap(TILE_WIDTH, TILE_HEIGHT, Bitmap.Config.ARGB_8888).also {
                tileBitmapPool[tilePoolSlot] = it
            }
        }
        tilePoolSlot = 1 - tilePoolSlot
        bmp.setPixels(pixels, 0, TILE_WIDTH, 0, 0, TILE_WIDTH, TILE_HEIGHT)
        val imageBitmap = bmp.asImageBitmap()
        mainHandler.post {
            if (tileSamplingEnabled && !released.get()) {
                tileCallback?.invoke(imageBitmap)
            }
        }
    }

    private fun ensureTileFboInitialized() {
        if (tileFboId != 0) return
        val fbos = IntArray(1)
        val texs = IntArray(1)
        GLES20.glGenFramebuffers(1, fbos, 0)
        GLES20.glGenTextures(1, texs, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texs[0])
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexImage2D(
            GLES20.GL_TEXTURE_2D,
            0,
            GLES20.GL_RGBA,
            TILE_WIDTH,
            TILE_HEIGHT,
            0,
            GLES20.GL_RGBA,
            GLES20.GL_UNSIGNED_BYTE,
            null
        )
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbos[0])
        GLES20.glFramebufferTexture2D(
            GLES20.GL_FRAMEBUFFER,
            GLES20.GL_COLOR_ATTACHMENT0,
            GLES20.GL_TEXTURE_2D,
            texs[0],
            0
        )
        val status = GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        if (status == GLES20.GL_FRAMEBUFFER_COMPLETE) {
            tileFboId = fbos[0]
            tileFboTexId = texs[0]
        } else {
            GLES20.glDeleteFramebuffers(1, fbos, 0)
            GLES20.glDeleteTextures(1, texs, 0)
        }
    }

    private fun ensureMatteFbosInitialized(): Boolean {
        if (maskFboIds[0] != 0 && maskFboIds[1] != 0) return true
        val fbos = IntArray(2)
        val texs = IntArray(2)
        GLES20.glGenFramebuffers(2, fbos, 0)
        GLES20.glGenTextures(2, texs, 0)
        var allComplete = true
        for (i in 0..1) {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texs[i])
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexImage2D(
                GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA,
                MATTE_WIDTH, MATTE_HEIGHT, 0,
                GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null
            )
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbos[i])
            GLES20.glFramebufferTexture2D(
                GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0,
                GLES20.GL_TEXTURE_2D, texs[i], 0
            )
            if (GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER) != GLES20.GL_FRAMEBUFFER_COMPLETE) {
                allComplete = false
            }
        }
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        if (allComplete) {
            maskFboIds[0] = fbos[0]; maskFboIds[1] = fbos[1]
            maskTexIds[0] = texs[0]; maskTexIds[1] = texs[1]
            return true
        }
        GLES20.glDeleteFramebuffers(2, fbos, 0)
        GLES20.glDeleteTextures(2, texs, 0)
        return false
    }

    private fun ensureBgPlateFboInitialized(): Boolean {
        if (bgPlateFboId != 0 && bgPlateTexId != 0) return true
        val fbo = IntArray(1)
        val tex = IntArray(1)
        GLES20.glGenFramebuffers(1, fbo, 0)
        GLES20.glGenTextures(1, tex, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex[0])
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexImage2D(
            GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA,
            MATTE_WIDTH, MATTE_HEIGHT, 0,
            GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null
        )
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbo[0])
        GLES20.glFramebufferTexture2D(
            GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0,
            GLES20.GL_TEXTURE_2D, tex[0], 0
        )
        val ok = GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER) == GLES20.GL_FRAMEBUFFER_COMPLETE
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        if (ok) {
            bgPlateFboId = fbo[0]
            bgPlateTexId = tex[0]
            return true
        }
        GLES20.glDeleteFramebuffers(1, fbo, 0)
        GLES20.glDeleteTextures(1, tex, 0)
        return false
    }

    private fun captureBackgroundPlateOnGlThread(matrix: FloatArray) {
        if (!ensureBgPlateFboInitialized()) return
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, bgPlateFboId)
        GLES20.glViewport(0, 0, MATTE_WIDTH, MATTE_HEIGHT)
        drawPassthrough(matrix)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        hasBgPlate = true
        maskInitialized = false
    }

    private fun renderSmartCutoutMatte(params: LiveCameraRenderParams, matrix: FloatArray) {
        if (matteProgram == 0 || !ensureMatteFbosInitialized()) return
        val prevIdx = maskPingPong
        val dstIdx = 1 - maskPingPong

        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, maskFboIds[dstIdx])
        GLES20.glViewport(0, 0, MATTE_WIDTH, MATTE_HEIGHT)
        GLES20.glUseProgram(matteProgram)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, cameraTexId)
        GLES20.glUniform1i(matSamplerLoc, 0)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, maskTexIds[prevIdx])
        GLES20.glUniform1i(matPrevMaskLoc, 1)

        if (hasBgPlate && bgPlateTexId != 0) {
            GLES20.glActiveTexture(GLES20.GL_TEXTURE2)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, bgPlateTexId)
            GLES20.glUniform1i(matBgPlateLoc, 2)
        }

        GLES20.glUniformMatrix4fv(matTexMatLoc, 1, false, matrix, 0)
        GLES20.glUniform1f(matHasBgPlateLoc, if (hasBgPlate && bgPlateTexId != 0) 1f else 0f)
        GLES20.glUniform1f(matMaskInitLoc, if (maskInitialized) 1f else 0f)
        GLES20.glUniform1f(matThresholdLoc, params.chromaThreshold)
        GLES20.glUniform1f(matSoftnessLoc, params.chromaSoftness)

        GLES20.glEnableVertexAttribArray(matPosLoc)
        GLES20.glVertexAttribPointer(matPosLoc, 2, GLES20.GL_FLOAT, false, 0, quadPosBuf)
        GLES20.glEnableVertexAttribArray(matUvLoc)
        GLES20.glVertexAttribPointer(matUvLoc, 2, GLES20.GL_FLOAT, false, 0, quadUvBuf)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)

        GLES20.glDisableVertexAttribArray(matPosLoc)
        GLES20.glDisableVertexAttribArray(matUvLoc)

        maskPingPong = dstIdx
        maskInitialized = true
    }

    private fun ensureEglInitialized(): Boolean {
        val existingCtx = eglContext
        if (existingCtx != null && existingCtx != EGL14.EGL_NO_CONTEXT && passthroughProgram != 0 && unifiedProgram != 0) {
            return true
        }
        val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        if (display == null || display == EGL14.EGL_NO_DISPLAY) return false
        val version = IntArray(2)
        if (!EGL14.eglInitialize(display, version, 0, version, 1)) return false

        val attribs = intArrayOf(
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT or EGL14.EGL_PBUFFER_BIT,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_NONE
        )
        val fallbackAttribs = intArrayOf(
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_NONE
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val numConfigs = IntArray(1)
        val chosen = EGL14.eglChooseConfig(display, attribs, 0, configs, 0, 1, numConfigs, 0) && numConfigs[0] > 0 ||
            (EGL14.eglChooseConfig(display, fallbackAttribs, 0, configs, 0, 1, numConfigs, 0) && numConfigs[0] > 0)
        if (!chosen) return false
        val cfg = configs[0] ?: return false
        val ctxAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
        val context = EGL14.eglCreateContext(display, cfg, EGL14.EGL_NO_CONTEXT, ctxAttribs, 0)
        if (context == null || context == EGL14.EGL_NO_CONTEXT) {
            Log.w(TAG, "eglCreateContext failed: 0x${Integer.toHexString(EGL14.eglGetError())}")
            return false
        }

        val pbufAttribs = intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE)
        val pbuf = EGL14.eglCreatePbufferSurface(display, cfg, pbufAttribs, 0)
        if (pbuf == null || pbuf == EGL14.EGL_NO_SURFACE) {
            EGL14.eglDestroyContext(display, context)
            return false
        }

        eglDisplay = display
        eglConfig = cfg
        eglContext = context
        pbufferSurface = pbuf

        if (!makeCurrent(pbuf)) return false

        passthroughProgram = linkProgram(VERTEX_SHADER, PASSTHROUGH_FRAGMENT_SHADER)
        unifiedProgram = linkProgram(VERTEX_SHADER, UNIFIED_FRAGMENT_SHADER)
        matteProgram = linkProgram(VERTEX_SHADER, MATTE_FRAGMENT_SHADER)
        if (passthroughProgram == 0 || unifiedProgram == 0) {
            Log.e(TAG, "Failed to compile live preview GL programs")
            return false
        }
        cacheLocations()
        return true
    }

    private fun cacheLocations() {
        ptPosLoc = GLES20.glGetAttribLocation(passthroughProgram, "aPosition")
        ptUvLoc = GLES20.glGetAttribLocation(passthroughProgram, "aTexCoord")
        ptTexMatLoc = GLES20.glGetUniformLocation(passthroughProgram, "uTexMatrix")
        ptSamplerLoc = GLES20.glGetUniformLocation(passthroughProgram, "uTexSampler")

        if (matteProgram != 0) {
            matPosLoc = GLES20.glGetAttribLocation(matteProgram, "aPosition")
            matUvLoc = GLES20.glGetAttribLocation(matteProgram, "aTexCoord")
            matTexMatLoc = GLES20.glGetUniformLocation(matteProgram, "uTexMatrix")
            matSamplerLoc = GLES20.glGetUniformLocation(matteProgram, "uTexSampler")
            matPrevMaskLoc = GLES20.glGetUniformLocation(matteProgram, "uPrevMaskSampler")
            matBgPlateLoc = GLES20.glGetUniformLocation(matteProgram, "uBgPlateSampler")
            matHasBgPlateLoc = GLES20.glGetUniformLocation(matteProgram, "uHasBgPlate")
            matMaskInitLoc = GLES20.glGetUniformLocation(matteProgram, "uMaskInit")
            matThresholdLoc = GLES20.glGetUniformLocation(matteProgram, "uThreshold")
            matSoftnessLoc = GLES20.glGetUniformLocation(matteProgram, "uSoftness")
        }

        uniPosLoc = GLES20.glGetAttribLocation(unifiedProgram, "aPosition")
        uniUvLoc = GLES20.glGetAttribLocation(unifiedProgram, "aTexCoord")
        uniTexMatLoc = GLES20.glGetUniformLocation(unifiedProgram, "uTexMatrix")
        uniBgVidMatLoc = GLES20.glGetUniformLocation(unifiedProgram, "uBgVideoMatrix")
        uniSamplerLoc = GLES20.glGetUniformLocation(unifiedProgram, "uTexSampler")
        uniBgPhotoLoc = GLES20.glGetUniformLocation(unifiedProgram, "uBgPhotoSampler")
        uniBgVideoLoc = GLES20.glGetUniformLocation(unifiedProgram, "uBgVideoSampler")
        uniMatteSamplerLoc = GLES20.glGetUniformLocation(unifiedProgram, "uMatteSampler")
        uniHasMotionLoc = GLES20.glGetUniformLocation(unifiedProgram, "uHasMotion")
        uniRollCosLoc = GLES20.glGetUniformLocation(unifiedProgram, "uRollCos")
        uniRollSinLoc = GLES20.glGetUniformLocation(unifiedProgram, "uRollSin")
        uniTotalScaleLoc = GLES20.glGetUniformLocation(unifiedProgram, "uTotalScale")
        uniAspectLoc = GLES20.glGetUniformLocation(unifiedProgram, "uAspect")
        uniCombinedOffsetLoc = GLES20.glGetUniformLocation(unifiedProgram, "uCombinedOffset")
        uniApplyMatrixLoc = GLES20.glGetUniformLocation(unifiedProgram, "uApplyMatrix")
        uniRowRLoc = GLES20.glGetUniformLocation(unifiedProgram, "uRowR")
        uniRowGLoc = GLES20.glGetUniformLocation(unifiedProgram, "uRowG")
        uniRowBLoc = GLES20.glGetUniformLocation(unifiedProgram, "uRowB")
        uniSkinSmoothLoc = GLES20.glGetUniformLocation(unifiedProgram, "uSkinSmooth")
        uniBlurRadiusLoc = GLES20.glGetUniformLocation(unifiedProgram, "uBlurRadius")
        uniRadialDepthBlurLoc = GLES20.glGetUniformLocation(unifiedProgram, "uRadialDepthBlur")
        uniGlowLoc = GLES20.glGetUniformLocation(unifiedProgram, "uGlow")
        uniVignetteLoc = GLES20.glGetUniformLocation(unifiedProgram, "uVignette")
        uniGrainLoc = GLES20.glGetUniformLocation(unifiedProgram, "uGrain")
        uniGrainSeedLoc = GLES20.glGetUniformLocation(unifiedProgram, "uGrainSeed")
        uniStudioSpotlightLoc = GLES20.glGetUniformLocation(unifiedProgram, "uStudioSpotlight")
        uniStudioFalloffLoc = GLES20.glGetUniformLocation(unifiedProgram, "uStudioFalloff")
        uniStudioHighKeyLoc = GLES20.glGetUniformLocation(unifiedProgram, "uStudioHighKey")
        uniChromaEnabledLoc = GLES20.glGetUniformLocation(unifiedProgram, "uChromaEnabled")
        uniSmartCutoutLoc = GLES20.glGetUniformLocation(unifiedProgram, "uSmartCutout")
        uniKeyColorLoc = GLES20.glGetUniformLocation(unifiedProgram, "uKeyColor")
        uniChromaThresholdLoc = GLES20.glGetUniformLocation(unifiedProgram, "uChromaThreshold")
        uniChromaSoftnessLoc = GLES20.glGetUniformLocation(unifiedProgram, "uChromaSoftness")
        uniChromaSpillLoc = GLES20.glGetUniformLocation(unifiedProgram, "uChromaSpill")
        uniBgModeLoc = GLES20.glGetUniformLocation(unifiedProgram, "uBgMode")
        uniBgTopColorLoc = GLES20.glGetUniformLocation(unifiedProgram, "uBgTopColor")
        uniBgBotColorLoc = GLES20.glGetUniformLocation(unifiedProgram, "uBgBotColor")
        uniBgScaleLoc = GLES20.glGetUniformLocation(unifiedProgram, "uBgScale")
        uniBgOffsetLoc = GLES20.glGetUniformLocation(unifiedProgram, "uBgOffset")
    }

    private fun makeCurrent(surface: EGLSurface?): Boolean {
        val display = eglDisplay
        val ctx = eglContext
        if (display == null || display == EGL14.EGL_NO_DISPLAY || ctx == null || ctx == EGL14.EGL_NO_CONTEXT || surface == null || surface == EGL14.EGL_NO_SURFACE) {
            return false
        }
        return EGL14.eglMakeCurrent(display, surface, surface, ctx)
    }

    private fun createExternalOesTexture(): Int {
        val tex = IntArray(1)
        GLES20.glGenTextures(1, tex, 0)
        val id = tex[0]
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, id)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        return id
    }

    private fun linkProgram(vertexSrc: String, fragmentSrc: String): Int {
        val vs = compileShader(GLES20.GL_VERTEX_SHADER, vertexSrc)
        val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, fragmentSrc)
        if (vs == 0 || fs == 0) return 0
        val prog = GLES20.glCreateProgram()
        GLES20.glAttachShader(prog, vs)
        GLES20.glAttachShader(prog, fs)
        GLES20.glLinkProgram(prog)
        val linkStatus = IntArray(1)
        GLES20.glGetProgramiv(prog, GLES20.GL_LINK_STATUS, linkStatus, 0)
        GLES20.glDeleteShader(vs)
        GLES20.glDeleteShader(fs)
        if (linkStatus[0] == 0) {
            Log.e(TAG, "Program link error: ${GLES20.glGetProgramInfoLog(prog)}")
            GLES20.glDeleteProgram(prog)
            return 0
        }
        return prog
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, src)
        GLES20.glCompileShader(shader)
        val compiled = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, compiled, 0)
        if (compiled[0] == 0) {
            Log.e(TAG, "Shader compile error: ${GLES20.glGetShaderInfoLog(shader)}")
            GLES20.glDeleteShader(shader)
            return 0
        }
        return shader
    }

    private fun closeCurrentOutputSurface() {
        val out = outputEglSurface
        val display = eglDisplay
        if (out != null && out != EGL14.EGL_NO_SURFACE && display != null && display != EGL14.EGL_NO_DISPLAY) {
            makeCurrent(pbufferSurface)
            EGL14.eglDestroySurface(display, out)
        }
        outputEglSurface = null
        runCatching { activeSurfaceOutput?.close() }
        activeSurfaceOutput = null
    }

    private fun releaseInputSurfaceResources() {
        runCatching { inputSurfaceTexture?.setOnFrameAvailableListener(null) }
        runCatching { inputSurface?.release() }
        runCatching { inputSurfaceTexture?.release() }
        inputSurface = null
        inputSurfaceTexture = null
        if (cameraTexId != 0) {
            GLES20.glDeleteTextures(1, intArrayOf(cameraTexId), 0)
            cameraTexId = 0
        }
    }

    private fun releaseBgVideoResources() {
        runCatching { bgVideoSurfaceTexture?.setOnFrameAvailableListener(null) }
        runCatching { bgVideoSurface?.release() }
        runCatching { bgVideoSurfaceTexture?.release() }
        bgVideoSurface = null
        bgVideoSurfaceTexture = null
        hasBgVideo = false
        bgVideoFrameDirty = false
        if (bgVideoTexId != 0) {
            GLES20.glDeleteTextures(1, intArrayOf(bgVideoTexId), 0)
            bgVideoTexId = 0
        }
    }

    fun release() {
        tileSamplingEnabled = false
        tileCallback = null
        val h = glHandler
        val t = glThread
        if (h == null || t == null) {
            released.set(true)
            return
        }
        released.set(true)
        h.post {
            closeCurrentOutputSurface()
            val display = eglDisplay
            val ctx = eglContext
            if (display != null && display != EGL14.EGL_NO_DISPLAY && ctx != null && ctx != EGL14.EGL_NO_CONTEXT) {
                makeCurrent(pbufferSurface)
                releaseInputSurfaceResources()
                releaseBgVideoResources()
                if (bgPhotoTexId != 0) {
                    GLES20.glDeleteTextures(1, intArrayOf(bgPhotoTexId), 0)
                    bgPhotoTexId = 0
                    hasBgPhoto = false
                }
                if (tileFboId != 0) {
                    GLES20.glDeleteFramebuffers(1, intArrayOf(tileFboId), 0)
                    tileFboId = 0
                }
                if (tileFboTexId != 0) {
                    GLES20.glDeleteTextures(1, intArrayOf(tileFboTexId), 0)
                    tileFboTexId = 0
                }
                if (maskFboIds[0] != 0 || maskFboIds[1] != 0) {
                    GLES20.glDeleteFramebuffers(2, maskFboIds, 0)
                    maskFboIds[0] = 0; maskFboIds[1] = 0
                }
                if (maskTexIds[0] != 0 || maskTexIds[1] != 0) {
                    GLES20.glDeleteTextures(2, maskTexIds, 0)
                    maskTexIds[0] = 0; maskTexIds[1] = 0
                }
                maskInitialized = false
                if (bgPlateFboId != 0) {
                    GLES20.glDeleteFramebuffers(1, intArrayOf(bgPlateFboId), 0)
                    bgPlateFboId = 0
                }
                if (bgPlateTexId != 0) {
                    GLES20.glDeleteTextures(1, intArrayOf(bgPlateTexId), 0)
                    bgPlateTexId = 0
                }
                hasBgPlate = false
                pendingCaptureBgPlate = false
                if (passthroughProgram != 0) {
                    GLES20.glDeleteProgram(passthroughProgram)
                    passthroughProgram = 0
                }
                if (unifiedProgram != 0) {
                    GLES20.glDeleteProgram(unifiedProgram)
                    unifiedProgram = 0
                }
                if (matteProgram != 0) {
                    GLES20.glDeleteProgram(matteProgram)
                    matteProgram = 0
                }
                EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                val pbuf = pbufferSurface
                if (pbuf != null && pbuf != EGL14.EGL_NO_SURFACE) {
                    EGL14.eglDestroySurface(display, pbuf)
                    pbufferSurface = null
                }
                EGL14.eglDestroyContext(display, ctx)
                // NEVER call EGL14.eglTerminate(display) on EGL_DEFAULT_DISPLAY — it is shared
                // process-wide with RenderThread, Compose/Skia, and CameraX and causes 0x3003 EGL_BAD_ALLOC!
                EGL14.eglReleaseThread()
            }
            eglContext = null
            eglDisplay = null
            eglConfig = null
            effectErrorCallback = null
            tileReadBuffer = null
            tileIntPixels = null
            tileBitmapPool[0] = null
            tileBitmapPool[1] = null
            t.quitSafely()
        }
        glHandler = null
        glThread = null
    }

    private fun createFloatBuffer(data: FloatArray): FloatBuffer {
        return ByteBuffer.allocateDirect(data.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .put(data)
            .apply { position(0) }
    }
}
