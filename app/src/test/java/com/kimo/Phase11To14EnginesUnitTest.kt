package com.kimo

import com.kimo.core.asr.SubtitleFormatter
import com.kimo.core.model.AspectRatioPreset
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.EffectSpec
import com.kimo.core.model.Keyframe
import com.kimo.core.model.KeyframeProperty
import com.kimo.core.model.TrackType
import com.kimo.core.model.TransformSpec
import com.kimo.core.motion.MotionCurveEvaluator
import com.kimo.core.motion.MotionPresetEngine
import com.kimo.core.motion.MotionPresetId
import com.kimo.core.subtitles.SubtitleStyleEngine
import com.kimo.core.timeline.TimelineEngine
import com.kimo.domain.analysis.AssetIntelligenceBundle
import com.kimo.domain.analysis.AudioIntelligenceReport
import com.kimo.domain.analysis.AudioSegmentStats
import com.kimo.domain.analysis.DetectedSubjectKind
import com.kimo.domain.analysis.MediaProbeReport
import com.kimo.domain.analysis.NormalizedRect
import com.kimo.domain.analysis.ObjectTrack
import com.kimo.domain.analysis.TrackedObjectObservation
import com.kimo.domain.analysis.VisualQualitySummary
import com.kimo.domain.clipping.ClipScore
import com.kimo.domain.common.OperationResult
import com.kimo.domain.media.StudioMediaAsset
import com.kimo.domain.transcription.TranscriptDocument
import com.kimo.domain.transcription.TranscriptSegment
import com.kimo.engine.autoreframe.AutoReframeEngine
import com.kimo.engine.autoreframe.ReframeMode
import com.kimo.engine.autoreframe.ReframeOptions
import com.kimo.engine.promptedit.EditPlanToProjectBuilder
import com.kimo.engine.promptedit.EditPlanValidator
import com.kimo.engine.promptedit.PromptToEditPlanner
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class Phase11To14EnginesUnitTest {

    private fun sampleBundle(assetId: String = "asset_1"): AssetIntelligenceBundle {
        val faceTrack = ObjectTrack(
            trackId = "trk_face_1",
            assetId = assetId,
            kind = DetectedSubjectKind.FACE,
            label = "Face 1",
            firstSeenMs = 0L,
            lastSeenMs = 15_000L,
            avgConfidence = 0.92f,
            visibilityRatio = 0.95f,
            motionIntensity = 0.25f,
            observations = listOf(
                TrackedObjectObservation(0L, "d1", NormalizedRect(0.15f, 0.20f, 0.35f, 0.50f), 0.92f),
                TrackedObjectObservation(7_500L, "d2", NormalizedRect(0.65f, 0.22f, 0.85f, 0.52f), 0.94f),
                TrackedObjectObservation(15_000L, "d3", NormalizedRect(0.40f, 0.25f, 0.60f, 0.55f), 0.91f)
            )
        )
        val secondFace = ObjectTrack(
            trackId = "trk_face_2",
            assetId = assetId,
            kind = DetectedSubjectKind.FACE,
            label = "Face 2",
            firstSeenMs = 0L,
            lastSeenMs = 15_000L,
            avgConfidence = 0.88f,
            visibilityRatio = 0.90f,
            motionIntensity = 0.15f,
            observations = listOf(
                TrackedObjectObservation(0L, "e1", NormalizedRect(0.68f, 0.25f, 0.88f, 0.55f), 0.88f),
                TrackedObjectObservation(15_000L, "e2", NormalizedRect(0.70f, 0.25f, 0.90f, 0.55f), 0.89f)
            )
        )
        return AssetIntelligenceBundle(
            assetId = assetId,
            probe = MediaProbeReport(
                assetId = assetId,
                durationMs = 20_000L,
                width = 1920,
                height = 1080,
                frameRate = 30f,
                isVariableFrameRate = false,
                videoCodec = "video/avc",
                audioCodec = "audio/mp4a-latm",
                audioAvailable = true,
                rotationDegrees = 0,
                aspectRatio = 16f / 9f,
                bitrateBps = 6_000_000L
            ),
            scenes = emptyList(),
            audio = AudioIntelligenceReport(
                assetId = assetId,
                avgRmsDb = -16f,
                peakDb = -3f,
                estimatedNoiseFloorDb = -48f,
                clippingRatio = 0f,
                speechCoverageRatio = 0.85f,
                pauseCount = 2,
                segments = listOf(
                    AudioSegmentStats(0L, 12_000L, -15f, -3f, -48f, 0.92f, false, false, true, false, 6f)
                )
            ),
            transcript = TranscriptDocument(
                assetId = assetId,
                detectedLanguage = "en",
                engineId = "shruti_local",
                segments = listOf(
                    TranscriptSegment("s1", assetId, 500L, 4_500L, "Here is the key idea that changes everything", "en"),
                    TranscriptSegment("s2", assetId, 4_800L, 9_500L, "for creators making daily videos.", "en")
                )
            ),
            tracks = listOf(faceTrack, secondFace),
            visualQuality = VisualQualitySummary(assetId, 0.82f, 0.78f, 0.80f, 0.85f, 0.35f, 0.25f)
        )
    }

    @Test
    fun phase11_autoReframeTracksSmoothlySupportsStackedAndPreservesManualOverrides() {
        val engine = AutoReframeEngine()
        val bundle = sampleBundle()
        val manualBox = NormalizedRect(0.05f, 0.10f, 0.40f, 0.90f)

        val path = engine.computeDetailedCropPath(
            bundle = bundle,
            startMs = 0L,
            endMs = 10_000L,
            options = ReframeOptions(
                targetAspectWidth = 9,
                targetAspectHeight = 16,
                mode = ReframeMode.ACTIVE_SPEAKER,
                manualOverrides = mapOf(5_000L to manualBox)
            )
        )
        assertTrue(path.size >= 2)
        // Crop box stays strictly inside [0, 1] bounds
        assertTrue(path.all { it.cropBox.left >= 0f && it.cropBox.right <= 1f && it.cropBox.top >= 0f && it.cropBox.bottom <= 1f })
        // Manual override is preserved
        val overrideFrame = path.firstOrNull { it.layoutMode == ReframeMode.MANUAL_OVERRIDE.name }
        assertNotNull(overrideFrame)
        assertEquals(manualBox.left, overrideFrame!!.cropBox.left, 0.01f)

        // Two-person stacked mode emits secondaryBox
        val stacked = engine.computeCropPath(
            bundle = bundle,
            targetAspectWidth = 9,
            targetAspectHeight = 16,
            startMs = 0L,
            endMs = 4_000L,
            preferTwoPersonStacked = true
        )
        assertTrue(stacked.any { it.secondaryBox != null && it.layoutMode == ReframeMode.TWO_PERSON_STACKED.name })
    }

    @Test
    fun phase12_vttAndSrtImportAndSafeZoneClampingWorkAccurately() {
        val vtt = """
            WEBVTT

            1
            00:00.500 --> 00:02.750
            Hello <b>world</b>

            2
            00:00:03.000 --> 00:00:05.500
            Second caption line
        """.trimIndent()
        val parsed = SubtitleFormatter.parseSubtitleFile(vtt, sourceLanguage = "en")
        assertEquals(2, parsed.size)
        assertEquals("Hello world", parsed[0].originalText)
        assertEquals(500_000L, parsed[0].startUs)
        assertEquals(2_750_000L, parsed[0].endUs)
        assertEquals(3_000_000L, parsed[1].startUs)

        val clamped = SubtitleStyleEngine.clampToSafeZone(0.98f, AspectRatioPreset.PORTRAIT_9_16)
        assertTrue(clamped <= 0.82f)
    }

    @Test
    fun phase13_promptToEditPlannerProducesValidatedPlanAndBuildsEditableProject() = runBlocking {
        val bundle = sampleBundle("asset_1")
        val score = ClipScore(
            candidateId = "cand_1",
            overallScore = 88f,
            individualScores = mapOf("speechImportance" to 92f, "visualQuality" to 84f),
            confidence = 0.9f,
            positiveSignals = listOf("Clear speech"),
            negativeSignals = emptyList(),
            startTimeMs = 500L,
            endTimeMs = 9_500L,
            sourceAssetId = "asset_1",
            explanation = "Strong opening hook with clear audio."
        )
        val planner = PromptToEditPlanner()
        val result = planner.generateEditPlan(
            prompt = "Make a 20s vertical highlight reel with bold hormozi captions and punchy zoom",
            bundles = listOf(bundle),
            rankedScores = listOf(score)
        )
        assertTrue(result is OperationResult.Success)
        val plan = (result as OperationResult.Success).data
        assertEquals("9:16", plan.aspectRatioLabel)
        assertEquals(20, plan.targetDurationSec)
        assertEquals("hormozi", plan.subtitles.templateId)
        assertEquals(MotionPresetId.ZOOM_IN_FOCUS.name, plan.clips.first().motionPresetId)

        val validation = EditPlanValidator.validate(plan, mapOf("asset_1" to bundle))
        assertTrue(validation.isValid)

        val asset = StudioMediaAsset(
            id = "asset_1",
            uri = "content://kimo/sample.mp4",
            displayName = "sample.mp4",
            mimeType = "video/mp4",
            durationMs = 20_000L,
            width = 1920,
            height = 1080
        )
        val project = EditPlanToProjectBuilder.buildProject(
            plan = plan,
            assetsById = mapOf("asset_1" to asset),
            bundlesByAssetId = mapOf("asset_1" to bundle),
            projectName = "Test Montage"
        )
        assertEquals(1, project.tracks.first { it.type == TrackType.VIDEO }.clips.size)
        assertEquals(2, project.subtitles.size)
        assertTrue(project.durationUs >= 8_000_000L)
    }

    @Test
    fun phase14_transitionOpacityAndSpeedRampAndStepACanvasDragRegressionsHold() {
        val clip = EditorClip(
            id = "c1",
            assetId = "a1",
            timelineStartUs = 0L,
            sourceStartUs = 0L,
            sourceEndUs = 4_000_000L,
            effects = listOf(
                EffectSpec("fx1", "transition_dissolve", 1f, mapOf("durationSec" to 0.5f), true)
            )
        )
        assertEquals(0f, MotionCurveEvaluator.evaluateEffectiveOpacityAt(clip, 0L, 4_000_000L), 0.01f)
        assertEquals(1f, MotionCurveEvaluator.evaluateEffectiveOpacityAt(clip, 2_000_000L, 4_000_000L), 0.01f)
        assertTrue(MotionCurveEvaluator.evaluateEffectiveOpacityAt(clip, 3_900_000L, 4_000_000L) < 0.5f)

        val rampedMid = MotionCurveEvaluator.mapSpeedRampOffsetUs(2_000_000L, 4_000_000L, 1.0f, 2.0f)
        assertTrue(rampedMid > 2_000_000L)

        // Step A regression: SPRING_POP is visible at t=0 and detectAppliedPreset matches
        val springKfs = MotionPresetEngine.generateKeyframesForPreset(MotionPresetId.SPRING_POP, 3_000_000L)
        assertEquals(MotionPresetId.SPRING_POP, MotionPresetEngine.detectAppliedPreset(springKfs))
        val springClip = clip.copy(keyframes = springKfs)
        assertTrue(MotionCurveEvaluator.evaluateTransformAt(springClip, 0L).opacity >= 0.35f)

        // Step A regression: dragging a keyframed text clip shifts TRANSLATE_X keyframes across full canvas
        val project = EditorProject(
            id = "p1",
            name = "Drag Test",
            tracks = EditorProject.defaultTracks().map { tr ->
                if (tr.type == TrackType.TEXT) {
                    tr.copy(
                        clips = listOf(
                            EditorClip(
                                id = "txt1",
                                assetId = "text_1",
                                timelineStartUs = 0L,
                                sourceStartUs = 0L,
                                sourceEndUs = 3_000_000L,
                                transform = TransformSpec(translateX = -0.2f, translateY = 0f),
                                keyframes = listOf(
                                    Keyframe("k1", 0L, KeyframeProperty.TRANSLATE_X, -0.2f),
                                    Keyframe("k2", 1_000_000L, KeyframeProperty.TRANSLATE_X, -0.2f)
                                )
                            )
                        )
                    )
                } else tr
            }
        )
        val dragged = TimelineEngine.updateClipTransform(
            project = project,
            trackId = "track_text",
            clipId = "txt1",
            transform = TransformSpec(translateX = 0.65f, translateY = 0.25f)
        )
        val updatedClip = dragged.tracks.first { it.type == TrackType.TEXT }.clips.first()
        val evalAtStart = MotionCurveEvaluator.evaluateTransformAt(updatedClip, 0L)
        assertTrue(abs(evalAtStart.translateX - 0.65f) < 0.02f)
        assertFalse(evalAtStart.translateX < 0f)
    }
}
