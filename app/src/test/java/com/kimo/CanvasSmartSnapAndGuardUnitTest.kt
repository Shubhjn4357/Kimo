package com.kimo

import com.kimo.features.studio.clampBaseVideoPan
import com.kimo.features.studio.computeSmartSnap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CanvasSmartSnapAndGuardUnitTest {

    @Test
    fun smartSnapLocksToCenterWithinThreshold() {
        val result = computeSmartSnap(rawOffsetX = 0.012f, rawOffsetY = -0.014f)
        assertEquals(0f, result.offsetX, 0.0001f)
        assertEquals(0f, result.offsetY, 0.0001f)
        assertEquals(0f, result.guideX!!, 0.0001f)
        assertEquals(0f, result.guideY!!, 0.0001f)
    }

    @Test
    fun smartSnapLocksToRuleOfThirds() {
        val third = 1f / 6f
        val result = computeSmartSnap(rawOffsetX = third + 0.008f, rawOffsetY = -third - 0.005f)
        assertEquals(third, result.offsetX, 0.0001f)
        assertEquals(-third, result.offsetY, 0.0001f)
        assertEquals(third, result.guideX!!, 0.0001f)
        assertEquals(-third, result.guideY!!, 0.0001f)
    }

    @Test
    fun smartSnapRespectsSafeZoneFlag() {
        val offResult = computeSmartSnap(rawOffsetX = 0.395f, rawOffsetY = 0.295f, includeSafeZone = false)
        assertEquals(0.395f, offResult.offsetX, 0.0001f)
        assertEquals(0.295f, offResult.offsetY, 0.0001f)
        assertNull(offResult.guideX)
        assertNull(offResult.guideY)

        val onResult = computeSmartSnap(rawOffsetX = 0.395f, rawOffsetY = 0.295f, includeSafeZone = true)
        assertEquals(0.40f, onResult.offsetX, 0.0001f)
        assertEquals(0.30f, onResult.offsetY, 0.0001f)
        assertEquals(0.40f, onResult.guideX!!, 0.0001f)
        assertEquals(0.30f, onResult.guideY!!, 0.0001f)
    }

    @Test
    fun smartSnapAlignsToOtherVisibleLayerCenters() {
        val result = computeSmartSnap(
            rawOffsetX = 0.244f,
            rawOffsetY = -0.105f,
            otherLayerCentersX = listOf(0.25f),
            otherLayerCentersY = listOf(-0.10f)
        )
        assertEquals(0.25f, result.offsetX, 0.0001f)
        assertEquals(-0.10f, result.offsetY, 0.0001f)
        assertEquals(0.25f, result.guideX!!, 0.0001f)
        assertEquals(-0.10f, result.guideY!!, 0.0001f)
    }

    @Test
    fun smartSnapLeavesOffsetFreeOutsideAllThresholds() {
        val result = computeSmartSnap(rawOffsetX = 0.08f, rawOffsetY = -0.27f)
        assertEquals(0.08f, result.offsetX, 0.0001f)
        assertEquals(-0.27f, result.offsetY, 0.0001f)
        assertNull(result.guideX)
        assertNull(result.guideY)
    }

    @Test
    fun clampBaseVideoPanLocksUnrotatedVideoAtFitScale() {
        val (x, y) = clampBaseVideoPan(
            translateX = 0.25f,
            translateY = -0.35f,
            scaleX = 1.0f,
            scaleY = 1.005f,
            rotationDegrees = 0f
        )
        assertEquals(0f, x, 0.0001f)
        assertEquals(0f, y, 0.0001f)
    }

    @Test
    fun clampBaseVideoPanClampsUnrotatedZoomedVideoToOverflow() {
        val (x, y) = clampBaseVideoPan(
            translateX = 0.40f,
            translateY = -0.30f,
            scaleX = 1.50f,
            scaleY = 1.20f,
            rotationDegrees = 0.1f
        )
        // Overflow is (scale - 1) * 0.5 -> X max 0.25, Y max 0.10
        assertEquals(0.25f, x, 0.0001f)
        assertEquals(-0.10f, y, 0.0001f)
    }

    @Test
    fun clampBaseVideoPanAllowsFreePanWhenRotated() {
        val (x, y) = clampBaseVideoPan(
            translateX = 0.45f,
            translateY = -0.60f,
            scaleX = 1.0f,
            scaleY = 1.0f,
            rotationDegrees = 12f
        )
        assertEquals(0.45f, x, 0.0001f)
        assertEquals(-0.60f, y, 0.0001f)
    }
}
