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
import android.util.Range
import androidx.camera.core.CameraEffect
import androidx.camera.core.ExperimentalZeroShutterLag
import androidx.camera.core.ImageCapture
import androidx.camera.extensions.ExtensionMode
import androidx.compose.ui.graphics.Color
import com.kimo.core.model.ColorGradeSpec
import com.kimo.design.components.KimoProFilterStrip
import com.kimo.design.components.ProFilterItem
import com.kimo.design.tokens.KimoTheme
import com.kimo.feature.camera.data.camera.CameraXController
import com.kimo.feature.camera.data.camera.DevicePerformanceTierResolver
import com.kimo.feature.camera.data.camera.HardwareDslrTelemetry
import com.kimo.feature.camera.data.camera.PerformanceTier
import com.kimo.feature.camera.domain.model.CameraCapabilities
import com.kimo.feature.camera.domain.model.CameraCaptureMode
import com.kimo.feature.camera.domain.model.CameraColorMode
import com.kimo.feature.camera.domain.model.CameraEffectKind
import com.kimo.feature.camera.domain.model.CameraEffectSpec
import com.kimo.feature.camera.domain.model.CameraFilterCatalog
import com.kimo.feature.camera.domain.model.CameraFlashMode
import com.kimo.feature.camera.domain.model.CameraLensFacing
import com.kimo.feature.camera.domain.model.CameraLookRecipe
import com.kimo.feature.camera.domain.model.CameraQualityConfig
import com.kimo.feature.camera.domain.model.CameraResolution
import com.kimo.feature.camera.domain.model.CameraTool
import com.kimo.feature.camera.domain.model.CameraUiState
import com.kimo.feature.camera.domain.model.GreenScreenConfig
import com.kimo.feature.camera.domain.model.PhotographicStylePadConfig
import com.kimo.feature.camera.domain.model.RecordingPhase
import com.kimo.feature.camera.domain.model.RetouchConfig
import com.kimo.feature.camera.domain.model.StudioPortraitMode
import com.kimo.feature.camera.domain.model.TimerCountdownMode
import androidx.compose.runtime.mutableFloatStateOf
import com.kimo.feature.camera.effects.CameraLiveGlSurfaceProcessor
import com.kimo.feature.camera.effects.CubeLutAtlas
import com.kimo.feature.camera.effects.DoubleBufferedMaskStore
import com.kimo.feature.camera.effects.GreenScreenTransformState
import com.kimo.feature.camera.effects.LiveCameraMotionTransform
import com.kimo.feature.camera.effects.LiveCameraRenderParams
import com.kimo.feature.camera.effects.StageLightMaskAnalyzer
import com.kimo.feature.camera.presentation.components.ArtificialHorizonHud
import com.kimo.feature.camera.presentation.components.CameraEffectsBottomDock
import com.kimo.feature.camera.presentation.components.CameraEffectsSwipeCarousel
import com.kimo.feature.camera.presentation.components.CameraRetouchBottomDock
import com.kimo.feature.camera.presentation.components.CameraRetouchParam
import com.kimo.feature.camera.presentation.components.CameraRetouchParamSelector
import com.kimo.feature.camera.presentation.components.CameraRetouchTelemetryHeader
import com.kimo.feature.camera.presentation.components.CameraStudioDialSelector
import com.kimo.feature.camera.presentation.components.CameraToolsOptionWindow
import com.kimo.feature.camera.presentation.components.CameraTopBar
import com.kimo.feature.camera.presentation.components.IphoneFilterBottomDock
import com.kimo.feature.camera.presentation.components.IphoneFilterViewfinderIndicator
import com.kimo.feature.camera.presentation.components.IphoneStyleTelemetryHeader
import com.kimo.feature.camera.presentation.components.NothingLiveFilterStrip
import com.kimo.feature.camera.presentation.components.NothingLutBottomDock
import com.kimo.feature.camera.presentation.components.StudioCube3dMath
import com.kimo.feature.camera.presentation.components.rememberIphoneFilterLiveDragState
import com.kimo.feature.camera.presentation.controller.CameraCaptureSettingsController
import com.kimo.feature.camera.presentation.controller.CameraLookController
import com.kimo.feature.camera.presentation.state.CameraHudMode
import com.kimo.feature.camera.sensors.HorizonGyroBuffer
import com.kimo.feature.camera.sensors.HorizonRollTrack
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.math.PI
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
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
        composeRule.onNodeWithTag("iphone_filter_card_carousel").assertIsDisplayed()
        composeRule.onNodeWithTag("iphone_filter_center_reticle").assertIsDisplayed()
        composeRule.onNodeWithTag("iphone_filter_card_${preset.id}").assertIsDisplayed()
        composeRule.onNodeWithTag("iphone_filter_dots").assertDoesNotExist()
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
    fun `background blur effect runs natively on GPU without model download and swipe carousel has no sort tabs`() {
        assertFalse("BG_BLUR runs natively on GPU and must never require a model download", CameraEffectKind.BG_BLUR.requiresOptionalModel)

        val bgBlurParams = LiveCameraRenderParams.fromCameraState(
            activeGrade = null,
            activeFilter = CameraFilterCatalog.NONE,
            filterIntensity = 1f,
            retouch = RetouchConfig(),
            activeEffect = CameraEffectSpec(enabled = true, kind = CameraEffectKind.BG_BLUR, intensity = 0.7f),
            captureMode = CameraCaptureMode.VIDEO,
            studioPortraitMode = StudioPortraitMode.NATURAL,
            studioBlurIntensity = 0f,
            greenScreen = GreenScreenConfig(enabled = false),
            useNeuralPersonCutout = false
        )
        assertFalse(bgBlurParams.isIdentity)
        assertTrue(bgBlurParams.radialDepthBlur)
        assertTrue(bgBlurParams.needsSubjectMatte)
        assertTrue(bgBlurParams.blurRadius >= 0.65f)

        var selectedKind = CameraEffectKind.NONE
        var dismissed = false
        var resetCalled = false

        composeRule.setContent {
            KimoTheme {
                Column {
                    CameraEffectsSwipeCarousel(
                        activeEffect = CameraEffectSpec(enabled = selectedKind != CameraEffectKind.NONE, kind = selectedKind, intensity = 0.6f),
                        hapticsEnabled = false,
                        liveTileBitmapProvider = { null },
                        onSelectEffect = { selectedKind = it }
                    )
                    CameraEffectsBottomDock(
                        activeEffect = CameraEffectSpec(enabled = true, kind = CameraEffectKind.BG_BLUR, intensity = 0.6f),
                        sensorUiRotationDeg = 0f,
                        hapticsEnabled = false,
                        onChangeIntensity = {},
                        onReset = { resetCalled = true },
                        onDismiss = { dismissed = true }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("camera_effects_swipe_carousel").assertIsDisplayed()
        composeRule.onNodeWithTag("camera_effects_center_reticle").assertIsDisplayed()
        composeRule.onNodeWithTag("camera_effects_active_pill").assertIsDisplayed()
        composeRule.onNodeWithTag("camera_effects_tab_effects").assertDoesNotExist()
        composeRule.onNodeWithTag("camera_effect_card_bg_blur").performClick()
        composeRule.waitForIdle()
        assertEquals(CameraEffectKind.BG_BLUR, selectedKind)

        composeRule.onNodeWithTag("camera_effect_intensity_slider").assertIsDisplayed()
        composeRule.onNodeWithTag("camera_effects_reset").performClick()
        composeRule.onNodeWithTag("camera_effects_dismiss").performClick()
        composeRule.waitForIdle()
        assertTrue(resetCalled)
        assertTrue(dismissed)
    }

    @Test
    fun `camera tools option window rotates inner options in landscape and toggles night boost`() {
        var closed = false
        var nightToggled = false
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
                    nightBoostEnabled = false,
                    onToggleNightBoost = { nightToggled = true },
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
        composeRule.onNodeWithTag("camera_night_boost_button").performClick()
        composeRule.onNodeWithTag("camera_tools_close_button").performClick()
        composeRule.waitForIdle()
        assertTrue(nightToggled)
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

    @Test
    fun `horizon gyro buffer interpolates wraparound rolls freezes near zenith aligns clocks and computes crop scales`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val buffer = HorizonGyroBuffer(
            context = context,
            elapsedRealtimeNanosProvider = { 10_000_000_000L },
            monotonicNanosProvider = { 4_000_000_000L }
        )
        buffer.exposureLatencyOffsetNs = 0L

        // Standard linear interpolation between timestamps
        buffer.recordSample(1_000_000_000L, 0.20f)
        buffer.recordSample(1_020_000_000L, 0.60f)
        assertTrue(buffer.hasSamples())
        assertEquals(0.40f, buffer.sampleRollAt(1_010_000_000L), 0.01f)

        // Shortest-arc ±PI wraparound interpolation (175° -> -175° passes through 180°, never 0°)
        buffer.clear()
        val deg175 = Math.toRadians(175.0).toFloat()
        val degNeg175 = Math.toRadians(-175.0).toFloat()
        buffer.recordSample(2_000_000_000L, deg175)
        buffer.recordSample(2_020_000_000L, degNeg175)
        val midWrap = buffer.sampleRollAt(2_010_000_000L)
        assertTrue("Expected wraparound midpoint near ±PI, got $midWrap", abs(abs(midWrap) - PI.toFloat()) < 0.05f)

        // Monotonic->realtime clock offset translation (realtime - monotonic = +6s)
        buffer.clear()
        buffer.setCameraUsesRealtimeClock(false)
        buffer.recordSample(10_000_000_000L, 0.25f)
        buffer.recordSample(10_040_000_000L, 0.65f)
        assertEquals(0.45f, buffer.sampleRollAt(4_020_000_000L), 0.02f)

        // Zenith/nadir freeze when horizontal gravity projection hypot <= 0.15
        val frozen = HorizonGyroBuffer.extractRollFromWorldUp(upX = 0.05f, upY = 0.05f, previousRollRad = 0.77f)
        assertEquals(0.77f, frozen, 0.0001f)

        // Inscribed crop scale at 0° == 1.0, at 45° > 1.0, and constant 360° scale >= 45° scale
        val aspect = 9f / 16f
        assertEquals(1.0f, HorizonGyroBuffer.computeInscribedCropScale(0f, aspect), 0.001f)
        val scale45 = HorizonGyroBuffer.computeInscribedCropScale((PI / 4.0).toFloat(), aspect)
        val scale360 = HorizonGyroBuffer.computeConstant360CropScale(aspect)
        assertTrue("45° inscribed scale must zoom past 1.0", scale45 > 1.3f)
        assertTrue("Constant 360° scale must cover worst-case angle", scale360 >= scale45)
    }

    @Test
    fun `double buffered mask store swaps buffers tracks needsRealloc and smooths spotlight centroid`() {
        val store = DoubleBufferedMaskStore()
        val buf1 = store.obtainWriteBuffer(16, 16)
        buf1.put(0, 220.toByte())
        store.commitWrite(width = 16, height = 16, rawSpotX = 0.70f, rawSpotY = 0.35f)

        var firstRealloc = false
        var firstWidth = 0
        val consumed1 = store.tryConsumeForGl { _, w, _, needsRealloc ->
            firstRealloc = needsRealloc
            firstWidth = w
        }
        assertTrue(consumed1)
        assertTrue("Initial allocation must signal needsRealloc=true", firstRealloc)
        assertEquals(16, firstWidth)
        assertTrue(store.spotCenterX > 0.5f)
        assertTrue(store.spotCenterY < 0.55f)

        // Second commit with same dimensions uses fast glTexSubImage2D (needsRealloc=false)
        val buf2 = store.obtainWriteBuffer(16, 16)
        buf2.put(0, 240.toByte())
        store.commitWrite(width = 16, height = 16, rawSpotX = 0.72f, rawSpotY = 0.34f)
        var secondRealloc = true
        val consumed2 = store.tryConsumeForGl { _, _, _, needsRealloc ->
            secondRealloc = needsRealloc
        }
        assertTrue(consumed2)
        assertFalse("Same-dimension upload must signal needsRealloc=false", secondRealloc)

        // No new commit -> tryConsumeForGl returns false
        assertFalse(store.tryConsumeForGl { _, _, _, _ -> })
        store.reset()
        assertFalse(store.hasValidMask)
    }

    @Test
    fun `cube lut atlas parses valid 2x2x2 cube resamples to 33 cubed and rejects malformed cube text`() {
        val atlas = CubeLutAtlas()
        val invertedCube = """
            # Test inverted 2x2x2 LUT
            TITLE "Invert Mono"
            LUT_3D_SIZE 2
            1.0 1.0 1.0
            0.0 1.0 1.0
            1.0 0.0 1.0
            0.0 0.0 1.0
            1.0 1.0 0.0
            0.0 1.0 0.0
            1.0 0.0 0.0
            0.0 0.0 0.0
        """.trimIndent()

        val parsed = atlas.parseCubeText(invertedCube)
        assertEquals("Invert Mono", parsed.title)
        assertEquals(2, parsed.sourceSize)
        assertEquals(atlas.lutSize * atlas.lutSize * atlas.lutSize * 4, parsed.rgbaSlice.capacity())

        // Corner (r=0, g=0, b=0) -> inverted white (255,255,255,255)
        assertEquals(255, parsed.rgbaSlice.get(0).toInt() and 0xFF)
        assertEquals(255, parsed.rgbaSlice.get(1).toInt() and 0xFF)
        assertEquals(255, parsed.rgbaSlice.get(2).toInt() and 0xFF)
        assertEquals(255, parsed.rgbaSlice.get(3).toInt() and 0xFF)

        // Last texel (r=32, g=32, b=32) -> inverted black (0,0,0,255)
        val lastIdx = (atlas.lutSize * atlas.lutSize * atlas.lutSize - 1) * 4
        assertEquals(0, parsed.rgbaSlice.get(lastIdx).toInt() and 0xFF)
        assertEquals(0, parsed.rgbaSlice.get(lastIdx + 1).toInt() and 0xFF)
        assertEquals(0, parsed.rgbaSlice.get(lastIdx + 2).toInt() and 0xFF)
        assertEquals(255, parsed.rgbaSlice.get(lastIdx + 3).toInt() and 0xFF)

        val badResult = runCatching { atlas.parseCubeText("TITLE \"Broken\"\nLUT_3D_SIZE 17\n0.1 0.2 0.3\n") }
        assertTrue("Malformed .cube with missing triplets must throw", badResult.isFailure)
    }

    @Test
    fun `green screen transform state clamps pinch drag bounds resets cleanly and computes aspect fill uv`() {
        val state = GreenScreenTransformState()
        state.applyGestureDelta(panXNorm = 2.0f, panYNorm = -2.0f, zoomFactor = 5.0f)
        assertEquals(GreenScreenTransformState.MAX_SCALE, state.fgScale, 0.001f)
        assertEquals(GreenScreenTransformState.MAX_OFFSET, state.fgOffsetX, 0.001f)
        assertEquals(-GreenScreenTransformState.MAX_OFFSET, state.fgOffsetY, 0.001f)

        state.applyGestureDelta(panXNorm = 0f, panYNorm = 0f, zoomFactor = 0.01f)
        assertEquals(GreenScreenTransformState.MIN_SCALE, state.fgScale, 0.001f)

        state.resetTransform()
        assertEquals(1.0f, state.fgScale, 0.001f)
        assertEquals(0.0f, state.fgOffsetX, 0.001f)
        assertEquals(0.0f, state.fgOffsetY, 0.001f)

        // 16:9 landscape media on 9:16 portrait viewport keeps center at (0.5, 0.5) and crops X symmetrically
        val (centerU, centerV) = GreenScreenTransformState.computeAspectFillUv(0.5f, 0.5f, 9f / 16f, 16f / 9f)
        assertEquals(0.5f, centerU, 0.001f)
        assertEquals(0.5f, centerV, 0.001f)
        val (edgeU, edgeV) = GreenScreenTransformState.computeAspectFillUv(1.0f, 1.0f, 9f / 16f, 16f / 9f)
        assertTrue("Landscape photo on portrait viewport must crop horizontal U inside [0.5, 1.0)", edgeU in 0.6f..0.7f)
        assertEquals(1.0f, edgeV, 0.001f)
    }

    @Test
    fun `horizon lock blend helper converges smoothly to 1 and 0 and gl processor updates focus and lut uniforms`() {
        var blend = 0f
        repeat(35) {
            blend = CameraLiveGlSurfaceProcessor.stepHorizonLockBlend(blend, enabled = true)
        }
        assertEquals(1f, blend, 0.01f)

        repeat(35) {
            blend = CameraLiveGlSurfaceProcessor.stepHorizonLockBlend(blend, enabled = false)
        }
        assertEquals(0f, blend, 0.01f)

        val processor = CameraLiveGlSurfaceProcessor()
        processor.updateFocusPoint(0.32f, 0.64f)
        processor.clearUserFocusOverride()
        processor.updateStylePalette(0.75f)
        processor.updateGreenScreenSubjectTransform(0.65f, 0.22f, -0.18f)
        processor.setActiveLutAtlasSlot(3, 0.85f)
        processor.release()
    }

    @Test
    fun `artificial horizon hud renders degree badge and lock status across tilt angles`() {
        val rollState = mutableFloatStateOf(0f)
        composeRule.setContent {
            KimoTheme {
                ArtificialHorizonHud(
                    rollDegreesState = rollState,
                    isHorizonLocked = true,
                    hapticsEnabled = false
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("artificial_horizon_hud").assertIsDisplayed()
        composeRule.onNodeWithTag("artificial_horizon_angle_badge").assertIsDisplayed()
        composeRule.onNodeWithText("0°").assertIsDisplayed()
        composeRule.onNodeWithText("LOCK").assertIsDisplayed()

        rollState.floatValue = 12.2f
        composeRule.waitForIdle()
        composeRule.onNodeWithText("+12°").assertIsDisplayed()

        rollState.floatValue = -8.1f
        composeRule.waitForIdle()
        composeRule.onNodeWithText("-8°").assertIsDisplayed()
    }

    @Test
    fun `nothing live filter strip displays built-in presets import cube button and selects slot on tap`() {
        var selectedSlot = 0
        var resetCalled = false
        var dismissed = false
        // Verify custom .cube LUT preview bitmap grading works accurately (black -> inverted white)
        val atlas = CubeLutAtlas()
        val invertCube = """
            TITLE "Invert"
            LUT_3D_SIZE 2
            1.0 1.0 1.0
            0.0 1.0 1.0
            1.0 0.0 1.0
            0.0 0.0 1.0
            1.0 1.0 0.0
            0.0 1.0 0.0
            1.0 0.0 0.0
            0.0 0.0 0.0
        """.trimIndent()
        val parsed = atlas.parseCubeText(invertCube)
        atlas.cacheCustomSliceForPreview(8, parsed.rgbaSlice)
        val srcBmp = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.BLACK) }
        val gradedBmp = atlas.applyCustomSlotToBitmap(8, srcBmp)
        assertNotNull(gradedBmp)
        assertEquals(android.graphics.Color.WHITE, gradedBmp!!.getPixel(0, 0))
        gradedBmp.recycle()
        srcBmp.recycle()

        val shortList = CubeLutAtlas.BUILT_IN_PRESETS.take(2)
        composeRule.setContent {
            KimoTheme {
                Column {
                    NothingLiveFilterStrip(
                        presets = shortList,
                        activeSlot = selectedSlot,
                        lutIntensity = 1f,
                        glProcessor = null,
                        hapticsEnabled = false,
                        onSelectSlot = { selectedSlot = it },
                        onChangeIntensity = {},
                        onImportCubeUri = {}
                    )
                    NothingLutBottomDock(
                        activeSlot = 1,
                        lutIntensity = 0.8f,
                        sensorUiRotationDeg = 0f,
                        hapticsEnabled = false,
                        onChangeIntensity = {},
                        onReset = { resetCalled = true },
                        onDismiss = { dismissed = true }
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nothing_lut_strip").assertIsDisplayed()
        composeRule.onNodeWithTag("nothing_lut_tile_lut_bw_film").performClick()
        composeRule.waitForIdle()
        assertEquals(1, selectedSlot)
        composeRule.onNodeWithTag("nothing_lut_bottom_dock").assertIsDisplayed()
        composeRule.onNodeWithTag("camera_filter_reset").performClick()
        composeRule.onNodeWithTag("camera_filter_dismiss").performClick()
        composeRule.waitForIdle()
        assertTrue(resetCalled)
        assertTrue(dismissed)
    }

    @Test
    fun `integrated pill-free camera top bar displays import storyboard flash and hdr cleanly`() {
        var importClicked = false
        var storyboardClicked = false
        composeRule.setContent {
            KimoTheme {
                CameraTopBar(
                    state = CameraUiState(
                        flashMode = CameraFlashMode.ON,
                        quality = CameraQualityConfig(colorMode = com.kimo.feature.camera.domain.model.CameraColorMode.HDR)
                    ),
                    sensorUiRotationDeg = 0f,
                    onOpenToolsWindow = {},
                    onOpenStoryboard = { storyboardClicked = true },
                    onImportToEditor = { importClicked = true },
                    onOpenClipReview = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("camera_top_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("camera_header_flash_status").assertIsDisplayed()
        composeRule.onNodeWithTag("camera_header_hdr_status").assertIsDisplayed()
        composeRule.onNodeWithTag("camera_import_media_button").performClick()
        composeRule.onNodeWithTag("camera_storyboard_button").performClick()
        composeRule.waitForIdle()
        assertTrue(importClicked)
        assertTrue(storyboardClicked)
    }

    @Test
    fun `minimal containerless retouch hud switches parameters resets and dismisses cleanly`() {
        var activeParam = CameraRetouchParam.GLOW
        var resetCalled = false
        var dismissed = false
        val retouch = RetouchConfig(enabled = true, skinSmoothing = 0.40f, exposure = 0.14f)

        composeRule.setContent {
            KimoTheme {
                Column {
                    CameraRetouchTelemetryHeader(
                        retouch = retouch,
                        activeParam = activeParam,
                        hapticsEnabled = false,
                        onReset = { resetCalled = true }
                    )
                    CameraRetouchParamSelector(
                        retouch = retouch,
                        activeParam = activeParam,
                        sensorUiRotationDeg = 0f,
                        hapticsEnabled = false,
                        onSelectParam = { activeParam = it }
                    )
                    CameraRetouchBottomDock(
                        retouch = retouch,
                        activeParam = activeParam,
                        sensorUiRotationDeg = 0f,
                        hapticsEnabled = false,
                        onUpdateValue = { _, _ -> },
                        onReset = { resetCalled = true },
                        onDismiss = { dismissed = true }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("camera_retouch_telemetry_pill").assertIsDisplayed()
        composeRule.onNodeWithTag("camera_retouch_param_carousel").assertIsDisplayed()
        composeRule.onNodeWithTag("camera_retouch_bottom_dock").assertIsDisplayed()
        composeRule.onNodeWithTag("camera_retouch_pill_slider").assertIsDisplayed()

        composeRule.onNodeWithTag("camera_retouch_param_warmth").performClick()
        composeRule.waitForIdle()
        assertEquals(CameraRetouchParam.WARMTH, activeParam)

        composeRule.onNodeWithTag("camera_retouch_reset").performClick()
        composeRule.onNodeWithTag("camera_retouch_dismiss").performClick()
        composeRule.waitForIdle()
        assertTrue(resetCalled)
        assertTrue(dismissed)
    }

    @Test
    fun `slow mo fps options always expose at least two choices and switch without getting clobbered on capability refresh`() {
        val controller = CameraCaptureSettingsController()

        // 240 FPS flagship device
        val caps240 = CameraCapabilities(
            supportedFps = listOf(30, 60),
            highSpeedFpsOptions = listOf(120, 240)
        )
        assertEquals(listOf(60, 120, 240), caps240.slowMoFpsOptions)

        // 60 FPS mid-range device still offers 2 selectable options (30 & 60)
        val caps60 = CameraCapabilities(
            supportedFps = listOf(30, 60),
            highSpeedFpsOptions = emptyList()
        )
        assertEquals(listOf(30, 60), caps60.slowMoFpsOptions)

        // 30 FPS-only device still offers 30 & 60 instead of silently snapping back to 30
        val caps30Only = CameraCapabilities(
            supportedFps = listOf(30),
            highSpeedFpsOptions = emptyList()
        )
        assertEquals(listOf(30, 60), caps30Only.slowMoFpsOptions)

        // Enter SLOW_MO on 240 FPS device (default slowMoTargetFps is 60, which is supported)
        val initial = CameraUiState(capabilities = caps240)
        val inSlowMo = controller.transitionCaptureMode(initial, CameraCaptureMode.SLOW_MO).nextState
        assertEquals(60, inSlowMo.slowMoTargetFps)
        assertEquals(60, inSlowMo.quality.fps)

        // Switch 60 -> 120 -> 240 FPS
        val switchedTo120 = controller.selectSlowMoFps(inSlowMo, 120)
        assertEquals(120, switchedTo120.slowMoTargetFps)
        assertEquals(120, switchedTo120.quality.fps)

        val switchedTo240 = controller.selectSlowMoFps(switchedTo120, 240)
        assertEquals(240, switchedTo240.slowMoTargetFps)
        assertEquals(240, switchedTo240.quality.fps)

        // Rebinding CameraX triggers onCapabilitiesReady — MUST NOT clobber 240 FPS back to 30 FPS!
        val afterRebind = controller.applyCapabilities(switchedTo240, caps240)
        assertEquals(240, afterRebind.slowMoTargetFps)
        assertEquals(240, afterRebind.quality.fps)

        // Cycling FPS in Slow-Mo cycles through slowMoFpsOptions (240 -> 60)
        assertEquals(60, controller.nextCycledFps(afterRebind))

        // Leaving SLOW_MO back to VIDEO restores valid standard FPS (60 on caps240)
        val backToVideo = controller.transitionCaptureMode(afterRebind, CameraCaptureMode.VIDEO).nextState
        assertEquals(CameraCaptureMode.VIDEO, backToVideo.captureMode)
        assertEquals(60, backToVideo.quality.fps)
    }

    @Test
    fun `camera hud mode state machine resolves mutually exclusive overlays and flags`() {
        val idle = CameraHudMode.resolve(CameraUiState(), showNothingLutStrip = false)
        assertEquals(CameraHudMode.Idle, idle)
        assertFalse(idle.hidesLeftToolRail)
        assertTrue(idle.allowsGreenScreenGestures)

        val recording = CameraHudMode.resolve(
            CameraUiState(recordingPhase = RecordingPhase.RECORDING, activeTool = CameraTool.FILTERS),
            showNothingLutStrip = false
        )
        assertEquals(CameraHudMode.Recording, recording)
        assertTrue(recording.hidesLeftToolRail)
        assertFalse(recording.supportsBackDismiss)

        val styles = CameraHudMode.resolve(
            CameraUiState(activeTool = CameraTool.FILTERS),
            showNothingLutStrip = false
        )
        assertEquals(CameraHudMode.StylesFilter, styles)
        assertTrue(styles.isFullScreenLookHud)
        assertTrue(styles.usesCompactShutterOnly)
        assertTrue(styles.shouldSampleLiveTiles)
        assertFalse(styles.allowsGreenScreenGestures)

        val lutStrip = CameraHudMode.resolve(
            CameraUiState(activeTool = CameraTool.FILTERS),
            showNothingLutStrip = true
        )
        assertEquals(CameraHudMode.LutStrip, lutStrip)
        assertTrue(lutStrip.isFullScreenLookHud)
        assertTrue(lutStrip.shouldSampleLiveTiles)

        val retouch = CameraHudMode.resolve(
            CameraUiState(activeTool = CameraTool.RETOUCH),
            showNothingLutStrip = false
        )
        assertEquals(CameraHudMode.Retouch, retouch)
        assertTrue(retouch.isFullScreenLookHud)
        assertFalse(retouch.allowsGreenScreenGestures)

        val tools = CameraHudMode.resolve(
            CameraUiState(showSettingsSheet = true),
            showNothingLutStrip = false
        )
        assertEquals(CameraHudMode.ToolsWindow, tools)
        assertTrue(tools.supportsBackDismiss)

        val speedSheet = CameraHudMode.resolve(
            CameraUiState(activeTool = CameraTool.SPEED),
            showNothingLutStrip = false
        )
        assertEquals(CameraHudMode.ToolSheet(CameraTool.SPEED), speedSheet)
        assertEquals(CameraTool.SPEED, speedSheet.activeSheetToolOrNull)
    }

    @Test
    fun `camera look recipe and look controller keep shader parameters and transforms consistent`() {
        val glProcessor = CameraLiveGlSurfaceProcessor()
        try {
            val stateFlow = MutableStateFlow(
                CameraUiState(
                    captureMode = CameraCaptureMode.PORTRAIT,
                    studioPortraitMode = StudioPortraitMode.STAGE_MONO,
                    studioStageWhiteBackdrop = true
                )
            )
            val lookController = CameraLookController(
                uiState = stateFlow,
                glProcessorProvider = { glProcessor }
            )

            val filterId = CameraFilterCatalog.presets.first { it.id != CameraFilterCatalog.NONE.id }.id
            lookController.selectFilter(filterId)
            lookController.setFilterIntensity(0.75f)
            lookController.updatePhotographicStyle(tone = -0.35f, color = 0.45f, skinProtection = 0.85f)
            lookController.updateRetouch { it.copy(enabled = true, skinSmoothing = 0.5f, exposure = 0.15f) }
            lookController.selectEffect(CameraEffectKind.BG_BLUR)
            lookController.selectNothingLutSlot(2)
            lookController.updateGreenScreenSubjectTransform(scale = 9.0f, offsetX = 5.0f, offsetY = -5.0f)

            val current = stateFlow.value
            assertEquals(filterId, current.activeFilterId)
            assertEquals(2, lookController.activeNothingLutSlot.value)
            assertEquals(GreenScreenTransformState.MAX_SCALE, current.greenScreen.subjectScale, 0.001f)
            assertEquals(GreenScreenTransformState.MAX_OFFSET, current.greenScreen.subjectOffsetX, 0.001f)
            assertEquals(-GreenScreenTransformState.MAX_OFFSET, current.greenScreen.subjectOffsetY, 0.001f)

            val recipe = CameraLookRecipe.fromUiState(
                state = current,
                lutAtlasSlot = lookController.activeNothingLutSlot.value,
                lutAtlasIntensity = lookController.nothingLutIntensity.value
            )
            val grade = recipe.resolveEffectiveColorGradeSpec()
            assertNotNull(grade)
            assertEquals(-1f, grade!!.saturation, 0.001f) // STAGE_MONO forces monochrome saturation

            val params = recipe.toLiveRenderParams(useNeuralPersonCutout = false)
            assertTrue(params.studioStageWhite)
            assertTrue(params.needsSubjectMatte)
            assertEquals(-0.35f, params.styleTone, 0.001f)

            lookController.resetFilter()
            assertEquals(CameraFilterCatalog.NONE.id, stateFlow.value.activeFilterId)
            assertEquals(0, lookController.activeNothingLutSlot.value)
        } finally {
            glProcessor.release()
        }
    }

    @Test
    fun `portrait bokeh scales continuously across f-stop range and 2d style grid activates on natural filter`() {
        // Wide open f/1.4 (studioBlurIntensity = 1.0f) -> full optical bokeh & subject matte active
        val wideOpen = LiveCameraRenderParams.fromCameraState(
            activeGrade = null,
            activeFilter = CameraFilterCatalog.NONE,
            filterIntensity = 1f,
            retouch = RetouchConfig(),
            activeEffect = CameraEffectSpec(),
            captureMode = CameraCaptureMode.PORTRAIT,
            studioPortraitMode = StudioPortraitMode.NATURAL,
            studioBlurIntensity = 1.0f,
            greenScreen = GreenScreenConfig(enabled = false),
            useNeuralPersonCutout = false
        )
        assertFalse("Portrait f/1.4 bokeh must never short-circuit to identity", wideOpen.isIdentity)
        assertTrue(wideOpen.radialDepthBlur)
        assertTrue(wideOpen.needsSubjectMatte)
        assertEquals(1.0f, wideOpen.blurRadius, 0.001f)

        // Stopped down f/16 (studioBlurIntensity = 0.0f) -> zero blur radius
        val stoppedDown = LiveCameraRenderParams.fromCameraState(
            activeGrade = null,
            activeFilter = CameraFilterCatalog.NONE,
            filterIntensity = 1f,
            retouch = RetouchConfig(),
            activeEffect = CameraEffectSpec(),
            captureMode = CameraCaptureMode.PORTRAIT,
            studioPortraitMode = StudioPortraitMode.NATURAL,
            studioBlurIntensity = 0.0f,
            greenScreen = GreenScreenConfig(enabled = false),
            useNeuralPersonCutout = false
        )
        assertEquals(0.0f, stoppedDown.blurRadius, 0.001f)
        assertFalse(stoppedDown.radialDepthBlur)

        // 2D Style Grid adjustments on Natural/Original filter must never be treated as identity
        val styledNatural = LiveCameraRenderParams.fromCameraState(
            activeGrade = null,
            activeFilter = CameraFilterCatalog.NONE,
            filterIntensity = 1f,
            retouch = RetouchConfig(),
            activeEffect = CameraEffectSpec(),
            captureMode = CameraCaptureMode.PHOTO,
            studioPortraitMode = StudioPortraitMode.NATURAL,
            studioBlurIntensity = 0.55f,
            photographicStyle = PhotographicStylePadConfig(tone = 0.6f, color = -0.5f, skinProtection = 0.8f),
            greenScreen = GreenScreenConfig(enabled = false),
            useNeuralPersonCutout = false
        )
        assertFalse("2D Style Grid edits on Natural/Original must activate GPU style shader", styledNatural.isIdentity)
        assertEquals(0.6f, styledNatural.styleTone, 0.001f)
        assertEquals(-0.5f, styledNatural.styleColor, 0.001f)

        // Live GL processor tracks studio blur override and 3D LUT photo-capture flag cleanly
        val processor = CameraLiveGlSurfaceProcessor()
        try {
            assertFalse(processor.hasActive3dLutForPhotoCapture())
            processor.setActiveLutAtlasSlot(2, 0.9f)
            assertTrue(processor.hasActive3dLutForPhotoCapture())
            processor.setActiveLutAtlasSlot(0, 1.0f)
            assertFalse(processor.hasActive3dLutForPhotoCapture())
            processor.updateStudioBlurUniform(0.92f)
            processor.updateStudioBlurUniform(0.0f)
        } finally {
            processor.release()
        }
    }

    @Test
    fun `live gl target selector always chooses preview surface over video encoder matrix`() {
        assertEquals(-1, CameraLiveGlSurfaceProcessor.selectPreferredPreviewTargetIndex(emptyList()))
        assertEquals(0, CameraLiveGlSurfaceProcessor.selectPreferredPreviewTargetIndex(listOf(CameraEffect.VIDEO_CAPTURE)))
        // VideoCapture listed first -> must pick Preview at index 1 so filter/effect tiles never rotate
        assertEquals(
            1,
            CameraLiveGlSurfaceProcessor.selectPreferredPreviewTargetIndex(
                listOf(CameraEffect.VIDEO_CAPTURE, CameraEffect.PREVIEW)
            )
        )
        // Preview listed first -> picks index 0
        assertEquals(
            0,
            CameraLiveGlSurfaceProcessor.selectPreferredPreviewTargetIndex(
                listOf(CameraEffect.PREVIEW, CameraEffect.VIDEO_CAPTURE)
            )
        )
        // Shared bitmask target containing PREVIEW also matches
        assertEquals(
            1,
            CameraLiveGlSurfaceProcessor.selectPreferredPreviewTargetIndex(
                listOf(CameraEffect.VIDEO_CAPTURE, CameraEffect.PREVIEW or CameraEffect.IMAGE_CAPTURE)
            )
        )
    }

    @Test
    fun `hdr10 stream disabled when 8bit gl processor active and fps range avoids blurry slow shutters`() {
        assertFalse(
            "10-bit HLG stream must be disabled while 8-bit SDR SurfaceProcessor renders live looks",
            CameraXController.shouldUseHdr10Stream(
                requestedHdr = true,
                capsSupportsHdr = true,
                captureMode = CameraCaptureMode.VIDEO,
                glEffectEnabled = true
            )
        )
        assertTrue(
            CameraXController.shouldUseHdr10Stream(
                requestedHdr = true,
                capsSupportsHdr = true,
                captureMode = CameraCaptureMode.VIDEO,
                glEffectEnabled = false
            )
        )
        assertFalse(
            CameraXController.shouldUseHdr10Stream(
                requestedHdr = true,
                capsSupportsHdr = true,
                captureMode = CameraCaptureMode.SLOW_MO,
                glEffectEnabled = false
            )
        )

        val blurryAndSharpRanges = listOf(Range(7, 30), Range(12, 30), Range(20, 30), Range(24, 30))
        assertEquals(
            Range(20, 30),
            CameraXController.selectSharpHardwareFpsRange(
                availableRanges = blurryAndSharpRanges,
                targetFps = 30,
                preferHighSpeed = false,
                preferLockedFps = false
            )
        )

        val fallbackRanges = listOf(Range(10, 30), Range(15, 30))
        assertEquals(
            Range(15, 30),
            CameraXController.selectSharpHardwareFpsRange(
                availableRanges = fallbackRanges,
                targetFps = 30,
                preferHighSpeed = false,
                preferLockedFps = false
            )
        )

        val locked60 = listOf(Range(15, 60), Range(30, 60), Range(60, 60))
        assertEquals(
            Range(60, 60),
            CameraXController.selectSharpHardwareFpsRange(
                availableRanges = locked60,
                targetFps = 60,
                preferHighSpeed = true,
                preferLockedFps = true
            )
        )
    }

    @Test
    fun `photo still bake handles optional ai subject mask safely without egl context`() {
        val processor = CameraLiveGlSurfaceProcessor()
        val src = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        val mask = ByteArray(16 * 16) { 200.toByte() }
        try {
            val out = processor.renderBitmapWithCurrentLook(
                source = src,
                maxEdge = 64,
                paramsOverride = LiveCameraRenderParams.fromCameraState(
                    activeGrade = null,
                    activeFilter = CameraFilterCatalog.NONE,
                    filterIntensity = 1f,
                    retouch = RetouchConfig(),
                    activeEffect = CameraEffectSpec(),
                    captureMode = CameraCaptureMode.PORTRAIT,
                    studioPortraitMode = StudioPortraitMode.NATURAL,
                    studioBlurIntensity = 0.8f,
                    greenScreen = GreenScreenConfig(enabled = false),
                    useNeuralPersonCutout = false
                ),
                subjectMaskBytes = mask,
                subjectMaskWidth = 16,
                subjectMaskHeight = 16
            )
            // Under Robolectric without GPU EGL driver, safely returns null without crashing
            if (out != null && !out.isRecycled) out.recycle()
        } finally {
            if (!src.isRecycled) src.recycle()
            processor.release()
        }
    }

    @Test
    fun `upright portrait rotation and screen transforms eliminate 90 degree preview skew`() {
        // Portrait output surface needs zero HWComposer un-rotation
        assertEquals(
            0,
            CameraLiveGlSurfaceProcessor.resolveBufferToUprightRotationDegrees(
                bufferWidth = 1080,
                bufferHeight = 1920,
                inputRotationDegrees = 270,
                isFrontCamera = true
            )
        )
        // Landscape PreviewView SurfaceView buffer un-rotates cleanly by sensor rotation
        assertEquals(
            270,
            CameraLiveGlSurfaceProcessor.resolveBufferToUprightRotationDegrees(
                bufferWidth = 1920,
                bufferHeight = 1080,
                inputRotationDegrees = 270,
                isFrontCamera = true
            )
        )
        assertEquals(
            90,
            CameraLiveGlSurfaceProcessor.resolveBufferToUprightRotationDegrees(
                bufferWidth = 1920,
                bufferHeight = 1080,
                inputRotationDegrees = 90,
                isFrontCamera = false
            )
        )

        val identity = FloatArray(16).also { android.opengl.Matrix.setIdentityM(it, 0) }
        val out90 = FloatArray(16)
        CameraLiveGlSurfaceProcessor.computeBufferToUprightPortraitMatrix(
            surfaceTexMatrix = identity,
            bufferWidth = 1920,
            bufferHeight = 1080,
            inputRotationDegrees = 90,
            isFrontCamera = false,
            outMatrix = out90
        )
        // Transforming screen UV (0.5, 1.0) top-center by +90deg around (0.5, 0.5) maps to (0.0, 0.5)
        val srcPt = floatArrayOf(0.5f, 1f, 0f, 1f)
        val dstPt = FloatArray(4)
        android.opengl.Matrix.multiplyMV(dstPt, 0, out90, 0, srcPt, 0)
        assertEquals(0f, dstPt[0], 0.001f)
        assertEquals(0.5f, dstPt[1], 0.001f)

        // Inverse target buffer -> upright screen matrix maps (0.0, 0.5) back to screen (0.5, 1.0)
        val inv90 = FloatArray(16)
        CameraLiveGlSurfaceProcessor.computeTargetBufferToScreenMatrix(90, inv90)
        val backPt = FloatArray(4)
        android.opengl.Matrix.multiplyMV(backPt, 0, inv90, 0, dstPt, 0)
        assertEquals(0.5f, backPt[0], 0.001f)
        assertEquals(1f, backPt[1], 0.001f)
    }

    @Test
    fun `dynamic matte fragment shader contains zero hardcoded oval priors`() {
        val shader = CameraLiveGlSurfaceProcessor.matteShaderSourceForTest()
        assertFalse(shader.contains("headCore"))
        assertFalse(shader.contains("torsoCore"))
        assertFalse(shader.contains("corePrior"))
        assertFalse(shader.contains("spatialPrior"))
        assertFalse(shader.contains("focusCore"))
        assertTrue(shader.contains("uPortraitMode"))
        assertTrue(shader.contains("uFocusPoint"))
    }

    @Test
    fun `device performance tier, fast snap, vibrant iphone default, and night boost work cleanly`() {
        val budget = DevicePerformanceTierResolver.fromDeviceMetrics(
            isLowRamDevice = true,
            totalMemoryBytes = 3_500_000_000L
        )
        assertEquals(PerformanceTier.BUDGET, budget.tier)
        assertEquals(2, budget.mlFrameSkipMod)
        assertEquals(CameraResolution.HD_720P, budget.defaultVideoResolution)

        val standard = DevicePerformanceTierResolver.fromDeviceMetrics(
            isLowRamDevice = false,
            totalMemoryBytes = 8_000_000_000L
        )
        assertEquals(PerformanceTier.STANDARD, standard.tier)
        assertEquals(1, standard.mlFrameSkipMod)
        assertEquals(CameraResolution.FHD_1080P, standard.defaultVideoResolution)

        // Default camera uses iPhone-inspired bright vibrant clean grading preset
        assertEquals(PhotographicStylePadConfig.IPHONE_BRIGHT_VIBRANT, CameraUiState().photographicStyle)

        // Fast Snap routing
        assertTrue(
            CameraXController.shouldUseFastSnap(
                glPreviewActive = true,
                lensFacing = CameraLensFacing.FRONT,
                flashMode = CameraFlashMode.ON,
                zoomRatio = 1.0f,
                colorMode = CameraColorMode.SDR
            )
        )
        assertFalse(
            CameraXController.shouldUseFastSnap(
                glPreviewActive = true,
                lensFacing = CameraLensFacing.BACK,
                flashMode = CameraFlashMode.ON,
                zoomRatio = 1.0f,
                colorMode = CameraColorMode.SDR
            )
        )
        assertFalse(
            CameraXController.shouldUseFastSnap(
                glPreviewActive = true,
                lensFacing = CameraLensFacing.BACK,
                flashMode = CameraFlashMode.OFF,
                zoomRatio = 3.0f,
                colorMode = CameraColorMode.SDR
            )
        )

        // Night Boost breaks isIdentity cleanly
        val nightParams = LiveCameraRenderParams.fromCameraState(
            activeGrade = null,
            activeFilter = CameraFilterCatalog.NONE,
            filterIntensity = 1f,
            retouch = RetouchConfig(),
            activeEffect = CameraEffectSpec(),
            captureMode = CameraCaptureMode.PHOTO,
            studioPortraitMode = StudioPortraitMode.NATURAL,
            studioBlurIntensity = 0f,
            greenScreen = GreenScreenConfig(enabled = false),
            useNeuralPersonCutout = false,
            nightBoostEnabled = true
        )
        assertFalse(nightParams.isIdentity)
        assertTrue(nightParams.nightBoostLevel > 0.5f)
    }

    @Test
    fun `green screen horizontal alignment, polarity check, continuous depth map, and 4 to 5 tile crop behave accurately`() {
        // Unmirrored Android upright OES matrix has Y flipped (-1) -> negative 2x2 determinant (not mirrored)
        val unmirrored = FloatArray(16).apply {
            this[0] = 1f; this[5] = -1f; this[10] = 1f; this[15] = 1f
        }
        assertFalse(CameraLiveGlSurfaceProcessor.isUprightMatrixMirrored(unmirrored))

        // Front mirrored OES matrix has both X (-1) and Y (-1) flipped -> positive 2x2 determinant
        val frontMirrored = FloatArray(16).apply {
            this[0] = -1f; this[5] = -1f; this[10] = 1f; this[15] = 1f
        }
        assertTrue(CameraLiveGlSurfaceProcessor.isUprightMatrixMirrored(frontMirrored))

        // 9:16 portrait preview -> 4:5 center-crop tile matrix keeps X=0.5 centered and crops V symmetrically
        val identity = FloatArray(16).also { android.opengl.Matrix.setIdentityM(it, 0) }
        val tileMatrix = FloatArray(16)
        CameraLiveGlSurfaceProcessor.computeAspectFillTextureMatrix(
            uprightMatrix = identity,
            srcAspect = 9f / 16f,
            dstAspect = 4f / 5f,
            outMatrix = tileMatrix
        )
        val topCenterOut = FloatArray(4)
        android.opengl.Matrix.multiplyMV(topCenterOut, 0, tileMatrix, 0, floatArrayOf(0.5f, 1.0f, 0f, 1f), 0)
        assertEquals(0.5f, topCenterOut[0], 0.001f)
        assertTrue("9:16->4:5 crop must trim vertical overflow, got ${topCenterOut[1]}", topCenterOut[1] < 0.90f)

        // Matte shader wires AI horizontal mirror flip, Green Screen threshold, and upper-edge backdrop sampling
        val matteShader = CameraLiveGlSurfaceProcessor.matteShaderSourceForTest()
        assertTrue(matteShader.contains("uAiMaskFlipX"))
        assertTrue(matteShader.contains("uThreshold"))
        assertTrue(matteShader.contains("0.76"))
        assertFalse(matteShader.contains("0.04, 0.22"))

        // Mask polarity detector flips inverted background-probability masks but leaves normal masks alone
        val w = 32
        val h = 32
        val invertedMask = FloatArray(w * h) { idx ->
            val x = idx % w
            val y = idx / w
            if (x in 10..21 && y in 10..21) 0.05f else 0.92f
        }
        assertTrue(StageLightMaskAnalyzer.shouldInvertConfidenceMask(invertedMask, w, h))

        val normalMask = FloatArray(w * h) { idx ->
            val x = idx % w
            val y = idx / w
            if (x in 10..21 && y in 10..21) 0.94f else 0.04f
        }
        assertFalse(StageLightMaskAnalyzer.shouldInvertConfidenceMask(normalMask, w, h))

        // Continuous depth map stays near 0 on focal subject and climbs monotonically toward distant horizon
        val depthOut = FloatArray(w * h)
        StageLightMaskAnalyzer.computeContinuousDepthMap(normalMask, w, h, depthOut)
        val subjectDepth = depthOut[16 * w + 16]
        val midGroundDepth = depthOut[9 * w + 16]
        val farBackgroundDepth = depthOut[1 * w + 1]
        assertTrue("Subject plane must remain near Z=0, got $subjectDepth", subjectDepth < 0.06f)
        assertTrue("Midground must exceed focal plane: $midGroundDepth vs $subjectDepth", midGroundDepth > subjectDepth + 0.10f)
        assertTrue("Far background must exceed midground: $farBackgroundDepth vs $midGroundDepth", farBackgroundDepth > midGroundDepth + 0.15f)
    }

    @androidx.annotation.OptIn(ExperimentalZeroShutterLag::class)
    @Test
    fun `camera extensions routing, zsl capture mode, dual kawase bokeh pyramid, and linear light shaders behave accurately`() {
        // 1. Vendor Extension routing: hardware BOKEH/NIGHT/HDR activate when no custom GL look overrides
        assertEquals(
            ExtensionMode.BOKEH,
            CameraXController.selectVendorExtensionMode(
                captureMode = CameraCaptureMode.PORTRAIT,
                colorMode = CameraColorMode.SDR,
                nightBoostEnabled = false,
                hasCustomGpuLook = false,
                supportsBokehExtension = true,
                supportsNightExtension = true,
                supportsHdrExtension = true
            )
        )
        assertEquals(
            ExtensionMode.NIGHT,
            CameraXController.selectVendorExtensionMode(
                captureMode = CameraCaptureMode.PHOTO,
                colorMode = CameraColorMode.SDR,
                nightBoostEnabled = true,
                hasCustomGpuLook = false,
                supportsBokehExtension = true,
                supportsNightExtension = true,
                supportsHdrExtension = true
            )
        )
        assertEquals(
            ExtensionMode.HDR,
            CameraXController.selectVendorExtensionMode(
                captureMode = CameraCaptureMode.PHOTO,
                colorMode = CameraColorMode.HDR,
                nightBoostEnabled = false,
                hasCustomGpuLook = false,
                supportsBokehExtension = true,
                supportsNightExtension = true,
                supportsHdrExtension = true
            )
        )
        // Custom LUT/filter/green screen stays on real-time GL SurfaceProcessor pipeline (ExtensionMode.NONE)
        assertEquals(
            ExtensionMode.NONE,
            CameraXController.selectVendorExtensionMode(
                captureMode = CameraCaptureMode.PORTRAIT,
                colorMode = CameraColorMode.HDR,
                nightBoostEnabled = true,
                hasCustomGpuLook = true,
                supportsBokehExtension = true,
                supportsNightExtension = true,
                supportsHdrExtension = true
            )
        )

        // 2. Hardware Zero-Shutter-Lag capture mode & Fast Snap arbitration
        assertEquals(
            ImageCapture.CAPTURE_MODE_ZERO_SHUTTER_LAG,
            CameraXController.selectImageCaptureMode(
                isZslSupported = true,
                captureMode = CameraCaptureMode.PHOTO,
                flashMode = CameraFlashMode.OFF,
                hdrActive = false,
                nightBoostActive = false,
                zoomRatio = 1.0f,
                extensionMode = ExtensionMode.NONE,
                videoCaptureCoBound = false
            )
        )
        assertEquals(
            ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY,
            CameraXController.selectImageCaptureMode(
                isZslSupported = true,
                captureMode = CameraCaptureMode.PHOTO,
                flashMode = CameraFlashMode.ON,
                hdrActive = false,
                nightBoostActive = false,
                zoomRatio = 1.0f,
                extensionMode = ExtensionMode.NONE,
                videoCaptureCoBound = false
            )
        )
        assertEquals(
            ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY,
            CameraXController.selectImageCaptureMode(
                isZslSupported = true,
                captureMode = CameraCaptureMode.PHOTO,
                flashMode = CameraFlashMode.OFF,
                hdrActive = false,
                nightBoostActive = false,
                zoomRatio = 1.0f,
                extensionMode = ExtensionMode.NONE,
                videoCaptureCoBound = true
            )
        )
        assertFalse(
            "When hardware ZSL is bound, full-sensor ZSL capture takes priority over Fast Snap preview grab",
            CameraXController.shouldUseFastSnap(
                glPreviewActive = true,
                lensFacing = CameraLensFacing.BACK,
                flashMode = CameraFlashMode.OFF,
                zoomRatio = 1.0f,
                colorMode = CameraColorMode.SDR,
                zslHardwareActive = true
            )
        )

        // 3. 10-bit HLG stream gating allows HLG when GL pipeline reports explicit 10-bit HLG support, never with extensions
        assertTrue(
            CameraXController.shouldUseHdr10Stream(
                requestedHdr = true,
                capsSupportsHdr = true,
                captureMode = CameraCaptureMode.VIDEO,
                glEffectEnabled = true,
                glSupports10BitHlg = true,
                extensionMode = ExtensionMode.NONE
            )
        )
        assertFalse(
            CameraXController.shouldUseHdr10Stream(
                requestedHdr = true,
                capsSupportsHdr = true,
                captureMode = CameraCaptureMode.PHOTO,
                glEffectEnabled = false,
                glSupports10BitHlg = false,
                extensionMode = ExtensionMode.HDR
            )
        )

        // 4. Dual-Kawase bokeh pyramid & Linear-Light ACES/HLG GLSL shader contracts
        val unified = CameraLiveGlSurfaceProcessor.unifiedShaderSourceForTest()
        assertTrue(unified.contains("srgbToLinear"))
        assertTrue(unified.contains("linearToSrgb"))
        assertTrue(unified.contains("acesFilmicHighlightShoulder"))
        assertTrue(unified.contains("hlgOetfToLinear"))
        assertTrue(unified.contains("bt2020To709"))
        assertTrue(unified.contains("uBokehSampler"))
        assertTrue(unified.contains("uHwFocusDiopters"))
        assertTrue(unified.contains("uInputIsHlg"))

        val kd = CameraLiveGlSurfaceProcessor.kawaseDownsampleShaderSourceForTest()
        assertTrue(kd.contains("uFocusAnchor"))
        assertTrue(kd.contains("uSpecGain"))
        assertTrue(kd.contains("uMatteSampler"))

        val kb = CameraLiveGlSurfaceProcessor.kawaseBlurShaderSourceForTest()
        assertTrue(kb.contains("srgbToLinear"))
        assertTrue(kb.contains("uOffset"))

        val photoShader = CameraLiveGlSurfaceProcessor.photoShaderSourceForTest()
        assertTrue(photoShader.contains("acesFilmicHighlightShoulder"))
        assertTrue(photoShader.contains("srgbToLinear"))

        // 5. Lock-free telemetry updates & extended CameraCapabilities defaults stay safe
        val proc = CameraLiveGlSurfaceProcessor()
        try {
            proc.updateHardwareFocusDepth(focusDistanceDiopters = 3.2f, physicalAperture = 1.8f)
            proc.setHlg10InputActive(false)
            assertFalse(proc.supports10BitHlgPipeline())
        } finally {
            proc.release()
        }

        val caps = CameraCapabilities()
        assertFalse(caps.supportsZsl)
        assertFalse(caps.supportsBokehExtension)
        assertEquals(0f, caps.minFocusDistanceDiopters, 0.001f)
    }
}
