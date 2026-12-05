package com.kimo.core.audio

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.util.Log
import android.util.LruCache
import com.kimo.core.asr.AudioPcmExtractor
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

sealed interface AudioExtractionOutcome {
    data class Extracted(
        val audioAsset: MediaAsset,
        val waveformCacheKey: String,
        val peaks: List<Float>
    ) : AudioExtractionOutcome

    data object NoAudioStream : AudioExtractionOutcome
    data class Failed(val message: String) : AudioExtractionOutcome
}

object AudioExtractionManager {
    private const val TAG = "KimoAudioExtractor"
    private const val WAVEFORM_BUCKET_COUNT = 120

    private fun extractedAudioDir(context: Context): File =
        File(context.filesDir, "extracted_audio").apply { mkdirs() }

    private fun waveformCacheDir(context: Context): File =
        File(context.filesDir, "waveforms").apply { mkdirs() }

    private val waveformMemoryCache = LruCache<String, List<Float>>(64)

    fun loadCachedWaveform(context: Context, cacheKey: String): List<Float> {
        if (cacheKey.isBlank()) return emptyList()
        waveformMemoryCache.get(cacheKey)?.let { if (it.isNotEmpty()) return it }
        val file = File(waveformCacheDir(context), "$cacheKey.peaks")
        if (!file.exists() || file.length() <= 0L) return emptyList()
        val loaded = runCatching {
            file.readText()
                .split(',')
                .mapNotNull { it.trim().toFloatOrNull()?.coerceIn(0.05f, 1.0f) }
        }.getOrDefault(emptyList())
        if (loaded.isNotEmpty()) {
            waveformMemoryCache.put(cacheKey, loaded)
        }
        return loaded
    }

    fun computeWaveformPeaksFromPcm(
        samples: ShortArray,
        bucketCount: Int = WAVEFORM_BUCKET_COUNT
    ): List<Float> {
        if (samples.isEmpty() || bucketCount <= 0) return emptyList()
        val actualBuckets = bucketCount.coerceAtMost(samples.size.coerceAtLeast(1))
        val step = (samples.size.toFloat() / actualBuckets.toFloat()).coerceAtLeast(1f)
        val peaks = ArrayList<Float>(actualBuckets)
        var maxRms = 0.001f
        val rawRms = FloatArray(actualBuckets)

        for (b in 0 until actualBuckets) {
            val start = (b * step).toInt().coerceIn(0, samples.lastIndex)
            val end = ((b + 1) * step).toInt().coerceIn(start + 1, samples.size)
            var sumSq = 0.0
            for (i in start until end) {
                val n = samples[i] / 32768.0
                sumSq += n * n
            }
            val rms = sqrt(sumSq / (end - start).coerceAtLeast(1)).toFloat()
            rawRms[b] = rms
            if (rms > maxRms) maxRms = rms
        }

        for (b in 0 until actualBuckets) {
            peaks.add((rawRms[b] / maxRms).coerceIn(0.06f, 1.0f))
        }
        return peaks
    }

    /**
     * Detects musical/speech onset beat offsets (in microseconds relative to clip start)
     * directly from normalized RMS waveform peaks using adaptive local energy flux.
     */
    fun detectBeatMarkersUs(
        peaks: List<Float>,
        durationUs: Long,
        sensitivity: Float = 0.55f
    ): List<Long> {
        if (peaks.size < 3 || durationUs <= 200_000L) return emptyList()
        val clampedSens = sensitivity.coerceIn(0.15f, 0.95f)
        val meanEnergy = peaks.average().toFloat()
        // Higher sensitivity lowers threshold factor toward local average
        val thresholdScale = 1.48f - clampedSens * 0.48f
        val minSpacingUs = 220_000L
        val markers = mutableListOf<Long>()
        var lastAcceptedUs = -minSpacingUs

        for (i in 1 until peaks.lastIndex) {
            val prev = peaks[i - 1]
            val cur = peaks[i]
            val next = peaks[i + 1]
            val localWindowStart = (i - 3).coerceAtLeast(0)
            val localWindowEnd = (i + 3).coerceAtMost(peaks.lastIndex)
            var localSum = 0f
            for (j in localWindowStart..localWindowEnd) localSum += peaks[j]
            val localAvg = localSum / (localWindowEnd - localWindowStart + 1).coerceAtLeast(1)
            val threshold = maxOf(localAvg * thresholdScale, meanEnergy * 0.92f)
            val isLocalPeak = cur >= prev && cur > next
            val flux = cur - prev
            if (isLocalPeak && cur >= threshold && flux >= 0.04f) {
                val timeUs = ((i.toDouble() / peaks.size.toDouble()) * durationUs.toDouble()).toLong()
                if (timeUs - lastAcceptedUs >= minSpacingUs && timeUs < durationUs) {
                    markers.add(timeUs)
                    lastAcceptedUs = timeUs
                }
            }
        }
        return markers
    }

