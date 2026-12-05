package com.kimo.core.asr

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sin

/**
 * Pure-Kotlin OpenAI Whisper 80-bin Slaney log-Mel spectrogram audio frontend.
 * Matches Whisper's exact training preprocessing:
 * - 16,000 Hz mono float PCM normalized to [-1, 1]
 * - n_fft = 400 (exact 400-point mixed-radix 16x25 FFT -> 201 frequency bins)
 * - hop_length = 160 (10 ms stride), n_mels = 80, n_frames = 3000 (30.0 s window)
 * - Periodic Hann window, Slaney-normalized Mel filterbank, log10 clamp & (x + 4) / 4 scaling.
 */
object WhisperAudioFrontend {
    const val SAMPLE_RATE = 16_000
    const val N_FFT = 400
    const val N_BINS = N_FFT / 2 + 1 // 201
    const val HOP_LENGTH = 160
    const val N_MELS = 80
    const val N_MELS_V3 = 128
    const val N_FRAMES = 3_000
    const val CHUNK_SAMPLES = N_FRAMES * HOP_LENGTH // 480,000 samples = 30 seconds

    private val hannWindow: FloatArray by lazy {
        FloatArray(N_FFT) { n ->
            (0.5 * (1.0 - cos(2.0 * PI * n / N_FFT))).toFloat()
        }
    }

    // Flat [nMels * N_BINS] Slaney-normalized Mel filterbanks (cached for 80-bin & 128-bin Whisper v3/Apex)
    private val melFilters80: FloatArray by lazy { buildSlaneyMelFilterbank(N_MELS) }
    private val melFilters128: FloatArray by lazy { buildSlaneyMelFilterbank(N_MELS_V3) }

    private fun getMelFilterbank(nMels: Int): FloatArray = when (nMels) {
        N_MELS -> melFilters80
        N_MELS_V3 -> melFilters128
        else -> buildSlaneyMelFilterbank(nMels)
    }

    // Precomputed twiddle tables for exact 400 = 16 x 25 mixed-radix FFT
    private val cos25 = DoubleArray(25 * 25) { idx ->
        val k = idx / 25
        val n = idx % 25
        cos(-2.0 * PI * k * n / 25.0)
    }
    private val sin25 = DoubleArray(25 * 25) { idx ->
        val k = idx / 25
        val n = idx % 25
        sin(-2.0 * PI * k * n / 25.0)
    }
    private val twiddleCos = DoubleArray(16 * 25) { idx ->
        val n1 = idx / 25
        val k2 = idx % 25
        cos(-2.0 * PI * n1 * k2 / 400.0)
    }
    private val twiddleSin = DoubleArray(16 * 25) { idx ->
        val n1 = idx / 25
        val k2 = idx % 25
        sin(-2.0 * PI * n1 * k2 / 400.0)
    }

    /**
     * Converts 16 kHz mono 16-bit PCM into a Whisper input tensor of shape [1, nMels, 3000]
     * stored in flat row-major FloatArray(nMels * 3000). Supports 80 (Whisper v1/v2) and 128 (Whisper v3/Apex).
     */
    fun computeLogMelSpectrogram(pcm16: ShortArray, nMels: Int = N_MELS): FloatArray {
        val samples = FloatArray(pcm16.size) { i -> pcm16[i] / 32768.0f }
        return computeLogMelSpectrogram(samples, nMels)
    }

