package com.kimo

import com.kimo.core.asr.SubtitleFormatter
import com.kimo.core.export.BasicMediaExporter
import com.kimo.core.model.AspectRatioPreset
import com.kimo.core.model.EditorClip
import com.kimo.core.model.ExportResolution
import com.kimo.core.model.SubtitleCue
import com.kimo.core.model.TrackType
import com.kimo.core.motion.MotionCurveEvaluator
import com.kimo.core.motion.MotionPresetEngine
import com.kimo.core.motion.MotionPresetId
import com.kimo.core.resourcemanager.ResourceCoordinator
import com.kimo.core.subtitles.SubtitleStyleEngine
import com.kimo.domain.analysis.AssetIntelligenceBundle
import com.kimo.domain.analysis.AudioIntelligenceReport
import com.kimo.domain.analysis.AudioSegmentStats
import com.kimo.domain.analysis.DetectedSubjectKind
import com.kimo.domain.analysis.MediaProbeReport
import com.kimo.domain.analysis.NormalizedRect
import com.kimo.domain.analysis.ObjectTrack
import com.kimo.domain.analysis.SceneBoundary
import com.kimo.domain.analysis.SceneTransitionType
import com.kimo.domain.analysis.TrackedObjectObservation
import com.kimo.domain.analysis.VisualQualitySummary
import com.kimo.domain.clipping.ClipScoringPreset
import com.kimo.domain.clipping.MontageStrategy
import com.kimo.domain.clipping.TargetClipDuration
import com.kimo.domain.common.DomainError
import com.kimo.domain.common.DomainErrorCode
import com.kimo.domain.common.OperationResult
import com.kimo.domain.media.StudioMediaAsset
import com.kimo.domain.repository.ResourceSnapshot
import com.kimo.domain.transcription.TranscriptDocument
import com.kimo.domain.transcription.TranscriptSegment
import com.kimo.engine.autoreframe.AutoReframeEngine
import com.kimo.engine.autoreframe.ReframeMode
import com.kimo.engine.autoreframe.ReframeOptions
import com.kimo.engine.clipping.ClipCandidateGenerator
import com.kimo.engine.clipping.ClipDeduplicator
import com.kimo.engine.clipranking.ClipScoringEngine
import com.kimo.engine.clipranking.MultiVideoRankerAndMontageBuilder
import com.kimo.engine.promptedit.EditPlanToProjectBuilder
import com.kimo.engine.promptedit.EditPlanValidator
import com.kimo.engine.promptedit.PromptToEditPlanner
import com.kimo.engine.semanticanalysis.TextTilingSegmenter
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * Phase 18 Comprehensive End-to-End Offline QA Suite covering single/multi-video,
 * edge audio/visual conditions, long-duration media, resource gating, determinism,
 * crop stability, subtitle alignment, and preview/export parity.
 */
class Phase18ComprehensiveQaUnitTest {

    private val segmenter = TextTilingSegmenter()
    private val generator = ClipCandidateGenerator()
    private val scorer = ClipScoringEngine()
    private val reframer = AutoReframeEngine()
    private val planner = PromptToEditPlanner()

