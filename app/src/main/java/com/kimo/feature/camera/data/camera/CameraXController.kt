package com.kimo.feature.camera.data.camera

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.camera2.CaptureRequest
import android.util.Range
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraInfo
import androidx.camera.core.CameraSelector
import androidx.camera.core.DynamicRange
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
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
import com.kimo.feature.camera.domain.model.CameraCapabilities
import com.kimo.feature.camera.domain.model.CameraColorMode
import com.kimo.feature.camera.domain.model.CameraFlashMode
import com.kimo.feature.camera.domain.model.CameraLensFacing
import com.kimo.feature.camera.domain.model.CameraQualityConfig
import com.kimo.feature.camera.domain.model.CameraResolution
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

/**
 * Lifecycle-safe CameraX 1.5 controller managing Preview, VideoCapture, ImageCapture,
 * ImageAnalysis, hardware capability querying, focus/exposure/zoom, and video recording.
 */
class CameraXController(
    private val context: Context
) {
    private val mainExecutor = ContextCompat.getMainExecutor(context)
    private val analysisExecutor: ExecutorService = Executors.newSingleThreadExecutor()

    private var cameraProvider: ProcessCameraProvider? = null
    private var camera: Camera? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var imageCapture: ImageCapture? = null
    private var activeRecording: Recording? = null

    private var isInitializing = false
    private var lastBindSignature: String? = null

    fun bindCamera(
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        lensFacing: CameraLensFacing,
        qualityConfig: CameraQualityConfig,
        flashMode: CameraFlashMode,
        onCapabilitiesReady: (CameraCapabilities) -> Unit,
        onZoomChanged: (Float) -> Unit,
        onReady: () -> Unit,
        onError: (String) -> Unit
    ) {
        val signature = "${lensFacing.name}|${qualityConfig.resolution.name}|${qualityConfig.fps}|${qualityConfig.colorMode.name}|${qualityConfig.videoStabilizationEnabled}"
        if (cameraProvider != null && lastBindSignature == signature && camera != null) {
            applyFlashMode(flashMode, lensFacing)
            onReady()
            return
        }
        if (isInitializing) return
        isInitializing = true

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

            val selector = when {
                lensFacing == CameraLensFacing.FRONT && hasFront -> CameraSelector.DEFAULT_FRONT_CAMERA
                lensFacing == CameraLensFacing.BACK && hasBack -> CameraSelector.DEFAULT_BACK_CAMERA
                hasBack -> CameraSelector.DEFAULT_BACK_CAMERA
                else -> CameraSelector.DEFAULT_FRONT_CAMERA
            }

            val cameraInfo = runCatching { provider.getCameraInfo(selector) }.getOrNull()
            val caps = queryCapabilities(cameraInfo, hasBack = hasBack, hasFront = hasFront)
            onCapabilitiesReady(caps)

            val resolvedResolution = if (qualityConfig.resolution in caps.supportedResolutions) {
                qualityConfig.resolution
            } else {
                caps.supportedResolutions.lastOrNull() ?: CameraResolution.FHD_1080P
            }

            val targetQuality = when (resolvedResolution) {
                CameraResolution.UHD_4K -> Quality.UHD
                CameraResolution.QHD_1440P -> Quality.FHD
                CameraResolution.FHD_1080P -> Quality.FHD
                CameraResolution.HD_720P -> Quality.HD
            }
            val qualitySelector = QualitySelector.fromOrderedList(
                listOf(targetQuality, Quality.FHD, Quality.HD, Quality.SD),
                FallbackStrategy.lowerQualityOrHigherThan(Quality.SD)
            )

            val useHdr = qualityConfig.colorMode == CameraColorMode.HDR && caps.supportsHdr
            val targetFps = if (qualityConfig.fps in caps.supportedFps) qualityConfig.fps else 30

            val previewBuilder = Preview.Builder()
            applyTargetFpsInterop(previewBuilder, targetFps)
            val preview = previewBuilder.build().apply {
                surfaceProvider = previewView.surfaceProvider
            }

            val recorder = Recorder.Builder()
                .setQualitySelector(qualitySelector)
                .build()

            val videoCaptureBuilder = VideoCapture.Builder(recorder)
                .setTargetFrameRate(Range(targetFps, targetFps))
            if (useHdr) {
                videoCaptureBuilder.setDynamicRange(DynamicRange.HLG_10_BIT)
            }
            if (qualityConfig.videoStabilizationEnabled && caps.supportsVideoStabilization) {
                videoCaptureBuilder.setVideoStabilizationEnabled(true)
            }
            val boundVideoCapture = videoCaptureBuilder.build()

            val boundImageCapture = ImageCapture.Builder()
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                .build()

            val analysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build().also { useCase ->
                    // Lightweight frame pump ready for optional on-device segmentation/metering
                    useCase.setAnalyzer(analysisExecutor) { image ->
                        image.close()
                    }
                }

            try {
                provider.unbindAll()
                val boundCamera = runCatching {
                    provider.bindToLifecycle(
                        lifecycleOwner,
                        selector,
                        preview,
                        boundVideoCapture,
                        boundImageCapture
                    )
                }.getOrElse {
                    // Graceful fallback on devices that cannot bind 3 use cases simultaneously
                    provider.unbindAll()
                    provider.bindToLifecycle(
                        lifecycleOwner,
                        selector,
                        preview,
                        boundVideoCapture
                    )
                }

                camera = boundCamera
                videoCapture = boundVideoCapture
                imageCapture = boundImageCapture
                lastBindSignature = signature
                applyFlashMode(flashMode, lensFacing)

                boundCamera.cameraInfo.zoomState.observe(lifecycleOwner) { zoomState ->
                    if (zoomState != null) {
                        onZoomChanged(zoomState.zoomRatio)
                    }
                }
                // Release unused analyzer reference when not bound
                analysis.clearAnalyzer()
                onReady()
            } catch (e: Exception) {
                onError("Could not start camera session: ${e.localizedMessage ?: "hardware busy"}")
            }
        }, mainExecutor)
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun applyTargetFpsInterop(previewBuilder: Preview.Builder, fps: Int) {
        runCatching {
            Camera2Interop.Extender(previewBuilder)
                .setCaptureRequestOption(
                    CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE,
                    Range(fps.coerceAtMost(30), fps)
                )
        }
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun queryCapabilities(
        cameraInfo: CameraInfo?,
        hasBack: Boolean,
        hasFront: Boolean
    ): CameraCapabilities {
        if (cameraInfo == null) {
            return CameraCapabilities(hasBackCamera = hasBack, hasFrontCamera = hasFront)
        }
        val zoomState = cameraInfo.zoomState.value
        val minZoom = (zoomState?.minZoomRatio ?: 1.0f).coerceAtLeast(0.5f)
        val maxZoom = (zoomState?.maxZoomRatio ?: 4.0f).coerceAtLeast(minZoom)
        val zoomStops = CameraCapabilities.buildZoomStops(minZoom, maxZoom)

        val videoCaps = Recorder.getVideoCapabilities(cameraInfo)
        val supportedQualities = runCatching {
            videoCaps.getSupportedQualities(DynamicRange.SDR)
        }.getOrDefault(listOf(Quality.HD, Quality.FHD))

        val supportedResolutions = buildList {
            if (Quality.HD in supportedQualities) add(CameraResolution.HD_720P)
            if (Quality.FHD in supportedQualities) add(CameraResolution.FHD_1080P)
            if (Quality.UHD in supportedQualities) {
                add(CameraResolution.QHD_1440P)
                add(CameraResolution.UHD_4K)
            }
        }.ifEmpty { listOf(CameraResolution.HD_720P, CameraResolution.FHD_1080P) }

        val supportedDynamicRanges = runCatching {
            cameraInfo.querySupportedDynamicRanges(setOf(DynamicRange.SDR, DynamicRange.HLG_10_BIT))
        }.getOrDefault(setOf(DynamicRange.SDR))
        val supportsHdr = DynamicRange.HLG_10_BIT in supportedDynamicRanges

        val fpsRanges: Array<Range<Int>> = runCatching {
            Camera2CameraInfo.from(cameraInfo)
                .getCameraCharacteristic(
                    android.hardware.camera2.CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES
                )
        }.getOrNull() ?: emptyArray()

        val supportedFps = buildList {
            if (fpsRanges.any { it.lower <= 24 && it.upper >= 24 }) add(24)
            add(30)
            if (fpsRanges.any { it.upper >= 60 }) add(60)
        }.distinct().sorted()

        val exposure = cameraInfo.exposureState
        val expRange = exposure.exposureCompensationRange
        val expStep = exposure.exposureCompensationStep.toFloat().takeIf { it > 0f } ?: 0.33f

        return CameraCapabilities(
            hasBackCamera = hasBack,
            hasFrontCamera = hasFront,
            hasFlashUnit = cameraInfo.hasFlashUnit(),
            supportsScreenFlash = true,
            minZoomRatio = minZoom,
            maxZoomRatio = maxZoom,
            zoomStops = zoomStops,
            supportedResolutions = supportedResolutions,
            supportedFps = supportedFps,
            supportsHdr = supportsHdr,
            supportsVideoStabilization = videoCaps.isStabilizationSupported,
            exposureRangeMin = expRange.lower,
            exposureRangeMax = expRange.upper,
            exposureStepEv = expStep
        )
    }

    fun setZoomRatio(ratio: Float) {
        val cam = camera ?: return
        val zoomState = cam.cameraInfo.zoomState.value
        val clamped = if (zoomState != null) {
            ratio.coerceIn(zoomState.minZoomRatio, zoomState.maxZoomRatio)
        } else {
            ratio.coerceAtLeast(1.0f)
        }
        cam.cameraControl.setZoomRatio(clamped)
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
                FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE
            )
                .setAutoCancelDuration(3, TimeUnit.SECONDS)
                .build()
            cam.cameraControl.startFocusAndMetering(action)
        }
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

        activeRecording = pending.start(mainExecutor) { event ->
            when (event) {
                is VideoRecordEvent.Start -> onStarted()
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
        runCatching { activeRecording?.stop() }
        activeRecording = null
    }

    fun capturePhoto(
        outputFile: File,
        onCaptured: (File?, String?) -> Unit
    ) {
        val ic = imageCapture
        if (ic == null) {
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
        runCatching { cameraProvider?.unbindAll() }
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
