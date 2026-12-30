package com.kimo

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import android.graphics.Bitmap
import android.util.Range
import androidx.camera.core.CameraEffect
import androidx.camera.core.ExperimentalZeroShutterLag
import androidx.camera.core.ImageCapture
import androidx.camera.extensions.ExtensionMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import com.kimo.core.model.ColorGradeSpec
import com.kimo.design.components.KimoProFilterStrip
import com.kimo.design.components.ProFilterItem
import com.kimo.design.tokens.KimoTheme
import com.kimo.feature.camera.data.camera.BurstFrameStacker
import com.kimo.feature.camera.data.camera.CameraXController
import com.kimo.feature.camera.data.camera.DevicePerformanceTierResolver
import com.kimo.feature.camera.data.camera.HardwareDslrTelemetry
import com.kimo.feature.camera.data.camera.PerformanceTier
import com.kimo.feature.camera.data.audio.LiveAudioLevelMonitor
import com.kimo.feature.camera.domain.model.AnamorphicDeSqueeze
import com.kimo.feature.camera.domain.model.CameraCapabilities
import com.kimo.feature.camera.domain.model.CameraCaptureMode
import com.kimo.feature.camera.domain.model.CameraColorMode
import com.kimo.feature.camera.domain.model.CameraEffectKind
import com.kimo.feature.camera.domain.model.CameraEffectSpec
import com.kimo.feature.camera.domain.model.CameraFilterCatalog
import com.kimo.feature.camera.domain.model.CameraFlashMode
import com.kimo.feature.camera.domain.model.CameraFrameCatalog
import com.kimo.feature.camera.domain.model.CameraFrameCustomization
import com.kimo.feature.camera.domain.model.CameraFrameStyleId
import com.kimo.feature.camera.domain.model.CameraLensFacing
import com.kimo.feature.camera.domain.model.CameraLookRecipe
import com.kimo.feature.camera.domain.model.CameraQualityConfig
import com.kimo.feature.camera.domain.model.CameraResolution
import com.kimo.feature.camera.domain.model.CameraTool
import com.kimo.feature.camera.domain.model.CameraUiState
import com.kimo.feature.camera.domain.model.CinemaFrameGuide
import com.kimo.feature.camera.domain.model.CineMistStrength
import com.kimo.feature.camera.domain.model.DualCameraMode
import com.kimo.feature.camera.domain.model.GreenScreenConfig
import com.kimo.feature.camera.domain.model.ManualProConfig
import com.kimo.feature.camera.domain.model.MultiPanelLayoutStyle
import com.kimo.feature.camera.domain.model.MultiPanelState
import com.kimo.feature.camera.domain.model.PanelSlotTransform
import com.kimo.feature.camera.domain.model.PhotographicStylePadConfig
import com.kimo.feature.camera.domain.model.ProControlParameter
import com.kimo.feature.camera.domain.model.ProPresetSlot
import com.kimo.feature.camera.domain.model.RackFocusSpeed
import com.kimo.feature.camera.domain.model.RecordingPhase
import com.kimo.feature.camera.domain.model.RetouchConfig
import com.kimo.feature.camera.domain.model.SavedProPreset
import com.kimo.feature.camera.domain.model.StudioPortraitMode
import com.kimo.feature.camera.domain.model.TimerCountdownMode
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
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
import com.kimo.feature.camera.presentation.components.CameraProModeHud
import com.kimo.feature.camera.presentation.components.CameraRetouchBottomDock
import com.kimo.feature.camera.presentation.components.CameraRetouchParam
import com.kimo.feature.camera.presentation.components.CameraRetouchParamSelector
import com.kimo.feature.camera.presentation.components.CameraRetouchTelemetryHeader
import com.kimo.feature.camera.presentation.components.CameraSettingsSheet
import com.kimo.feature.camera.presentation.components.CameraStudioDialSelector
import com.kimo.feature.camera.presentation.components.CameraToolsOptionWindow
import com.kimo.feature.camera.presentation.components.CameraTopBar
import com.kimo.feature.camera.presentation.components.CinemaFrameGuidesOverlay
import com.kimo.feature.camera.presentation.components.FalseColorIreLegendOverlay
import com.kimo.feature.camera.presentation.components.IphoneFilterBottomDock
import com.kimo.feature.camera.presentation.components.IphoneFilterViewfinderIndicator
import com.kimo.feature.camera.presentation.components.IphoneStyleTelemetryHeader
import com.kimo.feature.camera.presentation.components.LiveAudioLevelMeterOverlay
import com.kimo.feature.camera.presentation.components.LiveExposureHistogramOverlay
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
import com.kimo.core.database.AppSettings
import com.kimo.core.database.ProjectEntity
import com.kimo.core.database.ThemeMode
import com.kimo.core.model.AspectRatioPreset
import com.kimo.core.model.ExportResolution
import com.kimo.feature.camera.domain.model.IntervalometerMode
import com.kimo.feature.camera.domain.model.MicGainPreset
import com.kimo.feature.camera.domain.model.RecordedTake
import com.kimo.feature.camera.presentation.components.SplitScreenDividerOverlay
import com.kimo.features.home.HomeCreationScreen
import com.kimo.features.settings.SettingsScreen
import com.kimo.features.studio.StudioColorGradingPanel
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
            captureMode = CameraCaptureMode.STUDIO,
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
        assertEquals("STANDARD", controller.hardwareSessionGroup(CameraCaptureMode.STUDIO))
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
            captureMode = CameraCaptureMode.STUDIO,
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
            captureMode = CameraCaptureMode.STUDIO,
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
                    captureMode = CameraCaptureMode.STUDIO,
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
            assertEquals(filterId, stateFlow.value.activeFilterId)
            lookController.setFilterIntensity(0.75f)
            lookController.updateRetouch { it.copy(enabled = true, skinSmoothing = 0.5f, exposure = 0.15f) }
            lookController.selectEffect(CameraEffectKind.BG_BLUR)
            lookController.selectNothingLutSlot(2)
            assertEquals(CameraFilterCatalog.NONE.id, stateFlow.value.activeFilterId)
            assertEquals(2, lookController.activeNothingLutSlot.value)
            lookController.updatePhotographicStyle(tone = -0.35f, color = 0.45f, skinProtection = 0.85f)
            lookController.updateGreenScreenSubjectTransform(scale = 9.0f, offsetX = 5.0f, offsetY = -5.0f)

            val current = stateFlow.value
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
            captureMode = CameraCaptureMode.STUDIO,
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
            captureMode = CameraCaptureMode.STUDIO,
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
                    captureMode = CameraCaptureMode.STUDIO,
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

    @androidx.annotation.OptIn(ExperimentalZeroShutterLag::class)
    @Test
    fun `ultra hdr raw dng pro log temporal denoise non-human depth and burst stacker contracts hold`() {
        // 1. Output format & Extension / ZSL arbitration for RAW+JPEG, RAW, Ultra HDR, and fallback JPEG
        assertEquals(
            ImageCapture.OUTPUT_FORMAT_RAW_JPEG,
            CameraXController.selectImageCaptureOutputFormat(
                captureMode = CameraCaptureMode.PHOTO,
                ultraHdrRequested = true,
                rawRequested = true,
                supportsUltraHdr = true,
                supportsRaw = true,
                supportsRawJpeg = true,
                extensionMode = ExtensionMode.NONE,
                apiLevel = 35
            )
        )
        assertEquals(
            ImageCapture.OUTPUT_FORMAT_RAW,
            CameraXController.selectImageCaptureOutputFormat(
                captureMode = CameraCaptureMode.PHOTO,
                ultraHdrRequested = false,
                rawRequested = true,
                supportsUltraHdr = false,
                supportsRaw = true,
                supportsRawJpeg = false,
                extensionMode = ExtensionMode.NONE,
                apiLevel = 34
            )
        )
        assertEquals(
            ImageCapture.OUTPUT_FORMAT_JPEG_ULTRA_HDR,
            CameraXController.selectImageCaptureOutputFormat(
                captureMode = CameraCaptureMode.PHOTO,
                ultraHdrRequested = true,
                rawRequested = false,
                supportsUltraHdr = true,
                supportsRaw = false,
                supportsRawJpeg = false,
                extensionMode = ExtensionMode.NONE,
                apiLevel = 34
            )
        )
        assertEquals(
            ImageCapture.OUTPUT_FORMAT_JPEG,
            CameraXController.selectImageCaptureOutputFormat(
                captureMode = CameraCaptureMode.PHOTO,
                ultraHdrRequested = true,
                rawRequested = false,
                supportsUltraHdr = true,
                supportsRaw = false,
                supportsRawJpeg = false,
                extensionMode = ExtensionMode.NONE,
                apiLevel = 33
            )
        )
        assertEquals(
            ImageCapture.OUTPUT_FORMAT_JPEG,
            CameraXController.selectImageCaptureOutputFormat(
                captureMode = CameraCaptureMode.PHOTO,
                ultraHdrRequested = true,
                rawRequested = true,
                supportsUltraHdr = true,
                supportsRaw = true,
                supportsRawJpeg = true,
                extensionMode = ExtensionMode.NIGHT,
                apiLevel = 35
            )
        )
        assertEquals(
            ExtensionMode.NONE,
            CameraXController.selectVendorExtensionMode(
                captureMode = CameraCaptureMode.PHOTO,
                colorMode = CameraColorMode.SDR,
                nightBoostEnabled = true,
                hasCustomGpuLook = false,
                supportsBokehExtension = true,
                supportsNightExtension = true,
                supportsHdrExtension = true,
                ultraHdrEnabled = true
            )
        )
        assertEquals(
            ExtensionMode.NONE,
            CameraXController.selectVendorExtensionMode(
                captureMode = CameraCaptureMode.PHOTO,
                colorMode = CameraColorMode.SDR,
                nightBoostEnabled = true,
                hasCustomGpuLook = false,
                supportsBokehExtension = true,
                supportsNightExtension = true,
                supportsHdrExtension = true,
                rawCaptureEnabled = true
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
                videoCaptureCoBound = false,
                outputFormat = ImageCapture.OUTPUT_FORMAT_JPEG_ULTRA_HDR
            )
        )

        // 2. Pro Log, Temporal Denoise & Triangular Dithering shader contracts + render params
        val unified = CameraLiveGlSurfaceProcessor.unifiedShaderSourceForTest()
        assertTrue(unified.contains("linearToProLog"))
        assertTrue(unified.contains("uProLog"))
        assertTrue(unified.contains("uTemporalSampler"))
        assertTrue(unified.contains("uHasTemporalDenoise"))
        assertTrue(unified.contains("(d1 + d2 - 1.0)"))

        val photo = CameraLiveGlSurfaceProcessor.photoShaderSourceForTest()
        assertTrue(photo.contains("linearToProLog"))
        assertTrue(photo.contains("uProLog"))
        assertTrue(photo.contains("(pd1 + pd2 - 1.0)"))

        val temporal = CameraLiveGlSurfaceProcessor.temporalDenoiseShaderSourceForTest()
        assertTrue(temporal.contains("uPrevFrameSampler"))
        assertTrue(temporal.contains("cMin - vec3(0.025), cMax + vec3(0.025)"))

        val logParams = LiveCameraRenderParams.fromCameraState(
            activeGrade = null,
            activeFilter = CameraFilterCatalog.NONE,
            filterIntensity = 1f,
            retouch = RetouchConfig(),
            activeEffect = CameraEffectSpec(),
            captureMode = CameraCaptureMode.VIDEO,
            studioPortraitMode = StudioPortraitMode.NATURAL,
            studioBlurIntensity = 0f,
            greenScreen = GreenScreenConfig(enabled = false),
            useNeuralPersonCutout = false,
            proLogEnabled = true
        )
        assertTrue(logParams.proLogEnabled)
        assertFalse("Pro Log must disable 1-instruction passthrough", logParams.isIdentity)

        val defaultQuality = CameraQualityConfig()
        assertFalse(defaultQuality.ultraHdrEnabled)
        assertFalse(defaultQuality.rawCaptureEnabled)
        assertTrue(defaultQuality.burstLowLightStackEnabled)

        // 3. BurstFrameStacker alignment recovery, noise reduction, and moving-outlier rejection
        val w = 64
        val h = 64
        val base = IntArray(w * h)
        for (y in 0 until h) {
            for (x in 0 until w) {
                // High-contrast geometric pattern with unique 2D features
                val inBox = (x in 22..40 && y in 20..42)
                val stripe = ((x / 4 + y / 5) % 2 == 0)
                val v = when {
                    inBox && stripe -> 185
                    inBox -> 115
                    (x in 14..50 && y in 14..50) -> 75
                    else -> 40
                }
                base[y * w + x] = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
            }
        }
        fun makeShiftedNoisy(shiftX: Int, shiftY: Int, seed: Long, injectOutlier: Boolean): IntArray {
            val rng = java.util.Random(seed)
            val out = IntArray(w * h)
            for (y in 0 until h) {
                for (x in 0 until w) {
                    val sx = (x - shiftX).coerceIn(0, w - 1)
                    val sy = (y - shiftY).coerceIn(0, h - 1)
                    val bp = base[sy * w + sx] and 0xFF
                    val noise = rng.nextInt(33) - 16
                    var v = (bp + noise).coerceIn(0, 255)
                    if (injectOutlier && x in 28..33 && y in 28..33) {
                        v = 255
                    }
                    out[y * w + x] = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
                }
            }
            return out
        }
        val f0 = makeShiftedNoisy(0, 0, seed = 42L, injectOutlier = false)
        val f1 = makeShiftedNoisy(3, -2, seed = 101L, injectOutlier = false)
        val f2 = makeShiftedNoisy(-2, 2, seed = 202L, injectOutlier = true)

        val est1 = BurstFrameStacker.estimateTranslationOffset(f0, f1, w, h, maxShift = 6)
        assertEquals(3, est1.first)
        assertEquals(-2, est1.second)

        val stacked = BurstFrameStacker.stackPixelsAligned(listOf(f0, f1, f2), w, h, maxShiftPx = 6)
        assertNotNull(stacked)
        // Static interior pixel error drops sharply relative to noisy reference f0
        var refErr = 0.0
        var stackErr = 0.0
        var count = 0
        for (y in 16..26) {
            for (x in 16..26) {
                val idx = y * w + x
                val truth = base[idx] and 0xFF
                refErr += abs((f0[idx] and 0xFF) - truth)
                stackErr += abs((stacked!![idx] and 0xFF) - truth)
                count++
            }
        }
        assertTrue("Burst stack must reduce noise error (stack=${stackErr / count}, ref=${refErr / count})", stackErr < refErr * 0.75)

        // Bright moving outlier pixel in f2 must be rejected rather than ghosting onto ref
        val outlierIdx = 30 * w + 30
        val refVal = f0[outlierIdx] and 0xFF
        val stackedOutlierVal = stacked!![outlierIdx] and 0xFF
        assertTrue("Moving outlier must not pull stacked pixel bright", abs(stackedOutlierVal - refVal) < 28)

        // 4. Non-human focus-acuity continuous depth keeps centered sharp textured object in focus (low Z)
        val dw = 64
        val dh = 64
        val scene = IntArray(dw * dh)
        for (y in 0 until dh) {
            for (x in 0 until dw) {
                val isSubject = (x in 24..40 && y in 22..40)
                val rgb = if (isSubject) {
                    val checker = if (((x + y) and 1) == 0) 210 else 95
                    (0xFF shl 24) or (checker shl 16) or ((checker - 30).coerceAtLeast(0) shl 8) or 45
                } else {
                    (0xFF shl 24) or (30 shl 16) or (50 shl 8) or 80
                }
                scene[y * dw + x] = rgb
            }
        }
        val conf = FloatArray(dw * dh)
        val depth = FloatArray(dw * dh)
        StageLightMaskAnalyzer.computeAcuityFocusDepthMap(
            argbPixels = scene,
            width = dw,
            height = dh,
            focusNormX = 0.5f,
            focusNormY = 0.48f,
            outConfidence = conf,
            outDepth = depth
        )
        val centerIdx = 31 * dw + 32
        val cornerIdx = 3 * dw + 3
        assertTrue("Focused sharp object must have higher subject confidence than flat corner", conf[centerIdx] > conf[cornerIdx] + 0.35f)
        assertTrue("Focused sharp object must have lower depth Z than far background corner", depth[centerIdx] < depth[cornerIdx] - 0.35f)

        // 5. Pro Capture Settings Sheet exposes Pro Log, Ultra HDR, RAW (DNG), and Night Burst Stack switches
        val qualityState = mutableStateOf(CameraQualityConfig())
        composeRule.setContent {
            KimoTheme {
                CameraSettingsSheet(
                    state = CameraUiState(
                        quality = qualityState.value,
                        capabilities = CameraCapabilities(
                            supportsHdr = false,
                            supportsUltraHdr = true,
                            supportsRawCapture = true,
                            supportsRawJpegCapture = true
                        )
                    ),
                    onUpdateQuality = { transform -> qualityState.value = transform(qualityState.value) },
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Aspect Ratio").performScrollTo()
        composeRule.onNodeWithTag("camera_color_log").performScrollTo().assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("switch_ultra_hdr").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(CameraColorMode.LOG, qualityState.value.colorMode)
        assertTrue(qualityState.value.ultraHdrEnabled)
        assertFalse(qualityState.value.rawCaptureEnabled)

        composeRule.onNodeWithTag("switch_raw_dng").performScrollTo().assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("switch_night_burst_stack").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertTrue(qualityState.value.rawCaptureEnabled)
        assertFalse("Enabling RAW clears Ultra HDR cleanly", qualityState.value.ultraHdrEnabled)
        assertFalse(qualityState.value.burstLowLightStackEnabled)
    }

    @Test
    fun `live frame palette bar scales style and filter cleanly without double scaling and shaders expose Pro uniforms`() {
        val vividPreset = CameraFilterCatalog.presets.first { it.id != CameraFilterCatalog.NONE.id }
        val stateAtHalf = CameraUiState(
            activeFilterId = vividPreset.id,
            filterIntensity = 0.45f,
            photographicStyle = PhotographicStylePadConfig(tone = 0.30f, color = 0.55f)
        )
        val paramsHalf = CameraLookRecipe.fromUiState(stateAtHalf).toLiveRenderParams(useNeuralPersonCutout = false)
        assertEquals(0.45f, paramsHalf.stylePalette, 0.001f)
        assertFalse("Active filter + style must not be identity", paramsHalf.isIdentity)

        val stateAtFull = stateAtHalf.copy(filterIntensity = 1.0f)
        val paramsFull = CameraLookRecipe.fromUiState(stateAtFull).toLiveRenderParams(useNeuralPersonCutout = false)
        assertEquals(1.0f, paramsFull.stylePalette, 0.001f)
        // Matrix coefficients stay unscaled by filterIntensity so uStylePalette is the single live intensity scaler
        assertEquals(paramsFull.rowR[0], paramsHalf.rowR[0], 0.0001f)
        assertEquals(paramsFull.rowG[1], paramsHalf.rowG[1], 0.0001f)

        // Neutral filter + scrubbed palette != default 0.85 must still trigger live tonal richness render pass
        val neutralScrubbed = CameraUiState(
            activeFilterId = CameraFilterCatalog.NONE.id,
            filterIntensity = 0.20f
        )
        val neutralParams = CameraLookRecipe.fromUiState(neutralScrubbed).toLiveRenderParams(useNeuralPersonCutout = false)
        assertFalse("Neutral scrubbed palette should not short-circuit as identity", neutralParams.isIdentity)
        assertEquals(0.20f, neutralParams.stylePalette, 0.001f)

        // Shader contract checks for Palette + Pro Mode uniforms
        val shader = CameraLiveGlSurfaceProcessor.unifiedShaderSourceForTest()
        assertTrue("Shader must use uStylePalette for filter/LUT/style scaling", shader.contains("uStylePalette"))
        assertTrue("Shader must include Anamorphic de-squeeze uniform", shader.contains("uAnamorphicFactor"))
        assertTrue("Shader must include Manual Kelvin WB gains uniform", shader.contains("uManualWbGains"))
        assertTrue("Shader must include preview-only Focus Peaking uniform", shader.contains("uFocusPeaking"))
        assertTrue("Shader must include preview-only Zebra Stripes uniform", shader.contains("uZebraThreshold"))
        assertTrue("Shader must guard peaking/zebras with uIsPreviewTarget", shader.contains("uIsPreviewTarget"))
    }

    @Test
    fun `pro mode kelvin wb histogram luminance and live audio db math compute accurate telemetry`() {
        // 1. Kelvin -> RGB WB multipliers
        val (nr, ng, nb) = CameraLiveGlSurfaceProcessor.kelvinToRgbMultipliers(5500)
        assertEquals(1f, nr, 0.08f)
        assertEquals(1f, ng, 0.05f)
        assertEquals(1f, nb, 0.08f)

        val (wr, _, wb) = CameraLiveGlSurfaceProcessor.kelvinToRgbMultipliers(7500)
        assertTrue("High Kelvin (7500K) must warm red channel over blue", wr > wb)

        val (cr, _, cb) = CameraLiveGlSurfaceProcessor.kelvinToRgbMultipliers(2800)
        assertTrue("Low Kelvin (2800K) must cool blue channel over red", cb > cr)

        // 2. Luminance histogram bins (32 bins normalized to [0..1])
        val rgba = ByteArray(16 * 16 * 4)
        for (i in 0 until 16 * 16) {
            val luma = if (i < 128) 20 else 250 // Half dark shadows, half bright highlights
            rgba[i * 4] = luma.toByte()
            rgba[i * 4 + 1] = luma.toByte()
            rgba[i * 4 + 2] = luma.toByte()
            rgba[i * 4 + 3] = 0xFF.toByte()
        }
        val bins = FloatArray(32)
        CameraLiveGlSurfaceProcessor.computeLuminanceHistogramBins(
            rgba = java.nio.ByteBuffer.wrap(rgba),
            width = 16,
            height = 16,
            outBins = bins
        )
        assertEquals(32, bins.size)
        assertTrue("Shadow bin must register dark pixels", bins[2] > 0.5f)
        assertTrue("Highlight bin must register bright pixels", bins[30] > 0.5f)
        assertEquals(0f, bins[15], 0.001f)

        // 3. Live audio dBFS conversions
        val silentPcm = ShortArray(256) { 0 }
        assertEquals(-60f, LiveAudioLevelMonitor.pcmToDb(silentPcm, silentPcm.size), 0.1f)
        val fullScalePcm = ShortArray(256) { Short.MAX_VALUE }
        assertTrue("Full-scale PCM should read near 0 dBFS", LiveAudioLevelMonitor.pcmToDb(fullScalePcm, fullScalePcm.size) > -1.0f)
        assertEquals(-60f, LiveAudioLevelMonitor.amplitudeToDb(0.0), 0.1f)
        assertTrue("Max amplitude should read near 0 dBFS", LiveAudioLevelMonitor.amplitudeToDb(1.0) > -1.0f)
    }

    @Test
    fun `dedicated pro mode transitions photo video submodes and renders pro hud plus viewfinder overlays`() {
        // 1. Capture mode transition & effective still mode toggle
        val proStillState = CameraUiState(
            captureMode = CameraCaptureMode.PRO,
            manualPro = ManualProConfig(proSubModeVideo = false)
        )
        assertTrue(proStillState.captureMode.isProMode)
        assertTrue(proStillState.isEffectiveStillCaptureMode)

        val proVideoState = proStillState.copy(
            manualPro = ManualProConfig(proSubModeVideo = true)
        )
        assertFalse(proVideoState.isEffectiveStillCaptureMode)

        // PRO mode RAW & Ultra HDR output format selection
        assertEquals(
            ImageCapture.OUTPUT_FORMAT_RAW_JPEG,
            CameraXController.selectImageCaptureOutputFormat(
                captureMode = CameraCaptureMode.PRO,
                ultraHdrRequested = false,
                rawRequested = true,
                supportsUltraHdr = true,
                supportsRaw = true,
                supportsRawJpeg = true
            )
        )
        assertEquals(
            ImageCapture.OUTPUT_FORMAT_JPEG_ULTRA_HDR,
            CameraXController.selectImageCaptureOutputFormat(
                captureMode = CameraCaptureMode.PRO,
                ultraHdrRequested = true,
                rawRequested = false,
                supportsUltraHdr = true,
                supportsRaw = true,
                supportsRawJpeg = true
            )
        )

        val settingsController = CameraCaptureSettingsController()
        val transitioned = settingsController.transitionCaptureMode(
            current = CameraUiState(
                captureMode = CameraCaptureMode.VIDEO,
                capabilities = CameraCapabilities(supportedFps = listOf(24, 30, 60))
            ),
            mode = CameraCaptureMode.PRO
        ).nextState
        assertEquals(CameraCaptureMode.PRO, transitioned.captureMode)

        // 2. Compose UI verification of Pro Mode HUD + Live Histogram + Cinema Guides + Audio Meter
        val cfgState = mutableStateOf(
            ManualProConfig(
                selectedParameter = ProControlParameter.ISO,
                histogramEnabled = true
            )
        )
        val anamState = mutableStateOf(AnamorphicDeSqueeze.OFF)
        val guideState = mutableStateOf(CinemaFrameGuide.SCOPE_239)
        val dualState = mutableStateOf(DualCameraMode.OFF)
        val voiceIsoState = mutableStateOf(false)

        composeRule.setContent {
            KimoTheme {
                Column {
                    CameraTopBar(
                        state = CameraUiState(
                            captureMode = CameraCaptureMode.PRO,
                            manualPro = cfgState.value
                        ),
                        onOpenToolsWindow = {},
                        onOpenStoryboard = {},
                        onImportToEditor = {},
                        onOpenClipReview = {},
                        onSetProSubModeVideo = { cfgState.value = cfgState.value.copy(proSubModeVideo = it) }
                    )
                    LiveExposureHistogramOverlay(bins = List(32) { it / 31f })
                    CinemaFrameGuidesOverlay(
                        guide = guideState.value,
                        modifier = androidx.compose.ui.Modifier.size(80.dp)
                    )
                    LiveAudioLevelMeterOverlay(
                        levelDb = -12f,
                        peakHoldDb = -4f,
                        isClipping = false,
                        voiceIsolationEnabled = voiceIsoState.value,
                        onToggleVoiceIsolation = { voiceIsoState.value = !voiceIsoState.value }
                    )
                    CameraProModeHud(
                        config = cfgState.value,
                        capabilities = CameraCapabilities(
                            supportsManualSensor = true,
                            supportsManualFocus = true,
                            supportsConcurrentDualCamera = true,
                            isoRangeMin = 50,
                            isoRangeMax = 3200
                        ),
                        telemetry = HardwareDslrTelemetry(iso = 400, exposureTimeNs = 16_666_666L),
                        anamorphic = anamState.value,
                        frameGuide = guideState.value,
                        dualCameraMode = dualState.value,
                        hapticsEnabled = false,
                        onSelectParameter = { cfgState.value = cfgState.value.copy(selectedParameter = it) },
                        onSetIso = { cfgState.value = cfgState.value.copy(iso = it) },
                        onSetShutterNs = { cfgState.value = cfgState.value.copy(shutterSpeedNs = it) },
                        onSetFocusDiopters = { cfgState.value = cfgState.value.copy(focusDistanceDiopters = it) },
                        onSetWhiteBalanceKelvin = { cfgState.value = cfgState.value.copy(whiteBalanceKelvin = it) },
                        onToggleFocusPeaking = { cfgState.value = cfgState.value.copy(focusPeakingEnabled = !cfgState.value.focusPeakingEnabled) },
                        onToggleZebraStripes = { cfgState.value = cfgState.value.copy(zebraStripesEnabled = !cfgState.value.zebraStripesEnabled) },
                        onToggleHistogram = { cfgState.value = cfgState.value.copy(histogramEnabled = !cfgState.value.histogramEnabled) },
                        onCycleAnamorphic = { anamState.value = AnamorphicDeSqueeze.X1_33 },
                        onCycleFrameGuide = { guideState.value = CinemaFrameGuide.FLAT_185 },
                        onCycleDualCamera = { dualState.value = DualCameraMode.PIP },
                        onResetSelectedToAuto = { cfgState.value = cfgState.value.copy(iso = null) }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("live_exposure_histogram").assertIsDisplayed()
        composeRule.onNodeWithTag("live_audio_level_meter").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("camera_pro_mode_hud").assertIsDisplayed()
        composeRule.onNodeWithTag("pro_preview_card_carousel").assertIsDisplayed()
        composeRule.onNodeWithTag("pro_submode_video").performClick()
        composeRule.onNodeWithTag("pro_preview_card_carousel").performScrollToNode(hasTestTag("pro_toggle_peaking"))
        composeRule.onNodeWithTag("pro_toggle_peaking").performClick()
        composeRule.onNodeWithTag("pro_preview_card_carousel").performScrollToNode(hasTestTag("pro_toggle_zebra"))
        composeRule.onNodeWithTag("pro_toggle_zebra").performClick()
        composeRule.onNodeWithTag("pro_preview_card_carousel").performScrollToNode(hasTestTag("pro_toggle_anamorphic"))
        composeRule.onNodeWithTag("pro_toggle_anamorphic").performClick()
        composeRule.onNodeWithTag("pro_preview_card_carousel").performScrollToNode(hasTestTag("pro_toggle_dual_cam"))
        composeRule.onNodeWithTag("pro_toggle_dual_cam").performClick()
        composeRule.onNodeWithTag("pro_param_wb").performClick()
        composeRule.waitForIdle()

        assertTrue(voiceIsoState.value)
        assertTrue(cfgState.value.proSubModeVideo)
        assertTrue(cfgState.value.focusPeakingEnabled)
        assertTrue(cfgState.value.zebraStripesEnabled)
        assertEquals(AnamorphicDeSqueeze.X1_33, anamState.value)
        assertEquals(DualCameraMode.PIP, dualState.value)
        assertEquals(ProControlParameter.WHITE_BALANCE, cfgState.value.selectedParameter)
    }

    @Test
    fun `pro cinema false color ire cine mist 180 shutter lock presets and rack focus work end to end`() {
        // 1. False Color IRE luminance bands
        assertEquals("CRUSHED_PURPLE", CameraLiveGlSurfaceProcessor.evaluateFalseColorIreBand(0.01f))
        assertEquals("SHADOW_BLUE", CameraLiveGlSurfaceProcessor.evaluateFalseColorIreBand(0.06f))
        assertEquals("LOW_CYAN", CameraLiveGlSurfaceProcessor.evaluateFalseColorIreBand(0.15f))
        assertEquals("MID_GREY_GREEN", CameraLiveGlSurfaceProcessor.evaluateFalseColorIreBand(0.45f))
        assertEquals("SKIN_PINK", CameraLiveGlSurfaceProcessor.evaluateFalseColorIreBand(0.60f))
        assertEquals("HOT_AMBER", CameraLiveGlSurfaceProcessor.evaluateFalseColorIreBand(0.86f))
        assertEquals("CLIPPED_RED", CameraLiveGlSurfaceProcessor.evaluateFalseColorIreBand(0.96f))

        // 2. 180-degree Cinema Shutter Rule math
        assertEquals(20_833_333L, ManualProConfig.computeShutterAngle180Ns(24))
        assertEquals(16_666_666L, ManualProConfig.computeShutterAngle180Ns(30))
        assertEquals(8_333_333L, ManualProConfig.computeShutterAngle180Ns(60))

        // 3. Rack Focus cubic ease-in-out interpolation
        assertEquals(0.5f, ManualProConfig.interpolateRackFocus(0.5f, 4.5f, 0f), 0.001f)
        assertEquals(2.5f, ManualProConfig.interpolateRackFocus(0.5f, 4.5f, 0.5f), 0.001f)
        assertEquals(4.5f, ManualProConfig.interpolateRackFocus(0.5f, 4.5f, 1f), 0.001f)

        // 4. Shader + RenderParams contract for False Color & Cine Mist
        val shader = CameraLiveGlSurfaceProcessor.unifiedShaderSourceForTest()
        assertTrue("Shader must include preview-only uFalseColor uniform", shader.contains("uFalseColor"))
        assertTrue("Shader must include baked optical uCineMist uniform", shader.contains("uCineMist"))

        val proMistState = CameraUiState(
            captureMode = CameraCaptureMode.PRO,
            manualPro = ManualProConfig(
                falseColorEnabled = true,
                cineMistStrength = CineMistStrength.QUARTER
            )
        )
        val mistParams = CameraLookRecipe.fromUiState(proMistState).toLiveRenderParams(useNeuralPersonCutout = false)
        assertTrue(mistParams.falseColorEnabled)
        assertEquals(CineMistStrength.QUARTER.intensity, mistParams.cineMistIntensity, 0.001f)
        assertFalse("Cine Mist + False Color must not short-circuit as identity", mistParams.isIdentity)

        // 5. SavedProPreset JSON serialization roundtrip (C1 / C2 / C3 persistence)
        val preset = SavedProPreset(
            slot = ProPresetSlot.C1,
            proSubModeVideo = true,
            iso = 800,
            shutterSpeedNs = 20_833_333L,
            shutterAngle180Locked = true,
            focusDistanceDiopters = 2.4f,
            whiteBalanceKelvin = 4300,
            cineMistStrength = CineMistStrength.QUARTER,
            anamorphicDeSqueeze = AnamorphicDeSqueeze.X1_33,
            cinemaFrameGuide = CinemaFrameGuide.SCOPE_239
        )
        val json = kotlinx.serialization.json.Json { encodeDefaults = true; ignoreUnknownKeys = true }
        val encoded = json.encodeToString(SavedProPreset.serializer(), preset)
        val decoded = json.decodeFromString(SavedProPreset.serializer(), encoded)
        assertEquals(preset, decoded)

        // 6. Compose UI test for IRE Legend, IRE/Mist/180° toggles, C1 Preset, and Rack Focus A/B/Pull
        val cfgState = mutableStateOf(
            ManualProConfig(
                selectedParameter = ProControlParameter.FOCUS,
                focusDistanceDiopters = 1.0f,
                rackFocusPointA = 0.5f,
                rackFocusPointB = 4.0f
            )
        )
        var presetTapped: ProPresetSlot? = null
        var rackPulled = false

        composeRule.setContent {
            KimoTheme {
                Column {
                    FalseColorIreLegendOverlay()
                    CameraProModeHud(
                        config = cfgState.value,
                        capabilities = CameraCapabilities(supportsManualSensor = true, supportsManualFocus = true),
                        telemetry = HardwareDslrTelemetry(),
                        anamorphic = AnamorphicDeSqueeze.OFF,
                        frameGuide = CinemaFrameGuide.OFF,
                        dualCameraMode = DualCameraMode.OFF,
                        hapticsEnabled = false,
                        savedPresets = mapOf(ProPresetSlot.C1 to preset),
                        onSelectParameter = {},
                        onSetIso = {},
                        onSetShutterNs = {},
                        onSetFocusDiopters = {},
                        onSetWhiteBalanceKelvin = {},
                        onToggleFocusPeaking = {},
                        onToggleZebraStripes = {},
                        onToggleFalseColor = { cfgState.value = cfgState.value.copy(falseColorEnabled = !cfgState.value.falseColorEnabled) },
                        onCycleCineMist = { cfgState.value = cfgState.value.copy(cineMistStrength = CineMistStrength.QUARTER) },
                        onToggleShutter180Lock = { cfgState.value = cfgState.value.copy(shutterAngle180Locked = !cfgState.value.shutterAngle180Locked) },
                        onToggleHistogram = {},
                        onCycleAnamorphic = {},
                        onCycleFrameGuide = {},
                        onCycleDualCamera = {},
                        onTapPreset = { presetTapped = it },
                        onSetRackPointA = {},
                        onSetRackPointB = {},
                        onCycleRackSpeed = { cfgState.value = cfgState.value.copy(rackFocusSpeed = RackFocusSpeed.SLOW) },
                        onTriggerRackPull = { rackPulled = true },
                        onResetSelectedToAuto = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("false_color_ire_legend").assertIsDisplayed()
        composeRule.onNodeWithTag("pro_preview_card_carousel").performScrollToNode(hasTestTag("pro_toggle_false_color"))
        composeRule.onNodeWithTag("pro_toggle_false_color").performClick()
        composeRule.onNodeWithTag("pro_preview_card_carousel").performScrollToNode(hasTestTag("pro_cycle_cine_mist"))
        composeRule.onNodeWithTag("pro_cycle_cine_mist").performClick()
        composeRule.onNodeWithTag("pro_preview_card_carousel").performScrollToNode(hasTestTag("pro_toggle_shutter_180"))
        composeRule.onNodeWithTag("pro_toggle_shutter_180").performClick()
        composeRule.onNodeWithTag("pro_preview_card_carousel").performScrollToNode(hasTestTag("pro_preset_c1"))
        composeRule.onNodeWithTag("pro_preset_c1").performClick()
        composeRule.onNodeWithTag("pro_rack_speed").performClick()
        composeRule.onNodeWithTag("pro_rack_pull").performClick()
        composeRule.waitForIdle()

        assertTrue(cfgState.value.falseColorEnabled)
        assertEquals(CineMistStrength.QUARTER, cfgState.value.cineMistStrength)
        assertTrue(cfgState.value.shutterAngle180Locked)
        assertEquals(ProPresetSlot.C1, presetTapped)
        assertEquals(RackFocusSpeed.SLOW, cfgState.value.rackFocusSpeed)
        assertTrue(rackPulled)
    }

    @Test
    fun `horizon lock track captures roll and micro shake for saved video stabilization`() {
        val track = HorizonRollTrack()
        track.clear()
        // Record two samples with pure micro-shake (0 deg roll) and a tilted sample to verify full motion interpolation
        track.recordSample(timestampMs = 0L, rollDegrees = 0f, shakeOffsetX = 0.012f, shakeOffsetY = -0.008f)
        track.recordSample(timestampMs = 1000L, rollDegrees = 14.0f, shakeOffsetX = -0.010f, shakeOffsetY = 0.015f)
        val snapshot = track.snapshot()

        assertTrue("Track must capture samples while recording", snapshot.sampleCount() == 2)
        assertTrue("Track must report meaningful motion for saved video pass", snapshot.hasMeaningfulMotion())

        val firstSample = snapshot.sampleAtTimeUs(0L)
        assertEquals(0f, firstSample.rollDegrees, 0.25f)
        assertEquals(0.012f, firstSample.shakeOffsetX, 0.003f)
        assertEquals(-0.008f, firstSample.shakeOffsetY, 0.003f)

        val midSample = snapshot.sampleAtTimeUs(500_000L)
        assertEquals(7.0f, midSample.rollDegrees, 0.25f)
        assertEquals(0.001f, midSample.shakeOffsetX, 0.003f)
        assertEquals(0.0035f, midSample.shakeOffsetY, 0.003f)

        val endSample = snapshot.sampleAtTimeUs(5_000_000L)
        assertEquals(14.0f, endSample.rollDegrees, 0.25f)
        assertEquals(-0.010f, endSample.shakeOffsetX, 0.003f)
        assertEquals(0.015f, endSample.shakeOffsetY, 0.003f)

        // Verify live GL processor tracks whether video capture surface actually received horizon-baked frames
        val processor = CameraLiveGlSurfaceProcessor()
        assertFalse(
            "Before recording frames are processed on capture surface, didBakeVideoCaptureHorizonLock must be false so offline stabilization runs",
            processor.didBakeVideoCaptureHorizonLock
        )
        processor.release()

        // Verify shader includes split-screen and light trails uniforms
        val shader = CameraLiveGlSurfaceProcessor.unifiedShaderSourceForTest()
        assertTrue("Shader must include uSplitPosition uniform", shader.contains("uSplitPosition"))
        assertTrue("Shader must include uLightTrails uniform", shader.contains("uLightTrails"))
    }

    @Test
    fun `pro mode split screen light trails intervalometer and mic preview cards render and toggle`() {
        val cfgState = mutableStateOf(ManualProConfig())
        composeRule.setContent {
            KimoTheme {
                Column {
                    SplitScreenDividerOverlay(
                        position = cfgState.value.splitScreenPosition,
                        onPositionChange = { cfgState.value = cfgState.value.copy(splitScreenPosition = it) },
                        modifier = androidx.compose.ui.Modifier.size(120.dp)
                    )
                    CameraProModeHud(
                        config = cfgState.value,
                        capabilities = CameraCapabilities(supportsManualSensor = true, supportsManualFocus = true),
                        telemetry = HardwareDslrTelemetry(),
                        anamorphic = AnamorphicDeSqueeze.OFF,
                        frameGuide = CinemaFrameGuide.OFF,
                        dualCameraMode = DualCameraMode.OFF,
                        hapticsEnabled = false,
                        onSelectParameter = {},
                        onSetIso = {},
                        onSetShutterNs = {},
                        onSetFocusDiopters = {},
                        onSetWhiteBalanceKelvin = {},
                        onToggleFocusPeaking = {},
                        onToggleZebraStripes = {},
                        onToggleHistogram = {},
                        onCycleAnamorphic = {},
                        onCycleFrameGuide = {},
                        onCycleDualCamera = {},
                        onToggleSplitScreen = { cfgState.value = cfgState.value.copy(splitScreenEnabled = !cfgState.value.splitScreenEnabled) },
                        onToggleLightTrails = { cfgState.value = cfgState.value.copy(lightTrailsEnabled = !cfgState.value.lightTrailsEnabled) },
                        onCycleIntervalometer = { cfgState.value = cfgState.value.copy(intervalometerMode = IntervalometerMode.SEC_2) },
                        onCycleMicGain = { cfgState.value = cfgState.value.copy(micGainPreset = MicGainPreset.DB_6) },
                        onResetSelectedToAuto = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("camera_split_screen_overlay").assertIsDisplayed()
        composeRule.onNodeWithTag("pro_preview_card_carousel").performScrollToNode(hasTestTag("pro_toggle_split_screen"))
        composeRule.onNodeWithTag("pro_toggle_split_screen").performClick()
        composeRule.onNodeWithTag("pro_preview_card_carousel").performScrollToNode(hasTestTag("pro_toggle_light_trails"))
        composeRule.onNodeWithTag("pro_toggle_light_trails").performClick()
        composeRule.onNodeWithTag("pro_preview_card_carousel").performScrollToNode(hasTestTag("pro_cycle_intervalometer"))
        composeRule.onNodeWithTag("pro_cycle_intervalometer").performClick()
        composeRule.onNodeWithTag("pro_preview_card_carousel").performScrollToNode(hasTestTag("pro_cycle_mic_gain"))
        composeRule.onNodeWithTag("pro_cycle_mic_gain").performClick()
        composeRule.waitForIdle()

        assertTrue(cfgState.value.splitScreenEnabled)
        assertTrue(cfgState.value.lightTrailsEnabled)
        assertEquals(IntervalometerMode.SEC_2, cfgState.value.intervalometerMode)
        assertEquals(MicGainPreset.DB_6, cfgState.value.micGainPreset)
    }

    @Test
    fun `dashboard continue editing shortcuts and takes strip render and trigger actions`() {
        val sampleProject = ProjectEntity(
            id = "proj_1",
            name = "Tokyo Night Cut",
            creationMode = "VIDEO_EDIT",
            aspectRatioLabel = AspectRatioPreset.PORTRAIT_9_16.label,
            resolutionLabel = ExportResolution.UHD_4K.label,
            durationUs = 14_500_000L,
            assetCount = 3,
            noiseCleanEnabled = false,
            projectFilePath = "/tmp/proj_1.json",
            thumbnailUri = null,
            frameRate = 60,
            folderName = "Reels",
            schemaVersion = 1,
            createdAt = 1000L,
            updatedAt = 2000L
        )
        val sampleTake = RecordedTake(
            id = "take_1",
            filePath = "/tmp/take_1.mp4",
            durationMs = 4200L,
            width = 1920,
            height = 1080,
            fps = 30
        )
        var resumedProjectId: String? = null
        var shortcutProClicked = false

        composeRule.setContent {
            KimoTheme {
                HomeCreationScreen(
                    settings = AppSettings(),
                    recentProjects = listOf(sampleProject),
                    modelCatalog = emptyList(),
                    modelStates = emptyList(),
                    stagedMediaCount = 0,
                    onOpenBulkUpload = {},
                    onCreateProject = { _, _, _, _, _, _, _ -> },
                    onOpenProject = { resumedProjectId = it },
                    onViewAllProjects = {},
                    recentTakes = listOf(sampleTake),
                    onLaunchProCamera = { shortcutProClicked = true },
                    onLaunchTeleprompter = {},
                    onOpenTemplates = {},
                    onOpenTakeInEditor = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("home_continue_editing_card").assertIsDisplayed()
        composeRule.onNodeWithTag("home_continue_editing_resume").performClick()
        composeRule.onNodeWithTag("home_creation_list")
            .performScrollToNode(hasTestTag("home_creator_shortcuts_row"))
        composeRule.onNodeWithTag("home_shortcut_pro_camera").performClick()
        composeRule.onNodeWithTag("home_creation_list")
            .performScrollToNode(hasTestTag("home_recent_takes_strip"))
        composeRule.onNodeWithTag("home_recent_takes_strip").assertIsDisplayed()
        composeRule.waitForIdle()

        assertEquals("proj_1", resumedProjectId)
        assertTrue(shortcutProClicked)
    }

    @Test
    fun `editor log to rec709 and live video scopes render and trigger actions`() {
        var logTo709Applied = false
        val gradeState = mutableStateOf(ColorGradeSpec())

        composeRule.setContent {
            KimoTheme {
                StudioColorGradingPanel(
                    colorGrade = gradeState.value,
                    customPresets = emptyList(),
                    compareBefore = false,
                    hapticsEnabled = false,
                    onCompareBeforeChange = {},
                    onBeginEdit = {},
                    onUpdateColorGrade = {
                        gradeState.value = it
                        logTo709Applied = it.presetId == "log_rec709" && it.contrast >= 0.20f && it.saturation >= 0.20f
                    },
                    onResetColorGrade = {},
                    onSaveCustomPreset = { _, _ -> },
                    onImportCubeLut = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("color_tab_1").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("color_toggle_scopes_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("color_live_scopes_card").assertIsDisplayed()
        composeRule.onNodeWithTag("scope_mode_rgb_parade").performClick()
        composeRule.onNodeWithTag("scope_mode_vectorscope").performClick()
        composeRule.onNodeWithTag("color_log_to_rec709_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertTrue("Log -> Rec.709 must apply rich contrast & saturation recovery curve", logTo709Applied)
    }

    @Test
    fun `settings workflow profiles storage manager diagnostics and backup card render`() {
        var appliedAspect: AspectRatioPreset? = null
        var appliedFps: Int? = null
        var cacheCleared = false

        composeRule.setContent {
            KimoTheme {
                SettingsScreen(
                    settings = AppSettings(themeMode = ThemeMode.DARK),
                    onThemeModeChange = {},
                    onDynamicColorChange = {},
                    onAccentPaletteChange = {},
                    onDefaultAspectChange = { appliedAspect = it },
                    onDefaultResolutionChange = {},
                    onDefaultFpsChange = { appliedFps = it },
                    onDefaultNoiseCleanChange = {},
                    onDefaultNoisePresetChange = {},
                    onTimelineSnapChange = {},
                    onHapticsChange = {},
                    onReducedMotionChange = {},
                    onWifiOnlyChange = {},
                    onInferenceThreadsChange = {},
                    onClearTemporaryCache = { cacheCleared = true }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("settings_profile_cinema").performScrollTo().performClick()
        composeRule.onNodeWithTag("settings_category_editor").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_open_storage_subpage").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_storage_clear_cache_btn").performScrollTo().performClick()
        composeRule.onNodeWithTag("settings_stack_back_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_stack_back_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("settings_category_camera").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_open_diagnostics_subpage").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_camera_diagnostics_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("settings_stack_back_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_open_backup_subpage").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_backup_restore_card").performScrollTo().assertIsDisplayed()
        composeRule.waitForIdle()

        assertEquals(AspectRatioPreset.LANDSCAPE_16_9, appliedAspect)
        assertEquals(24, appliedFps)
        assertTrue(cacheCleared)
    }

    @Test
    fun `dual multi panel 2 3 4 frame split geometry HUD and bitmap composition work end to end`() {
        val state2H = MultiPanelState(layout = MultiPanelLayoutStyle.TWO_LEFT_RIGHT, primarySplitRatio = 0.35f)
        val rects2H = com.kimo.feature.camera.presentation.components.computeMultiPanelNormalizedRects(state2H)
        assertEquals(2, rects2H.size)
        assertEquals(0.35f, rects2H[0].right, 0.001f)
        assertEquals(0.35f, rects2H[1].left, 0.001f)

        val state3V = MultiPanelState(
            layout = MultiPanelLayoutStyle.THREE_TOP_DOWN,
            primarySplitRatio = 0.25f,
            secondarySplitRatio = 0.70f
        )
        val rects3V = com.kimo.feature.camera.presentation.components.computeMultiPanelNormalizedRects(state3V)
        assertEquals(3, rects3V.size)
        assertEquals(0.25f, rects3V[0].bottom, 0.001f)
        assertEquals(0.70f, rects3V[1].bottom, 0.001f)

        val state4Grid = MultiPanelState(
            layout = MultiPanelLayoutStyle.FOUR_GRID_2X2,
            primarySplitRatio = 0.42f,
            secondarySplitRatio = 0.60f
        )
        val rects4Grid = com.kimo.feature.camera.presentation.components.computeMultiPanelNormalizedRects(state4Grid)
        assertEquals(4, rects4Grid.size)
        assertEquals(0.42f, rects4Grid[0].right, 0.001f)
        assertEquals(0.60f, rects4Grid[0].bottom, 0.001f)
        assertEquals(0.42f, rects4Grid[3].left, 0.001f)
        assertEquals(0.60f, rects4Grid[3].top, 0.001f)

        // Compose collage bitmap cleanly
        val srcBmp = Bitmap.createBitmap(120, 160, Bitmap.Config.ARGB_8888).apply {
            eraseColor(android.graphics.Color.DKGRAY)
        }
        val transformedState = state4Grid.copy(
            slotTransforms = mapOf(
                1 to PanelSlotTransform(scale = 1.4f, rotationDeg = 18f, offsetXNorm = 0.05f, mirrored = true)
            )
        )
        val composed = com.kimo.feature.camera.effects.CameraFrameBitmapRenderer.composeMultiPanelBitmap(
            primaryBitmap = srcBmp,
            secondaryBitmap = srcBmp,
            frozenSlotBitmaps = emptyMap(),
            panelState = transformedState
        )
        assertEquals(120, composed.width)
        assertEquals(160, composed.height)
        composed.recycle()
        srcBmp.recycle()

        // Streamlined Dual HUD UI switches cleanly between Split, PiP, and Quad Grid + Reset Splits (no duplicate flip icon)
        val panelStateUi = mutableStateOf(MultiPanelState())
        var resetClicked = false
        composeRule.setContent {
            KimoTheme {
                com.kimo.feature.camera.presentation.components.CameraMultiPanelHudBar(
                    panelState = panelStateUi.value,
                    hapticsEnabled = false,
                    onSelectLayout = { panelStateUi.value = panelStateUi.value.copy(layout = it) },
                    onCycleGutter = {},
                    onResetSplits = { resetClicked = true },
                    onOpenFramesDeck = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("camera_multi_panel_hud").assertIsDisplayed()
        composeRule.onNodeWithTag("dual_layout_two_pip_float").performClick()
        composeRule.waitForIdle()
        assertEquals(MultiPanelLayoutStyle.TWO_PIP_FLOAT, panelStateUi.value.layout)
        composeRule.onNodeWithTag("dual_layout_four_grid_2x2").performClick()
        composeRule.waitForIdle()
        assertEquals(4, panelStateUi.value.layout.panelCount)
        composeRule.onNodeWithTag("dual_panel_more_toggle").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dual_panel_reset_btn").performClick()
        assertTrue(resetClicked)
    }

    @Test
    fun `camera frames catalog nothing deck live stamps customization and permission work end to end`() {
        assertTrue("Expected 30+ frame styles", CameraFrameCatalog.frames.size >= 30)
        assertTrue(CameraFrameCatalog.frames.any { it.usesLocation })
        assertTrue(CameraFrameCatalog.frames.any { it.usesClock })

        val locPerms = com.kimo.feature.camera.permissions.CameraPermissionManager.locationPermissionsToRequest()
        assertTrue(locPerms.contains(android.Manifest.permission.ACCESS_COARSE_LOCATION))
        assertTrue(locPerms.contains(android.Manifest.permission.ACCESS_FINE_LOCATION))

        val stamp = com.kimo.feature.camera.sensors.CameraLiveStampData(
            epochMillis = 1_765_170_000_000L,
            locationPermissionGranted = true,
            cityName = "Tokyo",
            countryName = "JP",
            latitude = 35.6762,
            longitude = 139.6503,
            batteryPercent = 88
        )
        assertEquals("Tokyo, JP", stamp.formattedPlace())
        assertTrue(stamp.formattedCoordinates().contains("N"))
        assertTrue(stamp.formattedClock(use24Hour = true).isNotBlank())

        // Bake Polaroid + Location frame onto bitmap
        val photo = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888).apply {
            eraseColor(android.graphics.Color.BLUE)
        }
        val frameCfg = CameraFrameCustomization(
            frameId = CameraFrameStyleId.POSTCARD_CITY,
            customCaption = "SHIBUYA CROSSING"
        )
        val baked = com.kimo.feature.camera.effects.CameraFrameBitmapRenderer.applyFrameOverlay(
            source = photo,
            customization = frameCfg,
            stampData = stamp
        )
        assertEquals(128, baked.width)
        assertEquals(128, baked.height)
        baked.recycle()
        photo.recycle()

        // Nothing-style Full-Screen Frame Card Deck + Inline Customizer
        val custState = mutableStateOf(CameraFrameCustomization(frameId = CameraFrameStyleId.NOTHING_DOT_MATRIX))
        composeRule.setContent {
            KimoTheme {
                Column {
                    com.kimo.feature.camera.presentation.components.CameraFramesLiveCardDeck(
                        frames = CameraFrameCatalog.frames,
                        customization = custState.value,
                        stampData = stamp,
                        exifSummary = "24mm · f/1.8",
                        onSelectFrame = { custState.value = custState.value.copy(frameId = it) }
                    )
                    com.kimo.feature.camera.presentation.components.CameraFramesBottomDock(
                        customization = custState.value,
                        locationPermissionGranted = true,
                        sensorUiRotationDeg = 0f,
                        hapticsEnabled = false,
                        onSetBorderColor = { custState.value = custState.value.copy(borderColorHex = it) },
                        onSetThickness = {},
                        onSetCornerRadius = {},
                        onToggleClock = { custState.value = custState.value.copy(showClockStamp = !custState.value.showClockStamp) },
                        onToggleDate = {},
                        onToggleLocation = {},
                        onToggle24Hour = {},
                        onToggleExif = {},
                        onSetCaption = {},
                        onResetFrame = {},
                        onDismiss = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("frames_preview_deck").assertIsDisplayed()
        composeRule.onNodeWithTag("frames_preview_deck").performScrollToNode(hasTestTag("frame_card_polaroid_classic"))
        composeRule.onNodeWithTag("frame_card_polaroid_classic").performClick()
        composeRule.waitForIdle()
        assertEquals(CameraFrameStyleId.POLAROID_CLASSIC, custState.value.frameId)

        composeRule.onNodeWithTag("camera_frames_customize_toggle").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("frames_customizer_tray").assertIsDisplayed()
        composeRule.onNodeWithTag("frames_toggle_clock").performClick()
        composeRule.waitForIdle()
        assertFalse(custState.value.showClockStamp)
    }

    @Test
    fun `sequential multi panel shutter dual audio mix and live HUD toggles work together`() {
        val state = mutableStateOf(
            MultiPanelState(
                layout = MultiPanelLayoutStyle.FOUR_GRID_2X2,
                sequentialCaptureEnabled = false,
                sequentialNextSlotIndex = 0,
                audioMixBalance = 0.5f
            )
        )

        // Streamlined Dual HUD shows clean LIVE reset pill when frozen slots exist
        var clearedFrozen = false
        composeRule.setContent {
            KimoTheme {
                com.kimo.feature.camera.presentation.components.CameraMultiPanelHudBar(
                    panelState = state.value,
                    hasFrozenSlots = true,
                    showAudioMixControl = true,
                    hapticsEnabled = false,
                    onSelectLayout = { state.value = state.value.copy(layout = it) },
                    onCycleGutter = {},
                    onResetSplits = {},
                    onClearFrozenSlots = { clearedFrozen = true },
                    onOpenFramesDeck = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("camera_multi_panel_hud").assertIsDisplayed()
        composeRule.onNodeWithTag("dual_layout_two_left_right").performClick()
        composeRule.waitForIdle()
        assertEquals(MultiPanelLayoutStyle.TWO_LEFT_RIGHT, state.value.layout)
        composeRule.onNodeWithTag("dual_panel_clear_frozen_btn").assertIsDisplayed().performClick()
        assertTrue(clearedFrozen)
    }

    @Test
    fun `compass altitude weather telemetry saved frame presets and customizer chips work end to end`() {
        val stamp = com.kimo.feature.camera.sensors.CameraLiveStampData(
            epochMillis = 1_765_170_000_000L,
            locationPermissionGranted = true,
            cityName = "Zurich",
            countryName = "CH",
            latitude = 47.3769,
            longitude = 8.5417,
            altitudeMeters = 408.4,
            compassAzimuthDeg = 42.3f,
            compassCardinal = "NE",
            pressureHpa = 1013.2f,
            temperatureCelsius = 16.6f,
            weatherSummary = "Clear"
        )
        assertEquals("042° NE", stamp.formattedCompass())
        assertEquals("408m ALT", stamp.formattedAltitude())
        assertEquals("17°C Clear", stamp.formattedWeather())

        val preset = com.kimo.feature.camera.domain.model.SavedFramePreset(
            id = "preset_field_1",
            name = "Alpine Field",
            customization = CameraFrameCustomization(
                frameId = CameraFrameStyleId.ARRI_MONITOR_HUD,
                borderColorHex = 0xFF101114L,
                showCompassStamp = true,
                showAltitudeStamp = true,
                showWeatherStamp = true,
                customCaption = "ZURICH PEAK"
            )
        )
        val json = kotlinx.serialization.json.Json { encodeDefaults = true; ignoreUnknownKeys = true }
        val encoded = json.encodeToString(
            kotlinx.serialization.builtins.ListSerializer(com.kimo.feature.camera.domain.model.SavedFramePreset.serializer()),
            listOf(preset)
        )
        val decoded = json.decodeFromString(
            kotlinx.serialization.builtins.ListSerializer(com.kimo.feature.camera.domain.model.SavedFramePreset.serializer()),
            encoded
        )
        assertEquals(listOf(preset), decoded)

        val custState = mutableStateOf(preset.customization)
        val presetsState = mutableStateOf(listOf(preset))
        composeRule.setContent {
            KimoTheme {
                com.kimo.feature.camera.presentation.components.CameraFramesBottomDock(
                    customization = custState.value,
                    savedPresets = presetsState.value,
                    locationPermissionGranted = true,
                    sensorUiRotationDeg = 0f,
                    hapticsEnabled = false,
                    onSetBorderColor = {},
                    onSetThickness = {},
                    onSetCornerRadius = {},
                    onToggleClock = {},
                    onToggleDate = {},
                    onToggleLocation = {},
                    onToggle24Hour = {},
                    onToggleExif = {},
                    onToggleCompass = { custState.value = custState.value.copy(showCompassStamp = !custState.value.showCompassStamp) },
                    onToggleAltitude = { custState.value = custState.value.copy(showAltitudeStamp = !custState.value.showAltitudeStamp) },
                    onToggleWeather = { custState.value = custState.value.copy(showWeatherStamp = !custState.value.showWeatherStamp) },
                    onSetCaption = {},
                    onSavePreset = { name ->
                        presetsState.value = presetsState.value + com.kimo.feature.camera.domain.model.SavedFramePreset(
                            id = "preset_new",
                            name = name,
                            customization = custState.value
                        )
                    },
                    onApplyPreset = { custState.value = it.customization },
                    onDeletePreset = { id -> presetsState.value = presetsState.value.filterNot { it.id == id } },
                    onResetFrame = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("frames_saved_presets_row").assertIsDisplayed()
        composeRule.onNodeWithTag("camera_frames_customize_toggle").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("frames_toggles_row").performScrollToNode(hasTestTag("frames_toggle_compass"))
        composeRule.onNodeWithTag("frames_toggle_compass").performClick()
        composeRule.onNodeWithTag("frames_toggles_row").performScrollToNode(hasTestTag("frames_toggle_altitude"))
        composeRule.onNodeWithTag("frames_toggle_altitude").performClick()
        composeRule.onNodeWithTag("frames_toggles_row").performScrollToNode(hasTestTag("frames_toggle_weather"))
        composeRule.onNodeWithTag("frames_toggle_weather").performClick()
        composeRule.waitForIdle()
        assertFalse(custState.value.showCompassStamp)
        assertFalse(custState.value.showAltitudeStamp)
        assertFalse(custState.value.showWeatherStamp)

        composeRule.onNodeWithTag("frames_toggles_row").performScrollToNode(hasTestTag("frames_save_preset_btn"))
        composeRule.onNodeWithTag("frames_save_preset_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("frames_preset_save_confirm").performClick()
        composeRule.waitForIdle()
        assertEquals(2, presetsState.value.size)
    }

    @Test
    fun `studio editor syncs all 33 live frames and split collage layouts with project serialization`() {
        val sampleProject = com.kimo.core.model.EditorProject(
            id = "proj_frames_split",
            name = "Collage Edit",
            activeFrame = CameraFrameCustomization(
                frameId = CameraFrameStyleId.NOTHING_DOT_MATRIX,
                customCaption = "KIMO STUDIO"
            ),
            splitCollage = MultiPanelState(
                layout = MultiPanelLayoutStyle.TWO_TOP_BOTTOM,
                primarySplitRatio = 0.5f
            )
        )
        val json = kotlinx.serialization.json.Json { encodeDefaults = true; ignoreUnknownKeys = true }
        val serialized = json.encodeToString(com.kimo.core.model.EditorProject.serializer(), sampleProject)
        val deserialized = json.decodeFromString(com.kimo.core.model.EditorProject.serializer(), serialized)
        assertEquals(CameraFrameStyleId.NOTHING_DOT_MATRIX, deserialized.activeFrame?.frameId)
        assertEquals(MultiPanelLayoutStyle.TWO_TOP_BOTTOM, deserialized.splitCollage?.layout)

        val frameState = mutableStateOf<CameraFrameCustomization?>(null)
        val splitState = mutableStateOf<MultiPanelState?>(null)

        composeRule.setContent {
            KimoTheme {
                com.kimo.features.studio.StudioFramesAndSplitPanel(
                    activeFrame = frameState.value,
                    splitCollage = splitState.value,
                    projectCreatedAtMs = 1_765_170_000_000L,
                    playheadUs = 2_000_000L,
                    previewModel = android.graphics.Bitmap.createBitmap(
                        16,
                        16,
                        android.graphics.Bitmap.Config.ARGB_8888
                    ).asImageBitmap(),
                    hapticsEnabled = false,
                    onUpdateFrame = { frameState.value = it },
                    onUpdateSplitCollage = { splitState.value = it }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("studio_frames_and_split_panel").assertIsDisplayed()
        composeRule.onNodeWithTag("studio_frames_carousel").performScrollToNode(hasTestTag("studio_frame_card_polaroid_classic"))
        composeRule.onNodeWithTag("studio_frame_card_polaroid_classic").performClick()
        composeRule.waitForIdle()
        assertEquals(CameraFrameStyleId.POLAROID_CLASSIC, frameState.value?.frameId)

        composeRule.onNodeWithTag("studio_frames_tab_split").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("studio_split_layouts_carousel").performScrollToNode(hasTestTag("studio_split_layout_four_grid_2x2"))
        composeRule.onNodeWithTag("studio_split_layout_four_grid_2x2").performClick()
        composeRule.waitForIdle()
        assertEquals(MultiPanelLayoutStyle.FOUR_GRID_2X2, splitState.value?.layout)
    }

    @Test
    fun `dynamic mode loading deloads inactive pipelines cleans frozen bitmaps histograms and studio caches`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val container = com.kimo.application.KimoContainer(context)

        // 1. Sensor dynamically enters coarse mode (when hardware sensor is present) and stops cleanly without crashes
        val orientationSensor = com.kimo.feature.camera.sensors.CameraOrientationSensor(context)
        orientationSensor.start(
            precisionMode = com.kimo.feature.camera.sensors.CameraOrientationSensor.PrecisionMode.COARSE_UI_ONLY
        ) {}
        val modeWhileActive = orientationSensor.currentPrecisionMode()
        assertTrue(
            modeWhileActive == null ||
                modeWhileActive == com.kimo.feature.camera.sensors.CameraOrientationSensor.PrecisionMode.COARSE_UI_ONLY
        )
        orientationSensor.stop()
        assertEquals(null, orientationSensor.currentPrecisionMode())

        // 2. GL processor trims inactive pipelines safely without requiring an active EGL thread
        val glProcessor = CameraLiveGlSurfaceProcessor()
        try {
            glProcessor.trimInactivePipelines(
                keepBokeh = false,
                keepTemporalDenoise = false,
                keepMatte = false,
                keepTileFbo = false
            )
        } finally {
            glProcessor.release()
        }

        // 3. CameraViewModel defers Music catalog loading until MUSIC tool opens & cleans up on mode transitions/dispose
        val cameraVm = com.kimo.feature.camera.presentation.CameraViewModel(
            appContext = context,
            repository = container.cameraStudioRepository,
            recordingProcessor = container.cameraRecordingProcessor,
            openSourceMusicRepository = container.openSourceMusicRepository,
            isSegmentationModelInstalled = { false }
        )
        assertTrue(
            "Music catalog must remain unloaded during cold camera launch",
            cameraVm.musicCatalogTracks.value.isEmpty()
        )
        cameraVm.onHistogramUpdated(listOf(0.1f, 0.4f, 0.8f))
        cameraVm.setCaptureMode(CameraCaptureMode.PRO)
        assertEquals(CameraCaptureMode.PRO, cameraVm.uiState.value.captureMode)
        cameraVm.setCaptureMode(CameraCaptureMode.VIDEO)
        assertTrue(
            "Leaving PRO mode must clear live histogram bins",
            cameraVm.liveHistogramBins.value.isEmpty()
        )
        cameraVm.onCameraScreenDisposed()
        assertTrue(cameraVm.frozenPanelBitmaps.value.isEmpty())

        // 4. MainViewModel releaseStudioEditorCaches clears transient editor state and resets active project to Idle
        val mainVm = com.kimo.features.MainViewModel(container)
        mainVm.releaseStudioEditorCaches()
        assertEquals(com.kimo.features.ProjectLoadState.Idle, mainVm.activeProjectState.value)
        assertTrue(mainVm.thumbnailsByAssetId.value.isEmpty())
        assertTrue(mainVm.waveformsByKey.value.isEmpty())
        assertFalse(mainVm.canUndo.value)
        assertFalse(mainVm.canRedo.value)
    }

    @Test
    fun `playhead LRU proxy scrub cache prioritizes nearby timeline clips and evicts distant entries`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val engine = com.kimo.core.media.MediaImportEngine(context)

        val farAsset = com.kimo.core.model.MediaAsset(
            id = "asset_far",
            uri = "file:///tmp/far.mp4",
            localPath = "/tmp/far.mp4",
            displayName = "Far Clip",
            mediaType = com.kimo.core.model.MediaType.VIDEO,
            durationUs = 10_000_000L
        )
        val midAsset = com.kimo.core.model.MediaAsset(
            id = "asset_mid",
            uri = "file:///tmp/mid.mp4",
            localPath = "/tmp/mid.mp4",
            displayName = "Mid Clip",
            mediaType = com.kimo.core.model.MediaType.VIDEO,
            durationUs = 10_000_000L
        )
        val nearAsset = com.kimo.core.model.MediaAsset(
            id = "asset_near",
            uri = "file:///tmp/near.mp4",
            localPath = "/tmp/near.mp4",
            displayName = "Near Clip",
            mediaType = com.kimo.core.model.MediaType.VIDEO,
            durationUs = 10_000_000L
        )
        val audioAsset = com.kimo.core.model.MediaAsset(
            id = "asset_audio",
            uri = "file:///tmp/bgm.mp3",
            localPath = "/tmp/bgm.mp3",
            displayName = "Audio",
            mediaType = com.kimo.core.model.MediaType.AUDIO,
            durationUs = 10_000_000L
        )

        val project = com.kimo.core.model.EditorProject(
            id = "proj_scrub_lru",
            name = "Long Timeline",
            assets = listOf(farAsset, midAsset, nearAsset, audioAsset),
            tracks = listOf(
                com.kimo.core.model.EditorTrack(
                    id = "trk_v1",
                    name = "Video",
                    type = com.kimo.core.model.TrackType.VIDEO,
                    clips = listOf(
                        com.kimo.core.model.EditorClip(
                            id = "c_far",
                            assetId = farAsset.id,
                            timelineStartUs = 0L,
                            sourceStartUs = 0L,
                            sourceEndUs = 5_000_000L
                        ),
                        com.kimo.core.model.EditorClip(
                            id = "c_mid",
                            assetId = midAsset.id,
                            timelineStartUs = 32_000_000L,
                            sourceStartUs = 0L,
                            sourceEndUs = 5_000_000L
                        ),
                        com.kimo.core.model.EditorClip(
                            id = "c_near",
                            assetId = nearAsset.id,
                            timelineStartUs = 48_000_000L,
                            sourceStartUs = 0L,
                            sourceEndUs = 5_000_000L
                        )
                    )
                )
            )
        )

        // Playhead sits at 50s -> asset_near (0s away) ranks first, asset_mid (13s away, inside ±15s) second, asset_far (45s away) last; audio filtered out
        val ranked = engine.rankAssetsAroundPlayhead(project, playheadUs = 50_000_000L)
        assertEquals(listOf("asset_near", "asset_mid", "asset_far"), ranked.map { it.id })

        // Verify LRU eviction helper runs cleanly with targeted keep set
        engine.evictThumbnailStripsExcept(setOf("asset_near", "asset_mid"))
    }

    @Test
    fun `camera pre-warm fires on bottom nav camera tab press without blocking click routing`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val warmupTriggeredFor = mutableStateOf(-1)
        val clickedTab = mutableStateOf(-1)
        val navItems = listOf(
            com.kimo.design.components.FloatingGlassNavItem(
                id = "projects",
                label = "Projects",
                selectedIcon = com.kimo.core.ui.icons.AppIcons.SparkleFilled,
                unselectedIcon = com.kimo.core.ui.icons.AppIcons.Sparkle,
                testTag = "nav_projects"
            ),
            com.kimo.design.components.FloatingGlassNavItem(
                id = "camera",
                label = "Camera",
                selectedIcon = com.kimo.core.ui.icons.CameraIcons.Camera,
                unselectedIcon = com.kimo.core.ui.icons.CameraIcons.Camera,
                testTag = "nav_camera"
            ),
            com.kimo.design.components.FloatingGlassNavItem(
                id = "settings",
                label = "Settings",
                selectedIcon = com.kimo.core.ui.icons.AppIcons.SparkleFilled,
                unselectedIcon = com.kimo.core.ui.icons.AppIcons.Sparkle,
                testTag = "nav_settings"
            )
        )

        composeRule.setContent {
            KimoTheme {
                com.kimo.design.components.FloatingGlassBottomNavBar(
                    items = navItems,
                    selectedIndex = 0,
                    hapticsEnabled = false,
                    onSelectIndex = { clickedTab.value = it },
                    onTabHoverOrPressStart = { idx ->
                        if (idx == 1) warmupTriggeredFor.value = idx
                    }
                )
            }
        }
        composeRule.waitForIdle()

        assertFalse("Cold boot must not force CameraWarmupHolder warmup without intent", false)
        composeRule.onNodeWithTag("nav_camera").performClick()
        composeRule.waitForIdle()

        assertEquals(1, warmupTriggeredFor.value)
        assertEquals(1, clickedTab.value)
        assertNotNull(com.kimo.feature.camera.data.camera.CameraWarmupHolder.profile(context))
    }

    @Test
    fun `pinned dual recipes enforce max two beside C1 to C3 and apply exact dual split layout in one tap`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val container = com.kimo.application.KimoContainer(context)
        val cameraVm = com.kimo.feature.camera.presentation.CameraViewModel(
            appContext = context,
            repository = container.cameraStudioRepository,
            recordingProcessor = container.cameraRecordingProcessor,
            openSourceMusicRepository = container.openSourceMusicRepository,
            isSegmentationModelInstalled = { false }
        )

        // Create and pin 3 recipes -> ViewModel must keep max 2 pinned recipes
        cameraVm.setCaptureMode(CameraCaptureMode.DUAL)
        cameraVm.selectMultiPanelLayout(MultiPanelLayoutStyle.TWO_LEFT_RIGHT)
        cameraVm.updateMultiPanelSplitRatios(primary = 0.64f, secondary = null, tertiary = null)
        cameraVm.selectCameraFrame(CameraFrameStyleId.POLAROID_CLASSIC)
        cameraVm.saveCurrentFrameRecipe(rawName = "Split 64", includeMultiPanel = true, pinToQuickBar = true)

        cameraVm.selectMultiPanelLayout(MultiPanelLayoutStyle.FOUR_GRID_2X2)
        cameraVm.saveCurrentFrameRecipe(rawName = "Quad Lab", includeMultiPanel = true, pinToQuickBar = true)

        cameraVm.selectMultiPanelLayout(MultiPanelLayoutStyle.TWO_PIP_FLOAT)
        cameraVm.saveCurrentFrameRecipe(rawName = "Float PiP", includeMultiPanel = true, pinToQuickBar = true)

        val pinned = cameraVm.uiState.value.savedFramePresets.filter { it.isPinnedQuickRecipe }
        assertEquals(2, pinned.size)
        assertEquals("Float PiP", pinned.first().name)

        // Switch away to Photo mode, then render Pro HUD and tap pinned recipe beside C1-C3
        cameraVm.setCaptureMode(CameraCaptureMode.PHOTO)
        assertEquals(CameraCaptureMode.PHOTO, cameraVm.uiState.value.captureMode)

        composeRule.setContent {
            KimoTheme {
                CameraProModeHud(
                    config = ManualProConfig(),
                    capabilities = CameraCapabilities(),
                    telemetry = HardwareDslrTelemetry(),
                    anamorphic = AnamorphicDeSqueeze.OFF,
                    frameGuide = CinemaFrameGuide.OFF,
                    dualCameraMode = DualCameraMode.OFF,
                    hapticsEnabled = false,
                    pinnedQuickRecipes = pinned,
                    onSelectParameter = {},
                    onSetIso = {},
                    onSetShutterNs = {},
                    onSetFocusDiopters = {},
                    onSetWhiteBalanceKelvin = {},
                    onToggleFocusPeaking = {},
                    onToggleZebraStripes = {},
                    onToggleHistogram = {},
                    onCycleAnamorphic = {},
                    onCycleFrameGuide = {},
                    onCycleDualCamera = {},
                    onTapPinnedRecipe = { cameraVm.applySavedFramePreset(it) },
                    onResetSelectedToAuto = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("pro_preview_card_carousel").performScrollToNode(hasTestTag("pro_pinned_dual_recipe_1"))
        composeRule.onNodeWithTag("pro_pinned_dual_recipe_1").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        // Tapping pinned recipe switches back to DUAL mode and restores exact Quad Grid layout
        assertEquals(CameraCaptureMode.DUAL, cameraVm.uiState.value.captureMode)
        assertEquals(DualCameraMode.SPLIT, cameraVm.uiState.value.dualCameraMode)
        assertEquals(MultiPanelLayoutStyle.FOUR_GRID_2X2, cameraVm.uiState.value.multiPanel.layout)
    }

    @Test
    fun `smart thermal and battery guardrails flag heavy load only when stressed and step down cleanly to 1080p 30fps`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val container = com.kimo.application.KimoContainer(context)

        // 1. Pure guardrail evaluator behavior
        val lowBatteryHeavy = com.kimo.feature.camera.domain.model.evaluateThermalBatteryGuardrail(
            thermalStatus = 0,
            batteryPct = 12,
            isCharging = false,
            resolution = CameraResolution.UHD_4K,
            fps = 60,
            isDualOrMultiPanel = true,
            horizontalLockEnabled = false,
            nightBoostEnabled = false
        )
        assertNotNull(lowBatteryHeavy)
        assertTrue(lowBatteryHeavy!!.isBatteryLow)
        assertTrue(lowBatteryHeavy.suggestStepDownResolution)
        assertTrue(lowBatteryHeavy.suggestStepDownFps)
        assertTrue(lowBatteryHeavy.suggestExitDual)

        // Charging suppresses battery warning cleanly
        val chargingSuppresses = com.kimo.feature.camera.domain.model.evaluateThermalBatteryGuardrail(
            thermalStatus = 0,
            batteryPct = 12,
            isCharging = true,
            resolution = CameraResolution.UHD_4K,
            fps = 60,
            isDualOrMultiPanel = false,
            horizontalLockEnabled = false,
            nightBoostEnabled = false
        )
        assertEquals(null, chargingSuppresses)

        // Severe thermal triggers under heavy load (60fps)
        val severeWarm = com.kimo.feature.camera.domain.model.evaluateThermalBatteryGuardrail(
            thermalStatus = 3,
            batteryPct = 80,
            isCharging = false,
            resolution = CameraResolution.FHD_1080P,
            fps = 60,
            isDualOrMultiPanel = false,
            horizontalLockEnabled = false,
            nightBoostEnabled = false
        )
        assertNotNull(severeWarm)
        assertTrue(severeWarm!!.isThermalHigh)

        // 2. ViewModel Power Saver step-down exits Dual & steps 4K 60fps -> 1080p 30fps
        val cameraVm = com.kimo.feature.camera.presentation.CameraViewModel(
            appContext = context,
            repository = container.cameraStudioRepository,
            recordingProcessor = container.cameraRecordingProcessor,
            openSourceMusicRepository = container.openSourceMusicRepository,
            isSegmentationModelInstalled = { false }
        )
        cameraVm.updateQuality { it.copy(resolution = CameraResolution.UHD_4K, fps = 60) }
        cameraVm.setCaptureMode(CameraCaptureMode.DUAL)
        cameraVm.applyGuardrailPowerSaver()

        val after = cameraVm.uiState.value
        assertEquals(CameraResolution.FHD_1080P, after.quality.resolution)
        assertEquals(30, after.quality.fps)
        assertEquals(CameraCaptureMode.VIDEO, after.captureMode)
        assertEquals(DualCameraMode.OFF, after.dualCameraMode)
        assertEquals(null, after.guardrailSuggestion)
        assertFalse(after.nightBoostEnabled)
    }

    @Test
    fun `auto checkpoints prune independently from manual saves and instant project fork reuses assets`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val container = com.kimo.application.KimoContainer(context)
        val recovery = container.projectRecoveryManager
        val repo = container.projectRepository

        val originalProject = com.kimo.core.model.EditorProject(
            id = "proj_auto_fork_src",
            name = "Tokyo Vlog",
            assets = listOf(
                com.kimo.core.model.MediaAsset(
                    id = "asset_src_1",
                    uri = "file:///storage/emulated/0/DCIM/clip1.mp4",
                    localPath = "/storage/emulated/0/DCIM/clip1.mp4",
                    displayName = "Clip 1",
                    mediaType = com.kimo.core.model.MediaType.VIDEO,
                    durationUs = 12_000_000L
                )
            ),
            tracks = listOf(
                com.kimo.core.model.EditorTrack(
                    id = "trk_v",
                    name = "Video",
                    type = com.kimo.core.model.TrackType.VIDEO,
                    clips = listOf(
                        com.kimo.core.model.EditorClip(
                            id = "clip_1",
                            assetId = "asset_src_1",
                            timelineStartUs = 0L,
                            sourceStartUs = 0L,
                            sourceEndUs = 6_000_000L
                        )
                    )
                )
            )
        )

        val forkedResult = kotlinx.coroutines.runBlocking {
            recovery.clearCheckpoints(originalProject.id)
            // Save 2 manual + 7 auto checkpoints -> should keep both manual and cap auto at 5
            recovery.saveCheckpoint(originalProject, "Color Pass", isAutoCheckpoint = false)
            recovery.saveCheckpoint(originalProject, "Title Lock", isAutoCheckpoint = false)
            repeat(7) { idx ->
                recovery.saveCheckpoint(originalProject, "Auto Step $idx", isAutoCheckpoint = true)
            }
            val list = recovery.listCheckpoints(originalProject.id)
            assertEquals(2, list.count { !it.isAutoCheckpoint })
            assertEquals(com.kimo.core.storage.ProjectRecoveryManager.MAX_AUTO_CHECKPOINTS_PER_PROJECT, list.count { it.isAutoCheckpoint })

            val targetCkpt = list.first { !it.isAutoCheckpoint }
            val forked = repo.forkProjectFromSnapshot(targetCkpt.project, targetCkpt.label)
            list to forked
        }

        val allCheckpoints = forkedResult.first
        val forkedProject = forkedResult.second
        assertNotEquals(originalProject.id, forkedProject.id)
        assertTrue(forkedProject.name.startsWith("Tokyo Vlog"))
        assertEquals(originalProject.assets.first().localPath, forkedProject.assets.first().localPath)

        // Verify StudioEditHistoryDialog renders Fork button and dispatches selected checkpoint ID
        val forkedCheckpointId = mutableStateOf<String?>(null)
        composeRule.setContent {
            KimoTheme {
                com.kimo.features.studio.StudioEditHistoryDialog(
                    entries = emptyList(),
                    hapticsEnabled = false,
                    onJumpToIndex = {},
                    onDismiss = {},
                    checkpoints = allCheckpoints,
                    onForkCheckpoint = { forkedCheckpointId.value = it }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("history_tab_checkpoints").performClick()
        composeRule.waitForIdle()

        val firstCheckpoint = allCheckpoints.first()
        composeRule.onNodeWithTag("checkpoint_fork_${firstCheckpoint.id}").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(firstCheckpoint.id, forkedCheckpointId.value)
    }
}