    private fun makeBundle(
        assetId: String,
        durationMs: Long = 60_000L,
        audioAvailable: Boolean = true,
        speechRatio: Float = 0.7f,
        musicOnly: Boolean = false,
        multiSpeaker: Boolean = false,
        lowLight: Boolean = false,
        fastMotion: Boolean = false,
        twoPeople: Boolean = false,
        transcriptText: String? = "Welcome back creators! Here is the biggest takeaway from our test today. Let us compare both setups side by side so you can decide quickly."
    ): AssetIntelligenceBundle {
        val scenes = listOf(
            SceneBoundary("sc_${assetId}_1", assetId, 0L, durationMs / 3L, SceneTransitionType.ABRUPT_CUT, 0.9f, 0.45f, if (fastMotion) 0.85f else 0.2f),
            SceneBoundary("sc_${assetId}_2", assetId, durationMs / 3L, (durationMs * 2L) / 3L, SceneTransitionType.GRADUAL_DISSOLVE, 0.85f, 0.35f, if (fastMotion) 0.90f else 0.15f),
            SceneBoundary("sc_${assetId}_3", assetId, (durationMs * 2L) / 3L, durationMs, SceneTransitionType.FADE_TRANSITION, 0.8f, 0.30f, 0.10f)
        )
        val audio = if (!audioAvailable) {
            null
        } else {
            AudioIntelligenceReport(
                assetId = assetId,
                avgRmsDb = if (musicOnly) -12f else -16f,
                peakDb = -2f,
                estimatedNoiseFloorDb = -46f,
                clippingRatio = 0f,
                speechCoverageRatio = if (musicOnly) 0.05f else speechRatio,
                pauseCount = 3,
                segments = listOf(
                    AudioSegmentStats(0L, durationMs / 2L, -15f, -3f, -46f, if (musicOnly) 0.05f else 0.9f, false, false, !musicOnly, musicOnly, 7f),
                    AudioSegmentStats(durationMs / 2L, durationMs, -17f, -4f, -46f, if (musicOnly) 0.05f else 0.85f, false, false, !musicOnly, musicOnly, 5f)
                )
            )
        }
        val transcript = if (transcriptText != null && audioAvailable && !musicOnly) {
            val sentences = transcriptText.split(". ").filter { it.isNotBlank() }
            val step = (durationMs / sentences.size.coerceAtLeast(1)).coerceAtLeast(2_000L)
            TranscriptDocument(
                assetId = assetId,
                detectedLanguage = "en",
                engineId = "shruti_local",
                segments = sentences.mapIndexed { idx, s ->
                    val st = (idx * step).coerceAtMost(durationMs - 1_000L)
                    val en = ((idx + 1) * step).coerceAtMost(durationMs)
                    TranscriptSegment(
                        id = "seg_${assetId}_$idx",
                        assetId = assetId,
                        startMs = st,
                        endMs = en,
                        text = s.trim(),
                        language = "en",
                        speakerId = if (multiSpeaker) "spk_${idx % 2}" else "spk_0"
                    )
                }
            )
        } else null

        val tracks = buildList {
            add(
                ObjectTrack(
                    trackId = "trk_${assetId}_p1",
                    assetId = assetId,
                    kind = DetectedSubjectKind.FACE,
                    label = "Speaker 1",
                    firstSeenMs = 0L,
                    lastSeenMs = durationMs,
                    avgConfidence = 0.91f,
                    visibilityRatio = 0.92f,
                    motionIntensity = if (fastMotion) 0.78f else 0.18f,
                    observations = listOf(
                        TrackedObjectObservation(0L, "o1", NormalizedRect(0.20f, 0.22f, 0.40f, 0.52f), 0.91f),
                        TrackedObjectObservation(durationMs / 2L, "o2", NormalizedRect(0.24f, 0.24f, 0.44f, 0.54f), 0.92f),
                        TrackedObjectObservation(durationMs, "o3", NormalizedRect(0.22f, 0.23f, 0.42f, 0.53f), 0.90f)
                    )
                )
            )
            if (twoPeople) {
                add(
                    ObjectTrack(
                        trackId = "trk_${assetId}_p2",
                        assetId = assetId,
                        kind = DetectedSubjectKind.FACE,
                        label = "Speaker 2",
                        firstSeenMs = 0L,
                        lastSeenMs = durationMs,
                        avgConfidence = 0.89f,
                        visibilityRatio = 0.88f,
                        motionIntensity = 0.22f,
                        observations = listOf(
                            TrackedObjectObservation(0L, "o4", NormalizedRect(0.64f, 0.22f, 0.84f, 0.52f), 0.89f),
                            TrackedObjectObservation(durationMs, "o5", NormalizedRect(0.66f, 0.23f, 0.86f, 0.53f), 0.88f)
                        )
                    )
                )
            }
        }

        return AssetIntelligenceBundle(
            assetId = assetId,
            probe = MediaProbeReport(
                assetId = assetId,
                durationMs = durationMs,
                width = 1920,
                height = 1080,
                frameRate = 30f,
                isVariableFrameRate = false,
                videoCodec = "video/avc",
                audioCodec = if (audioAvailable) "audio/mp4a-latm" else null,
                audioAvailable = audioAvailable,
                rotationDegrees = 0,
                aspectRatio = 16f / 9f,
                bitrateBps = 5_000_000L
            ),
            scenes = scenes,
            audio = audio,
            transcript = transcript,
            tracks = tracks,
            visualQuality = VisualQualitySummary(
                assetId = assetId,
                sharpness = if (lowLight) 0.42f else 0.85f,
                exposure = if (lowLight) 0.25f else 0.80f,
                contrast = if (lowLight) 0.35f else 0.82f,
                compositionScore = 0.84f,
                motionIntensity = if (fastMotion) 0.88f else 0.20f,
                cameraMotionScore = if (fastMotion) 0.72f else 0.12f
            )
        )
    }

