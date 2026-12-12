package com.kimo.core.audio

import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure-Kotlin real-time Causal STFT Spectral Voice Isolation & Noise Cancellation DSP Engine.
 *
 * Implements the 4-stage broadcast / mobile voice-isolation pipeline in software with ~5.3 ms hop
 * latency (512-sample FFT / 256-sample hop @ 48 kHz) and zero per-frame heap allocations:
 * 1. 2nd-order 80 Hz Butterworth High-Pass Filter eliminating wind rumble & handling vibration.
 * 2. 50%-overlap Sine-Windowed Causal STFT (exact power-complementary COLA: sin² + cos² = 1).
 * 3. 20-Band Bark-Scale Minimum-Statistics Noise Floor Estimator + Decision-Directed Ideal Ratio
 *    Mask (IRM) `G(f) ∈ [minGain, 1.0]` preserving speech harmonics & formants (140 Hz – 4.2 kHz).
 * 4. Phase-preserving complex spectrum scaling, Radix-2 Cooley-Tukey IFFT, and Overlap-Add (OLA).
 */
class SpectralVoiceIsolationEngine(
    sampleRateHz: Int = 48_000,
    initialAttenuationLimitDb: Float = 36f,
    initialDeReverbStrength: Float = 0.65f,
    initialDeClickSmoothEnabled: Boolean = true
) {
    companion object {
        const val FFT_SIZE = 512
        const val HOP_SIZE = 256
        private const val HALF_BINS = FFT_SIZE / 2 + 1 // 257 positive bins (DC..Nyquist)
        private const val NUM_BARK_BANDS = 20
        private const val EPS = 1e-10f
    }

    private val safeSampleRate = sampleRateHz.coerceIn(16_000, 96_000).toFloat()

    @Volatile
    private var attenuationLimitDb: Float = initialAttenuationLimitDb.coerceIn(6f, 48f)

    @Volatile
    private var deReverbStrength: Float = initialDeReverbStrength.coerceIn(0f, 1f)

    @Volatile
    private var deClickSmoothEnabled: Boolean = initialDeClickSmoothEnabled

    // Pre-computed sine analysis/synthesis window (exact COLA for 50% overlap)
    private val window = FloatArray(FFT_SIZE) { n ->
        sin(PI * (n + 0.5) / FFT_SIZE).toFloat()
    }

    // Pre-computed Radix-2 FFT tables (bit-reversal + twiddle factors)
    private val bitRev = IntArray(FFT_SIZE)
    private val twiddleCos = FloatArray(FFT_SIZE / 2)
    private val twiddleSin = FloatArray(FFT_SIZE / 2)

    // Pre-computed 20 Bark band bin boundaries [startBin..endBinExclusive)
    private val bandStart = IntArray(NUM_BARK_BANDS)
    private val bandEnd = IntArray(NUM_BARK_BANDS)
    private val bandCenterBin = FloatArray(NUM_BARK_BANDS)
    private val bandIsVocalFormant = BooleanArray(NUM_BARK_BANDS)

    // Stage 1: 80 Hz 2nd-order Butterworth High-Pass Filter state
    private val hpfB0: Float
    private val hpfB1: Float
    private val hpfB2: Float
    private val hpfA1: Float
    private val hpfA2: Float
    private var hpfZ1 = 0f
    private var hpfZ2 = 0f

    // Pre-allocated STFT framing & FFT working buffers (zero allocations on audio thread)
    private val inputRing = FloatArray(FFT_SIZE)
    private val overlapTail = FloatArray(HOP_SIZE)
    private val outputFifo = FloatArray(HOP_SIZE)
    private var hopFillCount = 0
    private var outputReadIdx = HOP_SIZE // empty until first hop completes

    private val fftRe = FloatArray(FFT_SIZE)
    private val fftIm = FloatArray(FFT_SIZE)
    private val binPower = FloatArray(HALF_BINS)
    private val binGain = FloatArray(HALF_BINS) { 1f }

    // Per-band noise tracker, late-reverb echo tracker & Decision-Directed Ideal Ratio Mask state
    private val bandPower = FloatArray(NUM_BARK_BANDS)
    private val prevBandPower = FloatArray(NUM_BARK_BANDS)
    private val echoTailPower = FloatArray(NUM_BARK_BANDS)
    private val noiseFloor = FloatArray(NUM_BARK_BANDS) { 1e-6f }
    private val prevBandGain = FloatArray(NUM_BARK_BANDS) { 1f }
    private val prevPostSnr = FloatArray(NUM_BARK_BANDS) { 1f }
    private val bandGain = FloatArray(NUM_BARK_BANDS) { 1f }
    private var framesProcessed = 0
    private var speechHangoverFrames = 0

    // Buffer-dropout & click concealment state
    private var dropoutEnergyEnv = 0f
    private var lastValidSample = 0f
    private var prevRawSample = 0f
    private var zeroDropoutCount = 0
    private var dropoutRecoverySamples = 0

    init {
        // Bit-reversal table for N = 512 (log2N = 9)
        val log2N = 9
        for (i in 0 until FFT_SIZE) {
            var rev = 0
            var x = i
            for (b in 0 until log2N) {
                rev = (rev shl 1) or (x and 1)
                x = x ushr 1
            }
            bitRev[i] = rev
        }
        for (k in 0 until FFT_SIZE / 2) {
            val angle = -2.0 * PI * k / FFT_SIZE
            twiddleCos[k] = cos(angle).toFloat()
            twiddleSin[k] = sin(angle).toFloat()
        }

        // 80 Hz Butterworth HPF coefficients
        val cutoffHz = 80f.coerceAtMost(safeSampleRate * 0.12f)
        val omega = 2f * PI.toFloat() * cutoffHz / safeSampleRate
        val cosW = cos(omega)
        val alpha = sin(omega) / (2f * 0.70710677f)
        val a0 = 1f + alpha
        hpfB0 = ((1f + cosW) * 0.5f) / a0
        hpfB1 = -(1f + cosW) / a0
        hpfB2 = ((1f + cosW) * 0.5f) / a0
        hpfA1 = (-2f * cosW) / a0
        hpfA2 = (1f - alpha) / a0

        // Partition 0..Nyquist into 20 perceptual Bark-spaced bands
        val nyquist = safeSampleRate * 0.5f
        val maxBark = hzToBark(nyquist)
        var prevEnd = 1
        for (b in 0 until NUM_BARK_BANDS) {
            val barkHi = maxBark * (b + 1).toFloat() / NUM_BARK_BANDS.toFloat()
            val hzHi = barkToHz(barkHi)
            val rawEnd = ((hzHi / nyquist) * (HALF_BINS - 1)).roundToInt()
            val end = if (b == NUM_BARK_BANDS - 1) {
                HALF_BINS
            } else {
                rawEnd.coerceIn(prevEnd + 1, HALF_BINS - (NUM_BARK_BANDS - 1 - b))
            }
            bandStart[b] = prevEnd
            bandEnd[b] = end
            bandCenterBin[b] = (prevEnd + end - 1) * 0.5f
            val centerHz = (bandCenterBin[b] / (HALF_BINS - 1)) * nyquist
            bandIsVocalFormant[b] = centerHz in 140f..4_200f
            prevEnd = end
        }
    }

    fun setAttenuationLimitDb(attenuationDb: Float) {
        attenuationLimitDb = attenuationDb.coerceIn(6f, 48f)
    }

    fun setDeReverbStrength(strength: Float) {
        deReverbStrength = strength.coerceIn(0f, 1f)
    }

    fun setDeClickSmoothEnabled(enabled: Boolean) {
        deClickSmoothEnabled = enabled
    }

    fun reset() {
        hpfZ1 = 0f
        hpfZ2 = 0f
        inputRing.fill(0f)
        overlapTail.fill(0f)
        outputFifo.fill(0f)
        hopFillCount = 0
        outputReadIdx = HOP_SIZE
        binGain.fill(1f)
        bandPower.fill(0f)
        prevBandPower.fill(0f)
        echoTailPower.fill(0f)
        noiseFloor.fill(1e-6f)
        prevBandGain.fill(1f)
        prevPostSnr.fill(1f)
        bandGain.fill(1f)
        framesProcessed = 0
        speechHangoverFrames = 0
        dropoutEnergyEnv = 0f
        lastValidSample = 0f
        prevRawSample = 0f
        zeroDropoutCount = 0
        dropoutRecoverySamples = 0
    }

    /**
     * Processes a mono 16-bit little-endian PCM [ByteBuffer] in place (between current position
     * and limit), preserving the buffer's position & limit ready for downstream consumption.
     */
    fun processPcm16BufferInPlace(buffer: ByteBuffer) {
        val startPos = buffer.position()
        val endLimit = buffer.limit()
        val sampleCount = (endLimit - startPos) / 2
        if (sampleCount <= 0) return

        for (i in 0 until sampleCount) {
            val byteIdx = startPos + i * 2
            val rawSample = buffer.getShort(byteIdx) / 32768f
            val cleanSample = processSample(rawSample)
            val pcm = (cleanSample.coerceIn(-0.9995f, 0.9995f) * 32767f)
                .roundToInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
            buffer.putShort(byteIdx, pcm)
        }
    }

    /**
     * Processes a mono normalized float array (`-1f..1f`) in place.
     */
    fun processFloatInPlace(samples: FloatArray) {
        for (i in samples.indices) {
            samples[i] = processSample(samples[i])
        }
    }

    /**
     * Processes a single mono sample through the 80 Hz HPF and causal STFT Overlap-Add pipeline.
     * Introduces exactly [HOP_SIZE] samples (5.33 ms @ 48 kHz) of deterministic algorithmic latency.
     */
    fun processSample(inputSample: Float): Float {
        var cleanInput = if (inputSample.isFinite()) inputSample.coerceIn(-1f, 1f) else 0f

        // Stage 0: Buffering dropout & impulsive click concealment
        if (deClickSmoothEnabled) {
            val absIn = kotlin.math.abs(cleanInput)
            if (dropoutEnergyEnv > 0.012f && absIn < 1.2e-4f) {
                zeroDropoutCount++
                if (zeroDropoutCount in 2..160) {
                    // Gently decay held sample rather than dropping to dead digital zero (kills buffer clicks)
                    lastValidSample *= 0.94f
                    cleanInput = lastValidSample
                    dropoutRecoverySamples = 16
                } else {
                    dropoutEnergyEnv *= 0.95f
                }
            } else {
                if (zeroDropoutCount in 2..160 && dropoutRecoverySamples > 0) {
                    // Cross-fade smoothly back to live stream when buffered packet resumes
                    val mix = 1f - (dropoutRecoverySamples / 16f)
                    cleanInput = lastValidSample * (1f - mix) + cleanInput * mix
                    dropoutRecoverySamples--
                } else if (kotlin.math.abs(cleanInput - prevRawSample) > 0.55f && dropoutEnergyEnv < 0.08f) {
                    // Suppress isolated digital glitch / pop impulse
                    cleanInput = prevRawSample * 0.85f + cleanInput * 0.15f
                }
                zeroDropoutCount = 0
                dropoutEnergyEnv = dropoutEnergyEnv * 0.992f + absIn * 0.008f
                lastValidSample = cleanInput
            }
            prevRawSample = cleanInput
        }

        // Stage 1: 80 Hz Butterworth High-Pass Filter (Direct Form II Transposed)
        val filtered = hpfB0 * cleanInput + hpfZ1
        hpfZ1 = hpfB1 * cleanInput - hpfA1 * filtered + hpfZ2
        hpfZ2 = hpfB2 * cleanInput - hpfA2 * filtered

        // Shift into second half of 512-sample analysis ring as current hop accumulates
        inputRing[HOP_SIZE + hopFillCount] = filtered
        val out = if (outputReadIdx < HOP_SIZE) {
            outputFifo[outputReadIdx++]
        } else {
            0f
        }

        hopFillCount++
        if (hopFillCount == HOP_SIZE) {
            processStftFrame()
            // Slide second half -> first half for next 50% overlap frame
            System.arraycopy(inputRing, HOP_SIZE, inputRing, 0, HOP_SIZE)
            hopFillCount = 0
            outputReadIdx = 0
        }
        return out
    }

    private fun processStftFrame() {
        // Stage 2: Windowed Analysis + Forward Radix-2 FFT
        for (n in 0 until FFT_SIZE) {
            fftRe[n] = inputRing[n] * window[n]
            fftIm[n] = 0f
        }
        fftInPlace(fftRe, fftIm, inverse = false)

        // Compute bin magnitude-squared power spectrum
        for (k in 0 until HALF_BINS) {
            val re = fftRe[k]
            val im = fftIm[k]
            binPower[k] = re * re + im * im
        }

        // Stage 3: 20-Band Bark Spectral Analysis + Minimum-Statistics Noise Floor + IRM
        var vocalSpeechScoreSum = 0f
        var vocalBandCount = 0
        for (b in 0 until NUM_BARK_BANDS) {
            var sum = 0f
            val s = bandStart[b]
            val e = bandEnd[b]
            var peakBin = 0f
            for (k in s until e) {
                val p = binPower[k]
                sum += p
                if (p > peakBin) peakBin = p
            }
            val count = (e - s).coerceAtLeast(1)
            val meanP = sum / count
            bandPower[b] = meanP
            val peakiness = (peakBin / max(meanP, EPS)).coerceIn(1f, 8f)

            if (framesProcessed < 6) {
                // Rapid initial noise floor lock while preventing loud harmonic speech burst overshoot
                val isStrongNarrowVocalBand = bandIsVocalFormant[b] && count <= 2 && meanP > 250f
                val cappedStartP = if (bandIsVocalFormant[b] && (peakiness > 2.2f || isStrongNarrowVocalBand)) {
                    min(meanP * 0.12f, 150f)
                } else {
                    meanP
                }
                noiseFloor[b] = if (framesProcessed == 0) {
                    max(cappedStartP, 1e-7f)
                } else {
                    min(noiseFloor[b] * 0.72f + cappedStartP * 0.28f, max(cappedStartP * 1.15f, 1e-7f))
                }
            } else {
                val nf = max(noiseFloor[b], EPS)
                val postSnr = meanP / nf
                // Spectral peakiness (harmonicity): voiced speech concentrates energy in harmonic peaks
                val likelySpeech = postSnr > 2.4f && (bandIsVocalFormant[b] && (peakiness > 1.75f || count <= 2) || postSnr > 4.5f)
                if (meanP < nf) {
                    // Fast downward tracking when noise drops
                    noiseFloor[b] = nf * 0.74f + meanP * 0.26f
                } else if (!likelySpeech) {
                    // Slow upward adaptation on stationary noise (fans, hum, hiss)
                    val adaptRate = if (postSnr < 1.65f) 0.045f else 0.008f
                    noiseFloor[b] = nf * (1f - adaptRate) + meanP * adaptRate
                } else {
                    // Freeze noise floor nearly still during active speech
                    noiseFloor[b] = nf * 0.9985f + meanP * 0.0015f
                }
                if (bandIsVocalFormant[b]) {
                    vocalSpeechScoreSum += ((postSnr - 1.2f) / 3.5f).coerceIn(0f, 1f)
                    vocalBandCount++
                }
            }
        }

        val globalSpeechProb = if (vocalBandCount > 0) {
            (vocalSpeechScoreSum / vocalBandCount).coerceIn(0f, 1f)
        } else {
            0f
        }
        if (globalSpeechProb > 0.25f) {
            speechHangoverFrames = 10
        } else if (speechHangoverFrames > 0) {
            speechHangoverFrames--
        }

        // Convert attenuationLimitDb (6..48 dB) -> deep noise floor gain & spectral suppression aggressiveness
        val minGain = 10.0.pow(-attenuationLimitDb.toDouble() / 20.0).toFloat().coerceIn(0.002f, 0.5f)
        val strengthNorm = ((attenuationLimitDb - 10f) / 36f).coerceIn(0f, 1f)
        val overSubtractionBeta = 1.15f + strengthNorm * 2.10f
        val deReverbAmt = deReverbStrength.coerceIn(0f, 1f)
        val alphaDD = 0.86f
        val postClampFactor = if (globalSpeechProb < 0.16f && speechHangoverFrames == 0) 0.42f else 1.0f

        for (b in 0 until NUM_BARK_BANDS) {
            val nf = max(noiseFloor[b], EPS)
            // Track exponentially smoothed late-reverb room tail from prior frames
            val prevP = prevBandPower[b]
            echoTailPower[b] = echoTailPower[b] * 0.78f + prevP * 0.22f
            prevBandPower[b] = bandPower[b]

            // Estimate residual echo/reverb leakage inside decaying tails (preserve sharp speech onsets)
            val isEchoDecay = bandPower[b] < echoTailPower[b] * 0.72f
            val reverbResidual = if (deReverbAmt > 0.05f && isEchoDecay) {
                echoTailPower[b] * (0.24f + 0.56f * deReverbAmt)
            } else {
                0f
            }
            val effectiveInterference = nf + reverbResidual

            val gamma = (bandPower[b] / max(effectiveInterference, EPS)).coerceIn(0.04f, 200f)
            val prevG = prevBandGain[b]
            // Ephraim-Malah decision-directed a priori SNR estimate
            val xi = (alphaDD * (prevG * prevG * prevPostSnr[b]) +
                (1f - alphaDD) * max(gamma - 1f, 0f)).coerceAtLeast(0f)

            // Strong vocal formant preservation vs aggressive out-of-band / echo suppression
            val bandBeta = when {
                bandIsVocalFormant[b] -> overSubtractionBeta * (1.0f - 0.30f * globalSpeechProb)
                b <= 1 -> overSubtractionBeta * 1.65f // extra rumble & room-boom suppression
                else -> overSubtractionBeta * (1.35f - 0.22f * globalSpeechProb) // high hiss & chatter cut
            }

            // Smooth Ideal Ratio Mask (Wiener/IRM curve) with non-speech clamp & slight formant clarity
            val irmGain = sqrt((xi / (xi + bandBeta + EPS)).coerceIn(0f, 1f))
            val gatedIrm = if (!bandIsVocalFormant[b]) irmGain * postClampFactor else irmGain
            val clarityBoost = if (bandIsVocalFormant[b] && globalSpeechProb > 0.42f && strengthNorm > 0.2f) {
                1.0f + 0.14f * strengthNorm * globalSpeechProb
            } else {
                1.0f
            }
            val targetGain = max(gatedIrm * clarityBoost, minGain).coerceIn(minGain, 1.18f)

            // Temporal gain smoothing eliminates musical-noise birdies while clamping echoes quickly
            val smoothAlpha = if (targetGain > bandGain[b]) 0.65f else 0.44f
            val smoothed = bandGain[b] * (1f - smoothAlpha) + targetGain * smoothAlpha
            bandGain[b] = smoothed
            prevBandGain[b] = smoothed.coerceAtMost(1f)
            prevPostSnr[b] = gamma
        }

        // Smoothly interpolate Bark band gains across all 257 FFT bins (prevents staircase artifacts)
        binGain[0] = minGain // suppress DC offset
        for (k in 1 until HALF_BINS) {
            val kf = k.toFloat()
            if (kf <= bandCenterBin[0]) {
                binGain[k] = bandGain[0]
            } else if (kf >= bandCenterBin[NUM_BARK_BANDS - 1]) {
                binGain[k] = bandGain[NUM_BARK_BANDS - 1]
            } else {
                var hi = 1
                while (hi < NUM_BARK_BANDS - 1 && bandCenterBin[hi] < kf) {
                    hi++
                }
                val lo = hi - 1
                val span = (bandCenterBin[hi] - bandCenterBin[lo]).coerceAtLeast(0.001f)
                val t = ((kf - bandCenterBin[lo]) / span).coerceIn(0f, 1f)
                binGain[k] = bandGain[lo] * (1f - t) + bandGain[hi] * t
            }
        }

        // Stage 4: Phase-Preserving Complex Bin Scaling (Hermitian symmetric for real IFFT)
        fftRe[0] *= binGain[0]
        fftIm[0] = 0f
        for (k in 1 until FFT_SIZE / 2) {
            val g = binGain[k]
            fftRe[k] *= g
            fftIm[k] *= g
            val mirror = FFT_SIZE - k
            fftRe[mirror] = fftRe[k]
            fftIm[mirror] = -fftIm[k]
        }
        fftRe[FFT_SIZE / 2] *= binGain[FFT_SIZE / 2]
        fftIm[FFT_SIZE / 2] = 0f

        // Inverse Radix-2 FFT + Sine-Window Overlap-Add (OLA)
        fftInPlace(fftRe, fftIm, inverse = true)
        for (n in 0 until HOP_SIZE) {
            val synthesized = fftRe[n] * window[n]
            outputFifo[n] = (overlapTail[n] + synthesized).coerceIn(-1f, 1f)
            overlapTail[n] = fftRe[HOP_SIZE + n] * window[HOP_SIZE + n]
        }

        framesProcessed++
    }

    /**
     * In-place Cooley-Tukey Radix-2 FFT / IFFT (N = [FFT_SIZE] = 512).
     */
    private fun fftInPlace(re: FloatArray, im: FloatArray, inverse: Boolean) {
        // Bit-reversal permutation
        for (i in 0 until FFT_SIZE) {
            val j = bitRev[i]
            if (j > i) {
                val tr = re[i]; re[i] = re[j]; re[j] = tr
                val ti = im[i]; im[i] = im[j]; im[j] = ti
            }
        }

        var len = 2
        while (len <= FFT_SIZE) {
            val half = len ushr 1
            val step = FFT_SIZE / len
            var i = 0
            while (i < FFT_SIZE) {
                var twIdx = 0
                for (j in 0 until half) {
                    val wr = twiddleCos[twIdx]
                    val wi = if (inverse) -twiddleSin[twIdx] else twiddleSin[twIdx]
                    val uIdx = i + j
                    val vIdx = uIdx + half
                    val vr = re[vIdx]
                    val vi = im[vIdx]
                    val tr = vr * wr - vi * wi
                    val ti = vr * wi + vi * wr
                    re[vIdx] = re[uIdx] - tr
                    im[vIdx] = im[uIdx] - ti
                    re[uIdx] += tr
                    im[uIdx] += ti
                    twIdx += step
                }
                i += len
            }
            len = len shl 1
        }

        if (inverse) {
            val invN = 1f / FFT_SIZE.toFloat()
            for (i in 0 until FFT_SIZE) {
                re[i] *= invN
                im[i] *= invN
            }
        }
    }

    private fun hzToBark(hz: Float): Float {
        return (13.0 * kotlin.math.atan(0.00076 * hz) +
            3.5 * kotlin.math.atan((hz / 7500.0) * (hz / 7500.0))).toFloat()
    }

    private fun barkToHz(bark: Float): Float {
        // Monotonic numerical inversion of Zwicker Bark scale
        var lo = 0f
        var hi = safeSampleRate * 0.5f
        repeat(24) {
            val mid = (lo + hi) * 0.5f
            if (hzToBark(mid) < bark) lo = mid else hi = mid
        }
        return (lo + hi) * 0.5f
    }
}
