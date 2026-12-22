package com.kimo

import com.kimo.core.color.FilmFinishShaderEngine
import com.kimo.core.model.ColorGradeSpec
import com.kimo.core.model.EasingSpec
import com.kimo.core.model.EasingType
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.EditorTrack
import com.kimo.core.model.Keyframe
import com.kimo.core.model.KeyframeProperty
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import com.kimo.core.model.SubtitleCue
import com.kimo.core.model.TrackType
import com.kimo.core.model.TransformSpec
import com.kimo.core.motion.KeyframeTimingClipboard
import com.kimo.core.timeline.EditorSmartActionsEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorProUpgradesPhase3Test {

    private fun clip(
        id: String,
        startUs: Long,
        durationUs: Long = 3_000_000L,
        assetId: String = "asset_$id",
        keyframes: List<Keyframe> = emptyList()
    ) = EditorClip(
        id = id,
        assetId = assetId,
        label = id,
        timelineStartUs = startUs,
        sourceStartUs = 0L,
        sourceEndUs = durationUs,
        keyframes = keyframes
    )

    @Test
    fun filmFinish_activationAndWeights() {
        assertFalse(FilmFinishShaderEngine.hasActiveFilmFinish(null))
        assertFalse(FilmFinishShaderEngine.hasActiveFilmFinish(ColorGradeSpec(enabled = false, filmGrain = 0.5f)))
        assertFalse(FilmFinishShaderEngine.hasActiveFilmFinish(ColorGradeSpec(enabled = true, filmGrain = 0f, halation = 0f)))
        assertTrue(FilmFinishShaderEngine.hasActiveFilmFinish(ColorGradeSpec(enabled = true, filmGrain = 0.35f)))
        assertTrue(FilmFinishShaderEngine.hasActiveFilmFinish(ColorGradeSpec(enabled = true, halation = 0.4f)))

        // Midtone grain weight peaks higher than deep blacks or clipped whites
        val blackW = FilmFinishShaderEngine.computeGrainWeight(0f)
        val midW = FilmFinishShaderEngine.computeGrainWeight(0.5f)
        val whiteW = FilmFinishShaderEngine.computeGrainWeight(1f)
        assertTrue(midW > blackW && midW > whiteW)

        // Halation mask stays 0 in shadows/midtones and rises steeply in highlights
        assertEquals(0f, FilmFinishShaderEngine.computeHalationMask(0.4f), 0.001f)
        assertTrue(FilmFinishShaderEngine.computeHalationMask(0.95f) > 0.8f)
    }

    @Test
    fun autoJLCutPolish_appliesAndResets() {
        val project = EditorProject(
            id = "p_jl",
            name = "JL Test",
            tracks = listOf(
                EditorTrack(
                    id = "v1",
                    name = "Video",
                    type = TrackType.VIDEO,
                    clips = listOf(
                        clip("c1", 0L),
                        clip("c2", 3_000_000L),
                        clip("c3", 6_000_000L)
                    )
                )
            )
        )
        val (polished, applied) = EditorSmartActionsEngine.applyAutoJLCutPolish(project, "v1", overlapMs = 180L)
        assertTrue(applied)
        val clips = polished.tracks.first().clips
        assertEquals(0L, clips[0].audioEnhancement.jCutLeadMs)
        assertEquals(180L, clips[0].audioEnhancement.lCutTrailMs)
        assertEquals(180L, clips[1].audioEnhancement.jCutLeadMs)
        assertEquals(180L, clips[1].audioEnhancement.lCutTrailMs)
        assertEquals(180L, clips[2].audioEnhancement.jCutLeadMs)
        assertEquals(0L, clips[2].audioEnhancement.lCutTrailMs)

        val (reset, appliedAgain) = EditorSmartActionsEngine.applyAutoJLCutPolish(polished, "v1", overlapMs = 180L)
        assertFalse(appliedAgain)
        reset.tracks.first().clips.forEach {
            assertEquals(0L, it.audioEnhancement.jCutLeadMs)
            assertEquals(0L, it.audioEnhancement.lCutTrailMs)
        }
    }

    @Test
    fun replaceClipMediaAsset_preservesEditsAndClampsDuration() {
        val oldColor = ColorGradeSpec(enabled = true, exposure = 0.5f, filmGrain = 0.3f)
        val baseClip = clip("c1", 1_000_000L, durationUs = 5_000_000L).copy(
            colorGrade = oldColor,
            speed = 1.5f,
            transform = TransformSpec(scaleX = 1.2f, scaleY = 1.2f),
            reversedAssetPath = "/tmp/old_rev.mp4",
            isReversed = true
        )
        val project = EditorProject(
            id = "p_rep",
            name = "Replace Test",
            tracks = listOf(EditorTrack("v1", "Video", TrackType.VIDEO, clips = listOf(baseClip)))
        )
        val shorterAsset = MediaAsset(
            id = "asset_new",
            uri = "content://new_clip",
            displayName = "B-Roll New",
            mediaType = MediaType.VIDEO,
            durationUs = 3_000_000L
        )
        val updated = EditorSmartActionsEngine.replaceClipMediaAsset(project, "v1", "c1", shorterAsset)
        val replaced = updated.tracks.first().clips.first()
        assertEquals("asset_new", replaced.assetId)
        assertEquals(1_000_000L, replaced.timelineStartUs)
        assertEquals(0L, replaced.sourceStartUs)
        assertEquals(3_000_000L, replaced.sourceEndUs)
        assertEquals(oldColor, replaced.colorGrade)
        assertEquals(1.5f, replaced.speed, 0.001f)
        assertEquals(1.2f, replaced.transform.scaleX, 0.001f)
        assertNull(replaced.reversedAssetPath)
        assertFalse(replaced.isReversed)
    }

    @Test
    fun buildHookTeaser_insertsTeaserAtZeroAndShiftsContent() {
        val project = EditorProject(
            id = "p_hook",
            name = "Hook Test",
            tracks = listOf(
                EditorTrack(
                    id = "v1",
                    name = "Video",
                    type = TrackType.VIDEO,
                    clips = listOf(clip("c1", 0L, durationUs = 6_000_000L))
                )
            ),
            subtitles = listOf(SubtitleCue("s1", startUs = 500_000L, endUs = 1_500_000L, originalText = "Intro"))
        )
        val (hooked, created) = EditorSmartActionsEngine.buildHookTeaser(
            project = project,
            trackId = "v1",
            selectedClipId = "c1",
            teaserDurationUs = 2_400_000L
        )
        assertTrue(created)
        val clips = hooked.tracks.first().clips
        assertEquals(2, clips.size)
        assertEquals(0L, clips[0].timelineStartUs)
        assertEquals("flash", clips[0].outTransition.type)
        assertEquals(2_400_000L, clips[1].timelineStartUs)
        assertEquals(2_900_000L, hooked.subtitles.first().startUs)
    }

    @Test
    fun batchAutoReframe_scalesLandscapeClipsForPortraitCanvas() {
        val project = EditorProject(
            id = "p_reframe",
            name = "Reframe Test",
            width = 1080,
            height = 1920,
            assets = listOf(
                MediaAsset(id = "land", uri = "content://l", mediaType = MediaType.VIDEO, width = 1920, height = 1080),
                MediaAsset(id = "port", uri = "content://p", mediaType = MediaType.VIDEO, width = 1080, height = 1920)
            ),
            tracks = listOf(
                EditorTrack(
                    id = "v1",
                    name = "Video",
                    type = TrackType.VIDEO,
                    clips = listOf(
                        clip("c1", 0L, assetId = "land"),
                        clip("c2", 3_000_000L, assetId = "port")
                    )
                )
            )
        )
        val (reframed, count) = EditorSmartActionsEngine.batchAutoReframe(project, "v1")
        assertEquals(1, count)
        assertTrue(reframed.tracks.first().clips[0].transform.scaleX > 1.7f)
        assertEquals(1.0f, reframed.tracks.first().clips[1].transform.scaleX, 0.01f)
    }

    @Test
    fun keyframeTimingClipboard_scalesDurationAndAppliesUniformEasing() {
        val easeA = EasingSpec(EasingType.CUBIC_BEZIER, 0.22f, 1.62f, 0.45f, 1f)
        val source = clip(
            id = "src",
            startUs = 0L,
            durationUs = 4_000_000L,
            keyframes = listOf(
                Keyframe("k1", 0L, KeyframeProperty.SCALE, 1.0f),
                Keyframe("k2", 2_000_000L, KeyframeProperty.SCALE, 1.25f)
            )
        )
        val clipboard = KeyframeTimingClipboard.captureFromClip(source)
        assertNotNull(clipboard)

        val target = clip("dst", startUs = 0L, durationUs = 2_000_000L)
        val pasted = KeyframeTimingClipboard.applyToClip(target, clipboard!!)
        assertEquals(2, pasted.keyframes.size)
        assertEquals(0L, pasted.keyframes[0].timeOffsetUs)
        assertEquals(1_000_000L, pasted.keyframes[1].timeOffsetUs)

        val unified = KeyframeTimingClipboard.applyEasingToAllKeyframes(pasted, easeA)
        assertTrue(unified.keyframes.all { it.easing == easeA })
    }
}
