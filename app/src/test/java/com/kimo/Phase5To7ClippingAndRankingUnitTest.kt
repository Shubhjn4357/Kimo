package com.kimo

import com.kimo.domain.analysis.AssetIntelligenceBundle
import com.kimo.domain.analysis.AudioIntelligenceReport
import com.kimo.domain.analysis.AudioSegmentStats
import com.kimo.domain.analysis.MediaProbeReport
import com.kimo.domain.analysis.NormalizedRect
import com.kimo.domain.analysis.ObjectTrack
import com.kimo.domain.analysis.DetectedSubjectKind
import com.kimo.domain.analysis.SceneBoundary
import com.kimo.domain.analysis.SceneTransitionType
import com.kimo.domain.analysis.TrackedObjectObservation
import com.kimo.domain.analysis.VisualQualitySummary
import com.kimo.domain.clipping.ClipCandidate
import com.kimo.domain.clipping.ClipScoringPreset
import com.kimo.domain.clipping.MontageStrategy
import com.kimo.domain.clipping.TargetClipDuration
import com.kimo.domain.media.MediaKind
import com.kimo.domain.media.StudioMediaAsset
import com.kimo.domain.transcription.TranscriptDocument
import com.kimo.domain.transcription.TranscriptSegment
import com.kimo.engine.clipping.ClipCandidateGenerator
import com.kimo.engine.clipping.ClipDeduplicator
import com.kimo.engine.clipping.SemanticBoundaryAnalyzer
import com.kimo.engine.clipranking.ClipScoringEngine
import com.kimo.engine.clipranking.MultiVideoRankerAndMontageBuilder
import com.kimo.engine.semanticanalysis.TextTilingSegmenter
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase5To7ClippingAndRankingUnitTest {

    @Test
    fun textTilingSegmenter_splitsDistinctTopicsDeterministically() = runTest {
        val doc = TranscriptDocument(
            assetId = "vid_1",
            detectedLanguage = "en",
            engineId = "test",
            segments = listOf(
                TranscriptSegment("1", "vid_1", 0, 3000, "Camera lens aperture exposure lighting focus.", "en"),
                TranscriptSegment("2", "vid_1", 3000, 6000, "Sharp lens aperture improves exposure lighting.", "en"),
                TranscriptSegment("3", "vid_1", 6000, 9000, "Aperture exposure camera sensor lighting setup.", "en"),
                TranscriptSegment("4", "vid_1", 9000, 12000, "Baking sourdough bread flour starter yeast oven.", "en"),
                TranscriptSegment("5", "vid_1", 12000, 15000, "Sourdough bread oven temperature flour fermentation.", "en"),
                TranscriptSegment("6", "vid_1", 15000, 18000, "Kneading bread flour yeast crust oven bake.", "en")
            )
        )

        val topics = TextTilingSegmenter(blockSizeSegments = 2).segmentTopics(doc)
        assertTrue("Expected TextTiling to split camera vs baking topics", topics.size >= 2)
    }

    @Test
    fun semanticBoundaryAnalyzer_avoidsCuttingMidSentence() {
        val doc = TranscriptDocument(
            assetId = "v1",
            detectedLanguage = "en",
            engineId = "test",
            segments = listOf(
                TranscriptSegment("s1", "v1", 1000, 5000, "First complete sentence ends cleanly here.", "en"),
                TranscriptSegment("s2", "v1", 5200, 10200, "Second sentence finishes at ten seconds.", "en")
            )
        )
        val snappedStart = SemanticBoundaryAnalyzer.snapStartBoundary(1800L, doc, null, emptyList())
        val snappedEnd = SemanticBoundaryAnalyzer.snapEndBoundary(9200L, 15000L, doc, null, emptyList())
        assertEquals(1000L, snappedStart)
        assertEquals(10200L, snappedEnd)
    }

    @Test
    fun clipScoringEngine_normalizesMissingAudioAndSupportsPresets() {
        val scoringEngine = ClipScoringEngine()
        val silentBundle = buildSampleBundle("silent_broll", hasAudio = false, speechText = "")
        val speechBundle = buildSampleBundle("podcast_clip", hasAudio = true, speechText = "Deep technical breakdown of offline AI models on Android.")

        val candidates = listOf(
            ClipCandidate("c_silent", "silent_broll", 0L, 15_000L, transcriptExcerpt = ""),
            ClipCandidate("c_speech", "podcast_clip", 0L, 15_000L, transcriptExcerpt = "Deep technical breakdown of offline AI models on Android.")
        )
        val bundles = mapOf("silent_broll" to silentBundle, "podcast_clip" to speechBundle)

        val podcastRanked = scoringEngine.scoreCandidates(candidates, bundles, ClipScoringPreset.PODCAST)
        assertEquals("c_speech", podcastRanked.first().candidateId)
        val silentScores = podcastRanked.first { it.candidateId == "c_silent" }
        assertFalse(silentScores.individualScores.containsKey("speechImportance"))
        assertTrue(silentScores.confidence < 0.7f)
    }

    @Test
    fun multiVideoRanker_buildsDiverseMontageAndSuppressesCrossVideoDuplicates() {
        val b1 = buildSampleBundle("v1", true, "Offline video editing without internet keeps your footage private.")
        val b2 = buildSampleBundle("v2", true, "Offline video editing without internet keeps your footage private.") // duplicate take
        val b3 = buildSampleBundle("v3", true, "Color grading and dynamic keyframe motion transforms every travel shot.")

        val gen = ClipCandidateGenerator()
        val scorer = ClipScoringEngine()
        val allCandidates = listOf(
            gen.generateCandidates(b1, emptyList(), TargetClipDuration.SEC_15).first(),
            gen.generateCandidates(b2, emptyList(), TargetClipDuration.SEC_15).first(),
            gen.generateCandidates(b3, emptyList(), TargetClipDuration.SEC_15).first()
        )
        val bundles = mapOf("v1" to b1, "v2" to b2, "v3" to b3)
        val scores = scorer.scoreCandidates(allCandidates, bundles, ClipScoringPreset.BALANCED)
        val assets = mapOf(
            "v1" to StudioMediaAsset("v1", "u1", "take1.mp4", "video/mp4", MediaKind.VIDEO, orderIndex = 0),
            "v2" to StudioMediaAsset("v2", "u2", "take2.mp4", "video/mp4", MediaKind.VIDEO, orderIndex = 1),
            "v3" to StudioMediaAsset("v3", "u3", "travel.mp4", "video/mp4", MediaKind.VIDEO, orderIndex = 2)
        )
        val index = MultiVideoRankerAndMontageBuilder.buildGlobalIndex(allCandidates, scores, assets)
        val montage = MultiVideoRankerAndMontageBuilder.buildMontage(index, MontageStrategy.DIVERSITY)

        assertEquals(2, montage.selectedClips.size)
        assertEquals(1, montage.skippedDuplicateCount)
        assertEquals(2, montage.sourceAssetCount)
    }

    @Test
    fun clipDeduplicator_dropsHeavySameAssetOverlaps() {
        val c1 = ClipCandidate("1", "a1", 0L, 15_000L, boundaryTriggers = listOf("a", "b"))
        val c2 = ClipCandidate("2", "a1", 2_000L, 16_000L, boundaryTriggers = listOf("a"))
        val c3 = ClipCandidate("3", "a1", 20_000L, 35_000L, boundaryTriggers = listOf("a"))
        val deduped = ClipDeduplicator.deduplicateSameAsset(listOf(c1, c2, c3))
        assertEquals(listOf("1", "3"), deduped.map { it.id })
    }

    private fun buildSampleBundle(assetId: String, hasAudio: Boolean, speechText: String): AssetIntelligenceBundle {
        val probe = MediaProbeReport(
            assetId = assetId, durationMs = 20_000L, width = 1920, height = 1080,
            frameRate = 30f, isVariableFrameRate = false, videoCodec = "video/avc",
            audioCodec = if (hasAudio) "audio/mp4a-latm" else null, audioAvailable = hasAudio,
            rotationDegrees = 0, aspectRatio = 16f / 9f, bitrateBps = 4_000_000L
        )
        val audio = if (hasAudio) {
            AudioIntelligenceReport(
                assetId = assetId, avgRmsDb = -18f, peakDb = -4f, estimatedNoiseFloorDb = -48f,
                clippingRatio = 0f, speechCoverageRatio = 0.85f, pauseCount = 2,
                segments = listOf(
                    AudioSegmentStats(0, 5000, -16f, -4f, -48f, 0.9f, false, false, true, false, 7f),
                    AudioSegmentStats(5000, 10000, -19f, -6f, -48f, 0.85f, false, false, true, false, -3f),
                    AudioSegmentStats(10000, 15000, -17f, -5f, -48f, 0.88f, false, true, false, false, 2f)
                )
            )
        } else null
        val transcript = if (speechText.isNotEmpty()) {
            TranscriptDocument(
                assetId = assetId, detectedLanguage = "en", engineId = "test",
                segments = listOf(TranscriptSegment("${assetId}_s0", assetId, 0L, 15_000L, speechText, "en"))
            )
        } else null
        val track = ObjectTrack(
            trackId = "${assetId}_trk", assetId = assetId, kind = DetectedSubjectKind.FACE, label = "Speaker",
            firstSeenMs = 0L, lastSeenMs = 15_000L, avgConfidence = 0.9f, visibilityRatio = 0.9f, motionIntensity = 0.1f,
            observations = listOf(
                TrackedObjectObservation(0L, "d0", NormalizedRect(0.35f, 0.2f, 0.65f, 0.6f), 0.9f),
                TrackedObjectObservation(5_000L, "d1", NormalizedRect(0.36f, 0.2f, 0.66f, 0.6f), 0.9f)
            )
        )
        return AssetIntelligenceBundle(
            assetId = assetId,
            probe = probe,
            scenes = listOf(SceneBoundary("${assetId}_sc0", assetId, 0L, 20_000L, SceneTransitionType.ABRUPT_CUT, 0.9f, 0.1f, 0.1f)),
            audio = audio,
            transcript = transcript,
            tracks = listOf(track),
            visualQuality = VisualQualitySummary(assetId, 0.8f, 0.78f, 0.35f, 0.85f, 0.2f, 0.1f)
        )
    }
}
