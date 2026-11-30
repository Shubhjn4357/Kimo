package com.kimo

import com.kimo.core.export.BasicMediaExporter
import com.kimo.core.model.AspectRatioPreset
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.EditorTrack
import com.kimo.core.model.ExportResolution
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import com.kimo.core.model.TrackType
import com.kimo.core.model.TransformSpec
import com.kimo.core.timeline.TimelineCommandStack
import com.kimo.core.timeline.TimelineEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class M3TimelineAndExportRobolectricTest {

    private fun sampleProject(): EditorProject {
        val asset1 = MediaAsset(
            id = "a1",
            uri = "content://media/1",
            displayName = "clip1.mp4",
            mediaType = MediaType.VIDEO,
            durationUs = 6_000_000L
        )
        val asset2 = MediaAsset(
            id = "a2",
            uri = "content://media/2",
            displayName = "clip2.mp4",
            mediaType = MediaType.VIDEO,
            durationUs = 4_000_000L
        )
        val c1 = EditorClip(
            id = "c1",
            assetId = "a1",
            label = "Intro",
            timelineStartUs = 0L,
            sourceStartUs = 0L,
            sourceEndUs = 6_000_000L
        )
        val c2 = EditorClip(
            id = "c2",
            assetId = "a2",
            label = "Body",
            timelineStartUs = 6_000_000L,
            sourceStartUs = 0L,
            sourceEndUs = 4_000_000L
        )
        return EditorProject(
            id = "p_m3",
            name = "M3 Test Project",
            durationUs = 10_000_000L,
            assets = listOf(asset1, asset2),
            tracks = listOf(
                EditorTrack(id = "t_video", name = "Video", type = TrackType.VIDEO, clips = listOf(c1, c2)),
                EditorTrack(id = "t_text", name = "Text", type = TrackType.TEXT)
            )
        )
    }

    @Test
    fun `command stack supports undo and redo and clears redo on new edit`() {
        val stack = TimelineCommandStack(maxDepth = 10)
        val v1 = sampleProject()
        val v2 = v1.copy(name = "Edited v2")
        val v3 = v1.copy(name = "Edited v3")

        stack.pushBeforeEdit(v1)
        assertTrue(stack.canUndo)
        assertFalse(stack.canRedo)

        val undone = stack.undo(v2)
        assertEquals(v1, undone)
        assertFalse(stack.canUndo)
        assertTrue(stack.canRedo)

        val redone = stack.redo(v1)
        assertEquals(v2, redone)

        // New edit clears redo branch
        stack.undo(v2)
        stack.pushBeforeEdit(v1)
        assertFalse(stack.canRedo)
        assertEquals(v1, stack.undo(v3))
    }

    @Test
    fun `moveClip snaps magnetically to playhead and clip boundaries`() {
        val project = sampleProject()
        val (moved, didSnap) = TimelineEngine.moveClip(
            project = project,
            trackId = "t_video",
            clipId = "c2",
            newTimelineStartUs = 6_080_000L, // within 180ms threshold of c1 end (6_000_000)
            playheadUs = 2_000_000L,
            snapEnabled = true
        )
        assertTrue(didSnap)
        val updatedC2 = moved.tracks.first().clips.first { it.id == "c2" }
        assertEquals(6_000_000L, updatedC2.timelineStartUs)
    }

    @Test
    fun `reorderClipInTrack swaps clips and reflows timestamps`() {
        val project = sampleProject()
        val reordered = TimelineEngine.reorderClipInTrack(project, "t_video", fromIndex = 1, toIndex = 0)
        val clips = reordered.tracks.first().clips
        assertEquals(listOf("c2", "c1"), clips.map { it.id })
        assertEquals(0L, clips[0].timelineStartUs)
        assertEquals(4_000_000L, clips[1].timelineStartUs)
        assertEquals(10_000_000L, reordered.durationUs)
    }

    @Test
    fun `trimClipStart and trimClipEnd enforce minimum duration and asset bounds`() {
        val project = sampleProject()
        val trimmedStart = TimelineEngine.trimClipStart(
            project = project,
            trackId = "t_video",
            clipId = "c1",
            deltaUs = 1_000_000L,
            playheadUs = 0L,
            snapEnabled = false
        )
        val c1AfterStart = trimmedStart.tracks.first().clips.first { it.id == "c1" }
        assertEquals(1_000_000L, c1AfterStart.sourceStartUs)
        assertEquals(5_000_000L, TimelineEngine.clipDurationUs(c1AfterStart))

        val trimmedEnd = TimelineEngine.trimClipEnd(
            project = trimmedStart,
            trackId = "t_video",
            clipId = "c1",
            deltaUs = -4_900_000L, // should clamp to MIN_CLIP_DURATION_US
            playheadUs = 0L,
            snapEnabled = false
        )
        val c1AfterEnd = trimmedEnd.tracks.first().clips.first { it.id == "c1" }
        assertEquals(TimelineEngine.MIN_CLIP_DURATION_US, TimelineEngine.clipDurationUs(c1AfterEnd))
    }

    @Test
    fun `splitClipAtPlayhead splits clip accurately into two contiguous halves`() {
        val project = sampleProject()
        val split = TimelineEngine.splitClipAtPlayhead(
            project = project,
            trackId = "t_video",
            clipId = "c1",
            playheadUs = 2_500_000L
        )
        assertNotNull(split)
        val clips = split!!.tracks.first().clips
        assertEquals(3, clips.size)
        assertEquals(2_500_000L, clips[0].sourceEndUs)
        assertEquals(2_500_000L, clips[1].timelineStartUs)
        assertEquals(2_500_000L, clips[1].sourceStartUs)
        assertEquals(6_000_000L, clips[1].sourceEndUs)

        // Splitting too close to boundary returns null
        assertNull(TimelineEngine.splitClipAtPlayhead(project, "t_video", "c1", 50_000L))
    }

    @Test
    fun `duplicateClip deleteClip and addTextOverlayClip mutate timeline cleanly`() {
        val project = sampleProject()
        val duplicated = TimelineEngine.duplicateClip(project, "t_video", "c1")!!
        val videoClips = duplicated.tracks.first { it.id == "t_video" }.clips
        assertEquals(3, videoClips.size)
        assertEquals(16_000_000L, duplicated.durationUs)

        val (withText, textClipId) = TimelineEngine.addTextOverlayClip(duplicated, "Kimo Launch", 1_000_000L)
        val textTrack = withText.tracks.first { it.type == TrackType.TEXT }
        assertEquals(1, textTrack.clips.size)
        assertEquals(textClipId, textTrack.clips.first().id)
        assertEquals("Kimo Launch", textTrack.clips.first().label)

        val afterDelete = TimelineEngine.deleteClip(withText, textTrack.id, textClipId)
        assertTrue(afterDelete.tracks.firstOrNull { it.type == TrackType.TEXT }?.clips.orEmpty().isEmpty())
    }

    @Test
    fun `locked track blocks clip edits`() {
        val lockedProject = TimelineEngine.toggleTrackLock(sampleProject(), "t_video")
        assertTrue(lockedProject.tracks.first().locked)

        val (afterMove, didSnap) = TimelineEngine.moveClip(lockedProject, "t_video", "c2", 0L, 0L, true)
        assertFalse(didSnap)
        assertEquals(lockedProject, afterMove)
        assertNull(TimelineEngine.splitClipAtPlayhead(lockedProject, "t_video", "c1", 2_000_000L))
        assertEquals(lockedProject, TimelineEngine.deleteClip(lockedProject, "t_video", "c1"))
    }

    @Test
    fun `snapTransformToCanvasGuides snaps near center axis`() {
        val nearCenter = TransformSpec(translateX = 0.02f, translateY = -0.03f, scaleX = 1.2f, scaleY = 1.2f)
        val result = TimelineEngine.snapTransformToCanvasGuides(nearCenter)
        assertTrue(result.snappedHorizontalCenter)
        assertTrue(result.snappedVerticalCenter)
        assertEquals(0f, result.transform.translateX, 0.0001f)
        assertEquals(0f, result.transform.translateY, 0.0001f)
    }

    @Test
    fun `resolveExportDimensions calculates even pixel dimensions for presets and custom`() {
        val portrait1080 = EditorProject(
            id = "e1",
            name = "9_16",
            aspectRatio = AspectRatioPreset.PORTRAIT_9_16,
            width = 1080,
            height = 1920,
            targetResolution = ExportResolution.FHD_1080P
        )
        assertEquals(1080 to 1920, BasicMediaExporter.resolveExportDimensions(portrait1080))

        val landscape720 = EditorProject(
            id = "e2",
            name = "16_9",
            aspectRatio = AspectRatioPreset.LANDSCAPE_16_9,
            width = 1920,
            height = 1080,
            targetResolution = ExportResolution.HD_720P
        )
        assertEquals(1280 to 720, BasicMediaExporter.resolveExportDimensions(landscape720))

        val custom4k = EditorProject(
            id = "e3",
            name = "custom",
            aspectRatio = AspectRatioPreset.CUSTOM,
            width = 1200,
            height = 1600,
            targetResolution = ExportResolution.UHD_4K
        )
        val (cw, ch) = BasicMediaExporter.resolveExportDimensions(custom4k)
        assertEquals(0, cw % 2)
        assertEquals(0, ch % 2)
        assertEquals(2160, cw)
        assertEquals(2880, ch)
    }
}
