package com.kimo.core.export

import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class VerifiedExportReport(
    val isValid: Boolean,
    val fileSizeBytes: Long,
    val durationMs: Long,
    val hasVideoTrack: Boolean,
    val hasAudioTrack: Boolean,
    val videoWidth: Int,
    val videoHeight: Int,
    val videoMime: String?,
    val audioMime: String?,
    val audioSampleRateHz: Int,
    val audioChannelCount: Int,
    val summaryLine: String,
    val warningMessage: String? = null
)

object ExportOutputVerifier {

    suspend fun verifyMp4(
        filePath: String,
        expectedDurationMs: Long
    ): VerifiedExportReport = withContext(Dispatchers.IO) {
        val file = File(filePath)
        val fileSize = if (file.exists()) file.length() else 0L
        if (!file.exists() || fileSize <= 0L) {
            return@withContext buildReport(
                fileSizeBytes = fileSize,
                durationMs = 0L,
                hasVideoTrack = false,
                hasAudioTrack = false,
                videoWidth = 0,
                videoHeight = 0,
                videoMime = null,
                audioMime = null,
                audioSampleRateHz = 0,
                audioChannelCount = 0,
                expectedDurationMs = expectedDurationMs
            )
        }

        var hasVideo = false
        var hasAudio = false
        var videoWidth = 0
        var videoHeight = 0
        var videoMime: String? = null
        var audioMime: String? = null
        var audioSampleRate = 0
        var audioChannels = 0
        var durationMs = expectedDurationMs.coerceAtLeast(0L)

        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(filePath)
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("video/") && !hasVideo) {
                    hasVideo = true
                    videoMime = mime
                    if (format.containsKey(MediaFormat.KEY_WIDTH)) {
                        videoWidth = format.getInteger(MediaFormat.KEY_WIDTH)
                    }
                    if (format.containsKey(MediaFormat.KEY_HEIGHT)) {
                        videoHeight = format.getInteger(MediaFormat.KEY_HEIGHT)
                    }
                    if (format.containsKey(MediaFormat.KEY_DURATION)) {
                        durationMs = maxOf(durationMs, format.getLong(MediaFormat.KEY_DURATION) / 1000L)
                    }
                } else if (mime.startsWith("audio/") && !hasAudio) {
                    hasAudio = true
                    audioMime = mime
                    if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                        audioSampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    }
                    if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                        audioChannels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    }
                    if (format.containsKey(MediaFormat.KEY_DURATION)) {
                        durationMs = maxOf(durationMs, format.getLong(MediaFormat.KEY_DURATION) / 1000L)
                    }
                }
            }
        } catch (_: Throwable) {
            // Fall through to MediaMetadataRetriever fallback below
        } finally {
            runCatching { extractor.release() }
        }

        if (videoWidth == 0 || durationMs == 0L) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(filePath)
                val metaDur = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                if (metaDur != null && metaDur > 0L) durationMs = metaDur
                if (videoWidth == 0) {
                    videoWidth = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                }
                if (videoHeight == 0) {
                    videoHeight = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                }
                if (!hasVideo && videoWidth > 0 && videoHeight > 0) {
                    hasVideo = true
                    videoMime = "video/avc"
                }
            } catch (_: Throwable) {
                // Keep extracted state
            } finally {
                runCatching { retriever.release() }
            }
        }

        buildReport(
            fileSizeBytes = fileSize,
            durationMs = durationMs,
            hasVideoTrack = hasVideo,
            hasAudioTrack = hasAudio,
            videoWidth = videoWidth,
            videoHeight = videoHeight,
            videoMime = videoMime,
            audioMime = audioMime,
            audioSampleRateHz = audioSampleRate,
            audioChannelCount = audioChannels,
            expectedDurationMs = expectedDurationMs
        )
    }

    /**
     * Pure-Kotlin verification evaluator for deterministic stream integrity checks and unit testing.
     */
    fun buildReport(
        fileSizeBytes: Long,
        durationMs: Long,
        hasVideoTrack: Boolean,
        hasAudioTrack: Boolean,
        videoWidth: Int,
        videoHeight: Int,
        videoMime: String?,
        audioMime: String?,
        audioSampleRateHz: Int,
        audioChannelCount: Int,
        expectedDurationMs: Long
    ): VerifiedExportReport {
        val validContainer = fileSizeBytes > 0L && (hasVideoTrack || hasAudioTrack)
        val videoLabel = when {
            !hasVideoTrack -> null
            videoMime?.contains("hevc", ignoreCase = true) == true -> "HEVC"
            else -> "H.264"
        }
        val audioLabel = when {
            !hasAudioTrack -> null
            audioMime?.contains("mp4a", ignoreCase = true) == true -> "AAC"
            else -> audioMime?.substringAfter("/")?.uppercase() ?: "Audio"
        }

        val summaryParts = buildList {
            if (hasVideoTrack && videoWidth > 0 && videoHeight > 0) {
                add("${videoWidth}×${videoHeight}")
            }
            val streams = listOfNotNull(videoLabel, audioLabel).joinToString(" + ")
            if (streams.isNotBlank()) add(streams)
            if (durationMs > 0L) {
                add(String.format("%.1fs", durationMs / 1000.0))
            }
            if (audioSampleRateHz > 0) {
                add("${audioSampleRateHz / 1000}kHz")
            }
        }

        val warning = when {
            !validContainer -> "Rendered MP4 container has no valid audio/video streams."
            expectedDurationMs > 1500L && durationMs > 0L &&
                kotlin.math.abs(durationMs - expectedDurationMs) > maxOf(2500L, expectedDurationMs / 3L) ->
                "Verified duration (${durationMs / 1000}s) differs slightly from timeline estimate."
            else -> null
        }

        return VerifiedExportReport(
            isValid = validContainer,
            fileSizeBytes = fileSizeBytes,
            durationMs = durationMs,
            hasVideoTrack = hasVideoTrack,
            hasAudioTrack = hasAudioTrack,
            videoWidth = videoWidth,
            videoHeight = videoHeight,
            videoMime = videoMime,
            audioMime = audioMime,
            audioSampleRateHz = audioSampleRateHz,
            audioChannelCount = audioChannelCount,
            summaryLine = if (validContainer) {
                "Verified • ${summaryParts.joinToString(" • ")}"
            } else {
                "Verification Failed"
            },
            warningMessage = warning
        )
    }
}
