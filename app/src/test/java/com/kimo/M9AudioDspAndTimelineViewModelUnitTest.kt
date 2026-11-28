package com.kimo

import com.kimo.core.audio.OfflineTtsVoiceoverEngine
import com.kimo.core.audio.SpeechNoiseCleanDsp
import com.kimo.core.audio.VoiceoverGenerationResult
import com.kimo.core.model.AudioEnhancementSpec
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import com.kimo.core.model.NoiseCleanPreset
import com.kimo.core.model.SubtitleCue
import com.kimo.core.model.TrackType
import com.kimo.features.studio.MultiTrackTimelineViewModel
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class M9AudioDspAndTimelineViewModelUnitTest {

    @Test
    fun speechNoiseCleanDspImprovesSnrAndGuaranteesZeroNanOrClipping() {
        val sampleRate = 16_000
        val totalSamples = sampleRate * 2 // 2 seconds: 0.0-0.6s noise, 0.7-1.5s speech+noise, 1.6-2.0s noise
        val raw = FloatArray(totalSamples)
        var rng = 0x13579BDFu
        for (i in 0 until totalSamples) {
            rng = rng * 1664525u + 1013904223u
            val noise = ((rng.toFloat() / UInt.MAX_VALUE.toFloat()) * 2f - 1f) * 0.06f
            val rumble = sin(2.0 * PI * 50.0 * i / sampleRate).toFloat() * 0.07f
            val t = i.toFloat() / sampleRate
            val speech = if (t in 0.7f..1.5f) {
                (sin(2.0 * PI * 240.0 * t) * 0.42 + sin(2.0 * PI * 980.0 * t) * 0.18).toFloat()
            } else {
                0f
            }
            raw[i] = (noise + rumble + speech).coerceIn(-0.98f, 0.98f)
        }

        val cleaned = raw.copyOf()
        val dsp = SpeechNoiseCleanDsp(
            sampleRateHz = sampleRate,
            channelCount = 1,
            spec = AudioEnhancementSpec(
                noiseCleanEnabled = true,
                preset = NoiseCleanPreset.MAX_CROWD_CUT,
                suppressionStrength = 0.92f,
                voiceIsolationLevel = 0.88f,
                voiceClarityBoost = 0.65f
            )
        )
        dsp.processInterleavedInPlace(cleaned)

        assertTrue("All DSP samples must be finite and within [-1, 1]", cleaned.all { it.isFinite() && abs(it) <= 1.0f })

        val rawSnr = SpeechNoiseCleanDsp.computeSnrDb(raw, 12_800, 22_400, 1_600, 8_000)
        val cleanedSnr = SpeechNoiseCleanDsp.computeSnrDb(cleaned, 12_800, 22_400, 1_600, 8_000)
        assertTrue("Expected Auto Noise Clean DSP to improve SNR (raw=$rawSnr dB, cleaned=$cleanedSnr dB)", cleanedSnr > rawSnr + 3.0f)

        val preview = SpeechNoiseCleanDsp.buildPreviewWaveformComparison(
            AudioEnhancementSpec(noiseCleanEnabled = true, preset = NoiseCleanPreset.STUDIO_SPEECH),
            barCount = 24
        )
        assertEquals(24, preview.rawBars.size)
        assertEquals(24, preview.cleanedBars.size)
        assertTrue(preview.estimatedNoiseReductionDb > 1.5f)
    }

    @Test
    fun offlineVoiceoverGuideSynthesisAndAttachmentUpdateVoiceoverTrackAndDuckAudio() {
        val pcm = OfflineTtsVoiceoverEngine.synthesizeGuideCadencePcm(
            scriptText = "Welcome to Kimo Studio offline voiceover",
            durationUs = 2_400_000L,
            pitch = 1.05f
        )
        assertTrue(pcm.size >= 16_000)
        assertTrue(pcm.any { abs(it.toInt()) > 500 })

        val baseProject = EditorProject(
            id = "proj_m9",
            name = "Audio Mix Test",
            assets = listOf(
                MediaAsset(id = "bgm_1", uri = "file:///tmp/bgm.mp3", displayName = "BGM", mediaType = MediaType.AUDIO, durationUs = 8_000_000L)
            ),
            tracks = EditorProject.defaultTracks().map { track ->
                if (track.type == TrackType.AUDIO) {
                    track.copy(
                        clips = listOf(
                            EditorClip(
                                id = "bgm_clip",
                                assetId = "bgm_1",
                                label = "BGM",
                                timelineStartUs = 0L,
                                sourceStartUs = 0L,
                                sourceEndUs = 8_000_000L,
                                audioEnhancement = AudioEnhancementSpec(volume = 1.0f)
                            )
                        )
                    )
                } else {
                    track
                }
            }
        )

        val updated = OfflineTtsVoiceoverEngine.attachVoiceoverToProject(
            project = baseProject,
            scriptText = "Welcome to Kimo Studio",
            result = VoiceoverGenerationResult(
                filePath = "/tmp/vo_test.wav",
                uriString = "file:///tmp/vo_test.wav",
                durationUs = 2_200_000L,
                usedDeviceTts = true
            ),
            startUs = 1_000_000L,
            autoDuckBackground = true
        )

        val voTrack = updated.tracks.first { it.type == TrackType.VOICEOVER }
        val bgmTrack = updated.tracks.first { it.type == TrackType.AUDIO }
        assertEquals(1, voTrack.clips.size)
        assertEquals(1_000_000L, voTrack.clips.first().timelineStartUs)
        assertTrue("Background music track should duck <= 0.45f", bgmTrack.clips.first().audioEnhancement.volume <= 0.45f)
    }

    @Test
    fun multiTrackTimelineViewModelTracksLayersPlaybackPositionAndClipMetadata() {
        val vm = MultiTrackTimelineViewModel()
        val videoAsset = MediaAsset(
            id = "vid_1",
            uri = "content://media/1",
            displayName = "Intro Clip",
            mediaType = MediaType.VIDEO,
            durationUs = 5_000_000L
        )
        val videoClip = EditorClip(
            id = "clip_v1",
            assetId = "vid_1",
            label = "Intro Clip",
            timelineStartUs = 0L,
            sourceStartUs = 0L,
            sourceEndUs = 5_000_000L,
            audioEnhancement = AudioEnhancementSpec(noiseCleanEnabled = true, preset = NoiseCleanPreset.STUDIO_SPEECH)
        )
        val project = EditorProject(
            id = "proj_tl",
            name = "Timeline VM Test",
            frameRateNumerator = 30,
            assets = listOf(videoAsset),
            subtitles = listOf(
                SubtitleCue(id = "sub_1", startUs = 1_000_000L, endUs = 3_000_000L, originalText = "Hello timeline")
            ),
            tracks = EditorProject.defaultTracks().map { track ->
                if (track.type == TrackType.VIDEO) track.copy(clips = listOf(videoClip)) else track
            }
        )

        vm.syncProjectState(
            project = project,
            thumbnailsByAssetId = mapOf("vid_1" to listOf("/cache/thumb_0.jpg")),
            missingAssetIds = emptySet(),
            selectedTrackId = "track_video",
            selectedClipId = "clip_v1",
            zoomLevel = 1.5f,
            snapEnabled = true,
            canUndo = true,
            canRedo = false
        )

        val state = vm.uiState.value
        assertEquals("proj_tl", state.projectId)
        assertEquals(6, state.trackLayers.size)
        assertEquals(5_000_000L, state.totalDurationUs)
        assertNotNull(state.selectedClipMetadata)
        assertEquals("Intro Clip", state.selectedClipMetadata?.displayLabel)
        assertEquals(listOf("/cache/thumb_0.jpg"), state.selectedClipMetadata?.thumbnailPaths)
        assertTrue(state.selectedClipMetadata?.noiseCleanEnabled == true)

        vm.updatePlaybackPosition(1_500_000L, project.subtitles)
        assertEquals(1_500_000L, vm.uiState.value.playbackPositionUs)
        assertEquals("sub_1", vm.uiState.value.activeSubtitleCueId)
        assertEquals(1, vm.uiState.value.activeClipsAtPlayhead.size)

        val stepped = vm.stepFrames(3)
        assertEquals(1_600_000L, stepped)
        assertFalse(vm.uiState.value.isPlaying)

        assertTrue(vm.toggleAudioCompareBypass())
        assertTrue(vm.uiState.value.audioCompareBypass)
    }
}
