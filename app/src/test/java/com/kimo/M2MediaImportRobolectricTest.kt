package com.kimo

import com.kimo.core.media.MediaImportEngine
import com.kimo.core.model.CreationMode
import com.kimo.core.model.EditorProject
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import com.kimo.core.model.NoiseCleanPreset
import com.kimo.core.model.TrackType
import com.kimo.core.playback.StudioCompositionFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class M2MediaImportRobolectricTest {

    @Test
    fun `classifyMediaType handles mime types and file extensions`() {
        assertEquals(MediaType.VIDEO, MediaImportEngine.classifyMediaType("video/mp4", "clip.bin"))
        assertEquals(MediaType.IMAGE, MediaImportEngine.classifyMediaType("image/jpeg", "photo.bin"))
        assertEquals(MediaType.AUDIO, MediaImportEngine.classifyMediaType("audio/mpeg", "bgm.bin"))
        assertEquals(MediaType.VIDEO, MediaImportEngine.classifyMediaType("", "vlog_01.MOV"))
        assertEquals(MediaType.IMAGE, MediaImportEngine.classifyMediaType("application/octet-stream", "frame.webp"))
        assertEquals(MediaType.AUDIO, MediaImportEngine.classifyMediaType("", "voice.wav"))
    }

    @Test
    fun `auto edit mode sequences mixed media applies motion keyframes and arms noise clean`() {
        val baseProject = EditorProject(id = "proj_test", name = "Bulk Auto")
        val imported = listOf(
            MediaAsset(
                id = "a1",
                uri = "content://media/1",
                displayName = "intro.jpg",
                mediaType = MediaType.IMAGE,
                width = 1080,
                height = 1920
            ),
            MediaAsset(
                id = "a2",
                uri = "content://media/2",
                displayName = "speech.mp4",
                mediaType = MediaType.VIDEO,
                durationUs = 6_000_000L,
                width = 1080,
                height = 1920
            ),
            MediaAsset(
                id = "a3",
                uri = "content://media/3",
                displayName = "bgm.mp3",
                mediaType = MediaType.AUDIO,
                durationUs = 8_000_000L
            )
        )

        val updated = MediaImportEngine.applyImportedAssetsToProject(
            project = baseProject,
            newAssets = imported,
            autoEditMode = true,
            noiseCleanPreset = NoiseCleanPreset.MAX_CROWD_CUT
        )

        assertEquals(CreationMode.MULTI_CLIP, updated.creationMode)
        assertEquals(3, updated.assets.size)

        val videoClips = updated.tracks.first { it.type == TrackType.VIDEO }.clips
        assertEquals(2, videoClips.size)
        assertEquals(0L, videoClips[0].timelineStartUs)
        assertEquals(MediaImportEngine.DEFAULT_IMAGE_AUTO_DURATION_US, videoClips[0].sourceEndUs)
        assertEquals(2, videoClips[0].keyframes.size)
        assertTrue(videoClips[0].effects.any { it.effectType == "ken_burns_auto" })

        assertEquals(MediaImportEngine.DEFAULT_IMAGE_AUTO_DURATION_US, videoClips[1].timelineStartUs)
        assertEquals(6_000_000L, videoClips[1].sourceEndUs)
        assertTrue(videoClips[1].audioEnhancement.noiseCleanEnabled)
        assertEquals(NoiseCleanPreset.MAX_CROWD_CUT, videoClips[1].audioEnhancement.preset)

        val audioClips = updated.tracks.first { it.type == TrackType.AUDIO }.clips
        assertEquals(1, audioClips.size)
        assertEquals(9_500_000L, updated.durationUs)
    }

    @Test
    fun `manual edit mode preserves clean clips without auto motion effects`() {
        val baseProject = EditorProject(id = "proj_manual", name = "Bulk Manual")
        val imported = listOf(
            MediaAsset(
                id = "img1",
                uri = "content://media/img1",
                displayName = "slide.png",
                mediaType = MediaType.IMAGE
            )
        )

        val updated = MediaImportEngine.applyImportedAssetsToProject(
            project = baseProject,
            newAssets = imported,
            autoEditMode = false,
            noiseCleanPreset = NoiseCleanPreset.STUDIO_SPEECH
        )

        val videoClips = updated.tracks.first { it.type == TrackType.VIDEO }.clips
        assertEquals(1, videoClips.size)
        assertEquals(MediaImportEngine.DEFAULT_IMAGE_MANUAL_DURATION_US, videoClips[0].sourceEndUs)
        assertTrue(videoClips[0].keyframes.isEmpty())
        assertTrue(videoClips[0].effects.isEmpty())
        assertFalse(videoClips[0].audioEnhancement.noiseCleanEnabled)
    }

    @Test
    fun `timeline snapshot resolves active clip across playhead positions`() {
        val baseProject = EditorProject(id = "proj_snap", name = "Timeline")
        val imported = listOf(
            MediaAsset(id = "v1", uri = "content://v1", displayName = "clip1.mp4", mediaType = MediaType.VIDEO, durationUs = 4_000_000L),
            MediaAsset(id = "v2", uri = "content://v2", displayName = "clip2.mp4", mediaType = MediaType.VIDEO, durationUs = 5_000_000L)
        )
        val project = MediaImportEngine.applyImportedAssetsToProject(
            project = baseProject,
            newAssets = imported,
            autoEditMode = false,
            noiseCleanPreset = NoiseCleanPreset.STUDIO_SPEECH
        )

        val snapStart = StudioCompositionFactory.resolveTimelineSnapshot(project, 1_500_000L)
        assertEquals(0, snapStart.activeClipIndex)
        assertEquals("v1", snapStart.activeAsset?.id)
        assertEquals(9_000_000L, snapStart.totalDurationUs)

        val snapSecond = StudioCompositionFactory.resolveTimelineSnapshot(project, 5_000_000L)
        assertEquals(1, snapSecond.activeClipIndex)
        assertNotNull(snapSecond.activeAsset)
        assertEquals("v2", snapSecond.activeAsset?.id)
    }
}
