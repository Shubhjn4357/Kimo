package com.kimo.feature.camera.data.camera

import android.content.Context
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import android.util.Size as AndroidSize
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.CameraInfo
import androidx.camera.core.CameraSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import com.kimo.feature.camera.domain.model.CameraZoomStop
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.roundToInt

/**
 * Sealed representation of rear camera lenses resolved from hardware telemetry.
 */
sealed interface CameraLensOption {
    val zoomRatio: Float
    val label: String
    val badgeText: String
    val focalLength35mmEquiv: Int
    val physicalCameraId: String?
    val isOptical: Boolean

    data class Ultrawide(
        override val zoomRatio: Float = 0.6f,
        override val label: String = formatZoomStopLabel(zoomRatio),
        override val badgeText: String = formatNothingZoomBadge(zoomRatio),
        override val focalLength35mmEquiv: Int = (zoomRatio * 24f).roundToInt().coerceAtLeast(10),
        override val physicalCameraId: String? = null,
        override val isOptical: Boolean = true
    ) : CameraLensOption

    data class Wide(
        override val zoomRatio: Float = 1.0f,
        override val label: String = "1x",
        override val badgeText: String = "1",
        override val focalLength35mmEquiv: Int = 24,
        override val physicalCameraId: String? = null,
        override val isOptical: Boolean = true
    ) : CameraLensOption

    data class TeleCrop(
        override val zoomRatio: Float = 2.0f,
        override val label: String = formatZoomStopLabel(zoomRatio),
        override val badgeText: String = formatNothingZoomBadge(zoomRatio),
        override val focalLength35mmEquiv: Int = (zoomRatio * 24f).roundToInt().coerceAtLeast(24),
        override val physicalCameraId: String? = null,
        override val isOptical: Boolean = false
    ) : CameraLensOption
}

fun formatZoomStopLabel(ratio: Float): String {
    val roundedTenth = (ratio * 10f).roundToInt() / 10f
    return if (abs(roundedTenth - roundedTenth.roundToInt().toFloat()) < 0.05f) {
        "${roundedTenth.roundToInt()}x"
    } else {
        String.format(Locale.US, "%.1fx", roundedTenth)
    }
}

fun formatNothingZoomBadge(ratio: Float): String {
    val roundedTenth = (ratio * 10f).roundToInt() / 10f
    return if (abs(roundedTenth - roundedTenth.roundToInt().toFloat()) < 0.05f) {
        "${roundedTenth.roundToInt()}"
    } else {
        String.format(Locale.US, "%.1f", roundedTenth)
    }
}

/**
 * Multi-camera hardware architecture strategy discovered for back cameras.
 */
enum class MultiCameraStrategy {
    /** Strategy A: Logical multi-camera exposes continuous minZoomRatio < 1.0f via setZoomRatio(). */
    LOGICAL_MULTI_CAMERA,

    /** Strategy B: Standalone physical camera IDs or logical physical sub-IDs queried via Camera2CameraInfo / CameraManager. */
    PHYSICAL_CAMERA_SWITCH,

    /** Fallback: Single back camera with minZoomRatio == 1.0f -> hide 0.6x and show 1x (+ 2x digital crop). */
    SINGLE_CAMERA_FALLBACK
}

/**
 * Pure camera characteristics snapshot used by [CameraLensResolver] for deterministic hardware discovery & tests.
 */
data class CameraHardwareDescriptor(
    val cameraId: String,
    val lensFacing: Int = CameraCharacteristics.LENS_FACING_BACK,
    val focalLengthsMm: List<Float> = emptyList(),
    val sensorWidthMm: Float? = null,
    val sensorHeightMm: Float? = null,
    val minZoomRatio: Float = 1.0f,
    val maxZoomRatio: Float = 4.0f,
    val isBackwardCompatible: Boolean = true,
    val isLogicalMultiCamera: Boolean = false,
    val supportsPreviewResolution: Boolean = true,
    val physicalSubCameraIds: Set<String> = emptySet(),
    val isSelectableViaCameraX: Boolean = true,
    val intrinsicZoomRatio: Float? = null,
    val isHiddenFromCameraIdList: Boolean = false,
    val hasMultiResolutionStreamMap: Boolean = false,
    val isInCameraIdList: Boolean = true,
    val hasYuvOutput: Boolean = true
) {
    val smallestFocalLengthMm: Float?
        get() = focalLengthsMm.filter { it > 0f }.minOrNull()

    /** Standard 1x focal length: for multi-focal logical cameras, pick standard ~23-28mm range over the widest element. */
    val standardFocalLengthMm: Float?
        get() = focalLengthsMm.filter { it > 0f }.let { list ->
            list.firstOrNull { it >= 3.2f } ?: list.maxOrNull()
        }

    /** Horizontal field of view in degrees using rectilinear pinhole model: 2 * atan(sensorW / (2 * f)). */
    val horizontalFovDegrees: Float?
        get() {
            val f = smallestFocalLengthMm ?: return null
            val w = sensorWidthMm?.takeIf { it > 0.5f } ?: return null
            val fovRad = 2.0 * atan(w / (2.0 * f))
            return Math.toDegrees(fovRad).toFloat()
        }

    /** Standard 1x horizontal FOV for logical cameras that bundle multiple focal lengths. */
    val standardHorizontalFovDegrees: Float?
        get() {
            val f = standardFocalLengthMm ?: return null
            val w = sensorWidthMm?.takeIf { it > 0.5f } ?: return null
            val fovRad = 2.0 * atan(w / (2.0 * f))
            return Math.toDegrees(fovRad).toFloat()
        }

    /** Approximate 35mm full-frame equivalent focal length based on 36mm full-frame horizontal width. */
    val equivalent35mmFocalMm: Float?
        get() {
            val f = smallestFocalLengthMm ?: return null
            val w = sensorWidthMm?.takeIf { it > 0.5f } ?: return null
            return f * (36f / w)
        }

    val standardEquivalent35mmFocalMm: Float?
        get() {
            val f = standardFocalLengthMm ?: return null
            val w = sensorWidthMm?.takeIf { it > 0.5f } ?: return null
            return f * (36f / w)
        }
}

