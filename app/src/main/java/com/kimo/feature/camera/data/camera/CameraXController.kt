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
import android.util.Log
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
import androidx.camera.core.CameraEffect
import androidx.camera.core.CameraInfo
import androidx.camera.core.CameraSelector
import androidx.camera.core.ConcurrentCamera
import androidx.camera.core.DynamicRange
import androidx.camera.core.ExperimentalZeroShutterLag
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
import com.kimo.feature.camera.domain.model.CameraTrackedTargetBox
import com.kimo.feature.camera.domain.model.ManualProConfig
import com.kimo.feature.camera.sensors.HorizonGyroBuffer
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

    /**
     * True when the zero-copy OpenGL SurfaceProcessor is actively feeding BOTH Preview AND
     * MediaCodec VideoCapture (meaning Horizon Lock, filters, and effects are baked live into MP4).
     */
    @Volatile
    var isVideoCaptureGlEffectActive: Boolean = false
        private set

    @Volatile
    private var horizonGyroBuffer: HorizonGyroBuffer? = null

    @Volatile
    private var doubleBufferedMaskStore: com.kimo.feature.camera.effects.DoubleBufferedMaskStore? = null

    @Volatile
    private var autoWidenedForHorizonLock: Boolean = false

    @Volatile
    private var glEffectDisabledForSession: Boolean = isEmulatorDevice()

    fun attachHorizonGyroBuffer(buffer: HorizonGyroBuffer?) {
        horizonGyroBuffer = buffer
        liveGlProcessor.setHorizonGyroBuffer(buffer)
    }

    fun attachMaskStore(store: com.kimo.feature.camera.effects.DoubleBufferedMaskStore?) {
        doubleBufferedMaskStore = store
        liveGlProcessor.setMaskStore(store)
    }

    @Volatile
    private var analysisCallback: ((Bitmap) -> Unit)? = null

    private var zoomObserver: Observer<ZoomState>? = null
    private var observedCameraInfo: CameraInfo? = null

    @Volatile
    private var cachedMinZoom: Float = 1.0f

    @Volatile
    private var cachedMaxZoom: Float = 4.0f

    @Volatile
    private var primaryBackCameraId: String? = null

    @Volatile
    private var physicalUltraWideCameraId: String? = null

    @Volatile
    private var logicalSubUltraWideCameraId: String? = null

    @Volatile
    private var lastLensResolution: LensResolutionResult? = null

    @Volatile
    private var mainBackLogicalMinZoom: Float = 1.0f

    @Volatile
    private var mainBackHardwareMinZoom: Float = 1.0f

    @Volatile
    private var mainBackMaxZoom: Float = 4.0f

    @Volatile
    private var physicalUltraWideMinZoom: Float = 0.6f

    @Volatile
    private var activeUsingPhysicalUltraWide: Boolean = false

    @Volatile
    private var activeUsingLogicalSubUltraWide: Boolean = false

    @Volatile
    private var activeWideUnlockMode: Boolean = false

    @Volatile
    private var wideZoomUnlockProbedForBack: Boolean = false

    @Volatile
    private var probingWideUnlock: Boolean = false

    @Volatile
    private var uwUnlockAttemptedForBind: Boolean = false

    @Volatile
    private var uwInitialZoomSyncedForBind: Boolean = false

    @Volatile
    private var requestedLogicalZoom: Float = 1.0f

    @Volatile
    private var lastBindLensFacing: CameraLensFacing = CameraLensFacing.BACK

    @Volatile
    private var lastEmittedCapabilities: CameraCapabilities? = null

    @Volatile
    private var wasProModeActive: Boolean = false

    private val physicalSwitchHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private var pendingPhysicalSwitchRunnable: Runnable? = null
    private var wideProbeTimeoutRunnable: Runnable? = null
    private val rejectedPhysicalUwIds = java.util.Collections.synchronizedSet(mutableSetOf<String>())

    @Volatile
    private var lastPhysicalLensSwitchMs: Long = 0L

    fun resetZoomForLensSwitch() {
        requestedLogicalZoom = 1.0f
        mainBackLogicalMinZoom = 1.0f
        mainBackHardwareMinZoom = 1.0f
        activeUsingPhysicalUltraWide = false
        activeUsingLogicalSubUltraWide = false
        activeWideUnlockMode = false
        probingWideUnlock = false
        uwUnlockAttemptedForBind = false
        uwInitialZoomSyncedForBind = false
        lastEmittedCapabilities = null
        pendingPhysicalSwitchRunnable?.let { physicalSwitchHandler.removeCallbacks(it) }
        pendingPhysicalSwitchRunnable = null
        wideProbeTimeoutRunnable?.let { physicalSwitchHandler.removeCallbacks(it) }
        wideProbeTimeoutRunnable = null
    }

    @Volatile
    private var directImageAnalyzer: ImageAnalysis.Analyzer? = null

    fun setDirectImageAnalyzer(analyzer: ImageAnalysis.Analyzer?) {
        directImageAnalyzer = analyzer
    }

    @Volatile
    private var activeExtensionMode: Int = ExtensionMode.NONE

    @Volatile
    private var activeImageCaptureMode: Int = ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY

    @Volatile
    private var activeImageOutputFormat: Int = ImageCapture.OUTPUT_FORMAT_JPEG

    val currentImageOutputFormat: Int
        get() = activeImageOutputFormat

    val currentExtensionMode: Int
        get() = activeExtensionMode

    private var lastBindRequest: BindRequest? = null

    private data class BindRequest(
        val lifecycleOwner: LifecycleOwner,
        val previewView: PreviewView,
        val lensFacing: CameraLensFacing,
        val qualityConfig: CameraQualityConfig,
        val flashMode: CameraFlashMode,
        val captureMode: CameraCaptureMode,
        val nightBoostEnabled: Boolean,
        val hasCustomGpuLook: Boolean,
        val zoomRatio: Float,
        val enableFrameAnalysis: Boolean,
        val onAnalysisFrame: ((Bitmap) -> Unit)?,
        val onCapabilitiesReady: (CameraCapabilities) -> Unit,
        val onZoomChanged: (Float) -> Unit,
        val onGlProcessorActiveChanged: (Boolean) -> Unit,
        val onPhysicalLensSwitched: (Boolean) -> Unit,
        val onReady: () -> Unit,
        val onError: (String) -> Unit
    )

    private var isInitializing = false
    private var lastBindSignature: String? = null
    private var pendingRebind: (() -> Unit)? = null

    private val _dslrTelemetry = MutableStateFlow(HardwareDslrTelemetry())
    val dslrTelemetry: StateFlow<HardwareDslrTelemetry> = _dslrTelemetry.asStateFlow()

    private val _trackedFaces = MutableStateFlow<List<CameraTrackedTargetBox>>(emptyList())
    val trackedFaces: StateFlow<List<CameraTrackedTargetBox>> = _trackedFaces.asStateFlow()

    @Volatile
    private var lastTelemetryEmitMs: Long = 0L

    @Volatile
    private var lastTrackedFacesEmitMs: Long = 0L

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

    private data class SmoothedFaceTrack(
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float,
        val lastSeenMs: Long
    )

    private val smoothedFaceTracks = java.util.concurrent.ConcurrentHashMap<String, SmoothedFaceTrack>()

    /**
     * Groups capture modes by actual CameraX hardware session requirements so switching between
     * VIDEO, PHOTO, and PORTRAIT happens instantaneously with zero camera unbind/rebind flicker.
     */
    internal fun hardwareSessionGroup(captureMode: CameraCaptureMode): String = when (captureMode) {
        CameraCaptureMode.SLOW_MO -> "SLOW_MO"
        CameraCaptureMode.ACTION -> "ACTION"
        CameraCaptureMode.VIDEO, CameraCaptureMode.PHOTO, CameraCaptureMode.PORTRAIT, CameraCaptureMode.STUDIO, CameraCaptureMode.PRO, CameraCaptureMode.DUAL -> "STANDARD"
    }

    @Volatile
    private var dualCameraBound: Boolean = false

    @Volatile
    private var dualConcurrentCamera: ConcurrentCamera? = null

    @Volatile
    private var boundSecondaryPreviewView: PreviewView? = null

    fun isDualConcurrentCameraActive(): Boolean = dualCameraBound && dualConcurrentCamera != null

    fun snapshotSecondaryPreviewBitmap(): Bitmap? {
        if (!isDualConcurrentCameraActive()) return null
        return snapshotPreviewBitmap(boundSecondaryPreviewView)
    }

    @androidx.annotation.OptIn(ExperimentalZeroShutterLag::class)
    fun bindCamera(
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        lensFacing: CameraLensFacing,
        qualityConfig: CameraQualityConfig,
        flashMode: CameraFlashMode,
        captureMode: CameraCaptureMode = CameraCaptureMode.VIDEO,
        nightBoostEnabled: Boolean = false,
        hasCustomGpuLook: Boolean = false,
        zoomRatio: Float = 1.0f,
        enableFrameAnalysis: Boolean = false,
        onAnalysisFrame: ((Bitmap) -> Unit)? = null,
        onCapabilitiesReady: (CameraCapabilities) -> Unit,
        onZoomChanged: (Float) -> Unit,
        onGlProcessorActiveChanged: (Boolean) -> Unit = {},
        onPhysicalLensSwitched: (Boolean) -> Unit = {},
        onReady: () -> Unit,
        onError: (String) -> Unit
    ) {
        if (lastBindLensFacing != lensFacing) {
            lastBindLensFacing = lensFacing
            lastEmittedCapabilities = null
            mainBackLogicalMinZoom = 1.0f
            mainBackHardwareMinZoom = 1.0f
            activeUsingPhysicalUltraWide = false
            activeUsingLogicalSubUltraWide = false
            activeWideUnlockMode = false
            probingWideUnlock = false
            uwUnlockAttemptedForBind = false
            uwInitialZoomSyncedForBind = false
            requestedLogicalZoom = zoomRatio.coerceAtLeast(0.1f)
        } else {
            requestedLogicalZoom = zoomRatio.coerceAtLeast(0.1f)
            if (requestedLogicalZoom >= 0.96f && !probingWideUnlock) {
                activeUsingPhysicalUltraWide = false
                activeUsingLogicalSubUltraWide = false
                activeWideUnlockMode = false
            }
        }
        if (lensFacing != CameraLensFacing.BACK) {
            activeUsingPhysicalUltraWide = false
            activeUsingLogicalSubUltraWide = false
            activeWideUnlockMode = false
            probingWideUnlock = false
        }
        analysisCallback = if (enableFrameAnalysis) onAnalysisFrame else null
        lastBindRequest = BindRequest(
            lifecycleOwner = lifecycleOwner,
            previewView = previewView,
            lensFacing = lensFacing,
            qualityConfig = qualityConfig,
            flashMode = flashMode,
            captureMode = captureMode,
            nightBoostEnabled = nightBoostEnabled,
            hasCustomGpuLook = hasCustomGpuLook,
            zoomRatio = zoomRatio,
            enableFrameAnalysis = enableFrameAnalysis,
            onAnalysisFrame = onAnalysisFrame,
            onCapabilitiesReady = onCapabilitiesReady,
            onZoomChanged = onZoomChanged,
            onGlProcessorActiveChanged = onGlProcessorActiveChanged,
            onPhysicalLensSwitched = onPhysicalLensSwitched,
            onReady = onReady,
            onError = onError
        )
        if (dualCameraBound || dualConcurrentCamera != null) {
            dualCameraBound = false
            dualConcurrentCamera = null
            lastBindSignature = null
            runCatching { cameraProvider?.unbindAll() }
        }
        val previewIdentity = System.identityHashCode(previewView)
        val uwFlag = when {
            lensFacing != CameraLensFacing.BACK -> "FRONT"
            probingWideUnlock -> "UW_PROBE"
            activeUsingPhysicalUltraWide -> "UW_STANDALONE"
            activeUsingLogicalSubUltraWide -> "UW_SUB"
            activeWideUnlockMode -> "UW_UNLOCK"
            else -> "MAIN"
        }
        val wideExtBypassFlag = if (zoomRatio < 0.92f && mainBackLogicalMinZoom >= 0.92f) "WB1" else "WB0"
        val analysisFlag = if (enableFrameAnalysis) "AN1" else "AN0"
        val sessionGroup = hardwareSessionGroup(captureMode)
        val nightExtTag = if (nightBoostEnabled && captureMode == CameraCaptureMode.PHOTO && !hasCustomGpuLook) "N1" else "N0"
        val bokehExtTag = if (captureMode == CameraCaptureMode.PORTRAIT && !hasCustomGpuLook) "B1" else "B0"
        val proFmtTag = "${if (qualityConfig.ultraHdrEnabled) "UH1" else "UH0"}_${if (qualityConfig.rawCaptureEnabled) "R1" else "R0"}"
        val signature = "$previewIdentity|${lensFacing.name}|$uwFlag|$wideExtBypassFlag|$analysisFlag|$sessionGroup|${qualityConfig.resolution.name}|${qualityConfig.fps}|${qualityConfig.colorMode.name}|${qualityConfig.videoStabilizationEnabled}|$nightExtTag|$bokehExtTag|$proFmtTag"
        if (cameraProvider != null && lastBindSignature == signature && camera != null) {
            applyFlashMode(flashMode, lensFacing)
            syncCaptureModeHardwareProfile(captureMode)
            syncHorizonLockHardwareProfile(
                enabled = qualityConfig.horizontalLockEnabled,
                captureMode = captureMode,
                videoStabilizationEnabled = qualityConfig.videoStabilizationEnabled,
                lensFacing = lensFacing
            )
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
                    nightBoostEnabled = nightBoostEnabled,
                    hasCustomGpuLook = hasCustomGpuLook,
                    zoomRatio = zoomRatio,
                    enableFrameAnalysis = enableFrameAnalysis,
                    onAnalysisFrame = onAnalysisFrame,
                    onCapabilitiesReady = onCapabilitiesReady,
                    onZoomChanged = onZoomChanged,
                    onGlProcessorActiveChanged = onGlProcessorActiveChanged,
                    onPhysicalLensSwitched = onPhysicalLensSwitched,
                    onReady = onReady,
                    onError = onError
                )
            }
            return
        }
        isInitializing = true
        pendingRebind = null
        uwUnlockAttemptedForBind = false
        uwInitialZoomSyncedForBind = false

        val future = CameraWarmupHolder.getOrRequestProviderFuture(context)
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

            val detectedBackHardware = if (lensFacing == CameraLensFacing.BACK && hasBack) {
                detectUltraWideBackHardware(provider)
            } else null
            val detectedPrimaryId = detectedBackHardware?.primaryCameraId
            val detectedUltraWideId = detectedBackHardware?.standalonePhysicalId
            val detectedSubUwId = detectedBackHardware?.logicalSubPhysicalId
            if (detectedPrimaryId != null) {
                primaryBackCameraId = detectedPrimaryId
            }
            if (detectedUltraWideId != null) {
                physicalUltraWideCameraId = detectedUltraWideId
            }
            if (detectedSubUwId != null) {
                logicalSubUltraWideCameraId = detectedSubUwId
            }

            val primaryPhysicalSubIds = detectedBackHardware?.primaryPhysicalSubIds ?: emptySet()
            val canUseLogicalSubSelector = lensFacing == CameraLensFacing.BACK &&
                hasBack &&
                !activeUsingPhysicalUltraWide &&
                activeUsingLogicalSubUltraWide &&
                detectedSubUwId != null &&
                detectedPrimaryId != null &&
                (primaryPhysicalSubIds.isEmpty() || detectedSubUwId in primaryPhysicalSubIds) &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.P

            // CameraX 1.4/1.5 official API: CameraSelector.Builder.setPhysicalCameraId() reliably routes
            // live Preview + ImageCapture + VideoCapture to the physical sub-sensor (unlike legacy Camera2Interop).
            val defaultBackId = if (lensFacing == CameraLensFacing.BACK && hasBack) {
                runCatching {
                    Camera2CameraInfo.from(provider.getCameraInfo(CameraSelector.DEFAULT_BACK_CAMERA)).cameraId
                }.getOrNull()
            } else null
            val baseSelector = when {
                lensFacing == CameraLensFacing.FRONT && hasFront -> CameraSelector.DEFAULT_FRONT_CAMERA
                lensFacing == CameraLensFacing.BACK && hasBack && activeUsingPhysicalUltraWide && detectedUltraWideId != null ->
                    buildPhysicalCameraSelector(detectedUltraWideId)
                canUseLogicalSubSelector ->
                    buildLogicalSubCameraSelector(detectedPrimaryId, detectedSubUwId)
                lensFacing == CameraLensFacing.BACK && hasBack &&
                    detectedBackHardware?.hasLogicalWide == true &&
                    detectedPrimaryId != null &&
                    detectedPrimaryId != defaultBackId ->
                    buildPhysicalCameraSelectorIfSelectable(provider, detectedPrimaryId) ?: CameraSelector.DEFAULT_BACK_CAMERA
                lensFacing == CameraLensFacing.BACK && hasBack -> CameraSelector.DEFAULT_BACK_CAMERA
                hasBack -> CameraSelector.DEFAULT_BACK_CAMERA
                else -> CameraSelector.DEFAULT_FRONT_CAMERA
            }
            val hasHardwareUwBackend = lensFacing == CameraLensFacing.BACK && (
                (detectedBackHardware?.hasLogicalWide == true) ||
                    detectedUltraWideId != null ||
                    detectedSubUwId != null
                )

            // Defer ExtensionsManager IPC query to modes that actually inspect OEM vendor extensions (speeds up cold open!)
            val needsExtensionProbe = captureMode == CameraCaptureMode.PHOTO ||
                nightBoostEnabled ||
                qualityConfig.colorMode == CameraColorMode.HDR
            if (extensionsManager == null && needsExtensionProbe) {
                runCatching {
                    val extFuture = ExtensionsManager.getInstanceAsync(context, provider)
                    extFuture.addListener({
                        val mgr = runCatching { extFuture.get() }.getOrNull()
                        if (mgr != null) {
                            extensionsManager = mgr
                            if (lastBindRequest?.lensFacing != lensFacing) return@addListener
                            val curInfo = runCatching {
                                provider.getCameraInfo(
                                    if (lensFacing == CameraLensFacing.BACK && hasBack) CameraSelector.DEFAULT_BACK_CAMERA
                                    else baseSelector
                                )
                            }.getOrNull()
                            if (curInfo != null) {
                                val refreshedCaps = queryCapabilities(
                                    cameraInfo = curInfo,
                                    hasBack = hasBack,
                                    hasFront = hasFront,
                                    lensFacing = lensFacing,
                                    hasSeparatePhysicalUltraWide = hasHardwareUwBackend,
                                    extMgr = mgr,
                                    selectorForExt = if (lensFacing == CameraLensFacing.BACK && hasBack) CameraSelector.DEFAULT_BACK_CAMERA else baseSelector
                                )
                                if (refreshedCaps != lastEmittedCapabilities) {
                                    lastEmittedCapabilities = refreshedCaps
                                    onCapabilitiesReady(refreshedCaps)
                                }
                            }
                        }
                    }, mainExecutor)
                }
            }

            val extMgr = extensionsManager
            val bokehExtensionAvailable = extMgr?.let {
                runCatching { it.isExtensionAvailable(baseSelector, ExtensionMode.BOKEH) }.getOrDefault(false)
            } ?: false
            val hdrExtensionAvailable = extMgr?.let {
                runCatching { it.isExtensionAvailable(baseSelector, ExtensionMode.HDR) }.getOrDefault(false)
            } ?: false
            val nightExtensionAvailable = extMgr?.let {
                runCatching { it.isExtensionAvailable(baseSelector, ExtensionMode.NIGHT) }.getOrDefault(false)
            } ?: false

            val requestedExtensionMode = selectVendorExtensionMode(
                captureMode = captureMode,
                colorMode = qualityConfig.colorMode,
                nightBoostEnabled = nightBoostEnabled,
                hasCustomGpuLook = hasCustomGpuLook || enableFrameAnalysis || activeUsingPhysicalUltraWide || activeUsingLogicalSubUltraWide || activeWideUnlockMode,
                supportsBokehExtension = bokehExtensionAvailable,
                supportsNightExtension = nightExtensionAvailable,
                supportsHdrExtension = hdrExtensionAvailable,
                ultraHdrEnabled = qualityConfig.ultraHdrEnabled,
                rawCaptureEnabled = qualityConfig.rawCaptureEnabled,
                zoomRatio = zoomRatio
            )
            val glWillBeActive = !glEffectDisabledForSession && requestedExtensionMode == ExtensionMode.NONE
            val selector = if (requestedExtensionMode != ExtensionMode.NONE && extMgr != null) {
                runCatching { extMgr.getExtensionEnabledCameraSelector(baseSelector, requestedExtensionMode) }
                    .getOrDefault(baseSelector)
            } else {
                baseSelector
            }

            val mainBackInfo = if (lensFacing == CameraLensFacing.BACK && hasBack) {
                runCatching { provider.getCameraInfo(CameraSelector.DEFAULT_BACK_CAMERA) }.getOrNull()
            } else null
            val cameraInfo = runCatching { provider.getCameraInfo(baseSelector) }.getOrNull()
            // Sync Camera2 timestamp clock domain (REALTIME vs MONOTONIC) into HorizonGyroBuffer
            syncCameraTimestampSource(cameraInfo)
            liveGlProcessor.setHorizonGyroBuffer(horizonGyroBuffer)
            liveGlProcessor.setMaskStore(doubleBufferedMaskStore)
            liveGlProcessor.setLensFacingFront(lensFacing == CameraLensFacing.FRONT)
            liveGlProcessor.setHorizonLockEnabled(qualityConfig.horizontalLockEnabled)
            liveGlProcessor.setConstantCropFor360(captureMode == CameraCaptureMode.ACTION)

            val mainBackStateMin = mainBackInfo?.zoomState?.value?.minZoomRatio?.takeIf { it > 0.1f } ?: 1.0f
            val mainBackC2Min = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && mainBackInfo != null) {
                runCatching {
                    Camera2CameraInfo.from(mainBackInfo)
                        .getCameraCharacteristic(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE)
                        ?.lower
                }.getOrNull()?.takeIf { it > 0.1f } ?: 1.0f
            } else 1.0f
            val directCmZoomMin = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && lensFacing == CameraLensFacing.BACK) {
                runCatching {
                    val cm = context.getSystemService(Context.CAMERA_SERVICE) as? android.hardware.camera2.CameraManager
                    val selectableBackIds = provider.availableCameraInfos.mapNotNull { info ->
                        val c2 = runCatching { Camera2CameraInfo.from(info) }.getOrNull() ?: return@mapNotNull null
                        if (c2.getCameraCharacteristic(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK) {
                            c2.cameraId
                        } else null
                    }.ifEmpty { listOf(detectedPrimaryId ?: "0") }
                    selectableBackIds.mapNotNull { id ->
                        runCatching {
                            cm?.getCameraCharacteristics(id)
                                ?.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE)
                                ?.lower
                        }.getOrNull()?.takeIf { it > 0.1f }
                    }.minOrNull() ?: 1.0f
                }.getOrDefault(1.0f)
            } else 1.0f
            mainBackLogicalMinZoom = minOf(mainBackStateMin, mainBackC2Min, directCmZoomMin).coerceAtLeast(0.1f)
            val resolvedLogicalMin = detectedBackHardware?.resolutionResult
                ?.takeIf { it.hasLogicalUltraWideZoom && it.minZoomRatio < 0.92f }
                ?.minZoomRatio
                ?: 1.0f
            if (lensFacing == CameraLensFacing.BACK) {
                mainBackHardwareMinZoom = minOf(mainBackHardwareMinZoom, mainBackLogicalMinZoom, resolvedLogicalMin)
                    .coerceAtLeast(0.1f)
            }
            val caps = queryCapabilities(
                cameraInfo = mainBackInfo ?: cameraInfo,
                hasBack = hasBack,
                hasFront = hasFront,
                lensFacing = lensFacing,
                hasSeparatePhysicalUltraWide = hasHardwareUwBackend,
                extMgr = extMgr,
                selectorForExt = if (lensFacing == CameraLensFacing.BACK && hasBack) CameraSelector.DEFAULT_BACK_CAMERA else baseSelector
            )
            val activeSensorCaps = if (activeUsingPhysicalUltraWide && cameraInfo != null && cameraInfo !== mainBackInfo) {
                queryCapabilities(
                    cameraInfo = cameraInfo,
                    hasBack = hasBack,
                    hasFront = hasFront,
                    lensFacing = lensFacing,
                    hasSeparatePhysicalUltraWide = true,
                    extMgr = extMgr,
                    selectorForExt = baseSelector
                )
            } else {
                caps
            }
            mainBackMaxZoom = caps.maxZoomRatio
            cachedMinZoom = caps.minZoomRatio
            cachedMaxZoom = caps.maxZoomRatio
            if (caps != lastEmittedCapabilities) {
                lastEmittedCapabilities = caps
                onCapabilitiesReady(caps)
            }

            val resolvedResolution = if (qualityConfig.resolution in activeSensorCaps.supportedResolutions) {
                qualityConfig.resolution
            } else {
                activeSensorCaps.supportedResolutions.lastOrNull() ?: CameraResolution.FHD_1080P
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

            // Relax HAL features (HLG 10-bit / Preview+Video Stabilization / >30fps) that OEMs commonly use
            // to lock logical multi-camera zoom to >= 1.0x whenever ultra-wide / physical UW mode is active.
            val relaxLocksForUltraWide = lensFacing == CameraLensFacing.BACK &&
                (activeWideUnlockMode || activeUsingLogicalSubUltraWide || activeUsingPhysicalUltraWide || probingWideUnlock)
            val skipStreamSharingForWideUnlock = lensFacing == CameraLensFacing.BACK && (
                activeUsingLogicalSubUltraWide ||
                    probingWideUnlock ||
                    (activeWideUnlockMode && !activeUsingPhysicalUltraWide)
                )
            val useHdr = !relaxLocksForUltraWide && shouldUseHdr10Stream(
                requestedHdr = qualityConfig.colorMode == CameraColorMode.HDR,
                capsSupportsHdr = activeSensorCaps.supportsHdr,
                captureMode = captureMode,
                glEffectEnabled = glWillBeActive && !skipStreamSharingForWideUnlock,
                glSupports10BitHlg = liveGlProcessor.supports10BitHlgPipeline(),
                extensionMode = requestedExtensionMode
            )
            liveGlProcessor.setHlg10InputActive(useHdr && glWillBeActive && !skipStreamSharingForWideUnlock)
            val requestedFps = when {
                captureMode == CameraCaptureMode.SLOW_MO -> qualityConfig.fps.coerceAtLeast(30)
                qualityConfig.fps in activeSensorCaps.supportedFps -> qualityConfig.fps
                else -> 30
            }
            val targetFps = if (relaxLocksForUltraWide && captureMode != CameraCaptureMode.SLOW_MO) {
                minOf(requestedFps, 30)
            } else {
                requestedFps
            }
            val preferLockedHighFps = captureMode == CameraCaptureMode.SLOW_MO || targetFps >= 60
            val bestFpsRange = pickBestHardwareFpsRange(
                cameraInfo = cameraInfo,
                targetFps = targetFps,
                preferHighSpeed = captureMode == CameraCaptureMode.SLOW_MO,
                preferLockedFps = preferLockedHighFps
            )
            val c2ForBind = runCatching { cameraInfo?.let { Camera2CameraInfo.from(it) } }.getOrNull()
            val regularFpsRanges: List<Range<Int>> = runCatching {
                c2ForBind?.getCameraCharacteristic(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)
            }.getOrNull()?.toList().orEmpty()
            val hasSupportedFpsRange = regularFpsRanges.isNotEmpty() && bestFpsRange in regularFpsRanges
            val supportsPreviewStab = runCatching {
                cameraInfo?.let { Preview.getPreviewCapabilities(it).isStabilizationSupported } ?: false
            }.getOrDefault(false)

            // Query native hardware SurfaceTexture output sizes so Preview matches the sensor's
            // crispest native 16:9 stream (up to 4K/QHD on capable flagships, >=1080p baseline)
            val bestPreviewSize = pickBestHardwarePreviewSize(cameraInfo, resolvedResolution)
            val previewResSelector = ResolutionSelector.Builder()
                .setAspectRatioStrategy(AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY)
                .setResolutionStrategy(
                    ResolutionStrategy(
                        bestPreviewSize,
                        ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                    )
                )
                .build()

            // Full physical sensor readout strictly for maximum-resolution still ImageCapture
            val highResSelector = ResolutionSelector.Builder()
                .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                .setResolutionStrategy(ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY)
                .build()

            // IMPORTANT Horizon Lock & Ultra-Wide hardware rule:
            // Disable OEM EIS whenever Horizon Lock OR Ultra-Wide HAL unlock is active so OEM hidden crop / zoom lockout
            // never locks out < 1.0x ultra-wide lenses or fights our GPU counter-rotation math.
            val horizonLockActive = qualityConfig.horizontalLockEnabled
            val wantsOemEis = !captureMode.isStillCaptureMode &&
                !horizonLockActive &&
                !relaxLocksForUltraWide &&
                (qualityConfig.videoStabilizationEnabled || captureMode == CameraCaptureMode.ACTION) &&
                targetFps < 120
            val wantsHardwareOis = horizonLockActive ||
                qualityConfig.videoStabilizationEnabled ||
                captureMode == CameraCaptureMode.ACTION

            val targetSubPhysicalId = if (canUseLogicalSubSelector) detectedSubUwId else null

            fun buildConfiguredPreview(allowPhysicalSubId: Boolean = true): Preview {
                val b = Preview.Builder()
                    .setResolutionSelector(previewResSelector)
                if (hasSupportedFpsRange && !probingWideUnlock) {
                    b.setTargetFrameRate(bestFpsRange)
                }
                if (useHdr) {
                    b.setDynamicRange(DynamicRange.HLG_10_BIT)
                }
                if (wantsOemEis && supportsPreviewStab) {
                    b.setPreviewStabilizationEnabled(true)
                }
                if (!probingWideUnlock) {
                    applyCamera2ProTuning(
                        previewBuilder = b,
                        cameraInfo = cameraInfo,
                        fpsRange = bestFpsRange,
                        enableHardwareOis = wantsHardwareOis,
                        enableOemVideoStabilization = wantsOemEis,
                        captureMode = captureMode,
                        lensFacing = lensFacing
                    )
                }
                return b.build().apply {
                    surfaceProvider = previewView.surfaceProvider
                }
            }
            val preview = buildConfiguredPreview()

            val recorderOutputSizesForBind = runCatching {
                c2ForBind
                    ?.getCameraCharacteristic(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
                    ?.getOutputSizes(android.media.MediaRecorder::class.java)
                    ?.toList()
                    .orEmpty()
            }.getOrDefault(emptyList())
            val videoCapsForBind = resolveCachedVideoCapabilities(
                cameraInfo = cameraInfo,
                c2Info = c2ForBind,
                outputSizes = recorderOutputSizesForBind
            )
            val hasHardwareVideoEncoderProfiles = videoCapsForBind.hasEncoderProfiles

            val hwLevel = runCatching {
                c2ForBind?.getCameraCharacteristic(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL)
            }.getOrNull()
            val maxProcStreams = runCatching {
                c2ForBind?.getCameraCharacteristic(CameraCharacteristics.REQUEST_MAX_NUM_OUTPUT_PROC)
            }.getOrNull() ?: 3
            val supportsThreeStreams = maxProcStreams >= 3 &&
                hwLevel != CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LEGACY

            fun buildConfiguredVideoCapture(): VideoCapture<Recorder>? {
                if (!hasHardwareVideoEncoderProfiles) return null
                val targetBitrateBps = computeTargetVideoBitrateBps(resolvedResolution, targetFps, useHdr)
                val preferredOrder = listOf(targetQuality, Quality.FHD, Quality.HD, Quality.SD, Quality.LOWEST)
                val supportedOrder = if (videoCapsForBind.supportedQualities.isNotEmpty()) {
                    val filtered = preferredOrder.filter { it in videoCapsForBind.supportedQualities }.distinct()
                    if (filtered.isNotEmpty()) filtered else videoCapsForBind.supportedQualities.distinct()
                } else {
                    preferredOrder
                }
                val safeQualitySelector = QualitySelector.fromOrderedList(
                    supportedOrder,
                    FallbackStrategy.lowerQualityOrHigherThan(supportedOrder.last())
                )
                val recorder = Recorder.Builder()
                    .setQualitySelector(safeQualitySelector)
                    .setTargetVideoEncodingBitRate(targetBitrateBps)
                    .build()

                val videoCaptureBuilder = VideoCapture.Builder(recorder)
                if (hasSupportedFpsRange) {
                    videoCaptureBuilder.setTargetFrameRate(bestFpsRange)
                }
                if (useHdr) {
                    videoCaptureBuilder.setDynamicRange(DynamicRange.HLG_10_BIT)
                }
                if (wantsOemEis && activeSensorCaps.supportsVideoStabilization) {
                    videoCaptureBuilder.setVideoStabilizationEnabled(true)
                }
                return videoCaptureBuilder.build()
            }
            val boundVideoCapture: VideoCapture<Recorder>? = buildConfiguredVideoCapture()

            val chosenOutputFormat = selectImageCaptureOutputFormat(
                captureMode = captureMode,
                ultraHdrRequested = qualityConfig.ultraHdrEnabled,
                rawRequested = qualityConfig.rawCaptureEnabled,
                supportsUltraHdr = activeSensorCaps.supportsUltraHdr,
                supportsRaw = activeSensorCaps.supportsRawCapture,
                supportsRawJpeg = activeSensorCaps.supportsRawJpegCapture,
                extensionMode = requestedExtensionMode,
                apiLevel = Build.VERSION.SDK_INT
            )
            activeImageOutputFormat = chosenOutputFormat
            val isRawOutputFormat = chosenOutputFormat == ImageCapture.OUTPUT_FORMAT_RAW ||
                chosenOutputFormat == ImageCapture.OUTPUT_FORMAT_RAW_JPEG

            val willBindVideoAlongWithStill = boundVideoCapture != null &&
                captureMode.isStillCaptureMode &&
                !enableFrameAnalysis &&
                !isRawOutputFormat &&
                requestedExtensionMode == ExtensionMode.NONE
            val chosenImageCaptureMode = selectImageCaptureMode(
                isZslSupported = activeSensorCaps.supportsZsl,
                captureMode = captureMode,
                flashMode = flashMode,
                hdrActive = qualityConfig.colorMode == CameraColorMode.HDR,
                nightBoostActive = nightBoostEnabled,
                zoomRatio = zoomRatio,
                extensionMode = requestedExtensionMode,
                videoCaptureCoBound = willBindVideoAlongWithStill,
                outputFormat = chosenOutputFormat
            )
            activeImageCaptureMode = chosenImageCaptureMode
            val imageCaptureBuilder = ImageCapture.Builder()
                .setCaptureMode(chosenImageCaptureMode)
                .setResolutionSelector(highResSelector)
            if (chosenOutputFormat != ImageCapture.OUTPUT_FORMAT_RAW) {
                imageCaptureBuilder.setJpegQuality(100)
            }
            if (chosenOutputFormat != ImageCapture.OUTPUT_FORMAT_JPEG) {
                runCatching { imageCaptureBuilder.setOutputFormat(chosenOutputFormat) }
                    .onFailure { err ->
                        Log.w("CameraXController", "OutputFormat $chosenOutputFormat unavailable, reverting to JPEG: ${err.message}")
                        activeImageOutputFormat = ImageCapture.OUTPUT_FORMAT_JPEG
                    }
            }
            applyImageCaptureQualityTuning(imageCaptureBuilder, cameraInfo)
            val boundImageCapture = imageCaptureBuilder.build()

            val boundAnalysis = if (enableFrameAnalysis) {
                // Match ImageAnalysis 16:9 aspect ratio to Preview/VideoCapture so vMaskUv aligns 1:1 with RGB
                val analysisResSelector = ResolutionSelector.Builder()
                    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY)
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            AndroidSize(640, 360),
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
                            val direct = directImageAnalyzer
                            if (direct != null) {
                                direct.analyze(imageProxy)
                                return@setAnalyzer
                            }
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
                var glVideoEffectBound = false
                var activeVideoCapture: VideoCapture<Recorder>? = boundVideoCapture
                var activeImageCapture: ImageCapture? = boundImageCapture
                var activeAnalysis: ImageAnalysis? = boundAnalysis

                val primaryUseCases = buildList {
                    add(preview)
                    if (captureMode.isStillCaptureMode) {
                        if (!supportsThreeStreams && boundAnalysis != null) {
                            add(boundAnalysis)
                            activeVideoCapture = null
                            activeImageCapture = null
                        } else {
                            add(boundImageCapture)
                            if (boundAnalysis != null) {
                                add(boundAnalysis)
                                activeVideoCapture = null
                            } else if (!supportsThreeStreams || isRawOutputFormat || boundVideoCapture == null || relaxLocksForUltraWide) {
                                // Keep 2-stream HAL allocation clean without overflowing output stream ceiling or locking <1x
                                activeVideoCapture = null
                            } else {
                                add(boundVideoCapture)
                            }
                        }
                    } else {
                        if (boundVideoCapture != null) {
                            add(boundVideoCapture)
                        } else {
                            activeVideoCapture = null
                        }
                        if (boundAnalysis != null) {
                            add(boundAnalysis)
                            if (boundVideoCapture != null) {
                                activeImageCapture = null
                            } else {
                                add(boundImageCapture)
                            }
                        } else if ((supportsThreeStreams && !relaxLocksForUltraWide) || boundVideoCapture == null) {
                            add(boundImageCapture)
                        } else {
                            activeImageCapture = null
                        }
                    }
                }

                // Helper to create a clean SDR Preview & VideoCapture with NO HLG_10_BIT / NO ViewPort / NO StreamSharing
                // using hardware SurfaceView (PERFORMANCE) so CameraX never instantiates DefaultSurfaceProcessor or TextureView EGLConsumer.
                fun buildDirectSdrPreview(): Preview {
                    val preferredMode = preferredPreviewImplementationMode()
                    if (previewView.implementationMode != preferredMode) {
                        previewView.implementationMode = preferredMode
                    }
                    return Preview.Builder()
                        .setResolutionSelector(previewResSelector)
                        .build()
                        .apply {
                            surfaceProvider = previewView.surfaceProvider
                        }
                }

                fun buildDirectSdrVideoCapture(): VideoCapture<Recorder>? {
                    if (!hasHardwareVideoEncoderProfiles) return null
                    val preferredFallback = listOf(Quality.HD, Quality.FHD, Quality.SD, Quality.LOWEST)
                    val supportedFallback = if (videoCapsForBind.supportedQualities.isNotEmpty()) {
                        val filtered = preferredFallback.filter { it in videoCapsForBind.supportedQualities }.distinct()
                        if (filtered.isNotEmpty()) filtered else videoCapsForBind.supportedQualities.distinct()
                    } else {
                        preferredFallback
                    }
                    val fallbackSelector = QualitySelector.fromOrderedList(
                        supportedFallback,
                        FallbackStrategy.lowerQualityOrHigherThan(supportedFallback.last())
                    )
                    val plainRecorder = Recorder.Builder()
                        .setQualitySelector(fallbackSelector)
                        .build()
                    return VideoCapture.Builder(plainRecorder).build()
                }

                fun buildFreshImageCapture(allowPhysicalSubId: Boolean = true): ImageCapture {
                    val icb = ImageCapture.Builder()
                        .setCaptureMode(chosenImageCaptureMode)
                        .setResolutionSelector(highResSelector)
                    if (chosenOutputFormat != ImageCapture.OUTPUT_FORMAT_RAW) {
                        icb.setJpegQuality(100)
                    }
                    if (activeImageOutputFormat != ImageCapture.OUTPUT_FORMAT_JPEG) {
                        runCatching { icb.setOutputFormat(activeImageOutputFormat) }
                    }
                    applyImageCaptureQualityTuning(icb, cameraInfo)
                    return icb.build()
                }

                val onGlRuntimeError: (Throwable) -> Unit = {
                    if (!glEffectDisabledForSession) {
                        glEffectDisabledForSession = true
                        isGlPreviewEffectActive = false
                        isVideoCaptureGlEffectActive = false
                        val failedProc = liveGlProcessor
                        val savedParams = failedProc.currentParamsSnapshot()
                        liveGlProcessor = com.kimo.feature.camera.effects.CameraLiveGlSurfaceProcessor().also {
                            it.setHorizonGyroBuffer(horizonGyroBuffer)
                            it.setMaskStore(doubleBufferedMaskStore)
                            it.updateRenderParams(savedParams)
                        }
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
                                    nightBoostEnabled = req.nightBoostEnabled,
                                    hasCustomGpuLook = req.hasCustomGpuLook,
                                    zoomRatio = req.zoomRatio,
                                    enableFrameAnalysis = req.enableFrameAnalysis,
                                    onAnalysisFrame = req.onAnalysisFrame,
                                    onCapabilitiesReady = req.onCapabilitiesReady,
                                    onZoomChanged = req.onZoomChanged,
                                    onGlProcessorActiveChanged = req.onGlProcessorActiveChanged,
                                    onPhysicalLensSwitched = req.onPhysicalLensSwitched,
                                    onReady = req.onReady,
                                    onError = req.onError
                                )
                            }
                        }
                    }
                }

                var boundExtensionMode = ExtensionMode.NONE
                val extensionCamera = if (requestedExtensionMode != ExtensionMode.NONE && selector != baseSelector) {
                    runCatching {
                        val preferredMode = preferredPreviewImplementationMode()
                        if (previewView.implementationMode != preferredMode) {
                            previewView.implementationMode = preferredMode
                        }
                        preview.surfaceProvider = previewView.surfaceProvider
                        activeVideoCapture = null
                        activeImageCapture = boundImageCapture
                        activeAnalysis = null
                        if (viewPort != null) {
                            val extGroup = UseCaseGroup.Builder()
                                .addUseCase(preview)
                                .addUseCase(boundImageCapture)
                                .setViewPort(viewPort)
                                .build()
                            provider.bindToLifecycle(lifecycleOwner, selector, extGroup)
                        } else {
                            provider.bindToLifecycle(lifecycleOwner, selector, preview, boundImageCapture)
                        }
                    }.getOrNull()?.also {
                        boundExtensionMode = requestedExtensionMode
                        glEffectBound = false
                        glVideoEffectBound = false
                    }
                } else {
                    null
                }
                activeExtensionMode = boundExtensionMode

                var usedInitialPreviewInTier1a = false
                val tier1Camera = extensionCamera ?: if (!glEffectDisabledForSession && !skipStreamSharingForWideUnlock) {
                    // Tier 1a: zero-copy OpenGL ES 2.0 SurfaceProcessor feeding BOTH Preview AND VideoCapture (MP4!)
                    // so Horizon Lock, filters, and effects bake directly into recorded video with 0 post-processing delay.
                    val hasVideoTarget = activeVideoCapture != null && activeVideoCapture in primaryUseCases
                    val dualTargets = if (hasVideoTarget) {
                        CameraEffect.PREVIEW or CameraEffect.VIDEO_CAPTURE
                    } else {
                        CameraEffect.PREVIEW
                    }
                    val dualTargetCamera = runCatching {
                        usedInitialPreviewInTier1a = true
                        val preferredMode = preferredPreviewImplementationMode()
                        if (previewView.implementationMode != preferredMode) {
                            previewView.implementationMode = preferredMode
                        }
                        preview.surfaceProvider = previewView.surfaceProvider
                        val dualEffect = liveGlProcessor.createCameraEffect(
                            targets = dualTargets,
                            onError = onGlRuntimeError
                        )
                        val gb = UseCaseGroup.Builder()
                        if (viewPort != null) gb.setViewPort(viewPort)
                        primaryUseCases.forEach { gb.addUseCase(it) }
                        gb.addEffect(dualEffect)
                        provider.bindToLifecycle(lifecycleOwner, baseSelector, gb.build()).also {
                            glEffectBound = true
                            glVideoEffectBound = hasVideoTarget
                        }
                    }.getOrNull()

                    // Tier 1b: PREVIEW-only GL SurfaceProcessor fallback using fresh UseCases if HAL restricts dual targets
                    dualTargetCamera ?: runCatching {
                        provider.unbindAll()
                        val freshPreview1b = if (usedInitialPreviewInTier1a) buildConfiguredPreview() else preview
                        val freshVideo1b = if (activeVideoCapture != null) buildConfiguredVideoCapture() else null
                        val freshImage1b = if (activeImageCapture != null) buildFreshImageCapture() else null
                        activeVideoCapture = freshVideo1b
                        activeImageCapture = freshImage1b
                        val previewOnlyEffect = liveGlProcessor.createCameraEffect(
                            targets = CameraEffect.PREVIEW,
                            onError = onGlRuntimeError
                        )
                        val gb = UseCaseGroup.Builder()
                        if (viewPort != null) gb.setViewPort(viewPort)
                        gb.addUseCase(freshPreview1b)
                        freshVideo1b?.let { gb.addUseCase(it) }
                        freshImage1b?.let { gb.addUseCase(it) }
                        activeAnalysis?.let { gb.addUseCase(it) }
                        gb.addEffect(previewOnlyEffect)
                        provider.bindToLifecycle(lifecycleOwner, baseSelector, gb.build()).also {
                            glEffectBound = true
                            glVideoEffectBound = false
                        }
                    }.getOrNull()
                } else {
                    null
                }

                val boundCamera = tier1Camera ?: run {
                        // Only disable GL globally for the session if StreamSharing genuinely failed on primary 1x;
                        // never disable it when we intentionally bypassed StreamSharing to unlock <1x wide zoom!
                        if (!skipStreamSharingForWideUnlock &&
                            !probingWideUnlock &&
                            !activeUsingPhysicalUltraWide &&
                            !activeUsingLogicalSubUltraWide
                        ) {
                            glEffectDisabledForSession = true
                        }
                        glVideoEffectBound = false
                        if (!skipStreamSharingForWideUnlock) {
                            val failedProc = liveGlProcessor
                            val savedParams = failedProc.currentParamsSnapshot()
                            liveGlProcessor = com.kimo.feature.camera.effects.CameraLiveGlSurfaceProcessor().also {
                                it.setHorizonGyroBuffer(horizonGyroBuffer)
                                it.setMaskStore(doubleBufferedMaskStore)
                                it.updateRenderParams(savedParams)
                            }
                            failedProc.release()
                        }
                        provider.unbindAll()

                        if (activeVideoCapture != null) {
                            // Tier 2: fresh UseCases without CameraEffect (2-stream on limited HAL or wide unlock, 3-stream on full HAL)
                            val t2Preview = if (usedInitialPreviewInTier1a || extensionCamera != null) buildConfiguredPreview(allowPhysicalSubId = targetSubPhysicalId != null) else preview
                            val t2Video = buildConfiguredVideoCapture() ?: boundVideoCapture!!
                            val t2Image = if (supportsThreeStreams && !relaxLocksForUltraWide) buildFreshImageCapture(allowPhysicalSubId = targetSubPhysicalId != null) else null
                            runCatching {
                                val preferredMode = preferredPreviewImplementationMode()
                                if (previewView.implementationMode != preferredMode) {
                                    previewView.implementationMode = preferredMode
                                }
                                t2Preview.surfaceProvider = previewView.surfaceProvider
                                activeVideoCapture = t2Video
                                activeImageCapture = t2Image
                                activeAnalysis = null
                                val gb = UseCaseGroup.Builder()
                                    .addUseCase(t2Preview)
                                    .addUseCase(t2Video)
                                if (t2Image != null) gb.addUseCase(t2Image)
                                if (viewPort != null) gb.setViewPort(viewPort)
                                provider.bindToLifecycle(lifecycleOwner, baseSelector, gb.build())
                            }.getOrElse {
                                // Tier 3: Direct SDR Preview + VideoCapture (+ ImageCapture only on 3-stream HAL) WITHOUT ViewPort or physicalSubId
                                provider.unbindAll()
                                val directPreview = buildDirectSdrPreview()
                                val directVideo = buildDirectSdrVideoCapture()
                                runCatching {
                                    val dv = requireNotNull(directVideo)
                                    val t3Image = if (supportsThreeStreams) buildFreshImageCapture(allowPhysicalSubId = false) else null
                                    activeVideoCapture = dv
                                    activeImageCapture = t3Image
                                    activeAnalysis = null
                                    if (t3Image != null) {
                                        provider.bindToLifecycle(lifecycleOwner, baseSelector, directPreview, dv, t3Image)
                                    } else {
                                        provider.bindToLifecycle(lifecycleOwner, baseSelector, directPreview, dv)
                                    }
                                }.getOrElse {
                                    // Tier 4: Direct SDR Preview + ImageCapture
                                    provider.unbindAll()
                                    val directPreview3 = buildDirectSdrPreview()
                                    val t4Image = buildFreshImageCapture(allowPhysicalSubId = false)
                                    runCatching {
                                        activeVideoCapture = null
                                        activeImageCapture = t4Image
                                        activeAnalysis = null
                                        provider.bindToLifecycle(lifecycleOwner, baseSelector, directPreview3, t4Image)
                                    }.getOrElse {
                                        // Tier 5: Bare minimum guaranteed viewfinder (Direct SDR Preview only)
                                        provider.unbindAll()
                                        val directPreview4 = buildDirectSdrPreview()
                                        activeVideoCapture = null
                                        activeImageCapture = null
                                        activeAnalysis = null
                                        runCatching {
                                            provider.bindToLifecycle(lifecycleOwner, baseSelector, directPreview4)
                                        }.getOrElse { tier5Err ->
                                            if (baseSelector != CameraSelector.DEFAULT_BACK_CAMERA && hasBack) {
                                                // Auxiliary physical/sub UW selector rejected by OEM HAL — blacklist for session & recover cleanly
                                                if (activeUsingPhysicalUltraWide) {
                                                    detectedUltraWideId?.let { rejectedPhysicalUwIds.add(it) }
                                                    physicalUltraWideCameraId = null
                                                }
                                                if (activeUsingLogicalSubUltraWide) {
                                                    detectedSubUwId?.let { rejectedPhysicalUwIds.add(it) }
                                                    logicalSubUltraWideCameraId = null
                                                }
                                                activeUsingPhysicalUltraWide = false
                                                activeUsingLogicalSubUltraWide = false
                                                activeWideUnlockMode = false
                                                requestedLogicalZoom = 1.0f
                                                lastBindRequest = lastBindRequest?.copy(zoomRatio = 1.0f)
                                                lastEmittedCapabilities = null
                                                uwUnlockAttemptedForBind = true
                                                provider.unbindAll()
                                                val safePreview = buildDirectSdrPreview()
                                                val safeVideo = buildDirectSdrVideoCapture()
                                                activeVideoCapture = safeVideo
                                                activeImageCapture = null
                                                activeAnalysis = null
                                                if (safeVideo != null) {
                                                    provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, safePreview, safeVideo)
                                                } else {
                                                    provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, safePreview)
                                                }
                                            } else {
                                                throw tier5Err
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            // Direct zero-StreamSharing bind when no VideoCapture is needed:
                            // binds fresh SurfaceView Preview + ImageCapture (+ optional ImageAnalysis) cleanly.
                            val stillPreview = if (usedInitialPreviewInTier1a || extensionCamera != null) buildConfiguredPreview(allowPhysicalSubId = targetSubPhysicalId != null) else preview
                            val stillImage = if (usedInitialPreviewInTier1a || extensionCamera != null) buildFreshImageCapture(allowPhysicalSubId = targetSubPhysicalId != null) else boundImageCapture
                            val stillAnalysis = if (supportsThreeStreams) boundAnalysis else null
                            runCatching {
                                val preferredMode = preferredPreviewImplementationMode()
                                if (previewView.implementationMode != preferredMode) {
                                    previewView.implementationMode = preferredMode
                                }
                                stillPreview.surfaceProvider = previewView.surfaceProvider
                                activeVideoCapture = null
                                activeImageCapture = stillImage
                                activeAnalysis = stillAnalysis
                                if (stillAnalysis != null) {
                                    provider.bindToLifecycle(lifecycleOwner, baseSelector, stillPreview, stillImage, stillAnalysis)
                                } else {
                                    provider.bindToLifecycle(lifecycleOwner, baseSelector, stillPreview, stillImage)
                                }
                            }.getOrElse {
                                provider.unbindAll()
                                val directPreview3 = buildDirectSdrPreview()
                                val fallbackStill = buildFreshImageCapture(allowPhysicalSubId = false)
                                runCatching {
                                    activeVideoCapture = null
                                    activeImageCapture = fallbackStill
                                    activeAnalysis = null
                                    provider.bindToLifecycle(lifecycleOwner, baseSelector, directPreview3, fallbackStill)
                                }.getOrElse {
                                    provider.unbindAll()
                                    val directPreview4 = buildDirectSdrPreview()
                                    activeVideoCapture = null
                                    activeImageCapture = null
                                    activeAnalysis = null
                                    runCatching {
                                        provider.bindToLifecycle(lifecycleOwner, baseSelector, directPreview4)
                                    }.getOrElse { tier5Err ->
                                        if (baseSelector != CameraSelector.DEFAULT_BACK_CAMERA && hasBack) {
                                            if (activeUsingPhysicalUltraWide) {
                                                detectedUltraWideId?.let { rejectedPhysicalUwIds.add(it) }
                                                physicalUltraWideCameraId = null
                                            }
                                            if (activeUsingLogicalSubUltraWide) {
                                                detectedSubUwId?.let { rejectedPhysicalUwIds.add(it) }
                                                logicalSubUltraWideCameraId = null
                                            }
                                            activeUsingPhysicalUltraWide = false
                                            activeUsingLogicalSubUltraWide = false
                                            activeWideUnlockMode = false
                                            requestedLogicalZoom = 1.0f
                                            lastBindRequest = lastBindRequest?.copy(zoomRatio = 1.0f)
                                            lastEmittedCapabilities = null
                                            uwUnlockAttemptedForBind = true
                                            provider.unbindAll()
                                            val safePreview = buildDirectSdrPreview()
                                            val safeStill = buildFreshImageCapture(allowPhysicalSubId = false)
                                            activeVideoCapture = null
                                            activeImageCapture = safeStill
                                            activeAnalysis = null
                                            provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, safePreview, safeStill)
                                        } else {
                                            throw tier5Err
                                        }
                                    }
                                }
                            }
                        }
                    }

                isGlPreviewEffectActive = glEffectBound
                isVideoCaptureGlEffectActive = glVideoEffectBound
                liveGlProcessor.setHlg10InputActive(useHdr && glEffectBound)
                onGlProcessorActiveChanged(glEffectBound)

                camera = boundCamera
                videoCapture = activeVideoCapture
                imageCapture = activeImageCapture
                imageAnalysis = activeAnalysis
                lastBindSignature = signature
                applyFlashMode(flashMode, lensFacing)
                syncCaptureModeHardwareProfile(captureMode)
                syncHorizonLockHardwareProfile(
                    enabled = qualityConfig.horizontalLockEnabled,
                    captureMode = captureMode,
                    videoStabilizationEnabled = qualityConfig.videoStabilizationEnabled,
                    lensFacing = lensFacing
                )

                val latestDesiredZoom = (lastBindRequest?.zoomRatio ?: requestedLogicalZoom).coerceIn(cachedMinZoom, cachedMaxZoom)
                val initialHwTarget = computeHardwareZoomTarget(boundCamera, latestDesiredZoom)
                val initialCurHw = boundCamera.cameraInfo.zoomState.value?.zoomRatio ?: 1.0f
                if (kotlin.math.abs(initialHwTarget - initialCurHw) > 0.015f) {
                    runCatching { boundCamera.cameraControl.setZoomRatio(initialHwTarget) }
                }

                val observer = Observer<ZoomState> { zoomState ->
                    if (activeUsingPhysicalUltraWide) {
                        cachedMinZoom = physicalUltraWideMinZoom
                        cachedMaxZoom = mainBackMaxZoom.coerceAtLeast(2.0f)
                        val mappedZoom = (zoomState.zoomRatio * physicalUltraWideMinZoom)
                            .coerceIn(physicalUltraWideMinZoom, 0.95f)
                        onZoomChanged(mappedZoom)
                    } else if (activeUsingLogicalSubUltraWide && zoomState.minZoomRatio >= 0.92f) {
                        cachedMinZoom = physicalUltraWideMinZoom
                        cachedMaxZoom = mainBackMaxZoom.coerceAtLeast(2.0f)
                        val mappedZoom = (zoomState.zoomRatio * physicalUltraWideMinZoom)
                            .coerceIn(physicalUltraWideMinZoom, 0.95f)
                        onZoomChanged(mappedZoom)
                    } else {
                        if (lensFacing == CameraLensFacing.BACK && zoomState.minZoomRatio > 0.1f) {
                            mainBackLogicalMinZoom = zoomState.minZoomRatio.coerceAtLeast(0.1f)
                            if (!activeUsingPhysicalUltraWide && zoomState.minZoomRatio < 0.92f) {
                                mainBackHardwareMinZoom = minOf(mainBackHardwareMinZoom, zoomState.minZoomRatio)
                                    .coerceAtLeast(0.1f)
                            }
                        }
                        val obsMin = zoomState.minZoomRatio.coerceAtLeast(0.1f)
                        val resolvedUwFloor = lastLensResolution?.takeIf { it.hasUltrawide }?.minZoomRatio
                        val hwFloor = mainBackHardwareMinZoom.takeIf { it < 0.92f }
                        val hasKnownUwFloor = lensFacing == CameraLensFacing.BACK && hasBack && (
                            physicalUltraWideCameraId != null ||
                                logicalSubUltraWideCameraId != null ||
                                hwFloor != null ||
                                lastLensResolution?.hasUltrawide == true
                            )
                        val backWideFloor = if (hasKnownUwFloor) {
                            hwFloor ?: resolvedUwFloor ?: physicalUltraWideMinZoom
                        } else {
                            obsMin
                        }
                        cachedMinZoom = if (obsMin < 0.92f) obsMin else minOf(obsMin, backWideFloor)
                        cachedMaxZoom = maxOf(zoomState.maxZoomRatio, cachedMinZoom)
                        if (lensFacing == CameraLensFacing.BACK) {
                            mainBackMaxZoom = cachedMaxZoom
                        }

                        // Auto-sync zoom once ZoomState LiveData finishes emitting unlocked <1x range
                        var waitingForInitialUwSync = false
                        if (requestedLogicalZoom < 0.92f && obsMin < 0.92f && !uwInitialZoomSyncedForBind) {
                            uwInitialZoomSyncedForBind = true
                            val targetHw = requestedLogicalZoom.coerceIn(obsMin, zoomState.maxZoomRatio)
                            if (kotlin.math.abs(zoomState.zoomRatio - targetHw) > 0.03f) {
                                waitingForInitialUwSync = true
                                runCatching { boundCamera.cameraControl.setZoomRatio(targetHw) }
                            }
                        }

                        // If this device locked ZoomState >= 1.0f under StreamSharing / PreviewStabilization / 3 streams,
                        // run one silent unlock probe when hardware/EIS hints multi-camera support so 0.6x can be discovered.
                        if (!probingWideUnlock &&
                            !wideZoomUnlockProbedForBack &&
                            lensFacing == CameraLensFacing.BACK &&
                            obsMin >= 0.92f &&
                            mainBackHardwareMinZoom >= 0.92f &&
                            lastLensResolution?.hasUltrawide != true &&
                            requestedLogicalZoom >= 0.92f &&
                            activeRecording == null
                        ) {
                            val hadPotentialHalLock = glEffectBound || wantsOemEis || (activeVideoCapture != null && activeImageCapture != null)
                            val hintsMultiCamOrStabClamp = (detectedBackHardware?.shouldProbeWideUnlock == true) ||
                                (wantsOemEis && supportsPreviewStab)
                            if (hadPotentialHalLock && hintsMultiCamOrStabClamp) {
                                wideZoomUnlockProbedForBack = true
                                probingWideUnlock = true
                                activeWideUnlockMode = true
                                mainExecutor.execute {
                                    val req = lastBindRequest
                                    if (req != null && req.lensFacing == CameraLensFacing.BACK) {
                                        lastBindSignature = null
                                        bindCamera(
                                            lifecycleOwner = req.lifecycleOwner,
                                            previewView = req.previewView,
                                            lensFacing = req.lensFacing,
                                            qualityConfig = req.qualityConfig,
                                            flashMode = req.flashMode,
                                            captureMode = req.captureMode,
                                            nightBoostEnabled = req.nightBoostEnabled,
                                            hasCustomGpuLook = req.hasCustomGpuLook,
                                            zoomRatio = req.zoomRatio,
                                            enableFrameAnalysis = req.enableFrameAnalysis,
                                            onAnalysisFrame = req.onAnalysisFrame,
                                            onCapabilitiesReady = req.onCapabilitiesReady,
                                            onZoomChanged = req.onZoomChanged,
                                            onGlProcessorActiveChanged = req.onGlProcessorActiveChanged,
                                            onPhysicalLensSwitched = req.onPhysicalLensSwitched,
                                            onReady = req.onReady,
                                            onError = req.onError
                                        )
                                    } else {
                                        probingWideUnlock = false
                                        activeWideUnlockMode = false
                                    }
                                }
                            } else if (!hadPotentialHalLock) {
                                wideZoomUnlockProbedForBack = true
                            }
                        } else if (probingWideUnlock) {
                            if (obsMin < 0.92f) {
                                // Unlocked <1x zoom arrived! Cancel timeout, latch minZoom, and restore normal 1x session cleanly.
                                wideProbeTimeoutRunnable?.let { physicalSwitchHandler.removeCallbacks(it) }
                                wideProbeTimeoutRunnable = null
                                probingWideUnlock = false
                                activeWideUnlockMode = requestedLogicalZoom < 0.92f
                                if (requestedLogicalZoom >= 0.92f) {
                                    mainExecutor.execute {
                                        val req = lastBindRequest
                                        if (req != null && req.lensFacing == CameraLensFacing.BACK) {
                                            lastBindSignature = null
                                            bindCamera(
                                                lifecycleOwner = req.lifecycleOwner,
                                                previewView = req.previewView,
                                                lensFacing = req.lensFacing,
                                                qualityConfig = req.qualityConfig,
                                                flashMode = req.flashMode,
                                                captureMode = req.captureMode,
                                                nightBoostEnabled = req.nightBoostEnabled,
                                                hasCustomGpuLook = req.hasCustomGpuLook,
                                                zoomRatio = req.zoomRatio,
                                                enableFrameAnalysis = req.enableFrameAnalysis,
                                                onAnalysisFrame = req.onAnalysisFrame,
                                                onCapabilitiesReady = req.onCapabilitiesReady,
                                                onZoomChanged = req.onZoomChanged,
                                                onGlProcessorActiveChanged = req.onGlProcessorActiveChanged,
                                                onPhysicalLensSwitched = req.onPhysicalLensSwitched,
                                                onReady = req.onReady,
                                                onError = req.onError
                                            )
                                        }
                                    }
                                }
                            } else if (wideProbeTimeoutRunnable == null) {
                                // Give the Camera2 HAL 450ms to publish its unlocked CONTROL_ZOOM_RATIO_RANGE before restoring MAIN.
                                val timeout = Runnable {
                                    wideProbeTimeoutRunnable = null
                                    if (!probingWideUnlock) return@Runnable
                                    probingWideUnlock = false
                                    activeWideUnlockMode = requestedLogicalZoom < 0.92f
                                    if (requestedLogicalZoom >= 0.92f) {
                                        val req = lastBindRequest
                                        if (req != null && req.lensFacing == CameraLensFacing.BACK) {
                                            lastBindSignature = null
                                            bindCamera(
                                                lifecycleOwner = req.lifecycleOwner,
                                                previewView = req.previewView,
                                                lensFacing = req.lensFacing,
                                                qualityConfig = req.qualityConfig,
                                                flashMode = req.flashMode,
                                                captureMode = req.captureMode,
                                                nightBoostEnabled = req.nightBoostEnabled,
                                                hasCustomGpuLook = req.hasCustomGpuLook,
                                                zoomRatio = req.zoomRatio,
                                                enableFrameAnalysis = req.enableFrameAnalysis,
                                                onAnalysisFrame = req.onAnalysisFrame,
                                                onCapabilitiesReady = req.onCapabilitiesReady,
                                                onZoomChanged = req.onZoomChanged,
                                                onGlProcessorActiveChanged = req.onGlProcessorActiveChanged,
                                                onPhysicalLensSwitched = req.onPhysicalLensSwitched,
                                                onReady = req.onReady,
                                                onError = req.onError
                                            )
                                        }
                                    }
                                }
                                wideProbeTimeoutRunnable = timeout
                                physicalSwitchHandler.postDelayed(timeout, 450L)
                            }
                        }

                        // If user requested wide zoom (<0.92x) on back camera, HAL clamped logical min >= 0.92f,
                        // and we haven't retried yet on this bind, swap onto physical standalone/sub UW or unlock EIS/HDR!
                        if (lensFacing == CameraLensFacing.BACK &&
                            requestedLogicalZoom < 0.92f &&
                            obsMin >= 0.92f &&
                            !uwUnlockAttemptedForBind &&
                            activeRecording == null
                        ) {
                            val uwBackend = resolveWideLensAction(
                                requestedZoom = requestedLogicalZoom,
                                logicalHwMinZoom = obsMin,
                                standalonePhysicalUwId = physicalUltraWideCameraId,
                                logicalSubUwId = logicalSubUltraWideCameraId,
                                activeUsingStandaloneUw = activeUsingPhysicalUltraWide,
                                activeUsingLogicalSubUw = activeUsingLogicalSubUltraWide,
                                activeWideUnlockMode = activeWideUnlockMode,
                                activeRecording = false
                            )
                            if (uwBackend != WideLensAction.APPLY_HW_ZOOM) {
                                uwUnlockAttemptedForBind = true
                                mainExecutor.execute {
                                    applyWideLensAction(uwBackend, requestedLogicalZoom)
                                }
                            }
                        }

                        val prevCaps = lastEmittedCapabilities
                        val needsCapsRefresh = prevCaps == null ||
                            (obsMin < 0.92f && (!prevCaps.hasUltraWideLens || kotlin.math.abs(prevCaps.minZoomRatio - obsMin) > 0.04f)) ||
                            (lensFacing == CameraLensFacing.BACK && lastLensResolution?.hasUltrawide == true && !prevCaps.hasUltraWideLens) ||
                            (lensFacing == CameraLensFacing.BACK && mainBackHardwareMinZoom < prevCaps.minZoomRatio - 0.04f) ||
                            kotlin.math.abs(prevCaps.maxZoomRatio - cachedMaxZoom) > 0.25f
                        if (needsCapsRefresh) {
                            val capsInfo = if (!activeUsingPhysicalUltraWide && !activeUsingLogicalSubUltraWide) {
                                boundCamera.cameraInfo
                            } else {
                                mainBackInfo ?: boundCamera.cameraInfo
                            }
                            val updatedCaps = queryCapabilities(
                                cameraInfo = capsInfo,
                                hasBack = hasBack,
                                hasFront = hasFront,
                                lensFacing = lensFacing,
                                hasSeparatePhysicalUltraWide = hasHardwareUwBackend || mainBackHardwareMinZoom < 0.92f,
                                extMgr = extMgr,
                                selectorForExt = selector
                            )
                            if (updatedCaps != lastEmittedCapabilities) {
                                lastEmittedCapabilities = updatedCaps
                                (lastBindRequest?.onCapabilitiesReady ?: onCapabilitiesReady)(updatedCaps)
                            }
                        }

                        val hwMin = zoomState.minZoomRatio
                        val preserveSoftwareWide = lensFacing == CameraLensFacing.BACK &&
                            requestedLogicalZoom < 0.92f &&
                            ((hwMin >= 0.92f && zoomState.zoomRatio <= hwMin + 0.02f) || waitingForInitialUwSync)
                        onZoomChanged(if (preserveSoftwareWide) requestedLogicalZoom else zoomState.zoomRatio)
                    }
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

    @OptIn(ExperimentalCamera2Interop::class)
    private fun pickBestHardwarePreviewSize(
        cameraInfo: CameraInfo?,
        resolvedResolution: CameraResolution
    ): AndroidSize {
        val maxDesiredLongEdge = when (resolvedResolution) {
            CameraResolution.UHD_8K, CameraResolution.UHD_4K -> 2560
            CameraResolution.QHD_1440P -> 2560
            CameraResolution.FHD_1080P -> 1920
            CameraResolution.HD_720P -> 1920
        }
        val c2Info = runCatching { cameraInfo?.let { Camera2CameraInfo.from(it) } }.getOrNull()
        val streamMap = runCatching {
            c2Info?.getCameraCharacteristic(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
        }.getOrNull()
        val sizes = runCatching {
            streamMap?.getOutputSizes(android.graphics.SurfaceTexture::class.java)?.toList().orEmpty()
        }.getOrDefault(emptyList())

        val preferred16x9 = sizes
            .filter { s ->
                val longEdge = maxOf(s.width, s.height)
                val shortEdge = minOf(s.width, s.height)
                val ratio = longEdge.toFloat() / shortEdge.coerceAtLeast(1).toFloat()
                longEdge in 1280..maxDesiredLongEdge && ratio in 1.65f..1.90f
            }
            .maxByOrNull { it.width.toLong() * it.height.toLong() }

        return preferred16x9 ?: AndroidSize(1920, 1080)
    }

    private fun computeTargetVideoBitrateBps(
        resolution: CameraResolution,
        fps: Int,
        useHdr: Boolean
    ): Int {
        val baseMbps = when (resolution) {
            CameraResolution.UHD_8K -> 100.0
            CameraResolution.UHD_4K -> 60.0
            CameraResolution.QHD_1440P -> 36.0
            CameraResolution.FHD_1080P -> 24.0
            CameraResolution.HD_720P -> 12.0
        }
        val fpsFactor = when {
            fps >= 120 -> 1.85
            fps >= 60 -> 1.38
            fps <= 24 -> 0.92
            else -> 1.0
        }
        val hdrFactor = if (useHdr) 1.25 else 1.0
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
        val regularRanges: List<Range<Int>> = runCatching {
            c2Info?.getCameraCharacteristic(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)
        }.getOrNull()?.toList().orEmpty()

        // Standard CameraX Preview + VideoCapture sessions only accept ranges from
        // CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES (passing constrained high-speed 120/240 ranges
        // that aren't in regular AE ranges causes Camera2 session rejection on many OEMs).
        return selectSharpHardwareFpsRange(
            availableRanges = regularRanges,
            targetFps = targetFps,
            preferHighSpeed = preferHighSpeed,
            preferLockedFps = preferLockedFps
        )
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun applyCamera2ProTuning(
        previewBuilder: Preview.Builder,
        cameraInfo: CameraInfo?,
        fpsRange: Range<Int>,
        enableHardwareOis: Boolean,
        enableOemVideoStabilization: Boolean,
        captureMode: CameraCaptureMode,
        lensFacing: CameraLensFacing
    ) {
        runCatching {
            val extender = Camera2Interop.Extender(previewBuilder)
            val c2Info = cameraInfo?.let { runCatching { Camera2CameraInfo.from(it) }.getOrNull() }
            val availFpsRanges = c2Info?.getCameraCharacteristic(
                CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES
            )
            if (availFpsRanges != null && fpsRange in availFpsRanges) {
                extender.setCaptureRequestOption(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, fpsRange)
            }
            val afModes = c2Info?.getCameraCharacteristic(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES)
            val targetAfMode = if (captureMode.isStillCaptureMode) {
                CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE
            } else {
                CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO
            }
            if (afModes != null && targetAfMode in afModes) {
                extender.setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE, targetAfMode)
            }
            val antibandingModes = c2Info?.getCameraCharacteristic(
                CameraCharacteristics.CONTROL_AE_AVAILABLE_ANTIBANDING_MODES
            )
            if (antibandingModes != null && CaptureRequest.CONTROL_AE_ANTIBANDING_MODE_AUTO in antibandingModes) {
                extender.setCaptureRequestOption(
                    CaptureRequest.CONTROL_AE_ANTIBANDING_MODE,
                    CaptureRequest.CONTROL_AE_ANTIBANDING_MODE_AUTO
                )
            }
            val awbModes = c2Info?.getCameraCharacteristic(CameraCharacteristics.CONTROL_AWB_AVAILABLE_MODES)
            if (awbModes != null && CaptureRequest.CONTROL_AWB_MODE_AUTO in awbModes) {
                extender.setCaptureRequestOption(
                    CaptureRequest.CONTROL_AWB_MODE,
                    CaptureRequest.CONTROL_AWB_MODE_AUTO
                )
            }

            val highSpeedOr60 = fpsRange.upper >= 60

            // Preserve full OEM ISP color science, denoising, lens distortion correction, shading,
            // hot-pixel removal, local tone mapping, and sharpness matched to frame-rate budget!
            val availNr = c2Info?.getCameraCharacteristic(CameraCharacteristics.NOISE_REDUCTION_AVAILABLE_NOISE_REDUCTION_MODES)
            if (availNr != null) {
                val targetNr = if (!highSpeedOr60 && CaptureRequest.NOISE_REDUCTION_MODE_HIGH_QUALITY in availNr) {
                    CaptureRequest.NOISE_REDUCTION_MODE_HIGH_QUALITY
                } else if (CaptureRequest.NOISE_REDUCTION_MODE_FAST in availNr) {
                    CaptureRequest.NOISE_REDUCTION_MODE_FAST
                } else null
                if (targetNr != null) {
                    extender.setCaptureRequestOption(CaptureRequest.NOISE_REDUCTION_MODE, targetNr)
                }
            }

            val availEdge = c2Info?.getCameraCharacteristic(CameraCharacteristics.EDGE_AVAILABLE_EDGE_MODES)
            if (availEdge != null) {
                val targetEdge = if (!highSpeedOr60 && CaptureRequest.EDGE_MODE_HIGH_QUALITY in availEdge) {
                    CaptureRequest.EDGE_MODE_HIGH_QUALITY
                } else if (CaptureRequest.EDGE_MODE_FAST in availEdge) {
                    CaptureRequest.EDGE_MODE_FAST
                } else null
                if (targetEdge != null) {
                    extender.setCaptureRequestOption(CaptureRequest.EDGE_MODE, targetEdge)
                }
            }

            // Enable high-quality chromatic aberration, hot-pixel, and lens shading correction when within frame budget,
            // while leaving TONEMAP_MODE under OEM ISP auto control so HDR+ & vibrant color science stay vivid.
            val availAberration = c2Info?.getCameraCharacteristic(CameraCharacteristics.COLOR_CORRECTION_AVAILABLE_ABERRATION_MODES)
            if (availAberration != null) {
                val targetAberration = if (!highSpeedOr60 && CaptureRequest.COLOR_CORRECTION_ABERRATION_MODE_HIGH_QUALITY in availAberration) {
                    CaptureRequest.COLOR_CORRECTION_ABERRATION_MODE_HIGH_QUALITY
                } else if (CaptureRequest.COLOR_CORRECTION_ABERRATION_MODE_FAST in availAberration) {
                    CaptureRequest.COLOR_CORRECTION_ABERRATION_MODE_FAST
                } else null
                if (targetAberration != null) {
                    extender.setCaptureRequestOption(CaptureRequest.COLOR_CORRECTION_ABERRATION_MODE, targetAberration)
                }
            }

            val availHotPixel = c2Info?.getCameraCharacteristic(CameraCharacteristics.HOT_PIXEL_AVAILABLE_HOT_PIXEL_MODES)
            if (availHotPixel != null) {
                val targetHotPixel = if (!highSpeedOr60 && CaptureRequest.HOT_PIXEL_MODE_HIGH_QUALITY in availHotPixel) {
                    CaptureRequest.HOT_PIXEL_MODE_HIGH_QUALITY
                } else if (CaptureRequest.HOT_PIXEL_MODE_FAST in availHotPixel) {
                    CaptureRequest.HOT_PIXEL_MODE_FAST
                } else null
                if (targetHotPixel != null) {
                    extender.setCaptureRequestOption(CaptureRequest.HOT_PIXEL_MODE, targetHotPixel)
                }
            }

            val availShading = c2Info?.getCameraCharacteristic(CameraCharacteristics.SHADING_AVAILABLE_MODES)
            if (availShading != null) {
                val targetShading = if (!highSpeedOr60 && CaptureRequest.SHADING_MODE_HIGH_QUALITY in availShading) {
                    CaptureRequest.SHADING_MODE_HIGH_QUALITY
                } else if (CaptureRequest.SHADING_MODE_FAST in availShading) {
                    CaptureRequest.SHADING_MODE_FAST
                } else null
                if (targetShading != null) {
                    extender.setCaptureRequestOption(CaptureRequest.SHADING_MODE, targetShading)
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val availDist = c2Info?.getCameraCharacteristic(CameraCharacteristics.DISTORTION_CORRECTION_AVAILABLE_MODES)
                if (availDist != null) {
                    val targetDist = if (!highSpeedOr60 && CaptureRequest.DISTORTION_CORRECTION_MODE_HIGH_QUALITY in availDist) {
                        CaptureRequest.DISTORTION_CORRECTION_MODE_HIGH_QUALITY
                    } else if (CaptureRequest.DISTORTION_CORRECTION_MODE_FAST in availDist) {
                        CaptureRequest.DISTORTION_CORRECTION_MODE_FAST
                    } else null
                    if (targetDist != null) {
                        extender.setCaptureRequestOption(CaptureRequest.DISTORTION_CORRECTION_MODE, targetDist)
                    }
                }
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
                    runCatching {
                        val now = SystemClock.uptimeMillis()
                        // 1. Hardware Face Detection -> lock-free 60fps OpenGL portrait anchor sync
                        val faces = result.get(CaptureResult.STATISTICS_FACES)
                        val refRegion = result.get(CaptureResult.SCALER_CROP_REGION)?.takeIf {
                            it.width() > 0 && it.height() > 0
                        } ?: activeArray
                        val sortedFaces = faces
                            ?.sortedByDescending { f ->
                                val b = f.bounds
                                b.width().toLong() * b.height().toLong()
                            }
                            ?.take(3)
                            .orEmpty()
                        val primaryFace = sortedFaces.firstOrNull()
                        if (primaryFace != null && refRegion != null && refRegion.width() > 0 && refRegion.height() > 0) {
                            fun mapFaceToDisplayNorm(
                                b: android.graphics.Rect
                            ): Pair<android.graphics.RectF, FloatArray> {
                                val sx = ((b.exactCenterX() - refRegion.left) / refRegion.width().toFloat()).coerceIn(0.03f, 0.97f)
                                val sy = ((b.exactCenterY() - refRegion.top) / refRegion.height().toFloat()).coerceIn(0.03f, 0.97f)
                                val sw = (b.width().toFloat() / refRegion.width().toFloat()).coerceIn(0.06f, 0.80f)
                                val sh = (b.height().toFloat() / refRegion.height().toFloat()).coerceIn(0.06f, 0.80f)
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
                                val cx = (if (isFront) 1f - dispXRaw else dispXRaw).coerceIn(0.05f, 0.95f)
                                val cy = dispYTopDown.coerceIn(0.05f, 0.95f)
                                val hw = (dispW * 0.56f).coerceIn(0.06f, 0.38f)
                                val hh = (dispH * 0.58f).coerceIn(0.07f, 0.40f)
                                val rect = android.graphics.RectF(
                                    (cx - hw).coerceIn(0.02f, 0.92f),
                                    (cy - hh).coerceIn(0.02f, 0.92f),
                                    (cx + hw).coerceIn(0.08f, 0.98f),
                                    (cy + hh).coerceIn(0.08f, 0.98f)
                                )
                                return rect to floatArrayOf(cx, 1f - cy, dispW, dispH)
                            }

                            val smoothResultList = ArrayList<CameraTrackedTargetBox>(sortedFaces.size)
                            val activeKeys = HashSet<String>(sortedFaces.size)
                            sortedFaces.forEachIndexed { idx, face ->
                                val (rawRect, rawVec) = mapFaceToDisplayNorm(face.bounds)
                                val rawId = face.id.takeIf { it >= 0 }?.toString() ?: "slot_$idx"
                                val trackKey = "face_$rawId"
                                activeKeys.add(trackKey)
                                val prev = smoothedFaceTracks[trackKey]
                                val smoothedArr = if (prev != null && (now - prev.lastSeenMs) < 900L) {
                                    smoothFaceBoxBounds(
                                        prevLeft = prev.left,
                                        prevTop = prev.top,
                                        prevRight = prev.right,
                                        prevBottom = prev.bottom,
                                        targetLeft = rawRect.left,
                                        targetTop = rawRect.top,
                                        targetRight = rawRect.right,
                                        targetBottom = rawRect.bottom
                                    )
                                } else {
                                    floatArrayOf(rawRect.left, rawRect.top, rawRect.right, rawRect.bottom)
                                }
                                val smL = smoothedArr[0]
                                val smT = smoothedArr[1]
                                val smR = smoothedArr[2]
                                val smB = smoothedArr[3]
                                smoothedFaceTracks[trackKey] = SmoothedFaceTrack(
                                    left = smL,
                                    top = smT,
                                    right = smR,
                                    bottom = smB,
                                    lastSeenMs = now
                                )
                                if (idx == 0) {
                                    smoothedFaceX = ((smL + smR) * 0.5f).coerceIn(0.08f, 0.92f)
                                    smoothedFaceY = (1f - ((smT + smB) * 0.5f)).coerceIn(0.12f, 0.92f)
                                    smoothedFaceRx = (((smR - smL) * 0.5f) * 0.92f).coerceIn(0.09f, 0.34f)
                                    smoothedFaceRy = (((smB - smT) * 0.5f) * 0.92f).coerceIn(0.11f, 0.36f)
                                    if (smoothedFaceX.isNaN() || smoothedFaceY.isNaN()) {
                                        smoothedFaceX = rawVec[0].coerceIn(0.08f, 0.92f)
                                        smoothedFaceY = rawVec[1].coerceIn(0.12f, 0.92f)
                                    }
                                }
                                smoothResultList += CameraTrackedTargetBox(
                                    id = trackKey,
                                    left = smL,
                                    top = smT,
                                    right = smR,
                                    bottom = smB,
                                    label = if (idx == 0) "FACE" else "FACE ${idx + 1}",
                                    isFace = true,
                                    confidence = (face.score.coerceIn(0, 100) / 100f).takeIf { it > 0f } ?: 1f
                                )
                            }
                            smoothedFaceTracks.entries.removeIf { it.key !in activeKeys && (now - it.value.lastSeenMs) > 900L }
                            lastFaceSeenMs = now
                            liveGlProcessor.updateHardwarePortraitFace(
                                hasFace = true,
                                centerX = smoothedFaceX,
                                centerY = smoothedFaceY,
                                radiusX = smoothedFaceRx,
                                radiusY = smoothedFaceRy
                            )
                            if (now - lastTrackedFacesEmitMs >= 28L) {
                                lastTrackedFacesEmitMs = now
                                _trackedFaces.value = smoothResultList
                            }
                        } else if (now - lastFaceSeenMs > 900L) {
                            smoothedFaceTracks.clear()
                            liveGlProcessor.updateHardwarePortraitFace(
                                hasFace = false,
                                centerX = 0.5f,
                                centerY = 0.60f,
                                radiusX = 0.16f,
                                radiusY = 0.20f
                            )
                            if (_trackedFaces.value.isNotEmpty()) {
                                _trackedFaces.value = emptyList()
                            }
                        }

                        // 2. Live physical focus/aperture depth modulation for GPU optical bokeh + throttled DSLR telemetry
                        val focusDist = result.get(CaptureResult.LENS_FOCUS_DISTANCE) ?: 0f
                        val aperture = result.get(CaptureResult.LENS_APERTURE) ?: 0f
                        liveGlProcessor.updateHardwareFocusDepth(focusDist, aperture)

                        if (now - lastTelemetryEmitMs >= 165L) {
                            lastTelemetryEmitMs = now
                            val iso = result.get(CaptureResult.SENSOR_SENSITIVITY) ?: 0
                            val expNs = result.get(CaptureResult.SENSOR_EXPOSURE_TIME) ?: 0L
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
                }
            })

            if (c2Info != null) {
                val oisModes = c2Info.getCameraCharacteristic(
                    CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION
                )
                if (enableHardwareOis && oisModes != null && CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_ON in oisModes) {
                    extender.setCaptureRequestOption(
                        CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE,
                        CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_ON
                    )
                }
                val stabModes = c2Info.getCameraCharacteristic(
                    CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES
                )
                if (enableOemVideoStabilization) {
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
                } else if (stabModes != null && CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_OFF in stabModes) {
                    // Explicitly disable OEM EIS during custom Horizon Lock so hidden EIS crop/smoothing
                    // never fights GPU counter-rotation math while hardware OIS stays ON.
                    extender.setCaptureRequestOption(
                        CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE,
                        CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_OFF
                    )
                }
            }
        }
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun syncCameraTimestampSource(cameraInfo: CameraInfo?) {
        val tsSource = runCatching {
            cameraInfo?.let {
                Camera2CameraInfo.from(it).getCameraCharacteristic(
                    CameraCharacteristics.SENSOR_INFO_TIMESTAMP_SOURCE
                )
            }
        }.getOrNull()
        val usesRealtime = tsSource == CameraCharacteristics.SENSOR_INFO_TIMESTAMP_SOURCE_REALTIME
        horizonGyroBuffer?.setCameraUsesRealtimeClock(usesRealtime)
    }

    /**
     * Dynamically syncs hardware OIS ON + OEM EIS OFF and automatic Ultrawide FOV preservation
     * whenever Gyroscopic Horizon Lock is toggled ON/OFF — with ZERO CameraX unbind/rebind flicker!
     */
    @OptIn(ExperimentalCamera2Interop::class)
    fun syncHorizonLockHardwareProfile(
        enabled: Boolean,
        captureMode: CameraCaptureMode,
        videoStabilizationEnabled: Boolean,
        lensFacing: CameraLensFacing
    ) {
        liveGlProcessor.setHorizonLockEnabled(enabled)
        liveGlProcessor.setLensFacingFront(lensFacing == CameraLensFacing.FRONT)
        liveGlProcessor.setConstantCropFor360(captureMode == CameraCaptureMode.ACTION)

        val cam = camera ?: return
        runCatching {
            val c2Control = Camera2CameraControl.from(cam.cameraControl)
            val c2Info = Camera2CameraInfo.from(cam.cameraInfo)
            val opts = CaptureRequestOptions.Builder()
            val oisModes = c2Info.getCameraCharacteristic(
                CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION
            )
            if ((enabled || videoStabilizationEnabled) &&
                oisModes != null &&
                CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_ON in oisModes
            ) {
                opts.setCaptureRequestOption(
                    CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE,
                    CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_ON
                )
            }
            val stabModes = c2Info.getCameraCharacteristic(
                CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES
            )
            if (enabled) {
                if (stabModes != null && CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_OFF in stabModes) {
                    // Force OEM EIS OFF so hidden HAL crop/warp does not fight GPU horizon rotation
                    opts.setCaptureRequestOption(
                        CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE,
                        CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_OFF
                    )
                }
            } else if (videoStabilizationEnabled) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    stabModes != null &&
                    CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_PREVIEW_STABILIZATION in stabModes
                ) {
                    opts.setCaptureRequestOption(
                        CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE,
                        CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_PREVIEW_STABILIZATION
                    )
                } else if (stabModes != null && CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_ON in stabModes) {
                    opts.setCaptureRequestOption(
                        CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE,
                        CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_ON
                    )
                }
            } else if (stabModes != null && CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_OFF in stabModes) {
                opts.setCaptureRequestOption(
                    CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE,
                    CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_OFF
                )
            }
            c2Control.addCaptureRequestOptions(opts.build())
        }

        // Tier 1 Ultrawide FOV preservation: on logical multi-cam rear lenses (minZoomRatio < 0.9f),
        // smoothly widen to ultrawide when Horizon Lock turns ON so inscribed-rectangle cropping
        // still preserves a natural ~1x wide field of view (zero rebind flicker).
        if (lensFacing == CameraLensFacing.BACK && mainBackLogicalMinZoom < 0.9f) {
            val currentZoom = cam.cameraInfo.zoomState.value?.zoomRatio ?: 1.0f
            if (enabled && currentZoom in 0.92f..1.18f) {
                val uwZoom = mainBackLogicalMinZoom.coerceIn(0.5f, 0.85f)
                autoWidenedForHorizonLock = true
                cam.cameraControl.setZoomRatio(uwZoom)
            } else if (!enabled && autoWidenedForHorizonLock) {
                autoWidenedForHorizonLock = false
                if (currentZoom < 0.92f) {
                    cam.cameraControl.setZoomRatio(1.0f)
                }
            }
        } else if (!enabled) {
            autoWidenedForHorizonLock = false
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
            val afModes = c2Info.getCameraCharacteristic(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES)
            val targetAf = if (captureMode.isStillCaptureMode) {
                CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE
            } else {
                CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO
            }
            if (afModes != null && targetAf in afModes) {
                opts.setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE, targetAf)
            }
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
            val availControlModes = c2Info.getCameraCharacteristic(CameraCharacteristics.CONTROL_AVAILABLE_MODES)
            if (availControlModes != null && CaptureRequest.CONTROL_MODE_AUTO in availControlModes) {
                opts.setCaptureRequestOption(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO)
            }
            c2Control.addCaptureRequestOptions(opts.build())
        }
    }

    /**
     * Applies Camera2 Manual Pro Controls (ISO, Shutter Speed, Manual Focus Distance, and Manual Kelvin WB).
     * When [isProMode] is false or parameters are null ("AUTO"), cleanly restores automatic Camera2 AE/AF/AWB
     * and clears GPU fallback WB multipliers.
     */
    @OptIn(ExperimentalCamera2Interop::class)
    fun applyManualProControls(
        config: ManualProConfig,
        isProMode: Boolean,
        currentTelemetry: HardwareDslrTelemetry = _dslrTelemetry.value
    ) {
        val cam = camera ?: return
        if (!isProMode && !wasProModeActive) {
            liveGlProcessor.updateManualWbKelvin(null)
            return
        }
        runCatching {
            val c2Control = Camera2CameraControl.from(cam.cameraControl)
            val c2Info = Camera2CameraInfo.from(cam.cameraInfo)
            val opts = CaptureRequestOptions.Builder()
            val availCaps = c2Info.getCameraCharacteristic(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
            val hwManualSensor = availCaps?.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR) == true
            val minFocusDist = c2Info.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) ?: 0f
            val awbModes = c2Info.getCameraCharacteristic(CameraCharacteristics.CONTROL_AWB_AVAILABLE_MODES)
            val aeModes = c2Info.getCameraCharacteristic(CameraCharacteristics.CONTROL_AE_AVAILABLE_MODES)
            val afModes = c2Info.getCameraCharacteristic(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES)
            val hwManualAwb = awbModes != null && CaptureRequest.CONTROL_AWB_MODE_OFF in awbModes

            if (!isProMode) {
                wasProModeActive = false
                if (aeModes != null && CaptureRequest.CONTROL_AE_MODE_ON in aeModes) {
                    opts.setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
                }
                if (afModes != null && CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO in afModes) {
                    opts.setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO)
                }
                if (awbModes != null && CaptureRequest.CONTROL_AWB_MODE_AUTO in awbModes) {
                    opts.setCaptureRequestOption(CaptureRequest.CONTROL_AWB_MODE, CaptureRequest.CONTROL_AWB_MODE_AUTO)
                }
                opts.setCaptureRequestOption(CaptureRequest.COLOR_CORRECTION_MODE, CaptureRequest.COLOR_CORRECTION_MODE_FAST)
                liveGlProcessor.updateManualWbKelvin(null)
                c2Control.setCaptureRequestOptions(opts.build())
                return
            }
            wasProModeActive = true

            // 1. Manual ISO + Shutter Speed (requires Camera2 AE_MODE_OFF)
            if (hwManualSensor && config.hasManualExposure) {
                val isoRange = c2Info.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)
                val expRange = c2Info.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)
                val targetIso = (config.iso ?: currentTelemetry.iso.takeIf { it > 0 } ?: 200)
                    .let { v -> if (isoRange != null) v.coerceIn(isoRange.lower, isoRange.upper) else v.coerceIn(50, 6400) }
                val targetExpNs = (config.shutterSpeedNs ?: currentTelemetry.exposureTimeNs.takeIf { it > 0L } ?: 16_666_666L)
                    .let { v -> if (expRange != null) v.coerceIn(expRange.lower, expRange.upper) else v.coerceIn(100_000L, 500_000_000L) }
                opts.setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF)
                opts.setCaptureRequestOption(CaptureRequest.SENSOR_SENSITIVITY, targetIso)
                opts.setCaptureRequestOption(CaptureRequest.SENSOR_EXPOSURE_TIME, targetExpNs)
            } else {
                opts.setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
            }

            // 2. Manual Focus Distance (diopters: 0.0 = infinity .. minFocusDist = macro)
            if (minFocusDist > 0.05f && config.focusDistanceDiopters != null) {
                opts.setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF)
                opts.setCaptureRequestOption(
                    CaptureRequest.LENS_FOCUS_DISTANCE,
                    config.focusDistanceDiopters.coerceIn(0f, minFocusDist)
                )
            } else {
                val useVideoAf = config.proSubModeVideo && lastBindRequest?.captureMode != CameraCaptureMode.PORTRAIT
                opts.setCaptureRequestOption(
                    CaptureRequest.CONTROL_AF_MODE,
                    if (useVideoAf) CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO else CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE
                )
            }

            // 3. Manual Kelvin White Balance (Camera2 RggbChannelVector when supported + GPU fallback)
            val wbKelvin = config.whiteBalanceKelvin
            if (wbKelvin != null) {
                val (rGain, gGain, bGain) = com.kimo.feature.camera.effects.CameraLiveGlSurfaceProcessor.kelvinToRgbMultipliers(wbKelvin)
                if (hwManualAwb && hwManualSensor) {
                    opts.setCaptureRequestOption(CaptureRequest.CONTROL_AWB_MODE, CaptureRequest.CONTROL_AWB_MODE_OFF)
                    opts.setCaptureRequestOption(
                        CaptureRequest.COLOR_CORRECTION_MODE,
                        CaptureRequest.COLOR_CORRECTION_MODE_TRANSFORM_MATRIX
                    )
                    opts.setCaptureRequestOption(
                        CaptureRequest.COLOR_CORRECTION_GAINS,
                        android.hardware.camera2.params.RggbChannelVector(rGain, gGain, gGain, bGain)
                    )
                    liveGlProcessor.updateManualWbKelvin(null)
                } else {
                    opts.setCaptureRequestOption(CaptureRequest.CONTROL_AWB_MODE, CaptureRequest.CONTROL_AWB_MODE_AUTO)
                    liveGlProcessor.updateManualWbKelvin(wbKelvin)
                }
            } else {
                opts.setCaptureRequestOption(CaptureRequest.CONTROL_AWB_MODE, CaptureRequest.CONTROL_AWB_MODE_AUTO)
                opts.setCaptureRequestOption(CaptureRequest.COLOR_CORRECTION_MODE, CaptureRequest.COLOR_CORRECTION_MODE_FAST)
                liveGlProcessor.updateManualWbKelvin(null)
            }

            c2Control.setCaptureRequestOptions(opts.build())
        }
    }

    /**
     * Resilient hardware-gated CameraX ConcurrentCamera binding for Dual-Camera & Multi-Panel Mode.
     *
     * Fixes hardware binding failures by:
     * 1. Selecting the exact [CameraInfo.cameraSelector] returned by [ProcessCameraProvider.availableConcurrentCameraInfos]
     *    (instead of a generic lens-facing selector that may resolve to a non-concurrent logical camera).
     * 2. Cascading gracefully from (Preview + VideoCapture HD) -> (Preview + ImageCapture) -> (Preview + Preview)
     *    so devices with strict 2-stream concurrent ISP ceilings still render live Dual-Camera smoothly.
     * 3. Signaling [onFallbackSingleLens] cleanly when concurrent hardware isn't supported instead of crashing
     *    or leaving the primary viewfinder black/unbound.
     */
    fun bindDualConcurrentCamera(
        lifecycleOwner: LifecycleOwner,
        primaryPreviewView: PreviewView,
        secondaryPreviewView: PreviewView,
        swapped: Boolean,
        onBound: (hasConcurrentDualHardware: Boolean) -> Unit,
        onFallbackSingleLens: (String) -> Unit
    ) {
        val provider = cameraProvider
        if (provider == null) {
            val future = CameraWarmupHolder.getOrRequestProviderFuture(context)
            future.addListener({
                val resolved = runCatching { future.get() }.getOrNull()
                if (resolved != null) {
                    cameraProvider = resolved
                    bindDualConcurrentCamera(
                        lifecycleOwner = lifecycleOwner,
                        primaryPreviewView = primaryPreviewView,
                        secondaryPreviewView = secondaryPreviewView,
                        swapped = swapped,
                        onBound = onBound,
                        onFallbackSingleLens = onFallbackSingleLens
                    )
                } else {
                    onFallbackSingleLens("Single-lens multi-panel mode active")
                }
            }, mainExecutor)
            return
        }
        val concurrentSets = runCatching { provider.availableConcurrentCameraInfos }.getOrDefault(emptyList())
        val pair = concurrentSets.firstOrNull { infos ->
            val hasFront = infos.any { it.lensFacing == CameraSelector.LENS_FACING_FRONT }
            val hasBack = infos.any { it.lensFacing == CameraSelector.LENS_FACING_BACK }
            hasFront && hasBack
        }
        if (pair == null) {
            dualCameraBound = false
            dualConcurrentCamera = null
            onFallbackSingleLens("Live Multi-Panel Split (tap any frame to freeze or swap lens)")
            return
        }

        val backInfo = pair.first { it.lensFacing == CameraSelector.LENS_FACING_BACK }
        val frontInfo = pair.first { it.lensFacing == CameraSelector.LENS_FACING_FRONT }
        val primarySelector = if (swapped) frontInfo.cameraSelector else backInfo.cameraSelector
        val secondarySelector = if (swapped) backInfo.cameraSelector else frontInfo.cameraSelector

        primaryPreviewView.implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        secondaryPreviewView.implementationMode = PreviewView.ImplementationMode.COMPATIBLE

        fun attemptBind(includeVideo: Boolean, includeImage: Boolean): ConcurrentCamera? {
            return runCatching {
                val primaryPreview = Preview.Builder().build().apply {
                    surfaceProvider = primaryPreviewView.surfaceProvider
                }
                val secondaryPreview = Preview.Builder().build().apply {
                    surfaceProvider = secondaryPreviewView.surfaceProvider
                }
                val primaryGroupBuilder = UseCaseGroup.Builder().addUseCase(primaryPreview)
                var boundVideo: VideoCapture<Recorder>? = null
                var boundImage: ImageCapture? = null

                if (includeVideo) {
                    val primaryCamInfo = runCatching { provider.getCameraInfo(primarySelector) }.getOrNull()
                    val primaryC2Info = runCatching { primaryCamInfo?.let { Camera2CameraInfo.from(it) } }.getOrNull()
                    val primaryOutputSizes = runCatching {
                        primaryC2Info?.getCameraCharacteristic(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
                            ?.getOutputSizes(android.media.MediaRecorder::class.java)
                            ?.toList()
                            .orEmpty()
                    }.getOrDefault(emptyList())
                    val primaryVideoCaps = resolveCachedVideoCapabilities(
                        cameraInfo = primaryCamInfo,
                        c2Info = primaryC2Info,
                        outputSizes = primaryOutputSizes
                    )
                    if (primaryVideoCaps.hasEncoderProfiles) {
                        val primaryRecorder = Recorder.Builder()
                            .setQualitySelector(
                                QualitySelector.from(
                                    primaryVideoCaps.supportedQualities.firstOrNull() ?: Quality.HD,
                                    FallbackStrategy.lowerQualityOrHigherThan(Quality.SD)
                                )
                            )
                            .build()
                        boundVideo = VideoCapture.withOutput(primaryRecorder)
                        primaryGroupBuilder.addUseCase(boundVideo)
                    } else if (includeImage) {
                        boundImage = ImageCapture.Builder()
                            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                            .build()
                        primaryGroupBuilder.addUseCase(boundImage)
                    }
                } else if (includeImage) {
                    boundImage = ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                        .build()
                    primaryGroupBuilder.addUseCase(boundImage)
                }

                val primaryConfig = ConcurrentCamera.SingleCameraConfig(
                    primarySelector,
                    primaryGroupBuilder.build(),
                    lifecycleOwner
                )
                val secondaryConfig = ConcurrentCamera.SingleCameraConfig(
                    secondarySelector,
                    UseCaseGroup.Builder().addUseCase(secondaryPreview).build(),
                    lifecycleOwner
                )
                provider.unbindAll()
                lastBindSignature = null
                val concurrent = provider.bindToLifecycle(listOf(primaryConfig, secondaryConfig))
                dualConcurrentCamera = concurrent
                dualCameraBound = true
                boundSecondaryPreviewView = secondaryPreviewView
                camera = concurrent.cameras.firstOrNull()
                videoCapture = boundVideo
                imageCapture = boundImage
                isGlPreviewEffectActive = false
                concurrent
            }.getOrNull()
        }

        val bound = attemptBind(includeVideo = true, includeImage = false)
            ?: attemptBind(includeVideo = false, includeImage = true)
            ?: attemptBind(includeVideo = false, includeImage = false)

        if (bound != null) {
            onBound(true)
        } else {
            dualCameraBound = false
            dualConcurrentCamera = null
            boundSecondaryPreviewView = null
            lastBindSignature = null
            onFallbackSingleLens("Live Multi-Panel Split (single-ISP device)")
        }
    }

    fun unbindDualConcurrentCamera(unbindProvider: Boolean = false) {
        boundSecondaryPreviewView = null
        if (!dualCameraBound && dualConcurrentCamera == null) return
        dualCameraBound = false
        dualConcurrentCamera = null
        lastBindSignature = null
        if (unbindProvider) {
            runCatching { cameraProvider?.unbindAll() }
        }
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun applyImageCaptureQualityTuning(
        imageCaptureBuilder: ImageCapture.Builder,
        cameraInfo: CameraInfo?
    ) {
        runCatching {
            val extender = Camera2Interop.Extender(imageCaptureBuilder)
            val c2Info = cameraInfo?.let { runCatching { Camera2CameraInfo.from(it) }.getOrNull() }
            val availNr = c2Info?.getCameraCharacteristic(CameraCharacteristics.NOISE_REDUCTION_AVAILABLE_NOISE_REDUCTION_MODES)
            if (availNr != null && CaptureRequest.NOISE_REDUCTION_MODE_HIGH_QUALITY in availNr) {
                extender.setCaptureRequestOption(
                    CaptureRequest.NOISE_REDUCTION_MODE,
                    CaptureRequest.NOISE_REDUCTION_MODE_HIGH_QUALITY
                )
            }
            val availEdge = c2Info?.getCameraCharacteristic(CameraCharacteristics.EDGE_AVAILABLE_EDGE_MODES)
            if (availEdge != null && CaptureRequest.EDGE_MODE_HIGH_QUALITY in availEdge) {
                extender.setCaptureRequestOption(
                    CaptureRequest.EDGE_MODE,
                    CaptureRequest.EDGE_MODE_HIGH_QUALITY
                )
            }
            val availAb = c2Info?.getCameraCharacteristic(CameraCharacteristics.COLOR_CORRECTION_AVAILABLE_ABERRATION_MODES)
            if (availAb != null && CaptureRequest.COLOR_CORRECTION_ABERRATION_MODE_HIGH_QUALITY in availAb) {
                extender.setCaptureRequestOption(
                    CaptureRequest.COLOR_CORRECTION_ABERRATION_MODE,
                    CaptureRequest.COLOR_CORRECTION_ABERRATION_MODE_HIGH_QUALITY
                )
            }
            // Keep TONEMAP_MODE under OEM ISP control so captured stills retain native contrast & HDR+ vibrance.
            val availHp = c2Info?.getCameraCharacteristic(CameraCharacteristics.HOT_PIXEL_AVAILABLE_HOT_PIXEL_MODES)
            if (availHp != null && CaptureRequest.HOT_PIXEL_MODE_HIGH_QUALITY in availHp) {
                extender.setCaptureRequestOption(
                    CaptureRequest.HOT_PIXEL_MODE,
                    CaptureRequest.HOT_PIXEL_MODE_HIGH_QUALITY
                )
            }
            val availSh = c2Info?.getCameraCharacteristic(CameraCharacteristics.SHADING_AVAILABLE_MODES)
            if (availSh != null && CaptureRequest.SHADING_MODE_HIGH_QUALITY in availSh) {
                extender.setCaptureRequestOption(
                    CaptureRequest.SHADING_MODE,
                    CaptureRequest.SHADING_MODE_HIGH_QUALITY
                )
            }
            val availOis = c2Info?.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION)
            if (availOis != null && CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_ON in availOis) {
                extender.setCaptureRequestOption(
                    CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE,
                    CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_ON
                )
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val availDist = c2Info?.getCameraCharacteristic(CameraCharacteristics.DISTORTION_CORRECTION_AVAILABLE_MODES)
                if (availDist != null && CaptureRequest.DISTORTION_CORRECTION_MODE_HIGH_QUALITY in availDist) {
                    extender.setCaptureRequestOption(
                        CaptureRequest.DISTORTION_CORRECTION_MODE,
                        CaptureRequest.DISTORTION_CORRECTION_MODE_HIGH_QUALITY
                    )
                }
            }
        }
    }

    /**
     * Two-tier Ultrawide rear lens selection for Horizon Lock FOV preservation:
     * - Tier 1: Logical multi-camera exposing `minZoomRatio < 0.9f` (smooth lens transition via `setZoomRatio`).
     * - Tier 2: Standalone physical rear camera with shortest focal length (`< 3.0mm` or `< 0.78x` main).
     */
    data class UltrawideSelection(
        val selector: CameraSelector,
        val targetZoomRatio: Float,
        val isUltrawideAvailable: Boolean
    )

    @OptIn(ExperimentalCamera2Interop::class)
    fun selectUltrawideBackCamera(provider: ProcessCameraProvider): UltrawideSelection {
        val defaultBack = runCatching { provider.getCameraInfo(CameraSelector.DEFAULT_BACK_CAMERA) }.getOrNull()
        val logicalMin = defaultBack?.zoomState?.value?.minZoomRatio ?: 1.0f
        if (logicalMin < 0.9f) {
            return UltrawideSelection(
                selector = CameraSelector.DEFAULT_BACK_CAMERA,
                targetZoomRatio = logicalMin.coerceAtLeast(0.5f),
                isUltrawideAvailable = true
            )
        }
        val physicalUwId = detectPhysicalRearUltraWideCameraId(provider)
        if (physicalUwId != null) {
            return UltrawideSelection(
                selector = buildPhysicalCameraSelector(physicalUwId),
                targetZoomRatio = 1.0f,
                isUltrawideAvailable = true
            )
        }
        return UltrawideSelection(
            selector = CameraSelector.DEFAULT_BACK_CAMERA,
            targetZoomRatio = 1.0f,
            isUltrawideAvailable = false
        )
    }

    data class DetectedUltraWideHardware(
        val primaryCameraId: String? = null,
        val hasLogicalWide: Boolean = false,
        val standalonePhysicalId: String? = null,
        val logicalSubPhysicalId: String? = null,
        val primaryPhysicalSubIds: Set<String> = emptySet(),
        val shouldProbeWideUnlock: Boolean = false,
        val estimatedMinZoom: Float = 0.6f,
        val resolutionResult: LensResolutionResult? = null
    )

    @OptIn(ExperimentalCamera2Interop::class)
    private fun detectUltraWideBackHardware(provider: ProcessCameraProvider): DetectedUltraWideHardware {
        return runCatching {
            val resolved = CameraLensResolver.resolveBackLenses(context, provider)
            val rawStandalone = resolved.ultrawideStandaloneId?.takeUnless { it in rejectedPhysicalUwIds }
            val rawSub = resolved.ultrawideLogicalSubId?.takeUnless { it in rejectedPhysicalUwIds }
            val effectiveResult = if (rawStandalone != resolved.ultrawideStandaloneId || rawSub != resolved.ultrawideLogicalSubId) {
                resolved.copy(
                    strategy = if (resolved.hasLogicalUltraWideZoom && resolved.minZoomRatio < 0.92f) {
                        MultiCameraStrategy.LOGICAL_MULTI_CAMERA
                    } else if (rawStandalone != null || rawSub != null) {
                        MultiCameraStrategy.PHYSICAL_CAMERA_SWITCH
                    } else {
                        MultiCameraStrategy.SINGLE_CAMERA_FALLBACK
                    },
                    ultrawideStandaloneId = rawStandalone,
                    ultrawideLogicalSubId = rawSub,
                    availableLenses = if (resolved.hasLogicalUltraWideZoom && resolved.minZoomRatio < 0.92f || rawStandalone != null || rawSub != null) {
                        resolved.availableLenses
                    } else {
                        listOf(CameraLensOption.Wide(1.0f, physicalCameraId = resolved.primaryCameraId), CameraLensOption.TeleCrop(2.0f, physicalCameraId = resolved.primaryCameraId))
                    },
                    diagnosticSummary = if (rawStandalone == null && rawSub == null && !resolved.hasLogicalUltraWideZoom) {
                        "1x only (aux id rejected by HAL · camIds=${resolved.publicCameraIdList.joinToString(",")})"
                    } else {
                        resolved.diagnosticSummary
                    }
                )
            } else {
                resolved
            }
            lastLensResolution = effectiveResult
            if (rawStandalone != null || rawSub != null) {
                physicalUltraWideMinZoom = effectiveResult.estimatedUltrawideRatio.coerceIn(0.5f, 0.7f)
            }
            DetectedUltraWideHardware(
                primaryCameraId = effectiveResult.primaryCameraId,
                hasLogicalWide = effectiveResult.hasLogicalUltraWideZoom,
                standalonePhysicalId = rawStandalone,
                logicalSubPhysicalId = rawSub,
                primaryPhysicalSubIds = effectiveResult.primaryPhysicalSubIds,
                shouldProbeWideUnlock = effectiveResult.shouldProbeWideUnlock,
                estimatedMinZoom = effectiveResult.estimatedUltrawideRatio,
                resolutionResult = effectiveResult
            )
        }.getOrDefault(DetectedUltraWideHardware())
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun detectPhysicalRearUltraWideCameraId(provider: ProcessCameraProvider): String? =
        detectUltraWideBackHardware(provider).standalonePhysicalId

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

    /**
     * CameraX 1.4/1.5 first-class physical sub-camera selector for logical multi-cameras.
     */
    @OptIn(ExperimentalCamera2Interop::class)
    private fun buildLogicalSubCameraSelector(
        logicalCameraId: String,
        physicalSubId: String
    ): CameraSelector {
        return CameraSelector.Builder()
            .addCameraFilter { infos ->
                infos.filter { info ->
                    runCatching { Camera2CameraInfo.from(info).cameraId == logicalCameraId }.getOrDefault(false)
                }
            }
            .setPhysicalCameraId(physicalSubId)
            .build()
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun buildPhysicalCameraSelectorIfSelectable(
        provider: ProcessCameraProvider,
        cameraId: String
    ): CameraSelector? {
        val existsInCameraX = provider.availableCameraInfos.any { info ->
            runCatching { Camera2CameraInfo.from(info).cameraId == cameraId }.getOrDefault(false)
        }
        return if (existsInCameraX) buildPhysicalCameraSelector(cameraId) else null
    }

    @OptIn(ExperimentalCamera2Interop::class, ExperimentalZeroShutterLag::class)
    private fun queryCapabilities(
        cameraInfo: CameraInfo?,
        hasBack: Boolean,
        hasFront: Boolean,
        lensFacing: CameraLensFacing = CameraLensFacing.BACK,
        hasSeparatePhysicalUltraWide: Boolean = false,
        extMgr: ExtensionsManager? = extensionsManager,
        selectorForExt: CameraSelector? = null
    ): CameraCapabilities {
        if (cameraInfo == null) {
            return CameraCapabilities(hasBackCamera = hasBack, hasFrontCamera = hasFront)
        }
        val c2Info = runCatching { Camera2CameraInfo.from(cameraInfo) }.getOrNull()
        val zoomState = cameraInfo.zoomState.value
        val c2ZoomRange = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { c2Info?.getCameraCharacteristic(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE) }.getOrNull()
        } else null
        val c2Min = c2ZoomRange?.lower?.takeIf { it > 0.1f } ?: 1.0f
        val directCmMin = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && lensFacing == CameraLensFacing.BACK) {
            runCatching {
                val cm = context.getSystemService(Context.CAMERA_SERVICE) as? android.hardware.camera2.CameraManager
                val id = c2Info?.cameraId ?: primaryBackCameraId ?: "0"
                cm?.getCameraCharacteristics(id)
                    ?.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE)
                    ?.lower
            }.getOrNull()?.takeIf { it > 0.1f } ?: 1.0f
        } else 1.0f
        val stateMin = zoomState?.minZoomRatio?.takeIf { it > 0.1f } ?: 1.0f
        val logicalMinZoom = minOf(stateMin, c2Min, directCmMin).coerceAtLeast(0.1f)
        val backResolverMin = if (lensFacing == CameraLensFacing.BACK) {
            lastLensResolution?.takeIf { it.hasUltrawide }?.minZoomRatio
        } else null
        val observedHwMin = if (lensFacing == CameraLensFacing.BACK) {
            mainBackHardwareMinZoom.takeIf { it < 0.92f }
        } else null
        val effectiveLogicalMin = minOf(logicalMinZoom, observedHwMin ?: 1.0f, backResolverMin ?: 1.0f)
        val hasHardwareUltraWide = lensFacing == CameraLensFacing.BACK && (
            effectiveLogicalMin < 0.92f ||
                hasSeparatePhysicalUltraWide ||
                lastLensResolution?.hasUltrawide == true
            )
        val hasUltraWide = hasHardwareUltraWide
        val minZoom = when {
            lensFacing != CameraLensFacing.BACK -> logicalMinZoom
            effectiveLogicalMin < 0.92f -> effectiveLogicalMin
            hasSeparatePhysicalUltraWide || lastLensResolution?.hasUltrawide == true ->
                (lastLensResolution?.estimatedUltrawideRatio ?: physicalUltraWideMinZoom).coerceIn(0.5f, 0.7f)
            else -> logicalMinZoom
        }
        val c2Max = c2ZoomRange?.upper?.takeIf { it >= minZoom } ?: 1.0f
        val maxZoom = maxOf((zoomState?.maxZoomRatio ?: 4.0f), c2Max).coerceAtLeast(minZoom)

        val streamMap = runCatching {
            c2Info?.getCameraCharacteristic(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
        }.getOrNull()
        val outputSizes = runCatching {
            streamMap?.getOutputSizes(android.media.MediaRecorder::class.java)?.toList() ?: emptyList()
        }.getOrDefault(emptyList())

        val cachedVideoCaps = resolveCachedVideoCapabilities(
            cameraInfo = cameraInfo,
            c2Info = c2Info,
            outputSizes = outputSizes
        )
        val supportedQualities = cachedVideoCaps.supportedQualities
        val supportsVideoStab = cachedVideoCaps.isStabilizationSupported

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

        val supportsZsl = runCatching { cameraInfo.isZslSupported }.getOrDefault(false)
        val supportsLowLightBoost = runCatching { cameraInfo.isLowLightBoostSupported }.getOrDefault(false)
        val extSel = selectorForExt ?: CameraSelector.DEFAULT_BACK_CAMERA
        val supportsBokehExt = extMgr?.let {
            runCatching { it.isExtensionAvailable(extSel, ExtensionMode.BOKEH) }.getOrDefault(false)
        } ?: false
        val supportsNightExt = extMgr?.let {
            runCatching { it.isExtensionAvailable(extSel, ExtensionMode.NIGHT) }.getOrDefault(false)
        } ?: false
        val supportsHdrExt = extMgr?.let {
            runCatching { it.isExtensionAvailable(extSel, ExtensionMode.HDR) }.getOrDefault(false)
        } ?: false
        val availCaps = runCatching {
            c2Info?.getCameraCharacteristic(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
        }.getOrNull()
        val supportsDepthOutput = availCaps?.contains(
            CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_DEPTH_OUTPUT
        ) == true
        val c2SupportsRaw = availCaps?.contains(
            CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW
        ) == true
        val supportedImageFormats: Set<Int> = runCatching {
            ImageCapture.getImageCaptureCapabilities(cameraInfo).supportedOutputFormats
        }.getOrDefault(setOf(ImageCapture.OUTPUT_FORMAT_JPEG))
        val supportsUltraHdr = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
            ImageCapture.OUTPUT_FORMAT_JPEG_ULTRA_HDR in supportedImageFormats
        val supportsRawJpeg = c2SupportsRaw && ImageCapture.OUTPUT_FORMAT_RAW_JPEG in supportedImageFormats
        val supportsRawCapture = supportsRawJpeg || (c2SupportsRaw && ImageCapture.OUTPUT_FORMAT_RAW in supportedImageFormats)
        val minFocusDiopters = runCatching {
            c2Info?.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE)
        }.getOrNull() ?: 0f
        val lensApertures = runCatching {
            c2Info?.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_APERTURES)?.toList()
        }.getOrNull().orEmpty().filter { it > 0f }
        val supportsManualSensor = availCaps?.contains(
            CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR
        ) == true
        val isoRange = runCatching {
            c2Info?.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)
        }.getOrNull()
        val shutterRange = runCatching {
            c2Info?.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)
        }.getOrNull()
        val awbModes = runCatching {
            c2Info?.getCameraCharacteristic(CameraCharacteristics.CONTROL_AWB_AVAILABLE_MODES)
        }.getOrNull()
        val supportsManualWb = supportsManualSensor && awbModes != null && CaptureRequest.CONTROL_AWB_MODE_OFF in awbModes
        val supportsConcurrentDual = runCatching {
            cameraProvider?.availableConcurrentCameraInfos?.any { infos ->
                infos.any { it.lensFacing == CameraSelector.LENS_FACING_FRONT } &&
                    infos.any { it.lensFacing == CameraSelector.LENS_FACING_BACK }
            } == true
        }.getOrDefault(false)

        val rearSummary = lastLensResolution?.diagnosticSummary?.takeIf { it.isNotBlank() }
        val discoverySummary = if (lensFacing == CameraLensFacing.BACK) {
            if (mainBackHardwareMinZoom < 0.92f && lastLensResolution?.hasUltrawide != true) {
                "Strategy A • Unlocked (${formatZoomStopLabel(mainBackHardwareMinZoom)}–${maxZoom.toInt()}x)"
            } else {
                rearSummary.orEmpty()
            }
        } else {
            if (rearSummary != null) {
                "Front active • Rear: $rearSummary"
            } else {
                "Front camera (1x–${maxZoom.toInt()}x)"
            }
        }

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
            supportsVideoStabilization = supportsVideoStab,
            supportsZsl = supportsZsl,
            supportsBokehExtension = supportsBokehExt,
            supportsNightExtension = supportsNightExt,
            supportsHdrExtension = supportsHdrExt,
            supportsLowLightBoost = supportsLowLightBoost,
            supportsDepthOutput = supportsDepthOutput,
            supportsUltraHdr = supportsUltraHdr,
            supportsRawCapture = supportsRawCapture,
            supportsRawJpegCapture = supportsRawJpeg,
            supportsHalfFloatGpu = liveGlProcessor.supportsHalfFloatGpu(),
            minFocusDistanceDiopters = minFocusDiopters,
            lensApertures = lensApertures,
            supportsManualSensor = supportsManualSensor,
            isoRangeMin = isoRange?.lower ?: 100,
            isoRangeMax = isoRange?.upper ?: 3200,
            shutterRangeMinNs = shutterRange?.lower ?: 1_000_000L,
            shutterRangeMaxNs = (shutterRange?.upper ?: 250_000_000L).coerceAtMost(1_000_000_000L),
            supportsManualFocus = minFocusDiopters > 0.05f,
            supportsManualWhiteBalance = supportsManualWb,
            supportsConcurrentDualCamera = supportsConcurrentDual,
            exposureRangeMin = expRange.lower,
            exposureRangeMax = expRange.upper,
            exposureStepEv = expStep,
            lensDiscoverySummary = discoverySummary
        )
    }

    /**
     * Lock-free direct zoom dispatch for silky 120Hz pinch & radial wheel dragging.
     * Automatically unlocks HAL EIS/HDR lockouts or shifts to a physical ultra-wide rear lens
     * (standalone physical sensor OR logical sub-camera) when zooming below 1x.
     */
    fun setZoomRatio(ratio: Float) {
        autoWidenedForHorizonLock = false
        val clamped = ratio.coerceIn(cachedMinZoom, cachedMaxZoom)
        requestedLogicalZoom = clamped
        val req = lastBindRequest
        if (req != null && kotlin.math.abs(req.zoomRatio - clamped) > 0.002f) {
            lastBindRequest = req.copy(zoomRatio = clamped)
        }
        val activeCam = camera
        val activeHwMin = activeCam?.cameraInfo?.zoomState?.value?.minZoomRatio?.takeIf { it > 0.1f }
            ?: mainBackLogicalMinZoom
        val isBack = req?.lensFacing == CameraLensFacing.BACK
        val wideAction = if (isBack) {
            resolveWideLensAction(
                requestedZoom = clamped,
                logicalHwMinZoom = activeHwMin,
                standalonePhysicalUwId = physicalUltraWideCameraId,
                logicalSubUwId = logicalSubUltraWideCameraId,
                activeUsingStandaloneUw = activeUsingPhysicalUltraWide,
                activeUsingLogicalSubUw = activeUsingLogicalSubUltraWide,
                activeWideUnlockMode = activeWideUnlockMode,
                activeRecording = activeRecording != null
            )
        } else {
            WideLensAction.APPLY_HW_ZOOM
        }

        if (isInitializing) {
            if (wideAction != WideLensAction.APPLY_HW_ZOOM) {
                pendingRebind = { setZoomRatio(requestedLogicalZoom) }
            }
            return
        }

        if (wideAction != WideLensAction.APPLY_HW_ZOOM) {
            val nowMs = SystemClock.uptimeMillis()
            val elapsedMs = nowMs - lastPhysicalLensSwitchMs
            if (lastPhysicalLensSwitchMs > 0L && shouldDelayPhysicalLensSwitch(elapsedMs)) {
                pendingPhysicalSwitchRunnable?.let { physicalSwitchHandler.removeCallbacks(it) }
                val delayed = Runnable {
                    pendingPhysicalSwitchRunnable = null
                    setZoomRatio(requestedLogicalZoom)
                }
                pendingPhysicalSwitchRunnable = delayed
                physicalSwitchHandler.postDelayed(
                    delayed,
                    (PHYSICAL_UW_SWITCH_COOLDOWN_MS - elapsedMs).coerceAtLeast(16L)
                )
                if (activeCam != null) {
                    val hwTarget = computeHardwareZoomTarget(activeCam, clamped)
                    runCatching { activeCam.cameraControl.setZoomRatio(hwTarget) }
                }
                return
            }
            pendingPhysicalSwitchRunnable?.let { physicalSwitchHandler.removeCallbacks(it) }
            pendingPhysicalSwitchRunnable = null
            lastPhysicalLensSwitchMs = nowMs
            applyWideLensAction(wideAction, clamped)
            return
        }

        val cam = activeCam ?: return
        val hwTarget = computeHardwareZoomTarget(cam, clamped)
        val curZoomState = cam.cameraInfo.zoomState.value
        val curHw = curZoomState?.zoomRatio ?: 1.0f
        if (curZoomState == null || kotlin.math.abs(hwTarget - curHw) > 0.004f) {
            runCatching { cam.cameraControl.setZoomRatio(hwTarget) }
        }
    }

    private fun applyWideLensAction(action: WideLensAction, targetZoom: Float) {
        val req = lastBindRequest ?: return
        when (action) {
            WideLensAction.SWITCH_TO_STANDALONE_UW -> {
                activeUsingPhysicalUltraWide = true
                activeUsingLogicalSubUltraWide = false
                activeWideUnlockMode = true
            }
            WideLensAction.UNLOCK_WIDE_OR_SUBCAMERA -> {
                activeUsingPhysicalUltraWide = false
                activeWideUnlockMode = true
                activeUsingLogicalSubUltraWide = logicalSubUltraWideCameraId != null
            }
            WideLensAction.RESTORE_MAIN_PROFILE -> {
                activeUsingPhysicalUltraWide = false
                activeUsingLogicalSubUltraWide = false
                activeWideUnlockMode = false
            }
            WideLensAction.APPLY_HW_ZOOM -> return
        }
        // Reset tap-to-focus & AE/AF lock cleanly when switching physical optics
        unlockFocusAndExposure()
        liveGlProcessor.clearUserFocusOverride()
        req.onPhysicalLensSwitched(action != WideLensAction.RESTORE_MAIN_PROFILE)
        lastBindSignature = null
        bindCamera(
            lifecycleOwner = req.lifecycleOwner,
            previewView = req.previewView,
            lensFacing = req.lensFacing,
            qualityConfig = req.qualityConfig,
            flashMode = req.flashMode,
            captureMode = req.captureMode,
            nightBoostEnabled = req.nightBoostEnabled,
            hasCustomGpuLook = req.hasCustomGpuLook,
            zoomRatio = targetZoom,
            enableFrameAnalysis = req.enableFrameAnalysis,
            onAnalysisFrame = req.onAnalysisFrame,
            onCapabilitiesReady = req.onCapabilitiesReady,
            onZoomChanged = req.onZoomChanged,
            onGlProcessorActiveChanged = req.onGlProcessorActiveChanged,
            onPhysicalLensSwitched = req.onPhysicalLensSwitched,
            onReady = req.onReady,
            onError = req.onError
        )
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun computeHardwareZoomTarget(cam: androidx.camera.core.Camera, desiredZoom: Float): Float {
        val camState = cam.cameraInfo.zoomState.value
        val c2Min = if (!activeUsingPhysicalUltraWide && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                Camera2CameraInfo.from(cam.cameraInfo)
                    .getCameraCharacteristic(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE)
                    ?.lower
            }.getOrNull()?.takeIf { it > 0.1f }
        } else null
        val hwMin = camState?.minZoomRatio ?: c2Min ?: if (activeUsingPhysicalUltraWide) 1.0f else mainBackLogicalMinZoom
        val hwMax = camState?.maxZoomRatio ?: cachedMaxZoom
        return if (activeUsingPhysicalUltraWide || (activeUsingLogicalSubUltraWide && hwMin >= 0.92f)) {
            val base = physicalUltraWideMinZoom.coerceIn(0.4f, 0.9f)
            (desiredZoom / base).coerceIn(hwMin, hwMax)
        } else {
            desiredZoom.coerceIn(hwMin, hwMax)
        }
    }

    fun setExposureIndex(index: Int) {
        val cam = camera ?: return
        val range = cam.cameraInfo.exposureState.exposureCompensationRange
        if (range.lower < range.upper) {
            cam.cameraControl.setExposureCompensationIndex(index.coerceIn(range.lower, range.upper))
        }
    }

    @OptIn(ExperimentalCamera2Interop::class)
    fun currentCameraSupportsAutofocus(): Boolean {
        val cam = camera ?: return true
        val afModes = runCatching {
            Camera2CameraInfo.from(cam.cameraInfo)
                .getCameraCharacteristic(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES)
        }.getOrNull()
        return supportsAutofocus(afModes)
    }

    @OptIn(ExperimentalCamera2Interop::class)
    fun tapToFocus(previewView: PreviewView, x: Float, y: Float) {
        val cam = camera ?: return
        runCatching {
            val point = previewView.meteringPointFactory.createPoint(x, y)
            val meteringFlags = if (currentCameraSupportsAutofocus()) {
                FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE or FocusMeteringAction.FLAG_AWB
            } else {
                FocusMeteringAction.FLAG_AE or FocusMeteringAction.FLAG_AWB
            }
            val action = FocusMeteringAction.Builder(point, meteringFlags)
                .setAutoCancelDuration(3, TimeUnit.SECONDS)
                .build()
            cam.cameraControl.startFocusAndMetering(action)
        }
    }

    /**
     * Long-press iPhone-style AE/AF Lock that holds focus & exposure until user taps elsewhere or unlocks.
     */
    @OptIn(ExperimentalCamera2Interop::class)
    fun lockFocusAndExposure(previewView: PreviewView, x: Float, y: Float) {
        val cam = camera ?: return
        runCatching {
            val point = previewView.meteringPointFactory.createPoint(x, y)
            val meteringFlags = if (currentCameraSupportsAutofocus()) {
                FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE or FocusMeteringAction.FLAG_AWB
            } else {
                FocusMeteringAction.FLAG_AE or FocusMeteringAction.FLAG_AWB
            }
            val action = FocusMeteringAction.Builder(point, meteringFlags)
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
        val hasFlash = runCatching { cam.cameraInfo.hasFlashUnit() }.getOrDefault(false)
        if (hasFlash) {
            val torchOn = lensFacing == CameraLensFacing.BACK &&
                (flashMode == CameraFlashMode.TORCH || flashMode == CameraFlashMode.ON)
            runCatching { cam.cameraControl.enableTorch(torchOn) }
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

    val isVideoCaptureReady: Boolean
        get() = videoCapture != null

    val isImageCaptureReady: Boolean
        get() = imageCapture != null

    @OptIn(ExperimentalCamera2Interop::class)
    fun ensureVideoCaptureReady(onResult: (Boolean) -> Unit) {
        if (videoCapture != null) {
            onResult(true)
            return
        }
        val knownCamId = runCatching {
            camera?.cameraInfo?.let { Camera2CameraInfo.from(it).cameraId }
        }.getOrNull()
        if (knownCamId != null && hasCachedUnsupportedEncoderProfiles(knownCamId)) {
            onResult(false)
            return
        }
        val req = lastBindRequest
        if (req == null) {
            onResult(false)
            return
        }
        val targetMode = if (req.captureMode.isStillCaptureMode) CameraCaptureMode.VIDEO else req.captureMode
        lastBindSignature = null
        bindCamera(
            lifecycleOwner = req.lifecycleOwner,
            previewView = req.previewView,
            lensFacing = req.lensFacing,
            qualityConfig = req.qualityConfig,
            flashMode = req.flashMode,
            captureMode = targetMode,
            nightBoostEnabled = req.nightBoostEnabled,
            hasCustomGpuLook = req.hasCustomGpuLook,
            zoomRatio = req.zoomRatio,
            enableFrameAnalysis = false,
            onAnalysisFrame = req.onAnalysisFrame,
            onCapabilitiesReady = req.onCapabilitiesReady,
            onZoomChanged = req.onZoomChanged,
            onGlProcessorActiveChanged = req.onGlProcessorActiveChanged,
            onPhysicalLensSwitched = req.onPhysicalLensSwitched,
            onReady = {
                req.onReady()
                onResult(videoCapture != null)
            },
            onError = { err ->
                req.onError(err)
                onResult(false)
            }
        )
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
        onFinalized: (File?, String?) -> Unit,
        onAudioAmplitude: ((Double) -> Unit)? = null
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
                    if (withAudio && onAudioAmplitude != null) {
                        runCatching { onAudioAmplitude(event.recordingStats.audioStats.audioAmplitude) }
                    }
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

    fun setNightBoostExposure(enabled: Boolean, baseExposureIndex: Int = 0) {
        val cam = camera ?: return
        if (runCatching { cam.cameraInfo.isLowLightBoostSupported }.getOrDefault(false)) {
            runCatching { cam.cameraControl.enableLowLightBoostAsync(enabled) }
        }
        val expState = cam.cameraInfo.exposureState
        val range = expState.exposureCompensationRange
        if (range.lower >= range.upper) return
        val step = expState.exposureCompensationStep.toFloat().takeIf { it > 0f } ?: 0.33f
        val targetIdx = if (enabled) {
            // Gentle +1.0 EV hardware lift preserves true highlights while GL shader recovers shadow detail cleanly
            val boostSteps = (1.0f / step).toInt().coerceAtLeast(1)
            (baseExposureIndex + boostSteps).coerceIn(range.lower, range.upper)
        } else {
            baseExposureIndex.coerceIn(range.lower, range.upper)
        }
        cam.cameraControl.setExposureCompensationIndex(targetIdx)
    }

    /**
     * Snapchat-style Fast Snap & Hardware ZSL capture router:
     * - When hardware ZSL (`CAPTURE_MODE_ZERO_SHUTTER_LAG`) or OEM Extensions (`NIGHT`/`HDR`/`BOKEH`)
     *   are active, routes directly to full-sensor `ImageCapture.takePicture` (~80ms from ring buffer).
     * - On non-ZSL hardware with live GL preview active, reads back directly from the live OpenGL
     *   preview buffer (~12–25ms zero-shutter-lag) with active shader look/AR/NightBoost already baked in.
     * - Reserves full HAL [ImageCapture.takePicture] when rear flash fires, zoom > 2x,
     *   HDR mode is active, or the GL processor is unavailable.
     */
    @androidx.annotation.OptIn(ExperimentalZeroShutterLag::class)
    fun capturePhotoFastSnapAware(
        outputFile: File,
        lensFacing: CameraLensFacing,
        flashMode: CameraFlashMode,
        zoomRatio: Float,
        colorMode: CameraColorMode,
        onCaptured: (savedFile: File?, usedFastSnap: Boolean, error: String?) -> Unit
    ) {
        val zslHardwareActive = activeImageCaptureMode == ImageCapture.CAPTURE_MODE_ZERO_SHUTTER_LAG &&
            imageCapture != null &&
            activeExtensionMode == ExtensionMode.NONE
        val useFastSnap = shouldUseFastSnap(
            glPreviewActive = isGlPreviewEffectActive,
            lensFacing = lensFacing,
            flashMode = flashMode,
            zoomRatio = zoomRatio,
            colorMode = colorMode,
            zslHardwareActive = zslHardwareActive,
            preferFullSensorQuality = imageCapture != null
        )
        if (useFastSnap) {
            val profile = CameraWarmupHolder.profile(context)
            liveGlProcessor.captureFastSnapToFile(
                outputFile = outputFile,
                maxEdge = profile.fastSnapMaxEdge,
                jpegQuality = 98,
                ioExecutor = analysisExecutor
            ) { fastFile, fastErr ->
                if (fastFile != null) {
                    onCaptured(fastFile, true, null)
                } else {
                    Log.d("CameraXController", "Fast snap fallback to ImageCapture: $fastErr")
                    capturePhoto(outputFile) { halFile, halErr ->
                        onCaptured(halFile, false, halErr)
                    }
                }
            }
        } else {
            capturePhoto(outputFile) { halFile, halErr ->
                onCaptured(halFile, false, halErr)
            }
        }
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
        runCatching {
            val rot = lastBindRequest?.previewView?.display?.rotation ?: android.view.Surface.ROTATION_0
            ic.targetRotation = rot
        }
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

    /**
     * Format-aware full-sensor still capture supporting:
     * - CameraX 1.5 `OUTPUT_FORMAT_RAW_JPEG` simultaneous DNG + JPEG capture
     * - Pure `OUTPUT_FORMAT_RAW` DNG sensor capture
     * - Android 14+ `OUTPUT_FORMAT_JPEG_ULTRA_HDR` (ISO 21496-1 Gainmap JPEG)
     * - Multi-frame aligned [BurstFrameStacker] when Night Boost is active without vendor NIGHT extension
     * - Standard full-sensor `OUTPUT_FORMAT_JPEG`
     */
    fun capturePhotoWithFormat(
        jpegFile: File,
        rawDngFile: File?,
        useNightBurstStack: Boolean,
        onCaptured: (savedJpeg: File?, savedRawDng: File?, usedBurst: Boolean, isUltraHdr: Boolean, error: String?) -> Unit
    ) {
        val ic = imageCapture
        val format = activeImageOutputFormat
        if (ic == null) {
            capturePhoto(jpegFile) { saved, err ->
                onCaptured(saved, null, false, false, err)
            }
            return
        }
        runCatching {
            val rot = lastBindRequest?.previewView?.display?.rotation ?: android.view.Surface.ROTATION_0
            ic.targetRotation = rot
        }

        if (format == ImageCapture.OUTPUT_FORMAT_RAW_JPEG && rawDngFile != null) {
            jpegFile.parentFile?.mkdirs()
            rawDngFile.parentFile?.mkdirs()
            val rawOpts = ImageCapture.OutputFileOptions.Builder(rawDngFile).build()
            val jpegOpts = ImageCapture.OutputFileOptions.Builder(jpegFile).build()
            var callbackCount = 0
            ic.takePicture(
                rawOpts,
                jpegOpts,
                mainExecutor,
                object : ImageCapture.OnImageSavedCallback {
                    override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                        callbackCount++
                        if (callbackCount >= 2 || (jpegFile.exists() && jpegFile.length() > 0L && rawDngFile.exists() && rawDngFile.length() > 0L)) {
                            onCaptured(
                                jpegFile.takeIf { it.exists() && it.length() > 0L },
                                rawDngFile.takeIf { it.exists() && it.length() > 0L },
                                false,
                                false,
                                null
                            )
                        }
                    }

                    override fun onError(exception: ImageCaptureException) {
                        onCaptured(
                            jpegFile.takeIf { it.exists() && it.length() > 0L },
                            rawDngFile.takeIf { it.exists() && it.length() > 0L },
                            false,
                            false,
                            exception.localizedMessage ?: "RAW + JPEG capture failed"
                        )
                    }
                }
            )
            return
        }

        if (format == ImageCapture.OUTPUT_FORMAT_RAW && rawDngFile != null) {
            rawDngFile.parentFile?.mkdirs()
            val rawOpts = ImageCapture.OutputFileOptions.Builder(rawDngFile).build()
            ic.takePicture(
                rawOpts,
                mainExecutor,
                object : ImageCapture.OnImageSavedCallback {
                    override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                        onCaptured(null, rawDngFile, false, false, null)
                    }

                    override fun onError(exception: ImageCaptureException) {
                        onCaptured(null, null, false, false, exception.localizedMessage ?: "RAW capture failed")
                    }
                }
            )
            return
        }

        if (useNightBurstStack && format == ImageCapture.OUTPUT_FORMAT_JPEG && activeExtensionMode == ExtensionMode.NONE) {
            BurstFrameStacker.captureBurstToFile(
                imageCapture = ic,
                outputFile = jpegFile,
                frameCount = 3,
                executor = analysisExecutor,
                mainExecutor = mainExecutor
            ) { saved, usedBurst, err ->
                if (saved != null) {
                    onCaptured(saved, null, usedBurst, false, null)
                } else {
                    Log.d("CameraXController", "Night burst fallback to single capture: $err")
                    capturePhoto(jpegFile) { singleFile, singleErr ->
                        onCaptured(singleFile, null, false, false, singleErr)
                    }
                }
            }
            return
        }

        val isUltraHdr = format == ImageCapture.OUTPUT_FORMAT_JPEG_ULTRA_HDR
        capturePhoto(jpegFile) { saved, err ->
            onCaptured(saved, null, false, isUltraHdr && saved != null, err)
        }
    }

    fun release() {
        stopRecording()
        detachZoomObserver()
        analysisCallback = null
        runCatching { imageAnalysis?.clearAnalyzer() }
        imageAnalysis = null
        pendingRebind = null
        pendingPhysicalSwitchRunnable?.let { physicalSwitchHandler.removeCallbacks(it) }
        pendingPhysicalSwitchRunnable = null
        wideProbeTimeoutRunnable?.let { physicalSwitchHandler.removeCallbacks(it) }
        wideProbeTimeoutRunnable = null
        isGlPreviewEffectActive = false
        isVideoCaptureGlEffectActive = false
        autoWidenedForHorizonLock = false
        val oldProcessor = liveGlProcessor
        liveGlProcessor = com.kimo.feature.camera.effects.CameraLiveGlSurfaceProcessor().also {
            it.setHorizonGyroBuffer(horizonGyroBuffer)
            it.setMaskStore(doubleBufferedMaskStore)
        }
        oldProcessor.setLiveTileSampling(enabled = false, highResMode = false, onTileReady = null)
        runCatching { cameraProvider?.unbindAll() }
        oldProcessor.release()
        camera = null
        videoCapture = null
        imageCapture = null
        lastBindSignature = null
        wideZoomUnlockProbedForBack = false
        probingWideUnlock = false
        rejectedPhysicalUwIds.clear()
        smoothedFaceTracks.clear()
        _trackedFaces.value = emptyList()
    }

    fun shutdown() {
        release()
        runCatching { analysisExecutor.shutdown() }
    }

    companion object {
        internal const val PHYSICAL_UW_SWITCH_COOLDOWN_MS = 180L

        internal enum class WideLensAction {
            APPLY_HW_ZOOM,
            SWITCH_TO_STANDALONE_UW,
            UNLOCK_WIDE_OR_SUBCAMERA,
            RESTORE_MAIN_PROFILE
        }

        internal fun resolveWideLensAction(
            requestedZoom: Float,
            logicalHwMinZoom: Float,
            standalonePhysicalUwId: String?,
            logicalSubUwId: String?,
            activeUsingStandaloneUw: Boolean,
            activeUsingLogicalSubUw: Boolean,
            activeWideUnlockMode: Boolean,
            activeRecording: Boolean
        ): WideLensAction {
            if (activeRecording) return WideLensAction.APPLY_HW_ZOOM
            val wantUltraWide = requestedZoom < 0.92f
            val wantMain = requestedZoom >= 0.96f
            if (wantMain && (activeUsingStandaloneUw || activeUsingLogicalSubUw || activeWideUnlockMode)) {
                return WideLensAction.RESTORE_MAIN_PROFILE
            }
            if (!wantUltraWide) {
                return WideLensAction.APPLY_HW_ZOOM
            }
            if (activeUsingStandaloneUw || (activeUsingLogicalSubUw && logicalSubUwId != null)) {
                return WideLensAction.APPLY_HW_ZOOM
            }
            if (logicalHwMinZoom < 0.92f) {
                return WideLensAction.APPLY_HW_ZOOM
            }
            if (standalonePhysicalUwId != null) {
                return WideLensAction.SWITCH_TO_STANDALONE_UW
            }
            if (!activeWideUnlockMode || logicalSubUwId != null) {
                return WideLensAction.UNLOCK_WIDE_OR_SUBCAMERA
            }
            return WideLensAction.APPLY_HW_ZOOM
        }

        internal fun shouldDelayPhysicalLensSwitch(
            elapsedSinceLastSwitchMs: Long,
            cooldownMs: Long = PHYSICAL_UW_SWITCH_COOLDOWN_MS
        ): Boolean = elapsedSinceLastSwitchMs in 0L until cooldownMs

        /**
         * Adaptive deadzone + velocity-aware temporal smoothing for Camera2 STATISTICS_FACES bounds.
         * Suppresses sub-1% HAL quantization jitter completely while tracking head motion smoothly.
         */
        internal fun smoothFaceBoxBounds(
            prevLeft: Float,
            prevTop: Float,
            prevRight: Float,
            prevBottom: Float,
            targetLeft: Float,
            targetTop: Float,
            targetRight: Float,
            targetBottom: Float
        ): FloatArray {
            val prevCx = (prevLeft + prevRight) * 0.5f
            val prevCy = (prevTop + prevBottom) * 0.5f
            val prevW = (prevRight - prevLeft).coerceAtLeast(0.04f)
            val prevH = (prevBottom - prevTop).coerceAtLeast(0.04f)

            val targetCx = (targetLeft + targetRight) * 0.5f
            val targetCy = (targetTop + targetBottom) * 0.5f
            val targetW = (targetRight - targetLeft).coerceAtLeast(0.04f)
            val targetH = (targetBottom - targetTop).coerceAtLeast(0.04f)

            val centerMove = kotlin.math.hypot((targetCx - prevCx).toDouble(), (targetCy - prevCy).toDouble()).toFloat()
            val sizeMove = maxOf(kotlin.math.abs(targetW - prevW), kotlin.math.abs(targetH - prevH))

            val posAlpha = when {
                centerMove < 0.008f -> 0.03f
                centerMove < 0.025f -> 0.13f
                centerMove < 0.08f -> 0.25f
                else -> 0.40f
            }
            val sizeAlpha = when {
                sizeMove < 0.012f -> 0.02f
                sizeMove < 0.035f -> 0.11f
                else -> 0.24f
            }

            val outCx = prevCx + (targetCx - prevCx) * posAlpha
            val outCy = prevCy + (targetCy - prevCy) * posAlpha
            val outW = prevW + (targetW - prevW) * sizeAlpha
            val outH = prevH + (targetH - prevH) * sizeAlpha

            val halfW = outW * 0.5f
            val halfH = outH * 0.5f
            val outL = (outCx - halfW).coerceIn(0.01f, 0.94f)
            val outT = (outCy - halfH).coerceIn(0.01f, 0.94f)
            val outR = (outCx + halfW).coerceIn(outL + 0.04f, 0.99f)
            val outB = (outCy + halfH).coerceIn(outT + 0.04f, 0.99f)
            return floatArrayOf(outL, outT, outR, outB)
        }

        internal fun selectVendorExtensionMode(
            captureMode: CameraCaptureMode,
            colorMode: CameraColorMode,
            nightBoostEnabled: Boolean,
            hasCustomGpuLook: Boolean,
            supportsBokehExtension: Boolean,
            supportsNightExtension: Boolean,
            supportsHdrExtension: Boolean,
            ultraHdrEnabled: Boolean = false,
            rawCaptureEnabled: Boolean = false,
            zoomRatio: Float = 1.0f
        ): Int {
            if (hasCustomGpuLook || ultraHdrEnabled || rawCaptureEnabled || zoomRatio < 0.92f) return ExtensionMode.NONE
            return when {
                captureMode == CameraCaptureMode.PORTRAIT && supportsBokehExtension -> ExtensionMode.BOKEH
                captureMode == CameraCaptureMode.PHOTO && nightBoostEnabled && supportsNightExtension -> ExtensionMode.NIGHT
                captureMode == CameraCaptureMode.PHOTO && colorMode == CameraColorMode.HDR && supportsHdrExtension -> ExtensionMode.HDR
                else -> ExtensionMode.NONE
            }
        }

        internal fun selectImageCaptureOutputFormat(
            captureMode: CameraCaptureMode,
            ultraHdrRequested: Boolean,
            rawRequested: Boolean,
            supportsUltraHdr: Boolean,
            supportsRaw: Boolean,
            supportsRawJpeg: Boolean,
            extensionMode: Int = ExtensionMode.NONE,
            apiLevel: Int = Build.VERSION.SDK_INT
        ): Int {
            if (extensionMode != ExtensionMode.NONE) return ImageCapture.OUTPUT_FORMAT_JPEG
            val allowRaw = captureMode == CameraCaptureMode.PHOTO ||
                captureMode == CameraCaptureMode.PORTRAIT ||
                captureMode == CameraCaptureMode.PRO
            if (rawRequested && allowRaw) {
                if (supportsRawJpeg) return ImageCapture.OUTPUT_FORMAT_RAW_JPEG
                if (supportsRaw) return ImageCapture.OUTPUT_FORMAT_RAW
            }
            val allowUltraHdr = captureMode.isStillCaptureMode || captureMode == CameraCaptureMode.PRO
            if (ultraHdrRequested && apiLevel >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && supportsUltraHdr && allowUltraHdr) {
                return ImageCapture.OUTPUT_FORMAT_JPEG_ULTRA_HDR
            }
            return ImageCapture.OUTPUT_FORMAT_JPEG
        }

        @androidx.annotation.OptIn(ExperimentalZeroShutterLag::class)
        internal fun selectImageCaptureMode(
            isZslSupported: Boolean,
            captureMode: CameraCaptureMode,
            flashMode: CameraFlashMode,
            hdrActive: Boolean,
            nightBoostActive: Boolean,
            zoomRatio: Float,
            extensionMode: Int,
            videoCaptureCoBound: Boolean,
            outputFormat: Int = ImageCapture.OUTPUT_FORMAT_JPEG
        ): Int {
            val flashMayFire = flashMode == CameraFlashMode.ON || flashMode == CameraFlashMode.AUTO
            return if (
                isZslSupported &&
                captureMode == CameraCaptureMode.PHOTO &&
                outputFormat == ImageCapture.OUTPUT_FORMAT_JPEG &&
                !flashMayFire &&
                !hdrActive &&
                !nightBoostActive &&
                zoomRatio <= 2.0f &&
                extensionMode == ExtensionMode.NONE &&
                !videoCaptureCoBound
            ) {
                ImageCapture.CAPTURE_MODE_ZERO_SHUTTER_LAG
            } else {
                ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY
            }
        }

        internal fun isEmulatorDevice(): Boolean {
            val fingerprint = Build.FINGERPRINT.lowercase(java.util.Locale.US)
            if (fingerprint.contains("robolectric")) return false
            val hardware = Build.HARDWARE.lowercase(java.util.Locale.US)
            val model = Build.MODEL.lowercase(java.util.Locale.US)
            val product = Build.PRODUCT.lowercase(java.util.Locale.US)
            return hardware.contains("ranchu") ||
                hardware.contains("goldfish") ||
                fingerprint.startsWith("generic") ||
                model.contains("sdk_gphone") ||
                model.contains("emulator") ||
                product.contains("sdk_gphone") ||
                product.contains("emulator")
        }

        internal fun preferredPreviewImplementationMode(
            useCompatibleForDual: Boolean = false
        ): PreviewView.ImplementationMode =
            if (useCompatibleForDual || isEmulatorDevice()) {
                PreviewView.ImplementationMode.COMPATIBLE
            } else {
                PreviewView.ImplementationMode.PERFORMANCE
            }

        internal fun supportsAutofocus(afModes: IntArray?): Boolean {
            if (afModes == null || afModes.isEmpty()) return true
            return afModes.any { it != CaptureRequest.CONTROL_AF_MODE_OFF }
        }

        internal data class CachedVideoCapability(
            val hasEncoderProfiles: Boolean,
            val supportedQualities: List<Quality>,
            val isStabilizationSupported: Boolean
        )

        private val videoCapabilityCache = java.util.concurrent.ConcurrentHashMap<String, CachedVideoCapability>()

        internal fun clearVideoCapabilityCacheForTest() {
            videoCapabilityCache.clear()
        }

        internal fun hasCachedUnsupportedEncoderProfiles(cameraId: String): Boolean {
            return videoCapabilityCache[cameraId]?.hasEncoderProfiles == false
        }

        @OptIn(ExperimentalCamera2Interop::class)
        internal fun hasMatchingCamcorderProfile(
            c2Info: Camera2CameraInfo?,
            outputSizes: List<AndroidSize>,
            camIdOverride: Int? = null
        ): Boolean {
            if (outputSizes.isEmpty()) return false
            val camIdInt = camIdOverride ?: runCatching { c2Info?.cameraId?.toIntOrNull() }.getOrNull() ?: return false
            val candidateQualities = intArrayOf(
                android.media.CamcorderProfile.QUALITY_2160P,
                android.media.CamcorderProfile.QUALITY_1080P,
                android.media.CamcorderProfile.QUALITY_720P,
                android.media.CamcorderProfile.QUALITY_480P,
                android.media.CamcorderProfile.QUALITY_HIGH,
                android.media.CamcorderProfile.QUALITY_LOW
            )
            @Suppress("DEPRECATION")
            return candidateQualities.any { q ->
                val has = runCatching { android.media.CamcorderProfile.hasProfile(camIdInt, q) }.getOrDefault(false)
                if (!has) {
                    false
                } else {
                    val profile = runCatching { android.media.CamcorderProfile.get(camIdInt, q) }.getOrNull()
                    profile != null && outputSizes.any {
                        (it.width == profile.videoFrameWidth && it.height == profile.videoFrameHeight) ||
                            (it.width == profile.videoFrameHeight && it.height == profile.videoFrameWidth)
                    }
                }
            }
        }

        @OptIn(ExperimentalCamera2Interop::class)
        internal fun resolveCachedVideoCapabilities(
            cameraInfo: CameraInfo?,
            c2Info: Camera2CameraInfo?,
            outputSizes: List<AndroidSize>,
            cameraIdOverride: String? = null,
            assumeEmulator: Boolean = isEmulatorDevice(),
            matchesCamcorderOverride: Boolean? = null,
            recorderCapsProvider: (CameraInfo) -> CachedVideoCapability? = { info ->
                runCatching {
                    val caps = Recorder.getVideoCapabilities(info)
                    val qualities = caps.getSupportedQualities(DynamicRange.SDR)
                    CachedVideoCapability(
                        hasEncoderProfiles = qualities.isNotEmpty(),
                        supportedQualities = qualities,
                        isStabilizationSupported = caps.isStabilizationSupported
                    )
                }.getOrNull()
            }
        ): CachedVideoCapability {
            val camIdKey = cameraIdOverride?.takeIf { it.isNotBlank() } ?: runCatching {
                c2Info?.cameraId ?: cameraInfo?.let { Camera2CameraInfo.from(it).cameraId }
            }.getOrNull()?.takeIf { it.isNotBlank() }

            if (camIdKey != null) {
                videoCapabilityCache[camIdKey]?.let { return it }
            }

            if (outputSizes.isEmpty()) {
                val empty = CachedVideoCapability(
                    hasEncoderProfiles = false,
                    supportedQualities = emptyList(),
                    isStabilizationSupported = false
                )
                if (camIdKey != null) {
                    videoCapabilityCache[camIdKey] = empty
                }
                return empty
            }

            // Probe CamcorderProfile first so we avoid triggering CameraX CapabilitiesByQuality error logs
            // when a camera HAL (such as Android Emulator) exposes zero supported EncoderProfiles.
            val matchesCamcorder = matchesCamcorderOverride ?: hasMatchingCamcorderProfile(
                c2Info = c2Info,
                outputSizes = outputSizes,
                camIdOverride = camIdKey?.toIntOrNull()
            )

            val probed = when {
                cameraInfo != null && (matchesCamcorder || !assumeEmulator) -> {
                    recorderCapsProvider(cameraInfo) ?: CachedVideoCapability(
                        hasEncoderProfiles = matchesCamcorder,
                        supportedQualities = if (matchesCamcorder) listOf(Quality.HD, Quality.FHD) else emptyList(),
                        isStabilizationSupported = false
                    )
                }
                matchesCamcorder -> {
                    CachedVideoCapability(
                        hasEncoderProfiles = true,
                        supportedQualities = listOf(Quality.HD, Quality.FHD),
                        isStabilizationSupported = false
                    )
                }
                cameraInfo == null && c2Info == null -> {
                    val hasStandardSize = outputSizes.any {
                        maxOf(it.width, it.height) >= 640 && minOf(it.width, it.height) >= 480
                    }
                    CachedVideoCapability(
                        hasEncoderProfiles = hasStandardSize,
                        supportedQualities = if (hasStandardSize) listOf(Quality.HD, Quality.FHD) else emptyList(),
                        isStabilizationSupported = false
                    )
                }
                else -> {
                    CachedVideoCapability(
                        hasEncoderProfiles = false,
                        supportedQualities = emptyList(),
                        isStabilizationSupported = false
                    )
                }
            }

            if (camIdKey != null) {
                videoCapabilityCache[camIdKey] = probed
            }
            return probed
        }

        @OptIn(ExperimentalCamera2Interop::class)
        internal fun hasNativeCamcorderProfiles(
            c2Info: Camera2CameraInfo?,
            outputSizes: List<AndroidSize>,
            cameraInfo: CameraInfo? = null
        ): Boolean {
            if (outputSizes.isEmpty()) return false
            if (cameraInfo == null && c2Info == null) {
                return outputSizes.any { maxOf(it.width, it.height) >= 640 && minOf(it.width, it.height) >= 480 }
            }
            return resolveCachedVideoCapabilities(
                cameraInfo = cameraInfo,
                c2Info = c2Info,
                outputSizes = outputSizes
            ).hasEncoderProfiles
        }

        internal fun shouldUseFastSnap(
            glPreviewActive: Boolean,
            lensFacing: CameraLensFacing,
            flashMode: CameraFlashMode,
            zoomRatio: Float,
            colorMode: CameraColorMode,
            zslHardwareActive: Boolean = false,
            preferFullSensorQuality: Boolean = false
        ): Boolean {
            if (preferFullSensorQuality) return false
            if (!glPreviewActive) return false
            if (zslHardwareActive) return false
            val rearFlashWillFire = lensFacing == CameraLensFacing.BACK &&
                (flashMode == CameraFlashMode.ON || flashMode == CameraFlashMode.AUTO)
            if (rearFlashWillFire) return false
            if (zoomRatio > 2.0f) return false
            if (colorMode == CameraColorMode.HDR) return false
            return true
        }

        /**
         * Enables 10-bit HLG BT.2020 only when CameraX runs natively without an 8-bit SDR
         * SurfaceProcessor OR when the active GL pipeline explicitly negotiates a 10-bit HLG EGL context.
         */
        internal fun shouldUseHdr10Stream(
            requestedHdr: Boolean,
            capsSupportsHdr: Boolean,
            captureMode: CameraCaptureMode,
            glEffectEnabled: Boolean,
            glSupports10BitHlg: Boolean = false,
            extensionMode: Int = ExtensionMode.NONE
        ): Boolean = requestedHdr &&
            capsSupportsHdr &&
            captureMode != CameraCaptureMode.SLOW_MO &&
            extensionMode == ExtensionMode.NONE &&
            (!glEffectEnabled || glSupports10BitHlg)

        /**
         * Selects a hardware AE FPS range with a handheld-safe shutter floor (`lower >= 20` preferred)
         * so indoor scenes stay sharp instead of dropping to ~7-12 FPS motion-blur shutters.
         */
        internal fun selectSharpHardwareFpsRange(
            availableRanges: List<Range<Int>>,
            targetFps: Int,
            preferHighSpeed: Boolean = false,
            preferLockedFps: Boolean = false
        ): Range<Int> {
            if (availableRanges.isEmpty()) {
                val safeCap = targetFps.coerceIn(30, if (preferHighSpeed) 60 else 60)
                return Range(if (preferLockedFps) safeCap else minOf(20, safeCap), safeCap)
            }

            if (preferLockedFps) {
                val exactLocked = availableRanges.firstOrNull { it.lower == targetFps && it.upper == targetFps }
                if (exactLocked != null) return exactLocked
                val upperMatch = availableRanges.filter { it.upper == targetFps }.maxByOrNull { it.lower }
                if (upperMatch != null) return upperMatch
            } else {
                val matchingUpper = availableRanges.filter { it.upper == targetFps }
                val sharpVariable = matchingUpper
                    .filter { it.lower in 20 until targetFps }
                    .minByOrNull { it.lower }
                if (sharpVariable != null) return sharpVariable

                val moderateVariable = matchingUpper
                    .filter { it.lower in 15 until targetFps }
                    .maxByOrNull { it.lower }
                if (moderateVariable != null) return moderateVariable

                val exactLocked = matchingUpper.firstOrNull { it.lower == targetFps }
                if (exactLocked != null) return exactLocked

                val anyVariable = matchingUpper
                    .filter { it.lower < targetFps }
                    .maxByOrNull { it.lower }
                if (anyVariable != null) return anyVariable
            }

            return availableRanges
                .filter { it.upper >= targetFps }
                .minByOrNull { it.upper - targetFps }
                ?: availableRanges.maxByOrNull { it.upper * 1000 + it.lower }
                ?: Range(20, 30)
        }
    }
}
