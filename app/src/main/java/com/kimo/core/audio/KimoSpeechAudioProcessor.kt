package com.kimo.core.audio

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.kimo.core.model.AudioEnhancementSpec
import com.kimo.core.model.VoiceCharacterPreset
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

/**
 * Shared Media3 AudioProcessor executing SpeechNoiseCleanDsp identically across
 * ExoPlayer live preview and Media3 Transformer MP4 export.
 *
 * Supports both C.ENCODING_PCM_16BIT and C.ENCODING_PCM_FLOAT and allows lock-free live
 * parameter updates so toggling Noise Clean / A-B Compare / Voice Presets takes effect immediately.
 */
@OptIn(UnstableApi::class)
class KimoSpeechAudioProcessor(
    spec: AudioEnhancementSpec,
    duckingGain: Float = 1.0f,
    bypassNoiseClean: Boolean = false,
    private val alwaysActivateFormat: Boolean = false,
    private val clipDurationUs: Long = 0L,
    private val clipKeyframes: List<com.kimo.core.model.Keyframe> = emptyList()
) : BaseAudioProcessor() {

    private data class LiveProcessorConfig(
        val spec: AudioEnhancementSpec,
        val duckingGain: Float,
        val bypassNoiseClean: Boolean,
        val clipDurationUs: Long = 0L,
        val volumeKeyframes: List<com.kimo.core.model.Keyframe> = emptyList()
    )

    @Volatile
    private var liveConfig = LiveProcessorConfig(
        spec = spec,
        duckingGain = duckingGain,
        bypassNoiseClean = bypassNoiseClean,
        clipDurationUs = clipDurationUs,
        volumeKeyframes = clipKeyframes.filter { it.enabled && it.property == com.kimo.core.model.KeyframeProperty.VOLUME }
    )

    @Volatile
    private var appliedConfig = liveConfig

    private val processorLock = Any()
    private var dsp: SpeechNoiseCleanDsp? = null
    private var activeEncoding: Int = C.ENCODING_INVALID
    private var scratchBuffer = FloatArray(0)

    fun updateConfig(
        spec: AudioEnhancementSpec,
        duckingGain: Float = 1.0f,
        bypassNoiseClean: Boolean = false,
        clipDurationUs: Long = this.liveConfig.clipDurationUs,
        clipKeyframes: List<com.kimo.core.model.Keyframe> = this.liveConfig.volumeKeyframes
    ) {
        liveConfig = LiveProcessorConfig(
            spec = spec,
            duckingGain = duckingGain,
            bypassNoiseClean = bypassNoiseClean,
            clipDurationUs = clipDurationUs,
            volumeKeyframes = clipKeyframes.filter { it.enabled && it.property == com.kimo.core.model.KeyframeProperty.VOLUME }
        )
    }

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat = synchronized(processorLock) {
        val encoding = inputAudioFormat.encoding
        if ((encoding != C.ENCODING_PCM_16BIT && encoding != C.ENCODING_PCM_FLOAT) ||
            inputAudioFormat.sampleRate <= 0 ||
            inputAudioFormat.channelCount <= 0
        ) {
            dsp = null
            activeEncoding = C.ENCODING_INVALID
            return AudioFormat.NOT_SET
        }

        val cfg = liveConfig
        appliedConfig = cfg
        if (!alwaysActivateFormat && !shouldProcess(cfg)) {
            dsp = null
            activeEncoding = C.ENCODING_INVALID
            return AudioFormat.NOT_SET
        }

        activeEncoding = encoding
        dsp = SpeechNoiseCleanDsp(
            sampleRateHz = inputAudioFormat.sampleRate,
            channelCount = inputAudioFormat.channelCount,
            spec = cfg.spec,
            duckingMultiplier = cfg.duckingGain,
            bypassNoiseClean = cfg.bypassNoiseClean,
            clipDurationUs = cfg.clipDurationUs,
            volumeKeyframes = cfg.volumeKeyframes
        )
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        synchronized(processorLock) {
        val remaining = inputBuffer.remaining()
        if (remaining <= 0) return

        val cfg = liveConfig
        val activeDsp = dsp
        if (activeDsp == null) {
            val out = replaceOutputBuffer(remaining)
            out.put(inputBuffer)
            out.flip()
            return
        }

        if (cfg != appliedConfig) {
            appliedConfig = cfg
            activeDsp.updateSpec(
                newSpec = cfg.spec,
                duckingGain = cfg.duckingGain,
                bypass = cfg.bypassNoiseClean,
                newClipDurationUs = cfg.clipDurationUs,
                newVolumeKeyframes = cfg.volumeKeyframes
            )
        }

        // Fast passthrough when user bypassed noise clean, using NATURAL voice, and volume=1.0
        if (!shouldProcess(cfg)) {
            val out = replaceOutputBuffer(remaining)
            out.put(inputBuffer)
            out.flip()
            return
        }

        val bytesPerSample = if (activeEncoding == C.ENCODING_PCM_FLOAT) 4 else 2
        val sampleCount = remaining / bytesPerSample
        if (sampleCount <= 0) {
            inputBuffer.position(inputBuffer.limit())
            return
        }

        if (scratchBuffer.size < sampleCount) {
            scratchBuffer = FloatArray(sampleCount)
        }

        inputBuffer.order(ByteOrder.LITTLE_ENDIAN)
        if (activeEncoding == C.ENCODING_PCM_FLOAT) {
            for (i in 0 until sampleCount) {
                scratchBuffer[i] = inputBuffer.float
            }
        } else {
            for (i in 0 until sampleCount) {
                scratchBuffer[i] = inputBuffer.short / 32768f
            }
        }
        if (inputBuffer.hasRemaining()) {
            inputBuffer.position(inputBuffer.limit())
        }

        activeDsp.processInterleavedInPlace(scratchBuffer, sampleCount)

        val outputBuffer = replaceOutputBuffer(sampleCount * bytesPerSample)
        outputBuffer.order(ByteOrder.LITTLE_ENDIAN)
        if (activeEncoding == C.ENCODING_PCM_FLOAT) {
            for (i in 0 until sampleCount) {
                outputBuffer.putFloat(scratchBuffer[i])
            }
        } else {
            for (i in 0 until sampleCount) {
                val pcm = (scratchBuffer[i] * 32767f).toInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    .toShort()
                outputBuffer.putShort(pcm)
            }
        }
        outputBuffer.flip()
        }
    }

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        synchronized(processorLock) {
            dsp?.reset()
        }
    }

    override fun onReset() {
        synchronized(processorLock) {
            dsp?.reset()
            dsp = null
            activeEncoding = C.ENCODING_INVALID
            scratchBuffer = FloatArray(0)
        }
    }

    internal fun shouldProcessForTest(): Boolean = shouldProcess(liveConfig)

    private fun shouldProcess(cfg: LiveProcessorConfig): Boolean {
        val spec = cfg.spec
        val hasDspToneOrDynamics = !cfg.bypassNoiseClean && (
            spec.voiceProfile != VoiceCharacterPreset.NATURAL ||
                abs(spec.eqLowDb) > 0.1f ||
                abs(spec.eqMidDb) > 0.1f ||
                abs(spec.eqHighDb) > 0.1f ||
                spec.reverbWetMix > 0.01f ||
                spec.compressionAmount > 0.02f ||
                spec.normalizeEnabled ||
                spec.voiceClarityBoost > 0.02f ||
                spec.humReduction > 0.05f ||
                spec.hissReduction > 0.05f ||
                spec.windReduction > 0.05f ||
                spec.deReverbStrength > 0.05f
            )
        return (spec.noiseCleanEnabled && !cfg.bypassNoiseClean) ||
            hasDspToneOrDynamics ||
            spec.muted ||
            abs(spec.volume - 1.0f) > 0.01f ||
            abs(spec.pan) > 0.02f ||
            spec.channelMode != com.kimo.core.model.AudioChannelMode.STEREO ||
            spec.fadeInUs > 10_000L ||
            spec.fadeOutUs > 10_000L ||
            cfg.volumeKeyframes.isNotEmpty() ||
            abs(cfg.duckingGain - 1.0f) > 0.01f
    }
}
