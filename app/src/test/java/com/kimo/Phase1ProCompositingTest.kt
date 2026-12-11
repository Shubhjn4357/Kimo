package com.kimo

import com.kimo.core.model.ChromaKeySpec
import com.kimo.core.model.ClipBlendMode
import com.kimo.core.model.ColorGradeSpec
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.EditorTrack
import com.kimo.core.model.TrackType
import com.kimo.core.model.VideoMaskShape
import com.kimo.core.model.VideoMaskSpec
import com.kimo.core.motion.MotionCurveEvaluator
import com.kimo.core.rendering.StudioCompositingEngine
import com.kimo.core.timeline.TimelineEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase1ProCompositingTest {

    private fun sampleProject(): EditorProject {
        val baseClip = EditorClip(
            id = "clip_v1",
            assetId = "asset_1",
            label = "Main Clip",
            timelineStartUs = 0L,
            sourceStartUs = 0L,
            sourceEndUs = 6_000_000L
        )
        return EditorProject(
            id = "proj_phase1",
            name = "Phase 1 Compositing",
            tracks = listOf(
                EditorTrack(
                    id = "track_v1",
                    name = "Video 1",
                    type = TrackType.VIDEO,
                    clips = listOf(baseClip)
                )
            )
        )
    }

    @Test
    fun chromaKey_removesPureGreenAndPreservesSkinAndRed() {
        val spec = ChromaKeySpec(
            enabled = true,
            keyColorHex = 0xFF00D464L,
            strength = 0.42f,
            feather = 0.16f,
            spillSuppression = 0.4f
        )
        val keyR = 0.0f
        val keyG = 0.83f
        val keyB = 0.39f
        // Exact green-screen pixel -> fully transparent
        val greenAlpha = StudioCompositingEngine.evaluateChromaKeyAlpha(
            r = 0.0f,
            g = 0.83f,
            b = 0.39f,
            keyR = keyR,
            keyG = keyG,
            keyB = keyB,
            strength = spec.strength,
            feather = spec.feather
        )
        assertTrue("Expected green screen pixel to be keyed out, got alpha=$greenAlpha", greenAlpha < 0.05f)

        // Warm skin tone / red foreground pixel -> fully opaque
        val skinAlpha = StudioCompositingEngine.evaluateChromaKeyAlpha(
            r = 0.88f,
            g = 0.62f,
            b = 0.50f,
            keyR = keyR,
            keyG = keyG,
            keyB = keyB,
            strength = spec.strength,
            feather = spec.feather
        )
        assertTrue("Expected foreground skin pixel to remain opaque, got alpha=$skinAlpha", skinAlpha > 0.95f)
    }

    @Test
    fun videoMask_evaluatesAllSixShapesAndInversionAccurately() {
        // Circle mask centered at (0.5, 0.5)
        val circle = VideoMaskSpec(
            shape = VideoMaskShape.CIRCLE,
            centerX = 0.5f,
            centerY = 0.5f,
            width = 0.5f,
            height = 0.5f,
            feather = 0.05f
        )
        assertTrue(StudioCompositingEngine.evaluateMaskCoverage(0.5f, 0.5f, circle) > 0.95f)
        assertTrue(StudioCompositingEngine.evaluateMaskCoverage(0.05f, 0.05f, circle) < 0.05f)

        // Inverted circle flips interior/exterior
        val invertedCircle = circle.copy(inverted = true)
        assertTrue(StudioCompositingEngine.evaluateMaskCoverage(0.5f, 0.5f, invertedCircle) < 0.05f)
        assertTrue(StudioCompositingEngine.evaluateMaskCoverage(0.05f, 0.05f, invertedCircle) > 0.95f)

        // Rectangle, Linear, Mirror, Heart, Star all cover center cleanly
        listOf(
            VideoMaskShape.RECTANGLE,
            VideoMaskShape.MIRROR,
            VideoMaskShape.HEART,
            VideoMaskShape.STAR
        ).forEach { shape ->
            val spec = VideoMaskSpec(shape = shape, centerX = 0.5f, centerY = 0.5f, width = 0.6f, height = 0.6f, feather = 0.04f)
            val centerCov = StudioCompositingEngine.evaluateMaskCoverage(0.5f, 0.5f, spec)
            val cornerCov = StudioCompositingEngine.evaluateMaskCoverage(0.02f, 0.02f, spec)
            assertTrue("Expected $shape center covered ($centerCov)", centerCov > 0.85f)
            assertTrue("Expected $shape corner masked out ($cornerCov)", cornerCov < 0.15f)
        }

        // Linear split keeps upper half and masks lower half
        val linear = VideoMaskSpec(shape = VideoMaskShape.LINEAR, centerX = 0.5f, centerY = 0.5f, feather = 0.05f)
        assertTrue(StudioCompositingEngine.evaluateMaskCoverage(0.5f, 0.15f, linear) > 0.95f)
        assertTrue(StudioCompositingEngine.evaluateMaskCoverage(0.5f, 0.85f, linear) < 0.05f)
    }

    @Test
    fun maskKeyframes_interpolateSmoothlyAcrossPlayhead() {
        var project = sampleProject()
        val initialMask = VideoMaskSpec(
            shape = VideoMaskShape.CIRCLE,
            centerX = 0.25f,
            centerY = 0.30f,
            width = 0.40f,
            height = 0.40f,
            rotationDegrees = 0f,
            feather = 0.10f
        )
        project = TimelineEngine.updateClipVideoMask(project, "track_v1", "clip_v1", initialMask, playheadUs = 0L)
        project = TimelineEngine.toggleClipMaskKeyframes(project, "track_v1", "clip_v1", playheadUs = 0L)
        assertTrue(
            MotionCurveEvaluator.hasMaskKeyframeNear(
                project.tracks.first().clips.first(),
                playheadUs = 0L
            )
        )

        // Move to 2.0s and update mask -> auto-inserts second mask keyframe
        val secondMask = initialMask.copy(centerX = 0.75f, centerY = 0.70f, rotationDegrees = 90f, feather = 0.50f)
        project = TimelineEngine.updateClipVideoMask(project, "track_v1", "clip_v1", secondMask, playheadUs = 2_000_000L)

        val clip = project.tracks.first().clips.first()
        val midMask = MotionCurveEvaluator.evaluateMaskAt(clip, localTimeOffsetUs = 1_000_000L)
        assertEquals(0.50f, midMask.centerX, 0.05f)
        assertEquals(0.50f, midMask.centerY, 0.05f)
        assertEquals(45f, midMask.rotationDegrees, 5f)
        assertEquals(0.30f, midMask.feather, 0.05f)
    }

    @Test
    fun adjustmentLayer_appliesAcrossTimeRangeAndMergesColorGrade() {
        val baseProject = sampleProject()
        val (withAdj, ids) = TimelineEngine.addAdjustmentLayerClip(
            project = baseProject,
            playheadUs = 1_000_000L,
            durationUs = 3_000_000L
        )
        val (adjTrackId, adjClipId) = ids
        val adjTrack = withAdj.tracks.firstOrNull { it.id == adjTrackId }
        assertNotNull(adjTrack)
        assertEquals(TrackType.ADJUSTMENT, adjTrack?.type)

        // Apply exposure + contrast grade to the Adjustment clip
        val gradedProject = withAdj.copy(
            tracks = withAdj.tracks.map { t ->
                if (t.id != adjTrackId) t
                else t.copy(
                    clips = t.clips.map { c ->
                        if (c.id != adjClipId) c
                        else c.copy(
                            colorGrade = ColorGradeSpec(
                                enabled = true,
                                exposure = 0.45f,
                                contrast = 0.25f,
                                saturation = 0.20f
                            )
                        )
                    }
                )
            }
        )

        // Outside adjustment range -> no active adjustment clips
        assertTrue(TimelineEngine.resolveActiveAdjustmentClips(gradedProject, playheadUs = 500_000L).isEmpty())

        // Inside adjustment range -> adjustment clip active and merges cleanly with base clip grade
        val activeAt2s = TimelineEngine.resolveActiveAdjustmentClips(gradedProject, playheadUs = 2_000_000L)
        assertEquals(1, activeAt2s.size)

        val merged = StudioCompositingEngine.mergeAdjustmentColorGrades(
            base = ColorGradeSpec(enabled = true, exposure = 0.15f, contrast = 0.10f),
            adjustments = activeAt2s.map { it.colorGrade }
        )
        assertTrue(merged.enabled)
        assertEquals(0.60f, merged.exposure, 0.001f)
        assertEquals(0.35f, merged.contrast, 0.001f)
        assertEquals(0.20f, merged.saturation, 0.001f)
    }

    @Test
    fun blendModeAndChromaUpdates_persistNonDestructively() {
        var project = sampleProject()
        project = TimelineEngine.updateClipBlendMode(project, "track_v1", "clip_v1", ClipBlendMode.SCREEN, opacity = 0.72f)
        val afterBlend = project.tracks.first().clips.first()
        assertEquals(ClipBlendMode.SCREEN, afterBlend.blendMode)
        assertEquals(0.72f, afterBlend.transform.opacity, 0.001f)

        val chroma = ChromaKeySpec(enabled = true, keyColorHex = 0xFF0066FFL, strength = 0.55f, showAlphaMatte = true)
        project = TimelineEngine.updateClipChromaKey(project, "track_v1", "clip_v1", chroma)
        val afterChroma = project.tracks.first().clips.first()
        assertTrue(afterChroma.chromaKey.enabled)
        assertEquals(0xFF0066FFL, afterChroma.chromaKey.keyColorHex)
        assertTrue(afterChroma.chromaKey.showAlphaMatte)
        assertFalse(afterChroma.videoMask.isActive)
    }
}
