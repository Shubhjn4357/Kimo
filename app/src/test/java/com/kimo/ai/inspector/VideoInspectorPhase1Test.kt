package com.kimo.ai.inspector

import android.graphics.Bitmap
import android.graphics.Color
import com.kimo.core.model.SubtitleCue
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.math.PI
import kotlin.math.sin

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VideoInspectorPhase1Test {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Test
    fun mediaManifestSerializationRoundTripPreservesAllTelemetry() {
        val original = MediaManifest(
            projectId = "proj_barsol_01",
            primarySourceUri = "content://media/video/1",
            durationMs = 12_400L,
            width = 1080,
            height = 1920,
            fps = 30f,
            contactSheetPath = "/tmp/sheet.jpg",
            sampledFrames = listOf(
                SampledFrameEntry(index = 1, timestampMs = 150L, isShotBoundary = true, avgLuma = 0.42f),
                SampledFrameEntry(index = 2, timestampMs = 1150L, isShotBoundary = false, avgLuma = 0.51f)
            ),
            wordTimestamps = listOf(
                WordTimestampToken(word = "STEAL", startMs = 100L, endMs = 450L, isEmphasized = true),
                WordTimestampToken(word = "our", startMs = 450L, endMs = 620L, isEmphasized = false)
            ),
            silenceIntervals = listOf(
                SilenceGapMs(startMs = 1200L, endMs = 1750L, avgDbfs = -52.4f)
            ),
            beatPeaksMs = listOf(1250L, 2500L, 3800L),
            audioRmsEnvelope = listOf(
                AudioEnergyRmsSample(timeMs = 0L, rmsLinear = 0.35f, dbfs = -9.1f)
            ),
            subjectBounds = SubjectSafeZone(
                left = 0.25f,
                top = 0.16f,
                right = 0.74f,
                bottom = 0.66f,
                confidence = 0.94f,
                hasDetectedFace = true
            ),
            frameSubjectBounds = mapOf(
                150L to SubjectSafeZone(0.26f, 0.18f, 0.72f, 0.64f, 0.92f, true)
            )
        )

        val encoded = json.encodeToString(original)
        val decoded = json.decodeFromString<MediaManifest>(encoded)

        assertEquals(original, decoded)
        assertEquals("STEAL our", decoded.transcriptText)
        assertEquals(listOf(150L), decoded.shotBoundaryTimestampsMs)
    }

    @Test
    fun rmsEnvelopeAndSilenceDetectorDetectDeadAirAndBeatOnsets() {
        val sampleRate = 16_000
        val durationSec = 3
        val totalSamples = sampleRate * durationSec
        val pcm = ShortArray(totalSamples)

        // 0.0s .. 0.8s: loud speech/beat (~0.55 amplitude)
        // 0.8s .. 1.6s: dead air silence (0 amplitude -> 800ms > 280ms below -38dBFS)
        // 1.6s .. 2.4s: sharp drum/word hit + sustained speech
        // 2.4s .. 3.0s: quiet silence
        for (i in 0 until totalSamples) {
            val sec = i.toDouble() / sampleRate.toDouble()
            val amp = when {
                sec < 0.8 -> 0.45 * sin(2.0 * PI * 320.0 * sec)
                sec < 1.6 -> 0.0005 // -66 dBFS dead air
                sec < 1.75 -> 0.85 * sin(2.0 * PI * 140.0 * sec) // crisp onset spike
                sec < 2.4 -> 0.30 * sin(2.0 * PI * 280.0 * sec)
                else -> 0.0003
            }
            pcm[i] = (amp * 32767.0).toInt().toShort()
        }

        val envelope = InspectorSignalMath.computeRmsEnvelope(pcm, sampleRate, windowMs = 50)
        assertEquals(60, envelope.size)

        val silences = InspectorSignalMath.detectSilenceIntervals(
            envelope = envelope,
            windowMs = 50,
            thresholdDbfs = -38f,
            minDurationMs = 280L
        )
        assertTrue("Expected at least 2 silence gaps, got $silences", silences.size >= 2)
        assertTrue("First silence should fall inside 0.8..1.6s", silences.first().startMs in 750L..900L)
        assertTrue("First silence should be >= 280ms", silences.first().durationMs >= 280L)

        val beats = InspectorSignalMath.detectBeatPeaksMs(envelope, minSpacingMs = 250L)
        assertTrue("Expected onset spike near 1.6s, got beats=$beats", beats.any { it in 1500L..1800L })
    }

    @Test
    fun wordTokenizationAlignsWithSubtitlesAndFlagsEmphasis() {
        val cues = listOf(
            SubtitleCue(
                id = "c1",
                startUs = 0L,
                endUs = 1_200_000L,
                originalText = "Steal our edits!"
            )
        )
        val envelope = listOf(
            AudioEnergyRmsSample(0L, 0.25f, -12f),
            AudioEnergyRmsSample(200L, 0.72f, -2.8f),
            AudioEnergyRmsSample(600L, 0.22f, -13f),
            AudioEnergyRmsSample(900L, 0.80f, -1.9f)
        )

        val tokens = InspectorSignalMath.tokenizeSubtitlesToWords(cues, envelope)
        assertEquals(3, tokens.size)
        assertEquals("Steal", tokens[0].word)
        assertEquals("edits!", tokens[2].word)
        assertTrue("Expected 'edits!' to be emphasized", tokens[2].isEmphasized)
        assertTrue("Tokens should progress monotonically", tokens[0].endMs <= tokens[1].startMs && tokens[1].endMs <= tokens[2].startMs)
    }

    @Test
    fun contactSheetBuilderStitchesTwelveFramesTo360x640Jpeg() {
        val frames = List(12) { idx ->
            val bmp = Bitmap.createBitmap(180, 320, Bitmap.Config.ARGB_8888).apply {
                eraseColor(if (idx % 2 == 0) Color.DKGRAY else Color.rgb(180, 40, 30))
            }
            ContactSheetBuilder.SheetFrameInput(
                index = idx + 1,
                timestampMs = idx * 1000L,
                bitmap = bmp,
                isShotBoundary = idx == 0 || idx == 5
            )
        }
        val outFile = File(tempFolder.root, "sheet_test.jpg")
        val sheet = ContactSheetBuilder.buildContactSheet(frames, outFile)

        assertEquals(360, sheet.width)
        assertEquals(640, sheet.height)
        assertTrue(outFile.exists() && outFile.length() > 1000L)

        frames.forEach { it.bitmap.recycle() }
        sheet.recycle()
    }

    @Test
    fun subjectSafeZoneRecommendsNonOverlappingCaptionAndSideAnchors() {
        val leftSpeaker = SubjectSafeZone(
            left = 0.12f,
            top = 0.14f,
            right = 0.44f,
            bottom = 0.62f,
            hasDetectedFace = true
        )
        assertTrue(leftSpeaker.recommendedCaptionY() > leftSpeaker.bottom)
        assertEquals(0.78f, leftSpeaker.recommendedSideCardAnchorX(), 0.01f)
        assertTrue(leftSpeaker.recommendedBehindHeadlineY() in 0.18f..0.48f)
    }
}
