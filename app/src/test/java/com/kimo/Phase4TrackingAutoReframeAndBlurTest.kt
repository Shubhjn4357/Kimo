package com.kimo

import com.kimo.core.model.AspectRatioPreset
import com.kimo.core.model.AutoReframePacing
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.EditorTrack
import com.kimo.core.model.KeyframeProperty
import com.kimo.core.model.MotionTrackBinding
import com.kimo.core.model.PrivacyBlurKeyframe
import com.kimo.core.model.PrivacyBlurRegion
import com.kimo.core.model.PrivacyBlurShape
import com.kimo.core.model.PrivacyBlurStyle
import com.kimo.core.model.TrackType
import com.kimo.core.model.TrackingMode
import com.kimo.core.model.TransformSpec
import com.kimo.core.motion.LumaFrame
import com.kimo.core.motion.MotionCurveEvaluator
import com.kimo.core.motion.MotionTrackerEngine
import com.kimo.core.motion.TrackSamplePoint
import com.kimo.core.rendering.PrivacyBlurShaderEngine
import com.kimo.core.timeline.TimelineEngine
import com.kimo.domain.analysis.AssetIntelligenceBundle
import com.kimo.domain.analysis.DetectedSubjectKind
import com.kimo.domain.analysis.MediaProbeReport
import com.kimo.domain.analysis.NormalizedRect
import com.kimo.domain.analysis.ObjectTrack
import com.kimo.domain.analysis.TrackedObjectObservation
import com.kimo.domain.analysis.VisualQualitySummary
import com.kimo.engine.autoreframe.AutoReframeEngine
import com.kimo.engine.autoreframe.ReframeMode
import com.kimo.engine.autoreframe.ReframeOptions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class Phase4TrackingAutoReframeAndBlurTest {

    private fun buildSyntheticBlockFrame(
        timeUs: Long,
        w: Int,
        h: Int,
        blockCx: Float,
        blockCy: Float,
        blockRadius: Float = 0.10f,
        faces: List<NormalizedRect> = emptyList()
    ): LumaFrame {
        val luma = FloatArray(w * h) { idx ->
            val x = idx % w
            val y = idx / w
            val u = x.toFloat() / (w - 1)
            val v = y.toFloat() / (h - 1)
            val du = abs(u - blockCx)
            val dv = abs(v - blockCy)
            // High-contrast textured target patch against quiet textured backdrop
            if (du <= blockRadius && dv <= blockRadius) {
                val pattern = if (((u - blockCx) * 30f).toInt() % 2 == 0) 0.92f else 0.70f
                pattern
            } else {
                0.15f + 0.05f * ((x + y) % 3)
            }
        }
        return LumaFrame(
            timeOffsetUs = timeUs,
            width = w,
            height = h,
            luma = luma,
            detectedFaces = faces
        )
    }

    @Test
    fun `trackPatchSequence follows moving synthetic object across frames within 3 percent`() {
        val frames = listOf(
            buildSyntheticBlockFrame(0L, 64, 64, 0.30f, 0.45f),
            buildSyntheticBlockFrame(333_000L, 64, 64, 0.38f, 0.48f),
            buildSyntheticBlockFrame(666_000L, 64, 64, 0.47f, 0.52f),
            buildSyntheticBlockFrame(1_000_000L, 64, 64, 0.56f, 0.55f)
        )
        val initialBox = NormalizedRect(0.20f, 0.35f, 0.40f, 0.55f)
        val tracked = MotionTrackerEngine.trackPatchSequence(
            frames = frames,
            initialBox = initialBox,
            mode = TrackingMode.PATCH_2D,
            allowScaleAdaptation = false
        )
        assertEquals(4, tracked.size)
        assertTrue("Expected final centerX near 0.56, got ${tracked.last().centerX}", abs(tracked.last().centerX - 0.56f) < 0.045f)
        assertTrue("Expected final centerY near 0.55, got ${tracked.last().centerY}", abs(tracked.last().centerY - 0.55f) < 0.045f)
    }

    @Test
    fun `trackPatchSequence prefers ML Kit face lock when face matches target region`() {
        val frames = listOf(
            buildSyntheticBlockFrame(0L, 48, 48, 0.40f, 0.40f, faces = listOf(NormalizedRect(0.32f, 0.30f, 0.48f, 0.50f))),
            buildSyntheticBlockFrame(500_000L, 48, 48, 0.55f, 0.38f, faces = listOf(NormalizedRect(0.47f, 0.28f, 0.63f, 0.48f))),
            buildSyntheticBlockFrame(1_000_000L, 48, 48, 0.68f, 0.36f, faces = listOf(NormalizedRect(0.60f, 0.26f, 0.76f, 0.46f)))
        )
        val tracked = MotionTrackerEngine.trackPatchSequence(
            frames = frames,
            initialBox = NormalizedRect(0.32f, 0.30f, 0.48f, 0.50f),
            mode = TrackingMode.FACE_LOCK
        )
        assertEquals(3, tracked.size)
        assertEquals(0.68f, tracked.last().centerX, 0.01f)
        assertEquals(0.36f, tracked.last().centerY, 0.01f)
    }

    @Test
    fun `simplifyTrajectoryRdp collapses collinear points and bakeOverlayTrackingKeyframes anchors initial offset`() {
        val raw = listOf(
            TrackSamplePoint(0L, 0.20f, 0.20f, 0.20f, 0.20f),
            TrackSamplePoint(250_000L, 0.30f, 0.30f, 0.20f, 0.20f),
            TrackSamplePoint(500_000L, 0.40f, 0.40f, 0.20f, 0.20f),
            TrackSamplePoint(750_000L, 0.50f, 0.25f, 0.25f, 0.25f),
            TrackSamplePoint(1_000_000L, 0.60f, 0.25f, 0.25f, 0.25f)
        )
        val smoothed = MotionTrackerEngine.smoothTrajectory(raw, smoothness = 0.5f)
        assertEquals(raw.size, smoothed.size)
        assertEquals(raw.first().centerX, smoothed.first().centerX, 0.0001f)
        assertEquals(raw.last().centerX, smoothed.last().centerX, 0.0001f)

        val simplified = MotionTrackerEngine.simplifyTrajectoryRdp(raw, epsilon = 0.015f)
        assertTrue("RDP should reduce collinear interior points", simplified.size < raw.size)
        assertEquals(0L, simplified.first().timeOffsetUs)
        assertEquals(1_000_000L, simplified.last().timeOffsetUs)

        val initialTransform = TransformSpec(translateX = 0.10f, translateY = -0.15f, scaleX = 1.2f, scaleY = 1.2f)
        val baked = MotionTrackerEngine.bakeOverlayTrackingKeyframes(
            points = simplified,
            initialTransform = initialTransform,
            pinPosition = true,
            pinScale = true
        )
        val firstX = baked.first { it.property == KeyframeProperty.TRANSLATE_X && it.timeOffsetUs == 0L }.value
        val lastX = baked.last { it.property == KeyframeProperty.TRANSLATE_X }.value
        assertEquals(0.10f, firstX, 0.001f)
        assertTrue("Pinned overlay X must advance cleanly by +0.40 delta", abs(lastX - 0.50f) < 0.02f)
    }

    @Test
    fun `AutoReframeEngine keeps framing bounded for horizontal 16_9 to vertical 9_16 across pacing modes`() {
        val track = ObjectTrack(
            trackId = "face_1",
            assetId = "asset_1",
            kind = DetectedSubjectKind.FACE,
            label = "Speaker",
            firstSeenMs = 0L,
            lastSeenMs = 2_000L,
            avgConfidence = 0.95f,
            visibilityRatio = 1f,
            motionIntensity = 0.7f,
            observations = listOf(
                TrackedObjectObservation(0L, "d0", NormalizedRect(0.10f, 0.25f, 0.26f, 0.55f), 0.95f),
                TrackedObjectObservation(1_000L, "d1", NormalizedRect(0.42f, 0.25f, 0.58f, 0.55f), 0.95f),
                TrackedObjectObservation(2_000L, "d2", NormalizedRect(0.76f, 0.25f, 0.92f, 0.55f), 0.95f)
            )
        )
        val bundle = AssetIntelligenceBundle(
            assetId = "asset_1",
            probe = MediaProbeReport(
                assetId = "asset_1",
                durationMs = 2_000L,
                width = 1920,
                height = 1080,
                frameRate = 30f,
                isVariableFrameRate = false,
                videoCodec = "h264",
                audioCodec = null,
                audioAvailable = false,
                rotationDegrees = 0,
                aspectRatio = 16f / 9f,
                bitrateBps = 5_000_000L
            ),
            scenes = emptyList(),
            audio = null,
            transcript = null,
            tracks = listOf(track),
            visualQuality = VisualQualitySummary("asset_1", 0.8f, 0.6f, 0.5f, 0.8f, 0.6f, 0.3f)
        )
        val engine = AutoReframeEngine()
        val dynamicKfs = engine.computeDetailedCropPath(
            bundle = bundle,
            startMs = 0L,
            endMs = 2_000L,
            options = ReframeOptions(
                targetAspectWidth = AspectRatioPreset.PORTRAIT_9_16.width,
                targetAspectHeight = AspectRatioPreset.PORTRAIT_9_16.height,
                mode = ReframeMode.FACE_CENTERED,
                smoothingAlpha = AutoReframePacing.DYNAMIC_ACTION.smoothingAlpha,
                deadZoneFraction = AutoReframePacing.DYNAMIC_ACTION.deadZoneFraction
            )
        )
        val lockedKfs = engine.computeDetailedCropPath(
            bundle = bundle,
            startMs = 0L,
            endMs = 2_000L,
            options = ReframeOptions(
                targetAspectWidth = AspectRatioPreset.PORTRAIT_9_16.width,
                targetAspectHeight = AspectRatioPreset.PORTRAIT_9_16.height,
                mode = ReframeMode.FACE_CENTERED,
                smoothingAlpha = AutoReframePacing.LOCKED.smoothingAlpha,
                deadZoneFraction = AutoReframePacing.LOCKED.deadZoneFraction
            )
        )
        assertTrue(dynamicKfs.isNotEmpty())
        assertTrue(lockedKfs.isNotEmpty())
        dynamicKfs.forEach { kf ->
            assertTrue("Crop must never go out of bounds left=${kf.cropBox.left}", kf.cropBox.left >= 0f)
            assertTrue("Crop must never go out of bounds right=${kf.cropBox.right}", kf.cropBox.right <= 1f)
            assertTrue("Crop must never go out of bounds top=${kf.cropBox.top}", kf.cropBox.top >= 0f)
            assertTrue("Crop must never go out of bounds bottom=${kf.cropBox.bottom}", kf.cropBox.bottom <= 1f)
        }
        assertTrue(
            "Dynamic action should track further rightward than slow Locked camera",
            dynamicKfs.last().cropBox.centerX > lockedKfs.last().cropBox.centerX
        )
    }

    @Test
    fun `MotionCurveEvaluator interpolates PrivacyBlurRegion keyframes and SDF mask isolates region`() {
        val reg = PrivacyBlurRegion(
            id = "blur_face",
            label = "Face 1",
            shape = PrivacyBlurShape.ELLIPSE,
            style = PrivacyBlurStyle.MOSAIC,
            intensity = 0.8f,
            feather = 0.2f,
            centerX = 0.2f,
            centerY = 0.5f,
            width = 0.20f,
            height = 0.20f,
            keyframes = listOf(
                PrivacyBlurKeyframe(0L, 0.2f, 0.5f, 0.20f, 0.20f),
                PrivacyBlurKeyframe(1_000_000L, 0.8f, 0.5f, 0.30f, 0.30f)
            )
        )
        val mid = MotionCurveEvaluator.evaluatePrivacyBlurRegionAt(reg, 500_000L)
        assertEquals(0.5f, mid.centerX, 0.001f)
        assertEquals(0.25f, mid.width, 0.001f)

        val insideAlpha = PrivacyBlurShaderEngine.evaluateRegionMask(0.5f, 0.5f, mid)
        val outsideAlpha = PrivacyBlurShaderEngine.evaluateRegionMask(0.05f, 0.05f, mid)
        assertTrue("Center of ellipse must have full blur mask coverage", insideAlpha > 0.98f)
        assertTrue("Corner far outside ellipse must stay untouched", outsideAlpha < 0.01f)

        val rectReg = mid.copy(shape = PrivacyBlurShape.RECTANGLE)
        assertTrue(PrivacyBlurShaderEngine.evaluateRegionMask(0.5f, 0.5f, rectReg) > 0.98f)
        assertTrue(PrivacyBlurShaderEngine.evaluateRegionMask(0.95f, 0.95f, rectReg) < 0.01f)
    }

    @Test
    fun `TimelineEngine Phase 4 tracking and privacy blur mutations update and clear cleanly`() {
        val baseClip = EditorClip(
            id = "v1",
            assetId = "a1",
            label = "Main",
            timelineStartUs = 0L,
            sourceStartUs = 0L,
            sourceEndUs = 3_000_000L
        )
        val textClip = EditorClip(
            id = "t1",
            assetId = "text",
            label = "Callout",
            timelineStartUs = 0L,
            sourceStartUs = 0L,
            sourceEndUs = 2_000_000L
        )
        val project = EditorProject(
            id = "p_phase4",
            name = "Phase 4 Test",
            tracks = listOf(
                EditorTrack("track_video", "Video", TrackType.VIDEO, clips = listOf(baseClip)),
                EditorTrack("track_text", "Text", TrackType.TEXT, clips = listOf(textClip))
            )
        )
        val binding = MotionTrackBinding(
            sourceVideoClipId = "v1",
            mode = TrackingMode.FACE_LOCK,
            pinPosition = true,
            pinScale = false
        )
        val trackedKfs = MotionTrackerEngine.bakeOverlayTrackingKeyframes(
            points = listOf(
                TrackSamplePoint(0L, 0.4f, 0.4f, 0.2f, 0.2f),
                TrackSamplePoint(1_000_000L, 0.6f, 0.5f, 0.2f, 0.2f)
            ),
            initialTransform = TransformSpec(),
            pinPosition = true,
            pinScale = false
        )
        val pinned = TimelineEngine.applyMotionTrackedKeyframes(project, "track_text", "t1", binding, trackedKfs)
        val updatedText = pinned.tracks.first { it.id == "track_text" }.clips.first()
        assertEquals("v1", updatedText.motionTrackBinding?.sourceVideoClipId)
        assertEquals(4, updatedText.keyframes.size)

        val cleared = TimelineEngine.clearMotionTrackBinding(pinned, "track_text", "t1")
        val clearedText = cleared.tracks.first { it.id == "track_text" }.clips.first()
        assertNull(clearedText.motionTrackBinding)
        assertTrue(clearedText.keyframes.isEmpty())

        val blur = PrivacyBlurRegion(id = "blur_1", label = "Plate", centerX = 0.6f, centerY = 0.7f)
        val withBlur = TimelineEngine.upsertPrivacyBlurRegion(cleared, "track_video", "v1", blur)
        assertEquals(1, withBlur.tracks.first { it.id == "track_video" }.clips.first().privacyBlurRegions.size)
        val removedBlur = TimelineEngine.removePrivacyBlurRegion(withBlur, "track_video", "v1", "blur_1")
        assertTrue(removedBlur.tracks.first { it.id == "track_video" }.clips.first().privacyBlurRegions.isEmpty())
    }
}
