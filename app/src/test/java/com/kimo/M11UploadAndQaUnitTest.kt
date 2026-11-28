package com.kimo

import com.kimo.core.media.AutoClipPipelineEngine
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.EditorTrack
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import com.kimo.core.model.NoiseCleanPreset
import com.kimo.core.model.SubtitleAnimationStyle
import com.kimo.core.model.TrackType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class M11UploadAndQaUnitTest {

    @Test
    fun timelapseAndEtaFormatting_isPreciseToTenthsOfSecond() {
        assertEquals("00:00.0", AutoClipPipelineEngine.formatTimelapseMs(0L))
        assertEquals("00:04.2", AutoClipPipelineEngine.formatTimelapseMs(4_250L))
        assertEquals("01:05.9", AutoClipPipelineEngine.formatTimelapseMs(65_900L))

        // Early progress returns null (calculating)
        assertNull(AutoClipPipelineEngine.computeEtaMs(elapsedMs = 500L, progress = 0.02f))
        assertEquals("Calculating ETA…", AutoClipPipelineEngine.formatEtaMs(null))

        // At 25% after 2.0s -> ~6.0s remaining
        val etaMs = AutoClipPipelineEngine.computeEtaMs(elapsedMs = 2_000L, progress = 0.25f)
        assertNotNull(etaMs)
        assertEquals(6_000L, etaMs!!)
        assertEquals("~00:06.0 left", AutoClipPipelineEngine.formatEtaMs(etaMs))
    }

    @Test
    fun autoClipEnhancements_addsEditableMotionEffectsNoiseCleanAndKaraokeStyle() {
        val asset1 = MediaAsset(
            id = "ast_clip_1",
            uri = "content://kimo/clip1.mp4",
            displayName = "Vlog1.mp4",
            mediaType = MediaType.VIDEO,
            durationUs = 4_000_000L
        )
        val asset2 = MediaAsset(
            id = "ast_clip_2",
            uri = "content://kimo/photo2.jpg",
            displayName = "Hero.jpg",
            mediaType = MediaType.IMAGE,
            durationUs = null
        )
        val project = EditorProject(
            id = "proj_auto",
            name = "Auto Clip Test",
            durationUs = 7_500_000L,
            assets = listOf(asset1, asset2),
            tracks = listOf(
                EditorTrack(
                    id = "track_video_main",
                    name = "Video 1",
                    type = TrackType.VIDEO,
                    clips = listOf(
                        EditorClip(
                            id = "c1",
                            assetId = asset1.id,
                            label = "Vlog1.mp4",
                            timelineStartUs = 0L,
                            sourceStartUs = 0L,
                            sourceEndUs = 4_000_000L
                        ),
                        EditorClip(
                            id = "c2",
                            assetId = asset2.id,
                            label = "Hero.jpg",
                            timelineStartUs = 4_000_000L,
                            sourceStartUs = 0L,
                            sourceEndUs = 3_500_000L
                        )
                    )
                )
            )
        )

        val enhanced = AutoClipPipelineEngine.applyAutoClipEnhancements(
            project = project,
            targetAssetIds = setOf(asset1.id, asset2.id),
            noiseCleanPreset = NoiseCleanPreset.STUDIO_SPEECH
        )

        val clips = enhanced.tracks.first().clips
        assertEquals(2, clips.size)
        clips.forEach { clip ->
            assertTrue("Clip ${clip.id} should have Auto Noise Clean enabled", clip.audioEnhancement.noiseCleanEnabled)
            assertEquals(NoiseCleanPreset.STUDIO_SPEECH, clip.audioEnhancement.preset)
            assertTrue("Clip ${clip.id} should have editable motion keyframes", clip.keyframes.isNotEmpty())
            assertTrue("Clip ${clip.id} should have cinema contrast visual effect", clip.effects.any { it.effectType == "cinema_contrast" })
        }
        assertEquals(SubtitleAnimationStyle.KARAOKE_WORD, enhanced.subtitleStyle.animationStyle)
        assertTrue(enhanced.subtitleStyle.burnInOnExport)
    }
}
