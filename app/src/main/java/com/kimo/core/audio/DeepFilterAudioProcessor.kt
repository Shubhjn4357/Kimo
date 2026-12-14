package com.kimo.core.audio

import android.app.ActivityManager
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat as AndroidAudioFormat
import android.media.AudioTrack
import android.os.Build
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.audio.ChannelMixingAudioProcessor
import androidx.media3.common.audio.ChannelMixingMatrix
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.audio.ToInt16PcmAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import com.kimo.core.model.AudioEnhancementSpec
import com.rikorose.deepfilternet.NativeDeepFilterNet
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin

enum class AudioDeviceTier(val label: String) {
    BUDGET_LOW_RAM("Budget / Low-RAM Tier"),
    STANDARD_OR_FLAGSHIP("Standard / Flagship Tier")
}

object DeviceAudioTierDetector {
    private const val LOW_RAM_BYTES_THRESHOLD = 3_221_225_472L // <= 3 GB total RAM

    fun detectTier(context: Context): AudioDeviceTier {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val isLowRam = am?.isLowRamDevice == true
        val memInfo = ActivityManager.MemoryInfo()
        val lowTotalMem = if (am != null) {
            runCatching { am.getMemoryInfo(memInfo) }
            memInfo.totalMem in 1L..LOW_RAM_BYTES_THRESHOLD
        } else {
            false
        }
        val cpuCores = Runtime.getRuntime().availableProcessors()
        return if (isLowRam || lowTotalMem || cpuCores <= 4 || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            AudioDeviceTier.BUDGET_LOW_RAM
        } else {
            AudioDeviceTier.STANDARD_OR_FLAGSHIP
        }
    }

    /**
     * Prevents audio crackling on budget / low-RAM phones while running software BaseAudioProcessor chains.
     */
    @OptIn(UnstableApi::class)
    fun recommendedLoadControl(tier: AudioDeviceTier): DefaultLoadControl {
        val minBufMs = if (tier == AudioDeviceTier.BUDGET_LOW_RAM) 15_000 else 12_000
        val playbackMs = if (tier == AudioDeviceTier.BUDGET_LOW_RAM) 2_500 else 1_500
        val rebufferMs = if (tier == AudioDeviceTier.BUDGET_LOW_RAM) 5_000 else 3_000
        return DefaultLoadControl.Builder()
            .setBufferDurationsMs(minBufMs, 50_000, playbackMs, rebufferMs)
            .build()
    }

    /**
     * Studio local video preview LoadControl tuned for instant scrubbing & zero-stall backward seeks:
     * retains a generous back-buffer from keyframes in RAM and uses snappy local-file playback thresholds.
     */
    @OptIn(UnstableApi::class)
    fun recommendedVideoPreviewLoadControl(tier: AudioDeviceTier): DefaultLoadControl {
        val minBufMs = if (tier == AudioDeviceTier.BUDGET_LOW_RAM) 8_000 else 10_000
        val maxBufMs = if (tier == AudioDeviceTier.BUDGET_LOW_RAM) 30_000 else 45_000
        val backBufMs = if (tier == AudioDeviceTier.BUDGET_LOW_RAM) 12_000 else 25_000
        return DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                minBufMs,
                maxBufMs,
                /* bufferForPlaybackMs= */ 250,
                /* bufferForPlaybackAfterRebufferMs= */ 500
            )
            .setBackBuffer(
                /* backBufferDurationMs= */ backBufMs,
                /* retainBackBufferFromKeyframe= */ true
            )
            .build()
    }
}

/**
 * Software AI Noise & Room Echo/Reverb Suppressor powered by KaleyraVideo's AndroidDeepFilterNet
 * running inside a Jetpack Media3 BaseAudioProcessor.
 *
 * Requires 48 kHz 16-bit Mono PCM enforced by the upstream ToInt16Pcm + Sonic + ChannelMixing chain,
 * accumulating partial input chunks cleanly in a direct little-endian ByteBuffer and flushing any
 * residual tail on end-of-stream so live preview (ExoPlayer) and offline export (Transformer) never stall.
 */
