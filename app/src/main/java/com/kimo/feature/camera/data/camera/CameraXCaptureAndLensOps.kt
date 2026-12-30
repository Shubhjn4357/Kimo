package com.kimo.feature.camera.data.camera
import com.kimo.feature.camera.data.camera.CameraXController.Companion.PHYSICAL_UW_SWITCH_COOLDOWN_MS
import com.kimo.feature.camera.data.camera.CameraXController.Companion.WideLensAction
import com.kimo.feature.camera.data.camera.CameraXController.Companion.hasCachedUnsupportedEncoderProfiles
import com.kimo.feature.camera.data.camera.CameraXController.Companion.resolveCachedVideoCapabilities
import com.kimo.feature.camera.data.camera.CameraXController.Companion.resolveWideLensAction
import com.kimo.feature.camera.data.camera.CameraXController.Companion.shouldDelayPhysicalLensSwitch
import com.kimo.feature.camera.data.camera.CameraXController.Companion.supportsAutofocus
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
 * Extracted lens selection, capability probing, zoom/AF/AE, video recording & photo capture ops from [CameraXController].
 */

internal fun CameraXController.selectUltrawideBackCameraImpl(provider: ProcessCameraProvider): CameraXController.UltrawideSelection {
    val defaultBack = runCatching { provider.getCameraInfo(CameraSelector.DEFAULT_BACK_CAMERA) }.getOrNull()
    val logicalMin = defaultBack?.zoomState?.value?.minZoomRatio ?: 1.0f
    if (logicalMin < 0.9f) {
        return CameraXController.UltrawideSelection(
            selector = CameraSelector.DEFAULT_BACK_CAMERA,
            targetZoomRatio = logicalMin.coerceAtLeast(0.5f),
            isUltrawideAvailable = true
        )
    }
    val physicalUwId = detectPhysicalRearUltraWideCameraId(provider)
    if (physicalUwId != null) {
        return CameraXController.UltrawideSelection(
            selector = buildPhysicalCameraSelector(physicalUwId),
            targetZoomRatio = 1.0f,
            isUltrawideAvailable = true
        )
    }
    return CameraXController.UltrawideSelection(
        selector = CameraSelector.DEFAULT_BACK_CAMERA,
        targetZoomRatio = 1.0f,
        isUltrawideAvailable = false
    )
}

internal fun CameraXController.detectUltraWideBackHardwareImpl(provider: ProcessCameraProvider): CameraXController.DetectedUltraWideHardware {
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
        CameraXController.DetectedUltraWideHardware(
            primaryCameraId = effectiveResult.primaryCameraId,
            hasLogicalWide = effectiveResult.hasLogicalUltraWideZoom,
            standalonePhysicalId = rawStandalone,
            logicalSubPhysicalId = rawSub,
            primaryPhysicalSubIds = effectiveResult.primaryPhysicalSubIds,
            shouldProbeWideUnlock = effectiveResult.shouldProbeWideUnlock,
            estimatedMinZoom = effectiveResult.estimatedUltrawideRatio,
            resolutionResult = effectiveResult
        )
    }.getOrDefault(CameraXController.DetectedUltraWideHardware())
}

internal fun CameraXController.buildPhysicalCameraSelectorImpl(cameraId: String): CameraSelector {
    return CameraSelector.Builder()
        .addCameraFilter { infos ->
            infos.filter { info ->
                runCatching { Camera2CameraInfo.from(info).cameraId == cameraId }.getOrDefault(false)
            }
        }
        .build()
}

internal fun CameraXController.buildLogicalSubCameraSelectorImpl(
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

internal fun CameraXController.buildPhysicalCameraSelectorIfSelectableImpl(
    provider: ProcessCameraProvider,
    cameraId: String
): CameraSelector? {
    val existsInCameraX = provider.availableCameraInfos.any { info ->
        runCatching { Camera2CameraInfo.from(info).cameraId == cameraId }.getOrDefault(false)
    }
    return if (existsInCameraX) buildPhysicalCameraSelector(cameraId) else null
}

internal fun CameraXController.queryCapabilitiesImpl(
    cameraInfo: CameraInfo?,
    hasBack: Boolean,
    hasFront: Boolean,
    lensFacing: CameraLensFacing,
    hasSeparatePhysicalUltraWide: Boolean,
    extMgr: ExtensionsManager?,
    selectorForExt: CameraSelector?): CameraCapabilities {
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

internal fun CameraXController.setZoomRatioImpl(ratio: Float) {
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

internal fun CameraXController.applyWideLensActionImpl(action: WideLensAction, targetZoom: Float) {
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

internal fun CameraXController.computeHardwareZoomTargetImpl(cam: androidx.camera.core.Camera, desiredZoom: Float): Float {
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

internal fun CameraXController.setExposureIndexImpl(index: Int) {
    val cam = camera ?: return
    val range = cam.cameraInfo.exposureState.exposureCompensationRange
    if (range.lower < range.upper) {
        cam.cameraControl.setExposureCompensationIndex(index.coerceIn(range.lower, range.upper))
    }
}

internal fun CameraXController.currentCameraSupportsAutofocusImpl(): Boolean {
    val cam = camera ?: return true
    val afModes = runCatching {
        Camera2CameraInfo.from(cam.cameraInfo)
            .getCameraCharacteristic(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES)
    }.getOrNull()
    return supportsAutofocus(afModes)
}

internal fun CameraXController.tapToFocusImpl(previewView: PreviewView, x: Float, y: Float) {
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

internal fun CameraXController.lockFocusAndExposureImpl(previewView: PreviewView, x: Float, y: Float) {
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

internal fun CameraXController.unlockFocusAndExposureImpl() {
    runCatching { camera?.cameraControl?.cancelFocusAndMetering() }
}

internal fun CameraXController.applyFlashModeImpl(flashMode: CameraFlashMode, lensFacing: CameraLensFacing) {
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

internal fun CameraXController.snapshotPreviewBitmapImpl(previewView: PreviewView?): Bitmap? {
    val pv = previewView ?: return null
    if (pv.width <= 0 || pv.height <= 0) return null
    return runCatching { pv.bitmap }.getOrNull()
}

internal fun CameraXController.ensureVideoCaptureReadyImpl(onResult: (Boolean) -> Unit) {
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

internal fun CameraXController.startRecordingImpl(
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

internal fun CameraXController.pauseRecordingImpl() {
    runCatching { activeRecording?.pause() }
}

internal fun CameraXController.resumeRecordingImpl() {
    runCatching { activeRecording?.resume() }
}

internal fun CameraXController.stopRecordingImpl() {
    liveGlProcessor.setRecordingActive(false)
    runCatching { activeRecording?.stop() }
    activeRecording = null
}

internal fun CameraXController.setNightBoostExposureImpl(enabled: Boolean, baseExposureIndex: Int) {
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

internal fun CameraXController.capturePhotoFastSnapAwareImpl(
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
    val useFastSnap = CameraXController.shouldUseFastSnap(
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

internal fun CameraXController.capturePhotoImpl(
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

internal fun CameraXController.capturePhotoWithFormatImpl(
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

internal fun CameraXController.releaseImpl() {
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

internal fun CameraXController.shutdownImpl() {
    release()
    runCatching { analysisExecutor.shutdown() }
}
