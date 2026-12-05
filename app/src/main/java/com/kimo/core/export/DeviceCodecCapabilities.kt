package com.kimo.core.export

import android.media.MediaCodecInfo
import android.media.MediaCodecList
import androidx.media3.common.MimeTypes
import com.kimo.core.model.AspectRatioPreset
import com.kimo.core.model.EditorProject
import com.kimo.core.model.ExportResolution
import com.kimo.core.model.ProjectExportSettings
import kotlin.math.roundToLong

enum class ExportVideoCodec(
    val label: String,
    val shortLabel: String,
    val mimeType: String
) {
    H264("H.264 (Universal)", "H.264", MimeTypes.VIDEO_H264),
    HEVC("H.265 / HEVC (Compact)", "HEVC", MimeTypes.VIDEO_H265)
}

enum class ExportBitrateTier(
    val label: String,
    val multiplier: Float
) {
    STANDARD("Standard", 0.72f),
    HIGH("High", 1.0f),
    MASTER("Studio Master", 1.45f)
}

data class ExportRenderProfile(
    val codec: ExportVideoCodec = ExportVideoCodec.H264,
    val resolution: ExportResolution = ExportResolution.FHD_1080P,
    val fps: Int = 30,
    val bitrateTier: ExportBitrateTier = ExportBitrateTier.HIGH,
    val customVideoBitrateMbps: Float? = null,
    val audioBitrateKbps: Int = 192,
    val hdrEnabled: Boolean = false,
    val aspectRatioOverride: AspectRatioPreset? = null,
    val burnInSubtitles: Boolean = true,
    val includeCleanedAudio: Boolean = true,
    val autoSaveToGallery: Boolean = true
) {
    fun toProjectExportSettings(): ProjectExportSettings = ProjectExportSettings(
        codecName = codec.name,
        resolution = resolution,
        fps = fps,
        bitrateTierName = bitrateTier.name,
        customVideoBitrateMbps = customVideoBitrateMbps,
        audioBitrateKbps = audioBitrateKbps,
        hdrEnabled = hdrEnabled,
        burnInSubtitles = burnInSubtitles,
        includeCleanedAudio = includeCleanedAudio,
        autoSaveToGallery = autoSaveToGallery
    )

    companion object {
        fun fromProject(project: EditorProject): ExportRenderProfile {
            val saved = project.exportSettings
            val codec = ExportVideoCodec.entries.firstOrNull { it.name == saved.codecName }
                ?: ExportVideoCodec.H264
            val tier = ExportBitrateTier.entries.firstOrNull { it.name == saved.bitrateTierName }
                ?: ExportBitrateTier.HIGH
            val resolvedRes = if (saved == ProjectExportSettings()) project.targetResolution else saved.resolution
            val resolvedFps = if (saved == ProjectExportSettings()) {
                project.frameRateNumerator.coerceIn(24, 120)
            } else {
                saved.fps.coerceIn(24, 120)
            }
            return ExportRenderProfile(
                codec = codec,
                resolution = resolvedRes,
                fps = resolvedFps,
                bitrateTier = tier,
                customVideoBitrateMbps = saved.customVideoBitrateMbps,
                audioBitrateKbps = saved.audioBitrateKbps.coerceIn(128, 320),
                hdrEnabled = saved.hdrEnabled,
                aspectRatioOverride = null,
                burnInSubtitles = project.subtitleStyle.burnInOnExport,
                includeCleanedAudio = saved.includeCleanedAudio,
                autoSaveToGallery = saved.autoSaveToGallery
            )
        }
    }
}

