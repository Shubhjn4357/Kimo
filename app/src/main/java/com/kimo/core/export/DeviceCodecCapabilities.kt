package com.kimo.core.export

import android.media.MediaCodecList
import androidx.media3.common.MimeTypes
import com.kimo.core.model.ExportResolution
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
    val burnInSubtitles: Boolean = true,
    val includeCleanedAudio: Boolean = true,
    val autoSaveToGallery: Boolean = true
)

data class DeviceCodecProfile(
    val supportsH264: Boolean,
    val supportsHevc: Boolean,
    val supportsAac: Boolean,
    val supports4kH264: Boolean,
    val supports4kHevc: Boolean,
    val maxSupportedFps: Int,
    val preferredVideoEncoderName: String?,
    val summaryLabel: String
)

object DeviceCodecProber {

    private const val AUDIO_AAC_MIME = MimeTypes.AUDIO_AAC
    private const val DEFAULT_AUDIO_BITRATE_BPS = 192_000

    /**
     * Probes real hardware/software encoder capabilities via Android MediaCodecList.
     * Falls back cleanly to safe universal defaults on headless JVMs or restricted runtimes.
     */
    fun probe(): DeviceCodecProfile {
        return runCatching {
            val codecList = MediaCodecList(MediaCodecList.REGULAR_CODECS)
            val encoders = codecList.codecInfos.filter { it.isEncoder }

            var supportsH264 = false
            var supportsHevc = false
            var supportsAac = false
            var supports4kH264 = false
            var supports4kHevc = false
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
                                if (caps.isSizeSupported(3840, 2160) || caps.isSizeSupported(2160, 3840)) {
                                    supports4kH264 = true
                                }
                                if (caps.areSizeAndRateSupported(1920, 1080, 60.0) ||
                                    caps.areSizeAndRateSupported(1080, 1920, 60.0)
                                ) {
                                    maxFps = maxOf(maxFps, 60)
                                }
                            }
                        }
                        type.equals(MimeTypes.VIDEO_H265, ignoreCase = true) -> {
                            supportsHevc = true
                            val caps = runCatching { info.getCapabilitiesForType(type)?.videoCapabilities }.getOrNull()
                            if (caps != null) {
                                if (caps.isSizeSupported(3840, 2160) || caps.isSizeSupported(2160, 3840)) {
                                    supports4kHevc = true
                                }
                                if (caps.areSizeAndRateSupported(1920, 1080, 60.0) ||
                                    caps.areSizeAndRateSupported(1080, 1920, 60.0)
                                ) {
                                    maxFps = maxOf(maxFps, 60)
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
            }.joinToString(" & ").ifBlank { "H.264" }
            val maxResLabel = if (supports4kH264 || supports4kHevc) "4K" else "1080p"
            val accelLabel = if (preferredEncoderName != null) "HW" else "SW"

            DeviceCodecProfile(
                supportsH264 = supportsH264 || !supportsHevc,
                supportsHevc = supportsHevc,
                supportsAac = supportsAac,
                supports4kH264 = supports4kH264,
                supports4kHevc = supports4kHevc,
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
        supports4kH264 = false,
        supports4kHevc = false,
        maxSupportedFps = 30,
        preferredVideoEncoderName = null,
        summaryLabel = "Universal H.264 • Up to 1080p 30fps"
    )

    /**
     * Validates the user's selected render profile against probed device encoders and applies
     * transparent automatic downgrades if a requested codec, 4K resolution, or 60fps mode is unsupported.
     */
    fun resolveSafeProfile(
        requested: ExportRenderProfile,
        capabilities: DeviceCodecProfile
    ): Pair<ExportRenderProfile, String?> {
        val notes = mutableListOf<String>()
        var codec = requested.codec
        var resolution = requested.resolution
        var fps = requested.fps.coerceIn(24, 60)

        if (codec == ExportVideoCodec.HEVC && !capabilities.supportsHevc) {
            codec = ExportVideoCodec.H264
            notes.add("HEVC unavailable on this device; switched to H.264")
        }

        if (resolution == ExportResolution.UHD_4K) {
            val supports4kForCodec = when (codec) {
                ExportVideoCodec.H264 -> capabilities.supports4kH264
                ExportVideoCodec.HEVC -> capabilities.supports4kHevc
            }
            if (!supports4kForCodec) {
                resolution = ExportResolution.FHD_1080P
                notes.add("4K ${codec.shortLabel} encoder unsupported; adjusted to 1080p")
            }
        }

        if (fps > capabilities.maxSupportedFps) {
            fps = capabilities.maxSupportedFps.coerceAtLeast(24)
            notes.add("Frame rate capped to ${fps}fps for hardware compatibility")
        }

        val resolved = requested.copy(
            codec = codec,
            resolution = resolution,
            fps = fps
        )
        return resolved to notes.takeIf { it.isNotEmpty() }?.joinToString(" • ")
    }

    fun safeFallbackProfile(current: ExportRenderProfile): ExportRenderProfile = current.copy(
        codec = ExportVideoCodec.H264,
        resolution = ExportResolution.FHD_1080P,
        fps = 30,
        bitrateTier = ExportBitrateTier.STANDARD,
        customVideoBitrateMbps = null
    )

    fun computeTargetBitrateBps(
        width: Int,
        height: Int,
        fps: Int,
        codec: ExportVideoCodec,
        tier: ExportBitrateTier,
        customBitrateMbps: Float? = null
    ): Int {
        if (customBitrateMbps != null && customBitrateMbps.isFinite()) {
            return (customBitrateMbps.toDouble() * 1_000_000.0)
                .roundToLong()
                .coerceIn(2_000_000L, 48_000_000L)
                .toInt()
        }
        val pixels = width.coerceAtLeast(320).toDouble() * height.coerceAtLeast(320).toDouble()
        val fhdPixels = 1920.0 * 1080.0
        val pixelScale = (pixels / fhdPixels).coerceIn(0.35, 4.0)
        val fpsScale = (fps.coerceIn(24, 60) / 30.0).coerceIn(0.8, 1.65)
        val codecEfficiency = if (codec == ExportVideoCodec.HEVC) 0.72 else 1.0
        val base1080p30Bps = 10_000_000.0
        return (base1080p30Bps * pixelScale * fpsScale * codecEfficiency * tier.multiplier)
            .roundToLong()
            .coerceIn(2_000_000L, 48_000_000L)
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
        customBitrateMbps: Float? = null
    ): Long {
        val seconds = (durationUs.coerceAtLeast(500_000L) / 1_000_000.0)
        val videoBps = computeTargetBitrateBps(width, height, fps, codec, tier, customBitrateMbps)
        val totalBytesPerSecond = (videoBps + audioBitrateBps.coerceIn(64_000, 384_000)) / 8.0
        // Include ~3% MP4 muxer overhead
        return (seconds * totalBytesPerSecond * 1.03).roundToLong().coerceAtLeast(64_000L)
    }
}
