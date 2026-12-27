package com.kimo

import com.kimo.core.model.DepthTypographySpec
import com.kimo.core.rendering.DepthTypographyBurnInOverlay
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DepthExportParityRobolectricTest {

    @Test
    fun depthExportOverlay_keepsNative1080pScaleAndPreviewHeadlineParity() {
        assertEquals(1f, DepthTypographyBurnInOverlay.computeOverlayScale(1080, 1920), 0.0001f)
        assertEquals(1f, DepthTypographyBurnInOverlay.computeOverlayScale(1920, 1080), 0.0001f)
        assertEquals(0.5f, DepthTypographyBurnInOverlay.computeOverlayScale(3840, 2160), 0.0001f)

        val spec = DepthTypographySpec(enabled = true, headline = "HERO", scaleFactor = 1f)
        val previewPx = DepthTypographyBurnInOverlay.computeExportHeadlinePx(360f, 640f, spec, giantBackground = false)
        val export1080Px = DepthTypographyBurnInOverlay.computeExportHeadlinePx(1080f, 1920f, spec, giantBackground = false)
        assertEquals(previewPx * 3f, export1080Px, 0.5f)
        assertEquals(export1080Px / 1080f, previewPx / 360f, 0.001f)
    }
}