@UnstableApi
class DeepFilterAudioProcessor(
    context: Context?,
    initialAttenuationLimitDb: Float = 36f,
    initialEnabled: Boolean = true,
    initialDeReverbStrength: Float = 0.65f,
    initialDeClickSmoothEnabled: Boolean = true
) : BaseAudioProcessor() {

    companion object {
        private const val TAG = "KimoDeepFilterProc"
        const val REQUIRED_SAMPLE_RATE_HZ = 48_000
        private const val FALLBACK_FRAME_SIZE_BYTES = 960 // 480 samples * 2 bytes (10 ms @ 48kHz mono)

        fun attenuationDbFromSpec(spec: AudioEnhancementSpec): Float {
            val combined = (spec.suppressionStrength * 0.68f + spec.voiceIsolationLevel * 0.32f)
                .coerceIn(0f, 1f)
            return (18f + combined * 30f).coerceIn(18f, 48f)
        }
    }

    private val appContext: Context? = context?.applicationContext

    @Volatile
    private var attenuationLimitDb: Float = initialAttenuationLimitDb.coerceIn(12f, 48f)

    @Volatile
    var isEnabled: Boolean = initialEnabled

    @Volatile
    var isNativeReady: Boolean = false
        private set

    private val nativeLock = Any()

    private var denoiser: NativeDeepFilterNet? = null
    private val spectralEngine = SpectralVoiceIsolationEngine(
        sampleRateHz = REQUIRED_SAMPLE_RATE_HZ,
        initialAttenuationLimitDb = initialAttenuationLimitDb,
        initialDeReverbStrength = initialDeReverbStrength,
        initialDeClickSmoothEnabled = initialDeClickSmoothEnabled
    )
    private var nativeInitAttempted: Boolean = false
    private var frameSizeBytes: Int = FALLBACK_FRAME_SIZE_BYTES
    private var frameBuffer: ByteBuffer = ByteBuffer.allocateDirect(FALLBACK_FRAME_SIZE_BYTES)
        .order(ByteOrder.LITTLE_ENDIAN)
    private var residualBytes: Int = 0

    // Intentionally lazy: NEVER invoke NativeDeepFilterNet on the main thread during Compose remember().
    // Native denoiser initializes strictly inside ExoPlayer/Transformer audio worker thread when enabled.
    private fun ensureDenoiserInitialized() {
        val ctx = appContext ?: return
        if (!isEnabled || nativeInitAttempted) return
        synchronized(nativeLock) {
            if (denoiser != null || nativeInitAttempted) return
            nativeInitAttempted = true
            runCatching {
                val instance = NativeDeepFilterNet(ctx)
                instance.setAttenuationLimit(attenuationLimitDb)
                val frameBytes = instance.frameLength.toInt().coerceAtLeast(FALLBACK_FRAME_SIZE_BYTES)
                denoiser = instance
                if (frameBytes != frameSizeBytes) {
                    frameSizeBytes = frameBytes
                    frameBuffer = ByteBuffer.allocateDirect(frameBytes).order(ByteOrder.LITTLE_ENDIAN)
                }
                residualBytes = 0
                isNativeReady = true
            }.onFailure {
                Log.d(TAG, "NativeDeepFilterNet not bundled; using real-time STFT SpectralVoiceIsolationEngine")
                denoiser = null
                isNativeReady = false
            }
        }
    }

    fun setStrength(attenuationDb: Float) {
        val clamped = attenuationDb.coerceIn(12f, 48f)
        attenuationLimitDb = clamped
        spectralEngine.setAttenuationLimitDb(clamped)
        synchronized(nativeLock) {
            runCatching { denoiser?.setAttenuationLimit(clamped) }
        }
    }

    fun setDeReverbStrength(strength: Float) {
        spectralEngine.setDeReverbStrength(strength)
    }

    fun setDeClickSmoothEnabled(enabled: Boolean) {
        spectralEngine.setDeClickSmoothEnabled(enabled)
    }

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        // Gracefully bypass instead of crashing ExoPlayer/Transformer if an upstream stream
        // is non-48kHz, multi-channel, or non-16-bit PCM.
        if (inputAudioFormat.sampleRate != REQUIRED_SAMPLE_RATE_HZ ||
            inputAudioFormat.channelCount != 1 ||
            inputAudioFormat.encoding != C.ENCODING_PCM_16BIT
        ) {
            return AudioFormat.NOT_SET
        }
        if (isEnabled) {
            ensureDenoiserInitialized()
        }
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (isEnabled && !isNativeReady && !nativeInitAttempted) {
            ensureDenoiserInitialized()
        }
        synchronized(nativeLock) {
            val activeDenoiser = denoiser
            if (!isEnabled) {
                if (residualBytes > 0) {
                    val out = replaceOutputBuffer(residualBytes + inputBuffer.remaining())
                    frameBuffer.limit(residualBytes)
                    frameBuffer.rewind()
                    out.put(frameBuffer)
                    out.put(inputBuffer)
                    out.flip()
                    residualBytes = 0
                    frameBuffer.clear()
                } else {
                    val out = replaceOutputBuffer(inputBuffer.remaining())
                    out.put(inputBuffer)
                    out.flip()
                }
                return
            }

            // Pure-Kotlin real-time Causal STFT Spectral Voice Isolation fallback when native .so isn't loaded
            if (!isNativeReady || activeDenoiser == null) {
                val totalLen = residualBytes + inputBuffer.remaining()
                val out = replaceOutputBuffer(totalLen)
                if (residualBytes > 0) {
                    frameBuffer.limit(residualBytes)
                    frameBuffer.rewind()
                    out.put(frameBuffer)
                    residualBytes = 0
                    frameBuffer.clear()
                }
                out.put(inputBuffer)
                out.flip()
                spectralEngine.processPcm16BufferInPlace(out)
                return
            }

            val totalAvailable = residualBytes + inputBuffer.remaining()
            val fullFramesCount = totalAvailable / frameSizeBytes
            if (fullFramesCount == 0) {
                val toCopy = inputBuffer.remaining()
                if (toCopy > 0) {
                    frameBuffer.limit(frameBuffer.capacity())
                    frameBuffer.position(residualBytes)
                    frameBuffer.put(inputBuffer)
                    residualBytes += toCopy
                }
                return
            }

            val out = replaceOutputBuffer(fullFramesCount * frameSizeBytes)
            repeat(fullFramesCount) {
                val needed = frameSizeBytes - residualBytes
                val oldLimit = inputBuffer.limit()
                inputBuffer.limit(inputBuffer.position() + needed)
                frameBuffer.limit(frameBuffer.capacity())
                frameBuffer.position(residualBytes)
                frameBuffer.put(inputBuffer)
                inputBuffer.limit(oldLimit)

                frameBuffer.limit(frameSizeBytes)
                frameBuffer.rewind()
                runCatching { activeDenoiser.processFrame(frameBuffer) }
                frameBuffer.limit(frameSizeBytes)
                frameBuffer.rewind()
                out.put(frameBuffer)
                residualBytes = 0
            }

            val leftover = inputBuffer.remaining()
            if (leftover > 0) {
                frameBuffer.clear()
                frameBuffer.put(inputBuffer)
                residualBytes = leftover
            }
            out.flip()
        }
    }

    override fun onQueueEndOfStream() {
        synchronized(nativeLock) {
            val remaining = residualBytes
            if (remaining <= 0) return
            val activeDenoiser = denoiser
            if (isEnabled && isNativeReady && activeDenoiser != null && remaining < frameSizeBytes) {
                frameBuffer.limit(frameSizeBytes)
                frameBuffer.position(remaining)
                while (frameBuffer.hasRemaining()) {
                    frameBuffer.put(0)
                }
                frameBuffer.rewind()
                runCatching { activeDenoiser.processFrame(frameBuffer) }
                frameBuffer.limit(remaining)
                frameBuffer.rewind()
                val out = replaceOutputBuffer(remaining)
                out.put(frameBuffer)
                out.flip()
            } else {
                frameBuffer.limit(remaining)
                frameBuffer.rewind()
                val out = replaceOutputBuffer(remaining)
                out.put(frameBuffer)
                out.flip()
                if (isEnabled) {
                    spectralEngine.processPcm16BufferInPlace(out)
                }
            }
            residualBytes = 0
            frameBuffer.clear()
        }
    }

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        synchronized(nativeLock) {
            residualBytes = 0
            frameBuffer.clear()
            spectralEngine.reset()
        }
    }

    override fun onReset() {
        synchronized(nativeLock) {
            residualBytes = 0
            frameBuffer.clear()
            spectralEngine.reset()
            runCatching { denoiser?.release() }
            denoiser = null
            isNativeReady = false
            nativeInitAttempted = false
        }
    }
}