    /**
     * Converts normalized float PCM [-1, 1] (16 kHz mono) into Whisper [1, nMels, 3000] features.
     */
    fun computeLogMelSpectrogram(samples: FloatArray, nMels: Int = N_MELS): FloatArray {
        val resolvedMels = nMels.coerceIn(40, 256)
        val pad = N_FFT / 2 // 200
        val padded = FloatArray(CHUNK_SAMPLES + 2 * pad)
        val copyLen = minOf(samples.size, CHUNK_SAMPLES)
        if (copyLen > 0) {
            System.arraycopy(samples, 0, padded, pad, copyLen)
            // Reflect-pad start to match torch.stft(..., center=True, pad_mode="reflect")
            for (i in 0 until pad) {
                val src = (pad - i).coerceIn(0, copyLen - 1)
                padded[i] = samples[src]
            }
            // Reflect-pad end if input filled chunk, otherwise zero-padded tail
            if (copyLen == CHUNK_SAMPLES) {
                for (i in 0 until pad) {
                    val src = (CHUNK_SAMPLES - 2 - i).coerceIn(0, CHUNK_SAMPLES - 1)
                    padded[pad + CHUNK_SAMPLES + i] = samples[src]
                }
            }
        }

        val melSpec = FloatArray(resolvedMels * N_FRAMES)
        val frame = DoubleArray(N_FFT)
        val power = FloatArray(N_BINS)
        val fftRe = DoubleArray(N_FFT)
        val fftIm = DoubleArray(N_FFT)
        val filters = getMelFilterbank(resolvedMels)
        val window = hannWindow

        var globalMaxLog = Float.NEGATIVE_INFINITY
        // Only compute active frames up to end of audio + small margin; trailing silent frames get log10(1e-10)
        val activeFrames = if (copyLen == 0) {
            0
        } else {
            ((copyLen + pad) / HOP_LENGTH + 2).coerceIn(1, N_FRAMES)
        }

        for (t in 0 until activeFrames) {
            val offset = t * HOP_LENGTH
            for (n in 0 until N_FFT) {
                frame[n] = (padded[offset + n] * window[n]).toDouble()
            }
            fft400Real(frame, fftRe, fftIm)
            for (k in 0 until N_BINS) {
                val re = fftRe[k]
                val im = fftIm[k]
                power[k] = (re * re + im * im).toFloat()
            }
            for (m in 0 until resolvedMels) {
                val rowOffset = m * N_BINS
                var energy = 0f
                for (k in 0 until N_BINS) {
                    val w = filters[rowOffset + k]
                    if (w != 0f) {
                        energy += w * power[k]
                    }
                }
                val logVal = log10(max(energy, 1e-10f))
                melSpec[m * N_FRAMES + t] = logVal
                if (logVal > globalMaxLog) globalMaxLog = logVal
            }
        }

        if (activeFrames < N_FRAMES) {
            val floorLog = -10.0f
            if (floorLog > globalMaxLog) globalMaxLog = floorLog
            for (m in 0 until resolvedMels) {
                val row = m * N_FRAMES
                for (t in activeFrames until N_FRAMES) {
                    melSpec[row + t] = floorLog
                }
            }
        }

        val minClamp = globalMaxLog - 8.0f
        for (i in melSpec.indices) {
            val clamped = max(melSpec[i], minClamp)
            melSpec[i] = (clamped + 4.0f) / 4.0f
        }
        return melSpec
    }