    private fun saveCachedWaveform(context: Context, cacheKey: String, peaks: List<Float>) {
        if (cacheKey.isBlank() || peaks.isEmpty()) return
        waveformMemoryCache.put(cacheKey, peaks)
        val outFile = File(waveformCacheDir(context), "$cacheKey.peaks")
        val tmpFile = File(waveformCacheDir(context), "$cacheKey.peaks.tmp")
        runCatching {
            tmpFile.writeText(peaks.joinToString(",") { String.format("%.3f", it) })
            if (!tmpFile.renameTo(outFile)) {
                tmpFile.copyTo(outFile, overwrite = true)
                tmpFile.delete()
            }
        }.onFailure { tmpFile.delete() }
    }

    private fun hasAudioStream(context: Context, asset: MediaAsset): Boolean {
        if (asset.mediaType == MediaType.IMAGE) return false
        if (asset.mediaType == MediaType.AUDIO) return true
        val extractor = MediaExtractor()
        return try {
            val localFile = asset.localPath?.let(::File)?.takeIf { it.exists() && it.length() > 0L }
            if (localFile != null) {
                extractor.setDataSource(localFile.absolutePath)
            } else {
                val parsed = asset.uri.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
                    ?: return false
                extractor.setDataSource(context, parsed, null)
            }
            var found = false
            for (i in 0 until extractor.trackCount) {
                val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    found = true
                    break
                }
            }
            found
        } catch (_: Throwable) {
            false
        } finally {
            runCatching { extractor.release() }
        }
    }

    /**
     * Ensures waveform peaks exist for standalone audio / voiceover assets, reusing cached `.peaks` files.
     */
    suspend fun ensureWaveformForAsset(
        context: Context,
        asset: MediaAsset
    ): Pair<String, List<Float>>? = withContext(Dispatchers.IO) {
        val cacheKey = "wf_${asset.id}"
        val cached = loadCachedWaveform(context, cacheKey)
        if (cached.isNotEmpty()) return@withContext cacheKey to cached

        val decoded = AudioPcmExtractor.extractMono16kPcm(context, asset) ?: return@withContext null
        val peaks = computeWaveformPeaksFromPcm(decoded.samples)
        if (peaks.isNotEmpty()) {
            saveCachedWaveform(context, cacheKey, peaks)
            cacheKey to peaks
        } else {
            null
        }
    }

    /**
     * Automatically extracts and caches audio locally from a video asset and builds waveform peak data.
     * Reuses cached extracted audio + peaks across editing sessions.
     */
    suspend fun extractLinkedAudioForVideo(
        context: Context,
        videoAsset: MediaAsset
    ): AudioExtractionOutcome = withContext(Dispatchers.IO) {
        if (videoAsset.mediaType != MediaType.VIDEO) {
            return@withContext AudioExtractionOutcome.NoAudioStream
        }

        val cacheKey = "wf_${videoAsset.id}"
        val extractedAssetId = "aud_${videoAsset.id}"
        val cachedM4a = File(extractedAudioDir(context), "$extractedAssetId.m4a")
        val cachedWav = File(extractedAudioDir(context), "$extractedAssetId.wav")
        val cachedPeaks = loadCachedWaveform(context, cacheKey)

        val existingAudioFile = when {
            cachedM4a.exists() && cachedM4a.length() > 128L -> cachedM4a
            cachedWav.exists() && cachedWav.length() > 64L -> cachedWav
            else -> null
        }

        if (existingAudioFile != null) {
            val peaks = if (cachedPeaks.isNotEmpty()) {
                cachedPeaks
            } else {
                val tempAsset = MediaAsset(
                    id = extractedAssetId,
                    uri = Uri.fromFile(existingAudioFile).toString(),
                    localPath = existingAudioFile.absolutePath,
                    displayName = "${videoAsset.displayName} Audio",
                    mediaType = MediaType.AUDIO,
                    durationUs = videoAsset.durationUs
                )
                AudioPcmExtractor.extractMono16kPcm(context, tempAsset)
                    ?.let { computeWaveformPeaksFromPcm(it.samples) }
                    ?.also { saveCachedWaveform(context, cacheKey, it) }
                    .orEmpty()
            }
            return@withContext AudioExtractionOutcome.Extracted(
                audioAsset = MediaAsset(
                    id = extractedAssetId,
                    uri = Uri.fromFile(existingAudioFile).toString(),
                    localPath = existingAudioFile.absolutePath,
                    displayName = "${videoAsset.displayName.substringBeforeLast('.')} Audio",
                    mediaType = MediaType.AUDIO,
                    durationUs = videoAsset.durationUs
                ),
                waveformCacheKey = cacheKey,
                peaks = peaks
            )
        }

        if (!hasAudioStream(context, videoAsset)) {
            return@withContext AudioExtractionOutcome.NoAudioStream
        }

        // Fast lossless stream mux to .m4a when AAC/MP4-compatible, otherwise decode & cache 16k WAV
        val muxedFile = runCatching {
            demuxAudioToM4a(context, videoAsset, cachedM4a)
        }.getOrNull()

        val outputFile: File? = if (muxedFile != null && muxedFile.exists() && muxedFile.length() > 128L) {
            muxedFile
        } else {
            val pcm = AudioPcmExtractor.extractMono16kPcm(context, videoAsset)
            if (pcm != null && pcm.samples.isNotEmpty()) {
                val wavOk = writeMonoPcmWav(cachedWav, pcm.samples, pcm.sampleRateHz)
                if (wavOk) cachedWav else null
            } else {
                null
            }
        }

        if (outputFile == null) {
            return@withContext AudioExtractionOutcome.Failed(
                "Could not extract audio track from ${videoAsset.displayName}. The video remains preserved."
            )
        }

        val extractedAsset = MediaAsset(
            id = extractedAssetId,
            uri = Uri.fromFile(outputFile).toString(),
            localPath = outputFile.absolutePath,
            displayName = "${videoAsset.displayName.substringBeforeLast('.')} Audio",
            mediaType = MediaType.AUDIO,
            durationUs = videoAsset.durationUs
        )

        val peaks = if (cachedPeaks.isNotEmpty()) {
            cachedPeaks
        } else {
            AudioPcmExtractor.extractMono16kPcm(context, extractedAsset)
                ?.let { computeWaveformPeaksFromPcm(it.samples) }
                ?.also { saveCachedWaveform(context, cacheKey, it) }
                .orEmpty()
        }

        AudioExtractionOutcome.Extracted(
            audioAsset = extractedAsset,
            waveformCacheKey = cacheKey,
            peaks = peaks
        )
    }

    private fun demuxAudioToM4a(
        context: Context,
        asset: MediaAsset,
        outFile: File
    ): File? {
        val tmpFile = File(outFile.parentFile, "${outFile.name}.tmp")
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        return try {
            val localFile = asset.localPath?.let(::File)?.takeIf { it.exists() && it.length() > 0L }
            if (localFile != null) {
                extractor.setDataSource(localFile.absolutePath)
            } else {
                val parsed = asset.uri.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
                    ?: return null
                extractor.setDataSource(context, parsed, null)
            }

            var audioIdx = -1
            var audioFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/mp4a") || mime == MediaFormat.MIMETYPE_AUDIO_AAC) {
                    audioIdx = i
                    audioFormat = fmt
                    break
                }
            }
            if (audioIdx < 0 || audioFormat == null) return null

            extractor.selectTrack(audioIdx)
            muxer = MediaMuxer(tmpFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val muxTrackIdx = muxer.addTrack(audioFormat)
            muxer.start()

            val bufferSize = if (audioFormat.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                audioFormat.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE).coerceIn(64 * 1024, 1024 * 1024)
            } else {
                256 * 1024
            }
            val buf = ByteBuffer.allocate(bufferSize)
            val info = MediaCodec.BufferInfo()
            while (true) {
                val sampleSize = extractor.readSampleData(buf, 0)
                if (sampleSize < 0) break
                info.offset = 0
                info.size = sampleSize
                info.presentationTimeUs = extractor.sampleTime.coerceAtLeast(0L)
                info.flags = if ((extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                    MediaCodec.BUFFER_FLAG_KEY_FRAME
                } else {
                    0
                }
                muxer.writeSampleData(muxTrackIdx, buf, info)
                extractor.advance()
            }
            muxer.stop()
            muxer.release()
            muxer = null

            if (!tmpFile.renameTo(outFile)) {
                tmpFile.copyTo(outFile, overwrite = true)
                tmpFile.delete()
            }
            outFile.takeIf { it.exists() && it.length() > 128L }
        } catch (err: Throwable) {
            Log.w(TAG, "Fast M4A demux unavailable for ${asset.displayName}, falling back to PCM WAV", err)
            tmpFile.delete()
            null
        } finally {
            runCatching { muxer?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun writeMonoPcmWav(outFile: File, samples: ShortArray, sampleRateHz: Int): Boolean {
        val tmpFile = File(outFile.parentFile, "${outFile.name}.tmp")
        return runCatching {
            val dataSize = samples.size * 2
            val byteOut = ByteArrayOutputStream(44)
            val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
            header.put("RIFF".toByteArray(Charsets.US_ASCII))
            header.putInt(36 + dataSize)
            header.put("WAVE".toByteArray(Charsets.US_ASCII))
            header.put("fmt ".toByteArray(Charsets.US_ASCII))
            header.putInt(16)
            header.putShort(1)
            header.putShort(1)
            header.putInt(sampleRateHz)
            header.putInt(sampleRateHz * 2)
            header.putShort(2)
            header.putShort(16)
            header.put("data".toByteArray(Charsets.US_ASCII))
            header.putInt(dataSize)
            byteOut.write(header.array())

            val pcmBytes = ByteArray(dataSize)
            ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().put(samples)
            FileOutputStream(tmpFile).use { fos ->
                fos.write(byteOut.toByteArray())
                fos.write(pcmBytes)
                fos.flush()
            }
            if (!tmpFile.renameTo(outFile)) {
                tmpFile.copyTo(outFile, overwrite = true)
                tmpFile.delete()
            }
            outFile.exists() && outFile.length() > 44L
        }.onFailure { tmpFile.delete() }.getOrDefault(false)
    }
}