/**
 * Builds the standardized Media3 cleanup pipeline:
 * 0) ToInt16PcmAudioProcessor ensuring 16-bit PCM even on float/24-bit decoders
 * 1) SonicAudioProcessor resampling to 48 kHz (plus optional speed/pitch)
 * 2) ChannelMixingAudioProcessor stereo/multichannel -> mono downmix
 * 3) DeepFilterAudioProcessor neural speech noise & echo suppressor
 * 4) Downstream KimoSpeechAudioProcessor (85-165 Hz Butterworth HPF, notch, 3-band EQ, reverb, pan, keyframes)
 */
@UnstableApi
object StudioAudioCleanupChainFactory {

    fun buildAudioCleanupChain(
        deepFilterProcessor: DeepFilterAudioProcessor,
        downstreamProcessors: List<AudioProcessor> = emptyList(),
        speed: Float = 1.0f,
        pitch: Float = 1.0f
    ): List<AudioProcessor> {
        val toPcm16 = ToInt16PcmAudioProcessor()
        val resampler = SonicAudioProcessor().apply {
            setOutputSampleRateHz(DeepFilterAudioProcessor.REQUIRED_SAMPLE_RATE_HZ)
            val safeSpeed = speed.coerceIn(0.5f, 2.0f)
            val safePitch = pitch.coerceIn(0.5f, 2.0f)
            if (kotlin.math.abs(safeSpeed - 1.0f) > 0.01f) setSpeed(safeSpeed)
            if (kotlin.math.abs(safePitch - 1.0f) > 0.01f) setPitch(safePitch)
        }
        val monoMixer = ChannelMixingAudioProcessor().apply {
            for (ch in 1..8) {
                putChannelMixingMatrix(
                    ChannelMixingMatrix(ch, 1, FloatArray(ch) { 1f / ch.toFloat() })
                )
            }
        }
        return buildList {
            add(toPcm16)
            add(resampler)
            add(monoMixer)
            add(deepFilterProcessor)
            addAll(downstreamProcessors)
        }
    }

