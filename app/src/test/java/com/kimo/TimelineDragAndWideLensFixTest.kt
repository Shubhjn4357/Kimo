package com.kimo

import android.hardware.camera2.CameraCharacteristics
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.EditorTrack
import com.kimo.core.model.TrackType
import com.kimo.core.timeline.TimelineEngine
import com.kimo.feature.camera.data.camera.CameraHardwareDescriptor
import com.kimo.feature.camera.data.camera.CameraLensResolver
import com.kimo.feature.camera.data.camera.MultiCameraStrategy
import com.kimo.features.studio.DRAG_TARGET_NEW_LANE_BELOW
import com.kimo.features.studio.DRAG_TARGET_NEW_LAYER_ABOVE
import com.kimo.features.studio.computeDragTargetRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TimelineDragAndWideLensFixTest {

    @Test
    fun `computeDragTargetRow handles expanded rows and above or below new lane thresholds`() {
        // Row 0: 44px, Row 1 (expanded): 56px, Row 2: 44px, spacing: 3px
        val heights = listOf(44f, 56f, 44f)
        val spacing = 3f

        // Stay on source row for small delta
        assertEquals(1, computeDragTargetRow(1, 0f, heights, spacing, 47f))
        // Drag up from expanded row 1 to row 0
        assertEquals(0, computeDragTargetRow(1, -55f, heights, spacing, 47f))
        // Drag down from expanded row 1 to row 2
        assertEquals(2, computeDragTargetRow(1, 55f, heights, spacing, 47f))
        // Drag well above row 0 -> new overlay layer above (-1)
        assertEquals(DRAG_TARGET_NEW_LAYER_ABOVE, computeDragTargetRow(0, -50f, heights, spacing, 47f))
        // Drag well below row 2 -> new lane below (-2)
        assertEquals(DRAG_TARGET_NEW_LANE_BELOW, computeDragTargetRow(2, 50f, heights, spacing, 47f))
    }

    @Test
    fun `moveClipAcrossTracks creates new lane below via sentinel without shrinking video scale`() {
        val clip = EditorClip(
            id = "c1",
            assetId = "a1",
            label = "Main",
            timelineStartUs = 0L,
            sourceStartUs = 0L,
            sourceEndUs = 3_000_000L
        )
        val project = EditorProject(
            id = "p1",
            name = "Test",
            tracks = listOf(
                EditorTrack(id = "t_video", name = "Video", type = TrackType.VIDEO, clips = listOf(clip)),
                EditorTrack(
                    id = "t_audio",
                    name = "Audio",
                    type = TrackType.AUDIO,
                    clips = listOf(
                        EditorClip(
                            id = "a_clip",
                            assetId = "a2",
                            label = "Music",
                            timelineStartUs = 0L,
                            sourceStartUs = 0L,
                            sourceEndUs = 3_000_000L
                        )
                    )
                )
            )
        )

        val (updated, newTrackId, _) = TimelineEngine.moveClipAcrossTracks(
            project = project,
            sourceTrackId = "t_video",
            clipId = "c1",
            targetTrackId = TimelineEngine.AUTO_NEW_LANE_BELOW_TRACK_ID,
            newTimelineStartUs = 500_000L,
            createNewStackAbove = false,
            playheadUs = 0L,
            snapEnabled = false
        )

        assertNotEquals("t_video", newTrackId)
        val createdTrack = updated.tracks.first { it.id == newTrackId }
        assertEquals(TrackType.OVERLAY, createdTrack.type)
        val moved = createdTrack.clips.single()
        assertEquals(500_000L, moved.timelineStartUs)
        assertEquals(1.0f, moved.transform.scaleX, 0.001f)
        assertEquals(updated.tracks.last().id, newTrackId)
    }

    @Test
    fun `moveClipAcrossTracks auto stacks overlapping audio clips onto a new parallel lane`() {
        val musicClip = EditorClip(
            id = "m1",
            assetId = "am",
            label = "Music",
            timelineStartUs = 0L,
            sourceStartUs = 0L,
            sourceEndUs = 4_000_000L
        )
        val sfxClip = EditorClip(
            id = "s1",
            assetId = "as",
            label = "Whoosh",
            timelineStartUs = 1_000_000L,
            sourceStartUs = 0L,
            sourceEndUs = 1_500_000L
        )
        val project = EditorProject(
            id = "p2",
            name = "AudioTest",
            tracks = listOf(
                EditorTrack(id = "t_music", name = "Music", type = TrackType.MUSIC, clips = listOf(musicClip)),
                EditorTrack(id = "t_sfx", name = "SFX", type = TrackType.SFX, clips = listOf(sfxClip))
            )
        )

        val (updated, resolvedTrackId, _) = TimelineEngine.moveClipAcrossTracks(
            project = project,
            sourceTrackId = "t_sfx",
            clipId = "s1",
            targetTrackId = "t_music",
            newTimelineStartUs = 500_000L,
            createNewStackAbove = false,
            playheadUs = 0L,
            snapEnabled = false
        )

        assertNotEquals("t_music", resolvedTrackId)
        assertNotEquals("t_sfx", resolvedTrackId)
        assertTrue(updated.tracks.first { it.id == resolvedTrackId }.clips.any { it.id == "s1" })
        assertTrue(updated.tracks.first { it.id == "t_music" }.clips.any { it.id == "m1" })
    }

    @Test
    fun `resolver detects secondary rear camera via minZoomRatio below 0_92f`() {
        val result = CameraLensResolver.resolveFromDescriptors(
            descriptors = listOf(
                CameraHardwareDescriptor(
                    cameraId = "0",
                    lensFacing = CameraCharacteristics.LENS_FACING_BACK,
                    focalLengthsMm = listOf(5.0f),
                    minZoomRatio = 1.0f,
                    maxZoomRatio = 6.0f,
                    isSelectableViaCameraX = true
                ),
                CameraHardwareDescriptor(
                    cameraId = "2",
                    lensFacing = CameraCharacteristics.LENS_FACING_BACK,
                    focalLengthsMm = emptyList(),
                    minZoomRatio = 0.6f,
                    maxZoomRatio = 2.0f,
                    isSelectableViaCameraX = true
                )
            ),
            defaultBackCameraId = "0"
        )

        assertEquals(MultiCameraStrategy.PHYSICAL_CAMERA_SWITCH, result.strategy)
        assertEquals("2", result.ultrawideStandaloneId)
        assertTrue(result.hasUltrawide)
    }

    @Test
    fun `resolver fallback diagnostic includes cameraX focal lengths and logical flag`() {
        val result = CameraLensResolver.resolveFromDescriptors(
            descriptors = listOf(
                CameraHardwareDescriptor(
                    cameraId = "0",
                    lensFacing = CameraCharacteristics.LENS_FACING_BACK,
                    focalLengthsMm = listOf(5.59f),
                    minZoomRatio = 1.0f,
                    maxZoomRatio = 8.0f,
                    isLogicalMultiCamera = false,
                    isSelectableViaCameraX = true
                )
            ),
            defaultBackCameraId = "0",
            publicCameraIdList = listOf("0", "1"),
            cameraXCameraIds = listOf("0", "1")
        )

        assertEquals(MultiCameraStrategy.SINGLE_CAMERA_FALLBACK, result.strategy)
        assertTrue(result.diagnosticSummary.contains("camX=0,1"))
        assertTrue(result.diagnosticSummary.contains("f=[5.59]"))
        assertTrue(result.diagnosticSummary.contains("log=F"))
    }
}