data class DeviceCodecProfile(
    val supportsH264: Boolean,
    val supportsHevc: Boolean,
    val supportsAac: Boolean,
    val supports2kH264: Boolean = false,
    val supports2kHevc: Boolean = false,
    val supports4kH264: Boolean,
    val supports4kHevc: Boolean,
    val supports8kH264: Boolean = false,
    val supports8kHevc: Boolean = false,
    val supports120fps: Boolean = false,
    val supportsHdr10Hevc: Boolean = false,
    val maxSupportedFps: Int,
    val preferredVideoEncoderName: String?,
    val summaryLabel: String
) {
    fun supportsResolution(resolution: ExportResolution, codec: ExportVideoCodec): Boolean = when (resolution) {
        ExportResolution.HD_720P, ExportResolution.FHD_1080P -> true
        ExportResolution.QHD_2K -> when (codec) {
            ExportVideoCodec.H264 -> supports2kH264 || supports4kH264
            ExportVideoCodec.HEVC -> supportsHevc && (supports2kHevc || supports4kHevc)
        }
        ExportResolution.UHD_4K -> when (codec) {
            ExportVideoCodec.H264 -> supports4kH264
            ExportVideoCodec.HEVC -> supportsHevc && supports4kHevc
        }
        ExportResolution.UHD_8K -> when (codec) {
            ExportVideoCodec.H264 -> supports8kH264
            ExportVideoCodec.HEVC -> supportsHevc && supports8kHevc
        }
    }

    fun supportsResolutionAnyCodec(resolution: ExportResolution): Boolean =
        supportsResolution(resolution, ExportVideoCodec.H264) ||
            (supportsHevc && supportsResolution(resolution, ExportVideoCodec.HEVC))

    fun supportedFpsChoices(): List<Int> = buildList {
        add(24)
        add(25)
        add(30)
        if (maxSupportedFps >= 50) add(50)
        if (maxSupportedFps >= 60) add(60)
        if (supports120fps || maxSupportedFps >= 120) add(120)
    }
}

object DeviceCodecProber {

    private const val AUDIO_AAC_MIME = MimeTypes.AUDIO_AAC
    private const val DEFAULT_AUDIO_BITRATE_BPS = 192_000
    val ALL_STANDARD_FPS_CHOICES: List<Int> = listOf(24, 25, 30, 50, 60, 120)

    /**
     * Probes real hardware/software encoder capabilities via Android MediaCodecList,
     * including 2K, 4K, 8K, 60/120fps, HEVC, and 10-bit HDR10 profiles.
     * Falls back cleanly to safe universal defaults on headless JVMs or restricted runtimes.
     */
    fun probe(): DeviceCodecProfile {
        return runCatching {
            val codecList = MediaCodecList(MediaCodecList.REGULAR_CODECS)
            val encoders = codecList.codecInfos.filter { it.isEncoder }

            var supportsH264 = false
            var supportsHevc = false
            var supportsAac = false
            var supports2kH264 = false
            var supports2kHevc = false
            var supports4kH264 = false
            var supports4kHevc = false
            var supports8kH264 = false
            var supports8kHevc = false
            var supports120fps = false
            var supportsHdr10Hevc = false
            var maxFps = 30
            var preferredEncoderName: String? = null

            for (info in encoders) {
                val isSoftwareOnly = info.name.startsWith("OMX.google.", ignoreCase = true) ||
                    info.name.startsWith("c2.android.", ignoreCase = true)
                for (type in info.supportedTypes) {
                    when {
                        type.equals(MimeTypes.VIDEO_H264, ignoreCase = true) -> {
                            supportsH264 = true
                            if (!isSoftwareOnly && preferredEncoderName == null) {
                                preferredEncoderName = info.name
                            }
                            val caps = runCatching { info.getCapabilitiesForType(type)?.videoCapabilities }.getOrNull()
                            if (caps != null) {
                                if (caps.isSizeSupported(2560, 1440) || caps.isSizeSupported(1440, 2560)) {
                                    supports2kH264 = true
                                }
                                if (caps.isSizeSupported(3840, 2160) || caps.isSizeSupported(2160, 3840)) {
                                    supports4kH264 = true
                                    supports2kH264 = true
                                }
                                if (caps.isSizeSupported(7680, 4320) || caps.isSizeSupported(4320, 7680)) {
                                    supports8kH264 = true
                                }
                                if (caps.areSizeAndRateSupported(1920, 1080, 60.0) ||
                                    caps.areSizeAndRateSupported(1080, 1920, 60.0)
                                ) {
                                    maxFps = maxOf(maxFps, 60)
                                }
                                if (caps.areSizeAndRateSupported(1920, 1080, 120.0) ||
                                    caps.areSizeAndRateSupported(1080, 1920, 120.0) ||
                                    caps.areSizeAndRateSupported(1280, 720, 120.0)
                                ) {
                                    supports120fps = true
                                    maxFps = maxOf(maxFps, 120)
                                }
                            }
                        }
                        type.equals(MimeTypes.VIDEO_H265, ignoreCase = true) -> {
                            supportsHevc = true
                            val codecCaps = runCatching { info.getCapabilitiesForType(type) }.getOrNull()
                            val caps = codecCaps?.videoCapabilities
                            if (caps != null) {
                                if (caps.isSizeSupported(2560, 1440) || caps.isSizeSupported(1440, 2560)) {
                                    supports2kHevc = true
                                }
                                if (caps.isSizeSupported(3840, 2160) || caps.isSizeSupported(2160, 3840)) {
                                    supports4kHevc = true
                                    supports2kHevc = true
                                }
                                if (caps.isSizeSupported(7680, 4320) || caps.isSizeSupported(4320, 7680)) {
                                    supports8kHevc = true
                                }
                                if (caps.areSizeAndRateSupported(1920, 1080, 60.0) ||
                                    caps.areSizeAndRateSupported(1080, 1920, 60.0)
                                ) {
                                    maxFps = maxOf(maxFps, 60)
                                }
                                if (caps.areSizeAndRateSupported(1920, 1080, 120.0) ||
                                    caps.areSizeAndRateSupported(1080, 1920, 120.0) ||
                                    caps.areSizeAndRateSupported(1280, 720, 120.0)
                                ) {
                                    supports120fps = true
                                    maxFps = maxOf(maxFps, 120)
                                }
                            }
                            if (!isSoftwareOnly && codecCaps != null) {
                                val has10BitHdr = codecCaps.profileLevels.any { pl ->
                                    pl.profile == MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10 ||
                                        pl.profile == MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10HDR10 ||
                                        pl.profile == MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10HDR10Plus
                                }
                                if (has10BitHdr) {
                                    supportsHdr10Hevc = true
                                }
                            }
                        }
                        type.equals(AUDIO_AAC_MIME, ignoreCase = true) -> {
                            supportsAac = true
                        }
                    }
                }
            }

            val codecsLabel = buildList {
                if (supportsH264) add("H.264")
                if (supportsHevc) add("HEVC")
                if (supportsHdr10Hevc) add("HDR10")
            }.joinToString(" • ").ifBlank { "H.264" }
            val maxResLabel = when {
                supports8kH264 || supports8kHevc -> "8K"
                supports4kH264 || supports4kHevc -> "4K"
                supports2kH264 || supports2kHevc -> "2K"
                else -> "1080p"
            }
            val accelLabel = if (preferredEncoderName != null) "HW" else "SW"

            DeviceCodecProfile(
                supportsH264 = supportsH264 || !supportsHevc,
                supportsHevc = supportsHevc,
                supportsAac = supportsAac,
                supports2kH264 = supports2kH264,
                supports2kHevc = supports2kHevc,
                supports4kH264 = supports4kH264,
                supports4kHevc = supports4kHevc,
                supports8kH264 = supports8kH264,
                supports8kHevc = supports8kHevc,
                supports120fps = supports120fps,
                supportsHdr10Hevc = supportsHdr10Hevc,
                maxSupportedFps = maxFps,
                preferredVideoEncoderName = preferredEncoderName,
                summaryLabel = "$accelLabel $codecsLabel • Up to $maxResLabel ${maxFps}fps"
            )
        }.getOrElse {
            defaultFallbackProfile()
        }
    }