/**
 * Complete lens discovery result consumed by CameraXController and UI zoom components.
 */
data class LensResolutionResult(
    val strategy: MultiCameraStrategy,
    val availableLenses: List<CameraLensOption>,
    val primaryCameraId: String? = null,
    val ultrawideStandaloneId: String? = null,
    val ultrawideLogicalSubId: String? = null,
    val hasLogicalUltraWideZoom: Boolean = false,
    val minZoomRatio: Float = 1.0f,
    val maxZoomRatio: Float = 4.0f,
    val estimatedUltrawideRatio: Float = 0.6f,
    val primaryPhysicalSubIds: Set<String> = emptySet(),
    val shouldProbeWideUnlock: Boolean = false,
    val diagnosticSummary: String = "",
    val publicCameraIdList: List<String> = emptyList(),
    val cameraXCameraIds: List<String> = emptyList(),
    val directCamera2UltrawideId: String? = null
) {
    val hasUltrawide: Boolean
        get() = availableLenses.any { it is CameraLensOption.Ultrawide }

    fun toZoomStops(): List<CameraZoomStop> = availableLenses.map { lens ->
        CameraZoomStop(
            label = lens.label,
            ratio = lens.zoomRatio,
            isOpticalEquivalent = lens.isOptical
        )
    }
}

/**
 * Hardware-aware lens discovery engine implementing:
 * - Strategy A (Logical Multi-Camera): minZoomRatio < 1.0f continuous zoom
 * - Strategy B (Separate Physical Camera IDs): CameraManager + Camera2CameraInfo focal length & sensor size FOV ranking
 * - Fallback: Single 1.0x sensor -> gracefully hides 0.6x and exposes 1x (+ 2x digital crop)
 */
object CameraLensResolver {