    /**
     * Exact 400-point real-input mixed-radix FFT using Cooley-Tukey factorization N = 16 * 25.
     * Stage 1: 16 DFTs of length 25 -> twiddle multiply -> Stage 2: 25 radix-2 FFTs of length 16.
     */
    internal fun fft400Real(input: DoubleArray, outRe: DoubleArray, outIm: DoubleArray) {
        val midRe = DoubleArray(400)
        val midIm = DoubleArray(400)

        // Stage 1: for n1 in 0..15, 25-point DFT over x[16 * n2 + n1]
        for (n1 in 0 until 16) {
            for (k2 in 0 until 25) {
                var sumRe = 0.0
                var sumIm = 0.0
                val cRow = k2 * 25
                for (n2 in 0 until 25) {
                    val sample = input[16 * n2 + n1]
                    sumRe += sample * cos25[cRow + n2]
                    sumIm += sample * sin25[cRow + n2]
                }
                val twIdx = n1 * 25 + k2
                val twRe = twiddleCos[twIdx]
                val twIm = twiddleSin[twIdx]
                val outIdx = k2 * 16 + n1
                midRe[outIdx] = sumRe * twRe - sumIm * twIm
                midIm[outIdx] = sumRe * twIm + sumIm * twRe
            }
        }

        // Stage 2: for k2 in 0..24, 16-point radix-2 FFT over mid[k2 * 16 + n1]
        val bufRe = DoubleArray(16)
        val bufIm = DoubleArray(16)
        for (k2 in 0 until 25) {
            val base = k2 * 16
            // Bit-reversal permutation for N = 16
            for (i in 0 until 16) {
                val rev = BIT_REV_16[i]
                bufRe[rev] = midRe[base + i]
                bufIm[rev] = midIm[base + i]
            }
            var len = 2
            while (len <= 16) {
                val half = len / 2
                val angleStep = -2.0 * PI / len
                var start = 0
                while (start < 16) {
                    for (j in 0 until half) {
                        val angle = angleStep * j
                        val wRe = cos(angle)
                        val wIm = sin(angle)
                        val even = start + j
                        val odd = even + half
                        val tRe = bufRe[odd] * wRe - bufIm[odd] * wIm
                        val tIm = bufRe[odd] * wIm + bufIm[odd] * wRe
                        bufRe[odd] = bufRe[even] - tRe
                        bufIm[odd] = bufIm[even] - tIm
                        bufRe[even] += tRe
                        bufIm[even] += tIm
                    }
                    start += len
                }
                len = len shl 1
            }
            // Output index k = 25 * k1 + k2
            for (k1 in 0 until 16) {
                val k = 25 * k1 + k2
                outRe[k] = bufRe[k1]
                outIm[k] = bufIm[k1]
            }
        }
    }

    private val BIT_REV_16 = intArrayOf(
        0, 8, 4, 12, 2, 10, 6, 14, 1, 9, 5, 13, 3, 11, 7, 15
    )

    private fun buildSlaneyMelFilterbank(nMels: Int = N_MELS): FloatArray {
        val fMin = 0.0
        val fMax = SAMPLE_RATE / 2.0
        val melMin = hzToSlaneyMel(fMin)
        val melMax = hzToSlaneyMel(fMax)
        val melPoints = DoubleArray(nMels + 2) { i ->
            melMin + (melMax - melMin) * i / (nMels + 1)
        }
        val hzPoints = DoubleArray(nMels + 2) { i -> slaneyMelToHz(melPoints[i]) }
        val fftFreqs = DoubleArray(N_BINS) { k -> k * fMax / (N_BINS - 1) }

        val bank = FloatArray(nMels * N_BINS)
        for (m in 0 until nMels) {
            val left = hzPoints[m]
            val center = hzPoints[m + 1]
            val right = hzPoints[m + 2]
            val enorm = 2.0 / (right - left).coerceAtLeast(1e-9)
            val rowOffset = m * N_BINS
            for (k in 0 until N_BINS) {
                val f = fftFreqs[k]
                val weight = when {
                    f < left || f > right -> 0.0
                    f <= center -> (f - left) / (center - left).coerceAtLeast(1e-9)
                    else -> (right - f) / (right - center).coerceAtLeast(1e-9)
                }
                bank[rowOffset + k] = (weight * enorm).toFloat()
            }
        }
        return bank
    }

    private fun hzToSlaneyMel(freqHz: Double): Double {
        val fSp = 200.0 / 3.0
        val minLogHz = 1000.0
        val minLogMel = minLogHz / fSp
        val logStep = ln(6.4) / 27.0
        return if (freqHz < minLogHz) {
            freqHz / fSp
        } else {
            minLogMel + ln(freqHz / minLogHz) / logStep
        }
    }

    private fun slaneyMelToHz(mel: Double): Double {
        val fSp = 200.0 / 3.0
        val minLogHz = 1000.0
        val minLogMel = minLogHz / fSp
        val logStep = ln(6.4) / 27.0
        return if (mel < minLogMel) {
            mel * fSp
        } else {
            minLogHz * kotlin.math.exp(logStep * (mel - minLogMel))
        }
    }
}
