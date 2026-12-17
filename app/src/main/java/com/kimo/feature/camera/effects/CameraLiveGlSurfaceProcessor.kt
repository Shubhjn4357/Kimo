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
import android.opengl.GLES30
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
import com.kimo.feature.camera.sensors.HorizonGyroBuffer
import com.kimo.feature.camera.sensors.HorizonRollTrack
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit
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
    val styleTone: Float = 0f,
    val styleColor: Float = 0f,
    val styleSkinProtect: Float = 0.72f,
    val skinSmooth: Float = 0f,
    val blurRadius: Float = 0f,
    val radialDepthBlur: Boolean = false,
    val glowIntensity: Float = 0f,
    val vignetteStrength: Float = 0f,
    val grainIntensity: Float = 0f,
    val studioModeActive: Boolean = false,
    val studioSpotlightActive: Boolean = false,
    val studioSpotlightFalloff: Float = 0f,
    val studioHighKey: Boolean = false,
    val studioStageBlack: Boolean = false,
    val studioStageWhite: Boolean = false,
    val studioCutoutBackdrop: Boolean = false,
    val studioColorPop: Boolean = false,
    val studioCinematicBokeh: Boolean = false,
    val studioRimGlow: Boolean = false,
    val studioRelightKind: Float = 0f, // 0 = off, 1 = studio fill key, 2 = dramatic contour
    val studioCutoutR: Float = 0.10f,
    val studioCutoutG: Float = 0.14f,
    val studioCutoutB: Float = 0.21f,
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
    val subjectOffsetY: Float = 0f,
    val nightBoostLevel: Float = 0f,
    val proLogEnabled: Boolean = false,
    val stylePalette: Float = 0.85f,
    val anamorphicFactor: Float = 1.0f,
    val manualWbR: Float = 1.0f,
    val manualWbG: Float = 1.0f,
    val manualWbB: Float = 1.0f,
    val focusPeakingEnabled: Boolean = false,
    val zebraThreshold: Float = 0f,
    val falseColorEnabled: Boolean = false,
    val cineMistIntensity: Float = 0f,
    val splitScreenPosition: Float = 0f,
    val lightTrailsIntensity: Float = 0f,
    val showDepthMapOverlay: Boolean = false
) {
    /**
     * True whenever either Green Screen Smart Cutout OR a subject-isolated Portrait/Studio mode
     * needs the quarter-res temporal EMA + edge-guided foreground subject matte pass.
     */
    val needsSubjectMatte: Boolean
        get() = (chromaEnabled && smartCutoutMode) ||
            (radialDepthBlur && blurRadius > 0.01f) ||
            showDepthMapOverlay ||
            (studioModeActive && (studioStageBlack || studioStageWhite || studioCutoutBackdrop || studioColorPop || studioHighKey || studioRimGlow || blurRadius > 0.01f || studioRelightKind > 0.5f))

    /**
     * True when NO filter, style pad, retouch, blur, studio lighting, glow, vignette, grain, chroma key,
     * Night Boost, Pro Log, Anamorphic de-squeeze, Manual WB, Focus Peaking, or Zebras are active —
     * activates the 1-instruction OES passthrough shader (~0.2ms/frame).
     */
    val isIdentity: Boolean
        get() = !applyColorMatrix &&
            abs(styleTone) <= 0.02f &&
            abs(styleColor) <= 0.02f &&
            skinSmooth <= 0.01f &&
            blurRadius <= 0.01f &&
            glowIntensity <= 0.01f &&
            vignetteStrength <= 0.02f &&
            grainIntensity <= 0.02f &&
            nightBoostLevel <= 0.01f &&
            !proLogEnabled &&
            !studioModeActive &&
            !studioSpotlightActive &&
            !chromaEnabled &&
            abs(subjectScale - 1f) <= 0.005f &&
            abs(subjectOffsetX) <= 0.001f &&
            abs(subjectOffsetY) <= 0.001f &&
            abs(anamorphicFactor - 1f) <= 0.005f &&
            abs(manualWbR - 1f) <= 0.005f &&
            abs(manualWbG - 1f) <= 0.005f &&
            abs(manualWbB - 1f) <= 0.005f &&
            !focusPeakingEnabled &&
            zebraThreshold <= 0.01f &&
            !falseColorEnabled &&
            cineMistIntensity <= 0.01f &&
            splitScreenPosition <= 0.01f &&
            lightTrailsIntensity <= 0.01f &&
            !showDepthMapOverlay &&
            (stylePalette >= 0.99f || abs(stylePalette - 0.85f) <= 0.015f)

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
            photographicStyle: com.kimo.feature.camera.domain.model.PhotographicStylePadConfig = com.kimo.feature.camera.domain.model.PhotographicStylePadConfig(),
            retouch: RetouchConfig,
            activeEffect: CameraEffectSpec,
            captureMode: CameraCaptureMode,
            studioPortraitMode: StudioPortraitMode,
            studioBlurIntensity: Float,
            studioCutoutBackdropHex: Long = 0xFF1A2436L,
            studioStageWhiteBackdrop: Boolean = false,
            greenScreen: GreenScreenConfig,
            useNeuralPersonCutout: Boolean,
            nightBoostEnabled: Boolean = false,
            proLogEnabled: Boolean = false,
            anamorphicFactor: Float = 1.0f,
            manualWbKelvin: Int? = null,
            focusPeakingEnabled: Boolean = false,
            zebraThreshold: Float = 0f,
            falseColorEnabled: Boolean = false,
            cineMistIntensity: Float = 0f,
            splitScreenPosition: Float = 0f,
            lightTrailsIntensity: Float = 0f,
            showDepthMapOverlay: Boolean = false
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

            val isStudio = captureMode.isPortraitOrStudio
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

            val retouchSmooth = if (retouch.enabled && retouch.skinSmoothing > 0.02f) {
                retouch.skinSmoothing.coerceIn(0f, 1f)
            } else 0f
            val skinSmooth = retouchSmooth

            val (blurNorm, radialBlur) = when {
                effectActive && activeEffect.kind == CameraEffectKind.BG_BLUR ->
                    activeEffect.intensity.coerceIn(0.18f, 1f) to true
                captureMode.usesDslrApertureBlur && studioBlurIntensity > 0.01f ->
                    studioBlurIntensity.coerceIn(0f, 1.0f) to true
                else -> 0f to false
            }

            val studioSpotlight = isStudio && studioPortraitMode.spotlightFalloff > 0.02f
            val studioFalloff = if (studioSpotlight) {
                (studioPortraitMode.spotlightFalloff + studioBlurIntensity * 0.14f).coerceIn(0.08f, 0.92f)
            } else 0f

            val relightKind = if (!isStudio) {
                0f
            } else {
                when (studioPortraitMode) {
                    StudioPortraitMode.STUDIO_LIGHT -> 1f
                    StudioPortraitMode.CONTOUR_LIGHT -> 2f
                    else -> 0f
                }
            }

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
                styleTone = photographicStyle.tone.coerceIn(-1f, 1f),
                styleColor = photographicStyle.color.coerceIn(-1f, 1f),
                styleSkinProtect = photographicStyle.skinProtection.coerceIn(0f, 1f),
                skinSmooth = skinSmooth,
                blurRadius = blurNorm,
                radialDepthBlur = radialBlur,
                glowIntensity = glow,
                vignetteStrength = vignette,
                grainIntensity = grain,
                studioModeActive = isStudio,
                studioSpotlightActive = studioSpotlight,
                studioSpotlightFalloff = studioFalloff,
                studioHighKey = isStudio && studioPortraitMode.highKey,
                studioStageBlack = isStudio && studioPortraitMode.stageBlackBackdrop && !studioStageWhiteBackdrop,
                studioStageWhite = isStudio && studioPortraitMode.stageBlackBackdrop && studioStageWhiteBackdrop,
                studioCutoutBackdrop = isStudio && studioPortraitMode.cutoutBackdrop,
                studioColorPop = isStudio && studioPortraitMode.colorPopSubject,
                studioCinematicBokeh = isStudio && studioPortraitMode.cinematicBokehDiscs,
                studioRimGlow = isStudio && studioPortraitMode.rimGlowHalo,
                studioRelightKind = relightKind,
                studioCutoutR = ((studioCutoutBackdropHex shr 16) and 0xFF) / 255f,
                studioCutoutG = ((studioCutoutBackdropHex shr 8) and 0xFF) / 255f,
                studioCutoutB = (studioCutoutBackdropHex and 0xFF) / 255f,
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
                subjectOffsetY = if (greenScreen.enabled) greenScreen.subjectOffsetY else 0f,
                nightBoostLevel = if (nightBoostEnabled) 1f else 0f,
                proLogEnabled = proLogEnabled,
                stylePalette = filterIntensity.coerceIn(0f, 1f),
                anamorphicFactor = anamorphicFactor.coerceIn(1.0f, 2.0f),
                manualWbR = manualWbKelvin?.let { CameraLiveGlSurfaceProcessor.kelvinToRgbMultipliers(it).first } ?: 1f,
                manualWbG = manualWbKelvin?.let { CameraLiveGlSurfaceProcessor.kelvinToRgbMultipliers(it).second } ?: 1f,
                manualWbB = manualWbKelvin?.let { CameraLiveGlSurfaceProcessor.kelvinToRgbMultipliers(it).third } ?: 1f,
                focusPeakingEnabled = focusPeakingEnabled,
                zebraThreshold = zebraThreshold.coerceIn(0f, 1f),
                falseColorEnabled = falseColorEnabled,
                cineMistIntensity = cineMistIntensity.coerceIn(0f, 1f),
                splitScreenPosition = splitScreenPosition.coerceIn(0f, 1f),
                lightTrailsIntensity = lightTrailsIntensity.coerceIn(0f, 1f),
                showDepthMapOverlay = showDepthMapOverlay
            )
        }
    }
}

/**
 * Lock-free live motion transform for 60/120Hz Horizon Lock, Samsung VDIS gyro micro-shake
 * stabilization, and scanline rolling-shutter skew compensation applied directly on the GPU vertex mesh.
 */
data class LiveCameraMotionTransform(
    val horizonLockEnabled: Boolean = false,
    val rollDegrees: Float = 0f,
    val shakeOffsetX: Float = 0f,
    val shakeOffsetY: Float = 0f,
    val rollingShutterSkew: Float = 0f
) {
    val hasTransform: Boolean
        get() = horizonLockEnabled && (
            abs(rollDegrees) > 0.08f ||
                abs(shakeOffsetX) > 0.0005f ||
                abs(shakeOffsetY) > 0.0005f ||
                abs(rollingShutterSkew) > 0.001f
            )

    companion object {
        val IDENTITY = LiveCameraMotionTransform()
    }
}

/**
 * CameraX [CameraEffect] wrapper binding [CameraLiveGlSurfaceProcessor] to both live PREVIEW
 * and VIDEO_CAPTURE pipelines (or PREVIEW-only fallback on OEM HALs that restrict stream sharing).
 */
class LivePreviewGlCameraEffect(
    targets: Int = PREVIEW or VIDEO_CAPTURE,
    executor: Executor,
    surfaceProcessor: SurfaceProcessor,
    errorListener: Consumer<Throwable>
) : CameraEffect(targets, executor, surfaceProcessor, errorListener)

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
 * 4. Samples crisp 144x180 (4:5) center-cropped live filter thumbnails asynchronously on the GL thread
 *    via an offscreen FBO at ~11fps when filter/effects trays are open — eliminating blocking `PreviewView.getBitmap()` stalls.
 */
class CameraLiveGlSurfaceProcessor : SurfaceProcessor {

