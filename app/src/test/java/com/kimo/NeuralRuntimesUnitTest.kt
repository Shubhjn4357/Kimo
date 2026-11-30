package com.kimo

import com.kimo.core.asr.AsrLanguage
import com.kimo.core.asr.DecodedAudioPcm
import com.kimo.core.asr.OnnxWhisperAsrRuntime
import com.kimo.core.asr.SpeechSegment
import com.kimo.core.asr.WhisperAudioFrontend
import com.kimo.core.asr.WhisperTokenDecoder
import com.kimo.engine.vision.MediaPipeNeuralVisionRuntime
import com.kimo.engine.vision.NeuralVisionFrameOutput
import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.util.Base64
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NeuralRuntimesUnitTest {

    @Test
    fun whisperFft400MatchesExactDirectDft() {
        val input = DoubleArray(400) { n ->
            sin(2.0 * PI * 7.0 * n / 400.0) + 0.4 * cos(2.0 * PI * 23.0 * n / 400.0)
        }
        val fftRe = DoubleArray(400)
        val fftIm = DoubleArray(400)
        WhisperAudioFrontend.fft400Real(input, fftRe, fftIm)

        // Compare key frequency bins against exact reference DFT formula
        val testBins = intArrayOf(0, 7, 23, 50, 125, 200)
        for (k in testBins) {
            var refRe = 0.0
            var refIm = 0.0
            for (n in 0 until 400) {
                val angle = -2.0 * PI * k * n / 400.0
                refRe += input[n] * cos(angle)
                refIm += input[n] * sin(angle)
            }
            assertEquals("Real bin $k mismatch", refRe, fftRe[k], 1e-6)
            assertEquals("Imag bin $k mismatch", refIm, fftIm[k], 1e-6)
        }
    }

    @Test
    fun whisperLogMelSpectrogramProducesExactShapeAndToneResponse() {
        // 1 second of 440 Hz sine wave at 16 kHz
        val samples = ShortArray(16_000) { n ->
            (sin(2.0 * PI * 440.0 * n / 16_000.0) * 16_000.0).toInt().toShort()
        }
        val mel = WhisperAudioFrontend.computeLogMelSpectrogram(samples)
        assertEquals(WhisperAudioFrontend.N_MELS * WhisperAudioFrontend.N_FRAMES, mel.size)
        assertTrue(mel.all { it.isFinite() })

        // Around 440 Hz sits near mel bin ~14..18; should have higher energy at frame 50 than 7.5 kHz (bin 78)
        val lowMidEnergy = (12..20).maxOf { m -> mel[m * WhisperAudioFrontend.N_FRAMES + 50] }
        val highFreqEnergy = mel[78 * WhisperAudioFrontend.N_FRAMES + 50]
        assertTrue("Expected 440 Hz tone energy ($lowMidEnergy) > 7.5 kHz ($highFreqEnergy)", lowMidEnergy > highFreqEnergy + 0.4f)
    }

    @Test
    fun whisperTokenDecoderHandlesBase64EnglishAndMultiByteHindiDevanagari() {
        val hindiBytes = " नमस्ते दुनिया".toByteArray(StandardCharsets.UTF_8)
        // Deliberately split Devanagari multi-byte UTF-8 sequence across two adjacent tokens
        val part1 = hindiBytes.copyOfRange(0, 5)
        val part2 = hindiBytes.copyOfRange(5, hindiBytes.size)
        val enc = Base64.getEncoder()

        val tokensTxt = buildString {
            appendLine("${enc.encodeToString("Hello".toByteArray())} 10")
            appendLine("${enc.encodeToString(" world".toByteArray())} 11")
            appendLine("${enc.encodeToString(part1)} 12")
            appendLine("${enc.encodeToString(part2)} 13")
            appendLine("<|endoftext|> 50257")
            appendLine("<|startoftranscript|> 50258")
            appendLine("<|hi|> 50276")
            appendLine("<|transcribe|> 50359")
            appendLine("<|notimestamps|> 50363")
        }

        val decoder = WhisperTokenDecoder.fromText(tokensTxt)
        assertEquals(50258, decoder.findTokenId("<|startoftranscript|>"))
        assertEquals(50276, decoder.findTokenId("<|hi|>"))

        val decoded = decoder.decodeTokens(
            tokenIds = listOf(50258, 50276, 50359, 50363, 10, 11, 12, 13, 50257),
            specialTokenFloor = 50257
        )
        assertEquals("Hello world नमस्ते दुनिया", decoded)
    }

    @Test
    fun onnxWhisperResolveModelFilesRequiresAllThreeFilesAndChunksSafely() {
        val tmpDir = File(System.getProperty("java.io.tmpdir"), "kimo_whisper_test_${System.nanoTime()}").apply { mkdirs() }
        try {
            File(tmpDir, "tiny-encoder.int8.onnx").writeBytes(byteArrayOf(1, 2, 3))
            File(tmpDir, "tiny-decoder.int8.onnx").writeBytes(byteArrayOf(4, 5, 6))
            // Missing tokens.txt -> must return null (incomplete pack)
            assertNull(OnnxWhisperAsrRuntime.resolveModelFiles("whisper_tiny_multi_onnx", "Whisper Tiny", tmpDir))

            File(tmpDir, "tiny-tokens.txt").writeText("aGVsbG8= 1\n")
            val resolved = OnnxWhisperAsrRuntime.resolveModelFiles("whisper_tiny_multi_onnx", "Whisper Tiny", tmpDir)
            assertNotNull(resolved)
            assertEquals("tiny-encoder.int8.onnx", resolved?.encoderFile?.name)
            assertEquals("tiny-decoder.int8.onnx", resolved?.decoderFile?.name)
            assertEquals("tiny-tokens.txt", resolved?.tokensFile?.name)
        } finally {
            tmpDir.deleteRecursively()
        }

        // Verify > 26s long speech window is automatically split into <= 26s Whisper chunks
        val pcm = DecodedAudioPcm(samples = ShortArray(16_000 * 60), sampleRateHz = 16_000, durationUs = 60_000_000L)
        val chunks = OnnxWhisperAsrRuntime.buildTranscriptionChunks(
            pcm = pcm,
            speechWindows = listOf(SpeechSegment(0L, 55_000_000L, 0.4f, 0.9f))
        )
        assertTrue(chunks.size >= 3)
        assertTrue(chunks.all { (it.endUs - it.startUs) <= 26_000_000L })

        val cleaned = OnnxWhisperAsrRuntime.cleanWhisperText("[BLANK_AUDIO] Welcome to Kimo Studio! (music)")
        assertEquals("Welcome to Kimo Studio!", cleaned)

        val cues = OnnxWhisperAsrRuntime.splitIntoReadableCues(
            text = "First spoken sentence. Second spoken sentence with clear cadence.",
            startUs = 1_000_000L,
            endUs = 7_000_000L,
            languageCode = AsrLanguage.ENGLISH.code
        )
        assertEquals(2, cues.size)
        assertTrue(cues.first().startUs >= 1_000_000L && cues.last().endUs <= 7_000_000L)
    }

    @Test
    fun mediaPipeForegroundMaskStatsExtractsNormalizedSubjectBoundingBox() {
        val w = 20
        val h = 20
        val buf = ByteBuffer.allocate(w * h)
        // Paint foreground person silhouette (category = 1) in [4..15, 2..17]
        for (y in 0 until h) {
            for (x in 0 until w) {
                val fg = if (x in 4..15 && y in 2..17) 1.toByte() else 0.toByte()
                buf.put(fg)
            }
        }
        buf.rewind()

        val (coverage, box) = MediaPipeNeuralVisionRuntime.extractForegroundMaskStats(buf, w, h)
        assertNotNull(box)
        assertTrue("Coverage should be ~0.48, got $coverage", abs(coverage - 0.48f) < 0.02f)
        assertEquals(0.20f, box!!.left, 0.02f)
        assertEquals(0.10f, box.top, 0.02f)
        assertEquals(0.80f, box.right, 0.02f)
        assertEquals(0.90f, box.bottom, 0.02f)

        val summary = NeuralVisionFrameOutput(usedFaceDetector = true, usedSegmenter = true).activeRuntimeSummary()
        assertEquals("MediaPipe Neural (BlazeFace + SelfieSeg)", summary)
    }
}
