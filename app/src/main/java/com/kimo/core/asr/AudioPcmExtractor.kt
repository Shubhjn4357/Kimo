package com.kimo.core.asr

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import com.kimo.core.model.MediaAsset
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class DecodedAudioPcm(
    val samples: ShortArray,
    val sampleRateHz: Int,
    val durationUs: Long
)

data class SpeechSegment(
    val startUs: Long,
    val endUs: Long,
    val peakRms: Float,
    val confidence: Float
)

/**
 * Offline audio extractor (MediaExtractor + MediaCodec) with pure-Kotlin adaptive Voice Activity Detection (VAD)
 * and mono 16kHz WAV encoder for Shruti ASR & optional multimodal transcription.
 */
object AudioPcmExtractor {

    private const val TARGET_SAMPLE_RATE = 16_000
    private const val MAX_DECODE_SECONDS = 90

    suspend fun extractMono16kPcm(
        context: Context,
        asset: MediaAsset
    ): DecodedAudioPcm? = withContext(Dispatchers.IO) {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            val localFile = asset.localPath?.let { File(it) }?.takeIf { it.exists() }
            if (localFile != null) {
                extractor.setDataSource(localFile.absolutePath)
            } else {
                extractor.setDataSource(context, Uri.parse(asset.uri), null)
            }

            var audioTrackIndex = -1
            var audioFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    audioFormat = fmt
                    break
                }
            }
            if (audioTrackIndex < 0 || audioFormat == null) return@withContext null

            extractor.selectTrack(audioTrackIndex)
            val mime = audioFormat.getString(MediaFormat.KEY_MIME) ?: return@withContext null
            val srcSampleRate = if (audioFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                audioFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            } else {
                44_100
            }
            val srcChannels = if (audioFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                audioFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
            } else {
                1
            }

            codec = MediaCodec.createDecoderByType(mime).apply {
                configure(audioFormat, null, null, 0)
                start()
            }

            val maxSamplesOut = TARGET_SAMPLE_RATE * MAX_DECODE_SECONDS
            val outBuffer = ShortArray(maxSamplesOut)
            var outCount = 0
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            val decimationStep = (srcSampleRate.toDouble() / TARGET_SAMPLE_RATE.toDouble()).coerceAtLeast(1.0)
            var fracAccumulator = 0.0

            while (!outputDone && outCount < maxSamplesOut) {
                if (!inputDone) {
                    val inIndex = codec.dequeueInputBuffer(10_000L)
                    if (inIndex >= 0) {
                        val buf = codec.getInputBuffer(inIndex)
                        if (buf != null) {
                            val sampleSize = extractor.readSampleData(buf, 0)
                            if (sampleSize < 0) {
                                codec.queueInputBuffer(inIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(inIndex, 0, sampleSize, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                val outIndex = codec.dequeueOutputBuffer(info, 10_000L)
                if (outIndex >= 0) {
                    val outBuf = codec.getOutputBuffer(outIndex)
                    if (outBuf != null && info.size > 0) {
                        outBuf.position(info.offset)
                        outBuf.limit(info.offset + info.size)
                        val shortBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                        val frameCount = shortBuf.remaining() / srcChannels
                        for (f in 0 until frameCount) {
                            var monoSum = 0
                            for (c in 0 until srcChannels) {
                                monoSum += shortBuf.get().toInt()
                            }
                            val monoSample = (monoSum / srcChannels).toShort()
                            fracAccumulator += 1.0
                            if (fracAccumulator >= decimationStep) {
                                fracAccumulator -= decimationStep
                                if (outCount < maxSamplesOut) {
                                    outBuffer[outCount++] = monoSample
                                }
                            }
                        }
                    }
                    codec.releaseOutputBuffer(outIndex, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        outputDone = true
                    }
                } else if (outIndex == MediaCodec.INFO_TRY_AGAIN_LATER && inputDone) {
                    break
                }
            }

            if (outCount == 0) return@withContext null
            val trimmed = outBuffer.copyOf(outCount)
            val durationUs = (outCount.toLong() * 1_000_000L) / TARGET_SAMPLE_RATE
            DecodedAudioPcm(trimmed, TARGET_SAMPLE_RATE, durationUs)
        } catch (_: Exception) {
            null
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    /**
     * Pure-Kotlin adaptive RMS Voice Activity Detector (JVM testable without Android codecs).
     * Segments mono PCM into natural subtitle timing windows.
     */
    fun segmentSpeechWindows(
        samples: ShortArray,
        sampleRateHz: Int,
        minSpeechMs: Long = 350L,
        minSilenceMs: Long = 320L,
        maxSegmentMs: Long = 4500L
    ): List<SpeechSegment> {
        if (samples.isEmpty() || sampleRateHz <= 0) return emptyList()

        val frameSamples = ((sampleRateHz * 20L) / 1000L).toInt().coerceAtLeast(1)
        val totalFrames = samples.size / frameSamples
        if (totalFrames == 0) return emptyList()

        val frameRms = FloatArray(totalFrames)
        for (f in 0 until totalFrames) {
            val offset = f * frameSamples
            var sumSq = 0.0
            for (i in 0 until frameSamples) {
                val norm = samples[offset + i] / 32768.0
                sumSq += norm * norm
            }
            frameRms[f] = sqrt(sumSq / frameSamples).toFloat()
        }

        // Estimate noise floor from lower 25th percentile frame energy
        val sortedRms = frameRms.sortedArray()
        val noiseFloor = sortedRms[(totalFrames * 0.25f).toInt().coerceIn(0, totalFrames - 1)]
        val peakOverall = sortedRms.last().coerceAtLeast(0.001f)
        if (peakOverall < 0.015f) return emptyList()

        val startThreshold = maxOf(noiseFloor * 2.4f + 0.012f, peakOverall * 0.14f)
        val stopThreshold = startThreshold * 0.65f
        val minSilenceFrames = (minSilenceMs / 20L).toInt().coerceAtLeast(2)
        val minSpeechFrames = (minSpeechMs / 20L).toInt().coerceAtLeast(2)
        val maxSegmentFrames = (maxSegmentMs / 20L).toInt().coerceAtLeast(minSpeechFrames + 5)

        val segments = mutableListOf<SpeechSegment>()
        var inSpeech = false
        var speechStartFrame = 0
        var silenceRun = 0
        var segmentPeak = 0f

        fun flushSegment(endFrameExclusive: Int) {
            val lengthFrames = endFrameExclusive - speechStartFrame
            if (lengthFrames >= minSpeechFrames) {
                val startUs = speechStartFrame * 20_000L
                val endUs = endFrameExclusive * 20_000L
                val confidence = (segmentPeak / peakOverall).coerceIn(0.35f, 0.99f)
                segments.add(
                    SpeechSegment(
                        startUs = startUs,
                        endUs = endUs,
                        peakRms = segmentPeak,
                        confidence = confidence
                    )
                )
            }
        }

        for (f in 0 until totalFrames) {
            val energy = frameRms[f]
            if (!inSpeech) {
                if (energy >= startThreshold) {
                    inSpeech = true
                    speechStartFrame = f
                    silenceRun = 0
                    segmentPeak = energy
                }
            } else {
                if (energy > segmentPeak) segmentPeak = energy
                val currentLen = f - speechStartFrame
                if (energy < stopThreshold) {
                    silenceRun++
                    if (silenceRun >= minSilenceFrames) {
                        val endFrame = (f - silenceRun + 1).coerceAtLeast(speechStartFrame + 1)
                        flushSegment(endFrame)
                        inSpeech = false
                        silenceRun = 0
                        segmentPeak = 0f
                    }
                } else {
                    silenceRun = 0
                    if (currentLen >= maxSegmentFrames) {
                        flushSegment(f)
                        speechStartFrame = f
                        segmentPeak = energy
                    }
                }
            }
        }
        if (inSpeech) {
            flushSegment(totalFrames)
        }

        return segments
    }

    /**
     * Encodes 16-bit mono PCM samples into a compact RIFF WAV byte array for audio processing.
     */
    fun encodePcmToWavBytes(samples: ShortArray, sampleRateHz: Int): ByteArray {
        val dataSize = samples.size * 2
        val totalSize = 36 + dataSize
        val out = ByteArrayOutputStream(44 + dataSize)
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray(Charsets.US_ASCII))
        header.putInt(totalSize)
        header.put("WAVE".toByteArray(Charsets.US_ASCII))
        header.put("fmt ".toByteArray(Charsets.US_ASCII))
        header.putInt(16) // PCM chunk size
        header.putShort(1) // PCM format
        header.putShort(1) // mono
        header.putInt(sampleRateHz)
        header.putInt(sampleRateHz * 2) // byte rate
        header.putShort(2) // block align
        header.putShort(16) // bits per sample
        header.put("data".toByteArray(Charsets.US_ASCII))
        header.putInt(dataSize)
        out.write(header.array())

        val pcmBytes = ByteBuffer.allocate(dataSize).order(ByteOrder.LITTLE_ENDIAN)
        for (s in samples) {
            pcmBytes.putShort(s)
        }
        out.write(pcmBytes.array())
        return out.toByteArray()
    }
}
