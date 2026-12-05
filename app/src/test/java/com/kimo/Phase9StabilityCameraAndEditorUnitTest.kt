package com.kimo

import com.kimo.core.assets.OpenSourceStickerClient
import com.kimo.core.model.TextOverlayStyleSpec
import com.kimo.core.model.TrackType
import com.kimo.feature.camera.domain.model.CameraCapabilities
import com.kimo.feature.camera.domain.model.CameraCaptureMode
import com.kimo.feature.camera.domain.model.CameraTool
import com.kimo.feature.camera.presentation.components.computeCenteredModeOffsetPx
import com.kimo.feature.camera.presentation.components.resolveDraggedModeIndex
import com.kimo.feature.camera.presentation.components.visibleRailToolsForMode
import com.kimo.feature.camera.sensors.HorizonRollTrack
import com.kimo.features.studio.StudioContextualTools
import com.kimo.features.studio.StudioToolOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Phase9StabilityCameraAndEditorUnitTest {

    @Test
    fun `open source asset search normalizes blank and multi-word queries cleanly`() {
        assertEquals("star", OpenSourceStickerClient.buildEffectiveSearchQuery(""))
        assertEquals("star", OpenSourceStickerClient.buildEffectiveSearchQuery("   "))
        assertEquals("fire", OpenSourceStickerClient.buildEffectiveSearchQuery("fire"))
        assertEquals("neon arrow", OpenSourceStickerClient.buildEffectiveSearchQuery("  neon   arrow  "))
        assertEquals("camera", OpenSourceStickerClient.buildEffectiveSearchQuery("camera lens sparkle badge"))
        assertTrue(OpenSourceStickerClient.ICONIFY_HOSTS.size >= 2)
    }

    @Test
    fun `camera zoom stops expose 0_5x ultra wide stop when physical ultra wide lens is available`() {
        val stops = CameraCapabilities.buildZoomStops(
            minZoom = 1.0f,
            maxZoom = 8.0f,
            forceIncludeUltraWideStop = true
        )
        assertTrue("Expected 0.5x stop in $stops", stops.any { it.label == "0.5x" && it.ratio <= 0.55f })
        assertTrue("Expected 1x optical stop in $stops", stops.any { it.label == "1x" && it.ratio == 1.0f })
    }

    @Test
    fun `camera mode carousel centers active mode at 0px and resolves live drag accurately`() {
        val slotW = 120f
        assertEquals(0f, computeCenteredModeOffsetPx(modeIndex = 1, activeIndex = 1, slotWidthPx = slotW, liveDragPx = 0f), 0.001f)
        assertEquals(-slotW, computeCenteredModeOffsetPx(modeIndex = 0, activeIndex = 1, slotWidthPx = slotW, liveDragPx = 0f), 0.001f)
        assertEquals(slotW, computeCenteredModeOffsetPx(modeIndex = 2, activeIndex = 1, slotWidthPx = slotW, liveDragPx = 0f), 0.001f)

        // Dragging right (+110px) pulls previous mode (index 0) into center
        assertEquals(0, resolveDraggedModeIndex(activeIndex = 1, liveDragPx = 110f, slotWidthPx = slotW, modeCount = 3))
        // Dragging left (-110px) pulls next mode (index 2) into center
        assertEquals(2, resolveDraggedModeIndex(activeIndex = 1, liveDragPx = -110f, slotWidthPx = slotW, modeCount = 3))
        // Clamped within bounds
        assertEquals(0, resolveDraggedModeIndex(activeIndex = 0, liveDragPx = 400f, slotWidthPx = slotW, modeCount = 3))
        assertEquals(2, resolveDraggedModeIndex(activeIndex = 2, liveDragPx = -400f, slotWidthPx = slotW, modeCount = 3))
    }

    @Test
    fun `camera left rail removes duplicate Effects and Timer and filters tools per capture mode`() {
        val photoTools = visibleRailToolsForMode(CameraCaptureMode.PHOTO)
        val videoTools = visibleRailToolsForMode(CameraCaptureMode.VIDEO)
        val slowMoTools = visibleRailToolsForMode(CameraCaptureMode.SLOW_MO)

        for (list in listOf(photoTools, videoTools, slowMoTools)) {
            assertFalse("EFFECTS must not duplicate on left rail", CameraTool.EFFECTS in list)
            assertFalse("TIMER must not duplicate on left rail", CameraTool.TIMER in list)
        }
        assertFalse("Photo mode hides Teleprompter", CameraTool.TELEPROMPTER in photoTools)
        assertFalse("Photo mode hides Speed", CameraTool.SPEED in photoTools)
        assertTrue("Video mode includes Teleprompter", CameraTool.TELEPROMPTER in videoTools)
        assertFalse("Slow-Mo mode hides Speed from rail since dedicated Speed+FPS bar is on-screen", CameraTool.SPEED in slowMoTools)
        assertFalse("Slow-Mo mode hides Teleprompter", CameraTool.TELEPROMPTER in slowMoTools)
    }

    @Test
    fun `contextual studio dock exposes dedicated Extract Audio on video clips and Record on global dock`() {
        val videoTools = StudioContextualTools.resolveTools(TrackType.VIDEO, forceGlobalTools = false)
        assertTrue(StudioToolOption.EXTRACT_AUDIO in videoTools)

        val globalTools = StudioContextualTools.resolveTools(null, forceGlobalTools = false)
        assertTrue(StudioToolOption.VOICEOVER in globalTools)
    }

    @Test
    fun `default text overlay style adheres to 2027 minimal borderless editorial design`() {
        val style = TextOverlayStyleSpec()
        assertEquals(0.0f, style.backgroundAlpha, 0.001f)
        assertFalse(style.outlineEnabled)
        assertTrue(style.shadowEnabled)
        assertTrue(style.letterSpacingSp > 0f)
    }

    @Test
    fun `horizon lock math normalizes 360 degree roll and computes safe crop scale`() {
        assertEquals(-170f, HorizonRollTrack.normalizeAngleDegrees(190f), 0.01f)
        assertEquals(170f, HorizonRollTrack.normalizeAngleDegrees(-190f), 0.01f)
        val scaleAt45 = HorizonRollTrack.computeAdaptiveCropScale(45f, 16f / 9f)
        assertTrue("Expected crop scale > 1.3 at 45 deg, got $scaleAt45", scaleAt45 > 1.3f)
    }
}
