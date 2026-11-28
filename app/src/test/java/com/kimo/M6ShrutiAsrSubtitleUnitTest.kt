package com.kimo

import com.kimo.core.asr.AsrLanguage
import com.kimo.core.asr.AudioPcmExtractor
import com.kimo.core.asr.FirebaseGeminiSubtitleTranscriber
import com.kimo.core.asr.LocalShrutiAsrEngine
import com.kimo.core.asr.SpeechSegment
import com.kimo.core.asr.SubtitleFormatter
import com.kimo.core.model.EditorProject
import com.kimo.core.model.SubtitleCue
import com.kimo.core.model.TrackType
import kotlin.math.PI
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class M6ShrutiAsrSubtitleUnitTest {

    @Test
    fun vadSegmenter_detectsTwoDistinctSpeechBurstsInSyntheticPcm() {
        val sampleRate = 16_000
        val totalSeconds = 5
        val pcm = ShortArray(sampleRate * totalSeconds)

        // Speech burst 1: 0.5s .. 1.5s (440 Hz tone at ~0.45 amplitude)
        for (i in (sampleRate * 0.5).toInt() until (sampleRate * 1.5).toInt()) {
            pcm[i] = (sin(2.0 * PI * 440.0 * i / sampleRate) * 14000.0).toInt().toShort()
        }
        // Speech burst 2: 2.6s .. 3.8s (520 Hz tone at ~0.5 amplitude)
        for (i in (sampleRate * 2.6).toInt() until (sampleRate * 3.8).toInt()) {
            pcm[i] = (sin(2.0 * PI * 520.0 * i / sampleRate) * 16000.0).toInt().toShort()
        }

        val segments = AudioPcmExtractor.segmentSpeechWindows(pcm, sampleRate)
        assertEquals("Expected exactly 2 detected speech windows", 2, segments.size)
        assertTrue(segments[0].startUs in 420_000L..600_000L)
        assertTrue(segments[0].endUs in 1_400_000L..1_620_000L)
        assertTrue(segments[1].startUs in 2_500_000L..2_700_000L)
        assertTrue(segments[1].endUs in 3_700_000L..3_920_000L)

        // Verify WAV header generation
        val wav = AudioPcmExtractor.encodePcmToWavBytes(pcm.copyOf(1600), sampleRate)
        assertEquals("RIFF", String(wav.copyOfRange(0, 4), Charsets.US_ASCII))
        assertEquals("WAVE", String(wav.copyOfRange(8, 12), Charsets.US_ASCII))
        assertEquals(44 + 1600 * 2, wav.size)
    }

    @Test
    fun subtitleFormatter_formatsAndParsesSrtAndVttWithHindiUnicode() {
        val cues = listOf(
            SubtitleCue(
                id = "c1",
                startUs = 500_000L,
                endUs = 2_250_000L,
                originalText = "नमस्ते दोस्तों, Kimo Editor में आपका स्वागत है",
                sourceLanguage = "hi"
            ),
            SubtitleCue(
                id = "c2",
                startUs = 2_500_000L,
                endUs = 4_750_000L,
                originalText = "Create offline stories fast.",
                sourceLanguage = "en"
            )
        )

        val srt = SubtitleFormatter.toSrt(cues)
        assertTrue(srt.contains("00:00:00,500 --> 00:00:02,250"))
        assertTrue(srt.contains("नमस्ते दोस्तों, Kimo Editor में आपका स्वागत है"))

        val vtt = SubtitleFormatter.toVtt(cues)
        assertTrue(vtt.startsWith("WEBVTT"))
        assertTrue(vtt.contains("00:00:02.500 --> 00:00:04.750"))

        val reparsed = SubtitleFormatter.parseSrt(srt, sourceLanguage = "hi")
        assertEquals(2, reparsed.size)
        assertEquals(500_000L, reparsed[0].startUs)
        assertEquals(2_250_000L, reparsed[0].endUs)
        assertEquals("नमस्ते दोस्तों, Kimo Editor में आपका स्वागत है", reparsed[0].originalText)
        assertEquals("Create offline stories fast.", reparsed[1].originalText)
    }

    @Test
    fun localShrutiAligner_mapsScriptLinesOntoDetectedSpeechWindowsAndSyncsTrack() {
        val windows = listOf(
            SpeechSegment(startUs = 400_000L, endUs = 1_800_000L, peakRms = 0.4f, confidence = 0.9f),
            SpeechSegment(startUs = 2_200_000L, endUs = 3_900_000L, peakRms = 0.45f, confidence = 0.95f)
        )
        val script = "Welcome to Kimo Studio. Edit reels completely offline!"
        val cues = LocalShrutiAsrEngine.alignTextToSpeechWindows(
            speechWindows = windows,
            scriptNotes = script,
            language = AsrLanguage.ENGLISH,
            totalDurationUs = 5_000_000L
        )

        assertEquals(2, cues.size)
        assertEquals("Welcome to Kimo Studio", cues[0].originalText)
        assertEquals("Edit reels completely offline", cues[1].originalText)

        val project = EditorProject(id = "p_sub", name = "Reel")
        val synced = SubtitleFormatter.syncSubtitlesToProject(project, cues)
        assertEquals(2, synced.subtitles.size)
        val subTrack = synced.tracks.first { it.type == TrackType.SUBTITLE }
        assertEquals(2, subTrack.clips.size)
        assertEquals("Welcome to Kimo Studio", subTrack.clips[0].label)
        assertEquals(400_000L, subTrack.clips[0].timelineStartUs)
    }

    @Test
    fun geminiSubtitleJsonParser_parsesStructuredCaptionsCleanly() {
        val json = """
            {
              "detectedLanguage": "hi-Latn",
              "cues": [
                { "startSec": 0.4, "endSec": 2.1, "text": "Aaj hum ek naya reel banayenge" },
                { "startSec": 2.3, "endSec": 4.6, "text": "Pure offline studio speed ke saath" }
              ]
            }
        """.trimIndent()

        val result = FirebaseGeminiSubtitleTranscriber.parseStructuredSubtitlesJson(
            jsonText = json,
            fallbackLanguage = AsrLanguage.HINGLISH,
            totalDurationUs = 6_000_000L,
            speechSegmentsDetected = 2
        )
        assertTrue(result.usedCloudGemini)
        assertEquals("hi-Latn", result.detectedLanguage)
        assertEquals(2, result.cues.size)
        assertEquals(400_000L, result.cues[0].startUs)
        assertEquals(2_100_000L, result.cues[0].endUs)
        assertEquals("Aaj hum ek naya reel banayenge", result.cues[0].originalText)
    }
}
