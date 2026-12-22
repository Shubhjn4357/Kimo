package com.kimo

import com.kimo.core.color.LensAndDeflickerShaderEngine
import com.kimo.core.export.ExportRenderProfile
import com.kimo.core.export.SocialExportPresets
import com.kimo.core.model.ColorGradeSpec
import com.kimo.core.model.DepthTypographySpec
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.EditorTrack
import com.kimo.core.model.ExportResolution
import com.kimo.core.model.SubtitleCue
import com.kimo.core.model.SubtitleStyleSpec
import com.kimo.core.model.TrackType
import com.kimo.core.model.TransformSpec
import com.kimo.core.timeline.EditorSmartActionsEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorProUpgradesPhase2Test {

    private fun sampleClip(
        id: String,
        startUs: Long,
        durationUs: Long = 2_000_000L,
        translateX: Float = 0f,
        translateY: Float = 0f
    ) = EditorClip(
        id = id,
        assetId = "asset_$id",
        label = id,
        timelineStartUs = startUs,
        sourceStartUs = 0L,
        sourceEndUs = durationUs,
        transform = TransformSpec(translateX = translateX, translateY = translateY)
    )

    @Test
    fun lensAndDeflicker_activationAndUvMath() {
        assertFalse(LensAndDeflickerShaderEngine.hasActiveOpticalCleanup(null))
        assertFalse(LensAndDeflickerShaderEngine.hasActiveOpticalCleanup(ColorGradeSpec(enabled = false, lensDistortion = -0.5f)))
        assertFalse(LensAndDeflickerShaderEngine.hasActiveOpticalCleanup(ColorGradeSpec(enabled = true, lensDistortion = 0f, deflickerStrength = 0f)))
        assertTrue(LensAndDeflickerShaderEngine.hasActiveOpticalCleanup(ColorGradeSpec(enabled = true, lensDistortion = -0.45f)))
        assertTrue(LensAndDeflickerShaderEngine.hasActiveOpticalCleanup(ColorGradeSpec(enabled = true, deflickerStrength = 0.6f)))

        // Center pixel stays fixed at (0.5, 0.5)
        val (cu, cv) = LensAndDeflickerShaderEngine.computeUndistortedUv(0.5f, 0.5f, -0.5f)
        assertEquals(0.5f, cu, 0.001f)
        assertEquals(0.5f, cv, 0.001f)

        // Corner pixels stay clamped inside [0, 1]
        val (eu, ev) = LensAndDeflickerShaderEngine.computeUndistortedUv(0f, 0f, -1f)
        assertTrue(eu in 0f..1f && ev in 0f..1f)
        assertTrue("Barrel correction should zoom slightly inward", eu > 0f && ev > 0f)
    }

    @Test
    fun alternatingPunchIn_appliesAndResetsCleanly() {
        val project = EditorProject(
            id = "p_punch",
            name = "Punch Test",
            tracks = listOf(
                EditorTrack(
                    id = "v1",
                    name = "Video",
                    type = TrackType.VIDEO,
                    clips = listOf(
                        sampleClip("c1", 0L),
                        sampleClip("c2", 2_000_000L),
                        sampleClip("c3", 4_000_000L),
                        sampleClip("c4", 6_000_000L)
                    )
                )
            )
        )

        val (punched, applied) = EditorSmartActionsEngine.applyAlternatingPunchIn(project, "v1", zoomFactor = 1.12f)
        assertTrue(applied)
        val clips1 = punched.tracks.first().clips
        assertEquals(1.0f, clips1[0].transform.scaleX, 0.001f)
        assertEquals(1.12f, clips1[1].transform.scaleX, 0.001f)
        assertEquals(1.0f, clips1[2].transform.scaleX, 0.001f)
        assertEquals(1.12f, clips1[3].transform.scaleX, 0.001f)

        // Second tap toggles cleanly back to 1.0x
        val (reset, appliedAgain) = EditorSmartActionsEngine.applyAlternatingPunchIn(punched, "v1", zoomFactor = 1.12f)
        assertFalse(appliedAgain)
        reset.tracks.first().clips.forEach {
            assertEquals(1.0f, it.transform.scaleX, 0.001f)
            assertEquals(0f, it.transform.translateY, 0.001f)
        }
    }

    @Test
    fun beatCutMontage_snapsClipsAndAddsDissolveOnWideSlots() {
        val project = EditorProject(
            id = "p_beat",
            name = "Beat Montage Test",
            tracks = listOf(
                EditorTrack(
                    id = "v1",
                    name = "Video",
                    type = TrackType.VIDEO,
                    clips = listOf(
                        sampleClip("c1", 0L, 4_000_000L),
                        sampleClip("c2", 4_000_000L, 4_000_000L)
                    )
                )
            )
        )
        val beats = listOf(0L, 1_500_000L, 3_000_000L)
        val (montage, alignedCount) = EditorSmartActionsEngine.buildBeatCutMontage(project, "v1", beats)

        assertEquals(2, alignedCount)
        val clips = montage.tracks.first().clips
        assertEquals(0L, clips[0].timelineStartUs)
        assertEquals(1_500_000L, clips[0].sourceEndUs)
        assertEquals(1_500_000L, clips[1].timelineStartUs)
        assertEquals(1_500_000L, clips[1].sourceEndUs)
        assertEquals("dissolve", clips[1].inTransition.type)
        assertEquals(3_000_000L, montage.durationUs)
    }

    @Test
    fun closeAllGaps_shiftsPrimaryAndLinkedTracksAndSubtitles() {
        val project = EditorProject(
            id = "p_gaps",
            name = "Gap Test",
            tracks = listOf(
                EditorTrack(
                    id = "v1",
                    name = "Video",
                    type = TrackType.VIDEO,
                    clips = listOf(
                        sampleClip("v_a", 0L, 2_000_000L),
                        sampleClip("v_b", 3_500_000L, 2_000_000L) // 1.5s gap
                    )
                ),
                EditorTrack(
                    id = "a1",
                    name = "Audio",
                    type = TrackType.AUDIO,
                    clips = listOf(
                        sampleClip("a_b", 3_500_000L, 1_500_000L)
                    )
                )
            ),
            subtitles = listOf(
                SubtitleCue(id = "s1", startUs = 3_600_000L, endUs = 4_600_000L, originalText = "Hello")
            )
        )

        val (closed, gapCount) = EditorSmartActionsEngine.closeAllGaps(project, "v1")
        assertEquals(1, gapCount)
        assertEquals(2_000_000L, closed.tracks[0].clips[1].timelineStartUs)
        assertEquals(2_000_000L, closed.tracks[1].clips[0].timelineStartUs)
        assertEquals(2_100_000L, closed.subtitles[0].startUs)
        assertEquals(4_000_000L, closed.durationUs)
    }

    @Test
    fun socialExportPresets_andSafeZoneViolations() {
        val base = ExportRenderProfile()
        val durationUs = 30_000_000L // 30s
        val smallShare = SocialExportPresets.applyPreset(base, SocialExportPresets.SMALL_SHARE_16MB, durationUs)
        assertEquals(ExportResolution.HD_720P, smallShare.resolution)
        assertNotNull(smallShare.customVideoBitrateMbps)
        val estMb = SocialExportPresets.estimateSizeMb(durationUs, smallShare.customVideoBitrateMbps!!, smallShare.audioBitrateKbps)
        assertTrue("Expected Share <16MB preset to target under 16 MB, got $estMb MB", estMb < 16.0f)

        val riskyProject = EditorProject(
            id = "p_risk",
            name = "Risky Overlay",
            depthTypography = DepthTypographySpec(enabled = true, headline = "BOOM", verticalBias = 0.08f),
            subtitles = listOf(SubtitleCue(id = "s1", startUs = 0L, endUs = 1_000_000L, originalText = "Hi")),
            subtitleStyle = SubtitleStyleSpec(verticalPosition = 0.93f, burnInOnExport = true),
            tracks = listOf(
                EditorTrack(
                    id = "t1",
                    name = "Text",
                    type = TrackType.TEXT,
                    clips = listOf(sampleClip("txt1", 0L, translateY = 0.46f))
                )
            )
        )
        val warnings = SocialExportPresets.checkSafeZoneViolations(riskyProject)
        assertEquals(3, warnings.size)
    }
}
