package com.kimo

import com.kimo.core.color.HslSecondaryShaderEngine
import com.kimo.core.color.VideoScopesEngine
import com.kimo.core.model.AudioEnhancementSpec
import com.kimo.core.model.CanvasBackgroundMode
import com.kimo.core.model.CanvasBackgroundSpec
import com.kimo.core.model.ChromaKeySpec
import com.kimo.core.model.ClipAttributeCategory
import com.kimo.core.model.ClipBlendMode
import com.kimo.core.model.ColorGradeSpec
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.EditorTrack
import com.kimo.core.model.HslBandAdjustment
import com.kimo.core.model.HslColorBand
import com.kimo.core.model.TrackType
import com.kimo.core.model.TransformSpec
import com.kimo.core.model.VideoMaskShape
import com.kimo.core.model.VideoMaskSpec
import com.kimo.core.rendering.StudioCompositingEngine
import com.kimo.core.timeline.TimelineEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class Phase3ColorScopesAndAttributesTest {

    @Test
    fun `rgbToHsl and hslToRgb round trip across primary and secondary hues`() {
        val samples = listOf(
            Triple(1f, 0f, 0f),
            Triple(0f, 1f, 0f),
            Triple(0f, 0f, 1f),
            Triple(1f, 0.5f, 0f),
            Triple(0f, 0.85f, 0.85f),
            Triple(0.75f, 0.25f, 0.85f)
        )
        samples.forEach { (r, g, b) ->
            val (h, s, l) = HslSecondaryShaderEngine.rgbToHsl(r, g, b)
            val (rr, gg, bb) = HslSecondaryShaderEngine.hslToRgb(h, s, l)
            assertTrue("R mismatch for ($r,$g,$b) -> ($rr,$gg,$bb)", abs(r - rr) < 0.01f)
            assertTrue("G mismatch for ($r,$g,$b) -> ($rr,$gg,$bb)", abs(g - gg) < 0.01f)
            assertTrue("B mismatch for ($r,$g,$b) -> ($rr,$gg,$bb)", abs(b - bb) < 0.01f)
        }
    }

    @Test
    fun `nearestBandForRgb maps sampled canvas colors to expected 8-channel bands`() {
        assertEquals(HslColorBand.RED, HslSecondaryShaderEngine.nearestBandForRgb(0.95f, 0.1f, 0.1f))
        assertEquals(HslColorBand.ORANGE, HslSecondaryShaderEngine.nearestBandForRgb(0.95f, 0.52f, 0.1f))
        assertEquals(HslColorBand.YELLOW, HslSecondaryShaderEngine.nearestBandForRgb(0.95f, 0.92f, 0.1f))
        assertEquals(HslColorBand.GREEN, HslSecondaryShaderEngine.nearestBandForRgb(0.15f, 0.85f, 0.2f))
        assertEquals(HslColorBand.AQUA, HslSecondaryShaderEngine.nearestBandForRgb(0.1f, 0.85f, 0.88f))
        assertEquals(HslColorBand.BLUE, HslSecondaryShaderEngine.nearestBandForRgb(0.12f, 0.22f, 0.96f))
        assertEquals(HslColorBand.PURPLE, HslSecondaryShaderEngine.nearestBandForRgb(0.62f, 0.18f, 0.94f))
        assertEquals(HslColorBand.MAGENTA, HslSecondaryShaderEngine.nearestBandForRgb(0.94f, 0.15f, 0.65f))
    }

    @Test
    fun `apply8ChannelHsl isolates targeted blue band without shifting pure red or gray`() {
        val bands = mapOf(
            HslColorBand.BLUE to HslBandAdjustment(
                hueShiftDeg = -45f,
                saturationDelta = -0.5f,
                luminanceDelta = 0.4f
            )
        )
        // Pure blue pixel MUST shift significantly
        val (br, bg, bb) = HslSecondaryShaderEngine.apply8ChannelHsl(0.05f, 0.10f, 0.95f, bands)
        assertTrue("Blue pixel should lighten/shift toward cyan", bg > 0.25f)

        // Pure red pixel MUST remain untouched
        val (rr, rg, rb) = HslSecondaryShaderEngine.apply8ChannelHsl(0.92f, 0.08f, 0.08f, bands)
        assertEquals(0.92f, rr, 0.005f)
        assertEquals(0.08f, rg, 0.005f)
        assertEquals(0.08f, rb, 0.005f)

        // Neutral gray pixel MUST remain untouched
        val (gr, gg, gb) = HslSecondaryShaderEngine.apply8ChannelHsl(0.5f, 0.5f, 0.5f, bands)
        assertEquals(0.5f, gr, 0.001f)
        assertEquals(0.5f, gg, 0.001f)
        assertEquals(0.5f, gb, 0.001f)
    }

    @Test
    fun `mergeAdjustmentColorGrades combines 8-channel hslBands additively across adjustment layers`() {
        val base = ColorGradeSpec(
            enabled = true,
            hslBands = mapOf(
                HslColorBand.BLUE to HslBandAdjustment(hueShiftDeg = 10f, saturationDelta = 0.2f, luminanceDelta = 0.1f)
            )
        )
        val adj1 = ColorGradeSpec(
            enabled = true,
            hslBands = mapOf(
                HslColorBand.BLUE to HslBandAdjustment(hueShiftDeg = 15f, saturationDelta = 0.1f, luminanceDelta = -0.05f),
                HslColorBand.ORANGE to HslBandAdjustment(hueShiftDeg = -8f, saturationDelta = 0.25f)
            )
        )
        val merged = StudioCompositingEngine.mergeAdjustmentColorGrades(base, listOf(adj1))
        assertTrue(merged.enabled)
        assertEquals(25f, merged.hslBands[HslColorBand.BLUE]?.hueShiftDeg ?: 0f, 0.01f)
        assertEquals(0.3f, merged.hslBands[HslColorBand.BLUE]?.saturationDelta ?: 0f, 0.01f)
        assertEquals(-8f, merged.hslBands[HslColorBand.ORANGE]?.hueShiftDeg ?: 0f, 0.01f)
    }

    @Test
    fun `VideoScopesEngine telemetry reacts to exposure boost and detects highlight clipping`() {
        val neutral = VideoScopesEngine.analyzeCalibratedColorBars(ColorGradeSpec(enabled = false))
        val boosted = VideoScopesEngine.analyzeCalibratedColorBars(
            ColorGradeSpec(enabled = true, exposure = 0.85f, brightness = 0.35f)
        )
        assertTrue("Exposure boost should increase average IRE", boosted.avgLumaIre > neutral.avgLumaIre + 15)
        assertTrue("Strong exposure boost should report clipped highlights", boosted.clippedHighlightsPct > 0f)
        assertTrue("Vectorscope should emit chroma dots", neutral.vectorDots.isNotEmpty())
        assertEquals(VideoScopesEngine.WAVEFORM_COLS * VideoScopesEngine.VERTICAL_BINS, neutral.lumaGrid.size)
    }

    @Test
    fun `TimelineEngine updateCanvasBackground and selective copy paste attributes preserve untoggled categories`() {
        val clipA = EditorClip(
            id = "clip_a",
            assetId = "asset_1",
            label = "Clip A",
            timelineStartUs = 0L,
            sourceStartUs = 0L,
            sourceEndUs = 3_000_000L,
            colorGrade = ColorGradeSpec(
                enabled = true,
                contrast = 0.42f,
                temperature = 0.3f,
                hslBands = mapOf(HslColorBand.AQUA to HslBandAdjustment(hueShiftDeg = -20f, saturationDelta = 0.45f))
            ),
            blendMode = ClipBlendMode.SCREEN,
            videoMask = VideoMaskSpec(shape = VideoMaskShape.CIRCLE, feather = 0.25f),
            chromaKey = ChromaKeySpec(enabled = true, keyColorHex = 0xFF00FF00L, strength = 0.32f),
            transform = TransformSpec(scaleX = 1.4f, scaleY = 1.4f, rotationDegrees = 18f),
            audioEnhancement = AudioEnhancementSpec(noiseCleanEnabled = true, volume = 1.45f)
        )
        val clipB = EditorClip(
            id = "clip_b",
            assetId = "asset_2",
            label = "Clip B",
            timelineStartUs = 3_000_000L,
            sourceStartUs = 0L,
            sourceEndUs = 3_000_000L,
            transform = TransformSpec(scaleX = 1.0f, scaleY = 1.0f, rotationDegrees = 0f),
            blendMode = ClipBlendMode.NORMAL
        )
        val project = EditorProject(
            id = "proj_p3",
            name = "Phase 3 Test",
            tracks = listOf(
                EditorTrack(id = "v1", name = "Video 1", type = TrackType.VIDEO, clips = listOf(clipA, clipB))
            )
        )

        // 1. Canvas Background Fill update
        val fillSpec = CanvasBackgroundSpec(
            mode = CanvasBackgroundMode.GRADIENT,
            primaryColorHex = 0xFF1D4ED8L,
            secondaryColorHex = 0xFF7C3AEDL,
            gradientAngleDeg = 45f
        )
        val withFill = TimelineEngine.updateCanvasBackground(project, fillSpec)
        assertEquals(CanvasBackgroundMode.GRADIENT, withFill.canvasBackground.mode)
        assertEquals(45f, withFill.canvasBackground.gradientAngleDeg, 0.01f)

        // 2. Selective Paste ONLY HSL + BLEND onto Clip B (Motion, Mask, Chroma, and Base Color contrast stay unchanged!)
        val clipboard = TimelineEngine.copyClipAttributes(clipA)
        val pastedSingle = TimelineEngine.pasteClipAttributes(
            project = withFill,
            clipboard = clipboard,
            categories = setOf(ClipAttributeCategory.HSL, ClipAttributeCategory.BLEND),
            targetTrackId = "v1",
            targetClipId = "clip_b",
            applyToAllClips = false
        )
        val updatedB = pastedSingle.tracks.first().clips.first { it.id == "clip_b" }
        assertEquals(ClipBlendMode.SCREEN, updatedB.blendMode)
        assertEquals(-20f, updatedB.colorGrade.hslBands[HslColorBand.AQUA]?.hueShiftDeg ?: 0f, 0.01f)
        assertEquals(0f, updatedB.colorGrade.contrast, 0.001f) // Base color was NOT selected!
        assertEquals(VideoMaskShape.NONE, updatedB.videoMask.shape) // Mask was NOT selected!
        assertFalse(updatedB.chromaKey.enabled) // Chroma was NOT selected!
        assertEquals(1.0f, updatedB.transform.scaleX, 0.001f) // Motion was NOT selected!

        // 3. Batch Apply All Clips for MASK + COLOR
        val pastedAll = TimelineEngine.pasteClipAttributes(
            project = withFill,
            clipboard = clipboard,
            categories = setOf(ClipAttributeCategory.COLOR, ClipAttributeCategory.MASK),
            targetTrackId = "v1",
            targetClipId = "clip_b",
            applyToAllClips = true
        )
        val updatedAllB = pastedAll.tracks.first().clips.first { it.id == "clip_b" }
        assertEquals(0.42f, updatedAllB.colorGrade.contrast, 0.01f)
        assertEquals(VideoMaskShape.CIRCLE, updatedAllB.videoMask.shape)
        assertNotEquals(ClipBlendMode.SCREEN, updatedAllB.blendMode)
    }
}
