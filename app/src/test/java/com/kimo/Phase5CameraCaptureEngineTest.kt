package com.kimo

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.media3.common.util.UnstableApi
import com.kimo.design.tokens.KimoTheme
import com.kimo.feature.camera.domain.model.CameraCapabilities
import com.kimo.feature.camera.domain.model.CameraCaptureMode
import com.kimo.feature.camera.domain.model.FocusTapIndicator
import com.kimo.feature.camera.domain.model.GreenScreenConfig
import com.kimo.feature.camera.effects.ChromaKeyGlEffect
import com.kimo.feature.camera.effects.HorizonLockGlEffect
import com.kimo.feature.camera.presentation.components.CameraZoomSelector
import com.kimo.feature.camera.sensors.CameraOrientationSensor
import com.kimo.feature.camera.sensors.HorizonRollTrack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Phase5CameraCaptureEngineTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun buildZoomStopsFlagsOpticalLensesAccuratelyForUltraWideAndTelephoto() {
        val stops = CameraCapabilities.buildZoomStops(
            minZoom = 0.5f,
            maxZoom = 10.0f,
            physicalOpticalRatios = listOf(0.5f, 1.0f, 3.0f)
        )
        assertEquals(listOf("0.5x", "1x", "2x", "3x", "5x"), stops.map { it.label })
        assertTrue(stops.first { it.label == "0.5x" }.isOpticalEquivalent)
        assertTrue(stops.first { it.label == "1x" }.isOpticalEquivalent)
        assertFalse(stops.first { it.label == "2x" }.isOpticalEquivalent)
        assertTrue(stops.first { it.label == "3x" }.isOpticalEquivalent)
        assertFalse(stops.first { it.label == "5x" }.isOpticalEquivalent)
    }

    @Test
    fun buildZoomStopsFormatsNonStandardUltraWideRatioAndFallbackOpticalFlags() {
        val stops = CameraCapabilities.buildZoomStops(minZoom = 0.6f, maxZoom = 8.0f)
        val wide = stops.first()
        assertEquals("0.6x", wide.label)
        assertEquals(0.6f, wide.ratio, 0.001f)
        assertTrue(wide.isOpticalEquivalent)
        // Fallback heuristics when physical ratios aren't reported: 2x & 3x optical on >= 6x max zoom devices
        assertTrue(stops.first { it.label == "2x" }.isOpticalEquivalent)
        assertTrue(stops.first { it.label == "3x" }.isOpticalEquivalent)
        assertFalse(stops.first { it.label == "5x" }.isOpticalEquivalent)
    }

    @Test
    fun cameraCapabilitiesReportHardwareSlowMoAndPlaybackMultipliers() {
        val flagship = CameraCapabilities(
            supportedFps = listOf(24, 30, 60),
            highSpeedFpsOptions = listOf(120, 240)
        )
        assertTrue(flagship.supportsHardwareSlowMo)
        assertEquals(240, flagship.maxSlowMoFps)
        assertEquals(0.25f, flagship.slowMoPlaybackMultiplier(240), 0.001f)
        assertEquals(0.25f, flagship.slowMoPlaybackMultiplier(120), 0.001f)
        assertEquals(0.5f, flagship.slowMoPlaybackMultiplier(60), 0.001f)

        val standard30 = CameraCapabilities(
            supportedFps = listOf(30),
            highSpeedFpsOptions = emptyList()
        )
        assertFalse(standard30.supportsHardwareSlowMo)
        assertEquals(30, standard30.maxSlowMoFps)
        assertEquals(0.5f, standard30.slowMoPlaybackMultiplier(), 0.001f)
        assertTrue(CameraCaptureMode.entries.contains(CameraCaptureMode.SLOW_MO))
    }

    @Test
    fun horizonRollTrackInterpolatesClampsAndSnapshotsAccurately() {
        val track = HorizonRollTrack()
        assertFalse(track.hasMeaningfulTilt())
        assertEquals(0f, track.rollAtTimeUs(500_000L), 0.001f)

        track.recordSample(0L, 0f)
        track.recordSample(1000L, 20f)
        track.recordSample(2000L, 80f) // Should clamp to +45f

        assertTrue(track.hasMeaningfulTilt())
        assertEquals(45f, track.maxAbsRollDegrees(), 0.001f)
        assertEquals(10f, track.rollAtTimeUs(500_000L), 0.01f)
        assertEquals(32.5f, track.rollAtTimeUs(1_500_000L), 0.01f)
        assertEquals(45f, track.rollAtTimeUs(5_000_000L), 0.01f)

        val snap = track.snapshot()
        track.clear()
        assertEquals(0, track.sampleCount())
        assertEquals(3, snap.sampleCount())
        assertEquals(10f, snap.rollAtTimeUs(500_000L), 0.01f)
    }

    @Test
    fun horizonAdaptiveCropScaleIsMonotonicAndPreventsBlackCorners() {
        val levelScale = HorizonRollTrack.computeAdaptiveCropScale(0f, 9f / 16f)
        val slightScale = HorizonRollTrack.computeAdaptiveCropScale(10f, 9f / 16f)
        val steepScale = HorizonRollTrack.computeAdaptiveCropScale(30f, 9f / 16f)
        val symmetricScale = HorizonRollTrack.computeAdaptiveCropScale(-30f, 9f / 16f)

        assertEquals(1.0f, levelScale, 0.001f)
        assertTrue(slightScale > levelScale)
        assertTrue(steepScale > slightScale)
        assertEquals(steepScale, symmetricScale, 0.001f)
    }

    @Test
    fun orientationSensorQuantizeCardinalMaintainsHysteresisDeadband() {
        assertEquals(90f, CameraOrientationSensor.quantizeCardinal(8.0f, 0.2f, 0f), 0.001f)
        assertEquals(-90f, CameraOrientationSensor.quantizeCardinal(-8.0f, 0.2f, 0f), 0.001f)
        assertEquals(180f, CameraOrientationSensor.quantizeCardinal(0.2f, -8.0f, 0f), 0.001f)
        assertEquals(0f, CameraOrientationSensor.quantizeCardinal(0.2f, 8.0f, 90f), 0.001f)
        // Inside hysteresis deadband preserves previous cardinal angle
        assertEquals(90f, CameraOrientationSensor.quantizeCardinal(3.0f, 3.0f, 90f), 0.001f)
    }

    @UnstableApi
    @Test
    fun horizonLockAndChromaKeyGlEffectsEvaluateNoOpAndVideoBackdropCorrectly() {
        val flatTrack = HorizonRollTrack()
        flatTrack.recordSample(0L, 0.1f)
        assertTrue(HorizonLockGlEffect(flatTrack).isNoOp(1080, 1920))

        val tiltedTrack = HorizonRollTrack()
        tiltedTrack.recordSample(0L, 8.5f)
        assertFalse(HorizonLockGlEffect(tiltedTrack).isNoOp(1080, 1920))

        val disabledGreen = ChromaKeyGlEffect(GreenScreenConfig(enabled = false))
        assertTrue(disabledGreen.isNoOp(1080, 1920))

        val videoBackdropGreen = ChromaKeyGlEffect(
            config = GreenScreenConfig(
                enabled = true,
                backgroundLocalPath = "/tmp/backdrop.mp4",
                backgroundIsVideo = true
            ),
            backgroundBitmap = null,
            backgroundVideoPath = "/tmp/backdrop.mp4"
        )
        assertFalse(videoBackdropGreen.isNoOp(1080, 1920))
    }

    @Test
    fun focusTapIndicatorTracksAeAfLockFlag() {
        val unlocked = FocusTapIndicator(0.5f, 0.5f, 100L, isAeAfLocked = false)
        val locked = unlocked.copy(isAeAfLocked = true)
        assertFalse(unlocked.isAeAfLocked)
        assertTrue(locked.isAeAfLocked)
    }

    @Test
    fun cameraZoomSelectorRendersOpticalStopsAndTriggersAnimatedZoom() {
        val stops = CameraCapabilities.buildZoomStops(minZoom = 0.5f, maxZoom = 8.0f)
        var animatedZoom = 1.0f

        composeRule.setContent {
            KimoTheme {
                CameraZoomSelector(
                    stops = stops,
                    currentZoom = animatedZoom,
                    minZoom = 0.5f,
                    maxZoom = 8.0f,
                    hapticsEnabled = false,
                    onSelectZoom = { animatedZoom = it },
                    onAnimateZoomTo = { animatedZoom = it }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("camera_zoom_selector").assertIsDisplayed()
        composeRule.onNodeWithTag("camera_zoom_stop_0.5x").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(0.5f, animatedZoom, 0.01f)

        composeRule.onNodeWithTag("camera_zoom_stop_2x").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(2.0f, animatedZoom, 0.01f)
    }
}