    fun defaultFallbackProfile(): DeviceCodecProfile = DeviceCodecProfile(
        supportsH264 = true,
        supportsHevc = false,
        supportsAac = true,
        supports2kH264 = false,
        supports2kHevc = false,
        supports4kH264 = false,
        supports4kHevc = false,
        supports8kH264 = false,
        supports8kHevc = false,
        supports120fps = false,
        supportsHdr10Hevc = false,
        maxSupportedFps = 30,
        preferredVideoEncoderName = null,
        summaryLabel = "Universal H.264 • Up to 1080p 30fps"
    )

    /**
     * Validates the user's selected render profile against probed device encoders and applies
     * transparent automatic downgrades along a clean fallback ladder (8K -> 4K -> 2K -> 1080p,
     * 120 -> 60 -> 30fps, HEVC -> H.264, HDR10 -> SDR) with explicit notices.
     */
    fun resolveSafeProfile(
        requested: ExportRenderProfile,
        capabilities: DeviceCodecProfile
    ): Pair<ExportRenderProfile, String?> {
        val notes = mutableListOf<String>()
        var codec = requested.codec
        var resolution = requested.resolution
        var fps = requested.fps.coerceIn(24, 120)
        var hdrEnabled = requested.hdrEnabled

        if (codec == ExportVideoCodec.HEVC && !capabilities.supportsHevc) {
            codec = ExportVideoCodec.H264
            notes.add("HEVC unavailable on this device; switched to H.264")
        }

        if (hdrEnabled) {
            if (!capabilities.supportsHdr10Hevc) {
                hdrEnabled = false
                notes.add("10-bit HDR10 encoder unsupported; exporting in SDR")
            } else if (codec != ExportVideoCodec.HEVC) {
                if (capabilities.supportsHevc) {
                    codec = ExportVideoCodec.HEVC
                    notes.add("Switched to HEVC for 10-bit HDR export")
                } else {
                    hdrEnabled = false
                    notes.add("HDR requires HEVC; exporting in SDR")
                }
            }
        }

        // Graceful resolution fallback ladder: 8K -> 4K -> 2K -> 1080p
        if (!capabilities.supportsResolution(resolution, codec)) {
            val originalLabel = resolution.label
            val fallbackLadder = listOf(
                ExportResolution.UHD_4K,
                ExportResolution.QHD_2K,
                ExportResolution.FHD_1080P
            ).filter { it.shortEdgePx < resolution.shortEdgePx }
            resolution = fallbackLadder.firstOrNull { capabilities.supportsResolution(it, codec) }
                ?: ExportResolution.FHD_1080P
            notes.add("$originalLabel ${codec.shortLabel} unsupported on this device; adjusted to ${resolution.label}")
        }

        val maxAllowedFps = if (capabilities.supports120fps) {
            maxOf(capabilities.maxSupportedFps, 120)
        } else {
            capabilities.maxSupportedFps.coerceAtLeast(24)
        }
        if (fps > maxAllowedFps) {
            fps = maxAllowedFps
            notes.add("Frame rate capped to ${fps}fps for hardware compatibility")
        }

        val resolved = requested.copy(
            codec = codec,
            resolution = resolution,
            fps = fps,
            hdrEnabled = hdrEnabled
        )
        return resolved to notes.takeIf { it.isNotEmpty() }?.joinToString(" • ")
    }

