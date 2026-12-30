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

        internal fun matteShaderSourceForTest(): String = CameraLiveShaders.MATTE_FRAGMENT_SHADER
        internal fun unifiedShaderSourceForTest(): String = CameraLiveShaders.UNIFIED_FRAGMENT_SHADER
        internal fun kawaseDownsampleShaderSourceForTest(): String = CameraLiveShaders.KAWASE_DOWNSAMPLE_FRAGMENT_SHADER
        internal fun kawaseBlurShaderSourceForTest(): String = CameraLiveShaders.KAWASE_BLUR_FRAGMENT_SHADER
        internal fun temporalDenoiseShaderSourceForTest(): String = CameraLiveShaders.TEMPORAL_DENOISE_FRAGMENT_SHADER
        internal fun photoShaderSourceForTest(): String = CameraLiveShaders.PHOTO_2D_FRAGMENT_SHADER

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
         * matching the exact thresholds in [CameraLiveShaders.UNIFIED_FRAGMENT_SHADER].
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

        // GLSL shaders live in CameraLiveShaders.kt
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
                    photoProgram = linkProgram(CameraLiveShaders.PHOTO_VERTEX_SHADER, CameraLiveShaders.PHOTO_2D_FRAGMENT_SHADER)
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

        passthroughProgram = linkProgram(CameraLiveShaders.VERTEX_SHADER, CameraLiveShaders.PASSTHROUGH_FRAGMENT_SHADER)
        unifiedProgram = linkProgram(CameraLiveShaders.VERTEX_SHADER, CameraLiveShaders.UNIFIED_FRAGMENT_SHADER)
        matteProgram = linkProgram(CameraLiveShaders.VERTEX_SHADER, CameraLiveShaders.MATTE_FRAGMENT_SHADER)
        kawaseDownProgram = linkProgram(CameraLiveShaders.VERTEX_SHADER, CameraLiveShaders.KAWASE_DOWNSAMPLE_FRAGMENT_SHADER)
        kawaseBlurProgram = linkProgram(CameraLiveShaders.VERTEX_SHADER, CameraLiveShaders.KAWASE_BLUR_FRAGMENT_SHADER)
        temporalDenoiseProgram = linkProgram(CameraLiveShaders.VERTEX_SHADER, CameraLiveShaders.TEMPORAL_DENOISE_FRAGMENT_SHADER)
        stripProgram = linkProgram(CameraLiveShaders.VERTEX_SHADER, CameraLiveShaders.LUT_STRIP_FRAGMENT_SHADER)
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
