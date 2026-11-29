package com.kimo.core.audio

import com.kimo.core.model.AudioEnhancementSpec
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

data class WaveformComparison(
    val rawBars: List<Float>,
    val cleanedBars: List<Float>,
    val estimatedNoiseReductionDb: Float
)

/**
 * Pure-Kotlin non-destructive offline speech noise-reduction & sound optimization DSP chain:
 * 1. High-pass rumble filter (~95 Hz) removing handling noise, wind, and AC hum
 * 2. VAD-guided adaptive noise-floor & background-voice gate/attenuator
 * 3. Vocal presence peaking EQ (~2.8 kHz) scaled by voiceClarityBoost
 * 4. Soft-knee dynamics compressor & brickwall tanh limiter (zero NaN/clipping)
 * 5. Adaptive LUFS loudness normalization + clip volume/ducking/fade gain
 *
 * Used identically in both ExoPlayer/CompositionPlayer preview and Media3 Transformer export.
 */
class SpeechNoiseCleanDsp(
    private val sampleRateHz: Int = 48_000,
    private val channelCount: Int = 1,
    private var spec: AudioEnhancementSpec = AudioEnhancementSpec(),
    private var duckingMultiplier: Float = 1.0f,
    private var bypassNoiseClean: Boolean = false
) {
    private val safeChannels = channelCount.coerceIn(1, 8)
    private val safeSampleRate = sampleRateHz.coerceIn(8_000, 192_000).toFloat()

    // Stage 1: First-order High-Pass Rumble Filter (~95 Hz) per channel
    private val hpfAlpha: Float
    private val hpfPrevIn = FloatArray(safeChannels)
    private val hpfPrevOut = FloatArray(safeChannels)

    // Stage 2: Adaptive Noise Floor + Symmetric Short-Window Speech Envelope (VAD Gate)
    private var noiseFloorInitialized = false
    private var noiseFloorRms = 0.0045f
    private var speechEnvelope = 0.0f
    private var gateGain = 1.0f
    private val envAlpha: Float
    private val gateAttackAlpha: Float
    private val gateReleaseAlpha: Float

    // Stage 3a: Vocal Presence Peaking Biquad Filter (~2.8 kHz) per channel
    private var b0 = 1f
    private var b1 = 0f
    private var b2 = 0f
    private var a1 = 0f
    private var a2 = 0f
    private val eqZ1 = FloatArray(safeChannels)
    private val eqZ2 = FloatArray(safeChannels)

    // Stage 3b: Low Warmth Shelf (~185 Hz) for Voice Character customization
    private var lowB0 = 1f
    private var lowB1 = 0f
    private var lowB2 = 0f
    private var lowA1 = 0f
    private var lowA2 = 0f
    private val lowZ1 = FloatArray(safeChannels)
    private val lowZ2 = FloatArray(safeChannels)

    // Stage 3c: High Air Shelf (~6.2 kHz) for Voice Character customization
    private var highB0 = 1f
    private var highB1 = 0f
    private var highB2 = 0f
    private var highA1 = 0f
    private var highA2 = 0f
    private val highZ1 = FloatArray(safeChannels)
    private val highZ2 = FloatArray(safeChannels)

    // Stage 5: Smooth Adaptive Loudness Gain Tracker
    private var loudnessGain = 1.0f

    init {
        val rc = 1f / (2f * PI.toFloat() * 95f)
        val dt = 1f / safeSampleRate
        hpfAlpha = rc / (rc + dt)
        envAlpha = (1f / (0.012f * safeSampleRate)).coerceIn(0.0005f, 0.05f)
        gateAttackAlpha = (1f / (0.006f * safeSampleRate)).coerceIn(0.002f, 0.15f)
        gateReleaseAlpha = (1f / (0.045f * safeSampleRate)).coerceIn(0.0005f, 0.04f)
        recomputeAllEq()
    }

    fun updateSpec(
        newSpec: AudioEnhancementSpec,
        duckingGain: Float = duckingMultiplier,
        bypass: Boolean = bypassNoiseClean
    ) {
        spec = newSpec
        duckingMultiplier = duckingGain.coerceIn(0.15f, 1.0f)
        bypassNoiseClean = bypass
        recomputeAllEq()
    }

    fun reset() {
        hpfPrevIn.fill(0f)
        hpfPrevOut.fill(0f)
        eqZ1.fill(0f)
        eqZ2.fill(0f)
        lowZ1.fill(0f)
        lowZ2.fill(0f)
        highZ1.fill(0f)
        highZ2.fill(0f)
        noiseFloorInitialized = false
        noiseFloorRms = 0.0045f
        speechEnvelope = 0f
        gateGain = 1f
        loudnessGain = 1f
    }

    private fun recomputeAllEq() {
        // Presence peaking (~2.8 kHz) combines user clarity boost + voice profile mid presence
        val gainDb = (spec.voiceClarityBoost.coerceIn(0f, 1f) * 4.5f) + spec.voiceProfile.midPresenceDb
        if (abs(gainDb) <= 0.05f) {
            b0 = 1f; b1 = 0f; b2 = 0f; a1 = 0f; a2 = 0f
        } else {
            val fc = 2800f.coerceAtMost(safeSampleRate * 0.42f)
            val q = 1.15f
            val a = 10.0.pow(gainDb / 40.0).toFloat()
            val omega = 2f * PI.toFloat() * fc / safeSampleRate
            val sinW = sin(omega)
            val cosW = cos(omega)
            val alpha = sinW / (2f * q)

            val a0 = 1f + alpha / a
            b0 = (1f + alpha * a) / a0
            b1 = (-2f * cosW) / a0
            b2 = (1f - alpha * a) / a0
            a1 = (-2f * cosW) / a0
            a2 = (1f - alpha / a) / a0
        }

        // Low warmth shelf (~185 Hz)
        val lowDb = spec.voiceProfile.lowShelfDb
        if (abs(lowDb) <= 0.05f) {
            lowB0 = 1f; lowB1 = 0f; lowB2 = 0f; lowA1 = 0f; lowA2 = 0f
        } else {
            val fc = 185f.coerceAtMost(safeSampleRate * 0.25f)
            val a = 10.0.pow(lowDb / 40.0).toFloat()
            val omega = 2f * PI.toFloat() * fc / safeSampleRate
            val sinW = sin(omega)
            val cosW = cos(omega)
            val beta = sqrt(a.toDouble()).toFloat() * 1.414f * sinW * 0.5f

            val a0 = (a + 1f) + (a - 1f) * cosW + 2f * beta
            lowB0 = (a * ((a + 1f) - (a - 1f) * cosW + 2f * beta)) / a0
            lowB1 = (2f * a * ((a - 1f) - (a + 1f) * cosW)) / a0
            lowB2 = (a * ((a + 1f) - (a - 1f) * cosW - 2f * beta)) / a0
            lowA1 = (-2f * ((a - 1f) + (a + 1f) * cosW)) / a0
            lowA2 = ((a + 1f) + (a - 1f) * cosW - 2f * beta) / a0
        }

        // High air shelf (~6.2 kHz)
        val highDb = spec.voiceProfile.highAirDb
        if (abs(highDb) <= 0.05f) {
            highB0 = 1f; highB1 = 0f; highB2 = 0f; highA1 = 0f; highA2 = 0f
        } else {
            val fc = 6200f.coerceAtMost(safeSampleRate * 0.42f)
            val a = 10.0.pow(highDb / 40.0).toFloat()
            val omega = 2f * PI.toFloat() * fc / safeSampleRate
            val sinW = sin(omega)
            val cosW = cos(omega)
            val beta = sqrt(a.toDouble()).toFloat() * 1.414f * sinW * 0.5f

            val a0 = (a + 1f) - (a - 1f) * cosW + 2f * beta
            highB0 = (a * ((a + 1f) + (a - 1f) * cosW + 2f * beta)) / a0
            highB1 = (-2f * a * ((a - 1f) + (a + 1f) * cosW)) / a0
            highB2 = (a * ((a + 1f) + (a - 1f) * cosW - 2f * beta)) / a0
            highA1 = (2f * ((a - 1f) - (a + 1f) * cosW)) / a0
            highA2 = ((a + 1f) - (a - 1f) * cosW - 2f * beta) / a0
        }
    }

    /**
     * Processes interleaved normalized float samples in [-1f, 1f] in-place.
     * Guarantees finite samples strictly bounded inside [-0.999f, 0.999f].
     */
    fun processInterleavedInPlace(buffer: FloatArray, sampleCount: Int = buffer.size) {
        val count = sampleCount.coerceIn(0, buffer.size)
        if (count == 0) return

        val totalFrames = count / safeChannels
        if (totalFrames == 0) return

        val muted = spec.muted
        val outputVolume = spec.volume.coerceIn(0f, 2f) * duckingMultiplier
        val runClean = spec.noiseCleanEnabled && !bypassNoiseClean
        val applyVoiceEq = !bypassNoiseClean && (runClean || spec.voiceProfile != com.kimo.core.model.VoiceCharacterPreset.NATURAL)

        if (muted || outputVolume <= 0.0001f) {
            for (i in 0 until count) buffer[i] = 0f
            return
        }

        val suppression = spec.suppressionStrength.coerceIn(0f, 1f)
        val voiceIso = spec.voiceIsolationLevel.coerceIn(0f, 1f)
        val minGateAttenuation = (1f - (0.55f * suppression + 0.37f * voiceIso)).coerceIn(0.06f, 0.95f)
        val targetRms = dbToLinear(spec.loudnessTargetLufs.coerceIn(-24f, -10f))

        for (frame in 0 until totalFrames) {
            val baseIdx = frame * safeChannels

            // Compute mono energy estimate for shared stereo-linked VAD gate
            var monoAbsSum = 0f
            for (ch in 0 until safeChannels) {
                val raw = sanitize(buffer[baseIdx + ch])
                // Stage 1: High-Pass Rumble Filter
                val hp = if (runClean) {
                    val out = hpfAlpha * (hpfPrevOut[ch] + raw - hpfPrevIn[ch])
                    hpfPrevIn[ch] = raw
                    hpfPrevOut[ch] = out
                    out
                } else {
                    raw
                }
                buffer[baseIdx + ch] = hp
                monoAbsSum += abs(hp)
            }

            val monoLevel = monoAbsSum / safeChannels

            if (runClean) {
                // Stage 2: Symmetric short-window level tracker + noise floor tracked against speechEnvelope
                if (!noiseFloorInitialized) {
                    speechEnvelope = monoLevel.coerceAtLeast(0.002f)
                    noiseFloorRms = speechEnvelope.coerceIn(0.002f, 0.10f)
                    noiseFloorInitialized = true
                } else {
                    speechEnvelope += envAlpha * (monoLevel - speechEnvelope)
                }

                val floorCoeff = when {
                    speechEnvelope < noiseFloorRms -> (envAlpha * 1.4f).coerceAtMost(0.06f)
                    speechEnvelope < noiseFloorRms * 1.9f -> (envAlpha * 0.65f).coerceAtMost(0.03f)
                    else -> 0.000015f // Hold stationary floor during speech bursts
                }
                noiseFloorRms = (noiseFloorRms + floorCoeff * (speechEnvelope - noiseFloorRms))
                    .coerceIn(0.001f, 0.14f)

                // Speech-to-noise threshold increases with voiceIsolationLevel
                val threshold = noiseFloorRms * (1.75f + 1.85f * voiceIso)
                val snrRatio = (speechEnvelope / threshold.coerceAtLeast(0.0005f))
                val targetGate = when {
                    snrRatio >= 1.25f -> 1.0f
                    snrRatio <= 0.55f -> minGateAttenuation
                    else -> {
                        val t = ((snrRatio - 0.55f) / 0.70f).coerceIn(0f, 1f)
                        val smooth = t * t * (3f - 2f * t)
                        minGateAttenuation + (1f - minGateAttenuation) * smooth
                    }
                }
                val gateSpeed = if (targetGate > gateGain) gateAttackAlpha else gateReleaseAlpha
                gateGain += gateSpeed * (targetGate - gateGain)

                // Stage 5 tracker: Gentle loudness normalization toward target LUFS during active speech
                if (targetGate > 0.78f && speechEnvelope > 0.015f) {
                    val desired = (targetRms / speechEnvelope.coerceAtLeast(0.015f)).coerceIn(0.85f, 2.2f)
                    loudnessGain += 0.0004f * (desired - loudnessGain)
                }
            } else {
                gateGain = 1.0f
                loudnessGain = 1.0f
            }

            for (ch in 0 until safeChannels) {
                var s = buffer[baseIdx + ch]
                if (runClean) {
                    // Apply VAD gate
                    s *= gateGain
                }

                if (applyVoiceEq) {
                    // Stage 3b: Low Warmth Shelf (~185 Hz)
                    val lOut = lowB0 * s + lowZ1[ch]
                    lowZ1[ch] = lowB1 * s - lowA1 * lOut + lowZ2[ch]
                    lowZ2[ch] = lowB2 * s - lowA2 * lOut
                    s = lOut

                    // Stage 3a: Vocal Presence Biquad EQ (~2.8 kHz)
                    val eqOut = b0 * s + eqZ1[ch]
                    eqZ1[ch] = b1 * s - a1 * eqOut + eqZ2[ch]
                    eqZ2[ch] = b2 * s - a2 * eqOut
                    s = eqOut

                    // Stage 3c: High Air Shelf (~6.2 kHz)
                    val hOut = highB0 * s + highZ1[ch]
                    highZ1[ch] = highB1 * s - highA1 * hOut + highZ2[ch]
                    highZ2[ch] = highB2 * s - highA2 * hOut
                    s = hOut
                }

                if (runClean) {
                    // Stage 4: Soft-knee speech compressor + LUFS makeup gain
                    val compIn = s * loudnessGain
                    val absIn = abs(compIn)
                    val compressed = if (absIn > 0.55f) {
                        val excess = absIn - 0.55f
                        val shaped = 0.55f + (excess / (1f + excess * 2.2f))
                        if (compIn >= 0f) shaped else -shaped
                    } else {
                        compIn
                    }
                    s = compressed
                }

                // Master volume + ducking + brickwall soft limiter
                val limited = tanh((s * outputVolume).toDouble()).toFloat()
                buffer[baseIdx + ch] = sanitize(limited).coerceIn(-0.999f, 0.999f)
            }
        }
    }

    /**
     * Convenience helper for 16-bit PCM buffers (used in unit tests, offline waveform preview,
     * and pre-ASR speech cleaning).
     */
    fun processPcm16(input: ShortArray): ShortArray {
        val floats = FloatArray(input.size) { idx -> input[idx] / 32768f }
        processInterleavedInPlace(floats, floats.size)
        return ShortArray(floats.size) { idx ->
            (floats[idx] * 32767f).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
    }

    companion object {
        private fun sanitize(value: Float): Float = if (value.isFinite()) value else 0f

        private fun dbToLinear(db: Float): Float = 10.0.pow(db / 20.0).toFloat()

        fun computeRmsDb(samples: FloatArray, start: Int = 0, end: Int = samples.size): Float {
            val from = start.coerceIn(0, samples.size)
            val to = end.coerceIn(from, samples.size)
            if (to <= from) return -96f
            var sumSq = 0.0
            for (i in from until to) {
                val v = samples[i].toDouble()
                sumSq += v * v
            }
            val rms = sqrt(sumSq / (to - from))
            return if (rms <= 1e-6) -96f else (20.0 * log10(rms)).toFloat()
        }

        fun computeSnrDb(
            samples: FloatArray,
            speechStart: Int,
            speechEnd: Int,
            noiseStart: Int,
            noiseEnd: Int
        ): Float {
            val speechDb = computeRmsDb(samples, speechStart, speechEnd)
            val noiseDb = computeRmsDb(samples, noiseStart, noiseEnd)
            return speechDb - noiseDb
        }

        /**
         * Generates a visual Raw vs Cleaned waveform preview bar pair for the Studio Audio drawer.
         */
        fun buildPreviewWaveformComparison(
            spec: AudioEnhancementSpec,
            barCount: Int = 28
        ): WaveformComparison {
            val sampleRate = 16_000
            val totalSamples = sampleRate * 2 // 2s representative preview window
            val raw = FloatArray(totalSamples)
            var rng = 0x51A7BEEFL
            for (i in 0 until totalSamples) {
                // Deterministic pseudo-random room & chatter noise
                rng = (rng * 1664525L + 1013904223L) and 0xFFFFFFFFL
                val white = ((rng.toFloat() / 0xFFFFFFFFL.toFloat()) * 2f - 1f) * 0.09f
                val rumble = sin(2.0 * PI * 55.0 * i / sampleRate).toFloat() * 0.06f

                // Speech bursts in [0.35s..0.95s] and [1.25s..1.75s]
                val t = i.toFloat() / sampleRate
                val inSpeech = (t in 0.35f..0.95f) || (t in 1.25f..1.75f)
                val speech = if (inSpeech) {
                    (sin(2.0 * PI * 210.0 * t) * 0.36 + sin(2.0 * PI * 640.0 * t) * 0.18).toFloat()
                } else {
                    0f
                }
                raw[i] = (white + rumble + speech).coerceIn(-0.98f, 0.98f)
            }

            val cleaned = raw.copyOf()
            val dsp = SpeechNoiseCleanDsp(sampleRateHz = sampleRate, channelCount = 1, spec = spec)
            dsp.processInterleavedInPlace(cleaned)

            val rawSnr = computeSnrDb(raw, 6_400, 14_400, 800, 4_800)
            val cleanedSnr = computeSnrDb(cleaned, 6_400, 14_400, 800, 4_800)
            val gainDb = (cleanedSnr - rawSnr).coerceAtLeast(0f)

            val safeBars = barCount.coerceIn(8, 64)
            val step = (totalSamples / safeBars).coerceAtLeast(1)
            val rawBars = List(safeBars) { b ->
                var peak = 0f
                val s0 = b * step
                val s1 = minOf(totalSamples, s0 + step)
                for (i in s0 until s1) peak = maxOf(peak, abs(raw[i]))
                peak.coerceIn(0.06f, 1f)
            }
            val cleanedBars = List(safeBars) { b ->
                var peak = 0f
                val s0 = b * step
                val s1 = minOf(totalSamples, s0 + step)
                for (i in s0 until s1) peak = maxOf(peak, abs(cleaned[i]))
                peak.coerceIn(0.04f, 1f)
            }
            return WaveformComparison(
                rawBars = rawBars,
                cleanedBars = cleanedBars,
                estimatedNoiseReductionDb = gainDb
            )
        }
    }
}
