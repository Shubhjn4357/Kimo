package com.kimo.core.audio

import com.kimo.core.model.AudioChannelMode
import com.kimo.core.model.AudioEnhancementSpec
import com.kimo.core.model.VoiceCharacterPreset
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

data class WaveformComparison(
    val rawBars: List<Float>,
    val cleanedBars: List<Float>,
    val estimatedNoiseReductionDb: Float
)

/**
 * Pure-Kotlin OLA/Hanning duration-preserving pitch shifter for offline audio processing & tests.
 * Resamples the signal by `pitchFactor` to shift pitch, then overlaps Hanning-windowed grains
 * to stretch/compress back to the exact original sample count without altering clip duration.
 */
object DurationPreservingPitchShifter {
    fun shiftPitchPreserveDuration(input: ShortArray, pitchFactor: Float, sampleRateHz: Int = 44_100): ShortArray {
        val factor = pitchFactor.coerceIn(0.5f, 2.0f)
        if (input.isEmpty() || abs(factor - 1.0f) < 0.01f) return input.copyOf()

        val n = input.size
        val stretchedSize = (n * factor).roundToInt().coerceAtLeast(256)
        val winSize = (sampleRateHz / 22).coerceIn(256, 2048).let { it - (it % 2) }
        val hopAnalysis = (winSize / 4).coerceAtLeast(32)
        val hopSynth = (hopAnalysis * factor).roundToInt().coerceAtLeast(16)

        val timeStretched = FloatArray(stretchedSize)
        val normAcc = FloatArray(stretchedSize)
        val window = FloatArray(winSize) { i ->
            (0.5f * (1f - cos(2.0 * PI * i / (winSize - 1)))).toFloat()
        }

        var inPos = 0
        var outPos = 0
        while (inPos + winSize <= n && outPos + winSize <= stretchedSize) {
            for (k in 0 until winSize) {
                val w = window[k]
                timeStretched[outPos + k] += (input[inPos + k] / 32768f) * w
                normAcc[outPos + k] += w
            }
            inPos += hopAnalysis
            outPos += hopSynth
        }
        // Fallback tail copy if short
        if (outPos == 0) {
            for (i in 0 until minOf(n, stretchedSize)) {
                timeStretched[i] = input[i] / 32768f
                normAcc[i] = 1f
            }
        }
        for (i in 0 until stretchedSize) {
            if (normAcc[i] > 1e-4f) timeStretched[i] /= normAcc[i]
        }

        // Linearly resample back from stretchedSize -> exact original length `n`
        val output = ShortArray(n)
        for (i in 0 until n) {
            val srcIdx = i.toFloat() * (stretchedSize - 1).coerceAtLeast(1) / (n - 1).coerceAtLeast(1)
            val i0 = srcIdx.toInt().coerceIn(0, stretchedSize - 1)
            val i1 = (i0 + 1).coerceIn(0, stretchedSize - 1)
            val frac = srcIdx - i0
            val sample = timeStretched[i0] * (1f - frac) + timeStretched[i1] * frac
            output[i] = (sample.coerceIn(-0.999f, 0.999f) * 32767f)
                .roundToInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
        }
        return output
    }
}

/**
 * Pure-Kotlin non-destructive speech noise-reduction, hum/hiss/wind removal & sound customization DSP chain:
 * 1. Adaptive Wind High-Pass Filter (~90–165 Hz scaled by windReduction)
 * 2. 50/60Hz Hum Notch Biquad Filter (scaled by humReduction)
 * 3. VAD-guided adaptive noise-floor & background-voice attenuator (supports capturedNoiseFloorRms)
 * 4. 3-Band Voice & User Equalizer (Low ~185 Hz, Mid ~2.8 kHz, High ~6.2 kHz)
 * 5. High-frequency Hiss Lowpass Filter (scaled by hissReduction)
 * 6. Soft-knee Compressor, LUFS Normalize, Subtle Algorithmic Reverb, Stereo Pan & Channel Matrix
 */