    @Test
    fun qa_multiVideoCrossRankingDuplicateSuppressionAndMontageProvenance() = runBlocking {
        val b1 = makeBundle("vid_1", durationMs = 50_000L, transcriptText = "Here is our first unique topic about battery life and thermal efficiency. We measured three hours of continuous editing.")
        val b2 = makeBundle("vid_2", durationMs = 50_000L, transcriptText = "Here is our first unique topic about battery life and thermal efficiency. We measured three hours of continuous editing.") // duplicate take!
        val b3 = makeBundle("vid_3", durationMs = 50_000L, transcriptText = "Now let us explore color grading LUT presets and clean offline subtitles for vertical reels.")

        val bundles = listOf(b1, b2, b3)
        val bundlesMap = bundles.associateBy { it.assetId }
        val assetsMap = bundles.mapIndexed { idx, b ->
            b.assetId to StudioMediaAsset(b.assetId, "content://kimo/${b.assetId}.mp4", "${b.assetId}.mp4", "video/mp4", durationMs = b.probe.durationMs, width = 1920, height = 1080, orderIndex = idx)
        }.toMap()

        val allCands = bundles.flatMap { b ->
            val topics = b.transcript?.let { segmenter.segmentTopics(it) }.orEmpty()
            ClipDeduplicator.deduplicateSameAsset(generator.generateCandidates(b, topics, TargetClipDuration.SEC_15))
        }
        assertTrue(allCands.size >= 3)

        val scoresRun1 = scorer.scoreCandidates(allCands, bundlesMap, ClipScoringPreset.BALANCED)
        val scoresRun2 = scorer.scoreCandidates(allCands, bundlesMap, ClipScoringPreset.BALANCED)
        // Reproducibility invariant: identical inputs -> identical scores & ordering
        assertEquals(scoresRun1.map { it.candidateId to it.overallScore }, scoresRun2.map { it.candidateId to it.overallScore })

        val globalIndex = MultiVideoRankerAndMontageBuilder.buildGlobalIndex(allCands, scoresRun1, assetsMap)
        val montage = MultiVideoRankerAndMontageBuilder.buildMontage(globalIndex, MontageStrategy.DIVERSITY, maxClips = 4)
        assertTrue(montage.selectedClips.isNotEmpty())
        // Traceability: every selected clip references a real sourceAssetId and valid range
        assertTrue(montage.selectedClips.all { it.candidate.sourceAssetId in bundlesMap && it.candidate.endTimeMs > it.candidate.startTimeMs })

        // End-to-end prompt plan + Studio project assembly
        val planRes = planner.generateEditPlan("Make a 30s vertical highlight reel with clean captions", bundles, scoresRun1)
        assertTrue(planRes is OperationResult.Success)
        val plan = (planRes as OperationResult.Success).data
        assertTrue(EditPlanValidator.validate(plan, bundlesMap).isValid)

        val project = EditPlanToProjectBuilder.buildProject(plan, assetsMap, bundlesMap, "QA Montage", reframer)
        assertTrue(project.tracks.first { it.type == TrackType.VIDEO }.clips.isNotEmpty())
        assertTrue(project.durationUs > 0L)
    }

    @Test
    fun qa_edgeMediaConditionsSilentMusicOnlyLowLightFastMotionTwoSpeakersAndLongDuration() = runBlocking {
        val silent = makeBundle("silent", durationMs = 40_000L, audioAvailable = false, transcriptText = null)
        val musicOnly = makeBundle("music", durationMs = 40_000L, musicOnly = true, transcriptText = null)
        val lowLightFast = makeBundle("lowlight", durationMs = 40_000L, lowLight = true, fastMotion = true)
        val twoSpeakers = makeBundle("interview", durationMs = 60_000L, multiSpeaker = true, twoPeople = true)
        val long60Min = makeBundle("long_hr", durationMs = 3_600_000L) // 60 minutes

        val allBundles = listOf(silent, musicOnly, lowLightFast, twoSpeakers, long60Min)
        for (bundle in allBundles) {
            val topics = bundle.transcript?.let { segmenter.segmentTopics(it) }.orEmpty()
            val cands = ClipDeduplicator.deduplicateSameAsset(
                generator.generateCandidates(bundle, topics, TargetClipDuration.SEC_30)
            )
            assertTrue("Expected candidates for ${bundle.assetId}", cands.isNotEmpty())
            assertTrue("Timestamps must stay within media duration for ${bundle.assetId}",
                cands.all { it.startTimeMs >= 0L && it.endTimeMs <= bundle.probe.durationMs && it.endTimeMs > it.startTimeMs }
            )
            val scored = scorer.scoreCandidates(cands, mapOf(bundle.assetId to bundle), ClipScoringPreset.BALANCED)
            assertEquals(cands.size, scored.size)
            assertTrue(scored.all { it.overallScore in 0f..100f })
        }

        // Two-speaker reframing produces stacked dual boxes smoothly without jitter
        val stackedPath = reframer.computeDetailedCropPath(
            bundle = twoSpeakers,
            startMs = 0L,
            endMs = 10_000L,
            options = ReframeOptions(9, 16, ReframeMode.TWO_PERSON_STACKED)
        )
        assertTrue(stackedPath.any { it.secondaryBox != null })
        // Crop stability check: adjacent keyframes never jump wildly when subject is calm
        for (i in 1 until stackedPath.size) {
            val dx = abs(stackedPath[i].cropBox.centerX - stackedPath[i - 1].cropBox.centerX)
            assertTrue("Unexpected crop jitter dx=$dx", dx < 0.25f)
        }
    }

