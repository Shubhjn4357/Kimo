package com.kimo.core.export

import com.kimo.core.model.AspectRatioPreset
import com.kimo.core.model.EditorProject
import com.kimo.core.model.ExportResolution
import com.kimo.core.model.TrackType
import kotlin.math.abs

/**
 * One-tap social & delivery export presets plus pre-export safe-zone checks so creators
 * don't accidentally hide captions or depth titles behind Reels/Shorts/TikTok UI overlays.
 */
data class SocialExportPreset(
    val id: String,
    val label: String,
    val badge: String,
    val resolution: ExportResolution,
    val fps: Int,
    val codec: ExportVideoCodec,
    val bitrateTier: ExportBitrateTier,
    val maxFileSizeMb: Float? = null,
    val recommendedAspect: AspectRatioPreset? = null
)

object SocialExportPresets {

    val REELS_1080P60 = SocialExportPreset(
        id = "reels_1080p60",
        label = "Reels 1080p60",
        badge = "60fps",
        resolution = ExportResolution.FHD_1080P,
        fps = 60,
        codec = ExportVideoCodec.H264,
        bitrateTier = ExportBitrateTier.HIGH,
        recommendedAspect = AspectRatioPreset.PORTRAIT_9_16
    )

    val SHORTS_1080P = SocialExportPreset(
        id = "shorts_1080p",
        label = "YouTube Shorts",
        badge = "1080p",
        resolution = ExportResolution.FHD_1080P,
        fps = 30,
        codec = ExportVideoCodec.H264,
        bitrateTier = ExportBitrateTier.HIGH,
        recommendedAspect = AspectRatioPreset.PORTRAIT_9_16
    )

    val YOUTUBE_4K = SocialExportPreset(
        id = "youtube_4k",
        label = "YouTube 4K",
        badge = "4K",
        resolution = ExportResolution.UHD_4K,
        fps = 30,
        codec = ExportVideoCodec.HEVC,
        bitrateTier = ExportBitrateTier.MASTER,
        recommendedAspect = AspectRatioPreset.LANDSCAPE_16_9
    )

    val SMALL_SHARE_16MB = SocialExportPreset(
        id = "small_share_16mb",
        label = "Share <16MB",
        badge = "<16MB",
        resolution = ExportResolution.HD_720P,
        fps = 30,
        codec = ExportVideoCodec.HEVC,
        bitrateTier = ExportBitrateTier.STANDARD,
        maxFileSizeMb = 15.2f
    )

    val ALL: List<SocialExportPreset> = listOf(
        REELS_1080P60,
        SHORTS_1080P,
        YOUTUBE_4K,
        SMALL_SHARE_16MB
    )

    /**
     * Computes target video bitrate (Mbps) so the exported MP4 fits inside [maxSizeMb].
     */
    fun estimateBitrateMbpsForMaxSize(
        durationUs: Long,
        maxSizeMb: Float,
        audioBitrateKbps: Int = 128
    ): Float {
        val durationSec = (durationUs / 1_000_000.0).coerceAtLeast(1.0)
        val totalBits = maxSizeMb.coerceAtLeast(1f) * 8.0 * 1024.0 * 1024.0
        val audioBits = audioBitrateKbps.coerceIn(64, 320) * 1000.0 * durationSec
        val availableVideoBitsPerSec = ((totalBits - audioBits) / durationSec).coerceAtLeast(400_000.0)
        return (availableVideoBitsPerSec / 1_000_000.0).toFloat().coerceIn(0.4f, 25f)
    }

    /**
     * Estimates final MP4 file size (MB) for the given duration and video/audio bitrates.
     */
    fun estimateSizeMb(
        durationUs: Long,
        videoBitrateMbps: Float,
        audioBitrateKbps: Int = 128
    ): Float {
        val durationSec = (durationUs / 1_000_000.0).coerceAtLeast(0.0)
        val totalBytes = ((videoBitrateMbps.coerceAtLeast(0.1f) * 1_000_000.0) +
            (audioBitrateKbps.coerceIn(64, 320) * 1000.0)) * durationSec / 8.0
        return (totalBytes / (1024.0 * 1024.0)).toFloat()
    }

    fun applyPreset(
        current: ExportRenderProfile,
        preset: SocialExportPreset,
        durationUs: Long
    ): ExportRenderProfile {
        val targetBitrateMbps = preset.maxFileSizeMb?.let { capMb ->
            estimateBitrateMbpsForMaxSize(
                durationUs = durationUs,
                maxSizeMb = capMb,
                audioBitrateKbps = if (capMb <= 20f) 128 else current.audioBitrateKbps
            )
        }
        val audioKbps = if (preset.maxFileSizeMb != null) 128 else current.audioBitrateKbps
        return current.copy(
            codec = preset.codec,
            resolution = preset.resolution,
            fps = preset.fps,
            bitrateTier = preset.bitrateTier,
            customVideoBitrateMbps = targetBitrateMbps,
            audioBitrateKbps = audioKbps,
            hdrEnabled = false
        )
    }

    /**
     * Detects text, depth titles, and burned-in captions positioned inside risky platform UI zones.
     */
    fun checkSafeZoneViolations(project: EditorProject): List<String> {
        val warnings = mutableListOf<String>()

        project.effectiveDepthTypographyItems()
            .filter { it.enabled && it.headline.isNotBlank() }
            .forEach { depth ->
                when {
                    depth.verticalBias < 0.14f ->
                        warnings.add("Depth title \"${depth.headline.take(18)}\" is close to the top UI bar (move lower for Reels/Shorts).")
                    depth.verticalBias > 0.78f ->
                        warnings.add("Depth title \"${depth.headline.take(18)}\" sits near bottom buttons (move higher to keep it readable).")
                }
            }

        if (project.subtitles.isNotEmpty() && project.subtitleStyle.burnInOnExport) {
            val posY = project.subtitleStyle.verticalPosition
            when {
                posY < 0.12f ->
                    warnings.add("Captions sit close to the top edge.")
                posY > 0.88f ->
                    warnings.add("Captions sit near the bottom overlay zone — raise slightly for social feeds.")
            }
        }

        val edgeTextCount = project.tracks
            .filter { it.type == TrackType.TEXT && it.visible }
            .flatMap { it.clips }
            .count { clip ->
                abs(clip.transform.translateY) > 0.40f || abs(clip.transform.translateX) > 0.42f
            }
        if (edgeTextCount > 0) {
            val suffix = if (edgeTextCount == 1) "layer sits" else "layers sit"
            warnings.add("$edgeTextCount text $suffix outside the center safe zone.")
        }

        return warnings
    }
}
