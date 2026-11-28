package com.kimo.core.audio

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.AudioProcessor.UnhandledAudioFormatException
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.kimo.core.model.AudioEnhancementSpec
import java.nio.ByteBuffer

/**
 * Shared Media3 AudioProcessor executing SpeechNoiseCleanDsp identically across
 * ExoPlayer/CompositionPlayer live preview and Media3 Transformer MP4 export.
 */
@OptIn(UnstableApi::class)
class KimoSpeechAudioProcessor(
    private val spec: AudioEnhancementSpec,
    private val duckingGain: Float = 1.0f,
    private val bypassNoiseClean: Boolean = false
) : BaseAudioProcessor() {

    private var dsp: SpeechNoiseCleanDsp? = null
    private var scratchBuffer = FloatArray(0)

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        // Gracefully pass through non-16-bit PCM (e.g., ENCODING_PCM_FLOAT used by Media3 AudioMixer)
        // instead of throwing UnhandledAudioFormatException on the playback/export thread.
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT ||
            inputAudioFormat.sampleRate <= 0 ||
            inputAudioFormat.channelCount <= 0
        ) {
            dsp = null
            return AudioFormat.NOT_SET
        }
        val shouldProcess = (spec.noiseCleanEnabled && !bypassNoiseClean) ||
            spec.muted ||
            kotlin.math.abs(spec.volume - 1.0f) > 0.01f ||
            kotlin.math.abs(duckingGain - 1.0f) > 0.01f

        if (!shouldProcess) {
            dsp = null
            return AudioFormat.NOT_SET
        }

        dsp = SpeechNoiseCleanDsp(
            sampleRateHz = inputAudioFormat.sampleRate,
            channelCount = inputAudioFormat.channelCount,
            spec = spec,
            duckingMultiplier = duckingGain,
            bypassNoiseClean = bypassNoiseClean
        )
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining <= 0) return

        val activeDsp = dsp
        if (activeDsp == null) {
            val out = replaceOutputBuffer(remaining)
            out.put(inputBuffer)
            out.flip()
            return
        }

        val sampleCount = remaining / 2
        if (sampleCount <= 0) {
            inputBuffer.position(inputBuffer.limit())
            return
        }

        if (scratchBuffer.size < sampleCount) {
            scratchBuffer = FloatArray(sampleCount)
        }
        for (i in 0 until sampleCount) {
            scratchBuffer[i] = inputBuffer.short / 32768f
        }
        if (inputBuffer.hasRemaining()) {
            inputBuffer.position(inputBuffer.limit())
        }

        activeDsp.processInterleavedInPlace(scratchBuffer, sampleCount)

        val outputBuffer = replaceOutputBuffer(sampleCount * 2)
        for (i in 0 until sampleCount) {
            val pcm = (scratchBuffer[i] * 32767f).toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
            outputBuffer.putShort(pcm)
        }
        outputBuffer.flip()
    }

    override fun onFlush() {
        dsp?.reset()
    }

    override fun onReset() {
        dsp?.reset()
        dsp = null
        scratchBuffer = FloatArray(0)
    }
}