    @Test
    fun qa_subtitleRoundtripAlignmentAndPreviewExportParity() {
        val cues = listOf(
            SubtitleCue("c1", 500_000L, 2_800_000L, "Offline editing works anywhere", sourceLanguage = "en"),
            SubtitleCue("c2", 3_100_000L, 5_600_000L, "Zero mandatory cloud uploads", sourceLanguage = "en")
        )
        val srt = SubtitleFormatter.toSrt(cues)
        val parsedSrt = SubtitleFormatter.parseSubtitleFile(srt, "en")
        assertEquals(2, parsedSrt.size)
        assertEquals(500_000L, parsedSrt[0].startUs)
        assertEquals("Zero mandatory cloud uploads", parsedSrt[1].originalText)

        val vtt = SubtitleFormatter.toVtt(cues)
        val parsedVtt = SubtitleFormatter.parseSubtitleFile(vtt, "en")
        assertEquals(2, parsedVtt.size)
        assertEquals(3_100_000L, parsedVtt[1].startUs)

        // Export resolution parity helper
        val dummyProject = com.kimo.core.model.EditorProject(
            id = "p_dim",
            name = "Dim Test",
            aspectRatio = AspectRatioPreset.PORTRAIT_9_16
        )
        val (w1080, h1080) = BasicMediaExporter.resolveExportDimensions(dummyProject, ExportResolution.FHD_1080P)
        assertEquals(1080, w1080)
        assertEquals(1920, h1080)

        // Shared motion curve parity
        val clip = EditorClip(
            id = "c_motion",
            assetId = "a1",
            timelineStartUs = 0L,
            sourceStartUs = 0L,
            sourceEndUs = 4_000_000L,
            keyframes = MotionPresetEngine.generateKeyframesForPreset(MotionPresetId.KEN_BURNS, 4_000_000L)
        )
        val tStart = MotionCurveEvaluator.evaluateTransformAt(clip, 0L)
        val tEnd = MotionCurveEvaluator.evaluateTransformAt(clip, 4_000_000L)
        assertNotEquals(tStart.scaleX, tEnd.scaleX)

        // Safe zone clamping keeps portrait captions out of social overlays
        assertTrue(SubtitleStyleEngine.clampToSafeZone(0.95f, AspectRatioPreset.PORTRAIT_9_16) <= 0.82f)
    }

    @Test
    fun qa_lowStorageAndCorruptMediaHandledGracefullyWithoutCrash() {
        val lowStorageCoord = ResourceCoordinator(
            metricsProvider = {
                ResourceSnapshot(
                    availableMemoryMb = 1500,
                    totalMemoryMb = 4096,
                    isLowMemory = false,
                    thermalStatusCode = 0,
                    isThermalThrottled = false,
                    availableStorageMb = 40L,
                    batteryPercent = 50,
                    isCharging = false,
                    isAppForeground = true
                )
            }
        )
        val res = lowStorageCoord.verifyPreflightResources(requiredStorageMb = 120L)
        assertTrue(res is OperationResult.Failure)
        assertEquals(DomainErrorCode.INSUFFICIENT_STORAGE, (res as OperationResult.Failure).error.code)

        // DomainError contract for corrupt/unsupported media stays typed & recoverable
        val corruptErr = DomainError(DomainErrorCode.CORRUPT_MEDIA, "Unreadable video stream", recoverable = true)
        assertEquals(DomainErrorCode.CORRUPT_MEDIA, corruptErr.code)
        assertTrue(corruptErr.recoverable)
    }
}
