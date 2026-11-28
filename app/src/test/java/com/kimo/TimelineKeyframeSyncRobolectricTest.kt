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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@UnstableApi
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TimelineKeyframeSyncRobolectricTest {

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
        val voiceAsset = MediaAsset(
            id = "vo1",
            uri = "content://media/external/audio/media/404",
            displayName = "Voiceover",
            mediaType = MediaType.AUDIO,
            durationUs = 3_000_000L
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

        val voiceClip = EditorClip(
            id = "clip_vo1",
            assetId = "vo1",
            label = "Voiceover",
            timelineStartUs = 1_000_000L,
            sourceStartUs = 0L,
            sourceEndUs = 2_500_000L
        )

        return EditorProject(
            id = "proj_sync_test",
            name = "Parallel Sync Test",
            durationUs = 5_000_000L,
            assets = listOf(videoAsset, overlayAsset, audioAsset, voiceAsset),
            tracks = listOf(
                EditorTrack(id = "t_vid", name = "Video", type = TrackType.VIDEO, clips = listOf(videoClip)),
                EditorTrack(id = "t_ov", name = "Overlay", type = TrackType.OVERLAY, clips = listOf(overlayClip)),
                EditorTrack(id = "t_aud", name = "Audio", type = TrackType.AUDIO, clips = listOf(audioClip)),
                EditorTrack(id = "t_vo", name = "Voiceover", type = TrackType.VOICEOVER, clips = listOf(voiceClip))
            )
        )
    }

    @Test
    fun `MotionCurveEvaluator evaluates blur, volume, and timeline keyframe navigation helpers`() {
        val project = multiTrackProject()
        val videoClip = project.tracks.first().clips.first()

        // Blur and volume interpolation at 1.0s midpoint
        assertEquals(4f, MotionCurveEvaluator.evaluateBlurAt(videoClip, 1_000_000L), 0.05f)
        assertEquals(0.6f, MotionCurveEvaluator.evaluateVolumeAt(videoClip, 1_000_000L), 0.01f)

        // Distinct timestamps merge keys within 50ms window -> {0L, 2_000_000L}
        val distinct = MotionCurveEvaluator.distinctKeyframeTimesUs(videoClip)
        assertEquals(listOf(0L, 2_000_000L), distinct)

        // Navigation helpers on timeline offsets
        val shiftedClip = videoClip.copy(timelineStartUs = 1_000_000L)
        assertNull(MotionCurveEvaluator.findPrevKeyframeTimelineUs(shiftedClip, 1_000_000L))
        assertEquals(3_000_000L, MotionCurveEvaluator.findNextKeyframeTimelineUs(shiftedClip, 1_000_000L))
        assertEquals(1_000_000L, MotionCurveEvaluator.findPrevKeyframeTimelineUs(shiftedClip, 3_000_000L))
        assertNull(MotionCurveEvaluator.findNextKeyframeTimelineUs(shiftedClip, 3_000_000L))
    }

    @Test
    fun `StudioCompositionFactory builds synchronized multi-track Media3 composition`() {
        val project = multiTrackProject()
        val spec = StudioCompositionFactory.buildSynchronizedComposition(
            project = project,
            missingAssetIds = emptySet(),
            targetWidth = 1080,
            targetHeight = 1920
        )

        assertNotNull(spec)
        assertTrue("Expected multi-video sequence compositor flag", spec!!.usesMultipleVideoSequences)
        // Video + Overlay + Audio + Voiceover = 4 synchronized Media3 sequences
        assertEquals(4, spec.composition.sequences.size)

        val snapshotMid = StudioCompositionFactory.resolveTimelineSnapshot(project, 2_000_000L)
        assertEquals(5_000_000L, snapshotMid.totalDurationUs)
        assertEquals(2, snapshotMid.orderedVisualClips.size)
        assertFalse(snapshotMid.activeClip == null)
    }

    @Test
    fun `StudioEffectBuilder VideoCompositorSettings interpolates parallel clip opacity across time`() {
        val project = multiTrackProject()
        val primaryClips = project.tracks[0].clips
        val overlayClips = project.tracks[1].clips

        val settings = StudioEffectBuilder.buildVideoCompositorSettings(
            sequenceClipsByInputId = listOf(primaryClips, overlayClips),
            targetWidth = 1080,
            targetHeight = 1920
        )

        assertEquals(Size(1080, 1920), settings.getOutputSize(listOf(Size(720, 1280))))

        // Primary track fades from 0f at 0s to 1f at 2s
        val primaryStart = settings.getOverlaySettings(0, 0L) as StaticOverlaySettings
        val primaryMid = settings.getOverlaySettings(0, 1_000_000L) as StaticOverlaySettings
        val primaryEnd = settings.getOverlaySettings(0, 2_000_000L) as StaticOverlaySettings
        assertEquals(0f, primaryStart.alphaScale, 0.01f)
        assertEquals(0.5f, primaryMid.alphaScale, 0.01f)
        assertEquals(1f, primaryEnd.alphaScale, 0.01f)

        // Overlay track starts at 1.5s and fades 0f -> 1f over 1s (midpoint = 2.0s)
        val overlayBefore = settings.getOverlaySettings(1, 1_000_000L) as StaticOverlaySettings
        val overlayMid = settings.getOverlaySettings(1, 2_000_000L) as StaticOverlaySettings
        val overlayFull = settings.getOverlaySettings(1, 2_500_000L) as StaticOverlaySettings
        assertEquals(0f, overlayBefore.alphaScale, 0.01f)
        assertEquals(0.5f, overlayMid.alphaScale, 0.01f)
        assertEquals(1f, overlayFull.alphaScale, 0.01f)
    }
}