    fun safeFallbackProfile(current: ExportRenderProfile): ExportRenderProfile = current.copy(
        codec = ExportVideoCodec.H264,
        resolution = ExportResolution.FHD_1080P,
        fps = 30,
        hdrEnabled = false,
        bitrateTier = ExportBitrateTier.STANDARD,
        customVideoBitrateMbps = null
    )

    fun computeTargetBitrateBps(
        width: Int,
        height: Int,
        fps: Int,
        codec: ExportVideoCodec,
        tier: ExportBitrateTier,
        customBitrateMbps: Float? = null,
        hdrEnabled: Boolean = false
    ): Int {
        if (customBitrateMbps != null && customBitrateMbps.isFinite()) {
            return (customBitrateMbps.toDouble() * 1_000_000.0)
                .roundToLong()
                .coerceIn(2_000_000L, 120_000_000L)
                .toInt()
        }
        val pixels = width.coerceAtLeast(320).toDouble() * height.coerceAtLeast(320).toDouble()
        val fhdPixels = 1920.0 * 1080.0
        val pixelScale = (pixels / fhdPixels).coerceIn(0.35, 12.0)
        val fpsScale = (fps.coerceIn(24, 120) / 30.0).coerceIn(0.8, 2.2)
        val codecEfficiency = if (codec == ExportVideoCodec.HEVC) 0.72 else 1.0
        val hdrFactor = if (hdrEnabled) 1.15 else 1.0
        val base1080p30Bps = 10_000_000.0
        return (base1080p30Bps * pixelScale * fpsScale * codecEfficiency * hdrFactor * tier.multiplier)
            .roundToLong()
            .coerceIn(2_000_000L, 120_000_000L)
            .toInt()
    }

    fun estimateOutputSizeBytes(
        durationUs: Long,
        width: Int,
        height: Int,
        fps: Int,
        codec: ExportVideoCodec,
        tier: ExportBitrateTier,
        audioBitrateBps: Int = DEFAULT_AUDIO_BITRATE_BPS,
        customBitrateMbps: Float? = null,
        hdrEnabled: Boolean = false
    ): Long {
        val seconds = (durationUs.coerceAtLeast(500_000L) / 1_000_000.0)
        val videoBps = computeTargetBitrateBps(width, height, fps, codec, tier, customBitrateMbps, hdrEnabled)
        val totalBytesPerSecond = (videoBps + audioBitrateBps.coerceIn(64_000, 384_000)) / 8.0
        // Include ~3% MP4 muxer overhead
        return (seconds * totalBytesPerSecond * 1.03).roundToLong().coerceAtLeast(64_000L)
    }
}