class SpeechNoiseCleanDsp(
    private val sampleRateHz: Int = 48_000,
    private val channelCount: Int = 1,
    private var spec: AudioEnhancementSpec = AudioEnhancementSpec(),
    private var duckingMultiplier: Float = 1.0f,
    private var bypassNoiseClean: Boolean = false,
    private var clipDurationUs: Long = 0L,
    private var volumeKeyframes: List<com.kimo.core.model.Keyframe> = emptyList()
) {
    private val safeChannels = channelCount.coerceIn(1, 8)
    private var processedFrames: Long = 0L
    private val safeSampleRate = sampleRateHz.coerceIn(8_000, 192_000).toFloat()

    // Stage 1: Adaptive 2nd-Order Butterworth High-Pass De-Reverb / Wind & Room-Boom Filter per channel
    private var hpfB0 = 1f
    private var hpfB1 = 0f
    private var hpfB2 = 0f
    private var hpfA1 = 0f
    private var hpfA2 = 0f
    private val hpfZ1 = FloatArray(safeChannels)
    private val hpfZ2 = FloatArray(safeChannels)

    // Stage 1b: 55Hz Hum Notch Filter per channel
    private var notchB0 = 1f
    private var notchB1 = 0f
    private var notchB2 = 0f
    private var notchA1 = 0f
    private var notchA2 = 0f
    private val notchZ1 = FloatArray(safeChannels)
    private val notchZ2 = FloatArray(safeChannels)

    // Stage 0: Buffering dropout & impulsive click concealment per channel
    private val prevRawPerCh = FloatArray(safeChannels)
    private val lastGoodPerCh = FloatArray(safeChannels)
    private val chEnergyEnv = FloatArray(safeChannels)
    private val zeroDropRunPerCh = IntArray(safeChannels)
    private val recoverRampPerCh = IntArray(safeChannels)

    // Stage 2: Adaptive Noise Floor, Late-Reverb De-Echo & Symmetric Short-Window Speech Envelope (VAD Gate)
    private var noiseFloorInitialized = false
    private var warmupFramesRemaining = 0
    private var noiseFloorRms = spec.capturedNoiseFloorRms ?: 0.0045f
    private var speechEnvelope = 0.0f
    private var fastVoiceEnv = 0.0f
    private var lateEchoEnv = 0.0f
    private var gateGain = 1.0f
    private val envAlpha: Float
    private val fastVoiceAlpha: Float
    private val lateEchoReleaseAlpha: Float
    private val gateAttackAlpha: Float
    private val gateReleaseAlpha: Float

    // Stage 3a: Mid Presence Biquad (~2.8 kHz)
    private var b0 = 1f; private var b1 = 0f; private var b2 = 0f; private var a1 = 0f; private var a2 = 0f
    private val eqZ1 = FloatArray(safeChannels)
    private val eqZ2 = FloatArray(safeChannels)

    // Stage 3b: Low Warmth Shelf (~185 Hz)
    private var lowB0 = 1f; private var lowB1 = 0f; private var lowB2 = 0f; private var lowA1 = 0f; private var lowA2 = 0f
    private val lowZ1 = FloatArray(safeChannels)
    private val lowZ2 = FloatArray(safeChannels)

    // Stage 3c: High Air Shelf (~6.2 kHz)
    private var highB0 = 1f; private var highB1 = 0f; private var highB2 = 0f; private var highA1 = 0f; private var highA2 = 0f
    private val highZ1 = FloatArray(safeChannels)
    private val highZ2 = FloatArray(safeChannels)

    // Stage 3d: De-Hiss gentle 1st-order LPF
    private var hissAlpha = 1f
    private val hissPrevOut = FloatArray(safeChannels)

    // Stage 5: Adaptive Loudness Gain Tracker & Subtle Algorithmic Delay Buffer (Reverb)
    private var loudnessGain = 1.0f
    private val delaySamples = (safeSampleRate * 0.037f).roundToInt().coerceIn(128, 4096)
    private val reverbRing = FloatArray(delaySamples * safeChannels)
    private var reverbCursor = 0

    // Stage 6: Direct On-Device 3-Stem Spectral + Mid-Side Separator (Vocals / Music / Drums)
    private val stemLowAlpha: Float
    private val stemMidHighAlpha: Float
    private val stemHatAlpha: Float
    private val stemLowState = FloatArray(safeChannels)
    private val stemMidHighState = FloatArray(safeChannels)
    private val stemHatState = FloatArray(safeChannels)
    private var stemFastDrumEnv = 0f
    private var stemSlowDrumEnv = 0f

    init {
        envAlpha = (1f / (0.012f * safeSampleRate)).coerceIn(0.0005f, 0.05f)
        fastVoiceAlpha = (1f / (0.004f * safeSampleRate)).coerceIn(0.001f, 0.1f)
        lateEchoReleaseAlpha = (1f / (0.110f * safeSampleRate)).coerceIn(0.0001f, 0.01f)
        gateAttackAlpha = (1f / (0.004f * safeSampleRate)).coerceIn(0.002f, 0.15f)
        gateReleaseAlpha = (1f / (0.032f * safeSampleRate)).coerceIn(0.0005f, 0.04f)
        val dtStem = 1f / safeSampleRate
        stemLowAlpha = (dtStem / (1f / (2f * PI.toFloat() * 210f) + dtStem)).coerceIn(0.001f, 0.5f)
        stemMidHighAlpha = (dtStem / (1f / (2f * PI.toFloat() * 3800f) + dtStem)).coerceIn(0.01f, 0.9f)
        stemHatAlpha = (dtStem / (1f / (2f * PI.toFloat() * 5400f) + dtStem)).coerceIn(0.05f, 0.95f)
        recomputeFilters()
    }

    fun updateSpec(
        newSpec: AudioEnhancementSpec,
        duckingGain: Float = duckingMultiplier,
        bypass: Boolean = bypassNoiseClean,
        newClipDurationUs: Long = clipDurationUs,
        newVolumeKeyframes: List<com.kimo.core.model.Keyframe> = volumeKeyframes
    ) {
        spec = newSpec
        duckingMultiplier = duckingGain.coerceIn(0.15f, 1.0f)
        bypassNoiseClean = bypass
        clipDurationUs = newClipDurationUs.coerceAtLeast(0L)
        volumeKeyframes = newVolumeKeyframes
        newSpec.capturedNoiseFloorRms?.let { captured ->
            noiseFloorRms = captured.coerceIn(0.001f, 0.14f)
            noiseFloorInitialized = true
            warmupFramesRemaining = 0
        }
        recomputeFilters()
    }

    fun reset() {
        prevRawPerCh.fill(0f)
        lastGoodPerCh.fill(0f)
        chEnergyEnv.fill(0f)
        zeroDropRunPerCh.fill(0)
        recoverRampPerCh.fill(0)
        hpfZ1.fill(0f)
        hpfZ2.fill(0f)
        notchZ1.fill(0f)
        notchZ2.fill(0f)
        eqZ1.fill(0f)
        eqZ2.fill(0f)
        lowZ1.fill(0f)
        lowZ2.fill(0f)
        highZ1.fill(0f)
        highZ2.fill(0f)
        hissPrevOut.fill(0f)
        reverbRing.fill(0f)
        reverbCursor = 0
        stemLowState.fill(0f)
        stemMidHighState.fill(0f)
        stemHatState.fill(0f)
        stemFastDrumEnv = 0f
        stemSlowDrumEnv = 0f
        noiseFloorInitialized = spec.capturedNoiseFloorRms != null
        warmupFramesRemaining = 0
        noiseFloorRms = spec.capturedNoiseFloorRms ?: 0.0045f
        speechEnvelope = 0f
        fastVoiceEnv = 0f
        lateEchoEnv = 0f
        gateGain = 1f
        loudnessGain = 1f
        processedFrames = 0L
    }

    private fun recomputeFilters() {
        // 2nd-order Butterworth HPF (85 Hz -> 165 Hz based on windReduction) cuts hollow room boom & wind rumble
        val windCutoff = (85f + spec.windReduction.coerceIn(0f, 1f) * 80f).coerceAtMost(safeSampleRate * 0.15f)
        val omegaH = 2f * PI.toFloat() * windCutoff / safeSampleRate
        val cosH = cos(omegaH)
        val alphaH = sin(omegaH) / (2f * 0.70710677f)
        val a0H = 1f + alphaH
        hpfB0 = ((1f + cosH) * 0.5f) / a0H
        hpfB1 = -(1f + cosH) / a0H
        hpfB2 = ((1f + cosH) * 0.5f) / a0H
        hpfA1 = (-2f * cosH) / a0H
        hpfA2 = (1f - alphaH) / a0H

        val dt = 1f / safeSampleRate

        // 55 Hz AC Hum Notch
        val humAmt = spec.humReduction.coerceIn(0f, 1f)
        if (humAmt <= 0.02f) {
            notchB0 = 1f; notchB1 = 0f; notchB2 = 0f; notchA1 = 0f; notchA2 = 0f
        } else {
            val fc = 55f.coerceAtMost(safeSampleRate * 0.1f)
            val omega = 2f * PI.toFloat() * fc / safeSampleRate
            val sinW = sin(omega)
            val cosW = cos(omega)
            val q = (3.5f - 2.2f * humAmt).coerceIn(0.8f, 4f)
            val alpha = sinW / (2f * q)
            val gainDip = 1f - humAmt * 0.88f
            val a0 = 1f + alpha
            notchB0 = (1f + alpha * gainDip) / a0
            notchB1 = (-2f * cosW) / a0
            notchB2 = (1f - alpha * gainDip) / a0
            notchA1 = (-2f * cosW) / a0
            notchA2 = (1f - alpha) / a0
        }

        // Hiss reduction gentle 1st-order LPF (18 kHz -> 5.5 kHz as hissReduction increases)
        val hiss = spec.hissReduction.coerceIn(0f, 1f)
        hissAlpha = if (hiss <= 0.03f) {
            1f
        } else {
            val cutoff = (17_500f - hiss * 11_800f).coerceIn(3_500f, safeSampleRate * 0.45f)
            val rcH = 1f / (2f * PI.toFloat() * cutoff)
            (dt / (rcH + dt)).coerceIn(0.15f, 1f)
        }

        recomputeAllEq()
    }

    private fun recomputeAllEq() {
        val gainDb = (spec.voiceClarityBoost.coerceIn(0f, 1f) * 4.5f) + spec.voiceProfile.midPresenceDb + spec.eqMidDb.coerceIn(-12f, 12f)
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

        val lowDb = spec.voiceProfile.lowShelfDb + spec.eqLowDb.coerceIn(-12f, 12f)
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

        val highDb = spec.voiceProfile.highAirDb + spec.eqHighDb.coerceIn(-12f, 12f)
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

    fun processInterleavedInPlace(buffer: FloatArray, sampleCount: Int = buffer.size) {
        val count = sampleCount.coerceIn(0, buffer.size)
        if (count == 0) return

        val totalFrames = count / safeChannels
        if (totalFrames == 0) return

        val muted = spec.muted
        val outputVolume = spec.volume.coerceIn(0f, 2f) * duckingMultiplier
        val runClean = spec.noiseCleanEnabled && !bypassNoiseClean
        val runWindHpf = !bypassNoiseClean && (runClean || spec.windReduction > 0.05f)
        val runHumNotch = !bypassNoiseClean && ((runClean && spec.humReduction > 0.02f) || spec.humReduction > 0.05f)
        val runHissLpf = !bypassNoiseClean && ((runClean && hissAlpha < 0.999f) || (spec.hissReduction > 0.05f && hissAlpha < 0.999f))
        val hasUserEq = abs(spec.eqLowDb) > 0.1f || abs(spec.eqMidDb) > 0.1f || abs(spec.eqHighDb) > 0.1f || spec.voiceClarityBoost > 0.02f
        val applyVoiceEq = !bypassNoiseClean && (runClean || hasUserEq || spec.voiceProfile != VoiceCharacterPreset.NATURAL)
        val runNormalize = !bypassNoiseClean && spec.normalizeEnabled
        val wetReverb = if (bypassNoiseClean) 0f else spec.reverbWetMix.coerceIn(0f, 0.75f)
        val compAmt = if (bypassNoiseClean) 0f else spec.compressionAmount.coerceIn(0f, 1f)
        val runStems = !bypassNoiseClean && spec.stemSeparationEnabled
        val stemVocalGain = spec.stemVocalGain.coerceIn(0f, 1.5f)
        val stemMusicGain = spec.stemMusicGain.coerceIn(0f, 1.5f)
        val stemDrumsGain = spec.stemDrumsGain.coerceIn(0f, 1.5f)

        if (muted || outputVolume <= 0.0001f) {
            for (i in 0 until count) buffer[i] = 0f
            return
        }

        val suppression = spec.suppressionStrength.coerceIn(0f, 1f)
        val voiceIso = spec.voiceIsolationLevel.coerceIn(0f, 1f)
        val deReverb = spec.deReverbStrength.coerceIn(0f, 1f)
        val deClickSmooth = runClean && spec.deClickSmoothEnabled
        val minGateAttenuation = (1f - (0.62f * suppression + 0.35f * voiceIso)).coerceIn(0.02f, 0.92f)
        val targetRms = dbToLinear(spec.loudnessTargetLufs.coerceIn(-24f, -10f))
        val manualFloorLocked = !spec.denoiseModeAuto && spec.capturedNoiseFloorRms != null

        val pan = spec.pan.coerceIn(-1f, 1f)
        val leftPanGain = (1f - pan).coerceIn(0f, 1.4f)
        val rightPanGain = (1f + pan).coerceIn(0f, 1.4f)
        val hasFadeOrVolumeKeyframes = (clipDurationUs > 0L && (spec.fadeInUs > 10_000L || spec.fadeOutUs > 10_000L || volumeKeyframes.isNotEmpty())) ||
            spec.fadeInUs > 10_000L

        for (frame in 0 until totalFrames) {
            val frameEnvelopeGain = if (hasFadeOrVolumeKeyframes) {
                val frameUs = (processedFrames * 1_000_000L) / safeSampleRate.toLong().coerceAtLeast(8_000L)
                var fg = 1f
                if (spec.fadeInUs > 10_000L && frameUs < spec.fadeInUs) {
                    fg *= (frameUs.toFloat() / spec.fadeInUs.toFloat()).coerceIn(0f, 1f)
                }
                if (clipDurationUs > 0L && spec.fadeOutUs > 10_000L) {
                    val rem = clipDurationUs - frameUs
                    if (rem < spec.fadeOutUs) {
                        fg *= (rem.toFloat() / spec.fadeOutUs.toFloat()).coerceIn(0f, 1f)
                    }
                }
                if (volumeKeyframes.isNotEmpty()) {
                    val kfGain = com.kimo.core.motion.MotionCurveEvaluator.evaluateProperty(
                        keyframes = volumeKeyframes,
                        property = com.kimo.core.model.KeyframeProperty.VOLUME,
                        timeOffsetUs = frameUs,
                        defaultValue = spec.volume
                    )
                    val baseVol = spec.volume.coerceAtLeast(0.001f)
                    fg *= (kfGain / baseVol).coerceIn(0f, 2.5f)
                }
                fg
            } else {
                1f
            }
            processedFrames++
            val baseIdx = frame * safeChannels

            var monoAbsSum = 0f
            for (ch in 0 until safeChannels) {
                var raw = sanitize(buffer[baseIdx + ch])
                if (deClickSmooth) {
                    val absRaw = abs(raw)
                    if (chEnergyEnv[ch] > 0.012f && absRaw < 1.2e-4f) {
                        zeroDropRunPerCh[ch]++
                        if (zeroDropRunPerCh[ch] in 2..160) {
                            lastGoodPerCh[ch] *= 0.94f
                            raw = lastGoodPerCh[ch]
                            recoverRampPerCh[ch] = 16
                        } else {
                            chEnergyEnv[ch] *= 0.95f
                        }
                    } else {
                        if (zeroDropRunPerCh[ch] in 2..160 && recoverRampPerCh[ch] > 0) {
                            val mix = 1f - (recoverRampPerCh[ch] / 16f)
                            raw = lastGoodPerCh[ch] * (1f - mix) + raw * mix
                            recoverRampPerCh[ch]--
                        } else if (abs(raw - prevRawPerCh[ch]) > 0.55f && chEnergyEnv[ch] < 0.08f) {
                            raw = prevRawPerCh[ch] * 0.85f + raw * 0.15f
                        }
                        zeroDropRunPerCh[ch] = 0
                        chEnergyEnv[ch] = chEnergyEnv[ch] * 0.992f + absRaw * 0.008f
                        lastGoodPerCh[ch] = raw
                    }
                    prevRawPerCh[ch] = raw
                }
                if (runWindHpf) {
                    // Stage 1: 2nd-order Butterworth De-Reverb / Wind & Room-Boom HPF
                    val hOut = hpfB0 * raw + hpfZ1[ch]
                    hpfZ1[ch] = hpfB1 * raw - hpfA1 * hOut + hpfZ2[ch]
                    hpfZ2[ch] = hpfB2 * raw - hpfA2 * hOut
                    raw = hOut
                }
                if (runHumNotch) {
                    // Stage 1b: Hum Notch
                    val nOut = notchB0 * raw + notchZ1[ch]
                    notchZ1[ch] = notchB1 * raw - notchA1 * nOut + notchZ2[ch]
                    notchZ2[ch] = notchB2 * raw - notchA2 * nOut
                    raw = nOut
                }
                buffer[baseIdx + ch] = raw
                monoAbsSum += abs(raw)
            }

            val monoLevel = monoAbsSum / safeChannels

            if (runClean || runNormalize) {
                if (!noiseFloorInitialized) {
                    speechEnvelope = monoLevel.coerceAtLeast(0.002f)
                    fastVoiceEnv = monoLevel
                    lateEchoEnv = monoLevel
                    noiseFloorRms = spec.capturedNoiseFloorRms ?: speechEnvelope.coerceIn(0.002f, 0.10f)
                    noiseFloorInitialized = true
                    warmupFramesRemaining = if (spec.capturedNoiseFloorRms != null) {
                        0
                    } else {
                        (safeSampleRate * 0.045f).roundToInt().coerceIn(256, 4096)
                    }
                } else {
                    speechEnvelope += envAlpha * (monoLevel - speechEnvelope)
                    fastVoiceEnv += fastVoiceAlpha * (monoLevel - fastVoiceEnv)
                    val echoAlpha = if (monoLevel > lateEchoEnv) envAlpha * 0.55f else lateEchoReleaseAlpha
                    lateEchoEnv += echoAlpha * (monoLevel - lateEchoEnv)
                }
            }

            if (runClean) {
                if (!manualFloorLocked) {
                    if (warmupFramesRemaining > 0) {
                        warmupFramesRemaining--
                        if (speechEnvelope < 0.11f) {
                            val warmupCoeff = (envAlpha * 2.5f).coerceIn(0.008f, 0.08f)
                            noiseFloorRms = (noiseFloorRms + warmupCoeff * (speechEnvelope.coerceAtMost(0.10f) - noiseFloorRms))
                                .coerceIn(0.001f, 0.14f)
                        }
                    } else {
                        val floorCoeff = when {
                            speechEnvelope < noiseFloorRms -> (envAlpha * 1.6f).coerceAtMost(0.07f)
                            speechEnvelope < noiseFloorRms * 1.9f -> (envAlpha * 0.65f).coerceAtMost(0.03f)
                            else -> 0.000012f
                        }
                        noiseFloorRms = (noiseFloorRms + floorCoeff * (speechEnvelope - noiseFloorRms))
                            .coerceIn(0.001f, 0.14f)
                    }
                }

                val threshold = noiseFloorRms * (1.85f + 2.05f * voiceIso)
                val snrRatio = (speechEnvelope / threshold.coerceAtLeast(0.0005f))
                val baseGate = when {
                    snrRatio >= 1.35f -> 1.0f
                    snrRatio <= 0.65f -> minGateAttenuation
                    else -> {
                        val t = ((snrRatio - 0.65f) / 0.70f).coerceIn(0f, 1f)
                        val smooth = t * t * (3f - 2f * t)
                        minGateAttenuation + (1f - minGateAttenuation) * smooth
                    }
                }
                // Time-domain De-Echo / De-Reverb clamp during hollow room decay tails
                val echoAttenuation = if (deReverb > 0.05f && lateEchoEnv > noiseFloorRms * 1.8f && fastVoiceEnv < lateEchoEnv * 0.85f) {
                    val tailFraction = ((lateEchoEnv - fastVoiceEnv) / lateEchoEnv.coerceAtLeast(1e-4f)).coerceIn(0f, 1f)
                    (1f - deReverb * 0.72f * tailFraction).coerceIn(0.24f, 1f)
                } else {
                    1.0f
                }
                val targetGate = (baseGate * echoAttenuation).coerceIn(minGateAttenuation, 1.0f)
                val gateSpeed = if (targetGate > gateGain) gateAttackAlpha else gateReleaseAlpha
                gateGain += gateSpeed * (targetGate - gateGain)

                if (runNormalize && targetGate > 0.78f && speechEnvelope > 0.015f) {
                    val desired = (targetRms / speechEnvelope.coerceAtLeast(0.015f)).coerceIn(0.85f, 2.2f)
                    loudnessGain += 0.0004f * (desired - loudnessGain)
                } else if (!runNormalize) {
                    loudnessGain = 1.0f
                }
            } else {
                gateGain = 1.0f
                if (runNormalize && speechEnvelope > 0.015f) {
                    val desired = (targetRms / speechEnvelope.coerceAtLeast(0.015f)).coerceIn(0.85f, 2.2f)
                    loudnessGain += 0.0004f * (desired - loudnessGain)
                } else if (!runNormalize) {
                    loudnessGain = 1.0f
                }
            }

            for (ch in 0 until safeChannels) {
                var s = buffer[baseIdx + ch]
                if (runClean) s *= gateGain

                if (applyVoiceEq) {
                    val lOut = lowB0 * s + lowZ1[ch]
                    lowZ1[ch] = lowB1 * s - lowA1 * lOut + lowZ2[ch]
                    lowZ2[ch] = lowB2 * s - lowA2 * lOut
                    s = lOut

                    val eqOut = b0 * s + eqZ1[ch]
                    eqZ1[ch] = b1 * s - a1 * eqOut + eqZ2[ch]
                    eqZ2[ch] = b2 * s - a2 * eqOut
                    s = eqOut

                    val hOut = highB0 * s + highZ1[ch]
                    highZ1[ch] = highB1 * s - highA1 * hOut + highZ2[ch]
                    highZ2[ch] = highB2 * s - highA2 * hOut
                    s = hOut
                }

                if (runHissLpf) {
                    val lp = hissPrevOut[ch] + hissAlpha * (s - hissPrevOut[ch])
                    hissPrevOut[ch] = lp
                    s = lp
                }

                if (runClean || runNormalize || compAmt > 0.02f) {
                    val compIn = s * loudnessGain
                    if (runClean || compAmt > 0.02f) {
                        val absIn = abs(compIn)
                        val thresholdComp = (0.72f - compAmt * 0.32f).coerceIn(0.32f, 0.75f)
                        val slope = 1.0f + compAmt * 3.0f
                        s = if (absIn > thresholdComp) {
                            val excess = absIn - thresholdComp
                            val shaped = thresholdComp + (excess / (1f + excess * slope))
                            if (compIn >= 0f) shaped else -shaped
                        } else {
                            compIn
                        }
                    } else {
                        s = compIn
                    }
                }

                if (wetReverb > 0.01f) {
                    val ringIdx = reverbCursor * safeChannels + ch
                    val delayed = reverbRing[ringIdx]
                    reverbRing[ringIdx] = (s + delayed * 0.42f).coerceIn(-0.98f, 0.98f)
                    s = s * (1f - wetReverb * 0.45f) + delayed * wetReverb
                }

                val limited = tanh((s * outputVolume * frameEnvelopeGain).toDouble()).toFloat()
                buffer[baseIdx + ch] = sanitize(limited).coerceIn(-0.999f, 0.999f)
            }

            if (runStems) {
                if (safeChannels >= 2) {
                    val lIn = buffer[baseIdx]
                    val rIn = buffer[baseIdx + 1]
                    val mid = (lIn + rIn) * 0.5f
                    val side = (lIn - rIn) * 0.5f

                    // Band-split Mid (center-panned vocals + kick/snare) & Side (stereo music bed)
                    val lowM = stemLowState[0] + stemLowAlpha * (mid - stemLowState[0])
                    stemLowState[0] = lowM
                    val midHighM = stemMidHighState[0] + stemMidHighAlpha * (mid - stemMidHighState[0])
                    stemMidHighState[0] = midHighM
                    val vocalBandM = midHighM - lowM
                    val hatM = mid - (stemHatState[0] + stemHatAlpha * (mid - stemHatState[0])).also {
                        stemHatState[0] = it
                    }

                    // Transient drum detector for kick/snare/hi-hat separation
                    val percEnergy = abs(lowM) + abs(hatM) * 0.65f
                    stemFastDrumEnv += 0.06f * (percEnergy - stemFastDrumEnv)
                    stemSlowDrumEnv += 0.003f * (percEnergy - stemSlowDrumEnv)
                    val transientMask = ((stemFastDrumEnv - stemSlowDrumEnv * 1.15f) / (stemFastDrumEnv + 0.015f)).coerceIn(0f, 1f)

                    val drumMid = lowM * (0.72f + 0.28f * transientMask) + hatM * (0.45f + 0.55f * transientMask)
                    val vocalMid = vocalBandM * (1f - transientMask * 0.25f)
                    val musicMid = mid - drumMid - vocalMid

                    val outMid = vocalMid * stemVocalGain + drumMid * stemDrumsGain + musicMid * stemMusicGain
                    val outSide = side * stemMusicGain + (side * 0.15f * transientMask) * (stemDrumsGain - stemMusicGain)

                    buffer[baseIdx] = sanitize(tanh((outMid + outSide).toDouble()).toFloat()).coerceIn(-0.999f, 0.999f)
                    buffer[baseIdx + 1] = sanitize(tanh((outMid - outSide).toDouble()).toFloat()).coerceIn(-0.999f, 0.999f)
                } else {
                    val x = buffer[baseIdx]
                    val low = stemLowState[0] + stemLowAlpha * (x - stemLowState[0])
                    stemLowState[0] = low
                    val midHigh = stemMidHighState[0] + stemMidHighAlpha * (x - stemMidHighState[0])
                    stemMidHighState[0] = midHigh
                    val vocalBand = midHigh - low
                    val hat = x - (stemHatState[0] + stemHatAlpha * (x - stemHatState[0])).also {
                        stemHatState[0] = it
                    }
                    val percEnergy = abs(low) + abs(hat) * 0.65f
                    stemFastDrumEnv += 0.06f * (percEnergy - stemFastDrumEnv)
                    stemSlowDrumEnv += 0.003f * (percEnergy - stemSlowDrumEnv)
                    val transientMask = ((stemFastDrumEnv - stemSlowDrumEnv * 1.15f) / (stemFastDrumEnv + 0.015f)).coerceIn(0f, 1f)

                    val drums = low * (0.72f + 0.28f * transientMask) + hat * (0.45f + 0.55f * transientMask)
                    val vocals = vocalBand * (1f - transientMask * 0.25f)
                    val music = x - drums - vocals
                    val mixed = vocals * stemVocalGain + drums * stemDrumsGain + music * stemMusicGain
                    buffer[baseIdx] = sanitize(tanh(mixed.toDouble()).toFloat()).coerceIn(-0.999f, 0.999f)
                }
            }

            if (safeChannels >= 2) {
                var l = buffer[baseIdx]
                var r = buffer[baseIdx + 1]
                when (spec.channelMode) {
                    AudioChannelMode.STEREO -> Unit
                    AudioChannelMode.MONO -> {
                        val mid = (l + r) * 0.5f
                        l = mid; r = mid
                    }
                    AudioChannelMode.LEFT_ONLY -> r = l
                    AudioChannelMode.RIGHT_ONLY -> l = r
                }
                buffer[baseIdx] = (l * leftPanGain).coerceIn(-0.999f, 0.999f)
                buffer[baseIdx + 1] = (r * rightPanGain).coerceIn(-0.999f, 0.999f)
            }

            if (wetReverb > 0.01f) {
                reverbCursor = (reverbCursor + 1) % delaySamples
            }
        }
    }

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

        fun buildPreviewWaveformComparison(
            spec: AudioEnhancementSpec,
            barCount: Int = 28
        ): WaveformComparison {
            val sampleRate = 16_000
            val totalSamples = sampleRate * 2
            val raw = FloatArray(totalSamples)
            var rng = 0x51A7BEEFL
            for (i in 0 until totalSamples) {
                rng = (rng * 1664525L + 1013904223L) and 0xFFFFFFFFL
                val white = ((rng.toFloat() / 0xFFFFFFFFL.toFloat()) * 2f - 1f) * 0.09f
                val rumble = sin(2.0 * PI * 55.0 * i / sampleRate).toFloat() * 0.06f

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