    /**
     * Computes horizontal Field of View in degrees using active sensor width and minimum focal length:
     * FoV = 2 * atan(sensorWidth / (2 * focalLength)).
     */
    @OptIn(ExperimentalCamera2Interop::class)
    fun calculateHorizontalFovDegrees(cameraInfo: CameraInfo): Float {
        val c2 = runCatching { Camera2CameraInfo.from(cameraInfo) }.getOrNull() ?: return 0f
        val focalLength = c2.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
            ?.filter { it > 0f }
            ?.minOrNull() ?: return 0f
        val physicalSize = c2.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE) ?: return 0f
        val activeArray = c2.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE)
        val pixelArray = c2.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE)
        val sensorWidth = computeActiveSensorWidthMm(physicalSize.width, activeArray?.width(), pixelArray?.width)
            ?: return 0f
        if (focalLength <= 0f || sensorWidth <= 0f) return 0f
        val fovRadians = 2.0 * atan((sensorWidth / (2.0 * focalLength)).toDouble())
        return Math.toDegrees(fovRadians).toFloat()
    }

    /**
     * Queries live CameraManager and CameraX ProcessCameraProvider characteristics to resolve back camera lenses.
     */
    @OptIn(ExperimentalCamera2Interop::class)
    fun resolveBackLenses(
        context: Context,
        provider: ProcessCameraProvider
    ): LensResolutionResult {
        val camManager = runCatching {
            context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
        }.getOrNull()

        val defaultBackInfo = runCatching { provider.getCameraInfo(CameraSelector.DEFAULT_BACK_CAMERA) }.getOrNull()
        val defaultBackId = defaultBackInfo?.let { runCatching { Camera2CameraInfo.from(it).cameraId }.getOrNull() }

        val descriptorsById = linkedMapOf<String, CameraHardwareDescriptor>()

        // 1) All top-level back CameraX CameraInfos
        for (info in provider.availableCameraInfos) {
            val desc = buildDescriptorFromCameraInfo(
                cameraInfo = info,
                camManager = camManager,
                isSelectableViaCameraX = true
            ) ?: continue
            if (desc.lensFacing == CameraCharacteristics.LENS_FACING_BACK) {
                descriptorsById[desc.cameraId] = desc
            }
        }

        // 2) Hidden CameraX physicalCameraInfos attached to ANY top-level logical back camera
        val topBackInfos = buildList {
            if (defaultBackInfo != null) add(defaultBackInfo)
            provider.availableCameraInfos.forEach { info ->
                if (info !== defaultBackInfo) {
                    val c2 = runCatching { Camera2CameraInfo.from(info) }.getOrNull()
                    if (c2?.getCameraCharacteristic(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK) {
                        add(info)
                    }
                }
            }
        }
        for (backInfo in topBackInfos) {
            val subInfos = runCatching { backInfo.physicalCameraInfos }.getOrDefault(emptySet())
            for (subInfo in subInfos) {
                val c2 = runCatching { Camera2CameraInfo.from(subInfo) }.getOrNull() ?: continue
                if (descriptorsById.containsKey(c2.cameraId)) continue
                val subDesc = buildDescriptorFromCameraInfo(
                    cameraInfo = subInfo,
                    camManager = camManager,
                    isSelectableViaCameraX = false,
                    fallbackFacing = CameraCharacteristics.LENS_FACING_BACK
                ) ?: continue
                if (subDesc.lensFacing == CameraCharacteristics.LENS_FACING_BACK) {
                    descriptorsById[subDesc.cameraId] = subDesc
                }
            }
        }

        // 3) Direct CameraManager enumeration catches OEMs where auxiliary physical sensors exist in Camera2
        var publicIdList: List<String> = emptyList()
        val cameraXIds = provider.availableCameraInfos.mapNotNull { info ->
            runCatching { Camera2CameraInfo.from(info).cameraId }.getOrNull()
        }
        if (camManager != null) {
            val allIds = runCatching { camManager.cameraIdList }.getOrNull().orEmpty()
            publicIdList = allIds.toList()
            for (camId in allIds) {
                if (descriptorsById.containsKey(camId)) continue
                val chars = runCatching { camManager.getCameraCharacteristics(camId) }.getOrNull() ?: continue
                val facing = chars.get(CameraCharacteristics.LENS_FACING) ?: continue
                if (facing != CameraCharacteristics.LENS_FACING_BACK) continue
                descriptorsById[camId] = buildDescriptorFromCharacteristics(
                    cameraId = camId,
                    chars = chars,
                    isSelectableViaCameraX = false,
                    isHiddenFromCameraIdList = false,
                    isInCameraIdList = true
                )
            }
            // API 30+: concurrentCameraIds occasionally advertises rear IDs skipped by CameraX
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val concSets = runCatching { camManager.concurrentCameraIds }.getOrNull().orEmpty()
                for (combo in concSets) {
                    for (camId in combo) {
                        if (descriptorsById.containsKey(camId)) continue
                        val chars = runCatching { camManager.getCameraCharacteristics(camId) }.getOrNull() ?: continue
                        val facing = chars.get(CameraCharacteristics.LENS_FACING) ?: continue
                        if (facing != CameraCharacteristics.LENS_FACING_BACK) continue
                        descriptorsById[camId] = buildDescriptorFromCharacteristics(
                            cameraId = camId,
                            chars = chars,
                            isSelectableViaCameraX = false,
                            isHiddenFromCameraIdList = camId !in publicIdList,
                            isInCameraIdList = camId in publicIdList
                        )
                    }
                }
            }
            // Also inspect physical sub-IDs of every discovered logical back camera on API 28+
            val knownParentSubIds = linkedSetOf<String>()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val parentIds = descriptorsById.keys.toList()
                for (parentId in parentIds) {
                    val parentChars = runCatching { camManager.getCameraCharacteristics(parentId) }.getOrNull() ?: continue
                    val subIds = runCatching { parentChars.physicalCameraIds }.getOrNull().orEmpty()
                    knownParentSubIds.addAll(subIds)
                    for (subId in subIds) {
                        if (descriptorsById.containsKey(subId)) continue
                        val pChars = runCatching { camManager.getCameraCharacteristics(subId) }.getOrNull() ?: continue
                        val facing = pChars.get(CameraCharacteristics.LENS_FACING) ?: CameraCharacteristics.LENS_FACING_BACK
                        if (facing != CameraCharacteristics.LENS_FACING_BACK) continue
                        descriptorsById[subId] = buildDescriptorFromCharacteristics(
                            cameraId = subId,
                            chars = pChars,
                            isSelectableViaCameraX = false,
                            isHiddenFromCameraIdList = subId !in publicIdList,
                            isInCameraIdList = subId in publicIdList
                        )
                    }
                }
            }
            // 4) Probe hidden OEM auxiliary IDs omitted from cameraIdList & physicalCameraIds
            val hiddenProbeIds = buildList {
                for (i in 0..25) add(i.toString())
                for (i in 50..60) add(i.toString())
                for (i in 100..105) add(i.toString())
            }
            for (probeId in hiddenProbeIds) {
                if (descriptorsById.containsKey(probeId)) continue
                val pChars = runCatching { camManager.getCameraCharacteristics(probeId) }.getOrNull() ?: continue
                val facing = pChars.get(CameraCharacteristics.LENS_FACING)
                    ?: if (probeId in knownParentSubIds) CameraCharacteristics.LENS_FACING_BACK else continue
                if (facing != CameraCharacteristics.LENS_FACING_BACK) continue
                descriptorsById[probeId] = buildDescriptorFromCharacteristics(
                    cameraId = probeId,
                    chars = pChars,
                    isSelectableViaCameraX = false,
                    isHiddenFromCameraIdList = probeId !in knownParentSubIds && probeId !in publicIdList,
                    isInCameraIdList = probeId in publicIdList
                )
            }
        }

        val result = resolveFromDescriptors(
            descriptors = descriptorsById.values.toList(),
            defaultBackCameraId = defaultBackId,
            publicCameraIdList = publicIdList,
            cameraXCameraIds = cameraXIds
        )
        runCatching {
            val summary = descriptorsById.values.joinToString(" | ") { d ->
                "id=${d.cameraId}(sel=${d.isSelectableViaCameraX},inList=${d.isInCameraIdList},hid=${d.isHiddenFromCameraIdList},log=${d.isLogicalMultiCamera},bw=${d.isBackwardCompatible},prev=${d.supportsPreviewResolution},f=${d.focalLengthsMm},w=${d.sensorWidthMm},z=${d.minZoomRatio}..${d.maxZoomRatio},intr=${d.intrinsicZoomRatio},subs=${d.physicalSubCameraIds})"
            }
            android.util.Log.i(
                "CameraLensResolver",
                "model=${Build.MANUFACTURER}/${Build.MODEL} default=$defaultBackId osIds=$publicIdList camX=$cameraXIds strategy=${result.strategy} uwMin=${result.minZoomRatio} uwStandalone=${result.ultrawideStandaloneId} uwSub=${result.ultrawideLogicalSubId} directC2=${result.directCamera2UltrawideId} probe=${result.shouldProbeWideUnlock} [$summary]"
            )
        }
        return result
    }

    /**
     * Pure resolution logic operating on [CameraHardwareDescriptor] snapshots for deterministic unit tests.
     */
    fun resolveFromDescriptors(
        descriptors: List<CameraHardwareDescriptor>,
        defaultBackCameraId: String? = null,
        publicCameraIdList: List<String> = emptyList(),
        cameraXCameraIds: List<String> = emptyList()
    ): LensResolutionResult {
        val allSubIds = descriptors.flatMap { it.physicalSubCameraIds }.toSet()
        val eligibleBack = descriptors.filter { desc ->
            if (desc.lensFacing != CameraCharacteristics.LENS_FACING_BACK) return@filter false
            // Physical sub-cameras of a logical camera often omit BACKWARD_COMPATIBLE or full preview/YUV maps
            // on Android Camera2 HALs even though they power < 1.0x ultrawide sub-streams.
            val isLogicalSubCamera = desc.cameraId in allSubIds
            val isKnownAuxSubCamera = !desc.isSelectableViaCameraX &&
                !desc.isHiddenFromCameraIdList &&
                desc.focalLengthsMm.isNotEmpty()
            val supportsImaging = desc.hasYuvOutput && desc.supportsPreviewResolution
            (desc.isBackwardCompatible && supportsImaging) || isLogicalSubCamera || (isKnownAuxSubCamera && desc.hasYuvOutput)
        }
        if (eligibleBack.isEmpty()) {
            return LensResolutionResult(
                strategy = MultiCameraStrategy.SINGLE_CAMERA_FALLBACK,
                availableLenses = listOf(CameraLensOption.Wide(), CameraLensOption.TeleCrop(2.0f)),
                minZoomRatio = 1.0f,
                maxZoomRatio = 4.0f,
                diagnosticSummary = "1x only (no rear multi-cam exposed · osIds=${publicCameraIdList.joinToString(",")})",
                publicCameraIdList = publicCameraIdList,
                cameraXCameraIds = cameraXCameraIds
            )
        }

        val selectableBack = eligibleBack.filter { it.isSelectableViaCameraX }.ifEmpty { eligibleBack }

        // Pick standard 1x primary camera ("0", defaultBackCameraId, or ~23-24mm equiv camera)
        val primary = selectPrimaryCamera(eligibleBack, selectableBack, defaultBackCameraId)
        val primaryFocal = primary.standardFocalLengthMm ?: 4.2f
        val primarySmallestFocal = primary.smallestFocalLengthMm ?: primaryFocal
        val primarySensorW = primary.sensorWidthMm?.takeIf { it > 0.5f } ?: 5.6f
        val primaryTanHalfFov = (primarySensorW / (2.0 * primaryFocal)).toFloat().coerceAtLeast(0.1f)
        val primaryFovDeg = primary.standardHorizontalFovDegrees
            ?: Math.toDegrees(2.0 * atan(primaryTanHalfFov.toDouble())).toFloat()

        // Logical zoom capability check on primary / default camera (Strategy A)
        val logicalMinZoom = primary.minZoomRatio.takeIf { it > 0.1f } ?: 1.0f
        val hasMultiFocalLogicalWide = primary.isLogicalMultiCamera &&
            primary.focalLengthsMm.size >= 2 &&
            primarySmallestFocal < primaryFocal * 0.82f
        val hasLogicalWide = logicalMinZoom < 0.92f || hasMultiFocalLogicalWide
        val maxZoom = maxOf(primary.maxZoomRatio, eligibleBack.maxOf { it.maxZoomRatio }, 1.0f)

        fun isWiderThanPrimary(cand: CameraHardwareDescriptor): Boolean {
            if (cand.cameraId == primary.cameraId) return false
            if (cand.minZoomRatio in 0.1f..0.919f) return true
            val byIntrinsic = cand.intrinsicZoomRatio?.let { it in 0.25f..0.90f } == true
            if (byIntrinsic) return true
            val f = cand.smallestFocalLengthMm ?: return false
            val bothHaveSensorSize = cand.sensorWidthMm != null && cand.sensorWidthMm > 0.5f &&
                primary.sensorWidthMm != null && primary.sensorWidthMm > 0.5f
            if (bothHaveSensorSize) {
                // Compare true horizontal FOV & 35mm equiv so tiny-sensor macro lenses (~2mm f on 1/5" sensor)
                // are never falsely classified as ultrawide 0.6x sensors.
                val candTanHalf = (cand.sensorWidthMm!! / (2.0 * f)).toFloat().coerceAtLeast(0.1f)
                val candFovDeg = cand.horizontalFovDegrees ?: Math.toDegrees(2.0 * atan(candTanHalf.toDouble())).toFloat()
                val byFov = candTanHalf > primaryTanHalfFov * 1.08f || candFovDeg > primaryFovDeg * 1.06f
                val byEquiv = cand.equivalent35mmFocalMm?.let { eq ->
                    val primEq = primary.standardEquivalent35mmFocalMm ?: 24f
                    eq < minOf(20.5f, primEq * 0.85f)
                } == true
                return byFov || byEquiv
            }
            // Fallback when OEM omits SENSOR_INFO_PHYSICAL_SIZE: compare raw focal length
            return f < primaryFocal * 0.82f
        }

        // Check Strategy B: widest-angle back camera (smallest focal length / widest horizontal FOV)
        val ultrawideCandidates = eligibleBack.filter(::isWiderThanPrimary)
        val hiddenRestrictedWide = descriptors.filter { desc ->
            desc.lensFacing == CameraCharacteristics.LENS_FACING_BACK &&
                desc.isHiddenFromCameraIdList &&
                desc.cameraId !in primary.physicalSubCameraIds &&
                isWiderThanPrimary(desc)
        }

        val bestStandaloneUw = ultrawideCandidates
            .filter { it.isSelectableViaCameraX }
            .maxByOrNull { scoreUltrawideCandidate(it, primarySensorW) }

        val bestSubUw = ultrawideCandidates
            .filter { !it.isSelectableViaCameraX && it.cameraId in primary.physicalSubCameraIds }
            .maxByOrNull { scoreUltrawideCandidate(it, primarySensorW) }
            ?: ultrawideCandidates
                .filter { !it.isSelectableViaCameraX && !it.isHiddenFromCameraIdList && primary.isLogicalMultiCamera && !it.isInCameraIdList }
                .maxByOrNull { scoreUltrawideCandidate(it, primarySensorW) }

        // Standalone camera2 ID listed in cameraIdList (NOT in CameraX availableCameraInfos & NOT a sub-ID of primary)
        val bestDirectC2Uw = ultrawideCandidates
            .filter {
                !it.isSelectableViaCameraX &&
                    it.isInCameraIdList &&
                    it.cameraId !in primary.physicalSubCameraIds &&
                    it.supportsPreviewResolution
            }
            .maxByOrNull { scoreUltrawideCandidate(it, primarySensorW) }

        val chosenPhysicalUw = bestStandaloneUw ?: bestSubUw

        val estimatedUwRatio = when {
            logicalMinZoom < 0.92f -> snapUltrawideRatio(logicalMinZoom)
            chosenPhysicalUw != null -> {
                val f = chosenPhysicalUw.smallestFocalLengthMm
                val intrinsic = chosenPhysicalUw.intrinsicZoomRatio?.takeIf { it in 0.25f..0.90f }
                val est = if (intrinsic != null) {
                    intrinsic
                } else if (f != null && chosenPhysicalUw.sensorWidthMm != null && primary.sensorWidthMm != null) {
                    primaryTanHalfFov / (chosenPhysicalUw.sensorWidthMm / (2.0 * f)).toFloat().coerceAtLeast(0.1f)
                } else if (f != null) {
                    f / primaryFocal
                } else {
                    0.6f
                }
                snapUltrawideRatio(est)
            }
            hasMultiFocalLogicalWide -> snapUltrawideRatio(primarySmallestFocal / primaryFocal)
            else -> 1.0f
        }

        val strategy = when {
            logicalMinZoom < 0.92f -> MultiCameraStrategy.LOGICAL_MULTI_CAMERA
            chosenPhysicalUw != null -> MultiCameraStrategy.PHYSICAL_CAMERA_SWITCH
            hasMultiFocalLogicalWide -> MultiCameraStrategy.LOGICAL_MULTI_CAMERA
            else -> MultiCameraStrategy.SINGLE_CAMERA_FALLBACK
        }

        val effectiveMinZoom = when (strategy) {
            MultiCameraStrategy.LOGICAL_MULTI_CAMERA -> if (logicalMinZoom < 0.92f) {
                logicalMinZoom.coerceIn(0.4f, 0.9f)
            } else {
                estimatedUwRatio.coerceIn(0.45f, 0.85f)
            }
            MultiCameraStrategy.PHYSICAL_CAMERA_SWITCH -> estimatedUwRatio.coerceIn(0.5f, 0.7f)
            MultiCameraStrategy.SINGLE_CAMERA_FALLBACK -> logicalMinZoom.coerceAtLeast(1.0f)
        }

        val shouldProbeUnlock = strategy == MultiCameraStrategy.SINGLE_CAMERA_FALLBACK && (
            primary.isLogicalMultiCamera ||
                primary.physicalSubCameraIds.size >= 2 ||
                primary.hasMultiResolutionStreamMap ||
                hiddenRestrictedWide.isNotEmpty() ||
                bestDirectC2Uw != null
            )

        val lenses = buildSealedLensList(
            strategy = strategy,
            ultrawideRatio = estimatedUwRatio,
            ultrawideCameraId = chosenPhysicalUw?.cameraId,
            primaryCameraId = primary.cameraId,
            maxZoom = maxZoom
        )

        val osIdsTag = if (publicCameraIdList.isNotEmpty()) publicCameraIdList.joinToString(",") else "?"
        val camXTag = if (cameraXCameraIds.isNotEmpty()) cameraXCameraIds.joinToString(",") else "?"
        val subIdsTag = if (primary.physicalSubCameraIds.isNotEmpty()) primary.physicalSubCameraIds.joinToString(",") else "none"
        val focalTag = if (primary.focalLengthsMm.isNotEmpty()) primary.focalLengthsMm.joinToString(",") { String.format(Locale.US, "%.2f", it) } else "?"
        val summary = when (strategy) {
            MultiCameraStrategy.LOGICAL_MULTI_CAMERA ->
                "Strategy A • Logical (${formatZoomStopLabel(effectiveMinZoom)}–${maxZoom.roundToInt()}x, id=${primary.cameraId}, subs=$subIdsTag)"
            MultiCameraStrategy.PHYSICAL_CAMERA_SWITCH -> if (bestStandaloneUw != null) {
                "Strategy B • Physical (${formatZoomStopLabel(estimatedUwRatio)} id=${bestStandaloneUw.cameraId}, 1x=${primary.cameraId})"
            } else {
                "Strategy B • Sub-ID (${formatZoomStopLabel(estimatedUwRatio)} sub=${bestSubUw?.cameraId}, 1x=${primary.cameraId})"
            }
            MultiCameraStrategy.SINGLE_CAMERA_FALLBACK -> when {
                hiddenRestrictedWide.isNotEmpty() -> {
                    val hiddenIds = hiddenRestrictedWide.joinToString(",") { it.cameraId }
                    "Single lens exposed (aux id=$hiddenIds blocked by OS HAL · camIds=$osIdsTag)"
                }
                bestDirectC2Uw != null ->
                    "1x in CameraX (camId=${bestDirectC2Uw.cameraId} wide skipped by CameraX · camIds=$osIdsTag, camX=$camXTag)"
                else ->
                    "1x only (id=${primary.cameraId}, camIds=$osIdsTag, camX=$camXTag, subs=$subIdsTag, f=[$focalTag], log=${if (primary.isLogicalMultiCamera) "T" else "F"}, zoom=${logicalMinZoom}–${maxZoom.roundToInt()}x)"
            }
        }

        return LensResolutionResult(
            strategy = strategy,
            availableLenses = lenses,
            primaryCameraId = primary.cameraId,
            ultrawideStandaloneId = bestStandaloneUw?.cameraId,
            ultrawideLogicalSubId = bestSubUw?.cameraId,
            hasLogicalUltraWideZoom = hasLogicalWide,
            minZoomRatio = effectiveMinZoom,
            maxZoomRatio = maxZoom.coerceAtLeast(1.0f),
            estimatedUltrawideRatio = estimatedUwRatio,
            primaryPhysicalSubIds = primary.physicalSubCameraIds,
            shouldProbeWideUnlock = shouldProbeUnlock,
            diagnosticSummary = summary,
            publicCameraIdList = publicCameraIdList,
            cameraXCameraIds = cameraXCameraIds,
            directCamera2UltrawideId = bestDirectC2Uw?.cameraId
        )
    }

    private fun selectPrimaryCamera(
        allBack: List<CameraHardwareDescriptor>,
        selectableBack: List<CameraHardwareDescriptor>,
        defaultBackCameraId: String?
    ): CameraHardwareDescriptor {
        // Strategy A priority: if any selectable back camera already exposes < 0.92f logical zoom, prefer it
        val logicalWidePrimary = selectableBack.firstOrNull { it.minZoomRatio < 0.92f }
        if (logicalWidePrimary != null) return logicalWidePrimary

        // Explicit default from CameraX if present and near standard ~23-24mm FOV
        val byDefault = defaultBackCameraId?.let { defId ->
            selectableBack.firstOrNull { it.cameraId == defId }
        }
        val zeroId = selectableBack.firstOrNull { it.cameraId == "0" }
            ?: allBack.firstOrNull { it.cameraId == "0" }
        if (byDefault != null && (byDefault.isLogicalMultiCamera || byDefault.equivalent35mmFocalMm == null || byDefault.equivalent35mmFocalMm!! >= 19.5f)) {
            return byDefault
        }
        if (zeroId != null) return zeroId
        return selectableBack.minByOrNull { cand ->
            val eq = cand.equivalent35mmFocalMm ?: return@minByOrNull 100f
            abs(eq - 24f)
        } ?: selectableBack.first()
    }

    private fun scoreUltrawideCandidate(
        cand: CameraHardwareDescriptor,
        fallbackSensorWidthMm: Float
    ): Double {
        val fov = cand.horizontalFovDegrees?.toDouble()
        if (fov != null && fov > 0.0) return fov
        val f = cand.smallestFocalLengthMm?.toDouble() ?: return 0.0
        val w = (cand.sensorWidthMm ?: fallbackSensorWidthMm).toDouble()
        return Math.toDegrees(2.0 * atan(w / (2.0 * f)))
    }

    private fun snapUltrawideRatio(rawRatio: Float): Float {
        val clamped = rawRatio.coerceIn(0.45f, 0.85f)
        return when {
            clamped <= 0.54f -> 0.5f
            clamped <= 0.68f -> 0.6f
            else -> ((clamped * 10f).roundToInt() / 10f).coerceIn(0.5f, 0.8f)
        }
    }

    private fun buildSealedLensList(
        strategy: MultiCameraStrategy,
        ultrawideRatio: Float,
        ultrawideCameraId: String?,
        primaryCameraId: String?,
        maxZoom: Float
    ): List<CameraLensOption> {
        val list = mutableListOf<CameraLensOption>()
        if (strategy != MultiCameraStrategy.SINGLE_CAMERA_FALLBACK && ultrawideRatio < 0.92f) {
            list += CameraLensOption.Ultrawide(
                zoomRatio = ultrawideRatio,
                physicalCameraId = ultrawideCameraId
            )
        }
        list += CameraLensOption.Wide(
            zoomRatio = 1.0f,
            physicalCameraId = primaryCameraId
        )
        if (maxZoom >= 2.0f - 0.05f) {
            list += CameraLensOption.TeleCrop(
                zoomRatio = 2.0f,
                physicalCameraId = primaryCameraId,
                isOptical = maxZoom >= 4.0f
            )
        }
        if (maxZoom >= 3.0f - 0.05f && maxZoom >= 6.0f) {
            list += CameraLensOption.TeleCrop(
                zoomRatio = 3.0f,
                physicalCameraId = primaryCameraId,
                isOptical = true
            )
        }
        if (maxZoom >= 5.0f - 0.05f && maxZoom >= 10.0f) {
            list += CameraLensOption.TeleCrop(
                zoomRatio = 5.0f,
                physicalCameraId = primaryCameraId,
                isOptical = true
            )
        }
        return list
    }

    @OptIn(ExperimentalCamera2Interop::class)
    private fun buildDescriptorFromCameraInfo(
        cameraInfo: CameraInfo,
        camManager: CameraManager?,
        isSelectableViaCameraX: Boolean,
        fallbackFacing: Int? = null
    ): CameraHardwareDescriptor? {
        val c2 = runCatching { Camera2CameraInfo.from(cameraInfo) }.getOrNull() ?: return null
        val id = c2.cameraId
        val chars = runCatching { camManager?.getCameraCharacteristics(id) }.getOrNull()
        val facing = c2.getCameraCharacteristic(CameraCharacteristics.LENS_FACING)
            ?: chars?.get(CameraCharacteristics.LENS_FACING)
            ?: fallbackFacing
            ?: return null
        val c2Focals = c2.getCameraCharacteristic(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
            ?.filter { it > 0f }.orEmpty()
        val cmFocals = chars?.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
            ?.filter { it > 0f }.orEmpty()
        val focalLengths = if (cmFocals.size > c2Focals.size) cmFocals else c2Focals.ifEmpty { cmFocals }
        val physicalSize = c2.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)
            ?: chars?.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)
        val activeArray = c2.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE)
            ?: chars?.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE)
        val pixelArray = c2.getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE)
            ?: chars?.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE)
        val activeSensorW = computeActiveSensorWidthMm(physicalSize?.width, activeArray?.width(), pixelArray?.width)
        val activeSensorH = computeActiveSensorHeightMm(physicalSize?.height, activeArray?.height(), pixelArray?.height)
        val availCaps = c2.getCameraCharacteristic(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
            ?.takeIf { it.isNotEmpty() }
            ?: chars?.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)?.takeIf { it.isNotEmpty() }
        val isBackward = availCaps == null ||
            CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_BACKWARD_COMPATIBLE in availCaps
        val isLogical = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
            availCaps?.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_LOGICAL_MULTI_CAMERA) == true
        val c2StreamMap = c2.getCameraCharacteristic(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
        val charsStreamMap = chars?.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
        val previewSizes = c2StreamMap?.getOutputSizes(SurfaceTexture::class.java)?.takeIf { it.isNotEmpty() }
            ?: charsStreamMap?.getOutputSizes(SurfaceTexture::class.java)?.takeIf { it.isNotEmpty() }
        val supportsPreview = previewSizes == null || previewSizes.any {
            maxOf(it.width, it.height) >= 640 && minOf(it.width, it.height) >= 480
        }
        val outputFormats = c2StreamMap?.outputFormats?.takeIf { it.isNotEmpty() }
            ?: charsStreamMap?.outputFormats?.takeIf { it.isNotEmpty() }
        val hasYuvOutput = outputFormats == null || android.graphics.ImageFormat.YUV_420_888 in outputFormats
        val hasMultiResMap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                (c2.getCameraCharacteristic(CameraCharacteristics.SCALER_MULTI_RESOLUTION_STREAM_CONFIGURATION_MAP)
                    ?: chars?.get(CameraCharacteristics.SCALER_MULTI_RESOLUTION_STREAM_CONFIGURATION_MAP)) != null
            }.getOrDefault(false)
        } else false

        val stateZoom = cameraInfo.zoomState.value
        val c2ZoomRange = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                c2.getCameraCharacteristic(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE)
                    ?: chars?.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE)
            }.getOrNull()
        } else null
        val minZoom = minOf(
            stateZoom?.minZoomRatio?.takeIf { it > 0.1f } ?: 1.0f,
            c2ZoomRange?.lower?.takeIf { it > 0.1f } ?: 1.0f
        )
        val maxZoom = maxOf(
            stateZoom?.maxZoomRatio?.takeIf { it >= minZoom } ?: 4.0f,
            c2ZoomRange?.upper?.takeIf { it >= minZoom } ?: 1.0f
        )

        val subIds = buildSet<String> {
            runCatching { cameraInfo.physicalCameraInfos }.getOrDefault(emptySet()).forEach { sub ->
                runCatching { Camera2CameraInfo.from(sub).cameraId }.getOrNull()?.let { add(it) }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                runCatching { chars?.physicalCameraIds }.getOrNull()?.let { addAll(it) }
            }
        }
        val intrinsic = runCatching { cameraInfo.intrinsicZoomRatio }.getOrNull()?.takeIf { it > 0f }

        return CameraHardwareDescriptor(
            cameraId = id,
            lensFacing = facing,
            focalLengthsMm = focalLengths,
            sensorWidthMm = activeSensorW,
            sensorHeightMm = activeSensorH,
            minZoomRatio = minZoom,
            maxZoomRatio = maxZoom,
            isBackwardCompatible = isBackward,
            isLogicalMultiCamera = isLogical,
            supportsPreviewResolution = supportsPreview,
            physicalSubCameraIds = subIds,
            isSelectableViaCameraX = isSelectableViaCameraX,
            intrinsicZoomRatio = intrinsic,
            hasMultiResolutionStreamMap = hasMultiResMap,
            hasYuvOutput = hasYuvOutput
        )
    }

    private fun buildDescriptorFromCharacteristics(
        cameraId: String,
        chars: CameraCharacteristics,
        isSelectableViaCameraX: Boolean,
        isHiddenFromCameraIdList: Boolean = false,
        isInCameraIdList: Boolean = !isHiddenFromCameraIdList
    ): CameraHardwareDescriptor {
        val facing = chars.get(CameraCharacteristics.LENS_FACING) ?: CameraCharacteristics.LENS_FACING_BACK
        val focalLengths = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
            ?.filter { it > 0f }
            ?: emptyList()
        val physicalSize = chars.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)
        val activeArray = chars.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE)
        val pixelArray = chars.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE)
        val activeSensorW = computeActiveSensorWidthMm(physicalSize?.width, activeArray?.width(), pixelArray?.width)
        val activeSensorH = computeActiveSensorHeightMm(physicalSize?.height, activeArray?.height(), pixelArray?.height)
        val availCaps = chars.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
        val isBackward = availCaps == null ||
            CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_BACKWARD_COMPATIBLE in availCaps
        val isLogical = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
            availCaps?.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_LOGICAL_MULTI_CAMERA) == true
        val streamMap = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
        val previewSizes: Array<AndroidSize>? = streamMap?.getOutputSizes(SurfaceTexture::class.java)
            ?.takeIf { it.isNotEmpty() }
        val supportsPreview = previewSizes == null || previewSizes.any {
            maxOf(it.width, it.height) >= 640 && minOf(it.width, it.height) >= 480
        }
        val outputFormats = streamMap?.outputFormats?.takeIf { it.isNotEmpty() }
        val hasYuvOutput = outputFormats == null || android.graphics.ImageFormat.YUV_420_888 in outputFormats
        val hasMultiResMap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                chars.get(CameraCharacteristics.SCALER_MULTI_RESOLUTION_STREAM_CONFIGURATION_MAP) != null
            }.getOrDefault(false)
        } else false
        val c2ZoomRange = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { chars.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE) }.getOrNull()
        } else null
        val minZoom = c2ZoomRange?.lower?.takeIf { it > 0.1f } ?: 1.0f
        val maxZoom = c2ZoomRange?.upper?.takeIf { it >= minZoom } ?: 4.0f
        val subIds = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching { chars.physicalCameraIds }.getOrNull() ?: emptySet()
        } else emptySet()

        return CameraHardwareDescriptor(
            cameraId = cameraId,
            lensFacing = facing,
            focalLengthsMm = focalLengths,
            sensorWidthMm = activeSensorW,
            sensorHeightMm = activeSensorH,
            minZoomRatio = minZoom,
            maxZoomRatio = maxZoom,
            isBackwardCompatible = isBackward,
            isLogicalMultiCamera = isLogical,
            supportsPreviewResolution = supportsPreview,
            physicalSubCameraIds = subIds,
            isSelectableViaCameraX = isSelectableViaCameraX,
            isHiddenFromCameraIdList = isHiddenFromCameraIdList,
            hasMultiResolutionStreamMap = hasMultiResMap,
            isInCameraIdList = isInCameraIdList,
            hasYuvOutput = hasYuvOutput
        )
    }

    private fun computeActiveSensorWidthMm(
        fullWidthMm: Float?,
        activeWidthPx: Int?,
        pixelWidthPx: Int?
    ): Float? {
        if (fullWidthMm == null || fullWidthMm <= 0.5f) return fullWidthMm
        if (activeWidthPx == null || pixelWidthPx == null || activeWidthPx <= 0 || pixelWidthPx <= 0) {
            return fullWidthMm
        }
        // Ratios <= 0.55f typically represent Quad-Bayer / 2x2 or 3x3 pixel binning over the full die,
        // NOT a physical sensor crop. Only scale for genuine small border/active-area margins.
        val rawRatio = activeWidthPx.toFloat() / pixelWidthPx.toFloat()
        return if (rawRatio in 0.55f..0.99f) fullWidthMm * rawRatio else fullWidthMm
    }

    private fun computeActiveSensorHeightMm(
        fullHeightMm: Float?,
        activeHeightPx: Int?,
        pixelHeightPx: Int?
    ): Float? {
        if (fullHeightMm == null || fullHeightMm <= 0.5f) return fullHeightMm
        if (activeHeightPx == null || pixelHeightPx == null || activeHeightPx <= 0 || pixelHeightPx <= 0) {
            return fullHeightMm
        }
        val rawRatio = activeHeightPx.toFloat() / pixelHeightPx.toFloat()
        return if (rawRatio in 0.55f..0.99f) fullHeightMm * rawRatio else fullHeightMm
    }
}
