package com.kimo.engine.mediaprobe

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import com.kimo.core.dispatchers.DispatcherProvider
import com.kimo.core.filesystem.AppPrivateStorageLayout
import com.kimo.domain.analysis.MediaProbeReport
import com.kimo.domain.common.DomainError
import com.kimo.domain.common.DomainErrorCode
import com.kimo.domain.common.OperationResult
import com.kimo.domain.media.MediaKind
import com.kimo.domain.media.StudioMediaAsset
import com.kimo.engine.MediaProbeEngine
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import kotlin.math.abs
import kotlinx.coroutines.withContext

class AndroidMediaProbeEngine(
    private val context: Context,
    private val storageLayout: AppPrivateStorageLayout,
    private val dispatchers: DispatcherProvider
) : MediaProbeEngine {

    override suspend fun probe(asset: StudioMediaAsset): OperationResult<MediaProbeReport> =
        withContext(dispatchers.io) {
            val uri = runCatching { Uri.parse(asset.uri) }.getOrNull()
                ?: return@withContext OperationResult.Failure(
                    DomainError(DomainErrorCode.IO_ERROR, "Invalid media URI", recoverable = false)
                )

            if (asset.mediaKind == MediaKind.IMAGE) {
                val width = asset.width.coerceAtLeast(1)
                val height = asset.height.coerceAtLeast(1)
                return@withContext OperationResult.Success(
                    MediaProbeReport(
                        assetId = asset.id,
                        durationMs = asset.durationMs.coerceAtLeast(3_000L),
                        width = width,
                        height = height,
                        frameRate = 30f,
                        isVariableFrameRate = false,
                        videoCodec = asset.mimeType,
                        audioCodec = null,
                        audioAvailable = false,
                        rotationDegrees = asset.rotationDegrees,
                        aspectRatio = width.toFloat() / height.toFloat(),
                        bitrateBps = 0L,
                        isIntegrityValid = true
                    )
                )
            }

            val extractor = MediaExtractor()
            val retriever = MediaMetadataRetriever()
            try {
                extractor.setDataSource(context, uri, null)
                retriever.setDataSource(context, uri)

                var videoCodec: String? = null
                var audioCodec: String? = null
                var width = asset.width
                var height = asset.height
                var frameRate = 0f
                var isVfr = false
                var audioSampleRate = 0
                var audioChannels = 0
                var durationMs = asset.durationMs
                var videoTrackIdx = -1

                for (i in 0 until extractor.trackCount) {
                    val format = extractor.getTrackFormat(i)
                    val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                    if (mime.startsWith("video/") && videoTrackIdx == -1) {
                        videoTrackIdx = i
                        videoCodec = mime
                        if (format.containsKey(MediaFormat.KEY_WIDTH)) {
                            width = format.getInteger(MediaFormat.KEY_WIDTH)
                        }
                        if (format.containsKey(MediaFormat.KEY_HEIGHT)) {
                            height = format.getInteger(MediaFormat.KEY_HEIGHT)
                        }
                        if (format.containsKey(MediaFormat.KEY_FRAME_RATE)) {
                            frameRate = format.getInteger(MediaFormat.KEY_FRAME_RATE).toFloat()
                        }
                        if (format.containsKey(MediaFormat.KEY_DURATION)) {
                            durationMs = maxOf(durationMs, format.getLong(MediaFormat.KEY_DURATION) / 1000L)
                        }
                    } else if (mime.startsWith("audio/") && audioCodec == null) {
                        audioCodec = mime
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

                // Estimate frame rate and VFR from sample timestamps when header omits KEY_FRAME_RATE
                if (videoTrackIdx >= 0) {
                    val (estimatedFps, vfrDetected) = inspectSampleFrameTiming(extractor, videoTrackIdx)
                    if (frameRate <= 0.1f && estimatedFps > 0.1f) frameRate = estimatedFps
                    isVfr = vfrDetected
                }

                val retrieverDurationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull() ?: 0L
                durationMs = maxOf(durationMs, retrieverDurationMs)
                val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                    ?.toIntOrNull() ?: asset.rotationDegrees
                val bitrate = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)
                    ?.toLongOrNull() ?: asset.bitrateBps
                if (width <= 0) {
                    width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                }
                if (height <= 0) {
                    height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                }

                val hasVideoCodecSupport = videoCodec == null || isDecoderAvailable(videoCodec)
                if (!hasVideoCodecSupport) {
                    return@withContext OperationResult.Failure(
                        DomainError(
                            code = DomainErrorCode.UNSUPPORTED_CODEC,
                            message = "No device decoder found for $videoCodec",
                            recoverable = false
                        )
                    )
                }

                if (durationMs <= 0L || (asset.mediaKind == MediaKind.VIDEO && (width <= 0 || height <= 0))) {
                    return@withContext OperationResult.Failure(
                        DomainError(
                            code = DomainErrorCode.CORRUPT_MEDIA,
                            message = "Media header missing valid duration or dimensions.",
                            recoverable = false
                        )
                    )
                }

                val orientedWidth = if (rotation == 90 || rotation == 270) height else width
                val orientedHeight = if (rotation == 90 || rotation == 270) width else height
                val aspect = if (orientedHeight > 0) orientedWidth.toFloat() / orientedHeight.toFloat() else 16f / 9f

                OperationResult.Success(
                    MediaProbeReport(
                        assetId = asset.id,
                        durationMs = durationMs,
                        width = orientedWidth,
                        height = orientedHeight,
                        frameRate = if (frameRate > 0f) frameRate else 30f,
                        isVariableFrameRate = isVfr,
                        videoCodec = videoCodec,
                        audioCodec = audioCodec,
                        audioAvailable = audioCodec != null,
                        rotationDegrees = rotation,
                        aspectRatio = aspect,
                        bitrateBps = bitrate,
                        audioSampleRateHz = audioSampleRate,
                        audioChannelCount = audioChannels,
                        isIntegrityValid = true
                    )
                )
            } catch (sec: SecurityException) {
                OperationResult.Failure(
                    DomainError(DomainErrorCode.PERMISSION_DENIED, sec.message ?: "URI access denied", recoverable = true)
                )
            } catch (e: Exception) {
                OperationResult.Failure(
                    DomainError(DomainErrorCode.CORRUPT_MEDIA, e.message ?: "Unable to probe media file", recoverable = false)
                )
            } finally {
                runCatching { extractor.release() }
                runCatching { retriever.release() }
            }
        }

    suspend fun extractThumbnailToCache(assetId: String, uri: Uri): String? = withContext(dispatchers.io) {
        val outFile = File(storageLayout.thumbnailsDir, "${assetId}_thumb.jpg")
        if (outFile.exists() && outFile.length() > 0L) return@withContext outFile.absolutePath

        val retriever = MediaMetadataRetriever()
        return@withContext try {
            retriever.setDataSource(context, uri)
            val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(500_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 320, 320)
            } else {
                retriever.getFrameAtTime(500_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            } ?: return@withContext null
            val scaled = if (raw.width > 320 || raw.height > 320) {
                val ratio = minOf(320f / raw.width, 320f / raw.height)
                Bitmap.createScaledBitmap(raw, (raw.width * ratio).toInt().coerceAtLeast(1), (raw.height * ratio).toInt().coerceAtLeast(1), true)
                    .also { if (it !== raw) raw.recycle() }
            } else raw
            FileOutputStream(outFile).use { fos ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 82, fos)
            }
            if (!scaled.isRecycled) scaled.recycle()
            outFile.absolutePath
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    suspend fun computeStreamingChecksum(uri: Uri): String = withContext(dispatchers.io) {
        runCatching {
            val digest = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(16 * 1024)
            var hashedBytes = 0L
            val maxHashedBytes = 4L * 1024L * 1024L // Bounded fast content fingerprint + size
            context.contentResolver.openInputStream(uri)?.use { input ->
                while (hashedBytes < maxHashedBytes) {
                    val read = input.read(buffer)
                    if (read == -1) break
                    digest.update(buffer, 0, read)
                    hashedBytes += read
                }
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        }.getOrDefault("")
    }

    private fun inspectSampleFrameTiming(extractor: MediaExtractor, videoTrackIdx: Int): Pair<Float, Boolean> {
        return runCatching {
            extractor.selectTrack(videoTrackIdx)
            val deltas = mutableListOf<Long>()
            var prevPts = -1L
            var count = 0
            while (count < 24) {
                val pts = extractor.sampleTime
                if (pts < 0L) break
                if (prevPts >= 0L && pts > prevPts) {
                    deltas.add(pts - prevPts)
                }
                prevPts = pts
                count++
                if (!extractor.advance()) break
            }
            extractor.unselectTrack(videoTrackIdx)
            if (deltas.isEmpty()) return@runCatching 0f to false
            val avgDeltaUs = deltas.average()
            val fps = if (avgDeltaUs > 1000.0) (1_000_000.0 / avgDeltaUs).toFloat() else 0f
            val vfr = deltas.any { abs(it - avgDeltaUs) > avgDeltaUs * 0.25 }
            fps to vfr
        }.getOrDefault(0f to false)
    }

    private fun isDecoderAvailable(mimeType: String): Boolean {
        val list = MediaCodecList(MediaCodecList.REGULAR_CODECS)
        return list.codecInfos.any { info ->
            !info.isEncoder && info.supportedTypes.any { it.equals(mimeType, ignoreCase = true) }
        }
    }
}
