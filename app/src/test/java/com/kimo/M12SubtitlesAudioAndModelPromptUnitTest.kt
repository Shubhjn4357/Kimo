package com.kimo

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import com.kimo.core.asr.AsrLanguage
import com.kimo.core.asr.LocalShrutiAsrEngine
import com.kimo.core.asr.SpeechSegment
import com.kimo.core.audio.KimoSpeechAudioProcessor
import com.kimo.core.audio.OfflineTtsVoiceoverEngine
import com.kimo.core.audio.VoiceoverGenerationResult
import com.kimo.core.model.AudioEnhancementSpec
import com.kimo.core.model.BrandKitSpec
import com.kimo.core.model.EditorProject
import com.kimo.core.model.NoiseCleanPreset
import com.kimo.core.model.SubtitleCue
import com.kimo.core.model.TrackType
import com.kimo.core.model.VoiceCharacterPreset
import com.kimo.core.subtitles.SubtitleStyleEngine
import com.kimo.core.subtitles.SubtitleTemplatePreset
import com.kimo.core.translation.SubtitleDisplayMode
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class M12SubtitlesAudioAndModelPromptUnitTest {

    @Test
    fun localShrutiAlignerNeverGeneratesFakeDialoguePlaceholdersWhenScriptIsBlank() {
        val windows = listOf(
            SpeechSegment(startUs = 250_000L, endUs = 1_650_000L, peakRms = 0.48f, confidence = 0.92f),
            SpeechSegment(startUs = 2_100_000L, endUs = 3_900_000L, peakRms = 0.51f, confidence = 0.95f)
        )

        val emptyCues = LocalShrutiAsrEngine.alignTextToSpeechWindows(
            speechWindows = windows,
            scriptNotes = "   ",
            language = AsrLanguage.AUTO,
            totalDurationUs = 5_000_000L
        )
        assertTrue(
            "Expected empty cues when scriptNotes is blank instead of placeholder '(tap to edit)' captions",
            emptyCues.isEmpty()
        )
    }

    @Test
    fun classicSubtitleTemplatesMatchExactColorsUppercaseGlowAndLegacyAliases() {
        val brand = BrandKitSpec(brandName = "Kimo Test")

        val def = SubtitleStyleEngine.presetSpec(SubtitleTemplatePreset.DEFAULT, brand)
        assertEquals(0xFF000000L, def.strokeColorHex)
        assertTrue(def.strokeEnabled)
        assertFalse(def.uppercase)
        assertNull(def.wordHighlightBoxColorHex)

        val hormozi = SubtitleStyleEngine.presetSpec(SubtitleTemplatePreset.HORMOZI, brand)
        assertEquals(0xFF000000L, hormozi.strokeColorHex)
        assertEquals(0xFF00BF49L, hormozi.wordHighlightBoxColorHex)
        assertTrue(hormozi.uppercase)

        val mrbeast = SubtitleStyleEngine.presetSpec(SubtitleTemplatePreset.MRBEAST, brand)
        assertEquals(0xFF000000L, mrbeast.strokeColorHex)
        assertEquals(0xFFFFCA28L, mrbeast.accentColorHex)
        assertTrue(mrbeast.uppercase)

        val minimal = SubtitleStyleEngine.presetSpec(SubtitleTemplatePreset.MINIMAL, brand)
        assertEquals(0xFF000000L, minimal.backgroundColorHex)
        assertEquals(0.50f, minimal.backgroundAlpha, 0.01f)
        assertFalse(minimal.strokeEnabled)

        val tiktok = SubtitleStyleEngine.presetSpec(SubtitleTemplatePreset.TIKTOK, brand)
        assertEquals(0xFF000000L, tiktok.strokeColorHex)
        assertEquals(0xFF25F4EEL, tiktok.accentColorHex)

        val neon = SubtitleStyleEngine.presetSpec(SubtitleTemplatePreset.NEON, brand)
        assertEquals(0xFF002A6BL, neon.strokeColorHex)
        assertTrue(neon.glowEnabled)
        assertEquals(0xFF38BDF8L, neon.glowColorHex)

        val podcast = SubtitleStyleEngine.presetSpec(SubtitleTemplatePreset.PODCAST, brand)
        assertEquals(0xFF1A1A1AL, podcast.strokeColorHex)
        assertEquals(0xFF1A1A1AL, podcast.backgroundColorHex)
        assertEquals(0.80f, podcast.backgroundAlpha, 0.01f)

        // Uppercase formatting enforced cleanly during frame evaluation
        val cue = SubtitleCue(id = "c1", startUs = 0L, endUs = 2_000_000L, originalText = "Clean cuts flow fast")
        val frame = SubtitleStyleEngine.evaluateRenderFrame(cue, 500_000L, hormozi, SubtitleDisplayMode.ORIGINAL)
        assertEquals("CLEAN CUTS FLOW FAST", frame.primaryLine)

        // Legacy template ID resolution keeps saved projects compatible
        assertEquals(SubtitleTemplatePreset.MINIMAL, SubtitleStyleEngine.resolveTemplatePreset("minimal_studio"))
        assertEquals(SubtitleTemplatePreset.TIKTOK, SubtitleStyleEngine.resolveTemplatePreset("karaoke_reel"))
        assertEquals(SubtitleTemplatePreset.NEON, SubtitleStyleEngine.resolveTemplatePreset("neon_glow"))
        assertEquals(SubtitleTemplatePreset.DEFAULT, SubtitleStyleEngine.resolveTemplatePreset("editorial_lower"))
    }

    @Test
    fun speechAudioProcessorHandlesPcm16AndPcmFloatWithVoiceProfilesAndPitchPreserved() {
        val sampleRate = 16_000
        val frames = 512

        val spec = AudioEnhancementSpec(
            noiseCleanEnabled = true,
            preset = NoiseCleanPreset.STUDIO_SPEECH,
            suppressionStrength = 0.85f,
            voiceIsolationLevel = 0.82f,
            voiceClarityBoost = 0.60f,
            pitchFactor = 0.86f,
            voiceProfile = VoiceCharacterPreset.DEEP_CINEMA
        )

        // 1) PCM 16-bit processing
        val proc16 = KimoSpeechAudioProcessor(spec = spec, alwaysActivateFormat = true)
        val fmt16 = proc16.configure(AudioProcessor.AudioFormat(sampleRate, 1, C.ENCODING_PCM_16BIT))
        assertEquals(C.ENCODING_PCM_16BIT, fmt16.encoding)
        proc16.flush(AudioProcessor.StreamMetadata.DEFAULT)

        val in16 = ByteBuffer.allocateDirect(frames * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until frames) {
            val v = (sin(2.0 * PI * 220.0 * i / sampleRate) * 14000.0).toInt().toShort()
            in16.putShort(v)
        }
        in16.flip()
        proc16.queueInput(in16)
        val out16 = proc16.getOutput()
        assertEquals(frames * 2, out16.remaining())

        // 2) PCM Float processing (used on Android API 28+ ExoPlayer AudioSink)
        val procFloat = KimoSpeechAudioProcessor(spec = spec, alwaysActivateFormat = true)
        val fmtFloat = procFloat.configure(AudioProcessor.AudioFormat(sampleRate, 1, C.ENCODING_PCM_FLOAT))
        assertEquals(C.ENCODING_PCM_FLOAT, fmtFloat.encoding)
        procFloat.flush(AudioProcessor.StreamMetadata.DEFAULT)

        val inFloat = ByteBuffer.allocateDirect(frames * 4).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until frames) {
            inFloat.putFloat((sin(2.0 * PI * 220.0 * i / sampleRate) * 0.45).toFloat())
        }
        inFloat.flip()
        procFloat.queueInput(inFloat)
        val outFloat = procFloat.getOutput()
        assertEquals(frames * 4, outFloat.remaining())
        while (outFloat.hasRemaining()) {
            val s = outFloat.float
            assertTrue("Float PCM output must stay finite and bounded", s.isFinite() && abs(s) <= 1.0f)
        }

        // 3) Voiceover attachment preserves pitchFactor and voiceProfile
        val project = EditorProject(id = "p_vo", name = "Voice Pitch")
        val attached = OfflineTtsVoiceoverEngine.attachVoiceoverToProject(
            project = project,
            scriptText = "Deep radio intro line",
            result = VoiceoverGenerationResult(
                filePath = "/tmp/vo_deep.wav",
                uriString = "file:///tmp/vo_deep.wav",
                durationUs = 1_800_000L,
                usedDeviceTts = true
            ),
            startUs = 0L,
            autoDuckBackground = true,
            pitchFactor = 0.86f,
            voiceProfile = VoiceCharacterPreset.DEEP_CINEMA
        )
        val voClip = attached.tracks.first { it.type == TrackType.VOICEOVER }.clips.first()
        assertEquals(0.86f, voClip.audioEnhancement.pitchFactor, 0.001f)
        assertEquals(VoiceCharacterPreset.DEEP_CINEMA, voClip.audioEnhancement.voiceProfile)
    }
}
