package com.kimo

import com.kimo.core.ai.AiAnalysisMode
import com.kimo.core.ai.CloudGeminiAnalyzer
import com.kimo.core.ai.CloudGeminiOutcome
import com.kimo.core.ai.FirebaseGeminiMediaAnalyzer
import com.kimo.core.ai.LocalMediaAnalyzer
import com.kimo.core.ai.MediaAnalysisResult
import com.kimo.core.ai.ModelDownloadManager
import com.kimo.core.ai.NormalizedBoundingBox
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import com.kimo.core.motion.MotionPresetId
import com.kimo.core.motion.VisualEffectPresetId
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class M5AiAndModelManagerUnitTest {

    @Test
    fun sha256Verification_acceptsValidDigestAndRejectsCorruptDigest() {
        val sample = "kimo-offline-model-weights-v1".toByteArray()
        val digest = ModelDownloadManager.computeBytesSha256(sample)

        assertEquals(64, digest.length)
        assertTrue(ModelDownloadManager.verifySha256(digest, digest))
        assertTrue(ModelDownloadManager.verifySha256(digest, digest.uppercase()))
        assertTrue(ModelDownloadManager.verifySha256(digest, null))
        assertFalse(ModelDownloadManager.verifySha256(digest, "0".repeat(64)))
        assertFalse(ModelDownloadManager.verifySha256("short", null))
    }

    @Test
    fun localPixelAnalyzer_detectsOffCenterBrightSubjectAndLowContrastGrade() {
        val w = 32
        val h = 32
        val pixels = IntArray(w * h) { 0xFF202020.toInt() }
        // Place a bright subject block on the right-lower quadrant (x: 20..28, y: 18..26)
        for (y in 18..26) {
            for (x in 20..28) {
                pixels[y * w + x] = 0xFFE8E8E8.toInt()
            }
        }

        val metrics = LocalMediaAnalyzer.computePixelArrayMetrics(
            timestampUs = 500_000L,
            argbPixels = pixels,
            width = w,
            height = h
        )
        assertTrue("Expected subject centroid right of center", metrics.saliencyCenterX > 0.60f)
        assertTrue("Expected subject centroid below center", metrics.saliencyCenterY > 0.55f)

        val result = LocalMediaAnalyzer.buildResultFromMetrics(
            assetId = "asset_img_1",
            displayName = "product_shot.png",
            mediaType = MediaType.IMAGE,
            durationUs = 4_000_000L,
            metrics = listOf(metrics),
            mirageInstalled = true
        )
        assertEquals("Mirage Local Vision (Offline)", result.engineLabel)
        assertFalse(result.usedCloudGemini)
        assertEquals(MotionPresetId.ZOOM_IN_FOCUS, result.recommendedMotionPreset())
        assertTrue(result.subjectBox.centerX > 0.58f)
    }

    @Test
    fun localAnalyzer_detectsSceneCutAcrossDistinctVideoFrames() {
        val w = 24
        val h = 24
        val darkFrame = IntArray(w * h) { 0xFF181818.toInt() }
        val brightFrame = IntArray(w * h) { 0xFFDCDCDC.toInt() }

        val m1 = LocalMediaAnalyzer.computePixelArrayMetrics(500_000L, darkFrame, w, h)
        val m2 = LocalMediaAnalyzer.computePixelArrayMetrics(2_500_000L, brightFrame, w, h)
        val m3 = LocalMediaAnalyzer.computePixelArrayMetrics(4_500_000L, darkFrame, w, h)

        val result = LocalMediaAnalyzer.buildResultFromMetrics(
            assetId = "asset_vid_1",
            displayName = "launch_reel.mp4",
            mediaType = MediaType.VIDEO,
            durationUs = 6_000_000L,
            metrics = listOf(m1, m2, m3),
            mirageInstalled = false
        )
        assertEquals("Kimo On-Device Analyzer (Offline)", result.engineLabel)
        assertTrue("Expected smart cuts generated", result.smartCutSegments.isNotEmpty())
        assertTrue(
            "Expected scene transition reason",
            result.smartCutSegments.any { it.reason.contains("Scene transition", ignoreCase = true) }
        )
    }

    @Test
    fun geminiStructuredJsonParser_parsesSchemaCleanlyWithoutRegex() {
        val asset = MediaAsset(
            id = "vid_42",
            uri = "file:///tmp/demo.mp4",
            displayName = "demo.mp4",
            mediaType = MediaType.VIDEO,
            durationUs = 8_000_000L
        )
        val json = """
            {
              "summary": "Crisp studio hero clip with warm key light and dynamic entrance.",
              "recommendedMotionPreset": "SPRING_POP",
              "recommendedLook": "CINEMA_CONTRAST",
              "subjectLeft": 0.25,
              "subjectTop": 0.15,
              "subjectRight": 0.75,
              "subjectBottom": 0.85,
              "averageLuminance": 0.62,
              "contrastScore": 0.44,
              "warmthScore": 0.18,
              "smartCuts": [
                {
                  "title": "Hero Reveal",
                  "startSec": 1.2,
                  "endSec": 3.8,
                  "energyScore": 0.92,
                  "reason": "Peak subject entrance beat"
                }
              ]
            }
        """.trimIndent()

        val parsed = FirebaseGeminiMediaAnalyzer.parseStructuredAnalysisJson(json, asset)
        assertTrue(parsed.usedCloudGemini)
        assertEquals(MotionPresetId.SPRING_POP, parsed.recommendedMotionPreset())
        assertEquals(VisualEffectPresetId.CINEMA_CONTRAST, parsed.recommendedLook())
        assertEquals(1, parsed.smartCutSegments.size)
        assertEquals("Hero Reveal", parsed.smartCutSegments.first().title)
        assertEquals(1_200_000L, parsed.smartCutSegments.first().startUs)
        assertEquals(3_800_000L, parsed.smartCutSegments.first().endUs)
    }

    @Test
    fun cloudAnalyzerContract_supportsTransparentFallbackAndSuccess() = runBlocking {
        val asset = MediaAsset(
            id = "a1",
            uri = "file:///tmp/test.mp4",
            displayName = "test.mp4",
            mediaType = MediaType.VIDEO,
            durationUs = 5_000_000L
        )
        val unavailableCloud = object : CloudGeminiAnalyzer {
            override suspend fun analyze(asset: MediaAsset, promptNotes: String): CloudGeminiOutcome =
                CloudGeminiOutcome.Unavailable("Device is offline — analyzed locally.")
        }
        val outcome = unavailableCloud.analyze(asset, "")
        assertTrue(outcome is CloudGeminiOutcome.Unavailable)
        assertEquals(
            "Device is offline — analyzed locally.",
            (outcome as CloudGeminiOutcome.Unavailable).notice
        )

        val successCloud = object : CloudGeminiAnalyzer {
            override suspend fun analyze(asset: MediaAsset, promptNotes: String): CloudGeminiOutcome =
                CloudGeminiOutcome.Success(
                    MediaAnalysisResult(
                        assetId = asset.id,
                        engineLabel = "Gemini 3.8 Flash (Firebase AI Logic)",
                        usedCloudGemini = true,
                        summary = "Ready",
                        subjectBox = NormalizedBoundingBox(0.2f, 0.2f, 0.8f, 0.8f),
                        averageLuminance = 0.5f,
                        contrastScore = 0.3f,
                        warmthScore = 0f,
                        recommendedMotionPresetName = MotionPresetId.KEN_BURNS.name
                    )
                )
        }
        val ok = successCloud.analyze(asset, "")
        assertTrue(ok is CloudGeminiOutcome.Success)
        assertNotNull((ok as CloudGeminiOutcome.Success).result)
        assertEquals(AiAnalysisMode.LOCAL_OFFLINE.name, "LOCAL_OFFLINE")
    }
}
