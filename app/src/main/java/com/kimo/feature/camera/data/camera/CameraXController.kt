package com.kimo.feature.camera.data.camera

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import android.os.Build
import android.os.SystemClock
import android.util.Range
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.CaptureRequestOptions
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import androidx.camera.core.Camera
import androidx.camera.core.CameraInfo
import androidx.camera.core.CameraSelector
import androidx.camera.core.DynamicRange
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.ZoomState
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.extensions.ExtensionMode
import androidx.camera.extensions.ExtensionsManager
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.Observer
import com.kimo.feature.camera.domain.model.CameraCapabilities
import com.kimo.feature.camera.domain.model.CameraCaptureMode
import com.kimo.feature.camera.domain.model.CameraColorMode
import com.kimo.feature.camera.domain.model.CameraFlashMode
import com.kimo.feature.camera.domain.model.CameraLensFacing
import com.kimo.feature.camera.domain.model.CameraQualityConfig
import com.kimo.feature.camera.domain.model.CameraResolution
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import android.graphics.Matrix
import android.util.Size as AndroidSize

/**
 * High-performance CameraX 1.5 controller engineered for flagship capture quality and 60/120fps responsiveness:
 * - High-resolution Preview + ImageCapture ResolutionSelector & ViewPort-aligned UseCaseGroup (WYSIWYG framing).
 * - Hardware Preview Stabilization + Optical Image Stabilization + Video Stabilization when supported.
 * - High-bitrate VideoCapture Recorder + Maximize-Quality 96% JPEG ImageCapture.
 * - Exact hardware FPS range selection from CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES.
 * - Lock-free cached zoom bounds for instantaneous 120Hz pinch & radial dial zooming.
 * - Clean observer lifecycle with zero leaked zoomState observers across lens switches.
 */
/**
 * Real-time hardware Camera2 DSLR telemetry streamed directly from [TotalCaptureResult]
 * for live Portrait/Pro exposure readout and hardware-synced face depth tracking.
 */
data class HardwareDslrTelemetry(
    val iso: Int = 0,
    val exposureTimeNs: Long = 0L,
    val physicalAperture: Float = 0f,
    val focusDistanceDiopters: Float = 0f,
    val afLocked: Boolean = false,
    val faceCount: Int = 0
) {
    val hasLiveReadings: Boolean
        get() = iso > 0 || exposureTimeNs > 0L || physicalAperture > 0f

    fun formattedShutterSpeed(): String {
        if (exposureTimeNs <= 0L) return ""
        val sec = exposureTimeNs / 1_000_000_000.0
        return if (sec >= 0.5) {
            String.format(java.util.Locale.US, "%.1fs", sec)
        } else {
            val denom = (1.0 / sec).toInt().coerceIn(2, 8000)
            "1/${denom}s"
        }
    }
}

