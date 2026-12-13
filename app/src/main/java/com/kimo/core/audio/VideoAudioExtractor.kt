package com.kimo.core.audio

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.provider.OpenableColumns
import androidx.annotation.VisibleForTesting
import com.kimo.core.model.TrackType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 100% Free, Zero-Dependency Local Video Audio Extractor using Android MediaExtractor + MediaMuxer,
 * with automatic MediaCodec PCM -> WAV transcode fallback for Opus, Vorbis, FLAC, and raw audio tracks.
 */
object VideoAudioExtractor {

    private const val MAX_DECODED_WAV_BYTES = 240L * 1024L * 1024L
    private const val CODEC_TIMEOUT_US = 10_000L

    suspend fun extractAudioFromVideoUri(
        context: Context,
        videoUri: Uri,
        targetTrackType: TrackType = TrackType.MUSIC
    ): SoundLibraryItem? = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val rawName = resolver.query(videoUri, null, null, null, null)?.use { c ->
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && c.moveToFirst()) c.getString(idx) else null
            } ?: "Video Clip"
            val cleanTitle = rawName.substringBeforeLast('.').ifBlank { rawName }.take(40)

            val outDir = File(context.filesDir, "sound_library").apply { mkdirs() }
            val itemId = "ext_vid_${UUID.randomUUID().toString().take(8)}"
            val m4aFile = File(outDir, "$itemId.m4a")
            val wavFile = File(outDir, "$itemId.wav")

            val muxedOk = tryMuxAudioTrackToM4a(context, videoUri, m4aFile)
            val finalFile = if (muxedOk && m4aFile.exists() && m4aFile.length() > 1024L) {
                wavFile.delete()
                m4aFile
            } else {
                m4aFile.delete()
                val wavOk = tryDecodeAudioTrackToWav(context, videoUri, wavFile)
                if (wavOk && wavFile.exists() && wavFile.length() > 1024L) {
                    wavFile
                } else {
                    wavFile.delete()
                    null
                }
            } ?: return@runCatching null

            val retriever = MediaMetadataRetriever()
            val durationMs = try {
                retriever.setDataSource(finalFile.absolutePath)
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 5000L
            } catch (_: Exception) {
                5000L
            } finally {
                runCatching { retriever.release() }
            }

            val bars = List(32) { i ->
                val phase = (i / 32f) * PI.toFloat() * 2f
                (0.26f + 0.58f * abs(sin(phase * 1.8f + (itemId.hashCode() % 11)))).coerceIn(0.16f, 0.96f)
            }

            val item = SoundLibraryItem(
                id = itemId,
                name = "$cleanTitle (Audio)",
                category = SoundCategory.MUSIC,
                durationMs = durationMs.coerceAtLeast(400L),
                waveformBars = bars,
                licenseAttribution = "Extracted from Video • Local Device",
                targetTrackType = targetTrackType,
                localPath = finalFile.absolutePath,
                uriString = Uri.fromFile(finalFile).toString(),
                isUserImported = true
            )

            val prev = SoundLibraryCatalog.loadPrefs(context)
            SoundLibraryCatalog.savePrefs(
                context,
                prev.copy(
                    userImportedItems = (listOf(item) + prev.userImportedItems).distinctBy { it.id },
                    recentIds = (listOf(item.id) + prev.recentIds).distinct().take(20)
                )
            )
            item
        }.getOrNull()
    }

    private fun tryMuxAudioTrackToM4a(
        context: Context,
        videoUri: Uri,
        outputFile: File
    ): Boolean {
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        return try {
            extractor.setDataSource(context, videoUri, null)
            val selected = selectFirstAudioTrack(extractor) ?: return false
            val (audioTrackIndex, audioFormat) = selected
            val mime = audioFormat.getString(MediaFormat.KEY_MIME).orEmpty().lowercase()
            if (!isMp4MuxableAudioMime(mime)) return false

            extractor.selectTrack(audioTrackIndex)
            val maxInputSize = if (audioFormat.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                audioFormat.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE).coerceIn(64 * 1024, 1024 * 1024)
            } else {
                256 * 1024
            }

            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val dstTrack = muxer.addTrack(audioFormat)
            muxer.start()

            val buffer = ByteBuffer.allocate(maxInputSize)
            val bufferInfo = MediaCodec.BufferInfo()
            while (true) {
                bufferInfo.offset = 0
                val sampleSize = extractor.readSampleData(buffer, 0)
                if (sampleSize < 0) break
                bufferInfo.size = sampleSize
                bufferInfo.presentationTimeUs = extractor.sampleTime.coerceAtLeast(0L)
                bufferInfo.flags = extractor.sampleFlags
                muxer.writeSampleData(dstTrack, buffer, bufferInfo)
                extractor.advance()
            }
            muxer.stop()
            true
        } catch (_: Throwable) {
            false
        } finally {
            runCatching { muxer?.release() }
            runCatching { extractor.release() }
        }
    }

    /**
     * Decodes non-AAC audio streams (Opus, Vorbis, FLAC, AC-3, PCM) using MediaCodec into a
     * standard 16-bit PCM WAV file for universal playback and Media3 export compatibility.
     */
    private fun tryDecodeAudioTrackToWav(
        context: Context,
        videoUri: Uri,
        outputFile: File
    ): Boolean {
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        return try {
            extractor.setDataSource(context, videoUri, null)
            val (trackIndex, inputFormat) = selectFirstAudioTrack(extractor) ?: return false
            val mime = inputFormat.getString(MediaFormat.KEY_MIME).orEmpty()
            if (mime.isBlank()) return false

            var sampleRate = if (inputFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceIn(8000, 192_000)
            } else {
                44_100
            }
            var channelCount = if (inputFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2)
            } else {
                2
            }

            extractor.selectTrack(trackIndex)
            decoder = MediaCodec.createDecoderByType(mime)
            decoder.configure(inputFormat, null, null, 0)
            decoder.start()

            var totalPcmBytes = 0L
            var pcmEncoding = AudioFormat.ENCODING_PCM_16BIT

            FileOutputStream(outputFile).use { fos ->
                // Reserve 44-byte RIFF/WAVE header
                fos.write(ByteArray(44))

                val bufferInfo = MediaCodec.BufferInfo()
                var sawInputEos = false
                var sawOutputEos = false

                while (!sawOutputEos && totalPcmBytes < MAX_DECODED_WAV_BYTES) {
                    if (!sawInputEos) {
                        val inIdx = decoder.dequeueInputBuffer(CODEC_TIMEOUT_US)
                        if (inIdx >= 0) {
                            val inBuf = decoder.getInputBuffer(inIdx)
                            if (inBuf != null) {
                                val sampleSize = extractor.readSampleData(inBuf, 0)
                                if (sampleSize < 0) {
                                    decoder.queueInputBuffer(
                                        inIdx,
                                        0,
                                        0,
                                        0L,
                                        MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                    )
                                    sawInputEos = true
                                } else {
                                    decoder.queueInputBuffer(
                                        inIdx,
                                        0,
                                        sampleSize,
                                        extractor.sampleTime.coerceAtLeast(0L),
                                        0
                                    )
                                    extractor.advance()
                                }
                            }
                        }
                    }

                    val outIdx = decoder.dequeueOutputBuffer(bufferInfo, CODEC_TIMEOUT_US)
                    when {
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            val outFmt = decoder.outputFormat
                            if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                                sampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceIn(8000, 192_000)
                            }
                            if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                                channelCount = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2)
                            }
                            if (outFmt.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                                pcmEncoding = outFmt.getInteger(MediaFormat.KEY_PCM_ENCODING)
                            }
                        }
                        outIdx >= 0 -> {
                            val outBuf = decoder.getOutputBuffer(outIdx)
                            if (outBuf != null && bufferInfo.size > 0) {
                                outBuf.position(bufferInfo.offset)
                                outBuf.limit(bufferInfo.offset + bufferInfo.size)
                                val written = writePcmChunkAs16Bit(
                                    outBuf = outBuf,
                                    byteCount = bufferInfo.size,
                                    pcmEncoding = pcmEncoding,
                                    fos = fos
                                )
                                totalPcmBytes += written
                            }
                            decoder.releaseOutputBuffer(outIdx, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                sawOutputEos = true
                            }
                        }
                    }
                }
            }

            if (totalPcmBytes <= 0L) return false

            val header = buildWavHeader(
                pcmDataBytes = totalPcmBytes,
                sampleRate = sampleRate,
                channels = channelCount,
                bitsPerSample = 16
            )
            RandomAccessFile(outputFile, "rw").use { raf ->
                raf.seek(0L)
                raf.write(header)
            }
            true
        } catch (_: Throwable) {
            false
        } finally {
            runCatching { decoder?.stop() }
            runCatching { decoder?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun writePcmChunkAs16Bit(
        outBuf: ByteBuffer,
        byteCount: Int,
        pcmEncoding: Int,
        fos: FileOutputStream
    ): Int {
        return if (pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT) {
            val floatBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
            val sampleCount = byteCount / 4
            val outBytes = ByteArray(sampleCount * 2)
            val shortWriter = ByteBuffer.wrap(outBytes).order(ByteOrder.LITTLE_ENDIAN)
            for (i in 0 until sampleCount) {
                val f = floatBuf.get().coerceIn(-1f, 1f)
                shortWriter.putShort((f * 32767f).roundToInt().toShort())
            }
            fos.write(outBytes)
            outBytes.size
        } else {
            val chunk = ByteArray(byteCount)
            outBuf.get(chunk)
            fos.write(chunk)
            chunk.size
        }
    }

    private fun selectFirstAudioTrack(extractor: MediaExtractor): Pair<Int, MediaFormat>? {
        for (i in 0 until extractor.trackCount) {
            val format = extractor.getTrackFormat(i)
            val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
            if (mime.startsWith("audio/")) {
                return i to format
            }
        }
        return null
    }

    @VisibleForTesting
    internal fun isMp4MuxableAudioMime(mime: String): Boolean {
        val m = mime.lowercase()
        return m == MediaFormat.MIMETYPE_AUDIO_AAC ||
            m == "audio/mp4a-latm" ||
            m == MediaFormat.MIMETYPE_AUDIO_MPEG
    }

    @VisibleForTesting
    internal fun buildWavHeader(
        pcmDataBytes: Long,
        sampleRate: Int,
        channels: Int,
        bitsPerSample: Int = 16
    ): ByteArray {
        val safeChannels = channels.coerceIn(1, 2)
        val safeSampleRate = sampleRate.coerceIn(8000, 192_000)
        val byteRate = safeSampleRate.toLong() * safeChannels * (bitsPerSample / 8)
        val blockAlign = (safeChannels * (bitsPerSample / 8)).toShort()
        val riffChunkSize = (36L + pcmDataBytes).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        val subchunk2Size = pcmDataBytes.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()

        return ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(riffChunkSize)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16) // PCM subchunk size
            putShort(1) // PCM audio format = 1
            putShort(safeChannels.toShort())
            putInt(safeSampleRate)
            putInt(byteRate.toInt())
            putShort(blockAlign)
            putShort(bitsPerSample.toShort())
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(subchunk2Size)
        }.array()
    }
}