    companion object {
        private const val TAG = "KimoCameraLiveGL"
        private const val EGL_RECORDABLE_ANDROID = 0x3142
        private const val EGL_OPENGL_ES3_BIT_KHR = 0x0040
        private const val TILE_WIDTH = 144
        private const val TILE_HEIGHT = 180
        private const val DUAL_TILE_WIDTH = 540
        private const val DUAL_TILE_HEIGHT = 720
        private const val MATTE_WIDTH = 240
        private const val MATTE_HEIGHT = 426
        private const val BOKEH_HALF_W = 360
        private const val BOKEH_HALF_H = 640
        private const val BOKEH_QUARTER_W = 180
        private const val BOKEH_QUARTER_H = 320
        private const val TEMPORAL_DENOISE_W = 540
        private const val TEMPORAL_DENOISE_H = 960

        private const val STRIP_MESH_ROWS = 12

        /**
         * Advances the smooth Horizon Lock engagement blend factor in [0f, 1f] so toggling
         * lock ON/OFF glides seamlessly across both preview and recorded MP4 frames without snapping.
         */
        internal fun stepHorizonLockBlend(currentBlend: Float, enabled: Boolean): Float {
            val target = if (enabled) 1f else 0f
            val next = currentBlend + (target - currentBlend) * 0.18f
            return if (abs(next - target) < 0.002f) target else next.coerceIn(0f, 1f)
        }

        /**
         * Selects the [CameraEffect.PREVIEW] target index when both Preview and VideoCapture
         * outputs are active simultaneously so live filter tiles, LUT strip cards, and Portrait
         * mattes always receive the upright display-oriented transform matrix instead of a
         * landscape VideoCapture encoder matrix.
         */
        internal fun selectPreferredPreviewTargetIndex(targetMasks: List<Int>): Int {
            if (targetMasks.isEmpty()) return -1
            val previewIdx = targetMasks.indexOfFirst { (it and CameraEffect.PREVIEW) != 0 }
            return if (previewIdx >= 0) previewIdx else 0
        }

        /**
         * Returns the clockwise rotation in degrees (0, 90, 180, or 270) applied by Hardware
         * Composer when presenting [bufferWidth] x [bufferHeight] onto the upright portrait display.
         * Portrait targets (e.g. VideoCapture 1080x1920 or offscreen FBOs) return 0.
         */
        internal fun resolveBufferToUprightRotationDegrees(
            bufferWidth: Int,
            bufferHeight: Int,
            inputRotationDegrees: Int,
            isFrontCamera: Boolean
        ): Int {
            if (bufferWidth <= bufferHeight) return 0
            val norm = ((inputRotationDegrees % 360) + 360) % 360
            return when (norm) {
                90, 270 -> norm
                else -> if (isFrontCamera) 270 else 90
            }
        }

        /**
         * Computes an upright-portrait OES texture matrix (`outMatrix = surfaceTexMatrix * M_screenToBuf`)
         * so portrait FBOs (live tiles, 3D LUT strip, matte FBO, bg plate, and Fast Snap) sample
         * the camera at 0° upright portrait orientation even when PreviewView's SurfaceView uses a
         * landscape buffer rotated by HWComposer.
         */
        internal fun computeBufferToUprightPortraitMatrix(
            surfaceTexMatrix: FloatArray,
            bufferWidth: Int,
            bufferHeight: Int,
            inputRotationDegrees: Int,
            isFrontCamera: Boolean,
            outMatrix: FloatArray,
            scratchRotMat: FloatArray? = null
        ) {
            val rotDeg = resolveBufferToUprightRotationDegrees(
                bufferWidth = bufferWidth,
                bufferHeight = bufferHeight,
                inputRotationDegrees = inputRotationDegrees,
                isFrontCamera = isFrontCamera
            )
            if (rotDeg == 0) {
                System.arraycopy(surfaceTexMatrix, 0, outMatrix, 0, 16)
                return
            }
            val rotMat = scratchRotMat ?: FloatArray(16)
            Matrix.setIdentityM(rotMat, 0)
            Matrix.translateM(rotMat, 0, 0.5f, 0.5f, 0f)
            Matrix.rotateM(rotMat, 0, rotDeg.toFloat(), 0f, 0f, 1f)
            Matrix.translateM(rotMat, 0, -0.5f, -0.5f, 0f)
            Matrix.multiplyMM(outMatrix, 0, surfaceTexMatrix, 0, rotMat, 0)
        }

        /**
         * Builds the matrix transforming target buffer UVs (`aTexCoord`) into 0° upright portrait
         * screen UVs (`vScreenUv`) by inverting the HWComposer rotation angle.
         */
        internal fun computeTargetBufferToScreenMatrix(
            rotationDegrees: Int,
            outMatrix: FloatArray
        ) {
            Matrix.setIdentityM(outMatrix, 0)
            val norm = ((rotationDegrees % 360) + 360) % 360
            if (norm == 0) return
            Matrix.translateM(outMatrix, 0, 0.5f, 0.5f, 0f)
            Matrix.rotateM(outMatrix, 0, -norm.toFloat(), 0f, 0f, 1f)
            Matrix.translateM(outMatrix, 0, -0.5f, -0.5f, 0f)
        }

        /**
         * Returns true when the 2x2 UV Jacobian determinant of an upright OES matrix is positive,
         * indicating horizontal mirror inversion relative to Android's native top-down Y-flip.
         */
        internal fun isUprightMatrixMirrored(matrix: FloatArray): Boolean {
            if (matrix.size < 6) return false
            val det = matrix[0] * matrix[5] - matrix[1] * matrix[4]
            return det > 0f
        }

        /**
         * Determines whether live filter/effect/LUT/frame preview tiles need an extra horizontal mirror pass.
         * Front camera preview cards MUST mirror to match the selfie viewfinder; back camera cards NEVER mirror.
         */
        internal fun shouldMirrorLiveTile(
            isFrontCamera: Boolean,
            uprightMatrix: FloatArray
        ): Boolean = isFrontCamera && !isUprightMatrixMirrored(uprightMatrix)

        /**
         * Computes a center-crop Aspect-Fill UV texture matrix transforming from [srcAspect] (e.g. 9:16
         * live viewfinder) to [dstAspect] (e.g. 4:5 filter/effect tile) without horizontal or vertical squishing.
         */
        internal fun computeAspectFillTextureMatrix(
            uprightMatrix: FloatArray,
            srcAspect: Float,
            dstAspect: Float,
            outMatrix: FloatArray,
            scratchCropMat: FloatArray? = null
        ) {
            val safeSrc = srcAspect.coerceAtLeast(0.1f)
            val safeDst = dstAspect.coerceAtLeast(0.1f)
            val scaleX = if (safeSrc > safeDst) safeDst / safeSrc else 1f
            val scaleY = if (safeSrc < safeDst) safeSrc / safeDst else 1f
            val cropMat = scratchCropMat ?: FloatArray(16)
            Matrix.setIdentityM(cropMat, 0)
            Matrix.translateM(cropMat, 0, 0.5f, 0.5f, 0f)
            Matrix.scaleM(cropMat, 0, scaleX, scaleY, 1f)
            Matrix.translateM(cropMat, 0, -0.5f, -0.5f, 0f)
            Matrix.multiplyMM(outMatrix, 0, uprightMatrix, 0, cropMat, 0)
        }

        internal fun matteShaderSourceForTest(): String = MATTE_FRAGMENT_SHADER
        internal fun unifiedShaderSourceForTest(): String = UNIFIED_FRAGMENT_SHADER
        internal fun kawaseDownsampleShaderSourceForTest(): String = KAWASE_DOWNSAMPLE_FRAGMENT_SHADER
        internal fun kawaseBlurShaderSourceForTest(): String = KAWASE_BLUR_FRAGMENT_SHADER
        internal fun temporalDenoiseShaderSourceForTest(): String = TEMPORAL_DENOISE_FRAGMENT_SHADER
        internal fun photoShaderSourceForTest(): String = PHOTO_2D_FRAGMENT_SHADER

        /**
         * Converts a manual white-balance Kelvin target (2200K..9000K, anchored at 5500K daylight = 1,1,1)
         * into normalized RGB channel multipliers (green normalized to 1.0f) for Camera2 RggbChannelVector
         * and real-time GPU fallback white balance.
         */
        fun kelvinToRgbMultipliers(kelvin: Int): Triple<Float, Float, Float> {
            val k = kelvin.coerceIn(2200, 9000)
            val t = (k - 5500f) / 3000f // -1.1 cool .. 0 neutral .. +1.16 warm
            val rawR = if (t >= 0f) 1f + t * 0.34f else (1f + t * 0.28f).coerceAtLeast(0.60f)
            val rawG = 1f + t * 0.035f
            val rawB = if (t >= 0f) (1f - t * 0.30f).coerceAtLeast(0.55f) else 1f - t * 0.38f
            val invG = 1f / rawG.coerceAtLeast(0.5f)
            return Triple(
                (rawR * invG).coerceIn(0.55f, 1.65f),
                1.0f,
                (rawB * invG).coerceIn(0.55f, 1.75f)
            )
        }

        /**
         * Zero-allocation Rec.709 luminance histogram computation into [outBins] (typically 32 bins, normalized 0..1).
         */
        fun computeLuminanceHistogramBins(
            rgba: ByteBuffer,
            width: Int,
            height: Int,
            outBins: FloatArray
        ) {
            val binCount = outBins.size
            if (binCount <= 0 || width <= 0 || height <= 0) return
            java.util.Arrays.fill(outBins, 0f)
            val totalBytes = width * height * 4
            if (rgba.capacity() < totalBytes) return
            val stride = if (width >= 120) 2 else 1
            var maxCount = 1f
            var y = 0
            while (y < height) {
                val rowOff = y * width * 4
                var x = 0
                while (x < width) {
                    val idx = rowOff + x * 4
                    val r = rgba.get(idx).toInt() and 0xFF
                    val g = rgba.get(idx + 1).toInt() and 0xFF
                    val b = rgba.get(idx + 2).toInt() and 0xFF
                    val luma = (0.2126f * r + 0.7152f * g + 0.0722f * b) / 255f
                    val bin = (luma * (binCount - 1)).toInt().coerceIn(0, binCount - 1)
                    val next = outBins[bin] + 1f
                    outBins[bin] = next
                    if (next > maxCount) maxCount = next
                    x += stride
                }
                y += stride
            }
            val invMax = 1f / maxCount
            for (i in 0 until binCount) {
                outBins[i] = (outBins[i] * invMax).coerceIn(0f, 1f)
            }
        }

        /**
         * Maps normalized Rec.709 luminance [0..1] to standard cinema monitor False Color IRE zones
         * matching the exact thresholds in [UNIFIED_FRAGMENT_SHADER].
         */
        fun evaluateFalseColorIreBand(luma: Float): String {
            val y = luma.coerceIn(0f, 1f)
            return when {
                y < 0.03f -> "CRUSHED_PURPLE"
                y < 0.10f -> "SHADOW_BLUE"
                y < 0.20f -> "LOW_CYAN"
                y in 0.42f..0.48f -> "MID_GREY_GREEN"
                y in 0.56f..0.66f -> "SKIN_PINK"
                y >= 0.92f -> "CLIPPED_RED"
                y >= 0.82f -> "HOT_AMBER"
                else -> "NEUTRAL_MONO"
            }
        }

        // 12-strip vertical triangle-strip mesh (26 vertices) enabling Samsung VDIS / Gyroflow
        // per-scanline rolling-shutter skew warp directly in the GPU vertex shader with 0 fragment overhead.
        private val STRIP_MESH_POS: FloatArray = FloatArray((STRIP_MESH_ROWS + 1) * 4).also { arr ->
            var idx = 0
            for (r in 0..STRIP_MESH_ROWS) {
                val y = -1f + 2f * (r.toFloat() / STRIP_MESH_ROWS.toFloat())
                arr[idx++] = -1f; arr[idx++] = y
                arr[idx++] = 1f; arr[idx++] = y
            }
        }
        private val STRIP_MESH_UV: FloatArray = FloatArray((STRIP_MESH_ROWS + 1) * 4).also { arr ->
            var idx = 0
            for (r in 0..STRIP_MESH_ROWS) {
                val v = r.toFloat() / STRIP_MESH_ROWS.toFloat()
                arr[idx++] = 0f; arr[idx++] = v
                arr[idx++] = 1f; arr[idx++] = v
            }
        }
        private const val STRIP_VERTEX_COUNT = (STRIP_MESH_ROWS + 1) * 2

        private const val VERTEX_SHADER = """
            attribute vec2 aPosition;
            attribute vec2 aTexCoord;
            uniform mat4 uTexMatrix;
            uniform mat4 uBufToScreenMat;
            varying vec2 vQuadUv;
            varying vec2 vScreenUv;
            varying vec2 vCamUv;
            void main() {
                gl_Position = vec4(aPosition, 0.0, 1.0);
                vQuadUv = aTexCoord;
                vScreenUv = (uBufToScreenMat * vec4(aTexCoord, 0.0, 1.0)).xy;
                vCamUv = (uTexMatrix * vec4(aTexCoord, 0.0, 1.0)).xy;
            }
        """

        // Ultra-minimal 1-instruction passthrough shader used whenever no effect/filter/transform is active.
        private const val PASSTHROUGH_FRAGMENT_SHADER = """
            #extension GL_OES_EGL_image_external : require
            #ifdef GL_FRAGMENT_PRECISION_HIGH
            precision highp float;
            #else
            precision mediump float;
            #endif
            uniform samplerExternalOES uTexSampler;
            varying vec2 vCamUv;
            void main() {
                gl_FragColor = texture2D(uTexSampler, vCamUv);
            }
        """

        // Meta Hybrid Stage 2 Temporal Consistency Matte Shader:
        // - When MediaPipe SelfieSegmenter 256p probability mask is active (uHasAiMask > 0.5),
        //   uses it directly as the semantic subject mask and applies motion-aware EMA temporal stabilization.
        // - Otherwise runs instant zero-AI difference matting (when background plate is locked)
        //   or hardware-face / tap-focus subject-anchored depth segmentation with temporal EMA smoothing.
        private const val MATTE_FRAGMENT_SHADER = """
            #extension GL_OES_EGL_image_external : require
            #ifdef GL_FRAGMENT_PRECISION_HIGH
            precision highp float;
            #else
            precision mediump float;
            #endif

            uniform samplerExternalOES uTexSampler;
            uniform sampler2D uPrevMaskSampler;
            uniform sampler2D uBgPlateSampler;
            uniform sampler2D uAiMaskSampler;
            uniform mat4 uTexMatrix;
            uniform float uHasBgPlate;
            uniform float uHasAiMask;
            uniform float uAiMaskFlipX;
            uniform float uMaskInit;
            uniform float uThreshold;
            uniform float uSoftness;
            uniform float uPortraitMode;
            uniform float uHasFace;
            uniform vec2 uFaceCenter;
            uniform vec2 uFaceRadii;
            uniform vec2 uFocusPoint;
            uniform float uUserFocusActive;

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
                float rawAlpha = 0.0;
                float rawDepth = 0.0;
                float soft = max(uSoftness, 0.06);

                if (uHasAiMask > 0.5) {
                    // Android AI mask bytes are top-down unmirrored; match horizontal front-camera preview mirroring via uAiMaskFlipX.
                    float flipAiX = step(0.5, uAiMaskFlipX);
                    vec2 aiUv = vec2(mix(vQuadUv.x, 1.0 - vQuadUv.x, flipAiX), 1.0 - vQuadUv.y);
                    vec2 px = vec2(1.0 / 320.0);
                    vec4 aiC = texture2D(uAiMaskSampler, aiUv);
                    vec4 aiR = texture2D(uAiMaskSampler, clamp(aiUv + vec2(px.x, 0.0), vec2(0.0), vec2(1.0)));
                    vec4 aiL = texture2D(uAiMaskSampler, clamp(aiUv - vec2(px.x, 0.0), vec2(0.0), vec2(1.0)));
                    vec4 aiU = texture2D(uAiMaskSampler, clamp(aiUv + vec2(0.0, px.y), vec2(0.0), vec2(1.0)));
                    vec4 aiD = texture2D(uAiMaskSampler, clamp(aiUv - vec2(0.0, px.y), vec2(0.0), vec2(1.0)));
                    float m = aiC.r * 0.44 + (aiR.r + aiL.r + aiU.r + aiD.r) * 0.14;
                    float aiDepth = aiC.a * 0.44 + (aiR.a + aiL.a + aiU.a + aiD.a) * 0.14;

                    float aiAlpha;
                    if (uPortraitMode > 0.5) {
                        aiAlpha = smoothstep(0.32 - soft * 0.08, 0.68 + soft * 0.08, m);
                    } else {
                        float threshShift = clamp(uThreshold - 0.36, -0.25, 0.35);
                        float lowEdge = clamp(0.32 + threshShift - soft * 0.25, 0.05, 0.85);
                        float highEdge = clamp(0.68 + threshShift + soft * 0.25, lowEdge + 0.08, 0.96);
                        aiAlpha = smoothstep(lowEdge, highEdge, m);
                    }
                    rawDepth = aiDepth;

                    // Real Portrait Focus Adjust: if user explicitly tapped OFF the person onto another object,
                    // isolate the tapped subject dynamically by color-affinity vs upper perimeter background without oval cropping.
                    if (uPortraitMode > 0.5 && uUserFocusActive > 0.5) {
                        vec2 focusAiUv = vec2(mix(uFocusPoint.x, 1.0 - uFocusPoint.x, flipAiX), 1.0 - uFocusPoint.y);
                        float aiAtFocus = texture2D(uAiMaskSampler, clamp(focusAiUv, vec2(0.0), vec2(1.0))).r;
                        if (aiAtFocus < 0.42) {
                            vec3 focusRgb0 = sampleCam(uFocusPoint);
                            vec3 focusRgb1 = sampleCam(uFocusPoint + vec2(0.024, 0.0));
                            vec3 focusRgb2 = sampleCam(uFocusPoint - vec2(0.024, 0.0));
                            vec3 focusRgb3 = sampleCam(uFocusPoint + vec2(0.0, 0.024));
                            vec3 focusRgb4 = sampleCam(uFocusPoint - vec2(0.0, 0.024));
                            vec3 curRgb = max(texture2D(uTexSampler, vCamUv).rgb, vec3(0.0));
                            float fgDist = min(
                                colorDist(curRgb, focusRgb0),
                                min(
                                    min(colorDist(curRgb, focusRgb1), colorDist(curRgb, focusRgb2)),
                                    min(colorDist(curRgb, focusRgb3), colorDist(curRgb, focusRgb4))
                                )
                            );
                            float bgD = min(
                                min(colorDist(curRgb, sampleCam(vec2(0.04, 0.95))), colorDist(curRgb, sampleCam(vec2(0.96, 0.95)))),
                                min(colorDist(curRgb, sampleCam(vec2(0.04, 0.76))), colorDist(curRgb, sampleCam(vec2(0.96, 0.76))))
                            );
                            float objMatch = 1.0 - smoothstep(0.05, 0.24, fgDist);
                            float marginVsBg = smoothstep(-0.01, 0.14, bgD - fgDist);
                            float gentleEnvelope = 1.0 - smoothstep(0.55, 1.15, length(vQuadUv - uFocusPoint));
                            rawAlpha = clamp(max(marginVsBg, objMatch) * mix(1.0, gentleEnvelope, 0.28) * (1.0 - aiAlpha * 0.85), 0.0, 1.0);
                            rawDepth = clamp((1.0 - rawAlpha) * mix(0.32, 1.0, vQuadUv.y * 0.45 + 0.55), 0.0, 1.0);
                        } else {
                            rawAlpha = aiAlpha;
                        }
                    } else {
                        rawAlpha = aiAlpha;
                    }
                } else {
                    vec3 rgb = max(texture2D(uTexSampler, vCamUv).rgb, vec3(0.0));
                    vec2 stepUv = vec2(1.0 / 240.0, 1.0 / 426.0) * 1.35;
                    vec3 nR = sampleCam(vQuadUv + vec2(stepUv.x, 0.0));
                    vec3 nL = sampleCam(vQuadUv - vec2(stepUv.x, 0.0));
                    vec3 nU = sampleCam(vQuadUv + vec2(0.0, stepUv.y));
                    vec3 nD = sampleCam(vQuadUv - vec2(0.0, stepUv.y));
                    vec3 smoothRgb = rgb * 0.40 + (nR + nL + nU + nD) * 0.15;
                    float edgeMag = length(nR - nL) + length(nU - nD);

                    if (uHasBgPlate > 0.5) {
                        vec3 plate = texture2D(uBgPlateSampler, vQuadUv).rgb;
                        float d = colorDist(smoothRgb, plate);
                        float thresh = mix(0.09, 0.36, uThreshold);
                        rawAlpha = smoothstep(thresh, thresh + soft * 0.65, d);
                        rawDepth = clamp((1.0 - rawAlpha) * mix(0.35, 1.0, vQuadUv.y * 0.45 + 0.55), 0.0, 1.0);
                    } else {
                        // Dynamic Camera-Driven Edge + Upper-Perimeter Background vs Subject Anchor Segmentation (shape-adaptive, zero oval bias)
                        vec2 anchor = (uPortraitMode > 0.5)
                            ? ((uUserFocusActive > 0.5) ? uFocusPoint : ((uHasFace > 0.5) ? uFaceCenter : uFocusPoint))
                            : ((uUserFocusActive > 0.5) ? uFocusPoint : ((uHasFace > 0.5) ? uFaceCenter : vec2(0.50, 0.54)));

                        // Upper-frame perimeter points (y >= 0.76) avoid sampling user shoulders/clothing as background
                        vec3 bg0 = sampleCam(vec2(0.04, 0.96));
                        vec3 bg1 = sampleCam(vec2(0.50, 0.97));
                        vec3 bg2 = sampleCam(vec2(0.96, 0.96));
                        vec3 bg3 = sampleCam(vec2(0.03, 0.76));
                        vec3 bg4 = sampleCam(vec2(0.97, 0.76));
                        vec3 bg5 = sampleCam(vec2(0.18, 0.97));
                        vec3 bg6 = sampleCam(vec2(0.82, 0.97));
                        float bgDist = min(
                            min(
                                min(colorDist(smoothRgb, bg0), colorDist(smoothRgb, bg1)),
                                min(colorDist(smoothRgb, bg2), colorDist(smoothRgb, bg3))
                            ),
                            min(colorDist(smoothRgb, bg4), min(colorDist(smoothRgb, bg5), colorDist(smoothRgb, bg6)))
                        );

                        // Multi-point subject seed palette sampled dynamically from live camera around anchor
                        vec3 fg0 = sampleCam(anchor);
                        vec3 fg1 = sampleCam(anchor + vec2(0.045, 0.0));
                        vec3 fg2 = sampleCam(anchor - vec2(0.045, 0.0));
                        vec3 fg3 = sampleCam(vec2(anchor.x, clamp(anchor.y - 0.14, 0.08, 0.92)));
                        float fgDist = min(
                            min(colorDist(smoothRgb, fg0), colorDist(smoothRgb, fg1)),
                            min(colorDist(smoothRgb, fg2), colorDist(smoothRgb, fg3))
                        );

                        vec2 cbcr = rgbToCbCr(smoothRgb);
                        float skinCb = 1.0 - smoothstep(0.06, 0.16, abs(cbcr.x + 0.085));
                        float skinCr = 1.0 - smoothstep(0.06, 0.16, abs(cbcr.y - 0.145));
                        float luma = dot(smoothRgb, vec3(0.299, 0.587, 0.114));
                        float skinScore = skinCb * skinCr * smoothstep(0.12, 0.26, luma) * smoothstep(0.97, 0.84, luma);

                        float thresh = mix(0.10, 0.34, uThreshold);
                        float distinctFromBg = smoothstep(thresh * 0.55, thresh + soft * 0.55, bgDist);
                        float relativeWin = smoothstep(-0.02, 0.15, (bgDist - fgDist) + skinScore * 0.12);
                        float fgAffinity = 1.0 - smoothstep(0.05, 0.24, fgDist);
                        float edgeSnap = smoothstep(0.05, 0.22, edgeMag);

                        float borderX = smoothstep(0.012, 0.075, vQuadUv.x) * smoothstep(0.012, 0.075, 1.0 - vQuadUv.x);
                        float borderTop = smoothstep(0.012, 0.065, 1.0 - vQuadUv.y);
                        float interiorMask = borderX * borderTop;

                        float farCornerGuard = 1.0 - smoothstep(0.68, 1.24, length(vQuadUv - anchor));
                        float segScore = max(distinctFromBg * relativeWin, distinctFromBg * fgAffinity * 0.92);
                        segScore = mix(segScore, smoothstep(0.24, 0.72, segScore), edgeSnap * 0.55);
                        rawAlpha = clamp(segScore * interiorMask * mix(1.0, farCornerGuard, 0.22), 0.0, 1.0);
                        rawDepth = clamp((1.0 - rawAlpha) * mix(0.35, 1.0, vQuadUv.y * 0.45 + 0.55), 0.0, 1.0);
                    }
                }

                float finalAlpha = rawAlpha;
                float finalDepth = rawDepth;
                if (uMaskInit > 0.5) {
                    vec2 prevSample = texture2D(uPrevMaskSampler, vQuadUv).rg;
                    // Motion-aware temporal EMA: locks static edges completely still while allowing fast hands to update immediately
                    float diff = abs(rawAlpha - prevSample.r);
                    float temporalWeight = mix(0.54, 0.12, smoothstep(0.15, 0.52, diff));
                    finalAlpha = mix(rawAlpha, prevSample.r, temporalWeight);
                    float diffD = abs(rawDepth - prevSample.g);
                    float temporalWeightD = mix(0.58, 0.14, smoothstep(0.15, 0.52, diffD));
                    finalDepth = mix(rawDepth, prevSample.g, temporalWeightD);
                }

                gl_FragColor = vec4(finalAlpha, finalDepth, finalAlpha, 1.0);
            }
        """

        // Single-pass flagship unified camera shader combining:
        // 1. Samsung VDIS 12-strip rolling-shutter + 360° Horizon Lock + micro-shake homography
        // 2. Meta Stage 3 Joint Bilateral RGB Edge-Guided Matte Upsampling
        // 3. Linear-Light Variable-Aperture Specular Bokeh (f/1.4..f/16) + Apple 3D Studio Relighting + 10 Studio Modes
        // 4. Apple 2D Photographic Styles (Tone/Color pad) with YCbCr Skin-Tone Protection
        // 5. True YCbCr Chroma Key + Channel-Clamped Spill Suppression (zero neon halo)
        // 6. Nothing Camera zero-copy Color Matrix + Retouch + Halation + Vignette + Procedural Film Grain
        private const val UNIFIED_FRAGMENT_SHADER = """
            #extension GL_OES_EGL_image_external : require
            #ifdef GL_FRAGMENT_PRECISION_HIGH
            precision highp float;
            #else
            precision mediump float;
            #endif

            uniform samplerExternalOES uTexSampler;
            uniform sampler2D uBgPhotoSampler;
            uniform samplerExternalOES uBgVideoSampler;
            uniform sampler2D uMatteSampler;
            uniform sampler2D uLut3dSampler;
            uniform sampler2D uBokehSampler;
            uniform sampler2D uTemporalSampler;
            uniform mat4 uTexMatrix;
            uniform mat4 uScreenToCamMat;
            uniform mat4 uBgVideoMatrix;
            uniform float uHasBokehPyramid;
            uniform float uHasTemporalDenoise;
            uniform float uProLog;
            uniform float uInputIsHlg;
            uniform float uHwFocusDiopters;
            uniform float uHwAperture;
            uniform float uHasLut3d;
            uniform float uLut3dSize;
            uniform float uLutAtlasIndex;
            uniform float uLutAtlasMaxSlots;
            uniform float uLutAtlasIntensity;

            uniform float uHasMotion;
            uniform float uRollCos;
            uniform float uRollSin;
            uniform float uTotalScale;
            uniform float uAspect;
            uniform vec2 uCombinedOffset;
            uniform float uRollingShutterSkew;

            uniform float uApplyMatrix;
            uniform vec4 uRowR;
            uniform vec4 uRowG;
            uniform vec4 uRowB;

            uniform float uStyleTone;
            uniform float uStyleColor;
            uniform float uStyleSkinProtect;
            uniform float uStylePalette;

            uniform float uSkinSmooth;
            uniform float uBlurRadius;
            uniform float uRadialDepthBlur;
            uniform float uGlow;
            uniform float uVignette;
            uniform float uGrain;
            uniform float uGrainSeed;

            uniform float uStudioMode;
            uniform float uStudioSpotlight;
            uniform float uStudioFalloff;
            uniform float uStudioHighKey;
            uniform float uStudioStageBlack;
            uniform float uStudioStageWhite;
            uniform float uStudioCutoutBackdrop;
            uniform float uStudioColorPop;
            uniform float uStudioCinematicBokeh;
            uniform float uStudioRimGlow;
            uniform float uStudioRelightKind;
            uniform vec3 uStudioCutoutColor;
            uniform float uHasMatte;
            uniform float uMatteFlipX;
            uniform vec2 uPortraitAnchor;
            uniform vec2 uFaceRadii;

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
            uniform float uBgAspect;
            uniform float uLightWrap;

            uniform float uNightBoost;
            uniform float uAnamorphicFactor;
            uniform vec3 uManualWbGains;
            uniform float uIsPreviewTarget;
            uniform float uFocusPeaking;
            uniform float uZebraThreshold;
            uniform float uFalseColor;
            uniform float uCineMist;
            uniform float uSplitPosition;
            uniform float uLightTrails;
            uniform float uShowDepthMap;

            varying vec2 vQuadUv;
            varying vec2 vScreenUv;
            varying vec2 vCamUv;

            vec3 srgbToLinear(vec3 c) {
                return pow(max(c, vec3(0.0)), vec3(2.2));
            }

            vec3 linearToSrgb(vec3 c) {
                return pow(max(c, vec3(0.0)), vec3(1.0 / 2.2));
            }

            vec3 hlgOetfToLinear(vec3 hlg) {
                vec3 e = clamp(hlg, vec3(0.0), vec3(1.0));
                float a = 0.17883277;
                float b = 0.28466892;
                float c = 0.55991073;
                vec3 lo = (e * e) / 3.0;
                vec3 hi = (exp((e - vec3(c)) / a) + vec3(b)) / 12.0;
                return mix(lo, hi, step(vec3(0.5), e));
            }

            vec3 bt2020To709(vec3 c) {
                return clamp(vec3(
                    dot(c, vec3(1.6605, -0.5876, -0.0728)),
                    dot(c, vec3(-0.1246, 1.1329, -0.0083)),
                    dot(c, vec3(-0.0182, -0.1006, 1.1187))
                ), vec3(0.0), vec3(4.0));
            }

            vec3 acesFilmicHighlightShoulder(vec3 lin) {
                vec3 knee = step(vec3(0.72), lin);
                vec3 num = lin * (2.51 * lin + vec3(0.03));
                vec3 den = lin * (2.43 * lin + vec3(0.59)) + vec3(0.14);
                vec3 compressed = clamp(num / max(den, vec3(0.001)), vec3(0.0), vec3(1.0));
                float luma = dot(lin, vec3(0.2126, 0.7152, 0.0722));
                float rollW = smoothstep(0.62, 1.25, luma);
                return mix(lin, compressed, rollW * max(knee.r, max(knee.g, knee.b)));
            }

            // Cinema Pro Log OETF curve (Apple Log / LogC inspired) preserving highlight & shadow latitude for LUT grading
            vec3 linearToProLog(vec3 lin) {
                vec3 safeLin = max(lin, vec3(0.0));
                vec3 logCurve = (0.24719 * log(safeLin * 5.55556 + vec3(0.05227)) / 2.302585) + vec3(0.38554);
                return clamp(logCurve, vec3(0.0), vec3(1.0));
            }

            vec2 rgbToCbCr(vec3 rgb) {
                float cb = -0.168736 * rgb.r - 0.331264 * rgb.g + 0.5 * rgb.b;
                float cr = 0.5 * rgb.r - 0.418688 * rgb.g - 0.081312 * rgb.b;
                return vec2(cb, cr);
            }

            float computeSkinWeight(vec3 rgb) {
                vec2 cbcr = rgbToCbCr(rgb);
                float cbW = 1.0 - smoothstep(0.055, 0.16, abs(cbcr.x + 0.085));
                float crW = 1.0 - smoothstep(0.055, 0.16, abs(cbcr.y - 0.145));
                float luma = dot(rgb, vec3(0.299, 0.587, 0.114));
                return clamp(cbW * crW * smoothstep(0.10, 0.24, luma) * smoothstep(0.98, 0.85, luma), 0.0, 1.0);
            }

            vec2 screenToCam(vec2 screenUv) {
                return (uScreenToCamMat * vec4(clamp(screenUv, vec2(0.0), vec2(1.0)), 0.0, 1.0)).xy;
            }

            vec2 toMatteSpace(vec2 uv) {
                return vec2(mix(uv.x, 1.0 - uv.x, step(0.5, uMatteFlipX)), uv.y);
            }

            // Meta Stage 3: Joint Bilateral / RGB Edge-Guided Upsampling snapping 160p/256p (alpha, depth)
            // cleanly onto razor-sharp full-resolution camera RGB boundaries in upright screen space
            vec2 sampleEdgeGuidedMatte(vec2 matteUv, vec3 centerRgb, float softness) {
                vec2 mStep = vec2(1.0 / 240.0, 1.0 / 426.0) * (0.95 + softness * 1.6);

                vec2 m0 = texture2D(uMatteSampler, toMatteSpace(matteUv)).rg;
                float wSum = 1.0;
                vec2 mSum = m0;

                vec2 uv1 = clamp(matteUv + vec2(mStep.x, 0.0), vec2(0.0), vec2(1.0));
                vec3 r1 = texture2D(uTexSampler, screenToCam(uv1)).rgb;
                float w1 = exp(-dot(centerRgb - r1, centerRgb - r1) * 20.0);
                mSum += texture2D(uMatteSampler, toMatteSpace(uv1)).rg * w1;
                wSum += w1;

                vec2 uv2 = clamp(matteUv - vec2(mStep.x, 0.0), vec2(0.0), vec2(1.0));
                vec3 r2 = texture2D(uTexSampler, screenToCam(uv2)).rgb;
                float w2 = exp(-dot(centerRgb - r2, centerRgb - r2) * 20.0);
                mSum += texture2D(uMatteSampler, toMatteSpace(uv2)).rg * w2;
                wSum += w2;

                vec2 uv3 = clamp(matteUv + vec2(0.0, mStep.y), vec2(0.0), vec2(1.0));
                vec3 r3 = texture2D(uTexSampler, screenToCam(uv3)).rgb;
                float w3 = exp(-dot(centerRgb - r3, centerRgb - r3) * 20.0);
                mSum += texture2D(uMatteSampler, toMatteSpace(uv3)).rg * w3;
                wSum += w3;

                vec2 uv4 = clamp(matteUv - vec2(0.0, mStep.y), vec2(0.0), vec2(1.0));
                vec3 r4 = texture2D(uTexSampler, screenToCam(uv4)).rgb;
                float w4 = exp(-dot(centerRgb - r4, centerRgb - r4) * 20.0);
                mSum += texture2D(uMatteSampler, toMatteSpace(uv4)).rg * w4;
                wSum += w4;

                vec2 guided = mSum / max(wSum, 0.001);
                float edgeW = clamp(0.07 + softness * 0.36, 0.06, 0.28);
                return vec2(smoothstep(0.42 - edgeW, 0.54 + edgeW, guided.r), clamp(guided.g, 0.0, 1.0));
            }

            float fastHash(vec2 p) {
                vec3 p3 = fract(vec3(p.xyx) * 0.1031);
                p3 += dot(p3, p3.yzx + 33.33);
                return fract((p3.x + p3.y) * p3.z);
            }

            vec2 aspectFillUv(vec2 uv, float targetAspect, float mediaAspect) {
                vec2 centered = uv - vec2(0.5);
                if (mediaAspect > targetAspect) {
                    centered.x *= (targetAspect / max(mediaAspect, 0.05));
                } else {
                    centered.y *= (mediaAspect / max(targetAspect, 0.05));
                }
                return centered + vec2(0.5);
            }

            // Half-texel-safe trilinear 3D LUT lookup supporting both single-row .cube strips (maxSlots=1)
            // and 16-slot Nothing-style CubeLutAtlas textures (maxSlots=16) with zero slice/row bleed.
            vec3 sample2DStripLut(vec3 c) {
                vec3 clamped = clamp(c, 0.0, 1.0);
                float n = max(uLut3dSize, 2.0);
                float maxIdx = n - 1.0;
                float slots = max(uLutAtlasMaxSlots, 1.0);

                float bluePos = clamped.b * maxIdx;
                float slice0 = floor(bluePos);
                float slice1 = min(slice0 + 1.0, maxIdx);
                float fracB = bluePos - slice0;

                float invAtlasW = 1.0 / (n * n);
                float invAtlasH = 1.0 / (n * slots);

                float uLocal = (0.5 + clamped.r * maxIdx) * invAtlasW;
                float u0 = (slice0 / n) + uLocal;
                float u1 = (slice1 / n) + uLocal;
                float v = (uLutAtlasIndex * n + 0.5 + clamped.g * maxIdx) * invAtlasH;

                vec3 col0 = texture2D(uLut3dSampler, vec2(u0, v)).rgb;
                vec3 col1 = texture2D(uLut3dSampler, vec2(u1, v)).rgb;
                return mix(col0, col1, fracB);
            }

            void main() {
                vec2 screenUv = clamp(vScreenUv, vec2(0.0), vec2(1.0));
                vec2 camUv = vCamUv;
                vec2 matteUv = screenUv;
                float inBounds = 1.0;

                if (uHasMotion > 0.5) {
                    // Samsung VDIS per-scanline rolling shutter skew + 360° Horizon Lock + micro-shake homography
                    float scanSkew = uRollingShutterSkew * (screenUv.y - 0.5);
                    vec2 centered = (screenUv + vec2(scanSkew, 0.0) - vec2(0.5) - uCombinedOffset) / max(uTotalScale, 0.5);
                    vec2 metric = vec2(centered.x * uAspect, centered.y);
                    vec2 rot = vec2(
                        metric.x * uRollCos - metric.y * uRollSin,
                        metric.x * uRollSin + metric.y * uRollCos
                    );
                    vec2 warped = vec2(rot.x / max(uAspect, 0.1), rot.y) + vec2(0.5);
                    inBounds = step(0.0, warped.x) * step(warped.x, 1.0) * step(0.0, warped.y) * step(warped.y, 1.0);
                    vec2 clampedWarped = clamp(warped, vec2(0.0), vec2(1.0));
                    matteUv = clampedWarped;
                    camUv = screenToCam(clampedWarped);
                }

                if (uAnamorphicFactor > 1.01) {
                    vec2 anamUv = vec2(matteUv.x, (matteUv.y - 0.5) * uAnamorphicFactor + 0.5);
                    inBounds *= step(0.0, anamUv.y) * step(anamUv.y, 1.0);
                    vec2 clampedAnam = clamp(anamUv, vec2(0.0), vec2(1.0));
                    matteUv = clampedAnam;
                    camUv = screenToCam(clampedAnam);
                }

                vec4 baseSample = texture2D(uTexSampler, camUv);
                vec3 sampledRaw = max(baseSample.rgb, vec3(0.0));
                vec3 rawRgb = (uInputIsHlg > 0.5)
                    ? clamp(linearToSrgb(acesFilmicHighlightShoulder(bt2020To709(hlgOetfToLinear(sampledRaw)))), 0.0, 1.0)
                    : sampledRaw;
                if (uHasTemporalDenoise > 0.5 && uNightBoost > 0.01) {
                    vec3 tClean = texture2D(uTemporalSampler, clamp(matteUv, vec2(0.003), vec2(0.997))).rgb;
                    float motionDiff = length(rawRgb - tClean);
                    float shadowWeight = 1.0 - smoothstep(0.18, 0.62, dot(rawRgb, vec3(0.299, 0.587, 0.114)));
                    float staticBlend = (1.0 - smoothstep(0.04, 0.16, motionDiff)) * (0.42 + 0.40 * shadowWeight) * clamp(uNightBoost, 0.0, 1.0);
                    rawRgb = mix(rawRgb, tClean, staticBlend);
                }
                if (uHasTemporalDenoise > 0.5 && uLightTrails > 0.01) {
                    vec3 trailPrev = texture2D(uTemporalSampler, clamp(matteUv, vec2(0.003), vec2(0.997))).rgb;
                    float trailLuma = dot(trailPrev, vec3(0.2126, 0.7152, 0.0722));
                    float highlightMask = smoothstep(0.32, 0.85, trailLuma);
                    vec3 peakHold = max(rawRgb, trailPrev * (0.86 + 0.12 * clamp(uLightTrails, 0.0, 1.0)));
                    rawRgb = mix(rawRgb, peakHold, clamp(uLightTrails, 0.0, 1.0) * (0.35 + 0.65 * highlightMask));
                }
                rawRgb = clamp(rawRgb * uManualWbGains, 0.0, 1.0);
                vec3 rgb = rawRgb;

                // Evaluate edge-guided subject matte + continuous depth once in upright screen space
                float subjectMask = 1.0;
                float subjectDepth = 0.0;
                if (uHasMatte > 0.5) {
                    float matteSoft = (uChromaEnabled > 0.5) ? uChromaSoftness : 0.14;
                    vec2 matteData = sampleEdgeGuidedMatte(matteUv, rawRgb, matteSoft);
                    subjectMask = matteData.x * inBounds;
                    subjectDepth = matteData.y;
                }

                // 1. Pro DSLR Continuous-Depth Dual-Kawase Pyramid + Optical CoC Bokeh (f/1.4 progressive DOF -> f/16 tack-sharp!)
                if (uBlurRadius > 0.01) {
                    float bgBlurWeight = uBlurRadius;
                    float focusDepth = 0.0;
                    float isBgFocused = 0.0;
                    if (uRadialDepthBlur > 0.5) {
                        if (uHasMatte > 0.5) {
                            vec2 fAnc = toMatteSpace(clamp(uPortraitAnchor, vec2(0.02), vec2(0.98)));
                            float fd0 = texture2D(uMatteSampler, fAnc).g;
                            float fd1 = texture2D(uMatteSampler, clamp(fAnc + vec2(0.014, 0.0), vec2(0.01), vec2(0.99))).g;
                            float fd2 = texture2D(uMatteSampler, clamp(fAnc - vec2(0.014, 0.0), vec2(0.01), vec2(0.99))).g;
                            float fd3 = texture2D(uMatteSampler, clamp(fAnc + vec2(0.0, 0.014), vec2(0.01), vec2(0.99))).g;
                            float fd4 = texture2D(uMatteSampler, clamp(fAnc - vec2(0.0, 0.014), vec2(0.01), vec2(0.99))).g;
                            focusDepth = clamp(fd0 * 0.40 + (fd1 + fd2 + fd3 + fd4) * 0.15, 0.0, 0.94);

                            float diopterSlope = clamp(1.0 + uHwFocusDiopters * 0.14, 1.0, 1.45);
                            float focalBandInner = mix(0.09, 0.028, clamp(uBlurRadius, 0.0, 1.0));
                            float focalBandOuter = mix(0.92, 0.56, clamp(uBlurRadius, 0.0, 1.0)) / diopterSlope;
                            float cocFromDepth = smoothstep(focalBandInner, max(focalBandInner + 0.12, focalBandOuter), abs(subjectDepth - focusDepth));
                            isBgFocused = smoothstep(0.20, 0.44, focusDepth);
                            float fgSharpSafety = 1.0 - smoothstep(0.58, 0.94, subjectMask) * 0.88;
                            float dynamicFocusLock = mix(fgSharpSafety, 1.0, isBgFocused);
                            float pixelCoc = clamp(cocFromDepth * dynamicFocusLock, 0.0, 1.0);
                            bgBlurWeight *= pixelCoc;
                        } else {
                            vec3 anchorRgb = texture2D(uTexSampler, screenToCam(clamp(uPortraitAnchor, vec2(0.02), vec2(0.98)))).rgb;
                            float colDiff = length(rawRgb - anchorRgb) * 0.72 + abs(dot(rawRgb - anchorRgb, vec3(0.299, 0.587, 0.114))) * 0.48;
                            float envFocus = 1.0 - smoothstep(0.32, 0.92, distance(matteUv, uPortraitAnchor));
                            float dynamicInFocus = (1.0 - smoothstep(0.08, 0.34, colDiff)) * mix(0.55, 1.0, envFocus);
                            bgBlurWeight *= clamp(1.0 - dynamicInFocus, 0.0, 1.0);
                        }
                    }
                    if (bgBlurWeight > 0.01) {
                        float coc = pow(clamp(bgBlurWeight, 0.0, 1.0), 1.10);
                        vec3 linCur = srgbToLinear(rgb);
                        if (uHasBokehPyramid > 0.5) {
                            // Sample multi-pass Dual-Kawase offscreen FBO pyramid (stored with reversible highlight compression)
                            vec3 pyrEnc = texture2D(uBokehSampler, clamp(matteUv, vec2(0.004), vec2(0.996))).rgb;
                            vec3 linPyr = srgbToLinear(pyrEnc);
                            linPyr = linPyr / max(vec3(1.0) - linPyr * 0.28, vec3(0.08));

                            // Subtle 4-tap local optical transition disc for silky mid-CoC shoulder/hair falloff
                            float microRad = coc * (uStudioCinematicBokeh > 0.5 ? 0.020 : 0.014);
                            vec2 ms = vec2(microRad / max(uAspect, 0.45), microRad);
                            vec3 s1 = srgbToLinear(texture2D(uTexSampler, screenToCam(clamp(matteUv + vec2(ms.x, ms.y), vec2(0.004), vec2(0.996)))).rgb);
                            vec3 s2 = srgbToLinear(texture2D(uTexSampler, screenToCam(clamp(matteUv + vec2(-ms.x, ms.y), vec2(0.004), vec2(0.996)))).rgb);
                            vec3 s3 = srgbToLinear(texture2D(uTexSampler, screenToCam(clamp(matteUv + vec2(ms.x, -ms.y), vec2(0.004), vec2(0.996)))).rgb);
                            vec3 s4 = srgbToLinear(texture2D(uTexSampler, screenToCam(clamp(matteUv + vec2(-ms.x, -ms.y), vec2(0.004), vec2(0.996)))).rgb);
                            vec3 linMicro = (linCur + s1 + s2 + s3 + s4) * 0.2;

                            vec3 linBokeh = mix(linMicro, linPyr, smoothstep(0.10, 0.48, coc));
                            vec3 bokehRgb = linearToSrgb(acesFilmicHighlightShoulder(linBokeh));
                            rgb = mix(rgb, bokehRgb, clamp(bgBlurWeight * 1.45, 0.0, 1.0));
                        } else {
                            // Full 16-tap Golden-Angle linear-light fallback if Dual-Kawase pyramid FBO is unavailable
                            float baseRad = coc * (uStudioCinematicBokeh > 0.5 ? 0.082 : 0.064);
                            vec2 radScale = vec2(baseRad / max(uAspect, 0.45), baseRad);
                            float specGain = uStudioCinematicBokeh > 0.5 ? 7.2 : 4.2;

                            float l0 = dot(linCur, vec3(0.2126, 0.7152, 0.0722));
                            float wSum = 1.0 + pow(max(0.0, l0 - 0.36) * 2.4, 2.0) * specGain;
                            vec3 linSum = linCur * wSum;

                            vec2 g0 = vec2(0.177, 0.000) * radScale;
                            vec2 g1 = vec2(-0.226, 0.207) * radScale;
                            vec2 g2 = vec2(0.035, -0.394) * radScale;
                            vec2 g3 = vec2(0.285, 0.371) * radScale;
                            vec2 g4 = vec2(-0.522, -0.092) * radScale;
                            vec2 g5 = vec2(0.495, -0.314) * radScale;
                            vec2 g6 = vec2(-0.165, 0.616) * radScale;
                            vec2 g7 = vec2(-0.316, -0.608) * radScale;
                            vec2 g8 = vec2(0.685, 0.250) * radScale;
                            vec2 g9 = vec2(-0.713, 0.294) * radScale;
                            vec2 g10 = vec2(0.343, -0.734) * radScale;
                            vec2 g11 = vec2(0.254, 0.809) * radScale;
                            vec2 g12 = vec2(-0.764, -0.443) * radScale;
                            vec2 g13 = vec2(0.897, -0.197) * radScale;
                            vec2 g14 = vec2(-0.547, 0.779) * radScale;
                            vec2 g15 = vec2(-0.127, -0.976) * radScale;

                            vec3 s; float ls; float w; float fgGuard; float sCoc; float fgP; vec2 suv; vec2 tm;
                            suv = clamp(matteUv + g0, vec2(0.004), vec2(0.996)); fgGuard = 1.0; if (uHasMatte > 0.5) { tm = texture2D(uMatteSampler, toMatteSpace(suv)).rg; sCoc = smoothstep(0.04, 0.18, abs(tm.g - focusDepth)); fgP = mix(1.0 - smoothstep(0.28, 0.72, tm.r), sCoc, 0.68); fgGuard = mix(fgP, sCoc, isBgFocused); } s = srgbToLinear(texture2D(uTexSampler, screenToCam(suv)).rgb); ls = dot(s, vec3(0.2126, 0.7152, 0.0722)); w = (1.0 + pow(max(0.0, ls - 0.36) * 2.4, 2.0) * specGain) * fgGuard; linSum += s * w; wSum += w;
                            suv = clamp(matteUv + g1, vec2(0.004), vec2(0.996)); fgGuard = 1.0; if (uHasMatte > 0.5) { tm = texture2D(uMatteSampler, toMatteSpace(suv)).rg; sCoc = smoothstep(0.04, 0.18, abs(tm.g - focusDepth)); fgP = mix(1.0 - smoothstep(0.28, 0.72, tm.r), sCoc, 0.68); fgGuard = mix(fgP, sCoc, isBgFocused); } s = srgbToLinear(texture2D(uTexSampler, screenToCam(suv)).rgb); ls = dot(s, vec3(0.2126, 0.7152, 0.0722)); w = (1.0 + pow(max(0.0, ls - 0.36) * 2.4, 2.0) * specGain) * fgGuard; linSum += s * w; wSum += w;
                            suv = clamp(matteUv + g2, vec2(0.004), vec2(0.996)); fgGuard = 1.0; if (uHasMatte > 0.5) { tm = texture2D(uMatteSampler, toMatteSpace(suv)).rg; sCoc = smoothstep(0.04, 0.18, abs(tm.g - focusDepth)); fgP = mix(1.0 - smoothstep(0.28, 0.72, tm.r), sCoc, 0.68); fgGuard = mix(fgP, sCoc, isBgFocused); } s = srgbToLinear(texture2D(uTexSampler, screenToCam(suv)).rgb); ls = dot(s, vec3(0.2126, 0.7152, 0.0722)); w = (1.0 + pow(max(0.0, ls - 0.36) * 2.4, 2.0) * specGain) * fgGuard; linSum += s * w; wSum += w;
                            suv = clamp(matteUv + g3, vec2(0.004), vec2(0.996)); fgGuard = 1.0; if (uHasMatte > 0.5) { tm = texture2D(uMatteSampler, toMatteSpace(suv)).rg; sCoc = smoothstep(0.04, 0.18, abs(tm.g - focusDepth)); fgP = mix(1.0 - smoothstep(0.28, 0.72, tm.r), sCoc, 0.68); fgGuard = mix(fgP, sCoc, isBgFocused); } s = srgbToLinear(texture2D(uTexSampler, screenToCam(suv)).rgb); ls = dot(s, vec3(0.2126, 0.7152, 0.0722)); w = (1.0 + pow(max(0.0, ls - 0.36) * 2.4, 2.0) * specGain) * fgGuard; linSum += s * w; wSum += w;
                            suv = clamp(matteUv + g4, vec2(0.004), vec2(0.996)); fgGuard = 1.0; if (uHasMatte > 0.5) { tm = texture2D(uMatteSampler, toMatteSpace(suv)).rg; sCoc = smoothstep(0.04, 0.18, abs(tm.g - focusDepth)); fgP = mix(1.0 - smoothstep(0.28, 0.72, tm.r), sCoc, 0.68); fgGuard = mix(fgP, sCoc, isBgFocused); } s = srgbToLinear(texture2D(uTexSampler, screenToCam(suv)).rgb); ls = dot(s, vec3(0.2126, 0.7152, 0.0722)); w = (1.0 + pow(max(0.0, ls - 0.36) * 2.4, 2.0) * specGain) * fgGuard; linSum += s * w; wSum += w;
                            suv = clamp(matteUv + g5, vec2(0.004), vec2(0.996)); fgGuard = 1.0; if (uHasMatte > 0.5) { tm = texture2D(uMatteSampler, toMatteSpace(suv)).rg; sCoc = smoothstep(0.04, 0.18, abs(tm.g - focusDepth)); fgP = mix(1.0 - smoothstep(0.28, 0.72, tm.r), sCoc, 0.68); fgGuard = mix(fgP, sCoc, isBgFocused); } s = srgbToLinear(texture2D(uTexSampler, screenToCam(suv)).rgb); ls = dot(s, vec3(0.2126, 0.7152, 0.0722)); w = (1.0 + pow(max(0.0, ls - 0.36) * 2.4, 2.0) * specGain) * fgGuard; linSum += s * w; wSum += w;
                            suv = clamp(matteUv + g6, vec2(0.004), vec2(0.996)); fgGuard = 1.0; if (uHasMatte > 0.5) { tm = texture2D(uMatteSampler, toMatteSpace(suv)).rg; sCoc = smoothstep(0.04, 0.18, abs(tm.g - focusDepth)); fgP = mix(1.0 - smoothstep(0.28, 0.72, tm.r), sCoc, 0.68); fgGuard = mix(fgP, sCoc, isBgFocused); } s = srgbToLinear(texture2D(uTexSampler, screenToCam(suv)).rgb); ls = dot(s, vec3(0.2126, 0.7152, 0.0722)); w = (1.0 + pow(max(0.0, ls - 0.36) * 2.4, 2.0) * specGain) * fgGuard; linSum += s * w; wSum += w;
                            suv = clamp(matteUv + g7, vec2(0.004), vec2(0.996)); fgGuard = 1.0; if (uHasMatte > 0.5) { tm = texture2D(uMatteSampler, toMatteSpace(suv)).rg; sCoc = smoothstep(0.04, 0.18, abs(tm.g - focusDepth)); fgP = mix(1.0 - smoothstep(0.28, 0.72, tm.r), sCoc, 0.68); fgGuard = mix(fgP, sCoc, isBgFocused); } s = srgbToLinear(texture2D(uTexSampler, screenToCam(suv)).rgb); ls = dot(s, vec3(0.2126, 0.7152, 0.0722)); w = (1.0 + pow(max(0.0, ls - 0.36) * 2.4, 2.0) * specGain) * fgGuard; linSum += s * w; wSum += w;
                            suv = clamp(matteUv + g8, vec2(0.004), vec2(0.996)); fgGuard = 1.0; if (uHasMatte > 0.5) { tm = texture2D(uMatteSampler, toMatteSpace(suv)).rg; sCoc = smoothstep(0.04, 0.18, abs(tm.g - focusDepth)); fgP = mix(1.0 - smoothstep(0.28, 0.72, tm.r), sCoc, 0.68); fgGuard = mix(fgP, sCoc, isBgFocused); } s = srgbToLinear(texture2D(uTexSampler, screenToCam(suv)).rgb); ls = dot(s, vec3(0.2126, 0.7152, 0.0722)); w = (1.0 + pow(max(0.0, ls - 0.36) * 2.4, 2.0) * specGain) * fgGuard; linSum += s * w; wSum += w;
                            suv = clamp(matteUv + g9, vec2(0.004), vec2(0.996)); fgGuard = 1.0; if (uHasMatte > 0.5) { tm = texture2D(uMatteSampler, toMatteSpace(suv)).rg; sCoc = smoothstep(0.04, 0.18, abs(tm.g - focusDepth)); fgP = mix(1.0 - smoothstep(0.28, 0.72, tm.r), sCoc, 0.68); fgGuard = mix(fgP, sCoc, isBgFocused); } s = srgbToLinear(texture2D(uTexSampler, screenToCam(suv)).rgb); ls = dot(s, vec3(0.2126, 0.7152, 0.0722)); w = (1.0 + pow(max(0.0, ls - 0.36) * 2.4, 2.0) * specGain) * fgGuard; linSum += s * w; wSum += w;
                            suv = clamp(matteUv + g10, vec2(0.004), vec2(0.996)); fgGuard = 1.0; if (uHasMatte > 0.5) { tm = texture2D(uMatteSampler, toMatteSpace(suv)).rg; sCoc = smoothstep(0.04, 0.18, abs(tm.g - focusDepth)); fgP = mix(1.0 - smoothstep(0.28, 0.72, tm.r), sCoc, 0.68); fgGuard = mix(fgP, sCoc, isBgFocused); } s = srgbToLinear(texture2D(uTexSampler, screenToCam(suv)).rgb); ls = dot(s, vec3(0.2126, 0.7152, 0.0722)); w = (1.0 + pow(max(0.0, ls - 0.36) * 2.4, 2.0) * specGain) * fgGuard; linSum += s * w; wSum += w;
                            suv = clamp(matteUv + g11, vec2(0.004), vec2(0.996)); fgGuard = 1.0; if (uHasMatte > 0.5) { tm = texture2D(uMatteSampler, toMatteSpace(suv)).rg; sCoc = smoothstep(0.04, 0.18, abs(tm.g - focusDepth)); fgP = mix(1.0 - smoothstep(0.28, 0.72, tm.r), sCoc, 0.68); fgGuard = mix(fgP, sCoc, isBgFocused); } s = srgbToLinear(texture2D(uTexSampler, screenToCam(suv)).rgb); ls = dot(s, vec3(0.2126, 0.7152, 0.0722)); w = (1.0 + pow(max(0.0, ls - 0.36) * 2.4, 2.0) * specGain) * fgGuard; linSum += s * w; wSum += w;
                            suv = clamp(matteUv + g12, vec2(0.004), vec2(0.996)); fgGuard = 1.0; if (uHasMatte > 0.5) { tm = texture2D(uMatteSampler, toMatteSpace(suv)).rg; sCoc = smoothstep(0.04, 0.18, abs(tm.g - focusDepth)); fgP = mix(1.0 - smoothstep(0.28, 0.72, tm.r), sCoc, 0.68); fgGuard = mix(fgP, sCoc, isBgFocused); } s = srgbToLinear(texture2D(uTexSampler, screenToCam(suv)).rgb); ls = dot(s, vec3(0.2126, 0.7152, 0.0722)); w = (1.0 + pow(max(0.0, ls - 0.36) * 2.4, 2.0) * specGain) * fgGuard; linSum += s * w; wSum += w;
                            suv = clamp(matteUv + g13, vec2(0.004), vec2(0.996)); fgGuard = 1.0; if (uHasMatte > 0.5) { tm = texture2D(uMatteSampler, toMatteSpace(suv)).rg; sCoc = smoothstep(0.04, 0.18, abs(tm.g - focusDepth)); fgP = mix(1.0 - smoothstep(0.28, 0.72, tm.r), sCoc, 0.68); fgGuard = mix(fgP, sCoc, isBgFocused); } s = srgbToLinear(texture2D(uTexSampler, screenToCam(suv)).rgb); ls = dot(s, vec3(0.2126, 0.7152, 0.0722)); w = (1.0 + pow(max(0.0, ls - 0.36) * 2.4, 2.0) * specGain) * fgGuard; linSum += s * w; wSum += w;
                            suv = clamp(matteUv + g14, vec2(0.004), vec2(0.996)); fgGuard = 1.0; if (uHasMatte > 0.5) { tm = texture2D(uMatteSampler, toMatteSpace(suv)).rg; sCoc = smoothstep(0.04, 0.18, abs(tm.g - focusDepth)); fgP = mix(1.0 - smoothstep(0.28, 0.72, tm.r), sCoc, 0.68); fgGuard = mix(fgP, sCoc, isBgFocused); } s = srgbToLinear(texture2D(uTexSampler, screenToCam(suv)).rgb); ls = dot(s, vec3(0.2126, 0.7152, 0.0722)); w = (1.0 + pow(max(0.0, ls - 0.36) * 2.4, 2.0) * specGain) * fgGuard; linSum += s * w; wSum += w;
                            suv = clamp(matteUv + g15, vec2(0.004), vec2(0.996)); fgGuard = 1.0; if (uHasMatte > 0.5) { tm = texture2D(uMatteSampler, toMatteSpace(suv)).rg; sCoc = smoothstep(0.04, 0.18, abs(tm.g - focusDepth)); fgP = mix(1.0 - smoothstep(0.28, 0.72, tm.r), sCoc, 0.68); fgGuard = mix(fgP, sCoc, isBgFocused); } s = srgbToLinear(texture2D(uTexSampler, screenToCam(suv)).rgb); ls = dot(s, vec3(0.2126, 0.7152, 0.0722)); w = (1.0 + pow(max(0.0, ls - 0.36) * 2.4, 2.0) * specGain) * fgGuard; linSum += s * w; wSum += w;

                            vec3 bokehRgb = linearToSrgb(acesFilmicHighlightShoulder(max(linSum / max(wSum, 0.001), vec3(0.0))));
                            rgb = mix(rgb, bokehRgb, clamp(bgBlurWeight * 1.65, 0.0, 1.0));
                        }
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
                    float skinLike = computeSkinWeight(rgb);
                    float w = clamp(1.0 - edgeDiff * 6.0, 0.0, 1.0) * skinLike * uSkinSmooth * 0.58;
                    rgb = mix(rgb, avg, w);
                }

                // 3. Green Screen Subject Cutout (Meta Hybrid AI+GPU Cutout OR True YCbCr Chroma Key + Channel-Clamped Spill)
                float chromaMask = 1.0;
                if (uChromaEnabled > 0.5) {
                    if (uSmartCutout > 0.5) {
                        chromaMask = subjectMask;
                    } else {
                        vec2 fgChroma = rgbToCbCr(rawRgb);
                        vec2 keyChroma = rgbToCbCr(uKeyColor);
                        float dist = distance(fgChroma, keyChroma);
                        float soft = max(uChromaSoftness, 0.02);
                        chromaMask = smoothstep(uChromaThreshold, uChromaThreshold + soft, dist) * inBounds;
                        if (uChromaSpill > 0.01) {
                            float edgeFactor = mix(1.0, 0.42, chromaMask) * uChromaSpill;
                            float origLuma = dot(rgb, vec3(0.299, 0.587, 0.114));
                            if (uKeyColor.g >= uKeyColor.b && uKeyColor.g >= uKeyColor.r) {
                                float limitG = (rgb.r + rgb.b) * 0.5;
                                rgb.g -= max(0.0, rgb.g - limitG) * edgeFactor;
                            } else if (uKeyColor.b >= uKeyColor.r && uKeyColor.b >= uKeyColor.g) {
                                float limitB = (rgb.r + rgb.g) * 0.5;
                                rgb.b -= max(0.0, rgb.b - limitB) * edgeFactor;
                            } else {
                                float limitR = (rgb.g + rgb.b) * 0.5;
                                rgb.r -= max(0.0, rgb.r - limitR) * edgeFactor;
                            }
                            float newLuma = dot(rgb, vec3(0.299, 0.587, 0.114));
                            rgb = clamp(rgb + vec3((origLuma - newLuma) * 0.35), 0.0, 1.0);
                        }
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

                // 4b. Half-texel-safe 2D-unwrapped 3D LUT Atlas / custom .cube lookup
                if (uHasLut3d > 0.5 && uLutAtlasIntensity > 0.001) {
                    vec3 lutGraded = sample2DStripLut(clamp(rgb, 0.0, 1.0));
                    rgb = mix(rgb, lutGraded, clamp(uLutAtlasIntensity, 0.0, 1.0));
                }

                // 5. Linear-Light Apple Photographic Styles (2D Tone/Color Pad): Smart-HDR Shadow Lift + ACES Highlight Roll-Off + Chroma-Selective Vibrance
                if (abs(uStyleTone) > 0.01 || abs(uStyleColor) > 0.01) {
                    float skinW = computeSkinWeight(rawRgb);
                    float protectW = clamp(uStyleSkinProtect * skinW, 0.0, 0.85);

                    vec3 linGrade = srgbToLinear(clamp(rgb, 0.0, 1.0));

                    // Y-Axis (Tone) in linear light: shadow lift + middle-gray 0.18 contrast pivot + ACES highlight shoulder
                    float toneEff = uStyleTone * mix(1.0, 0.76, protectW);
                    float lumaT = dot(linGrade, vec3(0.2126, 0.7152, 0.0722));
                    float shadowZone = 1.0 - smoothstep(0.01, 0.28, lumaT);
                    vec3 expScale = linGrade * exp2(toneEff * 0.62);
                    expScale += vec3(toneEff * 0.032 * shadowZone);
                    float contrastK = 1.0 + (toneEff >= 0.0 ? toneEff * 0.18 : -toneEff * 0.22);
                    vec3 pivoted = max(((expScale - vec3(0.18)) * contrastK) + vec3(0.18), vec3(0.0));
                    linGrade = acesFilmicHighlightShoulder(pivoted);

                    // X-Axis (Color) in linear light: chroma-selective iPhone Vibrance preserving clean neutral whites & skin tones
                    float lumaS = dot(linGrade, vec3(0.2126, 0.7152, 0.0722));
                    float maxC = max(linGrade.r, max(linGrade.g, linGrade.b));
                    float minC = min(linGrade.r, min(linGrade.g, linGrade.b));
                    float curChroma = clamp(maxC - minC, 0.0, 1.0);
                    float satBoost = (uStyleColor > 0.0)
                        ? mix(uStyleColor, uStyleColor * 0.58, protectW)
                        : uStyleColor;
                    float vibranceSlope = (satBoost > 0.0)
                        ? (1.0 + satBoost * 1.18 * (1.0 - curChroma * 0.45))
                        : (1.0 + satBoost * 0.92);
                    linGrade = max(mix(vec3(lumaS), linGrade, clamp(vibranceSlope, 0.04, 2.25)), vec3(0.0));
                    float warmAmt = satBoost * curChroma;
                    linGrade.r += warmAmt * 0.030;
                    linGrade.g += warmAmt * 0.008;
                    linGrade.b = max(0.0, linGrade.b - warmAmt * 0.028);

                    rgb = clamp(linearToSrgb(acesFilmicHighlightShoulder(linGrade)), 0.0, 1.0);
                }
                // Master Palette blend: smoothly scales Filter Matrix + 3D LUT + Photographic Style Tone/Color.
                // When neutral (Original + zero Tone/Color) and Palette is actively adjusted, applies subtle tonal depth.
                bool hasPaletteGrade = (uApplyMatrix > 0.5 || uHasLut3d > 0.5 || abs(uStyleTone) > 0.01 || abs(uStyleColor) > 0.01);
                if (hasPaletteGrade) {
                    rgb = mix(rawRgb, clamp(rgb, 0.0, 1.0), clamp(uStylePalette, 0.0, 1.0));
                } else if (abs(uStylePalette - 0.85) > 0.02 && uStylePalette < 0.995) {
                    float palDelta = (clamp(uStylePalette, 0.0, 1.0) - 0.5) * 0.36;
                    float lPal = dot(rgb, vec3(0.2126, 0.7152, 0.0722));
                    rgb = mix(vec3(lPal), rgb, clamp(1.0 + palDelta * 0.90, 0.55, 1.48));
                    rgb = clamp(((rgb - vec3(0.5)) * (1.0 + palDelta * 0.32)) + vec3(0.5), 0.0, 1.0);
                }

                // 6. Optional halation glow
                if (uGlow > 0.01) {
                    float luma = dot(rgb, vec3(0.2126, 0.7152, 0.0722));
                    float bright = smoothstep(0.62, 1.0, luma);
                    rgb += vec3(1.0, 0.88, 0.76) * bright * uGlow * 0.20;
                }

                // 7. Composite Edits-style Green Screen backdrop directly on GPU in upright screenUv space
                if (uChromaEnabled > 0.5) {
                    vec2 fillUv = aspectFillUv(screenUv, uAspect, uBgAspect);
                    vec2 bgUv = clamp((fillUv - vec2(0.5)) / max(uBgScale, 0.5) + vec2(0.5) - uBgOffset, vec2(0.0), vec2(1.0));
                    vec3 bgCol;
                    if (uBgMode > 1.5) {
                        vec2 vidUv = (uBgVideoMatrix * vec4(bgUv, 0.0, 1.0)).xy;
                        bgCol = texture2D(uBgVideoSampler, clamp(vidUv, vec2(0.0), vec2(1.0))).rgb;
                    } else if (uBgMode > 0.5) {
                        bgCol = texture2D(uBgPhotoSampler, vec2(bgUv.x, 1.0 - bgUv.y)).rgb;
                    } else {
                        bgCol = mix(uBgBotColor, uBgTopColor, screenUv.y);
                    }
                    // Subtle ambient light wrap along semi-transparent hair/shoulder rim so cutout blends naturally
                    float fgAlpha = chromaMask * inBounds;
                    float edgeBand = fgAlpha * (1.0 - fgAlpha) * 4.0;
                    vec3 wrappedFg = mix(clamp(rgb, 0.0, 1.0), bgCol, edgeBand * clamp(uLightWrap, 0.0, 0.35));
                    rgb = mix(bgCol, wrappedFg, fgAlpha);
                }

                // 8. True Depth- & Silhouette-Normal-Aware 3D Portrait Relighting + 10 Distinct Studio Modes
                if (uStudioMode > 0.5) {
                    vec2 fRadii = max(uFaceRadii * 1.45, vec2(0.16, 0.22));
                    vec2 faceCoord = (screenUv - uPortraitAnchor) / fRadii;
                    float r2 = clamp(dot(faceCoord, faceCoord), 0.0, 0.98);
                    vec3 normalN = normalize(vec3(faceCoord.x, faceCoord.y, sqrt(max(0.02, 1.0 - r2))));
                    float faceRegion = subjectMask * (1.0 - smoothstep(0.80, 1.30, length(faceCoord)));
                    float depthBand = smoothstep(0.08, 0.72, subjectDepth);

                    // Compute silhouette boundary gradient for accurate rim/halo light normals
                    vec2 silStep = vec2(1.0 / 240.0, 1.0 / 426.0);
                    float mR = (uHasMatte > 0.5) ? texture2D(uMatteSampler, toMatteSpace(clamp(matteUv + vec2(silStep.x, 0.0), vec2(0.0), vec2(1.0)))).r : subjectMask;
                    float mL = (uHasMatte > 0.5) ? texture2D(uMatteSampler, toMatteSpace(clamp(matteUv - vec2(silStep.x, 0.0), vec2(0.0), vec2(1.0)))).r : subjectMask;
                    float mU = (uHasMatte > 0.5) ? texture2D(uMatteSampler, toMatteSpace(clamp(matteUv + vec2(0.0, silStep.y), vec2(0.0), vec2(1.0)))).r : subjectMask;
                    float mD = (uHasMatte > 0.5) ? texture2D(uMatteSampler, toMatteSpace(clamp(matteUv - vec2(0.0, silStep.y), vec2(0.0), vec2(1.0)))).r : subjectMask;
                    vec2 silNormal = vec2(mL - mR, mD - mU);

                    if (uStudioRelightKind > 0.5) {
                        if (uStudioRelightKind < 1.5) {
                            // Studio Light: soft overhead butterfly beauty key + warm lower fill + subtle depth separation
                            vec3 lightL = normalize(vec3(0.04, 0.34, 0.94));
                            float ndotl = max(0.0, dot(normalN, lightL));
                            float fill = mix(1.0, 0.94 + ndotl * 0.24, faceRegion);
                            float depthSep = 1.0 - depthBand * (1.0 - subjectMask * 0.85) * (uStudioFalloff * 0.42);
                            rgb = clamp(rgb * fill * depthSep, 0.0, 1.0);
                        } else {
                            // Contour Light: sculptural 45deg side key light + cheekbone kiss + dramatic depth atmosphere
                            vec3 keyL = normalize(vec3(-0.62, 0.34, 0.71));
                            float ndotl = max(0.0, dot(normalN, keyL));
                            float specKiss = pow(ndotl, 6.0) * 0.14 * faceRegion;
                            float sculpt = mix(1.0, 0.68 + ndotl * 0.52, faceRegion);
                            float depthDim = 1.0 - depthBand * (1.0 - subjectMask * 0.90) * (uStudioFalloff * 0.72);
                            rgb = clamp(rgb * sculpt * depthDim + vec3(specKiss), 0.0, 1.0);
                        }
                    }

                    // Crisp cutout alpha for Stage, High-Key, Studio Cutout, Color Pop, and Rim Glow
                    float cutoutAlpha = smoothstep(0.24, 0.68, subjectMask);
                    float edgeBand = clamp(cutoutAlpha * (1.0 - cutoutAlpha) * 4.0, 0.0, 1.0);
                    if (uStudioStageBlack > 0.5) {
                        // Stage Light / Stage Mono (Black): pure #000000 stage + overhead 3D normal key light + rich shadow rolloff
                        float topKey = clamp(0.5 + 0.5 * dot(normalN, normalize(vec3(0.0, 0.46, 0.89))), 0.0, 1.0);
                        vec3 litSubject = rgb * mix(1.0, 0.74 + 0.44 * topKey, subjectMask);
                        litSubject = clamp((litSubject - vec3(0.5)) * 1.14 + vec3(0.5), 0.0, 1.0);
                        rgb = mix(vec3(0.0), litSubject, cutoutAlpha);
                    } else if (uStudioStageWhite > 0.5 || uStudioHighKey > 0.5) {
                        // Stage Light/Mono (White) & High-Key Mono: porcelain key light + subtle edge wrap onto bright white cyclorama
                        float keyFill = clamp(0.5 + 0.5 * dot(normalN, normalize(vec3(0.06, 0.32, 0.94))), 0.0, 1.0);
                        vec3 litSubject = clamp(rgb * mix(1.0, 0.90 + 0.22 * keyFill, subjectMask), 0.0, 1.0);
                        vec3 whiteBackdrop = (uStudioStageWhite > 0.5) ? vec3(0.99) : vec3(0.97);
                        vec3 wrapped = mix(litSubject, whiteBackdrop, edgeBand * 0.18);
                        rgb = mix(whiteBackdrop, wrapped, cutoutAlpha);
                    } else if (uStudioCutoutBackdrop > 0.5) {
                        // Studio Cutout: clean isolated subject over user-picked studio cyclorama gradient + ambient edge light-wrap
                        vec3 cycGrad = clamp(mix(uStudioCutoutColor * 0.84, uStudioCutoutColor * 1.12, screenUv.y), 0.0, 1.0);
                        vec3 wrappedFg = mix(clamp(rgb, 0.0, 1.0), cycGrad, edgeBand * 0.22);
                        rgb = mix(cycGrad, wrappedFg, cutoutAlpha);
                    } else if (uStudioColorPop > 0.5) {
                        // Color Pop: crisp vibrant color subject (+14% chroma pop) over deep desaturated monochrome backdrop
                        float lSub = dot(rgb, vec3(0.2126, 0.7152, 0.0722));
                        vec3 vividSub = clamp(mix(vec3(lSub), rgb, 1.14), 0.0, 1.0);
                        vec3 monoBg = vec3(lSub * 0.86);
                        rgb = mix(monoBg, vividSub, cutoutAlpha);
                    } else if (uStudioCinematicBokeh > 0.5) {
                        // Cinematic Bokeh: subtle warm-subject / cool-depth split + enhanced specular highlight discs (zero circular vignette)
                        vec3 warmSub = clamp(rgb * vec3(1.03, 1.00, 0.97), 0.0, 1.0);
                        vec3 coolBg = clamp(rgb * vec3(0.94, 0.98, 1.05), 0.0, 1.0);
                        rgb = mix(warmSub, coolBg, depthBand * (1.0 - subjectMask * 0.85) * 0.65);
                    } else if (uStudioRimGlow > 0.5) {
                        // Rim Glow / Darkroom Focus: true depth-proportional background dimming + directional silhouette edge rim glow
                        float darkDepth = depthBand * (0.65 + uStudioFalloff * 0.45);
                        vec3 darkenedBg = rgb * mix(1.0, 0.30, clamp(darkDepth * (1.0 - cutoutAlpha * 0.92), 0.0, 0.82));
                        float rimStrength = clamp(length(silNormal) * 2.6 + edgeBand * 0.90, 0.0, 1.0);
                        float keyRimDir = clamp(0.45 + 0.55 * dot(normalize(silNormal + vec2(0.001, 0.001)), normalize(vec2(-0.7, 0.7))), 0.28, 1.0);
                        rgb = clamp(darkenedBg + vec3(1.0, 0.78, 0.52) * rimStrength * keyRimDir * 0.56, 0.0, 1.0);
                    } else if (uStudioSpotlight > 0.5 && uStudioRelightKind < 0.5) {
                        // Depth-proportional studio separation fallback (zero oval vignette)
                        float fall = depthBand * (1.0 - subjectMask * 0.82) * clamp(uStudioFalloff, 0.0, 0.68);
                        rgb *= (1.0 - fall);
                    }
                }

                // 9. Optical cinema vignette (smooth quadratic corner falloff, zero rectangular border shadow)
                if (uVignette > 0.01) {
                    float dv = distance(screenUv, vec2(0.5));
                    float v = smoothstep(0.42, 0.96, dv);
                    rgb *= (1.0 - v * v * uVignette * 0.72);
                }

                // 10. Smooth True-Color Night Boost (luminance-preserving shadow recovery with zero black-floor haze or hue shift)
                if (uNightBoost > 0.01) {
                    float lNight = dot(rgb, vec3(0.2126, 0.7152, 0.0722));
                    float liftCurve = pow(max(lNight, 0.0001), 0.70);
                    float shadowMask = 1.0 - smoothstep(0.08, 0.82, lNight);
                    float liftedLuma = mix(lNight, clamp(liftCurve * 1.05, 0.0, 1.0), shadowMask * 0.86);
                    // Preserve original RGB chromaticity ratio so skintones & scene colors stay 100% True Color
                    float ratio = liftedLuma / max(lNight, 0.0008);
                    vec3 trueColorBoosted = clamp(rgb * clamp(ratio, 1.0, 2.35), 0.0, 1.0);
                    // Gentle natural vibrance recovery exclusively in lifted shadows (no over-saturation)
                    float maxCh = max(trueColorBoosted.r, max(trueColorBoosted.g, trueColorBoosted.b));
                    float minCh = min(trueColorBoosted.r, min(trueColorBoosted.g, trueColorBoosted.b));
                    float vibFactor = 1.0 + shadowMask * 0.14 * (1.0 - clamp(maxCh - minCh, 0.0, 1.0));
                    trueColorBoosted = clamp(mix(vec3(liftedLuma), trueColorBoosted, vibFactor), 0.0, 1.0);
                    rgb = mix(rgb, trueColorBoosted, clamp(uNightBoost, 0.0, 1.0));
                }

                // 11. Procedural animated GPU film grain
                if (uGrain > 0.01) {
                    float n = fastHash(screenUv * vec2(420.0, 740.0) + vec2(uGrainSeed, uGrainSeed * 1.37)) - 0.5;
                    rgb += vec3(n * uGrain * 0.14);
                }

                // 11b. Optical Cine Mist / Black Pro-Mist soft highlight halation (baked into preview & recordings!)
                if (uCineMist > 0.01 && inBounds > 0.5) {
                    vec2 mistR1 = vec2(0.0085, 0.0052) * (0.65 + uCineMist * 0.75);
                    vec2 mistR2 = mistR1 * 2.15;
                    vec3 bloomAccum = vec3(0.0);
                    vec3 m0 = texture2D(uTexSampler, screenToCam(clamp(matteUv + vec2(mistR1.x, 0.0), vec2(0.0), vec2(1.0)))).rgb;
                    vec3 m1 = texture2D(uTexSampler, screenToCam(clamp(matteUv - vec2(mistR1.x, 0.0), vec2(0.0), vec2(1.0)))).rgb;
                    vec3 m2 = texture2D(uTexSampler, screenToCam(clamp(matteUv + vec2(0.0, mistR1.y), vec2(0.0), vec2(1.0)))).rgb;
                    vec3 m3 = texture2D(uTexSampler, screenToCam(clamp(matteUv - vec2(0.0, mistR1.y), vec2(0.0), vec2(1.0)))).rgb;
                    vec3 m4 = texture2D(uTexSampler, screenToCam(clamp(matteUv + vec2(mistR2.x, mistR2.y) * 0.707, vec2(0.0), vec2(1.0)))).rgb;
                    vec3 m5 = texture2D(uTexSampler, screenToCam(clamp(matteUv + vec2(-mistR2.x, mistR2.y) * 0.707, vec2(0.0), vec2(1.0)))).rgb;
                    vec3 m6 = texture2D(uTexSampler, screenToCam(clamp(matteUv + vec2(mistR2.x, -mistR2.y) * 0.707, vec2(0.0), vec2(1.0)))).rgb;
                    vec3 m7 = texture2D(uTexSampler, screenToCam(clamp(matteUv + vec2(-mistR2.x, -mistR2.y) * 0.707, vec2(0.0), vec2(1.0)))).rgb;
                    bloomAccum += m0 * smoothstep(0.66, 0.98, dot(m0, vec3(0.2126, 0.7152, 0.0722)));
                    bloomAccum += m1 * smoothstep(0.66, 0.98, dot(m1, vec3(0.2126, 0.7152, 0.0722)));
                    bloomAccum += m2 * smoothstep(0.66, 0.98, dot(m2, vec3(0.2126, 0.7152, 0.0722)));
                    bloomAccum += m3 * smoothstep(0.66, 0.98, dot(m3, vec3(0.2126, 0.7152, 0.0722)));
                    bloomAccum += m4 * smoothstep(0.66, 0.98, dot(m4, vec3(0.2126, 0.7152, 0.0722))) * 0.75;
                    bloomAccum += m5 * smoothstep(0.66, 0.98, dot(m5, vec3(0.2126, 0.7152, 0.0722))) * 0.75;
                    bloomAccum += m6 * smoothstep(0.66, 0.98, dot(m6, vec3(0.2126, 0.7152, 0.0722))) * 0.75;
                    bloomAccum += m7 * smoothstep(0.66, 0.98, dot(m7, vec3(0.2126, 0.7152, 0.0722))) * 0.75;
                    bloomAccum /= 7.0;
                    vec3 mistTint = bloomAccum * vec3(1.04, 1.01, 0.96);
                    // Screen-style soft bloom + gentle black-mist shadow veil lift
                    rgb = 1.0 - (1.0 - clamp(rgb, 0.0, 1.0)) * (1.0 - clamp(mistTint * uCineMist * 0.82, 0.0, 0.85));
                    rgb = mix(rgb, rgb * 0.96 + vec3(0.028), uCineMist * 0.45);
                }

                // 12. Cinema Pro Log OETF curve (flat shadow/highlight latitude for colorists)
                if (uProLog > 0.5) {
                    rgb = linearToProLog(srgbToLinear(clamp(rgb, 0.0, 1.0)));
                }

                // 13. Triangular sub-LSB dithering eliminating 8-bit gradient banding in dark skies & bokeh
                float d1 = fastHash(screenUv * vec2(1080.0, 1920.0) + vec2(uGrainSeed * 0.71, 17.3));
                float d2 = fastHash(screenUv * vec2(1080.0, 1920.0) + vec2(31.7, uGrainSeed * 1.13));
                rgb += vec3((d1 + d2 - 1.0) * (0.75 / 255.0));

                if (uAnamorphicFactor > 1.01) {
                    rgb *= inBounds;
                }

                // 14. Pro Viewfinder-Only Overlays (NEVER burned into VideoCapture or Still Photos!)
                if (uIsPreviewTarget > 0.5 && inBounds > 0.5) {
                    // Before/After Look Split-Screen: left of divider shows raw sensor feed, right shows active graded look
                    if (uSplitPosition > 0.02 && uSplitPosition < 0.98) {
                        if (screenUv.x < uSplitPosition) {
                            rgb = rawRgb;
                        } else if (abs(screenUv.x - uSplitPosition) < 0.0028) {
                            rgb = vec3(1.0);
                        }
                    }
                    if (uShowDepthMap > 0.5) {
                        // Studio Live Depth Map (preview-only Turbo optical depth heatmap + crisp 5-tap focus-plane contour)
                        float dVal = clamp(subjectDepth, 0.0, 1.0);
                        float fPlane = 0.12;
                        if (uHasMatte > 0.5) {
                            vec2 dmAnc = toMatteSpace(clamp(uPortraitAnchor, vec2(0.02), vec2(0.98)));
                            float dm0 = texture2D(uMatteSampler, dmAnc).g;
                            float dm1 = texture2D(uMatteSampler, clamp(dmAnc + vec2(0.014, 0.0), vec2(0.01), vec2(0.99))).g;
                            float dm2 = texture2D(uMatteSampler, clamp(dmAnc - vec2(0.014, 0.0), vec2(0.01), vec2(0.99))).g;
                            float dm3 = texture2D(uMatteSampler, clamp(dmAnc + vec2(0.0, 0.014), vec2(0.01), vec2(0.99))).g;
                            float dm4 = texture2D(uMatteSampler, clamp(dmAnc - vec2(0.0, 0.014), vec2(0.01), vec2(0.99))).g;
                            fPlane = clamp(dm0 * 0.40 + (dm1 + dm2 + dm3 + dm4) * 0.15, 0.0, 0.94);
                        }
                        vec3 nearCol = vec3(1.00, 0.84, 0.24);
                        vec3 midCol = vec3(0.08, 0.78, 0.72);
                        vec3 farCol = vec3(0.14, 0.10, 0.42);
                        vec3 heat = (dVal < 0.48)
                            ? mix(nearCol, midCol, dVal / 0.48)
                            : mix(midCol, farCol, (dVal - 0.48) / 0.52);
                        float subjectGlow = smoothstep(0.45, 0.85, subjectMask) * 0.16;
                        float focusContour = 1.0 - smoothstep(0.012, 0.042, abs(dVal - fPlane));
                        rgb = clamp(mix(heat + vec3(subjectGlow), vec3(1.0), focusContour * 0.82), 0.0, 1.0);
                    }
                    if (uFalseColor > 0.5) {
                        float fcLuma = dot(clamp(rgb, 0.0, 1.0), vec3(0.2126, 0.7152, 0.0722));
                        if (fcLuma < 0.03) {
                            rgb = vec3(0.42, 0.08, 0.66);      // 0-3 IRE Crushed Blacks (Purple)
                        } else if (fcLuma < 0.10) {
                            rgb = vec3(0.08, 0.24, 0.86);      // 3-10 IRE Deep Shadows (Blue)
                        } else if (fcLuma < 0.20) {
                            rgb = vec3(0.06, 0.72, 0.86);      // 10-20 IRE Shadows (Cyan)
                        } else if (fcLuma >= 0.42 && fcLuma <= 0.48) {
                            rgb = vec3(0.14, 0.82, 0.34);      // 42-48 IRE 18% Middle Grey (Green)
                        } else if (fcLuma >= 0.56 && fcLuma <= 0.66) {
                            rgb = vec3(0.96, 0.52, 0.68);      // 56-66 IRE Skin Tone (Pink)
                        } else if (fcLuma >= 0.92) {
                            rgb = vec3(0.96, 0.14, 0.14);      // 92-100 IRE Clipped Highlights (Red)
                        } else if (fcLuma >= 0.82) {
                            rgb = vec3(0.98, 0.78, 0.14);      // 82-92 IRE Hot Highlights (Amber)
                        } else {
                            rgb = vec3(fcLuma * 0.92);         // Safe neutral monochrome context
                        }
                    }
                    if (uFocusPeaking > 0.5) {
                        vec2 pStep = vec2(0.0022, 0.0014);
                        vec3 cL = texture2D(uTexSampler, screenToCam(clamp(matteUv - vec2(pStep.x, 0.0), vec2(0.0), vec2(1.0)))).rgb;
                        vec3 cR = texture2D(uTexSampler, screenToCam(clamp(matteUv + vec2(pStep.x, 0.0), vec2(0.0), vec2(1.0)))).rgb;
                        vec3 cU = texture2D(uTexSampler, screenToCam(clamp(matteUv + vec2(0.0, pStep.y), vec2(0.0), vec2(1.0)))).rgb;
                        vec3 cD = texture2D(uTexSampler, screenToCam(clamp(matteUv - vec2(0.0, pStep.y), vec2(0.0), vec2(1.0)))).rgb;
                        float lL = dot(cL, vec3(0.299, 0.587, 0.114));
                        float lR = dot(cR, vec3(0.299, 0.587, 0.114));
                        float lU = dot(cU, vec3(0.299, 0.587, 0.114));
                        float lD = dot(cD, vec3(0.299, 0.587, 0.114));
                        float grad = length(vec2(lR - lL, lU - lD));
                        float peakMask = smoothstep(0.14, 0.28, grad);
                        rgb = mix(rgb, vec3(0.0, 0.94, 1.0), peakMask * 0.85);
                    }
                    if (uZebraThreshold > 0.5) {
                        float zLuma = dot(rgb, vec3(0.2126, 0.7152, 0.0722));
                        if (zLuma >= uZebraThreshold) {
                            float diag = sin((screenUv.x * 160.0 + screenUv.y * 280.0) + uGrainSeed * 1.4);
                            vec3 stripeCol = (diag > 0.0) ? vec3(0.08, 0.08, 0.10) : vec3(1.0, 0.26, 0.22);
                            rgb = mix(rgb, stripeCol, 0.68);
                        }
                    }
                }

                gl_FragColor = vec4(clamp(rgb, 0.0, 1.0), 1.0);
            }
        """

        // Motion-adaptive temporal low-light denoiser (runs at 540x960 ping-pong half-float FBO when Night Boost is active).
        // Accumulates static shadow detail across frames while immediately rejecting moving edges to avoid ghosting.
        private const val TEMPORAL_DENOISE_FRAGMENT_SHADER = """
            #extension GL_OES_EGL_image_external : require
            #ifdef GL_FRAGMENT_PRECISION_HIGH
            precision highp float;
            #else
            precision mediump float;
            #endif

            uniform samplerExternalOES uTexSampler;
            uniform sampler2D uPrevFrameSampler;
            uniform mat4 uTexMatrix;
            uniform float uTemporalInit;
            uniform float uInputIsHlg;
            uniform vec2 uTexelSize;

            varying vec2 vQuadUv;

            vec3 srgbToLinear(vec3 c) {
                return pow(max(c, vec3(0.0)), vec3(2.2));
            }

            vec3 linearToSrgb(vec3 c) {
                return pow(max(c, vec3(0.0)), vec3(1.0 / 2.2));
            }

            vec3 hlgOetfToLinear(vec3 hlg) {
                vec3 e = clamp(hlg, vec3(0.0), vec3(1.0));
                float a = 0.17883277;
                float b = 0.28466892;
                float c = 0.55991073;
                vec3 lo = (e * e) / 3.0;
                vec3 hi = (exp((e - vec3(c)) / a) + vec3(b)) / 12.0;
                return mix(lo, hi, step(vec3(0.5), e));
            }

            vec3 sampleUpright(vec2 uv) {
                vec2 camUv = (uTexMatrix * vec4(clamp(uv, vec2(0.002), vec2(0.998)), 0.0, 1.0)).xy;
                vec3 c = max(texture2D(uTexSampler, camUv).rgb, vec3(0.0));
                if (uInputIsHlg > 0.5) {
                    c = clamp(linearToSrgb(hlgOetfToLinear(c)), 0.0, 1.0);
                }
                return c;
            }

            void main() {
                vec2 uv = clamp(vQuadUv, vec2(0.002), vec2(0.998));
                vec3 cur = sampleUpright(uv);
                if (uTemporalInit < 0.5) {
                    gl_FragColor = vec4(cur, 1.0);
                    return;
                }
                // 3x3 neighborhood clamping (TAA-style variance clip) to eliminate ghost trails on motion
                vec3 nL = sampleUpright(uv - vec2(uTexelSize.x, 0.0));
                vec3 nR = sampleUpright(uv + vec2(uTexelSize.x, 0.0));
                vec3 nU = sampleUpright(uv + vec2(0.0, uTexelSize.y));
                vec3 nD = sampleUpright(uv - vec2(0.0, uTexelSize.y));
                vec3 cMin = min(cur, min(min(nL, nR), min(nU, nD)));
                vec3 cMax = max(cur, max(max(nL, nR), max(nU, nD)));

                vec3 prev = clamp(texture2D(uPrevFrameSampler, uv).rgb, cMin - vec3(0.025), cMax + vec3(0.025));
                float delta = length(cur - prev);
                float luma = dot(cur, vec3(0.299, 0.587, 0.114));
                float shadowBoost = 1.0 - smoothstep(0.14, 0.55, luma);
                float motionReject = 1.0 - smoothstep(0.035, 0.15, delta);
                float histWeight = clamp(motionReject * (0.45 + 0.37 * shadowBoost), 0.0, 0.82);
                vec3 denoised = mix(cur, prev, histWeight);
                gl_FragColor = vec4(clamp(denoised, 0.0, 1.0), 1.0);
            }
        """

        // Pass 1 of Multi-Pass Dual-Kawase Optical Bokeh Pyramid:
        // Downsamples camera OES frame into linear-light half-res FBO with foreground color decontamination & specular boost.
        private const val KAWASE_DOWNSAMPLE_FRAGMENT_SHADER = """
            #extension GL_OES_EGL_image_external : require
            #ifdef GL_FRAGMENT_PRECISION_HIGH
            precision highp float;
            #else
            precision mediump float;
            #endif

            uniform samplerExternalOES uTexSampler;
            uniform sampler2D uMatteSampler;
            uniform mat4 uTexMatrix;
            uniform float uHasMatte;
            uniform vec2 uFocusAnchor;
            uniform float uSpecGain;
            uniform float uInputIsHlg;
            uniform vec2 uTexelSize;

            varying vec2 vQuadUv;
            varying vec2 vCamUv;

            vec3 srgbToLinear(vec3 c) {
                return pow(max(c, vec3(0.0)), vec3(2.2));
            }

            vec3 linearToSrgb(vec3 c) {
                return pow(max(c, vec3(0.0)), vec3(1.0 / 2.2));
            }

            vec3 hlgOetfToLinear(vec3 hlg) {
                vec3 e = clamp(hlg, vec3(0.0), vec3(1.0));
                float a = 0.17883277;
                float b = 0.28466892;
                float c = 0.55991073;
                vec3 lo = (e * e) / 3.0;
                vec3 hi = (exp((e - vec3(c)) / a) + vec3(b)) / 12.0;
                return mix(lo, hi, step(vec3(0.5), e));
            }

            vec3 bt2020To709(vec3 c) {
                return clamp(vec3(
                    dot(c, vec3(1.6605, -0.5876, -0.0728)),
                    dot(c, vec3(-0.1246, 1.1329, -0.0083)),
                    dot(c, vec3(-0.0182, -0.1006, 1.1187))
                ), vec3(0.0), vec3(4.0));
            }

            vec4 sampleDecontaminated(vec2 uv, float focusDepth, float isBgFocused) {
                vec2 suv = clamp(uv, vec2(0.004), vec2(0.996));
                vec2 cUv = (uTexMatrix * vec4(suv, 0.0, 1.0)).xy;
                vec3 raw = max(texture2D(uTexSampler, cUv).rgb, vec3(0.0));
                vec3 lin = (uInputIsHlg > 0.5) ? bt2020To709(hlgOetfToLinear(raw)) : srgbToLinear(raw);
                float fgGuard = 1.0;
                if (uHasMatte > 0.5) {
                    vec2 tm = texture2D(uMatteSampler, suv).rg;
                    float sampleCoc = smoothstep(0.04, 0.18, abs(tm.g - focusDepth));
                    float fgLock = mix(1.0 - smoothstep(0.28, 0.72, tm.r), sampleCoc, 0.70);
                    fgGuard = mix(fgLock, sampleCoc, isBgFocused);
                    fgGuard = max(fgGuard, 0.06);
                }
                float luma = dot(lin, vec3(0.2126, 0.7152, 0.0722));
                float specW = 1.0 + pow(max(0.0, luma - 0.36) * 2.4, 2.0) * uSpecGain;
                float w = specW * fgGuard;
                return vec4(lin * w, w);
            }

            void main() {
                vec2 d = uTexelSize * 1.5;
                float focusDepth = 0.0;
                if (uHasMatte > 0.5) {
                    vec2 fa = clamp(uFocusAnchor, vec2(0.02), vec2(0.98));
                    float f0 = texture2D(uMatteSampler, fa).g;
                    float f1 = texture2D(uMatteSampler, clamp(fa + vec2(0.014, 0.0), vec2(0.01), vec2(0.99))).g;
                    float f2 = texture2D(uMatteSampler, clamp(fa - vec2(0.014, 0.0), vec2(0.01), vec2(0.99))).g;
                    float f3 = texture2D(uMatteSampler, clamp(fa + vec2(0.0, 0.014), vec2(0.01), vec2(0.99))).g;
                    float f4 = texture2D(uMatteSampler, clamp(fa - vec2(0.0, 0.014), vec2(0.01), vec2(0.99))).g;
                    focusDepth = clamp(f0 * 0.40 + (f1 + f2 + f3 + f4) * 0.15, 0.0, 0.94);
                }
                float isBgFocused = smoothstep(0.20, 0.44, focusDepth);
                vec4 acc = sampleDecontaminated(vQuadUv, focusDepth, isBgFocused) * 2.0;
                acc += sampleDecontaminated(vQuadUv + vec2(d.x, d.y), focusDepth, isBgFocused);
                acc += sampleDecontaminated(vQuadUv + vec2(-d.x, d.y), focusDepth, isBgFocused);
                acc += sampleDecontaminated(vQuadUv + vec2(d.x, -d.y), focusDepth, isBgFocused);
                acc += sampleDecontaminated(vQuadUv + vec2(-d.x, -d.y), focusDepth, isBgFocused);
                vec3 linAvg = max(acc.rgb / max(acc.a, 0.001), vec3(0.0));
                vec3 linEnc = linAvg / (vec3(1.0) + linAvg * 0.28);
                gl_FragColor = vec4(linearToSrgb(linEnc), 1.0);
            }
        """

        // Pass 2 & 3 of Multi-Pass Dual-Kawase Optical Bokeh Pyramid:
        // Wide-aperture separable tent/disc convolution in linear light across quarter-res / half-res FBOs.
        private const val KAWASE_BLUR_FRAGMENT_SHADER = """
            #ifdef GL_FRAGMENT_PRECISION_HIGH
            precision highp float;
            #else
            precision mediump float;
            #endif

            uniform sampler2D uSrcSampler;
            uniform vec2 uTexelSize;
            uniform float uOffset;
            varying vec2 vQuadUv;

            vec3 srgbToLinear(vec3 c) {
                return pow(max(c, vec3(0.0)), vec3(2.2));
            }

            vec3 linearToSrgb(vec3 c) {
                return pow(max(c, vec3(0.0)), vec3(1.0 / 2.2));
            }

            void main() {
                vec2 d = uTexelSize * uOffset;
                vec3 sum = srgbToLinear(texture2D(uSrcSampler, clamp(vQuadUv, vec2(0.002), vec2(0.998))).rgb) * 2.0;
                sum += srgbToLinear(texture2D(uSrcSampler, clamp(vQuadUv + vec2(d.x, d.y), vec2(0.002), vec2(0.998))).rgb);
                sum += srgbToLinear(texture2D(uSrcSampler, clamp(vQuadUv + vec2(-d.x, d.y), vec2(0.002), vec2(0.998))).rgb);
                sum += srgbToLinear(texture2D(uSrcSampler, clamp(vQuadUv + vec2(d.x, -d.y), vec2(0.002), vec2(0.998))).rgb);
                sum += srgbToLinear(texture2D(uSrcSampler, clamp(vQuadUv + vec2(-d.x, -d.y), vec2(0.002), vec2(0.998))).rgb);
                sum += srgbToLinear(texture2D(uSrcSampler, clamp(vQuadUv + vec2(d.x * 2.0, 0.0), vec2(0.002), vec2(0.998))).rgb) * 0.5;
                sum += srgbToLinear(texture2D(uSrcSampler, clamp(vQuadUv - vec2(d.x * 2.0, 0.0), vec2(0.002), vec2(0.998))).rgb) * 0.5;
                sum += srgbToLinear(texture2D(uSrcSampler, clamp(vQuadUv + vec2(0.0, d.y * 2.0), vec2(0.002), vec2(0.998))).rgb) * 0.5;
                sum += srgbToLinear(texture2D(uSrcSampler, clamp(vQuadUv - vec2(0.0, d.y * 2.0), vec2(0.002), vec2(0.998))).rgb) * 0.5;
                gl_FragColor = vec4(linearToSrgb(sum / 8.0), 1.0);
            }
        """

        // Shared-context Pass 2 fragment shader for Nothing-style single-surface live multi-tile LUT strip
        private const val LUT_STRIP_FRAGMENT_SHADER = """
            #extension GL_OES_EGL_image_external : require
            #ifdef GL_FRAGMENT_PRECISION_HIGH
            precision highp float;
            #else
            precision mediump float;
            #endif

            uniform samplerExternalOES uTexSampler;
            uniform sampler2D uLutAtlas;
            uniform float uLutSize;
            uniform float uMaxLutSlots;
            uniform float uLutIndex;
            uniform float uLutIntensity;

            varying vec2 vCamUv;

            vec3 applyLutAtlas(vec3 rgb, float lutIndex) {
                vec3 clamped = clamp(rgb, 0.0, 1.0);
                float n = max(uLutSize, 2.0);
                float maxIdx = n - 1.0;

                float bluePos = clamped.b * maxIdx;
                float slice0 = floor(bluePos);
                float slice1 = min(slice0 + 1.0, maxIdx);
                float fracB = bluePos - slice0;

                float invAtlasW = 1.0 / (n * n);
                float invAtlasH = 1.0 / (n * max(uMaxLutSlots, 1.0));

                float uLocal = (0.5 + clamped.r * maxIdx) * invAtlasW;
                float u0 = (slice0 / n) + uLocal;
                float u1 = (slice1 / n) + uLocal;
                float v = (lutIndex * n + 0.5 + clamped.g * maxIdx) * invAtlasH;

                vec3 c0 = texture2D(uLutAtlas, vec2(u0, v)).rgb;
                vec3 c1 = texture2D(uLutAtlas, vec2(u1, v)).rgb;
                return mix(c0, c1, fracB);
            }

            void main() {
                vec3 raw = texture2D(uTexSampler, vCamUv).rgb;
                vec3 graded = (uLutIndex < 0.5 || uLutIntensity <= 0.001)
                    ? raw
                    : mix(raw, applyLutAtlas(raw, uLutIndex), uLutIntensity);
                gl_FragColor = vec4(graded, 1.0);
            }
        """

        private const val PHOTO_VERTEX_SHADER = """
            attribute vec2 aPosition;
            attribute vec2 aTexCoord;
            varying vec2 vQuadUv;
            void main() {
                gl_Position = vec4(aPosition, 0.0, 1.0);
                vQuadUv = aTexCoord;
            }
        """

        // Offscreen GL_TEXTURE_2D shader matching live viewfinder color matrix, 2D-strip 3D LUT / Nothing Atlas,
        // Photographic Style Tone/Color with YCbCr skin protection, bokeh, halation, vignette, and studio relighting.
        private const val PHOTO_2D_FRAGMENT_SHADER = """
            #ifdef GL_FRAGMENT_PRECISION_HIGH
            precision highp float;
            #else
            precision mediump float;
            #endif

            uniform sampler2D uTexSampler;
            uniform sampler2D uLut3dSampler;
            uniform sampler2D uAiMaskSampler;
            uniform float uHasAiMask;
            uniform float uHasLut3d;
            uniform float uLut3dSize;
            uniform float uLutAtlasIndex;
            uniform float uLutAtlasMaxSlots;
            uniform float uLutAtlasIntensity;

            uniform float uApplyMatrix;
            uniform vec4 uRowR;
            uniform vec4 uRowG;
            uniform vec4 uRowB;

            uniform float uStyleTone;
            uniform float uStyleColor;
            uniform float uStyleSkinProtect;
            uniform float uStylePalette;
            uniform float uAnamorphicFactor;
            uniform vec3 uManualWbGains;
            uniform float uCineMist;

            uniform float uBlurRadius;
            uniform float uRadialDepthBlur;
            uniform float uGlow;
            uniform float uVignette;

            uniform float uStudioMode;
            uniform float uStudioSpotlight;
            uniform float uStudioFalloff;
            uniform float uStudioHighKey;
            uniform float uStudioStageBlack;
            uniform float uStudioStageWhite;
            uniform float uStudioCutoutBackdrop;
            uniform float uStudioColorPop;
            uniform float uStudioCinematicBokeh;
            uniform float uStudioRimGlow;
            uniform float uStudioRelightKind;
            uniform vec3 uStudioCutoutColor;
            uniform vec2 uPortraitAnchor;
            uniform vec2 uFaceRadii;
            uniform float uAspect;
            uniform float uProLog;
            uniform float uHwFocusDiopters;

            varying vec2 vQuadUv;

            vec3 srgbToLinear(vec3 c) {
                return pow(max(c, vec3(0.0)), vec3(2.2));
            }

            vec3 linearToSrgb(vec3 c) {
                return pow(max(c, vec3(0.0)), vec3(1.0 / 2.2));
            }

            vec3 acesFilmicHighlightShoulder(vec3 lin) {
                vec3 knee = step(vec3(0.72), lin);
                vec3 num = lin * (2.51 * lin + vec3(0.03));
                vec3 den = lin * (2.43 * lin + vec3(0.59)) + vec3(0.14);
                vec3 compressed = clamp(num / max(den, vec3(0.001)), vec3(0.0), vec3(1.0));
                float luma = dot(lin, vec3(0.2126, 0.7152, 0.0722));
                float rollW = smoothstep(0.62, 1.25, luma);
                return mix(lin, compressed, rollW * max(knee.r, max(knee.g, knee.b)));
            }

            vec3 linearToProLog(vec3 lin) {
                vec3 safeLin = max(lin, vec3(0.0));
                vec3 logCurve = (0.24719 * log(safeLin * 5.55556 + vec3(0.05227)) / 2.302585) + vec3(0.38554);
                return clamp(logCurve, vec3(0.0), vec3(1.0));
            }

            float fastPhotoHash(vec2 p) {
                vec3 p3 = fract(vec3(p.xyx) * 0.1031);
                p3 += dot(p3, p3.yzx + 33.33);
                return fract((p3.x + p3.y) * p3.z);
            }

            vec2 rgbToCbCr(vec3 rgb) {
                float cb = -0.168736 * rgb.r - 0.331264 * rgb.g + 0.5 * rgb.b;
                float cr = 0.5 * rgb.r - 0.418688 * rgb.g - 0.081312 * rgb.b;
                return vec2(cb, cr);
            }

            float computeSkinWeight(vec3 rgb) {
                vec2 cbcr = rgbToCbCr(rgb);
                float cbW = 1.0 - smoothstep(0.055, 0.16, abs(cbcr.x + 0.085));
                float crW = 1.0 - smoothstep(0.055, 0.16, abs(cbcr.y - 0.145));
                float luma = dot(rgb, vec3(0.299, 0.587, 0.114));
                return clamp(cbW * crW * smoothstep(0.10, 0.24, luma) * smoothstep(0.98, 0.85, luma), 0.0, 1.0);
            }

            // Edge-guided bilateral upsampling of 2-channel ML Kit (confidence, depth) onto full-res photo edges
            vec2 samplePhotoEdgeGuidedMatteDepth(vec2 uv, vec3 centerRgb) {
                vec2 mStep = vec2(1.0 / 256.0, 1.0 / 340.0);
                vec2 cStep = vec2(0.0028, 0.0022);
                vec2 m0 = texture2D(uAiMaskSampler, uv).ra;
                float wSum = 1.0;
                vec2 mSum = m0;

                vec3 r1 = texture2D(uTexSampler, clamp(uv + vec2(cStep.x, 0.0), vec2(0.0), vec2(1.0))).rgb;
                float w1 = exp(-dot(centerRgb - r1, centerRgb - r1) * 18.0);
                mSum += texture2D(uAiMaskSampler, clamp(uv + vec2(mStep.x, 0.0), vec2(0.0), vec2(1.0))).ra * w1;
                wSum += w1;

                vec3 r2 = texture2D(uTexSampler, clamp(uv - vec2(cStep.x, 0.0), vec2(0.0), vec2(1.0))).rgb;
                float w2 = exp(-dot(centerRgb - r2, centerRgb - r2) * 18.0);
                mSum += texture2D(uAiMaskSampler, clamp(uv - vec2(mStep.x, 0.0), vec2(0.0), vec2(1.0))).ra * w2;
                wSum += w2;

                vec3 r3 = texture2D(uTexSampler, clamp(uv + vec2(0.0, cStep.y), vec2(0.0), vec2(1.0))).rgb;
                float w3 = exp(-dot(centerRgb - r3, centerRgb - r3) * 18.0);
                mSum += texture2D(uAiMaskSampler, clamp(uv + vec2(0.0, mStep.y), vec2(0.0), vec2(1.0))).ra * w3;
                wSum += w3;

                vec3 r4 = texture2D(uTexSampler, clamp(uv - vec2(0.0, cStep.y), vec2(0.0), vec2(1.0))).rgb;
                float w4 = exp(-dot(centerRgb - r4, centerRgb - r4) * 18.0);
                mSum += texture2D(uAiMaskSampler, clamp(uv - vec2(0.0, mStep.y), vec2(0.0), vec2(1.0))).ra * w4;
                wSum += w4;

                vec2 avg = mSum / max(wSum, 0.001);
                return vec2(smoothstep(0.32, 0.68, avg.x), clamp(avg.y, 0.0, 1.0));
            }

            float photoColorDist(vec3 a, vec3 b) {
                vec2 ca = rgbToCbCr(a);
                vec2 cb = rgbToCbCr(b);
                return max(distance(ca, cb) * 2.15 + abs(dot(a - b, vec3(0.299, 0.587, 0.114))) * 0.30, length(a - b) * 0.42);
            }

            // Dynamic color-affinity vs perimeter-background segmentation for non-human subjects in still photos (zero ovals)
            float computePhotoSubjectMask(vec2 uv, vec3 curRgb) {
                vec2 anchor = vec2(uPortraitAnchor.x, 1.0 - uPortraitAnchor.y);
                vec3 fg0 = texture2D(uTexSampler, clamp(anchor, vec2(0.02), vec2(0.98))).rgb;
                vec3 fg1 = texture2D(uTexSampler, clamp(anchor + vec2(0.04, 0.0), vec2(0.02), vec2(0.98))).rgb;
                float fgDist = min(photoColorDist(curRgb, fg0), photoColorDist(curRgb, fg1));

                float bgDist = min(
                    min(
                        photoColorDist(curRgb, texture2D(uTexSampler, vec2(0.04, 0.04)).rgb),
                        photoColorDist(curRgb, texture2D(uTexSampler, vec2(0.96, 0.04)).rgb)
                    ),
                    min(
                        photoColorDist(curRgb, texture2D(uTexSampler, vec2(0.03, 0.50)).rgb),
                        photoColorDist(curRgb, texture2D(uTexSampler, vec2(0.97, 0.50)).rgb)
                    )
                );

                float distinctBg = smoothstep(0.08, 0.28, bgDist);
                float relWin = smoothstep(-0.02, 0.16, bgDist - fgDist);
                float fgMatch = 1.0 - smoothstep(0.06, 0.26, fgDist);
                float gentleEnv = 1.0 - smoothstep(0.58, 1.18, length(uv - anchor));
                return clamp(max(relWin, fgMatch) * distinctBg * mix(1.0, gentleEnv, 0.26), 0.0, 1.0);
            }

            vec3 sample2DStripLut(vec3 c) {
                vec3 clamped = clamp(c, 0.0, 1.0);
                float n = max(uLut3dSize, 2.0);
                float maxIdx = n - 1.0;
                float slots = max(uLutAtlasMaxSlots, 1.0);

                float bluePos = clamped.b * maxIdx;
                float slice0 = floor(bluePos);
                float slice1 = min(slice0 + 1.0, maxIdx);
                float fracB = bluePos - slice0;

                float invAtlasW = 1.0 / (n * n);
                float invAtlasH = 1.0 / (n * slots);

                float uLocal = (0.5 + clamped.r * maxIdx) * invAtlasW;
                float u0 = (slice0 / n) + uLocal;
                float u1 = (slice1 / n) + uLocal;
                float v = (uLutAtlasIndex * n + 0.5 + clamped.g * maxIdx) * invAtlasH;

                vec3 col0 = texture2D(uLut3dSampler, vec2(u0, v)).rgb;
                vec3 col1 = texture2D(uLut3dSampler, vec2(u1, v)).rgb;
                return mix(col0, col1, fracB);
            }

            void main() {
                vec2 uv = vQuadUv;
                float photoInBounds = 1.0;
                if (uAnamorphicFactor > 1.01) {
                    vec2 anamUv = vec2(uv.x, (uv.y - 0.5) * uAnamorphicFactor + 0.5);
                    photoInBounds = step(0.0, anamUv.y) * step(anamUv.y, 1.0);
                    uv = clamp(anamUv, vec2(0.0), vec2(1.0));
                }
                vec3 rawRgb = clamp(max(texture2D(uTexSampler, uv).rgb, vec3(0.0)) * uManualWbGains, 0.0, 1.0);
                vec3 rgb = rawRgb;
                float photoMask = 1.0;
                float photoDepth = 0.0;
                if (uStudioMode > 0.5 || uRadialDepthBlur > 0.5) {
                    if (uHasAiMask > 0.5) {
                        vec2 md = samplePhotoEdgeGuidedMatteDepth(uv, rawRgb);
                        photoMask = md.x;
                        photoDepth = md.y;
                    } else {
                        photoMask = computePhotoSubjectMask(uv, rawRgb);
                        photoDepth = clamp((1.0 - photoMask) * mix(0.35, 1.0, (1.0 - uv.y) * 0.45 + 0.55), 0.0, 1.0);
                    }
                }

                if (uBlurRadius > 0.01) {
                    float bgBlurWeight = uBlurRadius;
                    float focusDepth = 0.0;
                    float isBgFocused = 0.0;
                    if (uRadialDepthBlur > 0.5) {
                        if (uHasAiMask > 0.5) {
                            vec2 anchorTopDown = clamp(vec2(uPortraitAnchor.x, 1.0 - uPortraitAnchor.y), vec2(0.02), vec2(0.98));
                            float fd0 = texture2D(uAiMaskSampler, anchorTopDown).a;
                            float fd1 = texture2D(uAiMaskSampler, clamp(anchorTopDown + vec2(0.014, 0.0), vec2(0.01), vec2(0.99))).a;
                            float fd2 = texture2D(uAiMaskSampler, clamp(anchorTopDown - vec2(0.014, 0.0), vec2(0.01), vec2(0.99))).a;
                            float fd3 = texture2D(uAiMaskSampler, clamp(anchorTopDown + vec2(0.0, 0.014), vec2(0.01), vec2(0.99))).a;
                            float fd4 = texture2D(uAiMaskSampler, clamp(anchorTopDown - vec2(0.0, 0.014), vec2(0.01), vec2(0.99))).a;
                            focusDepth = clamp(fd0 * 0.40 + (fd1 + fd2 + fd3 + fd4) * 0.15, 0.0, 0.94);
                        }
                        float diopterSlope = clamp(1.0 + uHwFocusDiopters * 0.14, 1.0, 1.45);
                        float focalBandInner = mix(0.09, 0.028, clamp(uBlurRadius, 0.0, 1.0));
                        float focalBandOuter = mix(0.92, 0.56, clamp(uBlurRadius, 0.0, 1.0)) / diopterSlope;
                        float cocFromDepth = smoothstep(focalBandInner, max(focalBandInner + 0.12, focalBandOuter), abs(photoDepth - focusDepth));
                        isBgFocused = smoothstep(0.20, 0.44, focusDepth);
                        float fgSharpSafety = 1.0 - smoothstep(0.58, 0.94, photoMask) * 0.85;
                        float dynamicFocusLock = mix(fgSharpSafety, 1.0, isBgFocused);
                        float pixelCoc = clamp(cocFromDepth * dynamicFocusLock, 0.0, 1.0);
                        bgBlurWeight *= pixelCoc;
                    }
                    if (bgBlurWeight > 0.01) {
                        float coc = pow(clamp(bgBlurWeight, 0.0, 1.0), 1.12);
                        float baseRad = coc * (uStudioCinematicBokeh > 0.5 ? 0.068 : 0.052);
                        vec2 radScale = vec2(baseRad / max(uAspect, 0.45), baseRad);
                        float specGain = uStudioCinematicBokeh > 0.5 ? 7.2 : 4.2;
                        vec3 c0 = srgbToLinear(rgb);
                        float l0 = dot(c0, vec3(0.2126, 0.7152, 0.0722));
                        float wSum = 1.0 + pow(max(0.0, l0 - 0.36) * 2.4, 2.0) * specGain;
                        vec3 linSum = c0 * wSum;

                        vec2 g0 = vec2(0.177, 0.000) * radScale;
                        vec2 g1 = vec2(-0.226, 0.207) * radScale;
                        vec2 g2 = vec2(0.035, -0.394) * radScale;
                        vec2 g3 = vec2(0.285, 0.371) * radScale;
                        vec2 g4 = vec2(-0.522, -0.092) * radScale;
                        vec2 g5 = vec2(0.495, -0.314) * radScale;
                        vec2 g6 = vec2(-0.165, 0.616) * radScale;
                        vec2 g7 = vec2(-0.316, -0.608) * radScale;
                        vec2 g8 = vec2(0.685, 0.250) * radScale;
                        vec2 g9 = vec2(-0.713, 0.294) * radScale;
                        vec2 g10 = vec2(0.343, -0.734) * radScale;
                        vec2 g11 = vec2(0.254, 0.809) * radScale;
                        vec2 g12 = vec2(-0.764, -0.443) * radScale;
                        vec2 g13 = vec2(0.897, -0.197) * radScale;
                        vec2 g14 = vec2(-0.547, 0.779) * radScale;
                        vec2 g15 = vec2(-0.127, -0.976) * radScale;

                        vec3 s; float ls; float w; float fgGuard; float sCoc; float fgP; vec2 suv; vec2 tm;
                        suv = clamp(uv + g0, vec2(0.004), vec2(0.996)); fgGuard = 1.0; if (uHasAiMask > 0.5) { tm = texture2D(uAiMaskSampler, suv).ra; sCoc = smoothstep(0.04, 0.18, abs(tm.g - focusDepth)); fgP = mix(1.0 - smoothstep(0.28, 0.72, tm.r), sCoc, 0.68); fgGuard = mix(fgP, sCoc, isBgFocused); } s = srgbToLinear(texture2D(uTexSampler, suv).rgb); ls = dot(s, vec3(0.2126, 0.7152, 0.0722)); w = (1.0 + pow(max(0.0, ls - 0.36) * 2.4, 2.0) * specGain) * fgGuard; linSum += s * w; wSum += w;
                        suv = clamp(uv + g1, vec2(0.004), vec2(0.996)); fgGuard = 1.0; if (uHasAiMask > 0.5) { tm = texture2D(uAiMaskSampler, suv).ra; sCoc = smoothstep(0.04, 0.18, abs(tm.g - focusDepth)); fgP = mix(1.0 - smoothstep(0.28, 0.72, tm.r), sCoc, 0.68); fgGuard = mix(fgP, sCoc, isBgFocused); } s = srgbToLinear(texture2D(uTexSampler, suv).rgb); ls = dot(s, vec3(0.2126, 0.7152, 0.0722)); w = (1.0 + pow(max(0.0, ls - 0.36) * 2.4, 2.0) * specGain) * fgGuard; linSum += s * w; wSum += w;
                        suv = clamp(uv + g2, vec2(0.004), vec2(0.996)); fgGuard = 1.0; if (uHasAiMask > 0.5) { tm = texture2D(uAiMaskSampler, suv).ra; sCoc = smoothstep(0.04, 0.18, abs(tm.g - focusDepth)); fgP = mix(1.0 - smoothstep(0.28, 0.72, tm.r), sCoc, 0.68); fgGuard = mix(fgP, sCoc, isBgFocused); } s = srgbToLinear(texture2D(uTexSampler, suv).rgb); ls = dot(s, vec3(0.2126, 0.7152, 0.0722)); w = (1.0 + pow(max(0.0, ls - 0.36) * 2.4, 2.0) * specGain) * fgGuard; linSum += s * w; wSum += w;
                        suv = clamp(uv + g3, vec2(0.004), vec2(0.996)); fgGuard = 1.0; if (uHasAiMask > 0.5) { tm = texture2D(uAiMaskSampler, suv).ra; sCoc = smoothstep(0.04, 0.18, abs(tm.g - focusDepth)); fgP = mix(1.0 - smoothstep(0.28, 0.72, tm.r), sCoc, 0.68); fgGuard = mix(fgP, sCoc, isBgFocused); } s = srgbToLinear(texture2D(uTexSampler, suv).rgb); ls = dot(s, vec3(0.2126, 0.7152, 0.0722)); w = (1.0 + pow(max(0.0, ls - 0.36) * 2.4, 2.0) * specGain) * fgGuard; linSum += s * w; wSum += w;
                        suv = clamp(uv + g4, vec2(0.004), vec2(0.996)); fgGuard = 1.0; if (uHasAiMask > 0.5) { tm = texture2D(uAiMaskSampler, suv).ra; sCoc = smoothstep(0.04, 0.18, abs(tm.g - focusDepth)); fgP = mix(1.0 - smoothstep(0.28, 0.72, tm.r), sCoc, 0.68); fgGuard = mix(fgP, sCoc, isBgFocused); } s = srgbToLinear(texture2D(uTexSampler, suv).rgb); ls = dot(s, vec3(0.2126, 0.7152, 0.0722)); w = (1.0 + pow(max(0.0, ls - 0.36) * 2.4, 2.0) * specGain) * fgGuard; linSum += s * w; wSum += w;
                        suv = clamp(uv + g5, vec2(0.004), vec2(0.996)); fgGuard = 1.0; if (uHasAiMask > 0.5) { tm = texture2D(uAiMaskSampler, suv).ra; sCoc = smoothstep(0.04, 0.18, abs(tm.g - focusDepth)); fgP = mix(1.0 - smoothstep(0.28, 0.72, tm.r), sCoc, 0.68); fgGuard = mix(fgP, sCoc, isBgFocused); } s = srgbToLinear(texture2D(uTexSampler, suv).rgb); ls = dot(s, vec3(0.2126, 0.7152, 0.0722)); w = (1.0 + pow(max(0.0, ls - 0.36) * 2.4, 2.0) * specGain) * fgGuard; linSum += s * w; wSum += w;
                        suv = clamp(uv + g6, vec2(0.004), vec2(0.996)); fgGuard = 1.0; if (uHasAiMask > 0.5) { tm = texture2D(uAiMaskSampler, suv).ra; sCoc = smoothstep(0.04, 0.18, abs(tm.g - focusDepth)); fgP = mix(1.0 - smoothstep(0.28, 0.72, tm.r), sCoc, 0.68); fgGuard = mix(fgP, sCoc, isBgFocused); } s = srgbToLinear(texture2D(uTexSampler, suv).rgb); ls = dot(s, vec3(0.2126, 0.7152, 0.0722)); w = (1.0 + pow(max(0.0, ls - 0.36) * 2.4, 2.0) * specGain) * fgGuard; linSum += s * w; wSum += w;
                        suv = clamp(uv + g7, vec2(0.004), vec2(0.996)); fgGuard = 1.0; if (uHasAiMask > 0.5) { tm = texture2D(uAiMaskSampler, suv).ra; sCoc = smoothstep(0.04, 0.18, abs(tm.g - focusDepth)); fgP = mix(1.0 - smoothstep(0.28, 0.72, tm.r), sCoc, 0.68); fgGuard = mix(fgP, sCoc, isBgFocused); } s = srgbToLinear(texture2D(uTexSampler, suv).rgb); ls = dot(s, vec3(0.2126, 0.7152, 0.0722)); w = (1.0 + pow(max(0.0, ls - 0.36) * 2.4, 2.0) * specGain) * fgGuard; linSum += s * w; wSum += w;
                        suv = clamp(uv + g8, vec2(0.004), vec2(0.996)); fgGuard = 1.0; if (uHasAiMask > 0.5) { tm = texture2D(uAiMaskSampler, suv).ra; sCoc = smoothstep(0.04, 0.18, abs(tm.g - focusDepth)); fgP = mix(1.0 - smoothstep(0.28, 0.72, tm.r), sCoc, 0.68); fgGuard = mix(fgP, sCoc, isBgFocused); } s = srgbToLinear(texture2D(uTexSampler, suv).rgb); ls = dot(s, vec3(0.2126, 0.7152, 0.0722)); w = (1.0 + pow(max(0.0, ls - 0.36) * 2.4, 2.0) * specGain) * fgGuard; linSum += s * w; wSum += w;
                        suv = clamp(uv + g9, vec2(0.004), vec2(0.996)); fgGuard = 1.0; if (uHasAiMask > 0.5) { tm = texture2D(uAiMaskSampler, suv).ra; sCoc = smoothstep(0.04, 0.18, abs(tm.g - focusDepth)); fgP = mix(1.0 - smoothstep(0.28, 0.72, tm.r), sCoc, 0.68); fgGuard = mix(fgP, sCoc, isBgFocused); } s = srgbToLinear(texture2D(uTexSampler, suv).rgb); ls = dot(s, vec3(0.2126, 0.7152, 0.0722)); w = (1.0 + pow(max(0.0, ls - 0.36) * 2.4, 2.0) * specGain) * fgGuard; linSum += s * w; wSum += w;
                        suv = clamp(uv + g10, vec2(0.004), vec2(0.996)); fgGuard = 1.0; if (uHasAiMask > 0.5) { tm = texture2D(uAiMaskSampler, suv).ra; sCoc = smoothstep(0.04, 0.18, abs(tm.g - focusDepth)); fgP = mix(1.0 - smoothstep(0.28, 0.72, tm.r), sCoc, 0.68); fgGuard = mix(fgP, sCoc, isBgFocused); } s = srgbToLinear(texture2D(uTexSampler, suv).rgb); ls = dot(s, vec3(0.2126, 0.7152, 0.0722)); w = (1.0 + pow(max(0.0, ls - 0.36) * 2.4, 2.0) * specGain) * fgGuard; linSum += s * w; wSum += w;
                        suv = clamp(uv + g11, vec2(0.004), vec2(0.996)); fgGuard = 1.0; if (uHasAiMask > 0.5) { tm = texture2D(uAiMaskSampler, suv).ra; sCoc = smoothstep(0.04, 0.18, abs(tm.g - focusDepth)); fgP = mix(1.0 - smoothstep(0.28, 0.72, tm.r), sCoc, 0.68); fgGuard = mix(fgP, sCoc, isBgFocused); } s = srgbToLinear(texture2D(uTexSampler, suv).rgb); ls = dot(s, vec3(0.2126, 0.7152, 0.0722)); w = (1.0 + pow(max(0.0, ls - 0.36) * 2.4, 2.0) * specGain) * fgGuard; linSum += s * w; wSum += w;
                        suv = clamp(uv + g12, vec2(0.004), vec2(0.996)); fgGuard = 1.0; if (uHasAiMask > 0.5) { tm = texture2D(uAiMaskSampler, suv).ra; sCoc = smoothstep(0.04, 0.18, abs(tm.g - focusDepth)); fgP = mix(1.0 - smoothstep(0.28, 0.72, tm.r), sCoc, 0.68); fgGuard = mix(fgP, sCoc, isBgFocused); } s = srgbToLinear(texture2D(uTexSampler, suv).rgb); ls = dot(s, vec3(0.2126, 0.7152, 0.0722)); w = (1.0 + pow(max(0.0, ls - 0.36) * 2.4, 2.0) * specGain) * fgGuard; linSum += s * w; wSum += w;
                        suv = clamp(uv + g13, vec2(0.004), vec2(0.996)); fgGuard = 1.0; if (uHasAiMask > 0.5) { tm = texture2D(uAiMaskSampler, suv).ra; sCoc = smoothstep(0.04, 0.18, abs(tm.g - focusDepth)); fgP = mix(1.0 - smoothstep(0.28, 0.72, tm.r), sCoc, 0.68); fgGuard = mix(fgP, sCoc, isBgFocused); } s = srgbToLinear(texture2D(uTexSampler, suv).rgb); ls = dot(s, vec3(0.2126, 0.7152, 0.0722)); w = (1.0 + pow(max(0.0, ls - 0.36) * 2.4, 2.0) * specGain) * fgGuard; linSum += s * w; wSum += w;
                        suv = clamp(uv + g14, vec2(0.004), vec2(0.996)); fgGuard = 1.0; if (uHasAiMask > 0.5) { tm = texture2D(uAiMaskSampler, suv).ra; sCoc = smoothstep(0.04, 0.18, abs(tm.g - focusDepth)); fgP = mix(1.0 - smoothstep(0.28, 0.72, tm.r), sCoc, 0.68); fgGuard = mix(fgP, sCoc, isBgFocused); } s = srgbToLinear(texture2D(uTexSampler, suv).rgb); ls = dot(s, vec3(0.2126, 0.7152, 0.0722)); w = (1.0 + pow(max(0.0, ls - 0.36) * 2.4, 2.0) * specGain) * fgGuard; linSum += s * w; wSum += w;
                        suv = clamp(uv + g15, vec2(0.004), vec2(0.996)); fgGuard = 1.0; if (uHasAiMask > 0.5) { tm = texture2D(uAiMaskSampler, suv).ra; sCoc = smoothstep(0.04, 0.18, abs(tm.g - focusDepth)); fgP = mix(1.0 - smoothstep(0.28, 0.72, tm.r), sCoc, 0.68); fgGuard = mix(fgP, sCoc, isBgFocused); } s = srgbToLinear(texture2D(uTexSampler, suv).rgb); ls = dot(s, vec3(0.2126, 0.7152, 0.0722)); w = (1.0 + pow(max(0.0, ls - 0.36) * 2.4, 2.0) * specGain) * fgGuard; linSum += s * w; wSum += w;

                        vec3 bokehRgb = linearToSrgb(acesFilmicHighlightShoulder(max(linSum / max(wSum, 0.001), vec3(0.0))));
                        rgb = mix(rgb, bokehRgb, clamp(bgBlurWeight * 1.65, 0.0, 1.0));
                    }
                }

                if (uApplyMatrix > 0.5) {
                    rgb = vec3(
                        dot(rgb, uRowR.xyz) + uRowR.w,
                        dot(rgb, uRowG.xyz) + uRowG.w,
                        dot(rgb, uRowB.xyz) + uRowB.w
                    );
                }

                if (uHasLut3d > 0.5 && uLutAtlasIntensity > 0.001) {
                    vec3 lutGraded = sample2DStripLut(clamp(rgb, 0.0, 1.0));
                    rgb = mix(rgb, lutGraded, clamp(uLutAtlasIntensity, 0.0, 1.0));
                }

                if (abs(uStyleTone) > 0.01 || abs(uStyleColor) > 0.01) {
                    float skinW = computeSkinWeight(rawRgb);
                    float protectW = clamp(uStyleSkinProtect * skinW, 0.0, 0.85);
                    vec3 linGrade = srgbToLinear(clamp(rgb, 0.0, 1.0));
                    float toneEff = uStyleTone * mix(1.0, 0.76, protectW);
                    float lumaT = dot(linGrade, vec3(0.2126, 0.7152, 0.0722));
                    float shadowZone = 1.0 - smoothstep(0.01, 0.28, lumaT);
                    vec3 expScale = linGrade * exp2(toneEff * 0.62) + vec3(toneEff * 0.032 * shadowZone);
                    float contrastK = 1.0 + (toneEff >= 0.0 ? toneEff * 0.18 : -toneEff * 0.22);
                    linGrade = acesFilmicHighlightShoulder(max(((expScale - vec3(0.18)) * contrastK) + vec3(0.18), vec3(0.0)));

                    float lumaS = dot(linGrade, vec3(0.2126, 0.7152, 0.0722));
                    float maxC = max(linGrade.r, max(linGrade.g, linGrade.b));
                    float minC = min(linGrade.r, min(linGrade.g, linGrade.b));
                    float curChroma = clamp(maxC - minC, 0.0, 1.0);
                    float satBoost = (uStyleColor > 0.0)
                        ? mix(uStyleColor, uStyleColor * 0.58, protectW)
                        : uStyleColor;
                    float vibranceSlope = (satBoost > 0.0)
                        ? (1.0 + satBoost * 1.18 * (1.0 - curChroma * 0.45))
                        : (1.0 + satBoost * 0.92);
                    linGrade = max(mix(vec3(lumaS), linGrade, clamp(vibranceSlope, 0.04, 2.25)), vec3(0.0));
                    float warmAmt = satBoost * curChroma;
                    linGrade.r += warmAmt * 0.030;
                    linGrade.g += warmAmt * 0.008;
                    linGrade.b = max(0.0, linGrade.b - warmAmt * 0.028);
                    rgb = clamp(linearToSrgb(acesFilmicHighlightShoulder(linGrade)), 0.0, 1.0);
                }

                bool hasPhotoGrade = (uApplyMatrix > 0.5 || uHasLut3d > 0.5 || abs(uStyleTone) > 0.01 || abs(uStyleColor) > 0.01);
                if (hasPhotoGrade) {
                    rgb = mix(rawRgb, clamp(rgb, 0.0, 1.0), clamp(uStylePalette, 0.0, 1.0));
                } else if (abs(uStylePalette - 0.85) > 0.02 && uStylePalette < 0.995) {
                    float palDelta = (clamp(uStylePalette, 0.0, 1.0) - 0.5) * 0.36;
                    float lPal = dot(rgb, vec3(0.2126, 0.7152, 0.0722));
                    rgb = mix(vec3(lPal), rgb, clamp(1.0 + palDelta * 0.90, 0.55, 1.48));
                    rgb = clamp(((rgb - vec3(0.5)) * (1.0 + palDelta * 0.32)) + vec3(0.5), 0.0, 1.0);
                }

                if (uGlow > 0.01) {
                    float luma = dot(rgb, vec3(0.2126, 0.7152, 0.0722));
                    rgb += vec3(1.0, 0.88, 0.76) * smoothstep(0.62, 1.0, luma) * uGlow * 0.20;
                }

                if (uStudioMode > 0.5) {
                    vec2 anchor = vec2(uPortraitAnchor.x, 1.0 - uPortraitAnchor.y);
                    vec2 fRadii = max(uFaceRadii * 1.45, vec2(0.16, 0.22));
                    vec2 faceCoord = (uv - anchor) / fRadii;
                    float r2 = clamp(dot(faceCoord, faceCoord), 0.0, 0.98);
                    vec3 normalN = normalize(vec3(faceCoord.x, -faceCoord.y, sqrt(max(0.02, 1.0 - r2))));
                    float faceRegion = photoMask * (1.0 - smoothstep(0.80, 1.30, length(faceCoord)));
                    float depthBand = smoothstep(0.08, 0.72, photoDepth);
                    vec2 silStep = vec2(1.0 / 256.0, 1.0 / 340.0);
                    float mR = (uHasAiMask > 0.5) ? texture2D(uAiMaskSampler, clamp(uv + vec2(silStep.x, 0.0), vec2(0.0), vec2(1.0))).r : photoMask;
                    float mL = (uHasAiMask > 0.5) ? texture2D(uAiMaskSampler, clamp(uv - vec2(silStep.x, 0.0), vec2(0.0), vec2(1.0))).r : photoMask;
                    float mU = (uHasAiMask > 0.5) ? texture2D(uAiMaskSampler, clamp(uv - vec2(0.0, silStep.y), vec2(0.0), vec2(1.0))).r : photoMask;
                    float mD = (uHasAiMask > 0.5) ? texture2D(uAiMaskSampler, clamp(uv + vec2(0.0, silStep.y), vec2(0.0), vec2(1.0))).r : photoMask;
                    vec2 silNormal = vec2(mL - mR, mD - mU);

                    if (uStudioRelightKind > 0.5 && uStudioRelightKind < 1.5) {
                        float ndotl = max(0.0, dot(normalN, normalize(vec3(0.04, 0.34, 0.94))));
                        float depthSep = 1.0 - depthBand * (1.0 - photoMask * 0.85) * (uStudioFalloff * 0.42);
                        rgb = clamp(rgb * mix(1.0, 0.94 + ndotl * 0.24, faceRegion) * depthSep, 0.0, 1.0);
                    } else if (uStudioRelightKind >= 1.5) {
                        float ndotl = max(0.0, dot(normalN, normalize(vec3(-0.62, 0.34, 0.71))));
                        float specKiss = pow(ndotl, 6.0) * 0.14 * faceRegion;
                        float depthDim = 1.0 - depthBand * (1.0 - photoMask * 0.90) * (uStudioFalloff * 0.72);
                        rgb = clamp(rgb * mix(1.0, 0.68 + ndotl * 0.52, faceRegion) * depthDim + vec3(specKiss), 0.0, 1.0);
                    }

                    float cutoutAlpha = smoothstep(0.24, 0.68, photoMask);
                    float edgeBand = clamp(cutoutAlpha * (1.0 - cutoutAlpha) * 4.0, 0.0, 1.0);
                    if (uStudioStageBlack > 0.5) {
                        float topKey = clamp(0.5 + 0.5 * dot(normalN, normalize(vec3(0.0, 0.46, 0.89))), 0.0, 1.0);
                        vec3 litSubject = clamp((rgb * mix(1.0, 0.74 + 0.44 * topKey, photoMask) - vec3(0.5)) * 1.14 + vec3(0.5), 0.0, 1.0);
                        rgb = mix(vec3(0.0), litSubject, cutoutAlpha);
                    } else if (uStudioStageWhite > 0.5 || uStudioHighKey > 0.5) {
                        float keyFill = clamp(0.5 + 0.5 * dot(normalN, normalize(vec3(0.06, 0.32, 0.94))), 0.0, 1.0);
                        vec3 litSubject = clamp(rgb * mix(1.0, 0.90 + 0.22 * keyFill, photoMask), 0.0, 1.0);
                        vec3 whiteBg = (uStudioStageWhite > 0.5) ? vec3(0.99) : vec3(0.97);
                        vec3 wrapped = mix(litSubject, whiteBg, edgeBand * 0.18);
                        rgb = mix(whiteBg, wrapped, cutoutAlpha);
                    } else if (uStudioCutoutBackdrop > 0.5) {
                        vec3 cycGrad = clamp(mix(uStudioCutoutColor * 0.84, uStudioCutoutColor * 1.12, 1.0 - uv.y), 0.0, 1.0);
                        vec3 wrappedFg = mix(clamp(rgb, 0.0, 1.0), cycGrad, edgeBand * 0.22);
                        rgb = mix(cycGrad, wrappedFg, cutoutAlpha);
                    } else if (uStudioColorPop > 0.5) {
                        float bgLuma = dot(rgb, vec3(0.2126, 0.7152, 0.0722));
                        vec3 vividSub = clamp(mix(vec3(bgLuma), rgb, 1.14), 0.0, 1.0);
                        rgb = mix(vec3(bgLuma * 0.86), vividSub, cutoutAlpha);
                    } else if (uStudioCinematicBokeh > 0.5) {
                        vec3 warmSub = clamp(rgb * vec3(1.03, 1.00, 0.97), 0.0, 1.0);
                        vec3 coolBg = clamp(rgb * vec3(0.94, 0.98, 1.05), 0.0, 1.0);
                        rgb = mix(warmSub, coolBg, depthBand * (1.0 - photoMask * 0.85) * 0.65);
                    } else if (uStudioRimGlow > 0.5) {
                        float darkDepth = depthBand * (0.65 + uStudioFalloff * 0.45);
                        vec3 darkenedBg = rgb * mix(1.0, 0.30, clamp(darkDepth * (1.0 - cutoutAlpha * 0.92), 0.0, 0.82));
                        float rimStrength = clamp(length(silNormal) * 2.6 + edgeBand * 0.90, 0.0, 1.0);
                        float keyRimDir = clamp(0.45 + 0.55 * dot(normalize(silNormal + vec2(0.001, 0.001)), normalize(vec2(-0.7, 0.7))), 0.28, 1.0);
                        rgb = clamp(darkenedBg + vec3(1.0, 0.78, 0.52) * rimStrength * keyRimDir * 0.56, 0.0, 1.0);
                    } else if (uStudioSpotlight > 0.5 && uStudioRelightKind < 0.5) {
                        float fall = depthBand * (1.0 - photoMask * 0.82) * clamp(uStudioFalloff, 0.0, 0.68);
                        rgb *= (1.0 - fall);
                    }
                }

                if (uVignette > 0.01) {
                    float dv = distance(uv, vec2(0.5));
                    float v = smoothstep(0.42, 0.96, dv);
                    rgb *= (1.0 - v * v * uVignette * 0.72);
                }

                if (uCineMist > 0.01) {
                    vec2 pmR1 = vec2(0.008, 0.006) * (0.65 + uCineMist * 0.75);
                    vec2 pmR2 = pmR1 * 2.15;
                    vec3 pBloom = vec3(0.0);
                    vec3 p0 = texture2D(uTexSampler, clamp(uv + vec2(pmR1.x, 0.0), vec2(0.0), vec2(1.0))).rgb;
                    vec3 p1 = texture2D(uTexSampler, clamp(uv - vec2(pmR1.x, 0.0), vec2(0.0), vec2(1.0))).rgb;
                    vec3 p2 = texture2D(uTexSampler, clamp(uv + vec2(0.0, pmR1.y), vec2(0.0), vec2(1.0))).rgb;
                    vec3 p3 = texture2D(uTexSampler, clamp(uv - vec2(0.0, pmR1.y), vec2(0.0), vec2(1.0))).rgb;
                    vec3 p4 = texture2D(uTexSampler, clamp(uv + vec2(pmR2.x, pmR2.y) * 0.707, vec2(0.0), vec2(1.0))).rgb;
                    vec3 p5 = texture2D(uTexSampler, clamp(uv + vec2(-pmR2.x, pmR2.y) * 0.707, vec2(0.0), vec2(1.0))).rgb;
                    vec3 p6 = texture2D(uTexSampler, clamp(uv + vec2(pmR2.x, -pmR2.y) * 0.707, vec2(0.0), vec2(1.0))).rgb;
                    vec3 p7 = texture2D(uTexSampler, clamp(uv + vec2(-pmR2.x, -pmR2.y) * 0.707, vec2(0.0), vec2(1.0))).rgb;
                    pBloom += p0 * smoothstep(0.66, 0.98, dot(p0, vec3(0.2126, 0.7152, 0.0722)));
                    pBloom += p1 * smoothstep(0.66, 0.98, dot(p1, vec3(0.2126, 0.7152, 0.0722)));
                    pBloom += p2 * smoothstep(0.66, 0.98, dot(p2, vec3(0.2126, 0.7152, 0.0722)));
                    pBloom += p3 * smoothstep(0.66, 0.98, dot(p3, vec3(0.2126, 0.7152, 0.0722)));
                    pBloom += p4 * smoothstep(0.66, 0.98, dot(p4, vec3(0.2126, 0.7152, 0.0722))) * 0.75;
                    pBloom += p5 * smoothstep(0.66, 0.98, dot(p5, vec3(0.2126, 0.7152, 0.0722))) * 0.75;
                    pBloom += p6 * smoothstep(0.66, 0.98, dot(p6, vec3(0.2126, 0.7152, 0.0722))) * 0.75;
                    pBloom += p7 * smoothstep(0.66, 0.98, dot(p7, vec3(0.2126, 0.7152, 0.0722))) * 0.75;
                    pBloom /= 7.0;
                    vec3 pMistTint = pBloom * vec3(1.04, 1.01, 0.96);
                    rgb = 1.0 - (1.0 - clamp(rgb, 0.0, 1.0)) * (1.0 - clamp(pMistTint * uCineMist * 0.82, 0.0, 0.85));
                    rgb = mix(rgb, rgb * 0.96 + vec3(0.028), uCineMist * 0.45);
                }

                if (uProLog > 0.5) {
                    rgb = linearToProLog(srgbToLinear(clamp(rgb, 0.0, 1.0)));
                }

                // Triangular sub-LSB dithering for banding-free still photos
                float pd1 = fastPhotoHash(uv * vec2(2048.0, 2730.0) + vec2(11.3, 29.7));
                float pd2 = fastPhotoHash(uv * vec2(2048.0, 2730.0) + vec2(47.1, 7.9));
                rgb += vec3((pd1 + pd2 - 1.0) * (0.65 / 255.0));
                if (uAnamorphicFactor > 1.01) {
                    rgb *= photoInBounds;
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
    private var hasLiveStyleOverride: Boolean = false

    @Volatile
    private var hasLivePaletteOverride: Boolean = false

    @Volatile
    private var liveStyleTone: Float = 0f

    @Volatile
    private var liveStyleColor: Float = 0f

    @Volatile
    private var liveStyleSkinProtect: Float = 0.72f

    @Volatile
    private var liveStylePalette: Float = 1f

    @Volatile
    private var hasLiveStudioBlurOverride: Boolean = false

    @Volatile
    private var liveStudioBlur: Float = 0.55f

    // Lock-free hardware Camera2 face + tap-focus tracking for DSLR Portrait depth & Stage Light cutout
    @Volatile
    private var hwHasFace: Boolean = false

    @Volatile
    private var hwFaceCenterX: Float = 0.50f

    @Volatile
    private var hwFaceCenterY: Float = 0.60f

    @Volatile
    private var hwFaceRadiusX: Float = 0.16f

    @Volatile
    private var hwFaceRadiusY: Float = 0.20f

    @Volatile
    private var liveFocusX: Float = 0.50f

    @Volatile
    private var liveFocusY: Float = 0.58f

    @Volatile
    private var userFocusActive: Boolean = false

    @Volatile
    private var hwFocusDiopters: Float = 0f

    @Volatile
    private var hwAperture: Float = 0f

    @Volatile
    private var hlg10InputActive: Boolean = false

    @Volatile
    private var hlg10PipelineSupported: Boolean = false

    @Volatile
    private var gles3ContextActive: Boolean = false

    @Volatile
    private var halfFloatRenderTargetsSupported: Boolean = false

    // Lock-free Edits-style live Green Screen cutout framing override (zero Compose/CameraX overhead)
    @Volatile
    private var hasLiveSubjectTransformOverride: Boolean = false

    @Volatile
    private var liveSubjectScale: Float = 1f

    @Volatile
    private var liveSubjectOffsetX: Float = 0f

    @Volatile
    private var liveSubjectOffsetY: Float = 0f

    @Volatile
    private var bgPhotoAspect: Float = 9f / 16f

    @Volatile
    private var bgVideoAspect: Float = 9f / 16f

    @Volatile
    private var greenScreenLightWrap: Float = GreenScreenTransformState.DEFAULT_LIGHT_WRAP

    // Lock-free live color matrix override during 60fps iPhone Palette pill drags
    @Volatile
    private var hasLiveMatrixOverride: Boolean = false

    @Volatile
    private var liveApplyMatrix: Boolean = false

    @Volatile
    private var liveRowR: FloatArray = floatArrayOf(1f, 0f, 0f, 0f)

    @Volatile
    private var liveRowG: FloatArray = floatArrayOf(0f, 1f, 0f, 0f)

    @Volatile
    private var liveRowB: FloatArray = floatArrayOf(0f, 0f, 1f, 0f)

    @Volatile
    private var currentMotion: LiveCameraMotionTransform = LiveCameraMotionTransform.IDENTITY

    // Direct 200Hz timestamp-synced HorizonGyroBuffer for zero-wobble Preview + VideoCapture horizon lock
    @Volatile
    private var horizonGyroBuffer: HorizonGyroBuffer? = null

    @Volatile
    private var horizonLockDirectEnabled: Boolean = false

    @Volatile
    private var isFrontLensFacing: Boolean = false

    @Volatile
    private var constantCropFor360: Boolean = false

    // Accessed exclusively on glThread — smooth lock/unlock transition blend (0 = raw, 1 = fully locked)
    private var horizonLockBlend: Float = 0f

    // Verified per-session VideoCapture GPU bake counters so finalizeRecordingTake knows with 100% certainty
    // whether VideoCapture frames actually flowed through the GL Horizon Lock pass.
    @Volatile
    private var videoCaptureFramesBakedCount: Int = 0

    @Volatile
    private var videoCaptureHorizonBakedCount: Int = 0

    val didBakeVideoCaptureFrames: Boolean
        get() = videoCaptureFramesBakedCount > 0

    val didBakeVideoCaptureHorizonLock: Boolean
        get() = videoCaptureHorizonBakedCount > 0

    @Volatile
    private var tileSamplingEnabled: Boolean = false

    @Volatile
    private var tileHighResMode: Boolean = false

    @Volatile
    private var tileCallback: ((ImageBitmap) -> Unit)? = null

    @Volatile
    private var tileSnapshotCaptured: Boolean = false

    @Volatile
    private var lastTileCaptureMs: Long = 0L

    // Live 32-bin Exposure Histogram (~8Hz zero-alloc readback when Pro Histogram HUD is active)
    @Volatile
    private var histogramEnabled: Boolean = false

    @Volatile
    private var histogramCallback: ((List<Float>) -> Unit)? = null

    @Volatile
    private var lastHistogramMs: Long = 0L

    private var histReadBuffer: ByteBuffer? = null
    private val histBinsScratch = FloatArray(32)

    // Lock-free 60fps manual Kelvin WB live override during Pro WB slider drags
    @Volatile
    private var hasLiveManualWbOverride: Boolean = false

    @Volatile
    private var liveManualWbR: Float = 1.0f

    @Volatile
    private var liveManualWbG: Float = 1.0f

    @Volatile
    private var liveManualWbB: Float = 1.0f

    private var dummy2dTexId: Int = 0

    @Volatile
    private var recordingActive: Boolean = false

    @Volatile
    private var effectErrorCallback: ((Throwable) -> Unit)? = null

    private data class OutputTarget(
        val surfaceOutput: SurfaceOutput,
        val eglSurface: EGLSurface,
        val width: Int,
        val height: Int,
        val texMatrix: FloatArray = FloatArray(16).apply { Matrix.setIdentityM(this, 0) }
    )

    // EGL / GL state — accessed exclusively on glThread (nullable for safe lifecycle + JVM tests)
    private var eglDisplay: EGLDisplay? = null
    private var eglContext: EGLContext? = null
    private var eglConfig: EGLConfig? = null
    private var pbufferSurface: EGLSurface? = null
    private val outputTargets = LinkedHashMap<SurfaceOutput, OutputTarget>()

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

    // Optional MediaPipe SelfieSegmenter 8-bit luminance texture fed asynchronously (Meta Hybrid Stage 1 -> 2)
    @Volatile
    private var doubleBufferedMaskStore: DoubleBufferedMaskStore? = null

    private var aiMaskTexId: Int = 0
    private var aiMaskUploadedWidth: Int = 0
    private var aiMaskUploadedHeight: Int = 0
    private var aiMaskDirectBuf: ByteBuffer? = null
    private val aiMaskLock = Any()
    private var pendingAiMaskBytes: ByteArray? = null
    private var pendingAiMaskW: Int = 0
    private var pendingAiMaskH: Int = 0
    @Volatile
    private var hasAiMask: Boolean = false

    // Dynamically sized FBO (144x180 filter tiles OR 540x720 HD Dual-Panel live stream) + 2-slot pooled bitmaps
    private var tileFboId: Int = 0
    private var tileFboTexId: Int = 0
    private var tileFboWidth: Int = 0
    private var tileFboHeight: Int = 0
    private var tileReadBuffer: ByteBuffer? = null
    private var tileByteScratch: ByteArray? = null
    private var tileIntPixels: IntArray? = null
    private val tileBitmapPool: Array<Bitmap?> = arrayOfNulls(2)
    private var tilePoolSlot: Int = 0

    // Reusable Fast Snap FBO + buffers for zero-shutter-lag (~12ms) GPU photo capture
    private var fastSnapFboId: Int = 0
    private var fastSnapTexId: Int = 0
    private var fastSnapWidth: Int = 0
    private var fastSnapHeight: Int = 0
    private var fastSnapReadBuffer: ByteBuffer? = null
    private var fastSnapIntPixels: IntArray? = null

    // Multi-pass Dual-Kawase optical bokeh pyramid FBOs (half-res 360x640 <-> quarter-res 180x320, RGBA16F when supported)
    private val bokehFboIds = IntArray(2)
    private val bokehTexIds = IntArray(2)
    private var bokehPyramidReady: Boolean = false

    // Live GPU motion-adaptive temporal denoise ping-pong FBOs (540x960, allocated lazily when Night Boost is active)
    private val temporalFboIds = IntArray(2)
    private val temporalTexIds = IntArray(2)
    private var temporalPingPong: Int = 0
    private var temporalInitialized: Boolean = false
    private var temporalDenoiseReady: Boolean = false

    // Reusable render-loop target scratch lists (zero heap allocations per frame at 60-120 FPS)
    private val targetsScratch = ArrayList<OutputTarget>(3)
    private val targetsMaskScratch = ArrayList<Int>(3)

    private var passthroughProgram: Int = 0
    private var unifiedProgram: Int = 0
    private var matteProgram: Int = 0
    private var kawaseDownProgram: Int = 0
    private var kawaseBlurProgram: Int = 0
    private var temporalDenoiseProgram: Int = 0
    private var stripProgram: Int = 0
    private var photoProgram: Int = 0

    // Optional flattened (N*N)xN 2D-Strip 3D LUT texture OR Nothing-style 16-slot 33³ CubeLutAtlas
    private var lut3dTexId: Int = 0
    @Volatile
    private var hasLut3d: Boolean = false
    @Volatile
    private var lut3dSize: Float = 17f

    val cubeLutAtlas: CubeLutAtlas = CubeLutAtlas()
    val stripLayoutState: StripLayoutState = StripLayoutState()
    @Volatile
    private var activeLutAtlasSlot: Int = 0
    @Volatile
    private var bypassLookForCompare: Boolean = false
    @Volatile
    private var activeLutAtlasIntensity: Float = 1f
    private var stripEglSurface: EGLSurface? = null
    private var stripWidth: Int = 0
    private var stripHeight: Int = 0
    private val quadPosBuf: FloatBuffer = createFloatBuffer(STRIP_MESH_POS)
    private val quadUvBuf: FloatBuffer = createFloatBuffer(STRIP_MESH_UV)
    private val stMatrix = FloatArray(16).apply { Matrix.setIdentityM(this, 0) }
    private val texMatrix = FloatArray(16).apply { Matrix.setIdentityM(this, 0) }
    private val uprightTexMatrix = FloatArray(16).apply { Matrix.setIdentityM(this, 0) }
    private val rotScratchMat = FloatArray(16).apply { Matrix.setIdentityM(this, 0) }
    private val bufToScreenScratch = FloatArray(16).apply { Matrix.setIdentityM(this, 0) }
    private val screenToCamScratch = FloatArray(16).apply { Matrix.setIdentityM(this, 0) }
    private val tileAspectFillMat = FloatArray(16).apply { Matrix.setIdentityM(this, 0) }
    private val tileCropScratchMat = FloatArray(16).apply { Matrix.setIdentityM(this, 0) }
    @Volatile
    private var inputRotationDegrees: Int = 90
    @Volatile
    private var inputIsMirroring: Boolean = false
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
    private var matAiMaskLoc = -1
    private var matHasBgPlateLoc = -1
    private var matHasAiMaskLoc = -1
    private var matAiMaskFlipXLoc = -1
    private var matMaskInitLoc = -1
    private var matThresholdLoc = -1
    private var matSoftnessLoc = -1
    private var matPortraitModeLoc = -1
    private var matHasFaceLoc = -1
    private var matFaceCenterLoc = -1
    private var matFaceRadiiLoc = -1
    private var matFocusPointLoc = -1
    private var matUserFocusActiveLoc = -1

    private var stripPosLoc = -1
    private var stripUvLoc = -1
    private var stripTexMatLoc = -1
    private var stripSamplerLoc = -1
    private var stripLutAtlasLoc = -1
    private var stripLutSizeLoc = -1
    private var stripMaxSlotsLoc = -1
    private var stripLutIndexLoc = -1
    private var stripLutIntensityLoc = -1

    private var uniPosLoc = -1
    private var uniUvLoc = -1
    private var uniTexMatLoc = -1
    private var uniBufToScreenMatLoc = -1
    private var uniScreenToCamMatLoc = -1
    private var uniBgVidMatLoc = -1
    private var uniSamplerLoc = -1
    private var uniBgPhotoLoc = -1
    private var uniBgVideoLoc = -1
    private var uniMatteSamplerLoc = -1
    private var uniLut3dSamplerLoc = -1
    private var uniBokehSamplerLoc = -1
    private var uniTemporalSamplerLoc = -1
    private var uniHasBokehPyramidLoc = -1
    private var uniHasTemporalDenoiseLoc = -1
    private var uniProLogLoc = -1
    private var uniInputIsHlgLoc = -1
    private var uniHwFocusDioptersLoc = -1
    private var uniHwApertureLoc = -1
    private var uniHasLut3dLoc = -1
    private var uniLut3dSizeLoc = -1
    private var uniLutAtlasIndexLoc = -1
    private var uniLutAtlasMaxSlotsLoc = -1
    private var uniLutAtlasIntensityLoc = -1
    private var uniHasMotionLoc = -1
    private var uniRollCosLoc = -1
    private var uniRollSinLoc = -1
    private var uniTotalScaleLoc = -1
    private var uniAspectLoc = -1
    private var uniCombinedOffsetLoc = -1
    private var uniRollingShutterSkewLoc = -1
    private var uniApplyMatrixLoc = -1
    private var uniRowRLoc = -1
    private var uniRowGLoc = -1
    private var uniRowBLoc = -1
    private var uniStyleToneLoc = -1
    private var uniStyleColorLoc = -1
    private var uniStyleSkinProtectLoc = -1
    private var uniStylePaletteLoc = -1
    private var uniSkinSmoothLoc = -1
    private var uniBlurRadiusLoc = -1
    private var uniRadialDepthBlurLoc = -1
    private var uniGlowLoc = -1
    private var uniVignetteLoc = -1
    private var uniGrainLoc = -1
    private var uniGrainSeedLoc = -1
    private var uniStudioModeLoc = -1
    private var uniStudioSpotlightLoc = -1
    private var uniStudioFalloffLoc = -1
    private var uniStudioHighKeyLoc = -1
    private var uniStudioStageBlackLoc = -1
    private var uniStudioStageWhiteLoc = -1
    private var uniStudioCutoutBackdropLoc = -1
    private var uniStudioColorPopLoc = -1
    private var uniStudioCinematicBokehLoc = -1
    private var uniStudioRimGlowLoc = -1
    private var uniStudioRelightKindLoc = -1
    private var uniStudioCutoutColorLoc = -1
    private var uniHasMatteLoc = -1
    private var uniMatteFlipXLoc = -1
    private var uniPortraitAnchorLoc = -1
    private var uniFaceRadiiLoc = -1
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
    private var uniBgAspectLoc = -1
    private var uniLightWrapLoc = -1
    private var uniNightBoostLoc = -1
    private var smoothedNightBoost = 0f
    private var uniAnamorphicFactorLoc = -1
    private var uniManualWbGainsLoc = -1
    private var uniIsPreviewTargetLoc = -1
    private var uniFocusPeakingLoc = -1
    private var uniZebraThresholdLoc = -1
    private var uniFalseColorLoc = -1
    private var uniShowDepthMapLoc = -1
    private var uniCineMistLoc = -1
    private var uniSplitPositionLoc = -1
    private var uniLightTrailsLoc = -1

    private var kdPosLoc = -1
    private var kdUvLoc = -1
    private var kdTexMatLoc = -1
    private var kdSamplerLoc = -1
    private var kdMatteLoc = -1
    private var kdHasMatteLoc = -1
    private var kdFocusAnchorLoc = -1
    private var kdSpecGainLoc = -1
    private var kdInputIsHlgLoc = -1
    private var kdTexelSizeLoc = -1

    private var kbPosLoc = -1
    private var kbUvLoc = -1
    private var kbSrcSamplerLoc = -1
    private var kbTexelSizeLoc = -1
    private var kbOffsetLoc = -1

    private var tdPosLoc = -1
    private var tdUvLoc = -1
    private var tdTexMatLoc = -1
    private var tdSamplerLoc = -1
    private var tdPrevSamplerLoc = -1
    private var tdInitLoc = -1
    private var tdInputIsHlgLoc = -1
    private var tdTexelSizeLoc = -1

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
        hasLiveStyleOverride = false
        hasLivePaletteOverride = false
        hasLiveMatrixOverride = false
        hasLiveSubjectTransformOverride = false
        hasLiveStudioBlurOverride = false
        hasLiveManualWbOverride = false
    }

    fun currentParamsSnapshot(): LiveCameraRenderParams = currentParams

    /**
     * Enables or disables ~8Hz real-time 32-bin luminance histogram sampling on the GL thread.
     */
    fun setHistogramCallback(enabled: Boolean, callback: ((List<Float>) -> Unit)?) {
        histogramEnabled = enabled
        histogramCallback = if (enabled) callback else null
        if (!enabled) {
            lastHistogramMs = 0L
        }
    }

    /**
     * Instantly switches the live viewfinder into 100% ungraded original mode while held,
     * preserving active recording grading and zero shader recompiles.
     */
    fun setBypassLookForCompare(bypass: Boolean) {
        bypassLookForCompare = bypass
    }

    /**
     * Lock-free 60fps GPU White Balance multiplier push for Pro Kelvin drags and fallback when
     * Camera2 hardware manual AWB gains are unavailable.
     */
    fun updateManualWbKelvin(kelvin: Int?) {
        if (kelvin == null) {
            hasLiveManualWbOverride = false
            liveManualWbR = 1f
            liveManualWbG = 1f
            liveManualWbB = 1f
        } else {
            val (r, g, b) = kelvinToRgbMultipliers(kelvin)
            liveManualWbR = r
            liveManualWbG = g
            liveManualWbB = b
            hasLiveManualWbOverride = true
        }
    }

    /**
     * Lock-free @Volatile shader uniform push called directly during 2D dot-matrix pad drags,
     * allowing 60fps viewfinder tone/color updates with zero Compose recompositions.
     */
    fun updateStyleUniforms(tone: Float, color: Float, skinProtection: Float) {
        liveStyleTone = tone.coerceIn(-1f, 1f)
        liveStyleColor = color.coerceIn(-1f, 1f)
        liveStyleSkinProtect = skinProtection.coerceIn(0f, 1f)
        hasLiveStyleOverride = true
    }

    /**
     * Lock-free @Volatile Portrait aperture f-stop bokeh push (`0.0` = f/16 sharp .. `1.0` = f/1.4 bokeh)
     * during 60fps mechanical vernier ruler drags.
     */
    fun updateStudioBlurUniform(blurIntensity: Float) {
        liveStudioBlur = blurIntensity.coerceIn(0f, 1f)
        hasLiveStudioBlurOverride = true
    }

    /**
     * Returns true when a Nothing 3D LUT Atlas slot or custom `.cube` LUT is active for still photo bake.
     */
    fun hasActive3dLutForPhotoCapture(): Boolean =
        (activeLutAtlasSlot > 0 && activeLutAtlasIntensity > 0.001f) || hasLut3d

    /**
     * Lock-free @Volatile Palette intensity uniform push (0.0 raw .. 1.0 full style) during 60fps slider drags.
     */
    fun updateStylePalette(palette: Float) {
        liveStylePalette = palette.coerceIn(0f, 1f)
        hasLivePaletteOverride = true
    }

    /**
     * Attaches a zero-stall [DoubleBufferedMaskStore] written by async MediaPipe [StageLightMaskAnalyzer]
     * and consumed non-blockingly on the 60fps GL thread via `tryLock()`.
     */
    fun setMaskStore(store: DoubleBufferedMaskStore?) {
        doubleBufferedMaskStore = store
    }

    /**
     * Lock-free @Volatile 3x4 color matrix push during 60fps Palette pill scrubbing.
     */
    fun updateColorMatrixUniforms(gradeSpec: ColorGradeSpec?) {
        if (gradeSpec == null) {
            liveApplyMatrix = false
            liveRowR = floatArrayOf(1f, 0f, 0f, 0f)
            liveRowG = floatArrayOf(0f, 1f, 0f, 0f)
            liveRowB = floatArrayOf(0f, 0f, 1f, 0f)
        } else {
            val m = ColorGradingEngine.computeColorMatrixArray(gradeSpec)
            liveRowR = floatArrayOf(m[0], m[1], m[2], m[4] / 255f)
            liveRowG = floatArrayOf(m[5], m[6], m[7], m[9] / 255f)
            liveRowB = floatArrayOf(m[10], m[11], m[12], m[14] / 255f)
            liveApplyMatrix = true
        }
        hasLiveMatrixOverride = true
    }

    /**
     * Lock-free @Volatile update from Camera2 hardware Face Detection (OpenGL UV coords: x 0..1, y 0..1 bottom-up).
     */
    fun updateHardwarePortraitFace(
        hasFace: Boolean,
        centerX: Float,
        centerY: Float,
        radiusX: Float,
        radiusY: Float
    ) {
        hwHasFace = hasFace
        if (hasFace) {
            hwFaceCenterX = centerX.coerceIn(0.08f, 0.92f)
            hwFaceCenterY = centerY.coerceIn(0.12f, 0.92f)
            hwFaceRadiusX = radiusX.coerceIn(0.09f, 0.34f)
            hwFaceRadiusY = radiusY.coerceIn(0.11f, 0.36f)
        }
    }

    /**
     * Lock-free @Volatile focus-plane update when user taps anywhere on the viewfinder (OpenGL UV bottom-up).
     * Immediately shifts Portrait depth plane and optical bokeh focus to the tapped point.
     */
    fun updateFocusPoint(xGl: Float, yGl: Float) {
        liveFocusX = xGl.coerceIn(0.06f, 0.94f)
        liveFocusY = yGl.coerceIn(0.08f, 0.92f)
        userFocusActive = true
    }

    /** Returns Portrait depth tracking back to automatic Camera2 Face / AI person tracking. */
    fun clearUserFocusOverride() {
        userFocusActive = false
    }

    /**
     * Lock-free @Volatile physical lens focus distance & aperture sync from Camera2 [TotalCaptureResult]
     * so Dual-Kawase optical CoC scales realistically with subject distance.
     */
    fun updateHardwareFocusDepth(focusDistanceDiopters: Float, physicalAperture: Float) {
        hwFocusDiopters = focusDistanceDiopters.coerceIn(0f, 20f)
        hwAperture = physicalAperture.coerceIn(0f, 16f)
    }

    /**
     * Returns true if the active EGL surface negotiates a true 10-bit HLG output pipeline.
     * Kept conservative (`false`) unless explicit 10-bit EGL config is active so 8-bit MediaCodec/Preview never fail with EGL_BAD_MATCH.
     */
    fun supports10BitHlgPipeline(): Boolean = hlg10PipelineSupported

    /** Returns true when EGL/GLES 3.0 negotiated 16-bit half-float (`GL_RGBA16F`) intermediate FBO render targets. */
    fun supportsHalfFloatGpu(): Boolean = halfFloatRenderTargetsSupported

    fun setHlg10InputActive(active: Boolean) {
        hlg10InputActive = active
    }

    /**
     * Lock-free @Volatile Edits-style live foreground pinch/drag transform during Green Screen gestures.
     */
    fun updateGreenScreenSubjectTransform(scale: Float, offsetX: Float, offsetY: Float) {
        liveSubjectScale = scale.coerceIn(GreenScreenTransformState.MIN_SCALE, GreenScreenTransformState.MAX_SCALE)
        liveSubjectOffsetX = offsetX.coerceIn(-GreenScreenTransformState.MAX_OFFSET, GreenScreenTransformState.MAX_OFFSET)
        liveSubjectOffsetY = offsetY.coerceIn(-GreenScreenTransformState.MAX_OFFSET, GreenScreenTransformState.MAX_OFFSET)
        hasLiveSubjectTransformOverride = true
    }

    fun setGreenScreenVideoAspect(aspect: Float) {
        bgVideoAspect = aspect.coerceIn(0.25f, 4.0f)
    }

    fun setGreenScreenLightWrap(wrap: Float) {
        greenScreenLightWrap = wrap.coerceIn(0f, 0.35f)
    }

    /** Selects a built-in or user-imported `.cube` LUT slot from [cubeLutAtlas] (0 = Original/off). */
    fun setActiveLutAtlasSlot(slot: Int, intensity: Float = 1f) {
        activeLutAtlasSlot = slot.coerceIn(0, cubeLutAtlas.maxSlots - 1)
        activeLutAtlasIntensity = intensity.coerceIn(0f, 1f)
    }

    /** Uploads a parsed 33³ `.cube` LUT slice into [cubeLutAtlas] slot [slot] on the GL thread. */
    fun uploadLutAtlasSlot(slot: Int, rgbaSlice: ByteBuffer) {
        ensureThreadStarted()
        executor.execute {
            if (released.get() || !ensureEglInitialized()) return@execute
            makeCurrent(pbufferSurface)
            if (cubeLutAtlas.textureId == 0) {
                cubeLutAtlas.initGlTexture()
            }
            runCatching { cubeLutAtlas.uploadSlot(slot, rgbaSlice) }
        }
    }

    /** Attaches the single-TextureView Surface for Nothing-style Pass 2 live multi-tile filter strip. */
    fun attachFilterStripSurface(surface: Surface, width: Int, height: Int) {
        ensureThreadStarted()
        executor.execute {
            if (released.get() || !ensureEglInitialized()) return@execute
            destroyStripSurfaceOnGlThread()
            val cfg = eglConfig
            val display = eglDisplay
            if (cfg == null || display == null || display == EGL14.EGL_NO_DISPLAY || !surface.isValid) return@execute
            if (cubeLutAtlas.textureId == 0) {
                makeCurrent(pbufferSurface)
                cubeLutAtlas.initGlTexture()
            }
            val eglSurf = EGL14.eglCreateWindowSurface(
                display,
                cfg,
                surface,
                intArrayOf(EGL14.EGL_NONE),
                0
            )
            if (eglSurf != null && eglSurf != EGL14.EGL_NO_SURFACE) {
                stripEglSurface = eglSurf
                stripWidth = width.coerceAtLeast(1)
                stripHeight = height.coerceAtLeast(1)
            }
        }
    }

    fun detachFilterStripSurface() {
        stripLayoutState.isVisible = false
        val h = glHandler ?: return
        h.post { destroyStripSurfaceOnGlThread() }
    }

    private fun destroyStripSurfaceOnGlThread() {
        val surf = stripEglSurface
        stripEglSurface = null
        stripWidth = 0
        stripHeight = 0
        val display = eglDisplay
        if (surf != null && surf != EGL14.EGL_NO_SURFACE && display != null && display != EGL14.EGL_NO_DISPLAY) {
            makeCurrent(pbufferSurface)
            EGL14.eglDestroySurface(display, surf)
        }
    }

    /**
     * Uploads a flattened `(N*N) x N` 2D-strip 3D `.cube` LUT texture once on the GL thread,
     * or clears the active custom LUT when [spec] is null.
     */
    fun setCustomCubeLut(spec: com.kimo.core.color.CubeLutSpec?) {
        if (spec == null) {
            hasLut3d = false
            return
        }
        val n = spec.size.coerceIn(2, 64)
        val rgbaBytes = com.kimo.core.color.CubeLut2DStrip.flattenTo2DStripRgbaBytes(spec)
        ensureThreadStarted()
        executor.execute {
            if (released.get() || !ensureEglInitialized()) return@execute
            makeCurrent(pbufferSurface)
            if (lut3dTexId == 0) {
                val tex = IntArray(1)
                GLES20.glGenTextures(1, tex, 0)
                lut3dTexId = tex[0]
            }
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, lut3dTexId)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
            val buf = ByteBuffer.allocateDirect(rgbaBytes.size).apply {
                put(rgbaBytes)
                flip()
            }
            GLES20.glTexImage2D(
                GLES20.GL_TEXTURE_2D,
                0,
                GLES20.GL_RGBA,
                n * n,
                n,
                0,
                GLES20.GL_RGBA,
                GLES20.GL_UNSIGNED_BYTE,
                buf
            )
            lut3dSize = n.toFloat()
            hasLut3d = true
        }
    }

    fun updateMotionTransform(
        horizonLockEnabled: Boolean,
        rollDegrees: Float,
        shakeOffsetX: Float,
        shakeOffsetY: Float,
        rollingShutterSkew: Float = 0f
    ) {
        horizonLockDirectEnabled = horizonLockEnabled
        currentMotion = if (horizonLockEnabled) {
            LiveCameraMotionTransform(
                horizonLockEnabled = true,
                rollDegrees = rollDegrees,
                shakeOffsetX = shakeOffsetX,
                shakeOffsetY = shakeOffsetY,
                rollingShutterSkew = rollingShutterSkew
            )
        } else {
            LiveCameraMotionTransform.IDENTITY
        }
    }

    /**
     * Attaches the 200Hz timestamp-synced [HorizonGyroBuffer] queried directly on the GL thread
     * against each incoming `SurfaceTexture.timestamp` for wobble-free Preview + VideoCapture leveling.
     */
    fun setHorizonGyroBuffer(buffer: HorizonGyroBuffer?) {
        horizonGyroBuffer = buffer
    }

    fun setHorizonLockEnabled(enabled: Boolean) {
        horizonLockDirectEnabled = enabled
    }

    fun setLensFacingFront(isFront: Boolean) {
        isFrontLensFacing = isFront
    }

    fun setConstantCropFor360(enabled: Boolean) {
        constantCropFor360 = enabled
    }

    /**
     * Queues a lightweight 8-bit foreground confidence mask from MediaPipe SelfieSegmenter
     * for lock-free GL_LUMINANCE texture upload on the next GPU frame (~0.08ms).
     */
    fun uploadAiPersonMask(maskBytes: ByteArray, width: Int, height: Int) {
        if (width <= 0 || height <= 0 || maskBytes.size < width * height) return
        synchronized(aiMaskLock) {
            pendingAiMaskBytes = maskBytes
            pendingAiMaskW = width
            pendingAiMaskH = height
        }
        hasAiMask = true
    }

    fun clearAiPersonMask() {
        synchronized(aiMaskLock) {
            pendingAiMaskBytes = null
            pendingAiMaskW = 0
            pendingAiMaskH = 0
        }
        hasAiMask = false
    }

    fun setLiveTileSampling(
        enabled: Boolean,
        highResMode: Boolean = false,
        onTileReady: ((ImageBitmap) -> Unit)?
    ) {
        tileSamplingEnabled = enabled
        tileHighResMode = enabled && highResMode
        tileCallback = if (enabled) onTileReady else null
        tileSnapshotCaptured = false
        lastTileCaptureMs = 0L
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
        if (active && !recordingActive) {
            videoCaptureFramesBakedCount = 0
            videoCaptureHorizonBakedCount = 0
        }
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
        bgPhotoAspect = (copy.width.toFloat() / copy.height.coerceAtLeast(1).toFloat()).coerceIn(0.25f, 4.0f)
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

    fun createCameraEffect(
        targets: Int = CameraEffect.PREVIEW or CameraEffect.VIDEO_CAPTURE,
        onError: (Throwable) -> Unit
    ): CameraEffect {
        effectErrorCallback = onError
        ensureThreadStarted()
        return LivePreviewGlCameraEffect(
            targets = targets,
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
        temporalInitialized = false
        hasBgPlate = false
        pendingCaptureBgPlate = false

        request.setTransformationInfoListener(executor) { info ->
            inputRotationDegrees = info.rotationDegrees
            inputIsMirroring = info.isMirroring
        }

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
            if (!released.get() && outputTargets.isEmpty()) {
                effectErrorCallback?.invoke(IllegalStateException("Live preview EGL output initialization unavailable"))
            }
            return
        }
        // Close duplicate registration for the exact same SurfaceOutput, while keeping sibling
        // outputs (e.g. Preview + VideoCapture MediaCodec encoder) active simultaneously!
        if (outputTargets.containsKey(surfaceOutput)) {
            closeOutputSurface(surfaceOutput)
        }

        val outW = surfaceOutput.size.width.coerceAtLeast(1)
        val outH = surfaceOutput.size.height.coerceAtLeast(1)
        val outSurface = surfaceOutput.getSurface(executor) { event ->
            if (event.eventCode == SurfaceOutput.Event.EVENT_REQUEST_CLOSE) {
                closeOutputSurface(surfaceOutput)
            }
        }

        val cfg = eglConfig
        val display = eglDisplay
        if (cfg == null || display == null || display == EGL14.EGL_NO_DISPLAY || !outSurface.isValid) {
            runCatching { surfaceOutput.close() }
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
            Log.d(TAG, "eglCreateWindowSurface deferred (0x${Integer.toHexString(errCode)})")
            runCatching { surfaceOutput.close() }
            if (outputTargets.isEmpty()) {
                effectErrorCallback?.invoke(IllegalStateException("eglCreateWindowSurface failed: 0x${Integer.toHexString(errCode)}"))
            }
            return
        }
        outputTargets[surfaceOutput] = OutputTarget(
            surfaceOutput = surfaceOutput,
            eglSurface = eglSurface,
            width = outW,
            height = outH
        )
    }

    private fun renderLatestFrame() {
        val st = inputSurfaceTexture ?: return
        val display = eglDisplay
        val ctx = eglContext
        if (display == null || display == EGL14.EGL_NO_DISPLAY || ctx == null || ctx == EGL14.EGL_NO_CONTEXT) return

        if (outputTargets.isEmpty()) {
            // Drain camera queue even while output surfaces are transitioning so CameraX never stalls
            makeCurrent(pbufferSurface)
            runCatching { st.updateTexImage() }
            return
        }

        if (!makeCurrent(pbufferSurface)) {
            val firstSurf = outputTargets.values.firstOrNull()?.eglSurface ?: return
            if (!makeCurrent(firstSurf)) return
        }
        try {
            st.updateTexImage()
        } catch (t: Throwable) {
            Log.d(TAG, "updateTexImage skipped during surface transition: ${t.message}")
            return
        }
        val frameTimestampNs = st.timestamp
        st.getTransformMatrix(stMatrix)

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
        val baseMotion = currentMotion
        val lockRequested = horizonLockDirectEnabled || baseMotion.horizonLockEnabled
        horizonLockBlend = stepHorizonLockBlend(horizonLockBlend, lockRequested)

        val resolvedMotion = if (horizonLockBlend > 0.002f) {
            val gyroBuf = horizonGyroBuffer
            val rawRollDeg = if (gyroBuf != null && gyroBuf.hasSamples()) {
                val sampledRad = gyroBuf.sampleRollAt(frameTimestampNs)
                val deg = Math.toDegrees(sampledRad.toDouble()).toFloat()
                if (isFrontLensFacing) -deg else deg
            } else {
                baseMotion.rollDegrees
            }
            LiveCameraMotionTransform(
                horizonLockEnabled = true,
                rollDegrees = rawRollDeg * horizonLockBlend,
                shakeOffsetX = baseMotion.shakeOffsetX * horizonLockBlend,
                shakeOffsetY = baseMotion.shakeOffsetY * horizonLockBlend,
                rollingShutterSkew = baseMotion.rollingShutterSkew * horizonLockBlend
            )
        } else {
            LiveCameraMotionTransform.IDENTITY
        }

        targetsScratch.clear()
        targetsMaskScratch.clear()
        for (entry in outputTargets.values) {
            targetsScratch.add(entry)
            targetsMaskScratch.add(entry.surfaceOutput.targets)
        }
        if (targetsScratch.isEmpty()) return
        val previewTargetIdx = selectPreferredPreviewTargetIndex(targetsMaskScratch)
        val primaryTarget = targetsScratch.getOrNull(previewTargetIdx) ?: targetsScratch[0]
        val hasPreviewSurface = (primaryTarget.surfaceOutput.targets and CameraEffect.PREVIEW) != 0
        primaryTarget.surfaceOutput.updateTransformMatrix(texMatrix, stMatrix)
        computeBufferToUprightPortraitMatrix(
            surfaceTexMatrix = texMatrix,
            bufferWidth = primaryTarget.width,
            bufferHeight = primaryTarget.height,
            inputRotationDegrees = inputRotationDegrees,
            isFrontCamera = isFrontLensFacing,
            outMatrix = uprightTexMatrix,
            scratchRotMat = rotScratchMat
        )

        // Optional one-tap empty-room background plate capture (pure GPU FBO blit, 0ms CPU stall)
        if (pendingCaptureBgPlate && hasPreviewSurface) {
            pendingCaptureBgPlate = false
            captureBackgroundPlateOnGlThread(uprightTexMatrix)
        }

        val effBlurRadius = if (hasLiveStudioBlurOverride && params.studioModeActive) {
            liveStudioBlur
        } else {
            params.blurRadius
        }
        val effRadialDepthBlur = params.radialDepthBlur || (params.studioModeActive && effBlurRadius > 0.01f)
        val effNeedsMatte = params.needsSubjectMatte || (params.studioModeActive && effBlurRadius > 0.01f)

        // Quarter-res temporal EMA matte pass runs ONCE per camera frame in 0° upright space across Preview + VideoCapture
        if (effNeedsMatte) {
            uploadDoubleBufferedMaskOnGlThread()
            uploadPendingAiMaskOnGlThread()
            renderSmartCutoutMatte(params, uprightTexMatrix)
        } else if (maskInitialized) {
            maskInitialized = false
        }

        // Multi-pass Dual-Kawase optical bokeh pyramid runs once per frame in upright portrait space whenever blur is active
        bokehPyramidReady = if (effBlurRadius > 0.01f) {
            renderDualKawaseBokehPyramid(
                effBlurRadius = effBlurRadius,
                matteReady = effNeedsMatte && maskTexIds[maskPingPong] != 0,
                params = params,
                uprightMatrix = uprightTexMatrix
            )
        } else {
            false
        }

        smoothedNightBoost += (params.nightBoostLevel - smoothedNightBoost) * 0.18f
        if (kotlin.math.abs(params.nightBoostLevel - smoothedNightBoost) < 0.005f) {
            smoothedNightBoost = params.nightBoostLevel
        }

        // Live GPU motion-adaptive temporal buffer runs when Night Boost OR Light Trails is active
        temporalDenoiseReady = if (smoothedNightBoost > 0.01f || params.lightTrailsIntensity > 0.01f) {
            renderTemporalDenoisePass(uprightTexMatrix)
        } else {
            temporalInitialized = false
            false
        }

        val effStyleTone = if (hasLiveStyleOverride) liveStyleTone else params.styleTone
        val effStyleColor = if (hasLiveStyleOverride) liveStyleColor else params.styleColor
        val effStyleSkinProtect = if (hasLiveStyleOverride) liveStyleSkinProtect else params.styleSkinProtect
        val effStylePalette = if (hasLivePaletteOverride) liveStylePalette else params.stylePalette
        val effApplyMatrix = if (hasLiveMatrixOverride) liveApplyMatrix else params.applyColorMatrix
        val hasActiveAtlasLut = activeLutAtlasSlot > 0 && activeLutAtlasIntensity > 0.001f
        if (hasActiveAtlasLut && cubeLutAtlas.textureId == 0) {
            cubeLutAtlas.initGlTexture()
        }
        val effIsIdentity = params.isIdentity &&
            smoothedNightBoost <= 0.01f &&
            !effApplyMatrix &&
            abs(effStyleTone) <= 0.01f &&
            abs(effStyleColor) <= 0.01f &&
            (effStylePalette >= 0.99f || abs(effStylePalette - 0.85f) <= 0.015f) &&
            effBlurRadius <= 0.01f &&
            !hasLut3d &&
            !hasActiveAtlasLut &&
            !hasLiveSubjectTransformOverride &&
            !hasLiveManualWbOverride
        val usePassthrough = effIsIdentity &&
            !horizonLockDirectEnabled &&
            !resolvedMotion.horizonLockEnabled &&
            !resolvedMotion.hasTransform &&
            !constantCropFor360

        // Fan out zero-copy GPU pass to EVERY bound SurfaceOutput (Preview + MediaCodec VideoCapture!)
        for (i in 0 until targetsScratch.size) {
            val target = targetsScratch[i]
            if (!makeCurrent(target.eglSurface)) continue
            target.surfaceOutput.updateTransformMatrix(target.texMatrix, stMatrix)
            val targetRotDeg = resolveBufferToUprightRotationDegrees(
                bufferWidth = target.width,
                bufferHeight = target.height,
                inputRotationDegrees = inputRotationDegrees,
                isFrontCamera = isFrontLensFacing
            )
            val isPreviewTarget = (target.surfaceOutput.targets and CameraEffect.PREVIEW) != 0
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
            GLES20.glViewport(0, 0, target.width, target.height)

            if (usePassthrough) {
                drawPassthrough(target.texMatrix)
            } else {
                drawUnified(
                    params = params,
                    motion = resolvedMotion,
                    matrix = target.texMatrix,
                    targetWidth = target.width,
                    targetHeight = target.height,
                    targetRotDeg = targetRotDeg,
                    effStyleTone = effStyleTone,
                    effStyleColor = effStyleColor,
                    effStyleSkinProtect = effStyleSkinProtect,
                    effStylePalette = effStylePalette,
                    effBlurRadius = effBlurRadius,
                    effRadialDepthBlur = effRadialDepthBlur,
                    effNeedsMatte = effNeedsMatte,
                    isPreviewTarget = isPreviewTarget
                )
            }

            runCatching {
                EGLExt.eglPresentationTimeANDROID(display, target.eglSurface, frameTimestampNs)
            }
            val swapped = EGL14.eglSwapBuffers(display, target.eglSurface)
            val isVideoTarget = (target.surfaceOutput.targets and CameraEffect.VIDEO_CAPTURE) != 0
            if (swapped && recordingActive && isVideoTarget) {
                videoCaptureFramesBakedCount++
                if (!usePassthrough && resolvedMotion.horizonLockEnabled && horizonLockBlend > 0.05f) {
                    videoCaptureHorizonBakedCount++
                }
            }
        }

        val pRotDeg = resolveBufferToUprightRotationDegrees(
            bufferWidth = primaryTarget.width,
            bufferHeight = primaryTarget.height,
            inputRotationDegrees = inputRotationDegrees,
            isFrontCamera = isFrontLensFacing
        )
        val pUprightW = if (pRotDeg % 180 != 0) primaryTarget.height else primaryTarget.width
        val pUprightH = if (pRotDeg % 180 != 0) primaryTarget.width else primaryTarget.height
        val previewUprightAspect = pUprightW.coerceAtLeast(1).toFloat() / pUprightH.coerceAtLeast(1).toFloat()
        val tileAspect = TILE_WIDTH.toFloat() / TILE_HEIGHT.toFloat()

        // Pass 2: Nothing-style shared-context single-TextureView live multi-tile LUT strip (<0.6ms when open, 0ms when closed)
        val stripSurf = stripEglSurface
        if (hasPreviewSurface && stripLayoutState.isVisible && stripSurf != null && stripSurf != EGL14.EGL_NO_SURFACE && stripProgram != 0) {
            if (cubeLutAtlas.textureId == 0) {
                makeCurrent(pbufferSurface)
                cubeLutAtlas.initGlTexture()
            }
            if (makeCurrent(stripSurf)) {
                computeAspectFillTextureMatrix(
                    uprightMatrix = uprightTexMatrix,
                    srcAspect = previewUprightAspect,
                    dstAspect = tileAspect,
                    outMatrix = tileAspectFillMat,
                    scratchCropMat = tileCropScratchMat
                )
                if (shouldMirrorLiveTile(isFrontLensFacing, uprightTexMatrix)) {
                    Matrix.setIdentityM(tileCropScratchMat, 0)
                    Matrix.translateM(tileCropScratchMat, 0, 0.5f, 0.5f, 0f)
                    Matrix.scaleM(tileCropScratchMat, 0, -1f, 1f, 1f)
                    Matrix.translateM(tileCropScratchMat, 0, -0.5f, -0.5f, 0f)
                    Matrix.multiplyMM(tileAspectFillMat, 0, tileAspectFillMat.copyOf(), 0, tileCropScratchMat, 0)
                }
                GLES20.glUseProgram(stripProgram)
                GLES20.glUniformMatrix4fv(stripTexMatLoc, 1, false, tileAspectFillMat, 0)
                GLES20.glUniform1i(stripSamplerLoc, 0)
                GLES20.glUniform1i(stripLutAtlasLoc, 4)
                GLES20.glUniform1f(stripLutSizeLoc, cubeLutAtlas.lutSize.toFloat())
                GLES20.glUniform1f(stripMaxSlotsLoc, cubeLutAtlas.maxSlots.toFloat())
                GLES20.glEnableVertexAttribArray(stripPosLoc)
                GLES20.glVertexAttribPointer(stripPosLoc, 2, GLES20.GL_FLOAT, false, 0, quadPosBuf)
                GLES20.glEnableVertexAttribArray(stripUvLoc)
                GLES20.glVertexAttribPointer(stripUvLoc, 2, GLES20.GL_FLOAT, false, 0, quadUvBuf)
                renderLiveFilterStripPass(
                    eglDisplay = display,
                    stripSurface = stripSurf,
                    stripWidth = stripWidth,
                    stripHeight = stripHeight,
                    externalTexId = cameraTexId,
                    lutAtlasTexId = cubeLutAtlas.textureId,
                    layout = stripLayoutState,
                    bindTileUniforms = { slot ->
                        GLES20.glUniform1f(stripLutIndexLoc, slot.toFloat())
                        GLES20.glUniform1f(stripLutIntensityLoc, 1f)
                    },
                    drawFullQuad = {
                        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, STRIP_VERTEX_COUNT)
                    }
                )
                GLES20.glDisableVertexAttribArray(stripPosLoc)
                GLES20.glDisableVertexAttribArray(stripUvLoc)
            }
        }

        // Throttled live tile readback:
        // - Filter/Effect cards: 144x180 @ ~11fps (paused during recording)
        // - Dual/Multi-Panel live split: crisp 540x720 HD @ ~20fps (stays live during recording!)
        val nowMs = SystemClock.uptimeMillis()
        val allowTileSample = hasPreviewSurface && tileSamplingEnabled && tileCallback != null &&
            (!recordingActive || tileHighResMode)
        if (allowTileSample) {
            val minIntervalMs = if (tileHighResMode) 50L else 90L
            if (!tileSnapshotCaptured || (nowMs - lastTileCaptureMs) >= minIntervalMs) {
                tileSnapshotCaptured = true
                lastTileCaptureMs = nowMs
                if (makeCurrent(pbufferSurface)) {
                    captureTinyTileOnGlThread(uprightTexMatrix, previewUprightAspect)
                }
            }
        }

        // Throttled 8Hz 32-bin real-time exposure histogram readback (64x64 zero-alloc GL readback)
        if (hasPreviewSurface && histogramEnabled && histogramCallback != null && (nowMs - lastHistogramMs) >= 120L) {
            lastHistogramMs = nowMs
            if (makeCurrent(pbufferSurface)) {
                captureHistogramOnGlThread(
                    params = params,
                    motion = resolvedMotion,
                    uprightMatrix = uprightTexMatrix,
                    effStyleTone = effStyleTone,
                    effStyleColor = effStyleColor,
                    effStyleSkinProtect = effStyleSkinProtect,
                    effStylePalette = effStylePalette,
                    effBlurRadius = effBlurRadius,
                    effRadialDepthBlur = effRadialDepthBlur,
                    effNeedsMatte = effNeedsMatte
                )
            }
        }
    }

    private fun uploadDoubleBufferedMaskOnGlThread() {
        val store = doubleBufferedMaskStore ?: return
        store.tryConsumeForGl { buffer, w, h, needsRealloc ->
            if (aiMaskTexId == 0) {
                val tex = IntArray(1)
                GLES20.glGenTextures(1, tex, 0)
                aiMaskTexId = tex[0]
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, aiMaskTexId)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
            } else {
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, aiMaskTexId)
            }
            // Critical: GL_UNPACK_ALIGNMENT = 1 prevents scanline skew when mask width is not a multiple of 4
            GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 1)
            if (!needsRealloc && aiMaskUploadedWidth == w && aiMaskUploadedHeight == h) {
                GLES20.glTexSubImage2D(
                    GLES20.GL_TEXTURE_2D, 0, 0, 0, w, h,
                    GLES20.GL_LUMINANCE_ALPHA, GLES20.GL_UNSIGNED_BYTE, buffer
                )
            } else {
                GLES20.glTexImage2D(
                    GLES20.GL_TEXTURE_2D, 0, GLES20.GL_LUMINANCE_ALPHA, w, h, 0,
                    GLES20.GL_LUMINANCE_ALPHA, GLES20.GL_UNSIGNED_BYTE, buffer
                )
                aiMaskUploadedWidth = w
                aiMaskUploadedHeight = h
            }
            GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 4)
            hasAiMask = true
        }
    }

    private fun uploadPendingAiMaskOnGlThread() {
        val bytes: ByteArray
        val w: Int
        val h: Int
        synchronized(aiMaskLock) {
            val pending = pendingAiMaskBytes ?: return
            bytes = pending
            w = pendingAiMaskW
            h = pendingAiMaskH
            pendingAiMaskBytes = null
        }
        val pixels = w * h
        if (pixels <= 0 || bytes.size < pixels) return
        val twoChannel = bytes.size >= pixels * 2
        val needed = pixels * 2
        val buf = aiMaskDirectBuf?.takeIf { it.capacity() >= needed } ?: ByteBuffer.allocateDirect(needed).also {
            aiMaskDirectBuf = it
        }
        buf.clear()
        if (twoChannel) {
            buf.put(bytes, 0, needed)
        } else {
            for (i in 0 until pixels) {
                val c = bytes[i].toInt() and 0xFF
                buf.put(c.toByte())
                buf.put((255 - c).toByte())
            }
        }
        buf.flip()

        if (aiMaskTexId == 0) {
            val tex = IntArray(1)
            GLES20.glGenTextures(1, tex, 0)
            aiMaskTexId = tex[0]
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, aiMaskTexId)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        } else {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, aiMaskTexId)
        }
        GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 1)
        if (aiMaskUploadedWidth == w && aiMaskUploadedHeight == h) {
            GLES20.glTexSubImage2D(
                GLES20.GL_TEXTURE_2D, 0, 0, 0, w, h,
                GLES20.GL_LUMINANCE_ALPHA, GLES20.GL_UNSIGNED_BYTE, buf
            )
        } else {
            GLES20.glTexImage2D(
                GLES20.GL_TEXTURE_2D, 0, GLES20.GL_LUMINANCE_ALPHA, w, h, 0,
                GLES20.GL_LUMINANCE_ALPHA, GLES20.GL_UNSIGNED_BYTE, buf
            )
            aiMaskUploadedWidth = w
            aiMaskUploadedHeight = h
        }
        GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 4)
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

        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, STRIP_VERTEX_COUNT)

        GLES20.glDisableVertexAttribArray(ptPosLoc)
        GLES20.glDisableVertexAttribArray(ptUvLoc)
    }

    private fun drawUnified(
        params: LiveCameraRenderParams,
        motion: LiveCameraMotionTransform,
        matrix: FloatArray,
        targetWidth: Int,
        targetHeight: Int,
        targetRotDeg: Int = 0,
        effStyleTone: Float = params.styleTone,
        effStyleColor: Float = params.styleColor,
        effStyleSkinProtect: Float = params.styleSkinProtect,
        effStylePalette: Float = params.stylePalette,
        effBlurRadius: Float = params.blurRadius,
        effRadialDepthBlur: Boolean = params.radialDepthBlur,
        effNeedsMatte: Boolean = params.needsSubjectMatte,
        isPreviewTarget: Boolean = true
    ) {
        frameCounter = (frameCounter + 1) and 0x7FFF

        GLES20.glUseProgram(unifiedProgram)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, cameraTexId)
        GLES20.glUniform1i(uniSamplerLoc, 0)

        // CRITICAL OpenGL ES 2.0 spec fix: ALWAYS bind every sampler uniform to its own distinct
        // texture unit so sampler2D and samplerExternalOES NEVER collide on unit 0 (GL_INVALID_OPERATION 0x502).
        GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
        val photoTexToBind = if (params.chromaEnabled && hasBgPhoto && bgPhotoTexId != 0) bgPhotoTexId else dummy2dTexId
        if (photoTexToBind != 0) GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, photoTexToBind)
        GLES20.glUniform1i(uniBgPhotoLoc, 1)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE2)
        val vidTexToBind = if (params.chromaEnabled && hasBgVideo && bgVideoTexId != 0) bgVideoTexId else cameraTexId
        if (vidTexToBind != 0) GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, vidTexToBind)
        GLES20.glUniform1i(uniBgVideoLoc, 2)

        val matteReady = effNeedsMatte && maskTexIds[maskPingPong] != 0
        GLES20.glActiveTexture(GLES20.GL_TEXTURE3)
        val matteTexToBind = if (matteReady) maskTexIds[maskPingPong] else dummy2dTexId
        if (matteTexToBind != 0) GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, matteTexToBind)
        GLES20.glUniform1i(uniMatteSamplerLoc, 3)

        val useAtlasLut = activeLutAtlasSlot > 0 && cubeLutAtlas.textureId != 0 && activeLutAtlasIntensity > 0.001f
        val useSingleLut = !useAtlasLut && hasLut3d && lut3dTexId != 0
        val lutReady = useAtlasLut || useSingleLut
        GLES20.glActiveTexture(GLES20.GL_TEXTURE4)
        val lutTexToBind = when {
            useAtlasLut -> cubeLutAtlas.textureId
            useSingleLut -> lut3dTexId
            else -> dummy2dTexId
        }
        if (lutTexToBind != 0) GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, lutTexToBind)
        GLES20.glUniform1i(uniLut3dSamplerLoc, 4)

        val bokehReady = effBlurRadius > 0.01f && bokehPyramidReady && bokehTexIds[0] != 0
        GLES20.glActiveTexture(GLES20.GL_TEXTURE5)
        val bokehTexToBind = if (bokehReady) bokehTexIds[0] else dummy2dTexId
        if (bokehTexToBind != 0) GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, bokehTexToBind)
        GLES20.glUniform1i(uniBokehSamplerLoc, 5)

        val tempReady = params.nightBoostLevel > 0.01f && temporalDenoiseReady && temporalTexIds[temporalPingPong] != 0
        GLES20.glActiveTexture(GLES20.GL_TEXTURE6)
        val tempTexToBind = if (tempReady) temporalTexIds[temporalPingPong] else dummy2dTexId
        if (tempTexToBind != 0) GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tempTexToBind)
        GLES20.glUniform1i(uniTemporalSamplerLoc, 6)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glUniform1f(uniHasBokehPyramidLoc, if (bokehReady) 1f else 0f)
        GLES20.glUniform1f(uniHasTemporalDenoiseLoc, if (tempReady) 1f else 0f)
        GLES20.glUniform1f(uniProLogLoc, if (params.proLogEnabled) 1f else 0f)
        GLES20.glUniform1f(uniInputIsHlgLoc, if (hlg10InputActive) 1f else 0f)
        GLES20.glUniform1f(uniHwFocusDioptersLoc, hwFocusDiopters)
        GLES20.glUniform1f(uniHwApertureLoc, hwAperture)
        GLES20.glUniform1f(uniHasLut3dLoc, if (lutReady) 1f else 0f)
        GLES20.glUniform1f(uniLut3dSizeLoc, if (useAtlasLut) cubeLutAtlas.lutSize.toFloat() else lut3dSize)
        GLES20.glUniform1f(uniLutAtlasIndexLoc, if (useAtlasLut) activeLutAtlasSlot.toFloat() else 0f)
        GLES20.glUniform1f(uniLutAtlasMaxSlotsLoc, if (useAtlasLut) cubeLutAtlas.maxSlots.toFloat() else 1f)
        GLES20.glUniform1f(uniLutAtlasIntensityLoc, if (useAtlasLut) activeLutAtlasIntensity else 1f)

        computeTargetBufferToScreenMatrix(targetRotDeg, bufToScreenScratch)
        if (targetRotDeg == 0) {
            System.arraycopy(matrix, 0, screenToCamScratch, 0, 16)
        } else {
            Matrix.setIdentityM(rotScratchMat, 0)
            Matrix.translateM(rotScratchMat, 0, 0.5f, 0.5f, 0f)
            Matrix.rotateM(rotScratchMat, 0, targetRotDeg.toFloat(), 0f, 0f, 1f)
            Matrix.translateM(rotScratchMat, 0, -0.5f, -0.5f, 0f)
            Matrix.multiplyMM(screenToCamScratch, 0, matrix, 0, rotScratchMat, 0)
        }
        GLES20.glUniformMatrix4fv(uniTexMatLoc, 1, false, matrix, 0)
        GLES20.glUniformMatrix4fv(uniBufToScreenMatLoc, 1, false, bufToScreenScratch, 0)
        GLES20.glUniformMatrix4fv(uniScreenToCamMatLoc, 1, false, screenToCamScratch, 0)
        GLES20.glUniformMatrix4fv(uniBgVidMatLoc, 1, false, bgVideoMatrix, 0)

        val uprightW = if (targetRotDeg % 180 != 0) targetHeight else targetWidth
        val uprightH = if (targetRotDeg % 180 != 0) targetWidth else targetHeight
        val aspect = uprightW.coerceAtLeast(1).toFloat() / uprightH.coerceAtLeast(1).toFloat()
        val effSubjectScale = if (hasLiveSubjectTransformOverride) liveSubjectScale else params.subjectScale
        val effSubjectOffsetX = if (hasLiveSubjectTransformOverride) liveSubjectOffsetX else params.subjectOffsetX
        val effSubjectOffsetY = if (hasLiveSubjectTransformOverride) liveSubjectOffsetY else params.subjectOffsetY
        val hasSubjectMotion = abs(effSubjectScale - 1f) > 0.005f ||
            abs(effSubjectOffsetX) > 0.001f ||
            abs(effSubjectOffsetY) > 0.001f
        val hasMotion = motion.hasTransform || hasSubjectMotion || (motion.horizonLockEnabled && constantCropFor360)
        GLES20.glUniform1f(uniHasMotionLoc, if (hasMotion) 1f else 0f)
        if (hasMotion) {
            val rollDeg = if (motion.horizonLockEnabled) motion.rollDegrees else 0f
            val rad = -rollDeg * PI / 180.0
            val skewMargin = if (motion.horizonLockEnabled) 1f + abs(motion.rollingShutterSkew) * 1.15f else 1f
            val cropScale = if (motion.horizonLockEnabled) {
                val baseCrop = if (constantCropFor360) {
                    HorizonGyroBuffer.computeConstant360CropScale(aspect)
                } else {
                    HorizonGyroBuffer.computeInscribedCropScale(rad.toFloat(), aspect) * 1.04f
                }
                baseCrop * skewMargin * effSubjectScale
            } else {
                effSubjectScale
            }
            val offX = effSubjectOffsetX + if (motion.horizonLockEnabled) motion.shakeOffsetX else 0f
            // Screen Y is top-down while OpenGL quad Y is bottom-up
            val offY = -(effSubjectOffsetY + if (motion.horizonLockEnabled) motion.shakeOffsetY else 0f)
            GLES20.glUniform1f(uniRollCosLoc, cos(rad).toFloat())
            GLES20.glUniform1f(uniRollSinLoc, sin(rad).toFloat())
            GLES20.glUniform1f(uniTotalScaleLoc, cropScale)
            GLES20.glUniform1f(uniAspectLoc, aspect)
            GLES20.glUniform2f(uniCombinedOffsetLoc, offX, offY)
            GLES20.glUniform1f(uniRollingShutterSkewLoc, if (motion.horizonLockEnabled) motion.rollingShutterSkew else 0f)
        } else {
            GLES20.glUniform1f(uniRollCosLoc, 1f)
            GLES20.glUniform1f(uniRollSinLoc, 0f)
            GLES20.glUniform1f(uniTotalScaleLoc, 1f)
            GLES20.glUniform1f(uniAspectLoc, aspect)
            GLES20.glUniform2f(uniCombinedOffsetLoc, 0f, 0f)
            GLES20.glUniform1f(uniRollingShutterSkewLoc, 0f)
        }

        val effApplyMatrix = if (hasLiveMatrixOverride) liveApplyMatrix else params.applyColorMatrix
        val effRowR = if (hasLiveMatrixOverride) liveRowR else params.rowR
        val effRowG = if (hasLiveMatrixOverride) liveRowG else params.rowG
        val effRowB = if (hasLiveMatrixOverride) liveRowB else params.rowB
        GLES20.glUniform1f(uniApplyMatrixLoc, if (effApplyMatrix) 1f else 0f)
        GLES20.glUniform4fv(uniRowRLoc, 1, effRowR, 0)
        GLES20.glUniform4fv(uniRowGLoc, 1, effRowG, 0)
        GLES20.glUniform4fv(uniRowBLoc, 1, effRowB, 0)

        GLES20.glUniform1f(uniStyleToneLoc, effStyleTone)
        GLES20.glUniform1f(uniStyleColorLoc, effStyleColor)
        GLES20.glUniform1f(uniStyleSkinProtectLoc, effStyleSkinProtect)
        GLES20.glUniform1f(uniStylePaletteLoc, effStylePalette)
        GLES20.glUniform1f(uniAnamorphicFactorLoc, params.anamorphicFactor)
        val effWbR = if (hasLiveManualWbOverride) liveManualWbR else params.manualWbR
        val effWbG = if (hasLiveManualWbOverride) liveManualWbG else params.manualWbG
        val effWbB = if (hasLiveManualWbOverride) liveManualWbB else params.manualWbB
        GLES20.glUniform3f(uniManualWbGainsLoc, effWbR, effWbG, effWbB)
        GLES20.glUniform1f(uniIsPreviewTargetLoc, if (isPreviewTarget) 1f else 0f)
        GLES20.glUniform1f(uniFocusPeakingLoc, if (params.focusPeakingEnabled && isPreviewTarget) 1f else 0f)
        GLES20.glUniform1f(uniZebraThresholdLoc, if (isPreviewTarget) params.zebraThreshold else 0f)
        GLES20.glUniform1f(uniFalseColorLoc, if (params.falseColorEnabled && isPreviewTarget) 1f else 0f)
        GLES20.glUniform1f(uniShowDepthMapLoc, if (params.showDepthMapOverlay && isPreviewTarget) 1f else 0f)
        GLES20.glUniform1f(uniCineMistLoc, params.cineMistIntensity)
        val effectiveSplitPos = when {
            !isPreviewTarget -> 0f
            bypassLookForCompare -> 1.0f
            else -> params.splitScreenPosition
        }
        GLES20.glUniform1f(uniSplitPositionLoc, effectiveSplitPos)
        GLES20.glUniform1f(uniLightTrailsLoc, params.lightTrailsIntensity)

        GLES20.glUniform1f(uniSkinSmoothLoc, params.skinSmooth)
        GLES20.glUniform1f(uniBlurRadiusLoc, effBlurRadius)
        GLES20.glUniform1f(uniRadialDepthBlurLoc, if (effRadialDepthBlur) 1f else 0f)
        GLES20.glUniform1f(uniGlowLoc, params.glowIntensity)
        GLES20.glUniform1f(uniVignetteLoc, params.vignetteStrength)
        GLES20.glUniform1f(uniGrainLoc, params.grainIntensity)
        GLES20.glUniform1f(uniGrainSeedLoc, (frameCounter % 97) * 0.37f)

        GLES20.glUniform1f(uniStudioModeLoc, if (params.studioModeActive) 1f else 0f)
        GLES20.glUniform1f(uniStudioSpotlightLoc, if (params.studioSpotlightActive) 1f else 0f)
        GLES20.glUniform1f(uniStudioFalloffLoc, params.studioSpotlightFalloff)
        GLES20.glUniform1f(uniStudioHighKeyLoc, if (params.studioHighKey) 1f else 0f)
        GLES20.glUniform1f(uniStudioStageBlackLoc, if (params.studioStageBlack) 1f else 0f)
        GLES20.glUniform1f(uniStudioStageWhiteLoc, if (params.studioStageWhite) 1f else 0f)
        GLES20.glUniform1f(uniStudioCutoutBackdropLoc, if (params.studioCutoutBackdrop) 1f else 0f)
        GLES20.glUniform1f(uniStudioColorPopLoc, if (params.studioColorPop) 1f else 0f)
        GLES20.glUniform1f(uniStudioCinematicBokehLoc, if (params.studioCinematicBokeh) 1f else 0f)
        GLES20.glUniform1f(uniStudioRimGlowLoc, if (params.studioRimGlow) 1f else 0f)
        GLES20.glUniform1f(uniStudioRelightKindLoc, params.studioRelightKind)
        GLES20.glUniform3f(uniStudioCutoutColorLoc, params.studioCutoutR, params.studioCutoutG, params.studioCutoutB)
        GLES20.glUniform1f(uniHasMatteLoc, if (matteReady) 1f else 0f)
        val matteFlipX = isUprightMatrixMirrored(screenToCamScratch) != isUprightMatrixMirrored(uprightTexMatrix)
        GLES20.glUniform1f(uniMatteFlipXLoc, if (matteFlipX) 1f else 0f)
        val maskStore = doubleBufferedMaskStore
        val anchorX = when {
            userFocusActive -> liveFocusX
            hwHasFace -> hwFaceCenterX
            maskStore != null && maskStore.hasValidMask -> maskStore.spotCenterX
            else -> liveFocusX
        }
        val anchorY = when {
            userFocusActive -> liveFocusY
            hwHasFace -> hwFaceCenterY
            maskStore != null && maskStore.hasValidMask -> maskStore.spotCenterY
            else -> liveFocusY
        }
        GLES20.glUniform2f(uniPortraitAnchorLoc, anchorX, anchorY)
        GLES20.glUniform2f(uniFaceRadiiLoc, hwFaceRadiusX, hwFaceRadiusY)

        GLES20.glUniform1f(uniChromaEnabledLoc, if (params.chromaEnabled) 1f else 0f)
        val smartActive = params.chromaEnabled && params.smartCutoutMode && matteReady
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
        val effBgAspect = when {
            bgMode > 1.5f -> bgVideoAspect
            bgMode > 0.5f -> bgPhotoAspect
            else -> aspect
        }
        GLES20.glUniform1f(uniBgAspectLoc, effBgAspect)
        GLES20.glUniform1f(uniLightWrapLoc, greenScreenLightWrap)

        val effectiveNightBoost = if (isPreviewTarget) smoothedNightBoost else maxOf(smoothedNightBoost, params.nightBoostLevel)
        GLES20.glUniform1f(uniNightBoostLoc, effectiveNightBoost)

        GLES20.glEnableVertexAttribArray(uniPosLoc)
        GLES20.glVertexAttribPointer(uniPosLoc, 2, GLES20.GL_FLOAT, false, 0, quadPosBuf)
        GLES20.glEnableVertexAttribArray(uniUvLoc)
        GLES20.glVertexAttribPointer(uniUvLoc, 2, GLES20.GL_FLOAT, false, 0, quadUvBuf)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, STRIP_VERTEX_COUNT)

        GLES20.glDisableVertexAttribArray(uniPosLoc)
        GLES20.glDisableVertexAttribArray(uniUvLoc)
    }

    /**
     * Renders a still photo [source] through the exact live GPU grading pipeline (3x4 color matrix,
     * flattened 2D-strip 3D LUT, Apple Photographic Style Tone/Color with YCbCr skin protection,
     * depth bokeh, halation glow, Studio lighting, and vignette) inside an offscreen FBO on the
     * dedicated GL thread. Clamps dimensions to [maxEdge] for low-RAM safety.
     *
     * Returns null cleanly if EGL/GL is unavailable (e.g., JVM unit tests or released state).
     */
    fun renderBitmapWithCurrentLook(
        source: Bitmap,
        maxEdge: Int = 4096,
        paramsOverride: LiveCameraRenderParams? = null,
        subjectMaskBytes: ByteArray? = null,
        subjectMaskWidth: Int = 0,
        subjectMaskHeight: Int = 0
    ): Bitmap? {
        if (source.isRecycled || released.get()) return null
        val h = glHandler
        if (h == null && !released.get()) {
            ensureThreadStarted()
        }
        val activeHandler = glHandler ?: return null

        val safeMax = maxEdge.coerceIn(512, 4096)
        val scale = if (source.width > safeMax || source.height > safeMax) {
            safeMax.toFloat() / maxOf(source.width, source.height).toFloat()
        } else 1f
        val targetW = (source.width * scale).toInt().coerceAtLeast(1)
        val targetH = (source.height * scale).toInt().coerceAtLeast(1)

        val uploadSource = if (targetW != source.width || targetH != source.height) {
            Bitmap.createScaledBitmap(source, targetW, targetH, true)
        } else if (source.config != Bitmap.Config.ARGB_8888) {
            source.copy(Bitmap.Config.ARGB_8888, false)
        } else source
        if (uploadSource == null || uploadSource.isRecycled) return null

        val latch = CountDownLatch(1)
        var resultBitmap: Bitmap? = null
        val params = paramsOverride ?: currentParams
        val effTone = if (hasLiveStyleOverride && paramsOverride == null) liveStyleTone else params.styleTone
        val effColor = if (hasLiveStyleOverride && paramsOverride == null) liveStyleColor else params.styleColor
        val effSkin = if (hasLiveStyleOverride && paramsOverride == null) liveStyleSkinProtect else params.styleSkinProtect
        val hasMaskBytes = subjectMaskBytes != null &&
            subjectMaskWidth > 0 &&
            subjectMaskHeight > 0 &&
            subjectMaskBytes.size >= subjectMaskWidth * subjectMaskHeight

        activeHandler.post {
            var srcTex = 0
            var outFbo = 0
            var outTex = 0
            var maskTex = 0
            try {
                if (released.get() || !ensureEglInitialized()) return@post
                makeCurrent(pbufferSurface)
                if (photoProgram == 0) {
                    photoProgram = linkProgram(PHOTO_VERTEX_SHADER, PHOTO_2D_FRAGMENT_SHADER)
                }
                if (photoProgram == 0) return@post

                val textures = IntArray(if (hasMaskBytes) 3 else 2)
                GLES20.glGenTextures(textures.size, textures, 0)
                srcTex = textures[0]
                outTex = textures[1]
                if (hasMaskBytes) {
                    maskTex = textures[2]
                }

                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, srcTex)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
                GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, uploadSource, 0)

                if (hasMaskBytes && maskTex != 0) {
                    val safeMaskBytes = checkNotNull(subjectMaskBytes)
                    val pixelCount = subjectMaskWidth * subjectMaskHeight
                    val isTwoChannel = safeMaskBytes.size >= pixelCount * 2
                    val maskBuf = ByteBuffer.allocateDirect(pixelCount * 2).order(ByteOrder.nativeOrder()).apply {
                        if (isTwoChannel) {
                            put(safeMaskBytes, 0, pixelCount * 2)
                        } else {
                            for (i in 0 until pixelCount) {
                                val c = safeMaskBytes[i].toInt() and 0xFF
                                put(c.toByte())
                                put((255 - c).toByte())
                            }
                        }
                        flip()
                    }
                    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, maskTex)
                    GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
                    GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
                    GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
                    GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
                    GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 1)
                    GLES20.glTexImage2D(
                        GLES20.GL_TEXTURE_2D, 0, GLES20.GL_LUMINANCE_ALPHA,
                        subjectMaskWidth, subjectMaskHeight, 0,
                        GLES20.GL_LUMINANCE_ALPHA, GLES20.GL_UNSIGNED_BYTE, maskBuf
                    )
                    GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 4)
                }

                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, outTex)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
                GLES20.glTexImage2D(
                    GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA,
                    targetW, targetH, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null
                )

                val fbos = IntArray(1)
                GLES20.glGenFramebuffers(1, fbos, 0)
                outFbo = fbos[0]
                GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, outFbo)
                GLES20.glFramebufferTexture2D(
                    GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0,
                    GLES20.GL_TEXTURE_2D, outTex, 0
                )
                if (GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER) != GLES20.GL_FRAMEBUFFER_COMPLETE) {
                    return@post
                }

                GLES20.glViewport(0, 0, targetW, targetH)
                GLES20.glUseProgram(photoProgram)

                GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, srcTex)
                GLES20.glUniform1i(GLES20.glGetUniformLocation(photoProgram, "uTexSampler"), 0)

                val useAtlasLut = activeLutAtlasSlot > 0 && activeLutAtlasIntensity > 0.001f
                if (useAtlasLut && cubeLutAtlas.textureId == 0) {
                    cubeLutAtlas.initGlTexture()
                }
                val atlasReady = useAtlasLut && cubeLutAtlas.textureId != 0
                val singleReady = !atlasReady && hasLut3d && lut3dTexId != 0
                val lutReady = atlasReady || singleReady
                GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
                val photoLutTex = when {
                    atlasReady -> cubeLutAtlas.textureId
                    singleReady -> lut3dTexId
                    else -> dummy2dTexId
                }
                if (photoLutTex != 0) GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, photoLutTex)
                GLES20.glUniform1i(GLES20.glGetUniformLocation(photoProgram, "uLut3dSampler"), 1)

                GLES20.glActiveTexture(GLES20.GL_TEXTURE2)
                val photoAiTex = if (hasMaskBytes && maskTex != 0) maskTex else dummy2dTexId
                if (photoAiTex != 0) GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, photoAiTex)
                GLES20.glUniform1i(GLES20.glGetUniformLocation(photoProgram, "uAiMaskSampler"), 2)
                GLES20.glUniform1f(GLES20.glGetUniformLocation(photoProgram, "uHasAiMask"), if (hasMaskBytes && maskTex != 0) 1f else 0f)

                GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
                GLES20.glUniform1f(GLES20.glGetUniformLocation(photoProgram, "uHasLut3d"), if (lutReady) 1f else 0f)
                GLES20.glUniform1f(GLES20.glGetUniformLocation(photoProgram, "uLut3dSize"), if (atlasReady) cubeLutAtlas.lutSize.toFloat() else lut3dSize)
                GLES20.glUniform1f(GLES20.glGetUniformLocation(photoProgram, "uLutAtlasIndex"), if (atlasReady) activeLutAtlasSlot.toFloat() else 0f)
                GLES20.glUniform1f(GLES20.glGetUniformLocation(photoProgram, "uLutAtlasMaxSlots"), if (atlasReady) cubeLutAtlas.maxSlots.toFloat() else 1f)
                GLES20.glUniform1f(GLES20.glGetUniformLocation(photoProgram, "uLutAtlasIntensity"), if (atlasReady) activeLutAtlasIntensity else 1f)

                GLES20.glUniform1f(GLES20.glGetUniformLocation(photoProgram, "uApplyMatrix"), if (params.applyColorMatrix) 1f else 0f)
                GLES20.glUniform4fv(GLES20.glGetUniformLocation(photoProgram, "uRowR"), 1, params.rowR, 0)
                GLES20.glUniform4fv(GLES20.glGetUniformLocation(photoProgram, "uRowG"), 1, params.rowG, 0)
                GLES20.glUniform4fv(GLES20.glGetUniformLocation(photoProgram, "uRowB"), 1, params.rowB, 0)

                GLES20.glUniform1f(GLES20.glGetUniformLocation(photoProgram, "uStyleTone"), effTone)
                GLES20.glUniform1f(GLES20.glGetUniformLocation(photoProgram, "uStyleColor"), effColor)
                GLES20.glUniform1f(GLES20.glGetUniformLocation(photoProgram, "uStyleSkinProtect"), effSkin)
                GLES20.glUniform1f(GLES20.glGetUniformLocation(photoProgram, "uStylePalette"), params.stylePalette)
                GLES20.glUniform1f(GLES20.glGetUniformLocation(photoProgram, "uAnamorphicFactor"), params.anamorphicFactor)
                GLES20.glUniform3f(GLES20.glGetUniformLocation(photoProgram, "uManualWbGains"), params.manualWbR, params.manualWbG, params.manualWbB)
                GLES20.glUniform1f(GLES20.glGetUniformLocation(photoProgram, "uCineMist"), params.cineMistIntensity)

                GLES20.glUniform1f(GLES20.glGetUniformLocation(photoProgram, "uBlurRadius"), params.blurRadius)
                GLES20.glUniform1f(GLES20.glGetUniformLocation(photoProgram, "uRadialDepthBlur"), if (params.radialDepthBlur) 1f else 0f)
                GLES20.glUniform1f(GLES20.glGetUniformLocation(photoProgram, "uGlow"), params.glowIntensity)
                GLES20.glUniform1f(GLES20.glGetUniformLocation(photoProgram, "uVignette"), params.vignetteStrength)

                GLES20.glUniform1f(GLES20.glGetUniformLocation(photoProgram, "uStudioMode"), if (params.studioModeActive) 1f else 0f)
                GLES20.glUniform1f(GLES20.glGetUniformLocation(photoProgram, "uStudioSpotlight"), if (params.studioSpotlightActive) 1f else 0f)
                GLES20.glUniform1f(GLES20.glGetUniformLocation(photoProgram, "uStudioFalloff"), params.studioSpotlightFalloff)
                GLES20.glUniform1f(GLES20.glGetUniformLocation(photoProgram, "uStudioHighKey"), if (params.studioHighKey) 1f else 0f)
                GLES20.glUniform1f(GLES20.glGetUniformLocation(photoProgram, "uStudioStageBlack"), if (params.studioStageBlack) 1f else 0f)
                GLES20.glUniform1f(GLES20.glGetUniformLocation(photoProgram, "uStudioStageWhite"), if (params.studioStageWhite) 1f else 0f)
                GLES20.glUniform1f(GLES20.glGetUniformLocation(photoProgram, "uStudioCutoutBackdrop"), if (params.studioCutoutBackdrop) 1f else 0f)
                GLES20.glUniform1f(GLES20.glGetUniformLocation(photoProgram, "uStudioColorPop"), if (params.studioColorPop) 1f else 0f)
                GLES20.glUniform1f(GLES20.glGetUniformLocation(photoProgram, "uStudioCinematicBokeh"), if (params.studioCinematicBokeh) 1f else 0f)
                GLES20.glUniform1f(GLES20.glGetUniformLocation(photoProgram, "uStudioRimGlow"), if (params.studioRimGlow) 1f else 0f)
                GLES20.glUniform1f(GLES20.glGetUniformLocation(photoProgram, "uStudioRelightKind"), params.studioRelightKind)
                GLES20.glUniform3f(GLES20.glGetUniformLocation(photoProgram, "uStudioCutoutColor"), params.studioCutoutR, params.studioCutoutG, params.studioCutoutB)
                val pAnchorX = when {
                    userFocusActive -> liveFocusX
                    hwHasFace -> hwFaceCenterX
                    else -> liveFocusX
                }
                val pAnchorY = when {
                    userFocusActive -> liveFocusY
                    hwHasFace -> hwFaceCenterY
                    else -> liveFocusY
                }
                GLES20.glUniform2f(GLES20.glGetUniformLocation(photoProgram, "uPortraitAnchor"), pAnchorX, pAnchorY)
                GLES20.glUniform2f(GLES20.glGetUniformLocation(photoProgram, "uFaceRadii"), hwFaceRadiusX, hwFaceRadiusY)
                GLES20.glUniform1f(GLES20.glGetUniformLocation(photoProgram, "uAspect"), targetW.toFloat() / targetH.coerceAtLeast(1).toFloat())
                GLES20.glUniform1f(GLES20.glGetUniformLocation(photoProgram, "uProLog"), if (params.proLogEnabled) 1f else 0f)
                GLES20.glUniform1f(GLES20.glGetUniformLocation(photoProgram, "uHwFocusDiopters"), hwFocusDiopters)

                val posLoc = GLES20.glGetAttribLocation(photoProgram, "aPosition")
                val uvLoc = GLES20.glGetAttribLocation(photoProgram, "aTexCoord")
                GLES20.glEnableVertexAttribArray(posLoc)
                GLES20.glVertexAttribPointer(posLoc, 2, GLES20.GL_FLOAT, false, 0, quadPosBuf)
                GLES20.glEnableVertexAttribArray(uvLoc)
                GLES20.glVertexAttribPointer(uvLoc, 2, GLES20.GL_FLOAT, false, 0, quadUvBuf)
                GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, STRIP_VERTEX_COUNT)
                GLES20.glDisableVertexAttribArray(posLoc)
                GLES20.glDisableVertexAttribArray(uvLoc)

                val readBuf = ByteBuffer.allocateDirect(targetW * targetH * 4).order(ByteOrder.nativeOrder())
                GLES20.glReadPixels(0, 0, targetW, targetH, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, readBuf)
                readBuf.rewind()
                val pixels = IntArray(targetW * targetH)
                for (i in pixels.indices) {
                    val r = readBuf.get().toInt() and 0xFF
                    val g = readBuf.get().toInt() and 0xFF
                    val b = readBuf.get().toInt() and 0xFF
                    val a = readBuf.get().toInt() and 0xFF
                    pixels[i] = (a shl 24) or (r shl 16) or (g shl 8) or b
                }
                resultBitmap = Bitmap.createBitmap(pixels, targetW, targetH, Bitmap.Config.ARGB_8888)
            } catch (t: Throwable) {
                Log.d(TAG, "Offscreen GPU photo bake fallback to CPU: ${t.message}")
                resultBitmap = null
            } finally {
                if (outFbo != 0) {
                    GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
                    GLES20.glDeleteFramebuffers(1, intArrayOf(outFbo), 0)
                }
                if (srcTex != 0) GLES20.glDeleteTextures(1, intArrayOf(srcTex), 0)
                if (outTex != 0) GLES20.glDeleteTextures(1, intArrayOf(outTex), 0)
                if (maskTex != 0) GLES20.glDeleteTextures(1, intArrayOf(maskTex), 0)
                if (uploadSource !== source && !uploadSource.isRecycled) {
                    uploadSource.recycle()
                }
                latch.countDown()
            }
        }
        runCatching { latch.await(1800L, TimeUnit.MILLISECONDS) }
        return resultBitmap
    }

    /**
     * Snapchat-style "Fast Snap" zero-shutter-lag viewfinder capture:
     * renders the current live OES camera texture with active shader look into a reusable offscreen
     * FBO directly on the GL thread (~10ms), reads pixels once via reusable [fastSnapReadBuffer],
     * and JPEG-compresses on [ioExecutor] without triggering slow 600–1,500ms HAL HDR stalls.
     */
    fun captureFastSnapToFile(
        outputFile: java.io.File,
        maxEdge: Int,
        jpegQuality: Int = 92,
        ioExecutor: Executor,
        onCaptured: (java.io.File?, String?) -> Unit
    ) {
        val h = glHandler
        if (released.get() || h == null || cameraTexId == 0) {
            onCaptured(null, "Fast snap buffer not ready")
            return
        }
        h.post {
            try {
                if (released.get() || !ensureEglInitialized() || !makeCurrent(pbufferSurface)) {
                    mainHandler.post { onCaptured(null, "GL context unavailable for fast snap") }
                    return@post
                }
                targetsScratch.clear()
                targetsMaskScratch.clear()
                for (entry in outputTargets.values) {
                    targetsScratch.add(entry)
                    targetsMaskScratch.add(entry.surfaceOutput.targets)
                }
                val idx = selectPreferredPreviewTargetIndex(targetsMaskScratch)
                val target = targetsScratch.getOrNull(idx)
                val rawW = target?.width ?: 1080
                val rawH = target?.height ?: 1920
                val baseW = minOf(rawW, rawH).coerceAtLeast(360)
                val baseH = maxOf(rawW, rawH).coerceAtLeast(640)
                val safeMax = maxEdge.coerceIn(720, 2160)
                val scale = if (baseW > safeMax || baseH > safeMax) {
                    safeMax.toFloat() / maxOf(baseW, baseH).toFloat()
                } else 1f
                val snapW = (baseW * scale).toInt().coerceAtLeast(320)
                val snapH = (baseH * scale).toInt().coerceAtLeast(320)

                if (!ensureFastSnapFboInitialized(snapW, snapH)) {
                    mainHandler.post { onCaptured(null, "Could not allocate fast snap FBO") }
                    return@post
                }

                if (target != null) {
                    target.surfaceOutput.updateTransformMatrix(texMatrix, stMatrix)
                    computeBufferToUprightPortraitMatrix(
                        surfaceTexMatrix = texMatrix,
                        bufferWidth = target.width,
                        bufferHeight = target.height,
                        inputRotationDegrees = inputRotationDegrees,
                        isFrontCamera = isFrontLensFacing,
                        outMatrix = uprightTexMatrix,
                        scratchRotMat = rotScratchMat
                    )
                } else {
                    System.arraycopy(texMatrix, 0, uprightTexMatrix, 0, 16)
                }
                val params = currentParams
                val effBlurRadius = if (hasLiveStudioBlurOverride && params.studioModeActive) liveStudioBlur else params.blurRadius
                val effRadialDepthBlur = params.radialDepthBlur || (params.studioModeActive && effBlurRadius > 0.01f)
                val effNeedsMatte = params.needsSubjectMatte || (params.studioModeActive && effBlurRadius > 0.01f)
                val effStyleTone = if (hasLiveStyleOverride) liveStyleTone else params.styleTone
                val effStyleColor = if (hasLiveStyleOverride) liveStyleColor else params.styleColor
                val effStyleSkinProtect = if (hasLiveStyleOverride) liveStyleSkinProtect else params.styleSkinProtect
                val effStylePalette = if (hasLivePaletteOverride) liveStylePalette else params.stylePalette
                val effApplyMatrix = if (hasLiveMatrixOverride) liveApplyMatrix else params.applyColorMatrix
                val hasActiveAtlasLut = activeLutAtlasSlot > 0 && activeLutAtlasIntensity > 0.001f

                val usePassthrough = params.isIdentity &&
                    !effApplyMatrix &&
                    abs(effStyleTone) <= 0.01f &&
                    abs(effStyleColor) <= 0.01f &&
                    (effStylePalette >= 0.99f || abs(effStylePalette - 0.85f) <= 0.015f) &&
                    effBlurRadius <= 0.01f &&
                    !hasLut3d &&
                    !hasActiveAtlasLut &&
                    !hasLiveSubjectTransformOverride &&
                    !hasLiveManualWbOverride &&
                    !horizonLockDirectEnabled &&
                    !constantCropFor360

                GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fastSnapFboId)
                GLES20.glViewport(0, 0, snapW, snapH)
                if (usePassthrough) {
                    drawPassthrough(uprightTexMatrix)
                } else {
                    drawUnified(
                        params = params,
                        motion = if (horizonLockDirectEnabled) currentMotion else LiveCameraMotionTransform.IDENTITY,
                        matrix = uprightTexMatrix,
                        targetWidth = snapW,
                        targetHeight = snapH,
                        targetRotDeg = 0,
                        effStyleTone = effStyleTone,
                        effStyleColor = effStyleColor,
                        effStyleSkinProtect = effStyleSkinProtect,
                        effStylePalette = effStylePalette,
                        effBlurRadius = effBlurRadius,
                        effRadialDepthBlur = effRadialDepthBlur,
                        effNeedsMatte = effNeedsMatte,
                        isPreviewTarget = false
                    )
                }

                val neededBytes = snapW * snapH * 4
                val buf = fastSnapReadBuffer?.takeIf { it.capacity() >= neededBytes }
                    ?: ByteBuffer.allocateDirect(neededBytes).order(ByteOrder.nativeOrder()).also {
                        fastSnapReadBuffer = it
                    }
                buf.clear()
                GLES20.glReadPixels(0, 0, snapW, snapH, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, buf)
                GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)

                val neededPixels = snapW * snapH
                val pixels = fastSnapIntPixels?.takeIf { it.size == neededPixels }
                    ?: IntArray(neededPixels).also { fastSnapIntPixels = it }
                buf.rewind()
                for (row in 0 until snapH) {
                    val dstRowOffset = (snapH - 1 - row) * snapW
                    for (col in 0 until snapW) {
                        val r = buf.get().toInt() and 0xFF
                        val g = buf.get().toInt() and 0xFF
                        val b = buf.get().toInt() and 0xFF
                        val a = buf.get().toInt() and 0xFF
                        pixels[dstRowOffset + col] = (a shl 24) or (r shl 16) or (g shl 8) or b
                    }
                }
                val snapBmp = Bitmap.createBitmap(pixels, snapW, snapH, Bitmap.Config.ARGB_8888)
                ioExecutor.execute {
                    val savedFile = runCatching {
                        outputFile.parentFile?.mkdirs()
                        outputFile.outputStream().use { out ->
                            snapBmp.compress(Bitmap.CompressFormat.JPEG, jpegQuality.coerceIn(75, 98), out)
                        }
                        outputFile
                    }.getOrNull()
                    if (!snapBmp.isRecycled) snapBmp.recycle()
                    mainHandler.post {
                        if (savedFile != null) onCaptured(savedFile, null)
                        else onCaptured(null, "Fast snap JPEG write failed")
                    }
                }
            } catch (t: Throwable) {
                GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
                mainHandler.post { onCaptured(null, t.localizedMessage ?: "Fast snap error") }
            }
        }
    }

    private fun ensureFastSnapFboInitialized(w: Int, h: Int): Boolean {
        if (fastSnapFboId != 0 && fastSnapTexId != 0 && fastSnapWidth == w && fastSnapHeight == h) {
            return true
        }
        if (fastSnapFboId != 0) {
            GLES20.glDeleteFramebuffers(1, intArrayOf(fastSnapFboId), 0)
            fastSnapFboId = 0
        }
        if (fastSnapTexId != 0) {
            GLES20.glDeleteTextures(1, intArrayOf(fastSnapTexId), 0)
            fastSnapTexId = 0
        }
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
            GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA,
            w, h, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null
        )
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbos[0])
        GLES20.glFramebufferTexture2D(
            GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0,
            GLES20.GL_TEXTURE_2D, texs[0], 0
        )
        val ok = GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER) == GLES20.GL_FRAMEBUFFER_COMPLETE
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        if (ok) {
            fastSnapFboId = fbos[0]
            fastSnapTexId = texs[0]
            fastSnapWidth = w
            fastSnapHeight = h
            return true
        }
        GLES20.glDeleteFramebuffers(1, fbos, 0)
        GLES20.glDeleteTextures(1, texs, 0)
        fastSnapWidth = 0
        fastSnapHeight = 0
        return false
    }

    /**
     * Captures a crisp 144x180 (4:5) center-cropped camera thumbnail into an offscreen FBO on the GL thread
     * so Filter & Effects trays show live frames with ZERO UI-thread `TextureView.getBitmap()` stalls.
     */
    private fun captureTinyTileOnGlThread(matrix: FloatArray, srcAspect: Float) {
        val cb = tileCallback ?: return
        val targetW = if (tileHighResMode) DUAL_TILE_WIDTH else TILE_WIDTH
        val targetH = if (tileHighResMode) DUAL_TILE_HEIGHT else TILE_HEIGHT
        ensureTileFboInitialized(targetW, targetH)
        if (tileFboId == 0 || tileFboWidth != targetW || tileFboHeight != targetH) return

        val tileAspect = targetW.toFloat() / targetH.toFloat()
        computeAspectFillTextureMatrix(
            uprightMatrix = matrix,
            srcAspect = srcAspect,
            dstAspect = tileAspect,
            outMatrix = tileAspectFillMat,
            scratchCropMat = tileCropScratchMat
        )
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, tileFboId)
        GLES20.glViewport(0, 0, targetW, targetH)
        drawPassthrough(tileAspectFillMat)

        val pixelCount = targetW * targetH
        val byteCount = pixelCount * 4
        val buf = tileReadBuffer?.takeIf { it.capacity() >= byteCount }
            ?: ByteBuffer.allocateDirect(byteCount)
                .order(ByteOrder.nativeOrder())
                .also { tileReadBuffer = it }
        buf.clear()
        GLES20.glReadPixels(0, 0, targetW, targetH, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, buf)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)

        val bytes = tileByteScratch?.takeIf { it.size >= byteCount }
            ?: ByteArray(byteCount).also { tileByteScratch = it }
        buf.rewind()
        buf.get(bytes, 0, byteCount)

        val pixels = tileIntPixels?.takeIf { it.size >= pixelCount }
            ?: IntArray(pixelCount).also { tileIntPixels = it }
        val mirrorHoriz = shouldMirrorLiveTile(isFrontLensFacing, matrix)
        // Flip Y while converting RGBA bytes to ARGB ints for Android Bitmap; mirror X strictly on Front camera
        var srcIdx = 0
        if (mirrorHoriz) {
            for (row in 0 until targetH) {
                val dstRowEnd = (targetH - 1 - row) * targetW + (targetW - 1)
                for (col in 0 until targetW) {
                    val r = bytes[srcIdx].toInt() and 0xFF
                    val g = bytes[srcIdx + 1].toInt() and 0xFF
                    val b = bytes[srcIdx + 2].toInt() and 0xFF
                    val a = bytes[srcIdx + 3].toInt() and 0xFF
                    srcIdx += 4
                    pixels[dstRowEnd - col] = (a shl 24) or (r shl 16) or (g shl 8) or b
                }
            }
        } else {
            for (row in 0 until targetH) {
                val dstRowOffset = (targetH - 1 - row) * targetW
                for (col in 0 until targetW) {
                    val r = bytes[srcIdx].toInt() and 0xFF
                    val g = bytes[srcIdx + 1].toInt() and 0xFF
                    val b = bytes[srcIdx + 2].toInt() and 0xFF
                    val a = bytes[srcIdx + 3].toInt() and 0xFF
                    srcIdx += 4
                    pixels[dstRowOffset + col] = (a shl 24) or (r shl 16) or (g shl 8) or b
                }
            }
        }
        val existingBmp = tileBitmapPool[tilePoolSlot]
        val bmp = if (
            existingBmp != null &&
            !existingBmp.isRecycled &&
            existingBmp.isMutable &&
            existingBmp.width == targetW &&
            existingBmp.height == targetH
        ) {
            existingBmp
        } else {
            Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888).also {
                tileBitmapPool[tilePoolSlot] = it
            }
        }
        tilePoolSlot = 1 - tilePoolSlot
        bmp.setPixels(pixels, 0, targetW, 0, 0, targetW, targetH)
        val imageBitmap = bmp.asImageBitmap()
        mainHandler.post {
            if (tileSamplingEnabled && !released.get()) {
                tileCallback?.invoke(imageBitmap)
            }
        }
    }

    /**
     * Zero-allocation 64x64 offscreen graded readback computing a 32-bin Rec.709 luminance histogram
     * for the live Pro Mode Exposure Histogram overlay (~8Hz, never includes preview-only peaking/zebras).
     */
    private fun captureHistogramOnGlThread(
        params: LiveCameraRenderParams,
        motion: LiveCameraMotionTransform,
        uprightMatrix: FloatArray,
        effStyleTone: Float,
        effStyleColor: Float,
        effStyleSkinProtect: Float,
        effStylePalette: Float,
        effBlurRadius: Float,
        effRadialDepthBlur: Boolean,
        effNeedsMatte: Boolean
    ) {
        val cb = histogramCallback ?: return
        val histTargetW = if (tileHighResMode) DUAL_TILE_WIDTH else TILE_WIDTH
        val histTargetH = if (tileHighResMode) DUAL_TILE_HEIGHT else TILE_HEIGHT
        ensureTileFboInitialized(histTargetW, histTargetH)
        if (tileFboId == 0) return

        val histW = 64
        val histH = 64
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, tileFboId)
        GLES20.glViewport(0, 0, histW, histH)
        drawUnified(
            params = params,
            motion = motion,
            matrix = uprightMatrix,
            targetWidth = histW,
            targetHeight = histH,
            targetRotDeg = 0,
            effStyleTone = effStyleTone,
            effStyleColor = effStyleColor,
            effStyleSkinProtect = effStyleSkinProtect,
            effStylePalette = effStylePalette,
            effBlurRadius = effBlurRadius,
            effRadialDepthBlur = effRadialDepthBlur,
            effNeedsMatte = effNeedsMatte,
            isPreviewTarget = false
        )

        val buf = histReadBuffer ?: ByteBuffer.allocateDirect(histW * histH * 4)
            .order(ByteOrder.nativeOrder())
            .also { histReadBuffer = it }
        buf.rewind()
        GLES20.glReadPixels(0, 0, histW, histH, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, buf)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)

        computeLuminanceHistogramBins(buf, histW, histH, histBinsScratch)
        val snapshot = histBinsScratch.toList()
        mainHandler.post {
            if (histogramEnabled && !released.get()) {
                cb(snapshot)
            }
        }
    }

    private fun ensureTileFboInitialized(targetW: Int = TILE_WIDTH, targetH: Int = TILE_HEIGHT) {
        if (tileFboId != 0 && tileFboWidth == targetW && tileFboHeight == targetH) return
        if (tileFboId != 0) {
            GLES20.glDeleteFramebuffers(1, intArrayOf(tileFboId), 0)
            tileFboId = 0
        }
        if (tileFboTexId != 0) {
            GLES20.glDeleteTextures(1, intArrayOf(tileFboTexId), 0)
            tileFboTexId = 0
        }
        tileFboWidth = 0
        tileFboHeight = 0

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
            targetW,
            targetH,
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
            tileFboWidth = targetW
            tileFboHeight = targetH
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

        GLES20.glActiveTexture(GLES20.GL_TEXTURE2)
        val plateTex = if (hasBgPlate && bgPlateTexId != 0) bgPlateTexId else dummy2dTexId
        if (plateTex != 0) GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, plateTex)
        GLES20.glUniform1i(matBgPlateLoc, 2)

        val useAiMask = hasAiMask && aiMaskTexId != 0
        GLES20.glActiveTexture(GLES20.GL_TEXTURE3)
        val aiTex = if (useAiMask) aiMaskTexId else dummy2dTexId
        if (aiTex != 0) GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, aiTex)
        GLES20.glUniform1i(matAiMaskLoc, 3)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glUniformMatrix4fv(matTexMatLoc, 1, false, matrix, 0)
        GLES20.glUniform1f(matHasBgPlateLoc, if (hasBgPlate && bgPlateTexId != 0) 1f else 0f)
        GLES20.glUniform1f(matHasAiMaskLoc, if (useAiMask) 1f else 0f)
        GLES20.glUniform1f(matAiMaskFlipXLoc, if (isUprightMatrixMirrored(matrix)) 1f else 0f)
        GLES20.glUniform1f(matMaskInitLoc, if (maskInitialized) 1f else 0f)
        val effThresh = if (params.chromaEnabled) params.chromaThreshold else 0.36f
        val effSoft = if (params.chromaEnabled) params.chromaSoftness else 0.14f
        GLES20.glUniform1f(matThresholdLoc, effThresh)
        GLES20.glUniform1f(matSoftnessLoc, effSoft)
        val isPortraitMatte = (params.studioModeActive || params.radialDepthBlur) && !params.chromaEnabled
        GLES20.glUniform1f(matPortraitModeLoc, if (isPortraitMatte) 1f else 0f)
        GLES20.glUniform1f(matHasFaceLoc, if (hwHasFace) 1f else 0f)
        GLES20.glUniform2f(matFaceCenterLoc, hwFaceCenterX, hwFaceCenterY)
        GLES20.glUniform2f(matFaceRadiiLoc, hwFaceRadiusX, hwFaceRadiusY)
        GLES20.glUniform2f(matFocusPointLoc, liveFocusX, liveFocusY)
        GLES20.glUniform1f(matUserFocusActiveLoc, if (userFocusActive) 1f else 0f)

        GLES20.glEnableVertexAttribArray(matPosLoc)
        GLES20.glVertexAttribPointer(matPosLoc, 2, GLES20.GL_FLOAT, false, 0, quadPosBuf)
        GLES20.glEnableVertexAttribArray(matUvLoc)
        GLES20.glVertexAttribPointer(matUvLoc, 2, GLES20.GL_FLOAT, false, 0, quadUvBuf)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, STRIP_VERTEX_COUNT)

        GLES20.glDisableVertexAttribArray(matPosLoc)
        GLES20.glDisableVertexAttribArray(matUvLoc)

        maskPingPong = dstIdx
        maskInitialized = true
    }

    /**
     * Allocates a 2D FBO color attachment preferring 16-bit half-float (`GL_RGBA16F`) on OpenGL ES 3.0+
     * GPUs with color-buffer half-float support, with guaranteed zero-glitch fallback to 8-bit `GL_RGBA`.
     */
    private fun allocateColorFboAttachment(
        fboId: Int,
        texId: Int,
        width: Int,
        height: Int,
        preferHalfFloat: Boolean
    ): Boolean {
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)

        if (preferHalfFloat && gles3ContextActive && halfFloatRenderTargetsSupported) {
            GLES20.glTexImage2D(
                GLES20.GL_TEXTURE_2D, 0, GLES30.GL_RGBA16F,
                width, height, 0, GLES20.GL_RGBA, GLES30.GL_HALF_FLOAT, null
            )
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fboId)
            GLES20.glFramebufferTexture2D(
                GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0,
                GLES20.GL_TEXTURE_2D, texId, 0
            )
            if (GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER) == GLES20.GL_FRAMEBUFFER_COMPLETE) {
                return true
            }
            // Clear any GL error and gracefully fall back to 8-bit RGBA
            GLES20.glGetError()
        }

        GLES20.glTexImage2D(
            GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA,
            width, height, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null
        )
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fboId)
        GLES20.glFramebufferTexture2D(
            GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0,
            GLES20.GL_TEXTURE_2D, texId, 0
        )
        return GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER) == GLES20.GL_FRAMEBUFFER_COMPLETE
    }

    private fun ensureBokehFbosInitialized(): Boolean {
        if (bokehFboIds[0] != 0 && bokehFboIds[1] != 0 && bokehTexIds[0] != 0 && bokehTexIds[1] != 0) {
            return true
        }
        val dims = intArrayOf(BOKEH_HALF_W, BOKEH_HALF_H, BOKEH_QUARTER_W, BOKEH_QUARTER_H)
        val fbos = IntArray(2)
        val texs = IntArray(2)
        GLES20.glGenFramebuffers(2, fbos, 0)
        GLES20.glGenTextures(2, texs, 0)
        var allOk = true
        for (i in 0..1) {
            val w = dims[i * 2]
            val h = dims[i * 2 + 1]
            if (!allocateColorFboAttachment(fbos[i], texs[i], w, h, preferHalfFloat = true)) {
                allOk = false
            }
        }
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        if (allOk) {
            bokehFboIds[0] = fbos[0]; bokehFboIds[1] = fbos[1]
            bokehTexIds[0] = texs[0]; bokehTexIds[1] = texs[1]
            return true
        }
        GLES20.glDeleteFramebuffers(2, fbos, 0)
        GLES20.glDeleteTextures(2, texs, 0)
        return false
    }

    private fun ensureTemporalFbosInitialized(): Boolean {
        if (temporalFboIds[0] != 0 && temporalFboIds[1] != 0 && temporalTexIds[0] != 0 && temporalTexIds[1] != 0) {
            return true
        }
        val fbos = IntArray(2)
        val texs = IntArray(2)
        GLES20.glGenFramebuffers(2, fbos, 0)
        GLES20.glGenTextures(2, texs, 0)
        var allOk = true
        for (i in 0..1) {
            if (!allocateColorFboAttachment(fbos[i], texs[i], TEMPORAL_DENOISE_W, TEMPORAL_DENOISE_H, preferHalfFloat = true)) {
                allOk = false
            }
        }
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        if (allOk) {
            temporalFboIds[0] = fbos[0]; temporalFboIds[1] = fbos[1]
            temporalTexIds[0] = texs[0]; temporalTexIds[1] = texs[1]
            return true
        }
        GLES20.glDeleteFramebuffers(2, fbos, 0)
        GLES20.glDeleteTextures(2, texs, 0)
        return false
    }

    private fun renderTemporalDenoisePass(uprightMatrix: FloatArray): Boolean {
        if (temporalDenoiseProgram == 0 || !ensureTemporalFbosInitialized()) return false
        val prevIdx = temporalPingPong
        val dstIdx = 1 - prevIdx

        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, temporalFboIds[dstIdx])
        GLES20.glViewport(0, 0, TEMPORAL_DENOISE_W, TEMPORAL_DENOISE_H)
        GLES20.glUseProgram(temporalDenoiseProgram)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, cameraTexId)
        GLES20.glUniform1i(tdSamplerLoc, 0)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
        val prevTex = if (temporalInitialized && temporalTexIds[prevIdx] != 0) temporalTexIds[prevIdx] else dummy2dTexId
        if (prevTex != 0) GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, prevTex)
        GLES20.glUniform1i(tdPrevSamplerLoc, 1)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glUniformMatrix4fv(tdTexMatLoc, 1, false, uprightMatrix, 0)
        GLES20.glUniform1f(tdInitLoc, if (temporalInitialized) 1f else 0f)
        GLES20.glUniform1f(tdInputIsHlgLoc, if (hlg10InputActive) 1f else 0f)
        GLES20.glUniform2f(tdTexelSizeLoc, 1f / TEMPORAL_DENOISE_W.toFloat(), 1f / TEMPORAL_DENOISE_H.toFloat())

        GLES20.glEnableVertexAttribArray(tdPosLoc)
        GLES20.glVertexAttribPointer(tdPosLoc, 2, GLES20.GL_FLOAT, false, 0, quadPosBuf)
        GLES20.glEnableVertexAttribArray(tdUvLoc)
        GLES20.glVertexAttribPointer(tdUvLoc, 2, GLES20.GL_FLOAT, false, 0, quadUvBuf)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, STRIP_VERTEX_COUNT)
        GLES20.glDisableVertexAttribArray(tdPosLoc)
        GLES20.glDisableVertexAttribArray(tdUvLoc)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)

        temporalPingPong = dstIdx
        temporalInitialized = true
        return true
    }

    private fun renderDualKawaseBokehPyramid(
        effBlurRadius: Float,
        matteReady: Boolean,
        params: LiveCameraRenderParams,
        uprightMatrix: FloatArray
    ): Boolean {
        if (kawaseDownProgram == 0 || kawaseBlurProgram == 0 || !ensureBokehFbosInitialized()) {
            return false
        }
        val coc = effBlurRadius.coerceIn(0f, 1f)
        val specGain = if (params.studioCinematicBokeh) 6.5f else 4.2f

        // Pass 1: Upright Camera OES -> Half-res Linear-Light Decontaminated FBO 0 (360x640)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, bokehFboIds[0])
        GLES20.glViewport(0, 0, BOKEH_HALF_W, BOKEH_HALF_H)
        GLES20.glUseProgram(kawaseDownProgram)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, cameraTexId)
        GLES20.glUniform1i(kdSamplerLoc, 0)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
        val matteTex = if (matteReady && maskTexIds[maskPingPong] != 0) maskTexIds[maskPingPong] else dummy2dTexId
        if (matteTex != 0) GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, matteTex)
        GLES20.glUniform1i(kdMatteLoc, 1)

        val maskStore = doubleBufferedMaskStore
        val anchorX = when {
            userFocusActive -> liveFocusX
            hwHasFace -> hwFaceCenterX
            maskStore != null && maskStore.hasValidMask -> maskStore.spotCenterX
            else -> liveFocusX
        }
        val anchorY = when {
            userFocusActive -> liveFocusY
            hwHasFace -> hwFaceCenterY
            maskStore != null && maskStore.hasValidMask -> maskStore.spotCenterY
            else -> liveFocusY
        }
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glUniformMatrix4fv(kdTexMatLoc, 1, false, uprightMatrix, 0)
        GLES20.glUniform1f(kdHasMatteLoc, if (matteReady) 1f else 0f)
        GLES20.glUniform2f(kdFocusAnchorLoc, anchorX, anchorY)
        GLES20.glUniform1f(kdSpecGainLoc, specGain)
        GLES20.glUniform1f(kdInputIsHlgLoc, if (hlg10InputActive) 1f else 0f)
        GLES20.glUniform2f(kdTexelSizeLoc, 1f / BOKEH_HALF_W.toFloat(), 1f / BOKEH_HALF_H.toFloat())

        GLES20.glEnableVertexAttribArray(kdPosLoc)
        GLES20.glVertexAttribPointer(kdPosLoc, 2, GLES20.GL_FLOAT, false, 0, quadPosBuf)
        GLES20.glEnableVertexAttribArray(kdUvLoc)
        GLES20.glVertexAttribPointer(kdUvLoc, 2, GLES20.GL_FLOAT, false, 0, quadUvBuf)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, STRIP_VERTEX_COUNT)
        GLES20.glDisableVertexAttribArray(kdPosLoc)
        GLES20.glDisableVertexAttribArray(kdUvLoc)

        // Pass 2: FBO 0 (360x640) -> Quarter-res FBO 1 (180x320)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, bokehFboIds[1])
        GLES20.glViewport(0, 0, BOKEH_QUARTER_W, BOKEH_QUARTER_H)
        GLES20.glUseProgram(kawaseBlurProgram)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, bokehTexIds[0])
        GLES20.glUniform1i(kbSrcSamplerLoc, 0)
        GLES20.glUniform2f(kbTexelSizeLoc, 1f / BOKEH_HALF_W.toFloat(), 1f / BOKEH_HALF_H.toFloat())
        GLES20.glUniform1f(kbOffsetLoc, 0.85f + coc * 2.35f)

        GLES20.glEnableVertexAttribArray(kbPosLoc)
        GLES20.glVertexAttribPointer(kbPosLoc, 2, GLES20.GL_FLOAT, false, 0, quadPosBuf)
        GLES20.glEnableVertexAttribArray(kbUvLoc)
        GLES20.glVertexAttribPointer(kbUvLoc, 2, GLES20.GL_FLOAT, false, 0, quadUvBuf)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, STRIP_VERTEX_COUNT)

        // Pass 3: Upsample FBO 1 (180x320) -> Half-res FBO 0 (360x640) for creamy wide-aperture disc bokeh
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, bokehFboIds[0])
        GLES20.glViewport(0, 0, BOKEH_HALF_W, BOKEH_HALF_H)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, bokehTexIds[1])
        GLES20.glUniform2f(kbTexelSizeLoc, 1f / BOKEH_QUARTER_W.toFloat(), 1f / BOKEH_QUARTER_H.toFloat())
        GLES20.glUniform1f(kbOffsetLoc, 0.90f + coc * 2.10f)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, STRIP_VERTEX_COUNT)

        GLES20.glDisableVertexAttribArray(kbPosLoc)
        GLES20.glDisableVertexAttribArray(kbUvLoc)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        return true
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

        val recordableEs3Attribs = intArrayOf(
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT or EGL14.EGL_PBUFFER_BIT,
            EGL14.EGL_RENDERABLE_TYPE, EGL_OPENGL_ES3_BIT_KHR,
            EGL_RECORDABLE_ANDROID, 1,
            EGL14.EGL_NONE
        )
        val recordableAttribs = intArrayOf(
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT or EGL14.EGL_PBUFFER_BIT,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL_RECORDABLE_ANDROID, 1,
            EGL14.EGL_NONE
        )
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
        val choseEs3Config = EGL14.eglChooseConfig(display, recordableEs3Attribs, 0, configs, 0, 1, numConfigs, 0) && numConfigs[0] > 0
        val chosen = choseEs3Config ||
            (EGL14.eglChooseConfig(display, recordableAttribs, 0, configs, 0, 1, numConfigs, 0) && numConfigs[0] > 0) ||
            (EGL14.eglChooseConfig(display, attribs, 0, configs, 0, 1, numConfigs, 0) && numConfigs[0] > 0) ||
            (EGL14.eglChooseConfig(display, fallbackAttribs, 0, configs, 0, 1, numConfigs, 0) && numConfigs[0] > 0)
        if (!chosen) return false
        val cfg = configs[0] ?: return false

        var createdEs3 = false
        var context: EGLContext? = if (choseEs3Config) {
            val es3CtxAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE)
            val c3 = EGL14.eglCreateContext(display, cfg, EGL14.EGL_NO_CONTEXT, es3CtxAttribs, 0)
            if (c3 != null && c3 != EGL14.EGL_NO_CONTEXT) {
                createdEs3 = true
                c3
            } else {
                EGL14.eglGetError()
                null
            }
        } else null
        if (context == null || context == EGL14.EGL_NO_CONTEXT) {
            val ctxAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
            context = EGL14.eglCreateContext(display, cfg, EGL14.EGL_NO_CONTEXT, ctxAttribs, 0)
        }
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

        gles3ContextActive = createdEs3
        val glExtensions = runCatching { GLES20.glGetString(GLES20.GL_EXTENSIONS).orEmpty() }.getOrDefault("")
        halfFloatRenderTargetsSupported = createdEs3 && (
            glExtensions.contains("GL_EXT_color_buffer_half_float") ||
                glExtensions.contains("GL_EXT_color_buffer_float")
            )

        passthroughProgram = linkProgram(VERTEX_SHADER, PASSTHROUGH_FRAGMENT_SHADER)
        unifiedProgram = linkProgram(VERTEX_SHADER, UNIFIED_FRAGMENT_SHADER)
        matteProgram = linkProgram(VERTEX_SHADER, MATTE_FRAGMENT_SHADER)
        kawaseDownProgram = linkProgram(VERTEX_SHADER, KAWASE_DOWNSAMPLE_FRAGMENT_SHADER)
        kawaseBlurProgram = linkProgram(VERTEX_SHADER, KAWASE_BLUR_FRAGMENT_SHADER)
        temporalDenoiseProgram = linkProgram(VERTEX_SHADER, TEMPORAL_DENOISE_FRAGMENT_SHADER)
        stripProgram = linkProgram(VERTEX_SHADER, LUT_STRIP_FRAGMENT_SHADER)
        if (passthroughProgram == 0 || unifiedProgram == 0) {
            Log.w(TAG, "Falling back from GPU live preview shaders (unsupported GLES profile)")
            return false
        }
        if (dummy2dTexId == 0) {
            dummy2dTexId = createDummy2dTexture()
        }
        cacheLocations()
        return true
    }

    private fun createDummy2dTexture(): Int {
        val tex = IntArray(1)
        GLES20.glGenTextures(1, tex, 0)
        val id = tex[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, id)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_NEAREST)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_NEAREST)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        val pixel = ByteBuffer.allocateDirect(4).apply {
            put(0); put(0); put(0); put(255.toByte()); flip()
        }
        GLES20.glTexImage2D(
            GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, 1, 1, 0,
            GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, pixel
        )
        return id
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
            matAiMaskLoc = GLES20.glGetUniformLocation(matteProgram, "uAiMaskSampler")
            matHasBgPlateLoc = GLES20.glGetUniformLocation(matteProgram, "uHasBgPlate")
            matHasAiMaskLoc = GLES20.glGetUniformLocation(matteProgram, "uHasAiMask")
            matAiMaskFlipXLoc = GLES20.glGetUniformLocation(matteProgram, "uAiMaskFlipX")
            matMaskInitLoc = GLES20.glGetUniformLocation(matteProgram, "uMaskInit")
            matThresholdLoc = GLES20.glGetUniformLocation(matteProgram, "uThreshold")
            matSoftnessLoc = GLES20.glGetUniformLocation(matteProgram, "uSoftness")
            matPortraitModeLoc = GLES20.glGetUniformLocation(matteProgram, "uPortraitMode")
            matHasFaceLoc = GLES20.glGetUniformLocation(matteProgram, "uHasFace")
            matFaceCenterLoc = GLES20.glGetUniformLocation(matteProgram, "uFaceCenter")
            matFaceRadiiLoc = GLES20.glGetUniformLocation(matteProgram, "uFaceRadii")
            matFocusPointLoc = GLES20.glGetUniformLocation(matteProgram, "uFocusPoint")
            matUserFocusActiveLoc = GLES20.glGetUniformLocation(matteProgram, "uUserFocusActive")
        }

        if (stripProgram != 0) {
            stripPosLoc = GLES20.glGetAttribLocation(stripProgram, "aPosition")
            stripUvLoc = GLES20.glGetAttribLocation(stripProgram, "aTexCoord")
            stripTexMatLoc = GLES20.glGetUniformLocation(stripProgram, "uTexMatrix")
            stripSamplerLoc = GLES20.glGetUniformLocation(stripProgram, "uTexSampler")
            stripLutAtlasLoc = GLES20.glGetUniformLocation(stripProgram, "uLutAtlas")
            stripLutSizeLoc = GLES20.glGetUniformLocation(stripProgram, "uLutSize")
            stripMaxSlotsLoc = GLES20.glGetUniformLocation(stripProgram, "uMaxLutSlots")
            stripLutIndexLoc = GLES20.glGetUniformLocation(stripProgram, "uLutIndex")
            stripLutIntensityLoc = GLES20.glGetUniformLocation(stripProgram, "uLutIntensity")
        }

        uniPosLoc = GLES20.glGetAttribLocation(unifiedProgram, "aPosition")
        uniUvLoc = GLES20.glGetAttribLocation(unifiedProgram, "aTexCoord")
        uniTexMatLoc = GLES20.glGetUniformLocation(unifiedProgram, "uTexMatrix")
        uniBufToScreenMatLoc = GLES20.glGetUniformLocation(unifiedProgram, "uBufToScreenMat")
        uniScreenToCamMatLoc = GLES20.glGetUniformLocation(unifiedProgram, "uScreenToCamMat")
        uniBgVidMatLoc = GLES20.glGetUniformLocation(unifiedProgram, "uBgVideoMatrix")
        uniSamplerLoc = GLES20.glGetUniformLocation(unifiedProgram, "uTexSampler")
        uniBgPhotoLoc = GLES20.glGetUniformLocation(unifiedProgram, "uBgPhotoSampler")
        uniBgVideoLoc = GLES20.glGetUniformLocation(unifiedProgram, "uBgVideoSampler")
        uniMatteSamplerLoc = GLES20.glGetUniformLocation(unifiedProgram, "uMatteSampler")
        uniLut3dSamplerLoc = GLES20.glGetUniformLocation(unifiedProgram, "uLut3dSampler")
        uniBokehSamplerLoc = GLES20.glGetUniformLocation(unifiedProgram, "uBokehSampler")
        uniTemporalSamplerLoc = GLES20.glGetUniformLocation(unifiedProgram, "uTemporalSampler")
        uniHasBokehPyramidLoc = GLES20.glGetUniformLocation(unifiedProgram, "uHasBokehPyramid")
        uniHasTemporalDenoiseLoc = GLES20.glGetUniformLocation(unifiedProgram, "uHasTemporalDenoise")
        uniProLogLoc = GLES20.glGetUniformLocation(unifiedProgram, "uProLog")
        uniInputIsHlgLoc = GLES20.glGetUniformLocation(unifiedProgram, "uInputIsHlg")
        uniHwFocusDioptersLoc = GLES20.glGetUniformLocation(unifiedProgram, "uHwFocusDiopters")
        uniHwApertureLoc = GLES20.glGetUniformLocation(unifiedProgram, "uHwAperture")
        uniHasLut3dLoc = GLES20.glGetUniformLocation(unifiedProgram, "uHasLut3d")
        uniLut3dSizeLoc = GLES20.glGetUniformLocation(unifiedProgram, "uLut3dSize")
        uniLutAtlasIndexLoc = GLES20.glGetUniformLocation(unifiedProgram, "uLutAtlasIndex")
        uniLutAtlasMaxSlotsLoc = GLES20.glGetUniformLocation(unifiedProgram, "uLutAtlasMaxSlots")
        uniLutAtlasIntensityLoc = GLES20.glGetUniformLocation(unifiedProgram, "uLutAtlasIntensity")
        uniHasMotionLoc = GLES20.glGetUniformLocation(unifiedProgram, "uHasMotion")
        uniRollCosLoc = GLES20.glGetUniformLocation(unifiedProgram, "uRollCos")
        uniRollSinLoc = GLES20.glGetUniformLocation(unifiedProgram, "uRollSin")
        uniTotalScaleLoc = GLES20.glGetUniformLocation(unifiedProgram, "uTotalScale")
        uniAspectLoc = GLES20.glGetUniformLocation(unifiedProgram, "uAspect")
        uniCombinedOffsetLoc = GLES20.glGetUniformLocation(unifiedProgram, "uCombinedOffset")
        uniRollingShutterSkewLoc = GLES20.glGetUniformLocation(unifiedProgram, "uRollingShutterSkew")
        uniApplyMatrixLoc = GLES20.glGetUniformLocation(unifiedProgram, "uApplyMatrix")
        uniRowRLoc = GLES20.glGetUniformLocation(unifiedProgram, "uRowR")
        uniRowGLoc = GLES20.glGetUniformLocation(unifiedProgram, "uRowG")
        uniRowBLoc = GLES20.glGetUniformLocation(unifiedProgram, "uRowB")
        uniStyleToneLoc = GLES20.glGetUniformLocation(unifiedProgram, "uStyleTone")
        uniStyleColorLoc = GLES20.glGetUniformLocation(unifiedProgram, "uStyleColor")
        uniStyleSkinProtectLoc = GLES20.glGetUniformLocation(unifiedProgram, "uStyleSkinProtect")
        uniStylePaletteLoc = GLES20.glGetUniformLocation(unifiedProgram, "uStylePalette")
        uniSkinSmoothLoc = GLES20.glGetUniformLocation(unifiedProgram, "uSkinSmooth")
        uniBlurRadiusLoc = GLES20.glGetUniformLocation(unifiedProgram, "uBlurRadius")
        uniRadialDepthBlurLoc = GLES20.glGetUniformLocation(unifiedProgram, "uRadialDepthBlur")
        uniGlowLoc = GLES20.glGetUniformLocation(unifiedProgram, "uGlow")
        uniVignetteLoc = GLES20.glGetUniformLocation(unifiedProgram, "uVignette")
        uniGrainLoc = GLES20.glGetUniformLocation(unifiedProgram, "uGrain")
        uniGrainSeedLoc = GLES20.glGetUniformLocation(unifiedProgram, "uGrainSeed")
        uniStudioModeLoc = GLES20.glGetUniformLocation(unifiedProgram, "uStudioMode")
        uniStudioSpotlightLoc = GLES20.glGetUniformLocation(unifiedProgram, "uStudioSpotlight")
        uniStudioFalloffLoc = GLES20.glGetUniformLocation(unifiedProgram, "uStudioFalloff")
        uniStudioHighKeyLoc = GLES20.glGetUniformLocation(unifiedProgram, "uStudioHighKey")
        uniStudioStageBlackLoc = GLES20.glGetUniformLocation(unifiedProgram, "uStudioStageBlack")
        uniStudioStageWhiteLoc = GLES20.glGetUniformLocation(unifiedProgram, "uStudioStageWhite")
        uniStudioCutoutBackdropLoc = GLES20.glGetUniformLocation(unifiedProgram, "uStudioCutoutBackdrop")
        uniStudioColorPopLoc = GLES20.glGetUniformLocation(unifiedProgram, "uStudioColorPop")
        uniStudioCinematicBokehLoc = GLES20.glGetUniformLocation(unifiedProgram, "uStudioCinematicBokeh")
        uniStudioRimGlowLoc = GLES20.glGetUniformLocation(unifiedProgram, "uStudioRimGlow")
        uniStudioRelightKindLoc = GLES20.glGetUniformLocation(unifiedProgram, "uStudioRelightKind")
        uniStudioCutoutColorLoc = GLES20.glGetUniformLocation(unifiedProgram, "uStudioCutoutColor")
        uniHasMatteLoc = GLES20.glGetUniformLocation(unifiedProgram, "uHasMatte")
        uniMatteFlipXLoc = GLES20.glGetUniformLocation(unifiedProgram, "uMatteFlipX")
        uniPortraitAnchorLoc = GLES20.glGetUniformLocation(unifiedProgram, "uPortraitAnchor")
        uniFaceRadiiLoc = GLES20.glGetUniformLocation(unifiedProgram, "uFaceRadii")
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
        uniBgAspectLoc = GLES20.glGetUniformLocation(unifiedProgram, "uBgAspect")
        uniLightWrapLoc = GLES20.glGetUniformLocation(unifiedProgram, "uLightWrap")
        uniNightBoostLoc = GLES20.glGetUniformLocation(unifiedProgram, "uNightBoost")
        uniAnamorphicFactorLoc = GLES20.glGetUniformLocation(unifiedProgram, "uAnamorphicFactor")
        uniManualWbGainsLoc = GLES20.glGetUniformLocation(unifiedProgram, "uManualWbGains")
        uniIsPreviewTargetLoc = GLES20.glGetUniformLocation(unifiedProgram, "uIsPreviewTarget")
        uniFocusPeakingLoc = GLES20.glGetUniformLocation(unifiedProgram, "uFocusPeaking")
        uniZebraThresholdLoc = GLES20.glGetUniformLocation(unifiedProgram, "uZebraThreshold")
        uniFalseColorLoc = GLES20.glGetUniformLocation(unifiedProgram, "uFalseColor")
        uniShowDepthMapLoc = GLES20.glGetUniformLocation(unifiedProgram, "uShowDepthMap")
        uniCineMistLoc = GLES20.glGetUniformLocation(unifiedProgram, "uCineMist")
        uniSplitPositionLoc = GLES20.glGetUniformLocation(unifiedProgram, "uSplitPosition")
        uniLightTrailsLoc = GLES20.glGetUniformLocation(unifiedProgram, "uLightTrails")

        if (kawaseDownProgram != 0) {
            kdPosLoc = GLES20.glGetAttribLocation(kawaseDownProgram, "aPosition")
            kdUvLoc = GLES20.glGetAttribLocation(kawaseDownProgram, "aTexCoord")
            kdTexMatLoc = GLES20.glGetUniformLocation(kawaseDownProgram, "uTexMatrix")
            kdSamplerLoc = GLES20.glGetUniformLocation(kawaseDownProgram, "uTexSampler")
            kdMatteLoc = GLES20.glGetUniformLocation(kawaseDownProgram, "uMatteSampler")
            kdHasMatteLoc = GLES20.glGetUniformLocation(kawaseDownProgram, "uHasMatte")
            kdFocusAnchorLoc = GLES20.glGetUniformLocation(kawaseDownProgram, "uFocusAnchor")
            kdSpecGainLoc = GLES20.glGetUniformLocation(kawaseDownProgram, "uSpecGain")
            kdInputIsHlgLoc = GLES20.glGetUniformLocation(kawaseDownProgram, "uInputIsHlg")
            kdTexelSizeLoc = GLES20.glGetUniformLocation(kawaseDownProgram, "uTexelSize")
        }
        if (kawaseBlurProgram != 0) {
            kbPosLoc = GLES20.glGetAttribLocation(kawaseBlurProgram, "aPosition")
            kbUvLoc = GLES20.glGetAttribLocation(kawaseBlurProgram, "aTexCoord")
            kbSrcSamplerLoc = GLES20.glGetUniformLocation(kawaseBlurProgram, "uSrcSampler")
            kbTexelSizeLoc = GLES20.glGetUniformLocation(kawaseBlurProgram, "uTexelSize")
            kbOffsetLoc = GLES20.glGetUniformLocation(kawaseBlurProgram, "uOffset")
        }
        if (temporalDenoiseProgram != 0) {
            tdPosLoc = GLES20.glGetAttribLocation(temporalDenoiseProgram, "aPosition")
            tdUvLoc = GLES20.glGetAttribLocation(temporalDenoiseProgram, "aTexCoord")
            tdTexMatLoc = GLES20.glGetUniformLocation(temporalDenoiseProgram, "uTexMatrix")
            tdSamplerLoc = GLES20.glGetUniformLocation(temporalDenoiseProgram, "uTexSampler")
            tdPrevSamplerLoc = GLES20.glGetUniformLocation(temporalDenoiseProgram, "uPrevFrameSampler")
            tdInitLoc = GLES20.glGetUniformLocation(temporalDenoiseProgram, "uTemporalInit")
            tdInputIsHlgLoc = GLES20.glGetUniformLocation(temporalDenoiseProgram, "uInputIsHlg")
            tdTexelSizeLoc = GLES20.glGetUniformLocation(temporalDenoiseProgram, "uTexelSize")
        }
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
            Log.w(TAG, "Program link warning: ${GLES20.glGetProgramInfoLog(prog)}")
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
            Log.w(TAG, "Shader compile warning: ${GLES20.glGetShaderInfoLog(shader)}")
            GLES20.glDeleteShader(shader)
            return 0
        }
        return shader
    }

    private fun closeOutputSurface(surfaceOutput: SurfaceOutput) {
        val target = outputTargets.remove(surfaceOutput)
        val display = eglDisplay
        if (target != null && target.eglSurface != EGL14.EGL_NO_SURFACE && display != null && display != EGL14.EGL_NO_DISPLAY) {
            makeCurrent(pbufferSurface)
            EGL14.eglDestroySurface(display, target.eglSurface)
        }
        runCatching { surfaceOutput.close() }
    }

    private fun closeAllOutputSurfaces() {
        val display = eglDisplay
        if (outputTargets.isNotEmpty() && display != null && display != EGL14.EGL_NO_DISPLAY) {
            makeCurrent(pbufferSurface)
        }
        val entries = outputTargets.values.toList()
        outputTargets.clear()
        for (target in entries) {
            if (target.eglSurface != EGL14.EGL_NO_SURFACE && display != null && display != EGL14.EGL_NO_DISPLAY) {
                EGL14.eglDestroySurface(display, target.eglSurface)
            }
            runCatching { target.surfaceOutput.close() }
        }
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

    /**
     * Releases GPU FBOs, textures, and scratch buffers for camera pipelines that are inactive
     * in the current mode (e.g., Bokeh pyramid outside Portrait/Blur, Temporal Denoise outside Night Boost,
     * Matte FBOs outside Green Screen/Portrait, or Tile FBO outside Filter/Effects/Multi-Panel).
     */
    fun trimInactivePipelines(
        keepBokeh: Boolean,
        keepTemporalDenoise: Boolean,
        keepMatte: Boolean,
        keepTileFbo: Boolean
    ) {
        val h = glHandler ?: return
        if (released.get()) return
        h.post {
            if (released.get()) return@post
            val display = eglDisplay
            val ctx = eglContext
            if (display == null || display == EGL14.EGL_NO_DISPLAY || ctx == null || ctx == EGL14.EGL_NO_CONTEXT) {
                return@post
            }
            makeCurrent(pbufferSurface)
            if (!keepBokeh && (bokehFboIds[0] != 0 || bokehFboIds[1] != 0 || bokehTexIds[0] != 0 || bokehTexIds[1] != 0)) {
                if (bokehFboIds[0] != 0 || bokehFboIds[1] != 0) {
                    GLES20.glDeleteFramebuffers(2, bokehFboIds, 0)
                    bokehFboIds[0] = 0; bokehFboIds[1] = 0
                }
                if (bokehTexIds[0] != 0 || bokehTexIds[1] != 0) {
                    GLES20.glDeleteTextures(2, bokehTexIds, 0)
                    bokehTexIds[0] = 0; bokehTexIds[1] = 0
                }
                bokehPyramidReady = false
            }
            if (!keepTemporalDenoise && (temporalFboIds[0] != 0 || temporalFboIds[1] != 0 || temporalTexIds[0] != 0 || temporalTexIds[1] != 0)) {
                if (temporalFboIds[0] != 0 || temporalFboIds[1] != 0) {
                    GLES20.glDeleteFramebuffers(2, temporalFboIds, 0)
                    temporalFboIds[0] = 0; temporalFboIds[1] = 0
                }
                if (temporalTexIds[0] != 0 || temporalTexIds[1] != 0) {
                    GLES20.glDeleteTextures(2, temporalTexIds, 0)
                    temporalTexIds[0] = 0; temporalTexIds[1] = 0
                }
                temporalDenoiseReady = false
                temporalInitialized = false
            }
            if (!keepMatte) {
                if (maskFboIds[0] != 0 || maskFboIds[1] != 0) {
                    GLES20.glDeleteFramebuffers(2, maskFboIds, 0)
                    maskFboIds[0] = 0; maskFboIds[1] = 0
                }
                if (maskTexIds[0] != 0 || maskTexIds[1] != 0) {
                    GLES20.glDeleteTextures(2, maskTexIds, 0)
                    maskTexIds[0] = 0; maskTexIds[1] = 0
                }
                if (bgPlateFboId != 0) {
                    GLES20.glDeleteFramebuffers(1, intArrayOf(bgPlateFboId), 0)
                    bgPlateFboId = 0
                }
                if (bgPlateTexId != 0) {
                    GLES20.glDeleteTextures(1, intArrayOf(bgPlateTexId), 0)
                    bgPlateTexId = 0
                }
                if (aiMaskTexId != 0) {
                    GLES20.glDeleteTextures(1, intArrayOf(aiMaskTexId), 0)
                    aiMaskTexId = 0
                }
                hasBgPlate = false
                maskInitialized = false
                aiMaskUploadedWidth = 0
                aiMaskUploadedHeight = 0
                aiMaskDirectBuf = null
                clearAiPersonMask()
            }
            if (!keepTileFbo) {
                if (tileFboId != 0) {
                    GLES20.glDeleteFramebuffers(1, intArrayOf(tileFboId), 0)
                    tileFboId = 0
                }
                if (tileFboTexId != 0) {
                    GLES20.glDeleteTextures(1, intArrayOf(tileFboTexId), 0)
                    tileFboTexId = 0
                }
                tileFboWidth = 0
                tileFboHeight = 0
                tileReadBuffer = null
                tileByteScratch = null
                tileIntPixels = null
                tileBitmapPool[0] = null
                tileBitmapPool[1] = null
                tileSnapshotCaptured = false
            }
        }
    }

    fun release() {
        tileSamplingEnabled = false
        tileHighResMode = false
        tileCallback = null
        val h = glHandler
        val t = glThread
        if (h == null || t == null) {
            released.set(true)
            return
        }
        released.set(true)
        h.post {
            closeAllOutputSurfaces()
            val display = eglDisplay
            val ctx = eglContext
            if (display != null && display != EGL14.EGL_NO_DISPLAY && ctx != null && ctx != EGL14.EGL_NO_CONTEXT) {
                makeCurrent(pbufferSurface)
                destroyStripSurfaceOnGlThread()
                releaseInputSurfaceResources()
                releaseBgVideoResources()
                cubeLutAtlas.release()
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
                if (fastSnapFboId != 0) {
                    GLES20.glDeleteFramebuffers(1, intArrayOf(fastSnapFboId), 0)
                    fastSnapFboId = 0
                }
                if (fastSnapTexId != 0) {
                    GLES20.glDeleteTextures(1, intArrayOf(fastSnapTexId), 0)
                    fastSnapTexId = 0
                }
                fastSnapWidth = 0
                fastSnapHeight = 0
                fastSnapReadBuffer = null
                fastSnapIntPixels = null
                if (maskFboIds[0] != 0 || maskFboIds[1] != 0) {
                    GLES20.glDeleteFramebuffers(2, maskFboIds, 0)
                    maskFboIds[0] = 0; maskFboIds[1] = 0
                }
                if (maskTexIds[0] != 0 || maskTexIds[1] != 0) {
                    GLES20.glDeleteTextures(2, maskTexIds, 0)
                    maskTexIds[0] = 0; maskTexIds[1] = 0
                }
                if (bokehFboIds[0] != 0 || bokehFboIds[1] != 0) {
                    GLES20.glDeleteFramebuffers(2, bokehFboIds, 0)
                    bokehFboIds[0] = 0; bokehFboIds[1] = 0
                }
                if (bokehTexIds[0] != 0 || bokehTexIds[1] != 0) {
                    GLES20.glDeleteTextures(2, bokehTexIds, 0)
                    bokehTexIds[0] = 0; bokehTexIds[1] = 0
                }
                if (temporalFboIds[0] != 0 || temporalFboIds[1] != 0) {
                    GLES20.glDeleteFramebuffers(2, temporalFboIds, 0)
                    temporalFboIds[0] = 0; temporalFboIds[1] = 0
                }
                if (temporalTexIds[0] != 0 || temporalTexIds[1] != 0) {
                    GLES20.glDeleteTextures(2, temporalTexIds, 0)
                    temporalTexIds[0] = 0; temporalTexIds[1] = 0
                }
                bokehPyramidReady = false
                temporalDenoiseReady = false
                temporalInitialized = false
                maskInitialized = false
                if (bgPlateFboId != 0) {
                    GLES20.glDeleteFramebuffers(1, intArrayOf(bgPlateFboId), 0)
                    bgPlateFboId = 0
                }
                if (bgPlateTexId != 0) {
                    GLES20.glDeleteTextures(1, intArrayOf(bgPlateTexId), 0)
                    bgPlateTexId = 0
                }
                if (aiMaskTexId != 0) {
                    GLES20.glDeleteTextures(1, intArrayOf(aiMaskTexId), 0)
                    aiMaskTexId = 0
                }
                if (lut3dTexId != 0) {
                    GLES20.glDeleteTextures(1, intArrayOf(lut3dTexId), 0)
                    lut3dTexId = 0
                }
                if (dummy2dTexId != 0) {
                    GLES20.glDeleteTextures(1, intArrayOf(dummy2dTexId), 0)
                    dummy2dTexId = 0
                }
                hasLut3d = false
                activeLutAtlasSlot = 0
                aiMaskUploadedWidth = 0
                aiMaskUploadedHeight = 0
                aiMaskDirectBuf = null
                clearAiPersonMask()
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
                if (kawaseDownProgram != 0) {
                    GLES20.glDeleteProgram(kawaseDownProgram)
                    kawaseDownProgram = 0
                }
                if (kawaseBlurProgram != 0) {
                    GLES20.glDeleteProgram(kawaseBlurProgram)
                    kawaseBlurProgram = 0
                }
                if (temporalDenoiseProgram != 0) {
                    GLES20.glDeleteProgram(temporalDenoiseProgram)
                    temporalDenoiseProgram = 0
                }
                if (stripProgram != 0) {
                    GLES20.glDeleteProgram(stripProgram)
                    stripProgram = 0
                }
                if (photoProgram != 0) {
                    GLES20.glDeleteProgram(photoProgram)
                    photoProgram = 0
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
            tileFboWidth = 0
            tileFboHeight = 0
            tileReadBuffer = null
            tileByteScratch = null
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