class CameraXController(
    private val context: Context
) {
    private val mainExecutor = ContextCompat.getMainExecutor(context)

    private var cameraProvider: ProcessCameraProvider? = null
    private var extensionsManager: ExtensionsManager? = null
    private var camera: Camera? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var imageCapture: ImageCapture? = null
    private var imageAnalysis: ImageAnalysis? = null
    private var activeRecording: Recording? = null
    private val analysisExecutor = Executors.newSingleThreadExecutor()

    @Volatile
    var liveGlProcessor: com.kimo.feature.camera.effects.CameraLiveGlSurfaceProcessor =
        com.kimo.feature.camera.effects.CameraLiveGlSurfaceProcessor()
        private set

    @Volatile
    var isGlPreviewEffectActive: Boolean = false
        private set

    @Volatile
    private var glEffectDisabledForSession: Boolean = false

    @Volatile
    private var analysisCallback: ((Bitmap) -> Unit)? = null

    private var zoomObserver: Observer<ZoomState>? = null
    private var observedCameraInfo: CameraInfo? = null

    @Volatile
    private var cachedMinZoom: Float = 1.0f

    @Volatile
    private var cachedMaxZoom: Float = 4.0f

    @Volatile
    private var physicalUltraWideCameraId: String? = null

    @Volatile
    private var mainBackLogicalMinZoom: Float = 1.0f

    @Volatile
    private var activeUsingPhysicalUltraWide: Boolean = false

    private var lastBindRequest: BindRequest? = null

    private data class BindRequest(
        val lifecycleOwner: LifecycleOwner,
        val previewView: PreviewView,
        val lensFacing: CameraLensFacing,
        val qualityConfig: CameraQualityConfig,
        val flashMode: CameraFlashMode,
        val captureMode: CameraCaptureMode,
        val enableFrameAnalysis: Boolean,
        val onAnalysisFrame: ((Bitmap) -> Unit)?,
        val onCapabilitiesReady: (CameraCapabilities) -> Unit,
        val onZoomChanged: (Float) -> Unit,
        val onGlProcessorActiveChanged: (Boolean) -> Unit,
        val onReady: () -> Unit,
        val onError: (String) -> Unit
    )

    private var isInitializing = false
    private var lastBindSignature: String? = null
    private var pendingRebind: (() -> Unit)? = null

    private val _dslrTelemetry = MutableStateFlow(HardwareDslrTelemetry())
    val dslrTelemetry: StateFlow<HardwareDslrTelemetry> = _dslrTelemetry.asStateFlow()

    @Volatile
    private var lastTelemetryEmitMs: Long = 0L

    @Volatile
    private var smoothedFaceX: Float = 0.5f

    @Volatile
    private var smoothedFaceY: Float = 0.60f

    @Volatile
    private var smoothedFaceRx: Float = 0.16f

    @Volatile
    private var smoothedFaceRy: Float = 0.20f

    @Volatile
    private var lastFaceSeenMs: Long = 0L

    /**
     * Groups capture modes by actual CameraX hardware session requirements so switching between
     * VIDEO, PHOTO, and PORTRAIT happens instantaneously with zero camera unbind/rebind flicker.
     */
    internal fun hardwareSessionGroup(captureMode: CameraCaptureMode): String = when (captureMode) {
        CameraCaptureMode.SLOW_MO -> "SLOW_MO"
        CameraCaptureMode.ACTION -> "ACTION"
        CameraCaptureMode.VIDEO, CameraCaptureMode.PHOTO, CameraCaptureMode.PORTRAIT -> "STANDARD"
    }

    fun bindCamera(
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        lensFacing: CameraLensFacing,
        qualityConfig: CameraQualityConfig,
        flashMode: CameraFlashMode,
        captureMode: CameraCaptureMode = CameraCaptureMode.VIDEO,
        enableFrameAnalysis: Boolean = false,
        onAnalysisFrame: ((Bitmap) -> Unit)? = null,
        onCapabilitiesReady: (CameraCapabilities) -> Unit,
        onZoomChanged: (Float) -> Unit,
        onGlProcessorActiveChanged: (Boolean) -> Unit = {},
        onReady: () -> Unit,
        onError: (String) -> Unit
    ) {
        if (lensFacing != CameraLensFacing.BACK) {
            activeUsingPhysicalUltraWide = false
        }
        analysisCallback = if (enableFrameAnalysis) onAnalysisFrame else null
        lastBindRequest = BindRequest(
            lifecycleOwner = lifecycleOwner,
            previewView = previewView,
            lensFacing = lensFacing,
            qualityConfig = qualityConfig,
            flashMode = flashMode,
            captureMode = captureMode,
            enableFrameAnalysis = enableFrameAnalysis,
            onAnalysisFrame = onAnalysisFrame,
            onCapabilitiesReady = onCapabilitiesReady,
            onZoomChanged = onZoomChanged,
            onGlProcessorActiveChanged = onGlProcessorActiveChanged,
            onReady = onReady,
            onError = onError
        )
        val previewIdentity = System.identityHashCode(previewView)
        val uwFlag = if (activeUsingPhysicalUltraWide && lensFacing == CameraLensFacing.BACK) "UW" else "MAIN"
        val analysisFlag = if (enableFrameAnalysis) "AN1" else "AN0"
        val sessionGroup = hardwareSessionGroup(captureMode)
        val signature = "$previewIdentity|${lensFacing.name}|$uwFlag|$analysisFlag|$sessionGroup|${qualityConfig.resolution.name}|${qualityConfig.fps}|${qualityConfig.colorMode.name}|${qualityConfig.videoStabilizationEnabled}"
        if (cameraProvider != null && lastBindSignature == signature && camera != null) {
            applyFlashMode(flashMode, lensFacing)
            syncCaptureModeHardwareProfile(captureMode)
            onGlProcessorActiveChanged(isGlPreviewEffectActive)
            onReady()
            return
        }
        if (isInitializing) {
            // Queue latest request so rapid lens flip or quality change is never dropped
            pendingRebind = {
                bindCamera(
                    lifecycleOwner = lifecycleOwner,
                    previewView = previewView,
                    lensFacing = lensFacing,
                    qualityConfig = qualityConfig,
                    flashMode = flashMode,
                    captureMode = captureMode,
                    enableFrameAnalysis = enableFrameAnalysis,
                    onAnalysisFrame = onAnalysisFrame,
                    onCapabilitiesReady = onCapabilitiesReady,
                    onZoomChanged = onZoomChanged,
                    onGlProcessorActiveChanged = onGlProcessorActiveChanged,
                    onReady = onReady,
                    onError = onError
                )
            }
            return
        }
        isInitializing = true
        pendingRebind = null

        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            isInitializing = false
            val provider = runCatching { future.get() }.getOrElse { err ->
                onError("Camera provider failed: ${err.localizedMessage ?: "unavailable"}")
                return@addListener
            }
            cameraProvider = provider

            val hasBack = runCatching { provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) }.getOrDefault(false)
            val hasFront = runCatching { provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) }.getOrDefault(false)
            if (!hasBack && !hasFront) {
                onError("No camera hardware detected on this device.")
                return@addListener
            }

            val detectedUltraWideId = if (lensFacing == CameraLensFacing.BACK && hasBack) {
                detectPhysicalRearUltraWideCameraId(provider)
            } else null
            physicalUltraWideCameraId = detectedUltraWideId

            val baseSelector = when {
                lensFacing == CameraLensFacing.FRONT && hasFront -> CameraSelector.DEFAULT_FRONT_CAMERA
                lensFacing == CameraLensFacing.BACK && hasBack && activeUsingPhysicalUltraWide && detectedUltraWideId != null ->
                    buildPhysicalCameraSelector(detectedUltraWideId)
                lensFacing == CameraLensFacing.BACK && hasBack -> CameraSelector.DEFAULT_BACK_CAMERA
                hasBack -> CameraSelector.DEFAULT_BACK_CAMERA
                else -> CameraSelector.DEFAULT_FRONT_CAMERA
            }

            if (extensionsManager == null) {
                runCatching {
                    val extFuture = ExtensionsManager.getInstanceAsync(context, provider)
                    extFuture.addListener({
                        extensionsManager = runCatching { extFuture.get() }.getOrNull()
                    }, mainExecutor)
                }
            }

            val extMgr = extensionsManager
            val hdrExtensionAvailable = extMgr?.let {
                runCatching { it.isExtensionAvailable(baseSelector, ExtensionMode.HDR) }.getOrDefault(false)
            } ?: false
            val nightExtensionAvailable = extMgr?.let {
                runCatching { it.isExtensionAvailable(baseSelector, ExtensionMode.NIGHT) }.getOrDefault(false)
            } ?: false
            val selector = when {
                extMgr != null && qualityConfig.colorMode == CameraColorMode.HDR && hdrExtensionAvailable ->
                    runCatching { extMgr.getExtensionEnabledCameraSelector(baseSelector, ExtensionMode.HDR) }.getOrDefault(baseSelector)
                extMgr != null && nightExtensionAvailable && qualityConfig.colorMode == CameraColorMode.SDR ->
                    baseSelector
                else -> baseSelector
            }

            val mainBackInfo = if (lensFacing == CameraLensFacing.BACK && hasBack) {
                runCatching { provider.getCameraInfo(CameraSelector.DEFAULT_BACK_CAMERA) }.getOrNull()
            } else null
            val cameraInfo = runCatching { provider.getCameraInfo(baseSelector) }.getOrNull()
            val caps = queryCapabilities(
                cameraInfo = mainBackInfo ?: cameraInfo,
                hasBack = hasBack,
                hasFront = hasFront,
                hasSeparatePhysicalUltraWide = detectedUltraWideId != null && lensFacing == CameraLensFacing.BACK
            )
            mainBackLogicalMinZoom = (mainBackInfo?.zoomState?.value?.minZoomRatio ?: caps.minZoomRatio).coerceAtLeast(0.1f)
            cachedMinZoom = caps.minZoomRatio
            cachedMaxZoom = caps.maxZoomRatio
            onCapabilitiesReady(caps)

            val resolvedResolution = if (qualityConfig.resolution in caps.supportedResolutions) {
                qualityConfig.resolution
            } else {
                caps.supportedResolutions.lastOrNull() ?: CameraResolution.FHD_1080P
            }

            val targetQuality = when (resolvedResolution) {
                CameraResolution.UHD_8K -> Quality.HIGHEST
                CameraResolution.UHD_4K -> Quality.UHD
                CameraResolution.QHD_1440P -> Quality.UHD
                CameraResolution.FHD_1080P -> Quality.FHD
                CameraResolution.HD_720P -> Quality.HD
            }
            val qualitySelector = QualitySelector.fromOrderedList(
                listOf(targetQuality, Quality.UHD, Quality.FHD, Quality.HD, Quality.SD),
                FallbackStrategy.lowerQualityOrHigherThan(Quality.SD)
            )

            val useHdr = qualityConfig.colorMode == CameraColorMode.HDR && caps.supportsHdr && captureMode != CameraCaptureMode.SLOW_MO
            val targetFps = when {
                captureMode == CameraCaptureMode.SLOW_MO -> qualityConfig.fps.coerceAtLeast(30)
                qualityConfig.fps in caps.supportedFps -> qualityConfig.fps
                else -> 30
            }
            val preferLockedHighFps = captureMode == CameraCaptureMode.SLOW_MO || targetFps >= 60
            val bestFpsRange = pickBestHardwareFpsRange(
                cameraInfo = cameraInfo,
                targetFps = targetFps,
                preferHighSpeed = captureMode == CameraCaptureMode.SLOW_MO,
                preferLockedFps = preferLockedHighFps
            )
            val supportsPreviewStab = runCatching {
                cameraInfo?.let { Preview.getPreviewCapabilities(it).isStabilizationSupported } ?: false
            }.getOrDefault(false)

            // Crisp native Full-HD 16:9 preview (1920x1080) matches tall modern viewfinders cleanly
            // without 4:3 horizontal crop softness while staying zero-copy fast on mid-range GPUs.
            val previewResSelector = ResolutionSelector.Builder()
                .setAspectRatioStrategy(AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY)
                .setResolutionStrategy(
                    ResolutionStrategy(
                        AndroidSize(1920, 1080),
                        ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                    )
                )
                .build()

            // Full physical sensor readout strictly for high-resolution still ImageCapture
            val highResSelector = ResolutionSelector.Builder()
                .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                .setResolutionStrategy(ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY)
                .build()

            val previewBuilder = Preview.Builder()
                .setResolutionSelector(previewResSelector)
                .setTargetFrameRate(bestFpsRange)
            if (useHdr) {
                previewBuilder.setDynamicRange(DynamicRange.HLG_10_BIT)
            }
            val wantsStab = (qualityConfig.videoStabilizationEnabled || captureMode == CameraCaptureMode.ACTION) && targetFps < 120
            if (wantsStab && supportsPreviewStab) {
                previewBuilder.setPreviewStabilizationEnabled(true)
            }
            applyCamera2ProTuning(
                previewBuilder = previewBuilder,
                cameraInfo = cameraInfo,
                fpsRange = bestFpsRange,
                enableStabilization = wantsStab,
                captureMode = captureMode,
                lensFacing = lensFacing
            )
            val preview = previewBuilder.build().apply {
                surfaceProvider = previewView.surfaceProvider
            }

            val targetBitrateBps = computeTargetVideoBitrateBps(resolvedResolution, targetFps, useHdr)
            val recorder = Recorder.Builder()
                .setQualitySelector(qualitySelector)
                .setTargetVideoEncodingBitRate(targetBitrateBps)
                .build()

            val videoCaptureBuilder = VideoCapture.Builder(recorder)
                .setTargetFrameRate(bestFpsRange)
            if (useHdr) {
                videoCaptureBuilder.setDynamicRange(DynamicRange.HLG_10_BIT)
            }
            if (qualityConfig.videoStabilizationEnabled && caps.supportsVideoStabilization) {
                videoCaptureBuilder.setVideoStabilizationEnabled(true)
            }
            val boundVideoCapture = videoCaptureBuilder.build()

            val imageCaptureMode = if (runCatching { cameraInfo?.isZslSupported == true }.getOrDefault(false)) {
                ImageCapture.CAPTURE_MODE_ZERO_SHUTTER_LAG
            } else {
                ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY
            }
            val imageCaptureBuilder = ImageCapture.Builder()
                .setCaptureMode(imageCaptureMode)
                .setJpegQuality(96)
                .setResolutionSelector(highResSelector)
            applyImageCaptureQualityTuning(imageCaptureBuilder)
            val boundImageCapture = imageCaptureBuilder.build()

            val boundAnalysis = if (enableFrameAnalysis) {
                val analysisResSelector = ResolutionSelector.Builder()
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            AndroidSize(320, 240),
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                        )
                    )
                    .build()
                ImageAnalysis.Builder()
                    .setResolutionSelector(analysisResSelector)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                    .build()
                    .apply {
                        val isFrontLens = lensFacing == CameraLensFacing.FRONT
                        setAnalyzer(analysisExecutor) { imageProxy ->
                            try {
                                val cb = analysisCallback
                                if (cb != null) {
                                    val rawBmp = imageProxy.toBitmap()
                                    val rot = imageProxy.imageInfo.rotationDegrees
                                    val oriented = if (rot != 0 || isFrontLens) {
                                        val m = Matrix().apply {
                                            if (rot != 0) postRotate(rot.toFloat())
                                            if (isFrontLens) postScale(-1f, 1f)
                                        }
                                        Bitmap.createBitmap(rawBmp, 0, 0, rawBmp.width, rawBmp.height, m, true).also {
                                            if (it !== rawBmp && !rawBmp.isRecycled) rawBmp.recycle()
                                        }
                                    } else {
                                        rawBmp
                                    }
                                    cb(oriented)
                                }
                            } catch (_: Throwable) {
                                // Drop transient frame errors smoothly
                            } finally {
                                imageProxy.close()
                            }
                        }
                    }
            } else null

            try {
                detachZoomObserver()
                provider.unbindAll()

                val viewPort = previewView.viewPort
                var glEffectBound = false
                var activeVideoCapture: VideoCapture<Recorder>? = boundVideoCapture
                var activeImageCapture: ImageCapture? = boundImageCapture
                var activeAnalysis: ImageAnalysis? = boundAnalysis

                val primaryUseCases = buildList {
                    add(preview)
                    add(boundVideoCapture)
                    if (boundAnalysis != null) {
                        add(boundAnalysis)
                    } else {
                        add(boundImageCapture)
                    }
                }

                // Helper to create a clean SDR Preview & VideoCapture with NO HLG_10_BIT / NO ViewPort / NO StreamSharing
                // so CameraX never instantiates DefaultSurfaceProcessor (OpenGlRenderer -> eglCreateContext) on constrained GPUs/emulators.
                fun buildDirectSdrPreview(): Preview {
                    previewView.implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                    return Preview.Builder()
                        .setResolutionSelector(previewResSelector)
                        .build()
                        .apply {
                            surfaceProvider = previewView.surfaceProvider
                        }
                }

                fun buildDirectSdrVideoCapture(): VideoCapture<Recorder> {
                    val plainRecorder = Recorder.Builder()
                        .setQualitySelector(qualitySelector)
                        .build()
                    return VideoCapture.Builder(plainRecorder).build()
                }

                val tier1Camera = if (!glEffectDisabledForSession) {
                    runCatching {
                        // Tier 1: zero-copy OpenGL ES 2.0 SurfaceProcessor directly into hardware SurfaceView
                        previewView.implementationMode = PreviewView.ImplementationMode.PERFORMANCE
                        preview.surfaceProvider = previewView.surfaceProvider
                        val glEffect = liveGlProcessor.createCameraEffect {
                            if (!glEffectDisabledForSession) {
                                glEffectDisabledForSession = true
                                isGlPreviewEffectActive = false
                                val failedProc = liveGlProcessor
                                liveGlProcessor = com.kimo.feature.camera.effects.CameraLiveGlSurfaceProcessor()
                                failedProc.release()
                                mainExecutor.execute {
                                    onGlProcessorActiveChanged(false)
                                    val req = lastBindRequest
                                    if (req != null) {
                                        lastBindSignature = null
                                        bindCamera(
                                            lifecycleOwner = req.lifecycleOwner,
                                            previewView = req.previewView,
                                            lensFacing = req.lensFacing,
                                            qualityConfig = req.qualityConfig,
                                            flashMode = req.flashMode,
                                            captureMode = req.captureMode,
                                            enableFrameAnalysis = req.enableFrameAnalysis,
                                            onAnalysisFrame = req.onAnalysisFrame,
                                            onCapabilitiesReady = req.onCapabilitiesReady,
                                            onZoomChanged = req.onZoomChanged,
                                            onGlProcessorActiveChanged = req.onGlProcessorActiveChanged,
                                            onReady = req.onReady,
                                            onError = req.onError
                                        )
                                    }
                                }
                            }
                        }
                        val gb = UseCaseGroup.Builder()
                        if (viewPort != null) gb.setViewPort(viewPort)
                        primaryUseCases.forEach { gb.addUseCase(it) }
                        gb.addEffect(glEffect)
                        provider.bindToLifecycle(lifecycleOwner, selector, gb.build()).also {
                            glEffectBound = true
                        }
                    }.getOrNull()
                } else {
                    null
                }

                val boundCamera = tier1Camera ?: run {
                        // Tier 1 unavailable or failed (e.g. StreamSharing / EGL 0x3003): release GL processor first
                        // so zero extra EGL contexts compete with CameraX or hardware surfaces.
                        glEffectDisabledForSession = true
                        val failedProc = liveGlProcessor
                        liveGlProcessor = com.kimo.feature.camera.effects.CameraLiveGlSurfaceProcessor()
                        failedProc.release()
                        provider.unbindAll()

                        // Tier 2: 3 use cases without CameraEffect (with ViewPort)
                        runCatching {
                            previewView.implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                            preview.surfaceProvider = previewView.surfaceProvider
                            activeVideoCapture = boundVideoCapture
                            activeImageCapture = boundImageCapture
                            activeAnalysis = null
                            if (viewPort != null) {
                                val baseGroup = UseCaseGroup.Builder()
                                    .addUseCase(preview)
                                    .addUseCase(boundVideoCapture)
                                    .addUseCase(boundImageCapture)
                                    .setViewPort(viewPort)
                                    .build()
                                provider.bindToLifecycle(lifecycleOwner, baseSelector, baseGroup)
                            } else {
                                provider.bindToLifecycle(
                                    lifecycleOwner,
                                    baseSelector,
                                    preview,
                                    boundVideoCapture,
                                    boundImageCapture
                                )
                            }
                        }.getOrElse {
                            // Tier 3: Direct SDR Preview + VideoCapture + ImageCapture WITHOUT ViewPort
                            // (bypasses CameraX VideoCapture/StreamSharing DefaultSurfaceProcessor eglCreateContext)
                            provider.unbindAll()
                            val directPreview = buildDirectSdrPreview()
                            val directVideo = buildDirectSdrVideoCapture()
                            runCatching {
                                activeVideoCapture = directVideo
                                activeImageCapture = boundImageCapture
                                activeAnalysis = null
                                provider.bindToLifecycle(
                                    lifecycleOwner,
                                    baseSelector,
                                    directPreview,
                                    directVideo,
                                    boundImageCapture
                                )
                            }.getOrElse {
                                // Tier 4: Pure 2-stream direct hardware SDR Preview + VideoCapture
                                // (mathematically zero StreamSharing and zero DefaultSurfaceProcessor EGL contexts)
                                provider.unbindAll()
                                val directPreview2 = buildDirectSdrPreview()
                                val directVideo2 = buildDirectSdrVideoCapture()
                                runCatching {
                                    activeVideoCapture = directVideo2
                                    activeImageCapture = null
                                    activeAnalysis = null
                                    provider.bindToLifecycle(
                                        lifecycleOwner,
                                        baseSelector,
                                        directPreview2,
                                        directVideo2
                                    )
                                }.getOrElse {
                                    // Tier 5: Direct SDR Preview + ImageCapture
                                    provider.unbindAll()
                                    val directPreview3 = buildDirectSdrPreview()
                                    runCatching {
                                        activeVideoCapture = null
                                        activeImageCapture = boundImageCapture
                                        activeAnalysis = null
                                        provider.bindToLifecycle(
                                            lifecycleOwner,
                                            baseSelector,
                                            directPreview3,
                                            boundImageCapture
                                        )
                                    }.getOrElse {
                                        // Tier 6: Bare minimum guaranteed viewfinder (Direct SDR Preview only)
                                        provider.unbindAll()
                                        val directPreview4 = buildDirectSdrPreview()
                                        activeVideoCapture = null
                                        activeImageCapture = null
                                        activeAnalysis = null
                                        provider.bindToLifecycle(
                                            lifecycleOwner,
                                            baseSelector,
                                            directPreview4
                                        )
                                    }
                                }
                            }
                        }
                    }

                isGlPreviewEffectActive = glEffectBound
                onGlProcessorActiveChanged(glEffectBound)

                camera = boundCamera
                videoCapture = activeVideoCapture
                imageCapture = activeImageCapture
                imageAnalysis = activeAnalysis
                lastBindSignature = signature
                applyFlashMode(flashMode, lensFacing)
                syncCaptureModeHardwareProfile(captureMode)

                val observer = Observer<ZoomState> { zoomState ->
                    cachedMinZoom = zoomState.minZoomRatio
                    cachedMaxZoom = zoomState.maxZoomRatio
                    onZoomChanged(zoomState.zoomRatio)
                }
                observedCameraInfo = boundCamera.cameraInfo
                zoomObserver = observer
                boundCamera.cameraInfo.zoomState.observe(lifecycleOwner, observer)

                onReady()

                // Execute any newer pending rebind (e.g., user flipped lens rapidly)
                val next = pendingRebind
                pendingRebind = null
                next?.invoke()
            } catch (e: Exception) {
                onError("Could not start camera session: ${e.localizedMessage ?: "hardware busy"}")
            }
        }, mainExecutor)
    }

    private fun detachZoomObserver() {
        val info = observedCameraInfo
        val obs = zoomObserver
        if (info != null && obs != null) {
            runCatching { info.zoomState.removeObserver(obs) }
        }
        observedCameraInfo = null
        zoomObserver = null
    }

    private fun computeTargetVideoBitrateBps(
        resolution: CameraResolution,
        fps: Int,
        useHdr: Boolean
    ): Int {
        val baseMbps = when (resolution) {
            CameraResolution.UHD_8K -> 80.0
            CameraResolution.UHD_4K -> 42.0
            CameraResolution.QHD_1440P -> 24.0
            CameraResolution.FHD_1080P -> 16.0
            CameraResolution.HD_720P -> 9.0
        }
        val fpsFactor = when {
            fps >= 120 -> 1.85
            fps >= 60 -> 1.35
            fps <= 24 -> 0.90
            else -> 1.0
        }
        val hdrFactor = if (useHdr) 1.2 else 1.0
        return (baseMbps * fpsFactor * hdrFactor * 1_000_000.0).toInt()
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun pickBestHardwareFpsRange(
        cameraInfo: CameraInfo?,
        targetFps: Int,
        preferHighSpeed: Boolean = false,
        preferLockedFps: Boolean = false
    ): Range<Int> {
        val c2Info = runCatching { cameraInfo?.let { Camera2CameraInfo.from(it) } }.getOrNull()
        val regularRanges: Array<Range<Int>> = runCatching {
            c2Info?.getCameraCharacteristic(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)
        }.getOrNull() ?: emptyArray()
        val highSpeedRanges: Array<Range<Int>> = if (preferHighSpeed) {
            runCatching {
                c2Info?.getCameraCharacteristic(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
                    ?.highSpeedVideoFpsRanges ?: emptyArray()
            }.getOrDefault(emptyArray())
        } else emptyArray()

        val ranges = (highSpeedRanges.toList() + regularRanges.toList())
        if (ranges.isEmpty()) return Range(if (preferLockedFps) targetFps else minOf(15, targetFps), targetFps)

        if (preferLockedFps) {
            // High-speed / 60+ fps modes prefer locked [targetFps, targetFps] for rock-solid frame pacing
            val exactLocked = ranges.firstOrNull { it.lower == targetFps && it.upper == targetFps }
            if (exactLocked != null) return exactLocked
            val upperMatch = ranges.filter { it.upper == targetFps }.maxByOrNull { it.lower }
            if (upperMatch != null) return upperMatch
        } else {
            // Photo, Portrait, and standard 30fps modes prefer variable AE range (e.g. [12, 30] or [15, 30])
            // so indoor low light can open shutter cleanly instead of cranking ISO grain!
            val variableRange = ranges
                .filter { it.upper == targetFps && it.lower < targetFps }
                .minByOrNull { it.lower }
            if (variableRange != null) return variableRange
            val exactLocked = ranges.firstOrNull { it.lower == targetFps && it.upper == targetFps }
            if (exactLocked != null) return exactLocked
        }

        return ranges
            .filter { it.upper >= targetFps }
            .minByOrNull { it.upper - targetFps }
            ?: Range(15, 30)
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun applyCamera2ProTuning(
        previewBuilder: Preview.Builder,
        cameraInfo: CameraInfo?,
        fpsRange: Range<Int>,
        enableStabilization: Boolean,
        captureMode: CameraCaptureMode,
        lensFacing: CameraLensFacing
    ) {
        runCatching {
            val extender = Camera2Interop.Extender(previewBuilder)
            extender.setCaptureRequestOption(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, fpsRange)
            extender.setCaptureRequestOption(
                CaptureRequest.CONTROL_AF_MODE,
                if (captureMode.isStillCaptureMode) {
                    CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE
                } else {
                    CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO
                }
            )
            extender.setCaptureRequestOption(
                CaptureRequest.CONTROL_AE_ANTIBANDING_MODE,
                CaptureRequest.CONTROL_AE_ANTIBANDING_MODE_AUTO
            )
            extender.setCaptureRequestOption(
                CaptureRequest.CONTROL_AWB_MODE,
                CaptureRequest.CONTROL_AWB_MODE_AUTO
            )

            val c2Info = cameraInfo?.let { runCatching { Camera2CameraInfo.from(it) }.getOrNull() }
            val highSpeedOr60 = fpsRange.upper >= 60

            // Preserve full OEM ISP color science, denoising, local tone mapping, and sharpness!
            // Never force _FAST modes on 30fps/Portrait/Photo as they bypass OEM denoise/color-matrix pipelines.
            val availNr = c2Info?.getCameraCharacteristic(CameraCharacteristics.NOISE_REDUCTION_AVAILABLE_NOISE_REDUCTION_MODES)
            if (!highSpeedOr60 && availNr != null && CaptureRequest.NOISE_REDUCTION_MODE_HIGH_QUALITY in availNr) {
                extender.setCaptureRequestOption(
                    CaptureRequest.NOISE_REDUCTION_MODE,
                    CaptureRequest.NOISE_REDUCTION_MODE_HIGH_QUALITY
                )
            }

            val availEdge = c2Info?.getCameraCharacteristic(CameraCharacteristics.EDGE_AVAILABLE_EDGE_MODES)
            if (!highSpeedOr60 && availEdge != null && CaptureRequest.EDGE_MODE_HIGH_QUALITY in availEdge) {
                extender.setCaptureRequestOption(
                    CaptureRequest.EDGE_MODE,
                    CaptureRequest.EDGE_MODE_HIGH_QUALITY
                )
            }

            val availAberration = c2Info?.getCameraCharacteristic(CameraCharacteristics.COLOR_CORRECTION_AVAILABLE_ABERRATION_MODES)
            if (!highSpeedOr60 && availAberration != null && CaptureRequest.COLOR_CORRECTION_ABERRATION_MODE_HIGH_QUALITY in availAberration) {
                extender.setCaptureRequestOption(
                    CaptureRequest.COLOR_CORRECTION_ABERRATION_MODE,
                    CaptureRequest.COLOR_CORRECTION_ABERRATION_MODE_HIGH_QUALITY
                )
            }

            val availTonemap = c2Info?.getCameraCharacteristic(CameraCharacteristics.TONEMAP_AVAILABLE_TONE_MAP_MODES)
            if (!highSpeedOr60 && availTonemap != null && CaptureRequest.TONEMAP_MODE_HIGH_QUALITY in availTonemap) {
                extender.setCaptureRequestOption(
                    CaptureRequest.TONEMAP_MODE,
                    CaptureRequest.TONEMAP_MODE_HIGH_QUALITY
                )
            }

            // Enable hardware Camera2 Face Detection for live DSLR portrait tracking & face-priority exposure
            val faceModes = c2Info?.getCameraCharacteristic(CameraCharacteristics.STATISTICS_INFO_AVAILABLE_FACE_DETECT_MODES)
            val bestFaceMode = when {
                faceModes != null && CaptureRequest.STATISTICS_FACE_DETECT_MODE_FULL in faceModes ->
                    CaptureRequest.STATISTICS_FACE_DETECT_MODE_FULL
                faceModes != null && CaptureRequest.STATISTICS_FACE_DETECT_MODE_SIMPLE in faceModes ->
                    CaptureRequest.STATISTICS_FACE_DETECT_MODE_SIMPLE
                else -> null
            }
            if (bestFaceMode != null) {
                extender.setCaptureRequestOption(CaptureRequest.STATISTICS_FACE_DETECT_MODE, bestFaceMode)
            }

            // Attach live Camera2 CaptureResult callback for real DSLR exposure telemetry & hardware face UV sync
            val activeArray = c2Info?.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE)
            val sensorOrientation = c2Info?.getCameraCharacteristic(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90
            val isFront = lensFacing == CameraLensFacing.FRONT
            extender.setSessionCaptureCallback(object : CameraCaptureSession.CaptureCallback() {
                override fun onCaptureCompleted(
                    session: CameraCaptureSession,
                    request: CaptureRequest,
                    result: TotalCaptureResult
                ) {
                    val now = SystemClock.uptimeMillis()
                    // 1. Hardware Face Detection -> lock-free 60fps OpenGL portrait anchor sync
                    val faces = result.get(CaptureResult.STATISTICS_FACES)
                    val primaryFace = faces?.maxByOrNull { f ->
                        val b = f.bounds
                        b.width().toLong() * b.height().toLong()
                    }
                    if (primaryFace != null && activeArray != null && activeArray.width() > 0 && activeArray.height() > 0) {
                        val b = primaryFace.bounds
                        val sx = ((b.exactCenterX() - activeArray.left) / activeArray.width().toFloat()).coerceIn(0.05f, 0.95f)
                        val sy = ((b.exactCenterY() - activeArray.top) / activeArray.height().toFloat()).coerceIn(0.05f, 0.95f)
                        val sw = (b.width().toFloat() / activeArray.width().toFloat()).coerceIn(0.08f, 0.72f)
                        val sh = (b.height().toFloat() / activeArray.height().toFloat()).coerceIn(0.08f, 0.72f)

                        // Map sensor normalized coordinates to Portrait display (x: left->right, y: top->bottom)
                        val dispXRaw: Float
                        val dispYTopDown: Float
                        val dispW: Float
                        val dispH: Float
                        when (sensorOrientation) {
                            90 -> {
                                dispXRaw = 1f - sy
                                dispYTopDown = sx
                                dispW = sh
                                dispH = sw
                            }
                            270 -> {
                                dispXRaw = sy
                                dispYTopDown = 1f - sx
                                dispW = sh
                                dispH = sw
                            }
                            180 -> {
                                dispXRaw = 1f - sx
                                dispYTopDown = 1f - sy
                                dispW = sw
                                dispH = sh
                            }
                            else -> {
                                dispXRaw = sx
                                dispYTopDown = sy
                                dispW = sw
                                dispH = sh
                            }
                        }
                        val glX = (if (isFront) 1f - dispXRaw else dispXRaw).coerceIn(0.08f, 0.92f)
                        // OpenGL quad UV Y is bottom-up (0 = bottom, 1 = top)
                        val glY = (1f - dispYTopDown).coerceIn(0.12f, 0.92f)
                        val glRx = (dispW * 0.56f).coerceIn(0.09f, 0.34f)
                        val glRy = (dispH * 0.56f).coerceIn(0.11f, 0.36f)

                        val smoothAlpha = if (now - lastFaceSeenMs > 500L) 0.55f else 0.24f
                        smoothedFaceX += (glX - smoothedFaceX) * smoothAlpha
                        smoothedFaceY += (glY - smoothedFaceY) * smoothAlpha
                        smoothedFaceRx += (glRx - smoothedFaceRx) * smoothAlpha
                        smoothedFaceRy += (glRy - smoothedFaceRy) * smoothAlpha
                        lastFaceSeenMs = now
                        liveGlProcessor.updateHardwarePortraitFace(
                            hasFace = true,
                            centerX = smoothedFaceX,
                            centerY = smoothedFaceY,
                            radiusX = smoothedFaceRx,
                            radiusY = smoothedFaceRy
                        )
                    } else if (now - lastFaceSeenMs > 750L) {
                        liveGlProcessor.updateHardwarePortraitFace(
                            hasFace = false,
                            centerX = 0.5f,
                            centerY = 0.60f,
                            radiusX = 0.16f,
                            radiusY = 0.20f
                        )
                    }

                    // 2. Throttled real hardware DSLR telemetry (~6Hz -> zero UI churn)
                    if (now - lastTelemetryEmitMs >= 165L) {
                        lastTelemetryEmitMs = now
                        val iso = result.get(CaptureResult.SENSOR_SENSITIVITY) ?: 0
                        val expNs = result.get(CaptureResult.SENSOR_EXPOSURE_TIME) ?: 0L
                        val aperture = result.get(CaptureResult.LENS_APERTURE) ?: 0f
                        val focusDist = result.get(CaptureResult.LENS_FOCUS_DISTANCE) ?: 0f
                        val afState = result.get(CaptureResult.CONTROL_AF_STATE)
                        val afLocked = afState == CaptureResult.CONTROL_AF_STATE_FOCUSED_LOCKED ||
                            afState == CaptureResult.CONTROL_AF_STATE_PASSIVE_FOCUSED
                        _dslrTelemetry.value = HardwareDslrTelemetry(
                            iso = iso,
                            exposureTimeNs = expNs,
                            physicalAperture = aperture,
                            focusDistanceDiopters = focusDist,
                            afLocked = afLocked,
                            faceCount = faces?.size ?: 0
                        )
                    }
                }
            })

            if (enableStabilization && c2Info != null) {
                val oisModes = c2Info.getCameraCharacteristic(
                    CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION
                )
                if (oisModes != null && CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_ON in oisModes) {
                    extender.setCaptureRequestOption(
                        CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE,
                        CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_ON
                    )
                }
                val stabModes = c2Info.getCameraCharacteristic(
                    CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    stabModes != null &&
                    CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_PREVIEW_STABILIZATION in stabModes
                ) {
                    extender.setCaptureRequestOption(
                        CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE,
                        CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_PREVIEW_STABILIZATION
                    )
                } else if (stabModes != null && CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_ON in stabModes) {
                    extender.setCaptureRequestOption(
                        CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE,
                        CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_ON
                    )
                }
            }
        }
    }

    /**
     * Dynamically syncs hardware Camera2 AF / Face Detection / Scene priority when switching
     * between Video, Photo, and Portrait modes with ZERO CameraX unbind/rebind flicker.
     */
    @OptIn(ExperimentalCamera2Interop::class)
    fun syncCaptureModeHardwareProfile(captureMode: CameraCaptureMode) {
        val cam = camera ?: return
        runCatching {
            val c2Control = Camera2CameraControl.from(cam.cameraControl)
            val c2Info = Camera2CameraInfo.from(cam.cameraInfo)
            val opts = CaptureRequestOptions.Builder()
            opts.setCaptureRequestOption(
                CaptureRequest.CONTROL_AF_MODE,
                if (captureMode.isStillCaptureMode) {
                    CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE
                } else {
                    CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO
                }
            )
            val faceModes = c2Info.getCameraCharacteristic(CameraCharacteristics.STATISTICS_INFO_AVAILABLE_FACE_DETECT_MODES)
            val bestFaceMode = when {
                faceModes != null && CaptureRequest.STATISTICS_FACE_DETECT_MODE_FULL in faceModes ->
                    CaptureRequest.STATISTICS_FACE_DETECT_MODE_FULL
                faceModes != null && CaptureRequest.STATISTICS_FACE_DETECT_MODE_SIMPLE in faceModes ->
                    CaptureRequest.STATISTICS_FACE_DETECT_MODE_SIMPLE
                else -> null
            }
            if (bestFaceMode != null) {
                opts.setCaptureRequestOption(CaptureRequest.STATISTICS_FACE_DETECT_MODE, bestFaceMode)
            }
            if (captureMode.isPortraitOrStudio) {
                val sceneModes = c2Info.getCameraCharacteristic(CameraCharacteristics.CONTROL_AVAILABLE_SCENE_MODES)
                if (sceneModes != null && CaptureRequest.CONTROL_SCENE_MODE_FACE_PRIORITY in sceneModes) {
                    opts.setCaptureRequestOption(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_USE_SCENE_MODE)
                    opts.setCaptureRequestOption(CaptureRequest.CONTROL_SCENE_MODE, CaptureRequest.CONTROL_SCENE_MODE_FACE_PRIORITY)
                }
            } else {
                opts.setCaptureRequestOption(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO)
            }
            c2Control.addCaptureRequestOptions(opts.build())
        }
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun applyImageCaptureQualityTuning(imageCaptureBuilder: ImageCapture.Builder) {
        runCatching {
            val extender = Camera2Interop.Extender(imageCaptureBuilder)
            extender.setCaptureRequestOption(
                CaptureRequest.NOISE_REDUCTION_MODE,
                CaptureRequest.NOISE_REDUCTION_MODE_HIGH_QUALITY
            )
            extender.setCaptureRequestOption(
                CaptureRequest.EDGE_MODE,
                CaptureRequest.EDGE_MODE_HIGH_QUALITY
            )
            extender.setCaptureRequestOption(
                CaptureRequest.COLOR_CORRECTION_ABERRATION_MODE,
                CaptureRequest.COLOR_CORRECTION_ABERRATION_MODE_HIGH_QUALITY
            )
        }
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun detectPhysicalRearUltraWideCameraId(provider: ProcessCameraProvider): String? {
        return runCatching {
            val defaultBack = runCatching { provider.getCameraInfo(CameraSelector.DEFAULT_BACK_CAMERA) }.getOrNull()
            val defaultLogicalMin = defaultBack?.zoomState?.value?.minZoomRatio ?: 1.0f
            // If logical multi-camera already exposes < 0.85x zoom natively, CameraX auto-shifts lenses seamlessly!
            if (defaultLogicalMin < 0.85f) return@runCatching null

            val defaultId = defaultBack?.let { runCatching { Camera2CameraInfo.from(it).cameraId }.getOrNull() }
            val defaultFocal = defaultBack?.let { info ->
                runCatching {
                    Camera2CameraInfo.from(info)
                        .getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
                        ?.minOrNull()
                }.getOrNull()
            } ?: 4.2f

            var widestId: String? = null
            var widestFocal = defaultFocal
            for (info in provider.availableCameraInfos) {
                val c2 = runCatching { Camera2CameraInfo.from(info) }.getOrNull() ?: continue
                val facing = c2.getCameraCharacteristic(CameraCharacteristics.LENS_FACING)
                if (facing != CameraCharacteristics.LENS_FACING_BACK) continue
                if (c2.cameraId == defaultId) continue
                val minFocal = c2.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
                    ?.filter { it > 0f }
                    ?.minOrNull() ?: continue
                if (minFocal < widestFocal * 0.78f) {
                    widestFocal = minFocal
                    widestId = c2.cameraId
                }
            }
            widestId
        }.getOrNull()
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun buildPhysicalCameraSelector(cameraId: String): CameraSelector {
        return CameraSelector.Builder()
            .addCameraFilter { infos ->
                infos.filter { info ->
                    runCatching { Camera2CameraInfo.from(info).cameraId == cameraId }.getOrDefault(false)
                }
            }
            .build()
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun queryCapabilities(
        cameraInfo: CameraInfo?,
        hasBack: Boolean,
        hasFront: Boolean,
        hasSeparatePhysicalUltraWide: Boolean = false
    ): CameraCapabilities {
        if (cameraInfo == null) {
            return CameraCapabilities(hasBackCamera = hasBack, hasFrontCamera = hasFront)
        }
        val zoomState = cameraInfo.zoomState.value
        val logicalMinZoom = (zoomState?.minZoomRatio ?: 1.0f).coerceAtLeast(0.1f)
        val hasUltraWide = logicalMinZoom < 0.88f || hasSeparatePhysicalUltraWide
        val minZoom = if (hasUltraWide) minOf(logicalMinZoom, 0.5f) else logicalMinZoom
        val maxZoom = (zoomState?.maxZoomRatio ?: 4.0f).coerceAtLeast(minZoom)

        val videoCaps = Recorder.getVideoCapabilities(cameraInfo)
        val supportedQualities = runCatching {
            videoCaps.getSupportedQualities(DynamicRange.SDR)
        }.getOrDefault(listOf(Quality.HD, Quality.FHD))

        val c2Info = runCatching { Camera2CameraInfo.from(cameraInfo) }.getOrNull()
        val focalLengths = runCatching {
            c2Info?.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.toList()
        }.getOrNull().orEmpty().filter { it > 0f }.sorted()
        val physicalOpticalRatios = if (focalLengths.size >= 2) {
            val baseFocal = focalLengths.first()
            val ratios = focalLengths.map { (it / baseFocal) * minZoom }
            buildList {
                if (minZoom < 0.92f) add(minZoom)
                add(1.0f)
                addAll(ratios.filter { it in minZoom..maxZoom })
            }.distinct()
        } else if (hasUltraWide) {
            listOf(minZoom, 1.0f)
        } else {
            emptyList()
        }
        val zoomStops = CameraCapabilities.buildZoomStops(
            minZoom = minZoom,
            maxZoom = maxZoom,
            physicalOpticalRatios = physicalOpticalRatios,
            forceIncludeUltraWideStop = hasUltraWide
        )

        val streamMap = runCatching {
            c2Info?.getCameraCharacteristic(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
        }.getOrNull()
        val outputSizes = runCatching {
            streamMap?.getOutputSizes(android.media.MediaRecorder::class.java)?.toList() ?: emptyList()
        }.getOrDefault(emptyList())
        val maxSensorShortEdge = outputSizes.maxOfOrNull { minOf(it.width, it.height) } ?: 1080
        val maxSensorLongEdge = outputSizes.maxOfOrNull { maxOf(it.width, it.height) } ?: 1920

        val supportedResolutions = buildList {
            if (Quality.HD in supportedQualities || maxSensorShortEdge >= 720) add(CameraResolution.HD_720P)
            if (Quality.FHD in supportedQualities || maxSensorShortEdge >= 1080) add(CameraResolution.FHD_1080P)
            if (Quality.UHD in supportedQualities || maxSensorShortEdge >= 1440) {
                add(CameraResolution.QHD_1440P)
                if (Quality.UHD in supportedQualities || maxSensorShortEdge >= 2160) {
                    add(CameraResolution.UHD_4K)
                }
            }
            if (maxSensorShortEdge >= 4320 || maxSensorLongEdge >= 7680) {
                add(CameraResolution.UHD_8K)
            }
        }.distinct().ifEmpty { listOf(CameraResolution.HD_720P, CameraResolution.FHD_1080P) }

        val supportedDynamicRanges = runCatching {
            cameraInfo.querySupportedDynamicRanges(setOf(DynamicRange.SDR, DynamicRange.HLG_10_BIT))
        }.getOrDefault(setOf(DynamicRange.SDR))
        val supportsHdr = DynamicRange.HLG_10_BIT in supportedDynamicRanges

        val fpsRanges: Array<Range<Int>> = runCatching {
            c2Info?.getCameraCharacteristic(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)
        }.getOrNull() ?: emptyArray()
        val highSpeedRanges = runCatching {
            streamMap?.highSpeedVideoFpsRanges ?: emptyArray()
        }.getOrDefault(emptyArray())
        val allRanges = fpsRanges.toList() + highSpeedRanges.toList()

        val highSpeedFpsOptions = buildList {
            if (highSpeedRanges.any { it.upper >= 120 }) add(120)
            if (highSpeedRanges.any { it.upper >= 240 }) add(240)
        }.distinct().sorted()

        val supportedFps = buildList {
            if (allRanges.any { it.lower <= 24 && it.upper >= 24 }) add(24)
            add(30)
            if (allRanges.any { it.upper >= 60 }) add(60)
            if (allRanges.any { it.upper >= 120 }) add(120)
        }.distinct().sorted()

        val exposure = cameraInfo.exposureState
        val expRange = exposure.exposureCompensationRange
        val expStep = exposure.exposureCompensationStep.toFloat().takeIf { it > 0f } ?: 0.33f

        return CameraCapabilities(
            hasBackCamera = hasBack,
            hasFrontCamera = hasFront,
            hasUltraWideLens = hasUltraWide,
            hasFlashUnit = cameraInfo.hasFlashUnit(),
            supportsScreenFlash = true,
            minZoomRatio = minZoom,
            maxZoomRatio = maxZoom,
            zoomStops = zoomStops,
            supportedResolutions = supportedResolutions,
            supportedFps = supportedFps,
            highSpeedFpsOptions = highSpeedFpsOptions,
            supportsHdr = supportsHdr,
            supportsVideoStabilization = videoCaps.isStabilizationSupported,
            exposureRangeMin = expRange.lower,
            exposureRangeMax = expRange.upper,
            exposureStepEv = expStep
        )
    }

    /**
     * Lock-free direct zoom dispatch for silky 120Hz pinch & radial wheel dragging.
     * Automatically shifts to a separate physical ultra-wide rear lens when zooming below 1x
     * on devices that do not merge ultra-wide into the logical back multi-camera.
     */
    fun setZoomRatio(ratio: Float) {
        val clamped = ratio.coerceIn(cachedMinZoom, cachedMaxZoom)
        val uwId = physicalUltraWideCameraId
        val req = lastBindRequest
        val needsSeparatePhysicalShift = uwId != null && mainBackLogicalMinZoom >= 0.92f && req?.lensFacing == CameraLensFacing.BACK && activeRecording == null

        if (needsSeparatePhysicalShift) {
            val wantUltraWide = clamped < 0.92f
            val wantMain = clamped >= 0.96f
            if (wantUltraWide && !activeUsingPhysicalUltraWide) {
                activeUsingPhysicalUltraWide = true
                lastBindSignature = null
                bindCamera(
                    lifecycleOwner = req.lifecycleOwner,
                    previewView = req.previewView,
                    lensFacing = req.lensFacing,
                    qualityConfig = req.qualityConfig,
                    flashMode = req.flashMode,
                    captureMode = req.captureMode,
                    enableFrameAnalysis = req.enableFrameAnalysis,
                    onAnalysisFrame = req.onAnalysisFrame,
                    onCapabilitiesReady = req.onCapabilitiesReady,
                    onZoomChanged = req.onZoomChanged,
                    onGlProcessorActiveChanged = req.onGlProcessorActiveChanged,
                    onReady = req.onReady,
                    onError = req.onError
                )
                return
            } else if (wantMain && activeUsingPhysicalUltraWide) {
                activeUsingPhysicalUltraWide = false
                lastBindSignature = null
                bindCamera(
                    lifecycleOwner = req.lifecycleOwner,
                    previewView = req.previewView,
                    lensFacing = req.lensFacing,
                    qualityConfig = req.qualityConfig,
                    flashMode = req.flashMode,
                    captureMode = req.captureMode,
                    enableFrameAnalysis = req.enableFrameAnalysis,
                    onAnalysisFrame = req.onAnalysisFrame,
                    onCapabilitiesReady = req.onCapabilitiesReady,
                    onZoomChanged = req.onZoomChanged,
                    onGlProcessorActiveChanged = req.onGlProcessorActiveChanged,
                    onReady = req.onReady,
                    onError = req.onError
                )
                return
            }
        }

        val cam = camera ?: return
        val camState = cam.cameraInfo.zoomState.value
        val hwMin = camState?.minZoomRatio ?: 1.0f
        val hwMax = camState?.maxZoomRatio ?: cachedMaxZoom
        val hwTarget = if (activeUsingPhysicalUltraWide) {
            // Map 0.5x..0.95x onto the physical ultra-wide lens's 1.0x..1.9x range
            ((clamped / 0.5f).coerceIn(hwMin, hwMax))
        } else {
            clamped.coerceIn(hwMin, hwMax)
        }
        cam.cameraControl.setZoomRatio(hwTarget)
    }

    fun setExposureIndex(index: Int) {
        val cam = camera ?: return
        val range = cam.cameraInfo.exposureState.exposureCompensationRange
        if (range.lower < range.upper) {
            cam.cameraControl.setExposureCompensationIndex(index.coerceIn(range.lower, range.upper))
        }
    }

    fun tapToFocus(previewView: PreviewView, x: Float, y: Float) {
        val cam = camera ?: return
        runCatching {
            val point = previewView.meteringPointFactory.createPoint(x, y)
            val action = FocusMeteringAction.Builder(
                point,
                FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE or FocusMeteringAction.FLAG_AWB
            )
                .setAutoCancelDuration(3, TimeUnit.SECONDS)
                .build()
            cam.cameraControl.startFocusAndMetering(action)
        }
    }

    /**
     * Long-press iPhone-style AE/AF Lock that holds focus & exposure until user taps elsewhere or unlocks.
     */
    fun lockFocusAndExposure(previewView: PreviewView, x: Float, y: Float) {
        val cam = camera ?: return
        runCatching {
            val point = previewView.meteringPointFactory.createPoint(x, y)
            val action = FocusMeteringAction.Builder(
                point,
                FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE or FocusMeteringAction.FLAG_AWB
            )
                .disableAutoCancel()
                .build()
            cam.cameraControl.startFocusAndMetering(action)
        }
    }

    fun unlockFocusAndExposure() {
        runCatching { camera?.cameraControl?.cancelFocusAndMetering() }
    }

    fun applyFlashMode(flashMode: CameraFlashMode, lensFacing: CameraLensFacing) {
        val cam = camera ?: return
        val hasFlash = cam.cameraInfo.hasFlashUnit()
        if (hasFlash && lensFacing == CameraLensFacing.BACK) {
            cam.cameraControl.enableTorch(flashMode == CameraFlashMode.TORCH || flashMode == CameraFlashMode.ON)
        } else {
            cam.cameraControl.enableTorch(false)
        }
        imageCapture?.flashMode = when (flashMode) {
            CameraFlashMode.ON, CameraFlashMode.TORCH -> ImageCapture.FLASH_MODE_ON
            CameraFlashMode.AUTO -> ImageCapture.FLASH_MODE_AUTO
            CameraFlashMode.OFF -> ImageCapture.FLASH_MODE_OFF
        }
    }

    /**
     * Grabs a fast raw frame from PreviewView on main thread for downscaling into live filter tiles.
     * Only invoked while Filters or Effects tile trays are actively visible.
     */
    fun snapshotPreviewBitmap(previewView: PreviewView?): Bitmap? {
        val pv = previewView ?: return null
        if (pv.width <= 0 || pv.height <= 0) return null
        return runCatching { pv.bitmap }.getOrNull()
    }

    @SuppressLint("MissingPermission")
    fun startRecording(
        outputFile: File,
        withAudio: Boolean,
        maxDurationMs: Long,
        onStarted: () -> Unit,
        onDurationTick: (Long) -> Unit,
        onPaused: () -> Unit,
        onResumed: () -> Unit,
        onFinalized: (File?, String?) -> Unit
    ) {
        val vc = videoCapture
        if (vc == null) {
            onFinalized(null, "Camera video capture is not ready yet.")
            return
        }
        if (activeRecording != null) {
            onFinalized(null, "A recording is already active.")
            return
        }

        outputFile.parentFile?.mkdirs()
        val outputOptions = FileOutputOptions.Builder(outputFile).build()

        // Immutable fluent chaining per CameraX guidelines (always reassign PendingRecording!)
        var pending = vc.output.prepareRecording(context, outputOptions)
        if (withAudio) {
            pending = pending.withAudioEnabled()
        }

        liveGlProcessor.setRecordingActive(true)
        activeRecording = pending.start(mainExecutor) { event ->
            when (event) {
                is VideoRecordEvent.Start -> {
                    liveGlProcessor.setRecordingActive(true)
                    onStarted()
                }
                is VideoRecordEvent.Pause -> onPaused()
                is VideoRecordEvent.Resume -> onResumed()
                is VideoRecordEvent.Status -> {
                    val ms = event.recordingStats.recordedDurationNanos / 1_000_000L
                    onDurationTick(ms)
                    if (maxDurationMs > 0L && ms >= maxDurationMs) {
                        stopRecording()
                    }
                }
                is VideoRecordEvent.Finalize -> {
                    liveGlProcessor.setRecordingActive(false)
                    activeRecording = null
                    if (event.hasError()) {
                        val validPartial = outputFile.exists() && outputFile.length() > 16_384L &&
                            (event.error == VideoRecordEvent.Finalize.ERROR_FILE_SIZE_LIMIT_REACHED ||
                                event.error == VideoRecordEvent.Finalize.ERROR_DURATION_LIMIT_REACHED)
                        if (validPartial) {
                            onFinalized(outputFile, null)
                        } else {
                            runCatching { outputFile.delete() }
                            onFinalized(null, "Recording stopped (code ${event.error}): ${event.cause?.localizedMessage ?: "interrupted"}")
                        }
                    } else {
                        onFinalized(outputFile, null)
                    }
                }
            }
        }
    }

    fun pauseRecording() {
        runCatching { activeRecording?.pause() }
    }

    fun resumeRecording() {
        runCatching { activeRecording?.resume() }
    }

    fun stopRecording() {
        liveGlProcessor.setRecordingActive(false)
        runCatching { activeRecording?.stop() }
        activeRecording = null
    }

    fun capturePhoto(
        outputFile: File,
        onCaptured: (File?, String?) -> Unit
    ) {
        val ic = imageCapture
        if (ic == null) {
            // 2-stream hardware fallback (Preview + VideoCapture): save crisp preview frame as JPEG
            val snap = snapshotPreviewBitmap(lastBindRequest?.previewView)
            if (snap != null && !snap.isRecycled) {
                analysisExecutor.execute {
                    val saved = runCatching {
                        outputFile.parentFile?.mkdirs()
                        outputFile.outputStream().use { out ->
                            snap.compress(Bitmap.CompressFormat.JPEG, 95, out)
                        }
                        outputFile
                    }.getOrNull()
                    if (!snap.isRecycled) snap.recycle()
                    mainExecutor.execute {
                        if (saved != null) onCaptured(saved, null)
                        else onCaptured(null, "Photo capture failed.")
                    }
                }
                return
            }
            onCaptured(null, "Photo capture is not ready yet.")
            return
        }
        outputFile.parentFile?.mkdirs()
        val outputOptions = ImageCapture.OutputFileOptions.Builder(outputFile).build()
        ic.takePicture(
            outputOptions,
            mainExecutor,
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    onCaptured(outputFile, null)
                }

                override fun onError(exception: ImageCaptureException) {
                    onCaptured(null, exception.localizedMessage ?: "Photo capture failed")
                }
            }
        )
    }

    fun release() {
        stopRecording()
        detachZoomObserver()
        analysisCallback = null
        runCatching { imageAnalysis?.clearAnalyzer() }
        imageAnalysis = null
        pendingRebind = null
        isGlPreviewEffectActive = false
        val oldProcessor = liveGlProcessor
        liveGlProcessor = com.kimo.feature.camera.effects.CameraLiveGlSurfaceProcessor()
        oldProcessor.setLiveTileSampling(false, null)
        runCatching { cameraProvider?.unbindAll() }
        oldProcessor.release()
        camera = null
        videoCapture = null
        imageCapture = null
        lastBindSignature = null
    }

    fun shutdown() {
        release()
        runCatching { analysisExecutor.shutdown() }
    }
}
