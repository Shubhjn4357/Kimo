package com.kimo

import com.kimo.core.asr.OnnxWhisperAsrRuntime
import com.kimo.core.asr.WhisperAudioFrontend
import com.kimo.core.asr.WhisperTokenDecoder
import com.kimo.core.assets.OpenSourceStickerClient
import com.kimo.core.model.TrackType
import com.kimo.core.motion.TimelineTransitionLibrary
import com.kimo.core.motion.TimelineTransitionType
import com.kimo.core.motion.TransitionCategory
import com.kimo.features.studio.StudioContextualTools
import com.kimo.features.studio.StudioToolOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.math.PI
import kotlin.math.sin

class Phase10AsrMediaAndStudioOverhaulTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun whisperAudioFrontend_supports128MelLogSpectrogramForApexV3() {
        val sampleCount = WhisperAudioFrontend.SAMPLE_RATE // 1 second of 440 Hz tone
        val tone = FloatArray(sampleCount) { i ->
            (0.4 * sin(2.0 * PI * 440.0 * i / WhisperAudioFrontend.SAMPLE_RATE)).toFloat()
        }

        val mel128 = WhisperAudioFrontend.computeLogMelSpectrogram(tone, WhisperAudioFrontend.N_MELS_V3)
        assertEquals(WhisperAudioFrontend.N_MELS_V3 * WhisperAudioFrontend.N_FRAMES, mel128.size)
        assertTrue(mel128.all { it.isFinite() })
        assertTrue("Expected dynamic range across spectrogram bins", mel128.max() > mel128.min())
    }

    @Test
    fun whisperTokenDecoder_parsesHuggingFaceTokenizerJsonAndDecodesBpe() {
        // GPT-2 byte-level BPE uses 'Ġ' (\u0120) for a leading ASCII space (0x20)
        val json = """
            {
              "model": {
                "vocab": {
                  "Hello": 100,
                  "\u0120Kimo": 101,
                  "\u0120Studio": 102
                }
              },
              "added_tokens": [
                {"id": 50258, "content": "<|startoftranscript|>"},
                {"id": 50259, "content": "<|en|>"},
                {"id": 50359, "content": "<|transcribe|>"},
                {"id": 50364, "content": "<|notimestamps|>"}
              ]
            }
        """.trimIndent()

        val decoder = WhisperTokenDecoder.fromHuggingFaceJson(json)
        assertTrue(decoder.vocabSize >= 7)
        assertEquals(50258, decoder.findTokenId("<|startoftranscript|>"))
        assertEquals(50364, decoder.findTokenId("<|notimestamps|>"))
        assertEquals(
            "Hello Kimo Studio",
            decoder.decodeTokens(listOf(50258, 50259, 100, 101, 102, 50364))
        )
    }

    @Test
    fun onnxWhisperRuntime_recognizes750MbApexPackRecursivelyAndDetectsPartialEncoder() {
        val packDir = tempFolder.newFolder("oriserve_hinglish_apex_onnx")
        val nested = File(packDir, "onnx").apply { mkdirs() }
        val encoder = File(nested, "encoder_model_q4.onnx").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }

        // Encoder-only folder (e.g. incomplete Marketplace download) must be flagged as partial
        assertNull(OnnxWhisperAsrRuntime.resolveModelFiles("oriserve_hinglish_apex_onnx", "Apex", packDir))
        assertTrue(OnnxWhisperAsrRuntime.hasPartialEncoderWithoutCompanions(packDir))

        // Add companion merged decoder + HuggingFace vocab.json
        val decoder = File(nested, "decoder_model_merged_quantized.onnx").apply { writeBytes(byteArrayOf(5, 6, 7, 8)) }
        val vocab = File(packDir, "vocab.json").apply { writeText("{\"Hello\": 1}") }

        val resolved = OnnxWhisperAsrRuntime.resolveModelFiles("oriserve_hinglish_apex_onnx", "Hinglish Apex", packDir)
        assertNotNull(resolved)
        assertEquals(encoder.absolutePath, resolved?.encoderFile?.absolutePath)
        assertEquals(decoder.absolutePath, resolved?.decoderFile?.absolutePath)
        assertEquals(vocab.absolutePath, resolved?.tokensFile?.absolutePath)
        assertFalse(OnnxWhisperAsrRuntime.hasPartialEncoderWithoutCompanions(packDir))

        // Verify 128-mel inference auto-detection for Apex / Large-v3 vs 80-mel for Base/Tiny
        assertEquals(
            WhisperAudioFrontend.N_MELS_V3,
            OnnxWhisperAsrRuntime.resolveExpectedMelBins(null, "oriserve_hinglish_apex_onnx", "encoder_model_q4.onnx")
        )
        assertEquals(
            WhisperAudioFrontend.N_MELS,
            OnnxWhisperAsrRuntime.resolveExpectedMelBins(null, "whisper_tiny_int8", "tiny-encoder.int8.onnx")
        )
    }

    @Test
    fun openSourceStickerClient_usesThreeIconifyMirrorsAndEnforcesMinimumLimit32() {
        assertEquals(3, OpenSourceStickerClient.ICONIFY_HOSTS.size)
        assertTrue(OpenSourceStickerClient.ICONIFY_HOSTS.contains("https://api.iconify.design"))
        assertTrue(OpenSourceStickerClient.ICONIFY_HOSTS.contains("https://api.simplesvg.com"))
        assertTrue(OpenSourceStickerClient.ICONIFY_HOSTS.contains("https://api.unisvg.com"))

        // Passing limit < 32 (like 24) previously caused HTTP 400 Bad Request from Iconify API
        val clampedUrl = OpenSourceStickerClient.buildSearchUrl(
            host = "https://api.iconify.design",
            encodedQuery = "sparkle",
            limit = 24,
            offset = 0,
            includePrefixes = true
        )
        assertTrue("Expected limit=32 in URL, got: $clampedUrl", clampedUrl.contains("limit=32"))
        assertTrue(clampedUrl.contains("prefixes="))

        val broadUrl = OpenSourceStickerClient.buildSearchUrl(
            host = "https://api.simplesvg.com",
            encodedQuery = "arrow",
            limit = 48,
            offset = 32,
            includePrefixes = false
        )
        assertTrue(broadUrl.contains("limit=48"))
        assertTrue(broadUrl.contains("start=32"))
        assertFalse(broadUrl.contains("prefixes="))
    }

    @Test
    fun timelineTransitionLibrary_provides24CategorizedGpuTransitionsWithBoundedTransforms() {
        assertTrue(
            "Expected at least 24 transitions, found ${TimelineTransitionType.entries.size}",
            TimelineTransitionType.entries.size >= 24
        )
        assertEquals(TimelineTransitionType.entries.size, TimelineTransitionType.byCategory(TransitionCategory.ALL).size)

        TransitionCategory.entries.filter { it != TransitionCategory.ALL }.forEach { category ->
            val items = TimelineTransitionType.byCategory(category)
            assertTrue("Category $category should include transitions beyond NONE", items.size >= 2)
            assertTrue("Category $category should include NONE for clearing", items.contains(TimelineTransitionType.NONE))
        }

        val sampleProgressPoints = listOf(0f, 0.25f, 0.5f, 0.75f, 1f)
        TimelineTransitionType.entries.forEach { transition ->
            sampleProgressPoints.forEach { p ->
                val state = TimelineTransitionLibrary.evaluateSingle(transition, p, isExit = false)
                assertTrue("alpha out of range for ${transition.id} at p=$p", state.alpha in 0f..1f)
                assertTrue("scaleX invalid for ${transition.id} at p=$p", state.scaleX.isFinite() && state.scaleX > 0f)
                assertTrue("scaleY invalid for ${transition.id} at p=$p", state.scaleY.isFinite() && state.scaleY > 0f)
                assertTrue("flashAlpha out of range for ${transition.id} at p=$p", state.flashAlpha in 0f..1f)
            }
        }
    }

    @Test
    fun studioContextualDock_exposesSeparateMusicSfxAndTransitionsTools() {
        val globalTools = StudioContextualTools.resolveTools(selectedTrackType = null, forceGlobalTools = true)
        assertTrue(StudioToolOption.MUSIC in globalTools)
        assertTrue(StudioToolOption.SFX in globalTools)
        assertTrue(StudioToolOption.TRANSITIONS in globalTools)
        assertTrue(StudioToolOption.STICKERS in globalTools)

        val videoTools = StudioContextualTools.resolveTools(selectedTrackType = TrackType.VIDEO, forceGlobalTools = false)
        assertTrue(StudioToolOption.TRANSITIONS in videoTools)
        assertTrue(StudioToolOption.CUT in videoTools)
        assertTrue(StudioToolOption.COLOR in videoTools)
    }
}
