package com.kimo

import com.kimo.domain.analysis.NormalizedRect
import com.kimo.domain.analysis.SceneTransitionType
import com.kimo.engine.FrameDetectionSample
import com.kimo.engine.audioanalysis.LocalAudioIntelligenceEngine
import com.kimo.engine.facetracking.TemporalObjectTracker
import com.kimo.engine.scenedetection.AdaptiveSceneDetector
import com.kimo.engine.vision.LocalVisionIntelligenceEngine
import kotlin.math.PI
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase4IntelligenceUnitTest {

    @Test
    fun adaptiveSceneDetector_identifiesAbruptCutAndFade() {
        val w = 16
        val h = 16
        val darkPixels = IntArray(w * h) { 0xFF0A0A0A.toInt() }
        val brightPixels = IntArray(w * h) { 0xFFF0F0F0.toInt() }
        val midPixels = IntArray(w * h) { 0xFF707070.toInt() }

        val frames = listOf(
            AdaptiveSceneDetector.argbToSampledFrame(0L, w, h, darkPixels),
            AdaptiveSceneDetector.argbToSampledFrame(1_500L, w, h, brightPixels),
            AdaptiveSceneDetector.argbToSampledFrame(3_200L, w, h, midPixels)
        )

        val scenes = AdaptiveSceneDetector.detectScenesFromFrames("asset_1", 5_000L, frames)
        assertTrue("Expected at least 2 scenes across abrupt brightness change", scenes.size >= 2)
        assertTrue(scenes.any { it.transitionType == SceneTransitionType.FADE_TRANSITION || it.transitionType == SceneTransitionType.ABRUPT_CUT })
    }

    @Test
    fun localAudioIntelligenceEngine_detectsSpeechBurstsPausesAndClipping() {
        val sr = 16_000
        val totalSamples = sr * 4 // 4 seconds
        val samples = ShortArray(totalSamples)
        for (i in 0 until totalSamples) {
            val sec = i / sr.toFloat()
            samples[i] = when {
                sec < 1.0f -> (sin(2.0 * PI * 440.0 * i / sr) * 14_000.0).toInt().toShort()
                sec < 2.2f -> ((i % 7) - 3).toShort() // quiet pause
                sec < 3.0f -> Short.MAX_VALUE // clipping burst
                else -> (sin(2.0 * PI * 620.0 * i / sr) * 10_000.0).toInt().toShort()
            }
        }

        val report = LocalAudioIntelligenceEngine.analyzePcmSamples("a1", samples, sr)
        assertTrue("Expected at least 1 detected pause", report.pauseCount >= 1)
        assertTrue("Expected clipping segment detection", report.segments.any { it.isClipping })
        assertTrue("Expected speech/active coverage > 0", report.speechCoverageRatio > 0f)
    }

    @Test
    fun temporalTracker_maintainsPersistentTrackIdAcrossMovedAndOccludedFrames() {
        val tracker = TemporalObjectTracker(maxOcclusionGapMs = 1_500L)
        val samples = listOf(
            FrameDetectionSample(
                timestampMs = 0L,
                faces = listOf(NormalizedRect(0.30f, 0.20f, 0.50f, 0.50f)),
                persons = emptyList(),
                objects = emptyList(),
                sharpness = 0.8f,
                exposure = 0.7f,
                contrast = 0.4f,
                motionIntensity = 0.1f
            ),
            FrameDetectionSample(
                timestampMs = 400L,
                faces = listOf(NormalizedRect(0.33f, 0.21f, 0.53f, 0.51f)),
                persons = emptyList(),
                objects = emptyList(),
                sharpness = 0.8f,
                exposure = 0.7f,
                contrast = 0.4f,
                motionIntensity = 0.1f
            ),
            // Occlusion frame (empty detection for 500ms)
            FrameDetectionSample(
                timestampMs = 900L,
                faces = emptyList(),
                persons = emptyList(),
                objects = emptyList(),
                sharpness = 0.8f,
                exposure = 0.7f,
                contrast = 0.4f,
                motionIntensity = 0.1f
            ),
            FrameDetectionSample(
                timestampMs = 1_300L,
                faces = listOf(NormalizedRect(0.36f, 0.22f, 0.56f, 0.52f)),
                persons = emptyList(),
                objects = emptyList(),
                sharpness = 0.8f,
                exposure = 0.7f,
                contrast = 0.4f,
                motionIntensity = 0.1f
            )
        )

        val tracks = tracker.associateTracks("asset_trk", samples)
        assertEquals("Should associate all 3 observations into 1 continuous TrackId", 1, tracks.size)
        assertEquals(3, tracks.first().observations.size)
        assertTrue(tracks.first().observations.last().velocityX > 0f)
    }

    @Test
    fun localVisionPixelAnalyzer_scoresSharpnessAndContrast() {
        val w = 16
        val h = 16
        val checkerboard = IntArray(w * h) { idx ->
            val x = idx % w
            val y = idx / w
            if ((x + y) % 2 == 0) 0xFFFAFAFA.toInt() else 0xFF101010.toInt()
        }
        val (sample, _) = LocalVisionIntelligenceEngine.analyzePixelBuffer(0L, checkerboard, w, h)
        assertTrue(sample.sharpness > 0.5f)
        assertTrue(sample.contrast > 0.35f)
    }
}