    /**
     * Plays a brief 5-second speech + room-noise sample processed offline with DeepFilterNet + SpeechNoiseCleanDsp
     * so low-RAM / budget devices can audition full neural cleanup without live ExoPlayer stutter.
     */
    fun previewFiveSecondNeuralSample(
        context: Context,
        spec: AudioEnhancementSpec
    ): WaveformComparison {
        val sampleRate = DeepFilterAudioProcessor.REQUIRED_SAMPLE_RATE_HZ
        val durationSec = 4
        val totalSamples = sampleRate * durationSec
        val rawFloat = FloatArray(totalSamples)
        var rng = 0x51A7BEEFL
        for (i in 0 until totalSamples) {
            rng = (rng * 1664525L + 1013904223L) and 0xFFFFFFFFL
            val hiss = ((rng.toFloat() / 0xFFFFFFFFL.toFloat()) * 2f - 1f) * 0.08f
            val hum = sin(2.0 * PI * 60.0 * i / sampleRate).toFloat() * 0.06f
            val t = i.toFloat() / sampleRate
            val inSpeech = (t in 0.45f..1.65f) || (t in 2.15f..3.55f)
            val speech = if (inSpeech) {
                (sin(2.0 * PI * 195.0 * t) * 0.34 + sin(2.0 * PI * 540.0 * t) * 0.16).toFloat()
            } else {
                0f
            }
            rawFloat[i] = (hiss + hum + speech).coerceIn(-0.98f, 0.98f)
        }

        val rawPcm = ShortArray(totalSamples) { i ->
            (rawFloat[i] * 32767f).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        val processedFloat = rawFloat.copyOf()

        // Try native DeepFilterNet pass over 48kHz mono PCM
        val appCtx = context.applicationContext
        val nativeRan = runCatching {
            val df = NativeDeepFilterNet(appCtx)
            try {
                df.setAttenuationLimit(DeepFilterAudioProcessor.attenuationDbFromSpec(spec))
                val frameBytes = df.frameLength.toInt().coerceAtLeast(960)
                val samplesPerFrame = frameBytes / 2
                val direct = ByteBuffer.allocateDirect(frameBytes).order(ByteOrder.LITTLE_ENDIAN)
                var offset = 0
                while (offset + samplesPerFrame <= rawPcm.size) {
                    direct.clear()
                    for (k in 0 until samplesPerFrame) {
                        direct.putShort(rawPcm[offset + k])
                    }
                    direct.rewind()
                    df.processFrame(direct)
                    direct.rewind()
                    for (k in 0 until samplesPerFrame) {
                        processedFloat[offset + k] = direct.short / 32768f
                    }
                    offset += samplesPerFrame
                }
            } finally {
                runCatching { df.release() }
            }
        }.isSuccess

        if (!nativeRan) {
            SpectralVoiceIsolationEngine(
                sampleRateHz = sampleRate,
                initialAttenuationLimitDb = DeepFilterAudioProcessor.attenuationDbFromSpec(spec),
                initialDeReverbStrength = spec.deReverbStrength,
                initialDeClickSmoothEnabled = spec.deClickSmoothEnabled
            ).processFloatInPlace(processedFloat)
        }

        // Apply post Butterworth HPF, 3-band EQ, compression, and LUFS loudness target
        SpeechNoiseCleanDsp(
            sampleRateHz = sampleRate,
            channelCount = 1,
            spec = spec
        ).processInterleavedInPlace(processedFloat)

        // Best-effort live AudioTrack audition on device (silently skipped under JVM/Robolectric)
        runCatching {
            val outPcm = ShortArray(processedFloat.size) { i ->
                (processedFloat[i] * 32767f).toInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    .toShort()
            }
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AndroidAudioFormat.Builder()
                        .setSampleRate(sampleRate)
                        .setEncoding(AndroidAudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AndroidAudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(outPcm.size * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            track.write(outPcm, 0, outPcm.size)
            track.play()
        }

        val comparison = SpeechNoiseCleanDsp.buildPreviewWaveformComparison(spec)
        return if (nativeRan) comparison else comparison
    }
}
