package com.kimo

import com.kimo.core.media.MediaImportEngine
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.EditorTrack
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import com.kimo.core.model.NoiseCleanPreset
import com.kimo.core.model.TrackType
import com.kimo.core.timeline.TimelineEngine
import com.kimo.features.studio.StudioContextualTools
import com.kimo.features.studio.StudioToolOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StudioEditorUxUnitTest {

    private fun sampleProjectWithBaseVideo(): EditorProject {
        val videoAsset = MediaAsset(
            id = "ast_v1",
            uri = "content://kimo/v1.mp4",
            displayName = "Intro.mp4",
            mediaType = MediaType.VIDEO,
            durationUs = 4_000_000L,
            width = 1080,
            height = 1920
        )
        val clip1 = EditorClip(
            id = "clip_v1",
            assetId = videoAsset.id,
            label = "Intro.mp4",
            timelineStartUs = 0L,
            sourceStartUs = 0L,
            sourceEndUs = 4_000_000L
        )
        return EditorProject(
            id = "proj_ux",
            name = "UX Verification",
            durationUs = 4_000_000L,
            assets = listOf(videoAsset),
            tracks = listOf(
                EditorTrack(
                    id = "track_video_main",
                    name = "Video 1",
                    type = TrackType.VIDEO,
                    clips = listOf(clip1)
                )
            )
        )
    }

    @Test
    fun mediaImport_inlineAppendsToTargetRow_andStackCreatesNewOverlayRowOnTop() {
        val base = sampleProjectWithBaseVideo()
        val inlineAsset = MediaAsset(
            id = "ast_v2",
            uri = "content://kimo/v2.mp4",
            displayName = "Scene2.mp4",
            mediaType = MediaType.VIDEO,
            durationUs = 3_000_000L
        )

        val inlineAdded = MediaImportEngine.applyImportedAssetsToProject(
            project = base,
            newAssets = listOf(inlineAsset),
            autoEditMode = false,
            noiseCleanPreset = NoiseCleanPreset.STUDIO_SPEECH,
            targetTrackId = "track_video_main",
            stackAsNewLayer = false
        )

        val mainTrack = inlineAdded.tracks.first { it.id == "track_video_main" }
        assertEquals(2, mainTrack.clips.size)
        assertEquals(4_000_000L, mainTrack.clips[1].timelineStartUs)
        assertEquals(7_000_000L, inlineAdded.durationUs)

        val overlayImage = MediaAsset(
            id = "ast_img1",
            uri = "content://kimo/logo.png",
            displayName = "Logo.png",
            mediaType = MediaType.IMAGE,
            durationUs = null,
            width = 512,
            height = 512
        )

        val stacked = MediaImportEngine.applyImportedAssetsToProject(
            project = inlineAdded,
            newAssets = listOf(overlayImage),
            autoEditMode = false,
            noiseCleanPreset = NoiseCleanPreset.STUDIO_SPEECH,
            targetTrackId = null,
            stackAsNewLayer = true,
            insertAtUs = 1_500_000L
        )

        assertTrue(stacked.tracks.size >= 2)
        val topLayer = stacked.tracks.first()
        assertEquals(TrackType.OVERLAY, topLayer.type)
        assertEquals(1, topLayer.clips.size)
        assertEquals(1_500_000L, topLayer.clips.first().timelineStartUs)
        assertEquals("ast_img1", topLayer.clips.first().assetId)
    }

    @Test
    fun timelineEngine_moveClipAcrossTracks_supportsInlineCrossTrackAutoStackAndPruning() {
        val base = sampleProjectWithBaseVideo()
        val extraClip = EditorClip(
            id = "clip_v2",
            assetId = "ast_v1",
            label = "B-Roll.mp4",
            timelineStartUs = 4_000_000L,
            sourceStartUs = 0L,
            sourceEndUs = 2_000_000L
        )
        val withTwoClips = base.copy(
            tracks = base.tracks.map { it.copy(clips = it.clips + extraClip) },
            durationUs = 6_000_000L
        )

        // 1) Auto-stack clip_v2 onto a brand-new layer row on top
        val (stackedProject, newLayerId, _) = TimelineEngine.moveClipAcrossTracks(
            project = withTwoClips,
            sourceTrackId = "track_video_main",
            clipId = "clip_v2",
            targetTrackId = "track_video_main",
            newTimelineStartUs = 1_000_000L,
            createNewStackAbove = true,
            playheadUs = 0L,
            snapEnabled = false
        )

        assertNotEquals("track_video_main", newLayerId)
        val createdLayer = stackedProject.tracks.first { it.id == newLayerId }
        assertEquals(TrackType.OVERLAY, createdLayer.type)
        assertEquals(1, createdLayer.clips.size)
        assertEquals(1_000_000L, createdLayer.clips.first().timelineStartUs)
        assertEquals(1, stackedProject.tracks.first { it.id == "track_video_main" }.clips.size)

        // 2) Move clip_v2 back down onto main video track — dynamic overlay track should be pruned automatically
        val (movedBackProject, destTrackId, _) = TimelineEngine.moveClipAcrossTracks(
            project = stackedProject,
            sourceTrackId = newLayerId,
            clipId = "clip_v2",
            targetTrackId = "track_video_main",
            newTimelineStartUs = 4_000_000L,
            createNewStackAbove = false,
            playheadUs = 0L,
            snapEnabled = false
        )

        assertEquals("track_video_main", destTrackId)
        assertEquals(2, movedBackProject.tracks.first { it.id == "track_video_main" }.clips.size)
        assertFalse(movedBackProject.tracks.any { it.id == newLayerId })
    }

    @Test
    fun timelineEngine_updateClipLabelAndSpeed_updatesMetadataAndDuration() {
        val base = sampleProjectWithBaseVideo()
        val renamed = TimelineEngine.updateClipLabel(
            project = base,
            trackId = "track_video_main",
            clipId = "clip_v1",
            newLabel = "Hero Intro"
        )
        assertEquals("Hero Intro", renamed.tracks.first().clips.first().label)

        val spedUp = TimelineEngine.updateClipSpeed(
            project = renamed,
            trackId = "track_video_main",
            clipId = "clip_v1",
            newSpeed = 2.0f
        )
        val updatedClip = spedUp.tracks.first().clips.first()
        assertEquals(2.0f, updatedClip.speed, 0.001f)
        assertEquals(2_000_000L, spedUp.durationUs)
    }

    @Test
    fun contextualDock_resolvesTailoredToolsPerAssetTypeAndGlobalToggle() {
        val videoTools = StudioContextualTools.resolveTools(TrackType.VIDEO, forceGlobalTools = false)
        assertEquals(StudioToolOption.CUT, videoTools.first())
        assertTrue(videoTools.contains(StudioToolOption.TRANSFORM))
        assertTrue(videoTools.contains(StudioToolOption.DELETE))

        val overlayTools = StudioContextualTools.resolveTools(TrackType.OVERLAY, forceGlobalTools = false)
        assertEquals(StudioToolOption.CUT, overlayTools.first())
        assertEquals(StudioToolOption.TRANSFORM, overlayTools[1])
        assertTrue(overlayTools.contains(StudioToolOption.LAYERS))

        val textTools = StudioContextualTools.resolveTools(TrackType.TEXT, forceGlobalTools = false)
        assertEquals(StudioToolOption.CUT, textTools.first())
        assertEquals(StudioToolOption.EDIT_TEXT, textTools[1])
        assertTrue(textTools.contains(StudioToolOption.TRANSFORM))

        val subtitleTools = StudioContextualTools.resolveTools(TrackType.SUBTITLE, forceGlobalTools = false)
        assertEquals(StudioToolOption.CUT, subtitleTools.first())
        assertEquals(StudioToolOption.SUBTITLES, subtitleTools[1])

        val audioTools = StudioContextualTools.resolveTools(TrackType.AUDIO, forceGlobalTools = false)
        assertEquals(StudioToolOption.CUT, audioTools.first())
        assertEquals(StudioToolOption.AUDIO, audioTools[1])
        assertFalse(audioTools.contains(StudioToolOption.TRANSFORM))

        val globalOverride = StudioContextualTools.resolveTools(TrackType.VIDEO, forceGlobalTools = true)
        assertEquals(StudioToolOption.AUDIO, globalOverride.first())
        assertTrue(globalOverride.contains(StudioToolOption.ADD_MEDIA))
        assertTrue(globalOverride.contains(StudioToolOption.LINKS))
        assertTrue(globalOverride.contains(StudioToolOption.FORMAT))
    }

    @Test
    fun timelineEngine_splitClipAtPlayhead_keepsLinkedAudioConsistentAndPreventsOrphans() {
        val base = sampleProjectWithBaseVideo()
        val audioAsset = MediaAsset(
            id = "aud_ast_v1",
            uri = "file:///tmp/aud_v1.m4a",
            displayName = "Intro Audio",
            mediaType = MediaType.AUDIO,
            durationUs = 4_000_000L
        )
        val linked = TimelineEngine.linkVideoClipToExtractedAudio(
            project = base,
            videoTrackId = "track_video_main",
            videoClipId = "clip_v1",
            extractedAudioAsset = audioAsset,
            waveformCacheKey = "wf_ast_v1"
        )

        // 1) Normal mid-clip split splits both video and linked audio with matching IDs
        val split = TimelineEngine.splitClipAtPlayhead(
            project = linked,
            trackId = "track_video_main",
            clipId = "clip_v1",
            playheadUs = 2_000_000L
        )!!
        val videoClips = split.tracks.first { it.type == TrackType.VIDEO }.clips
        val audioClips = split.tracks.first { it.type == TrackType.AUDIO }.clips
        assertEquals(2, videoClips.size)
        assertEquals(2, audioClips.size)
        assertEquals(audioClips[1].id, videoClips[1].linkedAudioClipId)
        assertEquals(videoClips[1].id, audioClips[1].sourceVideoClipId)

        // 2) If linked audio track is missing/short and cannot be split, secondHalf must NOT retain an orphaned linkedAudioClipId
        val orphanedAudioProject = linked.copy(
            tracks = linked.tracks.filterNot { it.type == TrackType.AUDIO }
        )
        val splitWithoutAudio = TimelineEngine.splitClipAtPlayhead(
            project = orphanedAudioProject,
            trackId = "track_video_main",
            clipId = "clip_v1",
            playheadUs = 2_000_000L
        )!!
        val splitVideoClips = splitWithoutAudio.tracks.first { it.type == TrackType.VIDEO }.clips
        assertEquals(2, splitVideoClips.size)
        assertEquals(null, splitVideoClips[1].linkedAudioClipId)
        assertTrue(splitVideoClips[1].audioDetached)
    }

    @Test
    fun timelineEngine_addTextOverlayAndStyle_placesVisibleTextAtPlayheadAndUpdatesStyle() {
        val base = sampleProjectWithBaseVideo()
        val (withText, newClipId) = TimelineEngine.addTextOverlayClip(
            project = base,
            text = "Creator Hook",
            startUs = 1_200_000L
        )
        val textTrack = withText.tracks.first { it.type == TrackType.TEXT }
        assertTrue(textTrack.visible)
        val addedClip = textTrack.clips.first { it.id == newClipId }
        assertEquals("Creator Hook", addedClip.label)
        assertEquals(1_200_000L, addedClip.timelineStartUs)

        val customStyle = addedClip.textStyle.copy(
            bold = true,
            uppercase = true,
            textColorHex = 0xFFFFD54FL,
            accentColorHex = 0xFF00E5FFL,
            outlineEnabled = true,
            shadowEnabled = true,
            motion = com.kimo.core.model.TextOverlayMotion.BOUNCE
        )
        val styled = TimelineEngine.updateClipTextStyle(
            project = withText,
            trackId = textTrack.id,
            clipId = newClipId,
            style = customStyle
        )
        val updatedClip = styled.tracks.first { it.id == textTrack.id }.clips.first { it.id == newClipId }
        assertEquals(customStyle, updatedClip.textStyle)
    }
}
