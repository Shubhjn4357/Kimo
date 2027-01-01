package com.kimo

import com.kimo.core.model.AudioEnhancementSpec
import com.kimo.core.model.ClipBlendMode
import com.kimo.core.model.ColorGradeSpec
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.EditorTrack
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import com.kimo.core.model.TrackType
import com.kimo.core.model.TransformSpec
import com.kimo.core.timeline.TimelineEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase5CompoundAndSlipSlideTest {

    private fun buildSampleProject(): EditorProject {
        val assets = listOf(
            MediaAsset(id = "a1", uri = "file:///v1.mp4", displayName = "V1", mediaType = MediaType.VIDEO, durationUs = 10_000_000L, width = 1920, height = 1080),
            MediaAsset(id = "a2", uri = "file:///v2.mp4", displayName = "V2", mediaType = MediaType.VIDEO, durationUs = 10_000_000L, width = 1920, height = 1080),
            MediaAsset(id = "a3", uri = "file:///v3.mp4", displayName = "V3", mediaType = MediaType.VIDEO, durationUs = 10_000_000L, width = 1920, height = 1080),
            MediaAsset(id = "aud1", uri = "file:///m1.m4a", displayName = "Music", mediaType = MediaType.AUDIO, durationUs = 10_000_000L)
        )
        val c1 = EditorClip(
            id = "c1",
            assetId = "a1",
            label = "Clip 1",
            timelineStartUs = 0L,
            sourceStartUs = 0L,
            sourceEndUs = 4_000_000L
        )
        val c2 = EditorClip(
            id = "c2",
            assetId = "a2",
            label = "Clip 2",
            timelineStartUs = 4_000_000L,
            sourceStartUs = 2_000_000L,
            sourceEndUs = 5_000_000L
        )
        val c3 = EditorClip(
            id = "c3",
            assetId = "a3",
            label = "Clip 3",
            timelineStartUs = 7_000_000L,
            sourceStartUs = 2_000_000L,
            sourceEndUs = 5_000_000L
        )
        val t1 = EditorClip(
            id = "t1",
            assetId = "text",
            label = "Title Card",
            timelineStartUs = 4_200_000L,
            sourceStartUs = 0L,
            sourceEndUs = 2_000_000L
        )
        val audio1 = EditorClip(
            id = "mu1",
            assetId = "aud1",
            label = "Beat",
            timelineStartUs = 4_000_000L,
            sourceStartUs = 0L,
            sourceEndUs = 3_000_000L
        )
        return EditorProject(
            id = "p_phase5",
            name = "Phase 5 Test",
            assets = assets,
            tracks = listOf(
                EditorTrack(id = "track_video", name = "Main Video", type = TrackType.VIDEO, clips = listOf(c1, c2, c3)),
                EditorTrack(id = "track_text", name = "Text", type = TrackType.TEXT, clips = listOf(t1)),
                EditorTrack(id = "track_music", name = "Music", type = TrackType.MUSIC, clips = listOf(audio1))
            ),
            durationUs = 10_000_000L
        )
    }

    @Test
    fun `computeSlipWindowPreview and slipClipSourceWindow shift source bounds cleanly while locking timeline placement`() {
        val project = buildSampleProject()
        val preview = TimelineEngine.computeSlipWindowPreview(
            project = project,
            trackId = "track_video",
            clipId = "c2",
            rawDeltaUs = 1_500_000L
        )
        assertNotNull(preview)
        assertEquals(3_500_000L, preview!!.inSourceUs)
        assertEquals(6_500_000L, preview.outSourceUs)
        assertEquals(1_500_000L, preview.deltaUs)

        // Clamp past upper asset duration (10s - 3s = 7s max sourceStart)
        val clampedHigh = TimelineEngine.computeSlipWindowPreview(
            project = project,
            trackId = "track_video",
            clipId = "c2",
            rawDeltaUs = 15_000_000L
        )!!
        assertEquals(7_000_000L, clampedHigh.inSourceUs)
        assertEquals(10_000_000L, clampedHigh.outSourceUs)

        val slipped = TimelineEngine.slipClipSourceWindow(project, "track_video", "c2", 1_500_000L)
        val updatedC2 = slipped.tracks.first { it.id == "track_video" }.clips.first { it.id == "c2" }
        assertEquals(4_000_000L, updatedC2.timelineStartUs)
        assertEquals(3_000_000L, TimelineEngine.clipDurationUs(updatedC2))
        assertEquals(3_500_000L, updatedC2.sourceStartUs)
        assertEquals(6_500_000L, updatedC2.sourceEndUs)
    }

    @Test
    fun `slideClipBetweenNeighbors trims abutting left and right clips while preserving total outer span`() {
        val project = buildSampleProject()
        val originalEnd = TimelineEngine.computeProjectDurationUs(project)

        // Slide c2 earlier by 1s -> left (c1) shrinks 4s->3s, c2 starts at 3s (dur 3s), right (c3) starts at 6s (sourceStart 2s->1s, dur 3s->4s)
        val (slidLeft, previewLeft) = TimelineEngine.slideClipBetweenNeighbors(
            project = project,
            trackId = "track_video",
            clipId = "c2",
            rawDeltaUs = -1_000_000L
        )
        assertNotNull(previewLeft)
        assertEquals(-1_000_000L, previewLeft!!.deltaUs)
        assertEquals(-1_000_000L, previewLeft.leftDeltaUs)
        assertEquals(1_000_000L, previewLeft.rightDeltaUs)

        val clips = slidLeft.tracks.first { it.id == "track_video" }.clips
        assertEquals(3_000_000L, TimelineEngine.clipDurationUs(clips[0]))
        assertEquals(3_000_000L, clips[1].timelineStartUs)
        assertEquals(3_000_000L, TimelineEngine.clipDurationUs(clips[1]))
        assertEquals(6_000_000L, clips[2].timelineStartUs)
        assertEquals(1_000_000L, clips[2].sourceStartUs)
        assertEquals(4_000_000L, TimelineEngine.clipDurationUs(clips[2]))
        assertEquals(originalEnd, TimelineEngine.computeProjectDurationUs(slidLeft))

        // Slide right clamped by left asset handles or right MIN_CLIP_DURATION_US
        val (slidRightClamped, previewRight) = TimelineEngine.slideClipBetweenNeighbors(
            project = project,
            trackId = "track_video",
            clipId = "c2",
            rawDeltaUs = 10_000_000L
        )
        assertTrue(previewRight!!.deltaUs <= 2_750_000L)
        assertEquals(originalEnd, TimelineEngine.computeProjectDurationUs(slidRightClamped))
    }

    @Test
    fun `createCompoundClip, nested resolve and commit, flatten, and ungroup preserve edits non-destructively`() {
        val project = buildSampleProject()
        val created = TimelineEngine.createCompoundClip(
            project = project,
            selectedClipIds = setOf("c2", "t1", "mu1"),
            name = "Intro Group"
        )
        assertNotNull(created)
        val withCompound = created!!.project
        assertEquals(1, withCompound.compoundClips.size)
        val outerClip = withCompound.tracks
            .first { it.id == created.compoundTrackId }
            .clips.first { it.id == created.compoundClipId }
        assertEquals(created.compoundSpecId, outerClip.compoundSpecId)
        assertEquals(4_000_000L, outerClip.timelineStartUs)
        assertEquals(3_000_000L, TimelineEngine.clipDurationUs(outerClip))

        // Dive into compound scope & verify zero-based relative timing
        val scoped = TimelineEngine.resolveScopedProjectForCompound(withCompound, listOf(created.compoundSpecId))
        val innerC2 = scoped.tracks.first { it.id == "track_video" }.clips.first { it.id == "c2" }
        val innerT1 = scoped.tracks.first { it.id == "track_text" }.clips.first { it.id == "t1" }
        assertEquals(0L, innerC2.timelineStartUs)
        assertEquals(200_000L, innerT1.timelineStartUs)

        // Trim inner c2 longer (end +1s) and commit back to root -> outer compound spec duration grows 3s -> 4s
        val extendedScoped = TimelineEngine.trimClipEnd(
            project = scoped,
            trackId = "track_video",
            clipId = "c2",
            deltaUs = 1_000_000L,
            playheadUs = 0L,
            snapEnabled = false
        )
        val committedRoot = TimelineEngine.commitScopedTracksToCompound(
            rootProject = withCompound,
            compoundPath = listOf(created.compoundSpecId),
            editedScoped = extendedScoped
        )
        val updatedSpec = committedRoot.compoundClips.first { it.id == created.compoundSpecId }
        assertEquals(4_000_000L, updatedSpec.durationUs)
        val updatedOuterClip = committedRoot.tracks
            .first { it.id == created.compoundTrackId }
            .clips.first { it.id == created.compoundClipId }
        assertEquals(4_000_000L, TimelineEngine.clipDurationUs(updatedOuterClip))

        // Apply outer color grade + opacity + blend mode on compound clip and verify flatten composes onto children
        val gradedRoot = committedRoot.copy(
            tracks = committedRoot.tracks.map { t ->
                if (t.id != created.compoundTrackId) t
                else t.copy(
                    clips = t.clips.map { c ->
                        if (c.id != created.compoundClipId) c
                        else c.copy(
                            transform = TransformSpec(translateX = 0.1f, opacity = 0.5f),
                            blendMode = ClipBlendMode.SCREEN,
                            colorGrade = ColorGradeSpec(enabled = true, contrast = 0.25f),
                            audioEnhancement = AudioEnhancementSpec(volume = 0.6f)
                        )
                    }
                )
            }
        )
        val flattened = TimelineEngine.flattenCompoundClipsForPlaybackAndExport(gradedRoot)
        assertTrue(flattened.tracks.flatMap { it.clips }.none { it.compoundSpecId != null })
        val flatC2 = flattened.tracks.flatMap { it.clips }.first { it.id.endsWith("::c2") }
        val flatMu1 = flattened.tracks.flatMap { it.clips }.first { it.id.endsWith("::mu1") }
        assertEquals(4_000_000L, flatC2.timelineStartUs)
        assertEquals(0.5f, flatC2.transform.opacity, 0.001f)
        assertEquals(ClipBlendMode.SCREEN, flatC2.blendMode)
        assertTrue(flatC2.colorGrade.enabled)
        assertEquals(0.6f, flatMu1.audioEnhancement.volume, 0.001f)

        // Ungroup returns original child tracks cleanly
        val ungrouped = TimelineEngine.ungroupCompoundClip(gradedRoot, created.compoundTrackId, created.compoundClipId)
        assertNull(ungrouped.tracks.flatMap { it.clips }.firstOrNull { it.compoundSpecId != null })
        assertTrue(ungrouped.compoundClips.isEmpty())
        val restoredT1 = ungrouped.tracks.flatMap { it.clips }.firstOrNull { it.label == "Title Card" }
        assertNotNull(restoredT1)
        assertEquals(4_200_000L, restoredT1!!.timelineStartUs)
    }
}
