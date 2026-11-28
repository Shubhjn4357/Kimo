package com.kimo

import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.StaticOverlaySettings
import com.kimo.core.model.AudioEnhancementSpec
import com.kimo.core.model.EasingSpec
import com.kimo.core.model.EasingType
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.EditorTrack
import com.kimo.core.model.Keyframe
import com.kimo.core.model.KeyframeProperty
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import com.kimo.core.model.TrackType
import com.kimo.core.motion.MotionCurveEvaluator
import com.kimo.core.playback.StudioCompositionFactory
import com.kimo.core.rendering.StudioEffectBuilder
import com.kimo.core.timeline.TimelineEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@UnstableApi
class TimelineKeyframeEngineUnitTest {

    private fun multiTrackProject(): EditorProject {
        val linear = EasingSpec(EasingType.LINEAR)
        val videoAsset = MediaAsset(
            id = "v1",
            uri = "content://media/external/video/media/101",
            displayName = "Main Shot",
            mediaType = MediaType.VIDEO,
            durationUs = 6_000_000L
        )
        val overlayAsset = MediaAsset(
            id = "img1",
            uri = "content://media/external/images/media/202",
            displayName = "Logo Overlay",
            mediaType = MediaType.IMAGE,
            durationUs = 3_000_000L
        )
        val audioAsset = MediaAsset(
            id = "aud1",
            uri = "content://media/external/audio/media/303",
            displayName = "Bed Track",
            mediaType = MediaType.AUDIO,
            durationUs = 5_000_000L
        )

        val videoClip = EditorClip(
            id = "clip_v1",
            assetId = "v1",
            label = "Main Shot",
            timelineStartUs = 0L,
            sourceStartUs = 0L,
            sourceEndUs = 5_000_000L,
            keyframes = listOf(
                Keyframe("kf_o1", 0L, KeyframeProperty.OPACITY, 0f, linear),
                Keyframe("kf_o2", 2_000_000L, KeyframeProperty.OPACITY, 1f, linear),
                Keyframe("kf_s1", 0L, KeyframeProperty.SCALE, 1f, linear),
                Keyframe("kf_s2", 2_000_000L, KeyframeProperty.SCALE, 1.8f, linear),
                Keyframe("kf_r1", 0L, KeyframeProperty.ROTATION, 0f, linear),
                Keyframe("kf_r2", 2_000_000L, KeyframeProperty.ROTATION, 30f, linear),
                Keyframe("kf_b1", 0L, KeyframeProperty.BLUR, 0f, linear),
                Keyframe("kf_b2", 2_000_000L, KeyframeProperty.BLUR, 8f, linear),
                Keyframe("kf_vol1", 0L, KeyframeProperty.VOLUME, 0.2f, linear),
                Keyframe("kf_vol2", 2_000_000L, KeyframeProperty.VOLUME, 1.0f, linear)
            )
        )

        val overlayClip = EditorClip(
            id = "clip_ov1",
            assetId = "img1",
            label = "Brand Card",
            timelineStartUs = 1_500_000L,
            sourceStartUs = 0L,
            sourceEndUs = 2_500_000L,
            keyframes = listOf(
                Keyframe("kf_ov_o1", 0L, KeyframeProperty.OPACITY, 0f, linear),
                Keyframe("kf_ov_o2", 1_000_000L, KeyframeProperty.OPACITY, 1f, linear)
            )
        )

        val audioClip = EditorClip(
            id = "clip_a1",
            assetId = "aud1",
            label = "Bed Track",
            timelineStartUs = 500_000L,
            sourceStartUs = 0L,
            sourceEndUs = 4_000_000L,
            audioEnhancement = AudioEnhancementSpec(volume = 0.8f)
        )

        return EditorProject(
            id = "proj_jvm_sync",
            name = "JVM Sync Test",
            durationUs = 5_000_000L,
            assets = listOf(videoAsset, overlayAsset, audioAsset),
            tracks = listOf(
                EditorTrack(id = "t_vid", name = "Video", type = TrackType.VIDEO, clips = listOf(videoClip)),
                EditorTrack(id = "t_ov", name = "Overlay", type = TrackType.OVERLAY, clips = listOf(overlayClip)),
                EditorTrack(id = "t_aud", name = "Audio", type = TrackType.AUDIO, clips = listOf(audioClip))
            )
        )
    }

    @Test
    fun `OpenMotion evaluator interpolates transform, blur, volume, and timeline keyframe markers`() {
        val videoClip = multiTrackProject().tracks.first().clips.first()

        val midTransform = MotionCurveEvaluator.evaluateTransformAt(videoClip, 1_000_000L)
        assertEquals(0.5f, midTransform.opacity, 0.01f)
        assertEquals(1.4f, midTransform.scaleX, 0.01f)
        assertEquals(15f, midTransform.rotationDegrees, 0.1f)
        assertEquals(4f, MotionCurveEvaluator.evaluateBlurAt(videoClip, 1_000_000L), 0.05f)
        assertEquals(0.6f, MotionCurveEvaluator.evaluateVolumeAt(videoClip, 1_000_000L), 0.01f)

        assertEquals(listOf(0L, 2_000_000L), MotionCurveEvaluator.distinctKeyframeTimesUs(videoClip))

        val shifted = videoClip.copy(timelineStartUs = 1_000_000L)
        assertNull(MotionCurveEvaluator.findPrevKeyframeTimelineUs(shifted, 1_000_000L))
        assertEquals(3_000_000L, MotionCurveEvaluator.findNextKeyframeTimelineUs(shifted, 1_000_000L))
        assertEquals(1_000_000L, MotionCurveEvaluator.findPrevKeyframeTimelineUs(shifted, 3_000_000L))
        assertNull(MotionCurveEvaluator.findNextKeyframeTimelineUs(shifted, 3_000_000L))
    }

    @Test
    fun `Multi-track timeline snapshot, clip move with snap, and overlay opacity evaluate accurately`() {
        val project = multiTrackProject()
        val overlayClip = project.tracks[1].clips.first()

        // Overlay clip starts at 1.5s and fades 0 -> 1 over 1s (midpoint at local 0.5s -> 0.5f)
        assertEquals(0f, MotionCurveEvaluator.evaluateTransformAt(overlayClip, 0L).opacity, 0.01f)
        assertEquals(0.5f, MotionCurveEvaluator.evaluateTransformAt(overlayClip, 500_000L).opacity, 0.01f)
        assertEquals(1f, MotionCurveEvaluator.evaluateTransformAt(overlayClip, 1_000_000L).opacity, 0.01f)

        val snapshot = StudioCompositionFactory.resolveTimelineSnapshot(project, 2_000_000L)
        assertEquals(5_000_000L, snapshot.totalDurationUs)
        assertEquals(2, snapshot.orderedVisualClips.size)
        assertNotNull(snapshot.activeClip)

        val (moved, snapped) = TimelineEngine.moveClip(
            project = project,
            trackId = "t_ov",
            clipId = "clip_ov1",
            newTimelineStartUs = 2_050_000L,
            playheadUs = 2_000_000L,
            snapEnabled = true
        )
        assertTrue(snapped)
        assertEquals(2_000_000L, moved.tracks[1].clips.first().timelineStartUs)
    }
}
