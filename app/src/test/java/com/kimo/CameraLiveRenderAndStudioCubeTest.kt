package com.kimo

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import android.graphics.Bitmap
import androidx.compose.ui.graphics.Color
import com.kimo.core.model.ColorGradeSpec
import com.kimo.design.components.KimoProFilterStrip
import com.kimo.design.components.ProFilterItem
import com.kimo.design.tokens.KimoTheme
import com.kimo.feature.camera.data.camera.CameraXController
import com.kimo.feature.camera.data.camera.HardwareDslrTelemetry
import com.kimo.feature.camera.domain.model.CameraCaptureMode
import com.kimo.feature.camera.domain.model.CameraEffectKind
import com.kimo.feature.camera.domain.model.CameraEffectSpec
import com.kimo.feature.camera.domain.model.CameraFilterCatalog
import com.kimo.feature.camera.domain.model.CameraFlashMode
import com.kimo.feature.camera.domain.model.CameraQualityConfig
import com.kimo.feature.camera.domain.model.CameraResolution
import com.kimo.feature.camera.domain.model.GreenScreenConfig
import com.kimo.feature.camera.domain.model.PhotographicStylePadConfig
import com.kimo.feature.camera.domain.model.RetouchConfig
import com.kimo.feature.camera.domain.model.StudioPortraitMode
import com.kimo.feature.camera.domain.model.TimerCountdownMode
import com.kimo.feature.camera.effects.CameraLiveGlSurfaceProcessor
import com.kimo.feature.camera.effects.LiveCameraMotionTransform
import com.kimo.feature.camera.effects.LiveCameraRenderParams
import com.kimo.feature.camera.presentation.components.CameraStudioDialSelector
import com.kimo.feature.camera.presentation.components.CameraToolsOptionWindow
import com.kimo.feature.camera.presentation.components.IphoneFilterBottomDock
import com.kimo.feature.camera.presentation.components.IphoneFilterViewfinderIndicator
import com.kimo.feature.camera.presentation.components.IphoneStyleTelemetryHeader
import com.kimo.feature.camera.presentation.components.StudioCube3dMath
import com.kimo.feature.camera.presentation.components.rememberIphoneFilterLiveDragState
import com.kimo.feature.camera.sensors.HorizonRollTrack
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CameraLiveRenderAndStudioCubeTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `default unfiltered camera uses zero-overhead identity passthrough shader`() {
        val params = LiveCameraRenderParams.fromCameraState(
            activeGrade = null,
            activeFilter = CameraFilterCatalog.NONE,
            filterIntensity = 1f,
            retouch = RetouchConfig(),
            activeEffect = CameraEffectSpec(),
            captureMode = CameraCaptureMode.VIDEO,
            studioPortraitMode = StudioPortraitMode.NATURAL,
            studioBlurIntensity = 0.55f,
            greenScreen = GreenScreenConfig(enabled = false),
            useNeuralPersonCutout = false
        )
        assertTrue("Default camera mode must hit 1-instruction passthrough fast path", params.isIdentity)
        assertFalse(params.applyColorMatrix)
        assertFalse(params.studioSpotlightActive)
        assertFalse(params.chromaEnabled)
    }

    @Test
    fun `studio portrait mode and effects pack single-pass GPU shader uniforms`() {
        val params = LiveCameraRenderParams.fromCameraState(
            activeGrade = ColorGradeSpec(enabled = true, contrast = 0.16f, saturation = -1f),
            activeFilter = CameraFilterCatalog.NONE,
            filterIntensity = 1f,
            retouch = RetouchConfig(enabled = true, skinSmoothing = 0.5f),
            activeEffect = CameraEffectSpec(enabled = true, kind = CameraEffectKind.SUBTLE_GRAIN, intensity = 0.6f),
            captureMode = CameraCaptureMode.PORTRAIT,
            studioPortraitMode = StudioPortraitMode.STAGE_MONO,
            studioBlurIntensity = 0.65f,
            greenScreen = GreenScreenConfig(enabled = false),
            useNeuralPersonCutout = false
        )
        assertFalse(params.isIdentity)
        assertTrue(params.applyColorMatrix)
        assertTrue(params.studioSpotlightActive)
        assertTrue(params.radialDepthBlur)
        assertTrue(params.blurRadius > 0.2f)
        assertTrue(params.skinSmooth >= 0.49f)
        assertTrue(params.grainIntensity >= 0.59f)
    }

    @Test
    fun `horizon lock GPU motion transform activates only when enabled and tilted`() {
        val idle = LiveCameraMotionTransform(horizonLockEnabled = false, rollDegrees = 18f)
        assertFalse(idle.hasTransform)

        val active = LiveCameraMotionTransform(horizonLockEnabled = true, rollDegrees = 14.5f, shakeOffsetX = 0.01f)
        assertTrue(active.hasTransform)
    }

    @Test
    fun `video photo and studio modes share hardware session group to avoid rebind stalls`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val controller = CameraXController(context)
        assertEquals("STANDARD", controller.hardwareSessionGroup(CameraCaptureMode.VIDEO))
        assertEquals("STANDARD", controller.hardwareSessionGroup(CameraCaptureMode.PHOTO))
        assertEquals("STANDARD", controller.hardwareSessionGroup(CameraCaptureMode.PORTRAIT))
        assertEquals("SLOW_MO", controller.hardwareSessionGroup(CameraCaptureMode.SLOW_MO))
        assertEquals("ACTION", controller.hardwareSessionGroup(CameraCaptureMode.ACTION))
        controller.shutdown()
    }

    @Test
    fun `3d lighting cube rotates smoothly by 90 degrees per studio mode step`() {
        val yaw0 = StudioCube3dMath.computeYawDegrees(0f)
        val yawHalf = StudioCube3dMath.computeYawDegrees(0.5f)
        val yaw1 = StudioCube3dMath.computeYawDegrees(1f)
        assertEquals(45f, yaw0, 0.01f)
        assertEquals(90f, yawHalf, 0.01f)
        assertEquals(135f, yaw1, 0.01f)

        val v0 = StudioCube3dMath.rotatePoint(StudioCube3dMath.CUBE_VERTICES[0], yaw0, StudioCube3dMath.BASE_PITCH_DEG)
        val vHalf = StudioCube3dMath.rotatePoint(StudioCube3dMath.CUBE_VERTICES[0], yawHalf, StudioCube3dMath.BASE_PITCH_DEG)
        assertNotEquals(v0.x, vHalf.x, 0.05f)
    }

    @Test
    fun `studio dial displays 3d cube preview yellow mode badge and expandable depth tick ruler`() {
        var selected = StudioPortraitMode.STUDIO_LIGHT
        var blur = 0.55f

        composeRule.setContent {
            KimoTheme {
                CameraStudioDialSelector(
                    selectedMode = selected,
                    blurIntensity = blur,
                    hapticsEnabled = false,
                    onSelectMode = { selected = it },
                    onChangeBlur = { blur = it }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("camera_studio_active_badge").assertIsDisplayed()
        composeRule.onNodeWithText("STUDIO LIGHT").assertIsDisplayed()
        composeRule.onNodeWithTag("camera_studio_cube_preview").assertIsDisplayed()
        composeRule.onNodeWithTag("camera_studio_dial").assertIsDisplayed()

        // Tapping f/stop pill reveals precision tick-mark depth ruler
        composeRule.onNodeWithTag("camera_studio_blur_toggle").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("camera_studio_depth_ruler").assertIsDisplayed()

        // Tapping neighboring Contour Light orb switches mode cleanly
        composeRule.onNodeWithTag("camera_studio_mode_contour_light").performClick()
        composeRule.waitForIdle()
        assertEquals(StudioPortraitMode.CONTOUR_LIGHT, selected)
    }

    @Test
    fun `dynamic timeline ruler matches short clips under 6s with no 10s floor`() {
        val shortClip = com.kimo.features.studio.computeDynamicTimelineRulerSpec(
            totalDurationUs = 4_200_000L,
            timelineZoom = 1f
        )
        assertEquals(4.2f, shortClip.contentDurationSec, 0.01f)
        assertEquals(4.2f, shortClip.canvasDurationSec, 0.01f)
        assertEquals(5, shortClip.rulerEndSec)
        assertEquals(1, shortClip.majorStepSec)
        assertTrue(shortClip.showHalfSecondTicks)

        val tinyClip = com.kimo.features.studio.computeDynamicTimelineRulerSpec(
            totalDurationUs = 2_600_000L,
            timelineZoom = 1f
        )
        assertEquals(2.6f, tinyClip.canvasDurationSec, 0.01f)
        assertEquals(3, tinyClip.rulerEndSec)
        assertTrue("Short clip ruler must never be padded to 10s", tinyClip.rulerEndSec < 6)

        val emptyProject = com.kimo.features.studio.computeDynamicTimelineRulerSpec(
            totalDurationUs = 0L,
            timelineZoom = 1f
        )
        assertEquals(3, emptyProject.rulerEndSec)
    }

    @Test
    fun `canvas timeline split handle collapses to hidden below 14 percent and caps at 70 percent`() {
        assertEquals(0f, com.kimo.features.studio.snapTimelineHeightFraction(0.08f), 0.001f)
        assertEquals(0f, com.kimo.features.studio.snapTimelineHeightFraction(0.13f), 0.001f)
        assertEquals(0.18f, com.kimo.features.studio.snapTimelineHeightFraction(0.15f), 0.001f)
        assertEquals(0.52f, com.kimo.features.studio.snapTimelineHeightFraction(0.52f), 0.001f)
        assertEquals(0.70f, com.kimo.features.studio.snapTimelineHeightFraction(0.92f), 0.001f)
    }

    @Test
    fun `app-wide drawer height calculation allows smooth pull up capped strictly at 70 percent`() {
        val expanded = com.kimo.design.components.computeDrawerTargetHeightDp(
            windowHeightDp = 800f,
            currentHeightDp = 360f,
            dragDeltaDp = -400f
        )
        assertEquals(560f, expanded, 0.1f) // 70% of 800dp

        val shrunk = com.kimo.design.components.computeDrawerTargetHeightDp(
            windowHeightDp = 800f,
            currentHeightDp = 360f,
            dragDeltaDp = 300f
        )
        assertEquals(180f, shrunk, 0.1f)
    }

    @Test
    fun `pro filter snap carousel displays center reticle and switches selected filter on tap`() {
        var selectedId = "none"
        val items = listOf(
            ProFilterItem(id = "none", name = "Original", monogram = "OG", gradeSpec = ColorGradeSpec(enabled = false), tintColor = Color.DarkGray, isNone = true),
            ProFilterItem(id = "cin_teal", name = "Teal & Amber", monogram = "TA", gradeSpec = ColorGradeSpec(enabled = true), tintColor = Color.Cyan),
            ProFilterItem(id = "warm_golden", name = "Golden Hour", monogram = "GH", gradeSpec = ColorGradeSpec(enabled = true), tintColor = Color.Yellow)
        )
        composeRule.setContent {
            KimoTheme {
                KimoProFilterStrip(
                    items = items,
                    selectedId = selectedId,
                    liveBitmapProvider = { null },
                    onSelect = { selectedId = it.id },
                    onToggleFavorite = {},
                    testTagPrefix = "test_filter"
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("test_filter_strip").assertIsDisplayed()
        composeRule.onNodeWithTag("test_filter_cin_teal").performClick()
        composeRule.waitForIdle()
        assertEquals("cin_teal", selectedId)
    }

    @Test
    fun `live gl processor updates volatile style uniforms and handles headless bitmap render cleanly`() {
        val processor = CameraLiveGlSurfaceProcessor()
        processor.updateStyleUniforms(tone = -0.45f, color = 0.62f, skinProtection = 0.80f)
        processor.updateHardwarePortraitFace(
            hasFace = true,
            centerX = 0.5f,
            centerY = 0.42f,
            radiusX = 0.16f,
            radiusY = 0.22f
        )
        processor.updateFocusPoint(0.48f, 0.52f)
        processor.updateColorMatrixUniforms(ColorGradeSpec(enabled = true, saturation = 0.25f))
        processor.setCustomCubeLut(null)
        val bmp = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
        val result = processor.renderBitmapWithCurrentLook(source = bmp, maxEdge = 2048)
        if (result != null) {
            assertEquals(16, result.width)
            assertEquals(16, result.height)
            result.recycle()
        }
        bmp.recycle()
        processor.release()
    }

    @Test
    fun `stage light and stage mono support pure black and pure white subject cutout backdrops`() {
        val blackStage = LiveCameraRenderParams.fromCameraState(
            activeGrade = null,
            activeFilter = CameraFilterCatalog.NONE,
            filterIntensity = 1f,
            retouch = RetouchConfig(),
            activeEffect = CameraEffectSpec(),
            captureMode = CameraCaptureMode.PORTRAIT,
            studioPortraitMode = StudioPortraitMode.STAGE_LIGHT,
            studioBlurIntensity = 0.6f,
            studioStageWhiteBackdrop = false,
            greenScreen = GreenScreenConfig(enabled = false),
            useNeuralPersonCutout = false
        )
        assertTrue(blackStage.studioStageBlack)
        assertFalse(blackStage.studioStageWhite)
        assertTrue(blackStage.needsSubjectMatte)

        val whiteStage = LiveCameraRenderParams.fromCameraState(
            activeGrade = null,
            activeFilter = CameraFilterCatalog.NONE,
            filterIntensity = 1f,
            retouch = RetouchConfig(),
            activeEffect = CameraEffectSpec(),
            captureMode = CameraCaptureMode.PORTRAIT,
            studioPortraitMode = StudioPortraitMode.STAGE_MONO,
            studioBlurIntensity = 0.6f,
            studioStageWhiteBackdrop = true,
            greenScreen = GreenScreenConfig(enabled = false),
            useNeuralPersonCutout = false
        )
        assertFalse(whiteStage.studioStageBlack)
        assertTrue(whiteStage.studioStageWhite)
        assertTrue(whiteStage.needsSubjectMatte)

        var useWhite = false
        composeRule.setContent {
            KimoTheme {
                CameraStudioDialSelector(
                    selectedMode = StudioPortraitMode.STAGE_LIGHT,
                    blurIntensity = 0.6f,
                    stageWhiteBackdrop = useWhite,
                    hapticsEnabled = false,
                    onSelectMode = {},
                    onChangeBlur = {},
                    onSelectStageWhiteBackdrop = { useWhite = it }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("camera_studio_stage_backdrop_toggle").assertIsDisplayed()
        composeRule.onNodeWithTag("camera_studio_stage_white").performClick()
        composeRule.waitForIdle()
        assertTrue(useWhite)
    }

    @Test
    fun `iphone filter hud renders integrated style controls with zero short category chips`() {
        var dismissed = false
        var resetCalled = false
        val preset = CameraFilterCatalog.presets.first { it.id != CameraFilterCatalog.NONE.id }

        composeRule.setContent {
            KimoTheme {
                val dragState = rememberIphoneFilterLiveDragState(
                    style = PhotographicStylePadConfig(tone = -0.58f, color = 0.90f),
                    filterIntensity = 1.0f
                )
                Column {
                    IphoneStyleTelemetryHeader(
                        dragState = dragState,
                        activePreset = preset
                    )
                    IphoneFilterViewfinderIndicator(
                        presets = CameraFilterCatalog.presets,
                        activePresetId = preset.id,
                        hapticsEnabled = false,
                        onSelectPreset = {}
                    )
                    IphoneFilterBottomDock(
                        dragState = dragState,
                        activePreset = preset,
                        sensorUiRotationDeg = 90f,
                        hapticsEnabled = false,
                        onLiveDragStyle = { _, _, _ -> },
                        onCommitStyle = { _, _, _ -> },
                        onLiveDragPalette = {},
                        onCommitPalette = {},
                        onReset = { resetCalled = true },
                        onDismiss = { dismissed = true }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("iphone_filter_telemetry_pill").assertIsDisplayed()
        composeRule.onNodeWithTag("iphone_filter_category_pill").assertIsDisplayed()
        composeRule.onNodeWithTag("iphone_filter_preset_pill").assertIsDisplayed()
        composeRule.onNodeWithTag("iphone_filter_dots").assertIsDisplayed()
        composeRule.onNodeWithTag("iphone_filter_bottom_dock").assertIsDisplayed()
        composeRule.onNodeWithTag("camera_style_pad_surface").assertIsDisplayed()
        composeRule.onNodeWithTag("camera_filter_palette_slider").assertIsDisplayed()
        composeRule.onNodeWithTag("camera_filter_cat_all").assertDoesNotExist()

        composeRule.onNodeWithTag("camera_filter_reset").performClick()
        composeRule.onNodeWithTag("camera_filter_dismiss").performClick()
        composeRule.waitForIdle()
        assertTrue(resetCalled)
        assertTrue(dismissed)
    }

    @Test
    fun `camera tools option window rotates only inner options cleanly in landscape`() {
        var closed = false
        composeRule.setContent {
            KimoTheme {
                CameraToolsOptionWindow(
                    visible = true,
                    captureMode = CameraCaptureMode.PORTRAIT,
                    flashMode = CameraFlashMode.OFF,
                    quality = CameraQualityConfig(),
                    timerMode = TimerCountdownMode.OFF,
                    supportedResolutions = listOf(CameraResolution.FHD_1080P),
                    supportedFps = listOf(30),
                    supportsHdr = true,
                    hapticsEnabled = false,
                    sensorUiRotationDeg = 90f,
                    onCycleFlash = {},
                    onToggleHorizontalLock = {},
                    onCycleTimer = {},
                    onCycleResolution = {},
                    onCycleFps = {},
                    onToggleGrid = {},
                    onToggleLevel = {},
                    onToggleHdr = {},
                    onToggleAudio = {},
                    onOpenFullSettings = {},
                    onDismiss = { closed = true }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("camera_mode_hold_options").assertIsDisplayed()
        composeRule.onNodeWithTag("camera_tools_opt_level").assertIsDisplayed()
        composeRule.onNodeWithTag("camera_tools_close_button").performClick()
        composeRule.waitForIdle()
        assertTrue(closed)
    }

    @Test
    fun `camera level sync works across portrait landscape and upside-down cardinal angles`() {
        val cardinals = listOf(0f, 90f, -90f, 180f)
        for (cardinal in cardinals) {
            val alignedDelta = abs(HorizonRollTrack.shortestAngleDeltaDegrees(cardinal, cardinal + 0.8f))
            assertTrue("Expected level within 1.5° at cardinal $cardinal", alignedDelta <= 1.5f)

            val tiltedDelta = abs(HorizonRollTrack.shortestAngleDeltaDegrees(cardinal, cardinal + 7.5f))
            assertTrue("Expected off-level at cardinal $cardinal", tiltedDelta > 1.5f)
        }

        val fastShutter = HardwareDslrTelemetry(iso = 200, exposureTimeNs = 8_000_000L, physicalAperture = 1.8f, afLocked = true, faceCount = 1)
        assertTrue(fastShutter.hasLiveReadings)
        assertEquals("1/125s", fastShutter.formattedShutterSpeed())

        val slowShutter = HardwareDslrTelemetry(iso = 100, exposureTimeNs = 600_000_000L)
        assertEquals("0.6s", slowShutter.formattedShutterSpeed())
    }
}

