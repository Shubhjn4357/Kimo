package com.kimo

import com.kimo.core.audio.AudioDuckingEnvelopeEngine
import com.kimo.core.media.ClipReverseEngine
import com.kimo.core.model.AudioEnhancementSpec
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.EditorTrack
import com.kimo.core.model.KeyframeProperty
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import com.kimo.core.model.SubtitleCue
import com.kimo.core.model.TimelineMarkerType
import com.kimo.core.model.TrackType
import com.kimo.core.timeline.TimelineEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class Phase2TimelineAndAudioTest {

    private fun sampleProject(): EditorProject {
        val vClip = EditorClip(
            id = "v1",
            assetId = "asset_v1",
            label = "Intro",
            timelineStartUs = 0L,
            sourceStartUs = 0L,
            sourceEndUs = 6_000_000L
        )
        val musicClip = EditorClip(
            id = "m1",
            assetId = "asset_m1",
            label = "BG Track",
            timelineStartUs = 0L,
            sourceStartUs = 0L,
            sourceEndUs = 8_000_000L,
            audioEnhancement = AudioEnhancementSpec(volume = 1.0f, autoDuckDepthDb = -12f)
        )
        val voClip = EditorClip(
            id = "vo1",
            assetId = "asset_vo1",
            label = "Voiceover",
            timelineStartUs = 2_000_000L,
            sourceStartUs = 0L,
            sourceEndUs = 3_000_000L,
            waveformCacheKey = "wf_vo1"
        )
        return EditorProject(
            id = "proj_p2",
            name = "Phase 2 Test",
            assets = listOf(
                MediaAsset(id = "asset_v1", uri = "file:///v1.mp4", displayName = "v1.mp4", mediaType = MediaType.VIDEO, durationUs = 6_000_000L),
                MediaAsset(id = "asset_m1", uri = "file:///m1.mp3", displayName = "m1.mp3", mediaType = MediaType.AUDIO, durationUs = 8_000_000L),
                MediaAsset(id = "asset_vo1", uri = "file:///vo1.wav", displayName = "vo1.wav", mediaType = MediaType.AUDIO, durationUs = 3_000_000L)
            ),
            tracks = listOf(
                EditorTrack(id = "track_v", name = "Video", type = TrackType.VIDEO, clips = listOf(vClip)),
                EditorTrack(id = "track_m", name = "Music", type = TrackType.MUSIC, clips = listOf(musicClip)),
                EditorTrack(id = "track_vo", name = "Voiceover", type = TrackType.VOICEOVER, clips = listOf(voClip))
            ),
            subtitles = listOf(
                SubtitleCue(id = "sub1", startUs = 2_200_000L, endUs = 4_600_000L, originalText = "Welcome to Kimo Studio")
            )
        )
    }

    @Test
    fun timelineMarkers_crudAndMagneticSnapWork() {
        var project = sampleProject()
        val (p1, m1) = TimelineEngine.addTimelineMarker(
            project = project,
            timeUs = 3_000_000L,
            label = "Drop",
            colorHex = 0xFF38BDF8L,
            type = TimelineMarkerType.BEAT
        )
        val (p2, m2) = TimelineEngine.addTimelineMarker(
            project = p1,
            timeUs = 1_500_000L,
            label = "Hook",
            type = TimelineMarkerType.CHAPTER
        )
        project = p2
        assertEquals(2, project.markers.size)
        // Sorted chronologically by timeUs
        assertEquals(m2.id, project.markers[0].id)
        assertEquals(m1.id, project.markers[1].id)

        // Magnetic snapping locks candidate timestamps near a marker
        val snapped = TimelineEngine.snapTimeUs(
            candidateUs = 2_940_000L,
            project = project,
            excludeClipId = null,
            playheadUs = 0L,
            snapEnabled = true
        )
        assertTrue(snapped.didSnap)
        assertEquals(3_000_000L, snapped.snappedTimeUs)

        // Adjacent navigation
        assertEquals(1_500_000L, TimelineEngine.findAdjacentMarkerUs(project, playheadUs = 0L, forward = true))
        assertEquals(3_000_000L, TimelineEngine.findAdjacentMarkerUs(project, playheadUs = 1_500_000L, forward = true))
        assertEquals(1_500_000L, TimelineEngine.findAdjacentMarkerUs(project, playheadUs = 3_000_000L, forward = false))
        assertNull(TimelineEngine.findAdjacentMarkerUs(project, playheadUs = 3_500_000L, forward = true))

        // Update + delete
        val updated = TimelineEngine.updateTimelineMarker(
            project = project,
            markerId = m1.id,
            label = "Chorus Beat",
            colorHex = 0xFFFB7185L,
            type = TimelineMarkerType.NOTE
        )
        val edited = updated.markers.first { it.id == m1.id }
        assertEquals("Chorus Beat", edited.label)
        assertEquals(0xFFFB7185L, edited.colorHex)
        assertEquals(TimelineMarkerType.NOTE, edited.type)

        val deleted = TimelineEngine.deleteTimelineMarker(updated, m1.id)
        assertEquals(1, deleted.markers.size)
        assertFalse(deleted.markers.any { it.id == m1.id })
    }

    @Test
    fun clipReverseEngine_timestampsAndStereoPcmReversalAreAccurate() {
        val timestamps = ClipReverseEngine.computeReverseFrameTimestampsUs(
            sourceStartUs = 1_000_000L,
            sourceEndUs = 2_000_000L,
            fps = 30
        )
        assertTrue(timestamps.size >= 30)
        assertTrue(timestamps.first() > timestamps.last())
        assertTrue(timestamps.all { it in 1_000_000L..2_000_000L })
        for (i in 1 until timestamps.size) {
            assertTrue("Timestamps must strictly decrease", timestamps[i] < timestamps[i - 1])
        }

        // Stereo PCM-16 interleaved (4 bytes per stereo frame: L_lo, L_hi, R_lo, R_hi)
        // Frame 0 = [1, 2, 3, 4], Frame 1 = [5, 6, 7, 8], Frame 2 = [9, 10, 11, 12]
        // Reversed must be: Frame 2, Frame 1, Frame 0 — preserving L/R channels intact!
        val input = byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12)
        val reversed = ClipReverseEngine.reversePcm16Interleaved(input, channelCount = 2)
        assertEquals(12, reversed.size)
        assertEquals(listOf<Byte>(9, 10, 11, 12, 5, 6, 7, 8, 1, 2, 3, 4), reversed.toList())
    }

    @Test
    fun audioDuckingEnvelopeEngine_detectsSpeechAndGeneratesSmoothDipKeyframes() {
        val project = sampleProject()
        val waveforms = mapOf(
            "wf_vo1" to List(30) { idx -> if (idx in 4..24) 0.72f else 0.02f }
        )
        val intervals = AudioDuckingEnvelopeEngine.detectSpeechIntervalsUs(
            project = project,
            targetClipId = "m1",
            waveformsByKey = waveforms
        )
        assertTrue("Expected at least one merged speech interval", intervals.isNotEmpty())
        assertTrue(intervals.first().startUs <= 2_500_000L)
        assertTrue(intervals.first().endUs >= 4_500_000L)

        val musicClip = project.tracks.first { it.id == "track_m" }.clips.first()
        val keyframes = AudioDuckingEnvelopeEngine.generateDuckingVolumeKeyframes(
            targetClip = musicClip,
            speechIntervals = intervals,
            duckDepthDb = -12f
        )
        assertTrue("Expected attack/hold/release keyframes", keyframes.size >= 4)
        assertTrue(keyframes.all { it.property == KeyframeProperty.VOLUME })
        val minGain = keyframes.minOf { it.value }
        val maxGain = keyframes.maxOf { it.value }
        val expectedDuckGain = AudioDuckingEnvelopeEngine.dbToLinearGain(-12f)
        assertEquals(expectedDuckGain, minGain, 0.02f)
        assertEquals(1.0f, maxGain, 0.01f)

        // dB round-trip accuracy
        val gain6db = AudioDuckingEnvelopeEngine.dbToLinearGain(-6f)
        val backDb = AudioDuckingEnvelopeEngine.linearGainToDb(gain6db)
        assertTrue(abs(backDb - (-6f)) < 0.05f)
    }

    @Test
    fun timelineEngine_volumeEnvelopeAndNonDestructiveReverseStateWork() {
        var project = sampleProject()

        // Upsert & move rubber-band envelope points
        project = TimelineEngine.upsertVolumeEnvelopePoint(
            project = project,
            trackId = "track_m",
            clipId = "m1",
            pointId = "pt_1",
            timeOffsetUs = 1_000_000L,
            gainLinear = 1.4f
        )
        project = TimelineEngine.upsertVolumeEnvelopePoint(
            project = project,
            trackId = "track_m",
            clipId = "m1",
            pointId = "pt_1",
            timeOffsetUs = 1_500_000L,
            gainLinear = 0.5f
        )
        val musicAfterUpsert = project.tracks.first { it.id == "track_m" }.clips.first()
        val volKfs = musicAfterUpsert.keyframes.filter { it.property == KeyframeProperty.VOLUME }
        assertEquals(1, volKfs.size)
        assertEquals(1_500_000L, volKfs.first().timeOffsetUs)
        assertEquals(0.5f, volKfs.first().value, 0.001f)

        // Delete point
        project = TimelineEngine.deleteVolumeEnvelopePoint(project, "track_m", "m1", "pt_1")
        assertTrue(
            project.tracks.first { it.id == "track_m" }.clips.first()
                .keyframes.none { it.property == KeyframeProperty.VOLUME }
        )

        // Non-destructive reverse toggle preserves cached path
        val revPath = "/tmp/rev_v1_cache.mp4"
        project = TimelineEngine.updateClipReverseState(project, "track_v", "v1", isReversed = true, reversedAssetPath = revPath)
        val revClip = project.tracks.first { it.id == "track_v" }.clips.first()
        assertTrue(revClip.isReversed)
        assertEquals(revPath, revClip.reversedAssetPath)

        project = TimelineEngine.updateClipReverseState(project, "track_v", "v1", isReversed = false, reversedAssetPath = revClip.reversedAssetPath)
        val forwardClip = project.tracks.first { it.id == "track_v" }.clips.first()
        assertFalse(forwardClip.isReversed)
        assertNotNull(forwardClip.reversedAssetPath)
        assertEquals(revPath, forwardClip.reversedAssetPath)
    }
}
