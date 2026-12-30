package com.kimo

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.kimo.core.database.AppSettings
import com.kimo.core.database.ThemeMode
import com.kimo.core.version.AppChangelog
import com.kimo.design.tokens.KimoTheme
import com.kimo.feature.camera.domain.model.CameraCaptureMode
import com.kimo.feature.camera.domain.model.CameraColorMode
import com.kimo.feature.camera.domain.model.CameraEffectKind
import com.kimo.feature.camera.domain.model.CameraEffectSpec
import com.kimo.feature.camera.domain.model.CameraFilterCatalog
import com.kimo.feature.camera.domain.model.CameraQualityConfig
import com.kimo.feature.camera.domain.model.CameraTool
import com.kimo.feature.camera.domain.model.CameraUiState
import com.kimo.feature.camera.domain.model.GreenScreenConfig
import com.kimo.feature.camera.domain.model.PhotographicStylePadConfig
import com.kimo.feature.camera.domain.model.RecordedTake
import com.kimo.feature.camera.domain.model.RecordingPhase
import com.kimo.feature.camera.domain.model.CameraConflictGuard
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.kimo.feature.camera.domain.model.CameraFrameCatalog
import com.kimo.feature.camera.domain.model.CameraFrameCategory
import com.kimo.feature.camera.domain.model.CameraFrameCustomization
import com.kimo.feature.camera.domain.model.CameraFrameStyleId
import com.kimo.feature.camera.domain.model.CameraLookRecipe
import com.kimo.feature.camera.domain.model.DualCameraMode
import com.kimo.feature.camera.domain.model.StudioPortraitMode
import com.kimo.feature.camera.effects.CameraLiveGlSurfaceProcessor
import com.kimo.feature.camera.presentation.components.CameraFrameChevronPill
import com.kimo.feature.camera.presentation.components.CameraFramesFullScreenCardPicker
import com.kimo.feature.camera.presentation.components.CameraToolRail
import com.kimo.feature.camera.presentation.components.LiveAudioLevelMeterOverlay
import com.kimo.feature.camera.presentation.components.RecordButtonBar
import com.kimo.feature.camera.presentation.components.TopRightGhostSlot
import com.kimo.feature.camera.presentation.components.resolveTopRightGhostSlots
import com.kimo.feature.camera.presentation.components.visibleRailToolsForMode
import com.kimo.feature.camera.presentation.controller.CameraCaptureSettingsController
import com.kimo.feature.camera.sensors.CameraLiveStampData
import com.kimo.features.settings.SettingsScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Release43QualityAndUiUnitTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun cameraConflictGuard_resolvesFilterAndLutMutualExclusion() {
        val base = CameraUiState(
            activeFilterId = CameraFilterCatalog.NONE.id,
            photographicStyle = PhotographicStylePadConfig(tone = 0.3f, color = -0.2f)
        )
        val filterResult = CameraConflictGuard.resolveSelectFilter(
            current = base,
            filterId = "cinematic_warm",
            activeNothingLutSlot = 2
        )
        assertTrue(filterResult.clearNothingLutSlot)
        assertEquals("cinematic_warm", filterResult.nextState.activeFilterId)
        assertFalse(filterResult.bannerMessage.isNullOrBlank())

        val lutResult = CameraConflictGuard.resolveSelectNothingLutSlot(
            current = filterResult.nextState,
            slot = 1
        )
        assertEquals(CameraFilterCatalog.NONE.id, lutResult.nextState.activeFilterId)
        assertEquals(0f, lutResult.nextState.photographicStyle.tone, 0.001f)
        assertEquals(0f, lutResult.nextState.photographicStyle.color, 0.001f)
    }

    @Test
    fun cameraConflictGuard_disablesGreenScreenAndBgBlurAcrossIncompatibleModes() {
        val withGreenScreen = CameraUiState(
            captureMode = CameraCaptureMode.VIDEO,
            greenScreen = GreenScreenConfig(enabled = true)
        )
        val afterBlurEffect = CameraConflictGuard.resolveSelectEffect(
            current = withGreenScreen,
            kind = CameraEffectKind.BG_BLUR
        )
        assertFalse(afterBlurEffect.greenScreen.enabled)
        assertTrue(afterBlurEffect.activeEffect.enabled)
        assertEquals(CameraEffectKind.BG_BLUR, afterBlurEffect.activeEffect.kind)

        val actionRejectedGs = CameraConflictGuard.resolveUpdateGreenScreen(
            current = afterBlurEffect.copy(captureMode = CameraCaptureMode.ACTION),
            updatedGreenScreen = GreenScreenConfig(enabled = true)
        )
        assertFalse(actionRejectedGs.greenScreen.enabled)
        assertFalse(actionRejectedGs.statusBanner.isNullOrBlank())

        val slowMoHighFps = CameraConflictGuard.sanitizeOnModeTransition(
            CameraUiState(
                captureMode = CameraCaptureMode.SLOW_MO,
                slowMoTargetFps = 120,
                nightBoostEnabled = true,
                greenScreen = GreenScreenConfig(enabled = true),
                activeEffect = CameraEffectSpec(kind = CameraEffectKind.BG_BLUR, enabled = true)
            )
        )
        assertFalse(slowMoHighFps.nightBoostEnabled)
        assertFalse(slowMoHighFps.greenScreen.enabled)
    }

    @Test
    fun cameraTopRightGhostSlots_cappedStrictlyAtThree() {
        val photoWithTakesAndStorage = CameraUiState(
            captureMode = CameraCaptureMode.PHOTO,
            isLowStorage = true,
            sessionTakes = listOf(
                RecordedTake(
                    id = "t1",
                    filePath = "/tmp/t1.jpg"
                )
            ),
            quality = CameraQualityConfig(colorMode = CameraColorMode.HDR)
        )
        val photoSlots = resolveTopRightGhostSlots(photoWithTakesAndStorage)
        assertTrue("Top-right ghost icons must stay capped at <= 3", photoSlots.size <= 3)

        val videoSlots = resolveTopRightGhostSlots(
            CameraUiState(captureMode = CameraCaptureMode.VIDEO)
        )
        assertTrue(videoSlots.size <= 3)
        assertTrue(videoSlots.contains(TopRightGhostSlot.FLASH))
        assertTrue(videoSlots.contains(TopRightGhostSlot.QUALITY))

        val recordingSlots = resolveTopRightGhostSlots(
            CameraUiState(
                captureMode = CameraCaptureMode.VIDEO,
                recordingPhase = RecordingPhase.RECORDING,
                isLowStorage = true
            )
        )
        assertEquals(listOf(TopRightGhostSlot.LOW_STORAGE), recordingSlots)
    }

    @Test
    fun cameraHud_movesEffectsToToolRailAndClearsIdleRecordBarBottomLeft() {
        assertTrue(visibleRailToolsForMode(CameraCaptureMode.VIDEO).contains(CameraTool.EFFECTS))
        assertTrue(visibleRailToolsForMode(CameraCaptureMode.PHOTO).contains(CameraTool.EFFECTS))

        val idleState = CameraUiState(
            captureMode = CameraCaptureMode.VIDEO,
            recordingPhase = RecordingPhase.IDLE
        )

        composeRule.setContent {
            KimoTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    CameraToolRail(
                        state = idleState,
                        expanded = true,
                        hapticsEnabled = false,
                        onSetExpanded = {},
                        onSelectTool = {},
                        modifier = Modifier.align(Alignment.CenterStart)
                    )
                    RecordButtonBar(
                        state = idleState,
                        toolsWindowVisible = false,
                        hapticsEnabled = false,
                        onOpenEffects = {},
                        onRecordTap = {},
                        onTogglePauseResume = {},
                        onToggleToolsWindow = {},
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("camera_rail_effects").assertIsDisplayed()
        composeRule.onNodeWithTag("camera_record_button").assertIsDisplayed()
        composeRule.onNodeWithTag("camera_tools_window_toggle").assertIsDisplayed()
        composeRule.onNodeWithTag("camera_effects_shortcut_button").assertDoesNotExist()
    }

    @Test
    fun appChangelog_alignsBaselineAndDynamicBuildMetadata() {
        assertTrue("Version code should be >= 43", BuildConfig.VERSION_CODE >= 43)
        assertTrue(BuildConfig.GIT_TAG_REF.startsWith("v1.0."))
        assertTrue(AppChangelog.historicalEntries.any { it.tag == "v1.0.43" })

        val nextEntries = AppChangelog.buildChangelogForCurrentRelease("v1.0.99")
        assertEquals("v1.0.99", nextEntries.first().tag)
        assertTrue(nextEntries.any { it.tag == "v1.0.43" })
    }

    @Test
    fun settingsStack_drillsDownToAccentSwatchesProfilePreviewsAndChangelog() {
        var selectedCustomAccent: Long? = null

        composeRule.setContent {
            KimoTheme {
                SettingsScreen(
                    settings = AppSettings(themeMode = ThemeMode.DARK),
                    onThemeModeChange = {},
                    onDynamicColorChange = {},
                    onAccentPaletteChange = {},
                    onCustomAccentChange = { selectedCustomAccent = it },
                    onDefaultAspectChange = {},
                    onDefaultResolutionChange = {},
                    onDefaultFpsChange = {},
                    onDefaultNoiseCleanChange = {},
                    onDefaultNoisePresetChange = {},
                    onTimelineSnapChange = {},
                    onHapticsChange = {},
                    onReducedMotionChange = {},
                    onWifiOnlyChange = {},
                    onInferenceThreadsChange = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Visual workflow profile card & preview detail drilldown
        composeRule.onNodeWithTag("settings_workflow_profiles_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("settings_profile_cinema_inspect").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.mainClock.advanceTimeBy(150L)
            composeRule.waitForIdle()
            composeRule.onAllNodesWithTag("settings_profile_detail_cinema").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("settings_profile_detail_cinema").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("settings_stack_back_button").performClick()
        composeRule.waitForIdle()

        // Appearance -> Studio Accent Color stack sub-page (6 curated swatches + Auto)
        composeRule.onNodeWithTag("settings_category_appearance").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_open_accent_subpage").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_accent_auto").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_accent_ice_cyan").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_accent_cobalt").performClick()
        composeRule.waitForIdle()
        assertEquals(0xFF3E8EDEL, selectedCustomAccent)

        // Back out x2 to Settings Hub and open Changelog
        composeRule.onNodeWithTag("settings_stack_back_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_stack_back_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_category_changelog").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_changelog_page").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_changelog_entry_v1.0.43").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun dualMode_isStrictlyIsolatedAndResetsCleanlyWhenSwitchingModes() {
        val controller = CameraCaptureSettingsController()
        val dualState = CameraUiState(
            captureMode = CameraCaptureMode.DUAL,
            dualCameraMode = DualCameraMode.SPLIT,
            isDualHardwareConcurrentActive = true
        )
        assertTrue(dualState.isDualOrMultiPanelActive)

        val videoTransition = controller.transitionCaptureMode(dualState, CameraCaptureMode.VIDEO)
        assertEquals(CameraCaptureMode.VIDEO, videoTransition.nextState.captureMode)
        assertEquals(DualCameraMode.OFF, videoTransition.nextState.dualCameraMode)
        assertFalse(videoTransition.nextState.isDualHardwareConcurrentActive)
        assertFalse(videoTransition.nextState.isDualOrMultiPanelActive)

        val photoTransition = controller.transitionCaptureMode(dualState, CameraCaptureMode.PHOTO)
        assertEquals(DualCameraMode.OFF, photoTransition.nextState.dualCameraMode)
        assertFalse(photoTransition.nextState.isDualOrMultiPanelActive)
    }

    @Test
    fun previewTileMirroring_mirrorsFrontCameraOnlyAndNeverBackCamera() {
        // Android SurfaceTexture OES unmirrored upright matrix carries a Y-flip (det = 1 * -1 = -1 < 0)
        val unmirroredOesMatrix = FloatArray(16).apply {
            this[0] = 1f
            this[5] = -1f
            this[10] = 1f
            this[15] = 1f
        }
        // Horizontally mirrored OES matrix carries both X-flip and Y-flip (det = -1 * -1 = +1 > 0)
        val alreadyMirroredOesMatrix = FloatArray(16).apply {
            this[0] = -1f
            this[5] = -1f
            this[10] = 1f
            this[15] = 1f
        }
        assertTrue(
            "Front camera unmirrored OES buffer must mirror horizontally for preview cards",
            CameraLiveGlSurfaceProcessor.shouldMirrorLiveTile(isFrontCamera = true, uprightMatrix = unmirroredOesMatrix)
        )
        assertFalse(
            "Already-mirrored front OES buffer must not double-mirror",
            CameraLiveGlSurfaceProcessor.shouldMirrorLiveTile(isFrontCamera = true, uprightMatrix = alreadyMirroredOesMatrix)
        )
        assertFalse(
            "Back camera preview cards must never mirror",
            CameraLiveGlSurfaceProcessor.shouldMirrorLiveTile(isFrontCamera = false, uprightMatrix = unmirroredOesMatrix)
        )
    }

    @Test
    fun truePortraitDepthMap_propagatesToRenderParamsAndResetsOutsidePortrait() {
        val portraitWithDepth = CameraUiState(
            captureMode = CameraCaptureMode.STUDIO,
            studioPortraitMode = StudioPortraitMode.NATURAL,
            studioBlurIntensity = 0.65f,
            showDepthMapOverlay = true
        )
        val recipe = CameraLookRecipe.fromUiState(portraitWithDepth)
        assertTrue(recipe.showDepthMapOverlay)
        val renderParams = recipe.toLiveRenderParams(useNeuralPersonCutout = true)
        assertTrue(renderParams.showDepthMapOverlay)
        assertTrue(renderParams.needsSubjectMatte)

        val controller = CameraCaptureSettingsController()
        val afterLeavingPortrait = controller.transitionCaptureMode(portraitWithDepth, CameraCaptureMode.VIDEO)
        assertFalse(afterLeavingPortrait.nextState.showDepthMapOverlay)
    }

    @Test
    fun verticalAudioMeterAndFrameChevronPill_renderAndTriggerActions() {
        var voiceIsoToggled = false
        var openedPicker = false

        composeRule.setContent {
            KimoTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    LiveAudioLevelMeterOverlay(
                        levelDb = -18f,
                        peakHoldDb = -10f,
                        isClipping = false,
                        voiceIsolationEnabled = false,
                        onToggleVoiceIsolation = { voiceIsoToggled = true },
                        modifier = Modifier.align(Alignment.TopEnd)
                    )
                    CameraFrameChevronPill(
                        customization = CameraFrameCustomization(frameId = CameraFrameStyleId.POLAROID_CLASSIC),
                        hapticsEnabled = false,
                        onOpenPicker = { openedPicker = true },
                        onClearFrame = {},
                        modifier = Modifier.align(Alignment.TopCenter)
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("live_audio_level_meter").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("camera_frames_chevron_button").assertIsDisplayed().performClick()
        assertTrue(voiceIsoToggled)
        assertTrue(openedPicker)
    }

    @Test
    fun fullScreenFrameCardPicker_rendersAndSelectsFrameCleanly() {
        var selectedFrame: CameraFrameStyleId? = null
        var dismissedPicker = false

        composeRule.setContent {
            KimoTheme {
                CameraFramesFullScreenCardPicker(
                    frames = CameraFrameCatalog.frames,
                    selectedCategory = CameraFrameCategory.ALL,
                    customization = CameraFrameCustomization(frameId = CameraFrameStyleId.POLAROID_CLASSIC),
                    stampData = CameraLiveStampData(),
                    exifSummary = "",
                    locationPermissionGranted = false,
                    sensorUiRotationDeg = 0f,
                    hapticsEnabled = false,
                    mirrorPreview = false,
                    liveTileBitmapProvider = { null },
                    onSelectCategory = {},
                    onPreviewFrame = { selectedFrame = it },
                    onConfirmFrame = { selectedFrame = it },
                    onRequestLocationPermission = {},
                    onSetBorderColor = {},
                    onSetThickness = {},
                    onSetCornerRadius = {},
                    onToggleClock = {},
                    onToggleDate = {},
                    onToggleLocation = {},
                    onToggle24Hour = {},
                    onToggleExif = {},
                    onSetCaption = {},
                    onResetFrame = {},
                    onDismiss = { dismissedPicker = true }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("camera_frames_fullscreen_picker").assertIsDisplayed()
        composeRule.onNodeWithTag("frame_card_polaroid_classic").assertIsDisplayed().performClick()
        assertEquals(CameraFrameStyleId.POLAROID_CLASSIC, selectedFrame)
        composeRule.onNodeWithTag("frames_picker_close_button").assertIsDisplayed().performClick()
        assertTrue(dismissedPicker)
    }

    @Test
    fun cameraToolsWindow_selectsCanvasAspectRatiosAndIntegratedOptions() {
        var selectedAspect = com.kimo.core.model.AspectRatioPreset.PORTRAIT_9_16
        var meterToggled = false
        var framesOpened = false

        composeRule.setContent {
            KimoTheme {
                com.kimo.feature.camera.presentation.components.CameraToolsOptionWindow(
                    visible = true,
                    captureMode = CameraCaptureMode.VIDEO,
                    flashMode = com.kimo.feature.camera.domain.model.CameraFlashMode.OFF,
                    quality = CameraQualityConfig(aspectRatio = selectedAspect),
                    timerMode = com.kimo.feature.camera.domain.model.TimerCountdownMode.OFF,
                    supportedResolutions = listOf(
                        com.kimo.feature.camera.domain.model.CameraResolution.FHD_1080P,
                        com.kimo.feature.camera.domain.model.CameraResolution.UHD_4K
                    ),
                    supportedFps = listOf(30, 60),
                    supportsHdr = true,
                    hapticsEnabled = false,
                    availableCreatorTools = listOf(com.kimo.feature.camera.domain.model.CameraTool.FRAMES),
                    onSelectCreatorTool = { tool ->
                        if (tool == com.kimo.feature.camera.domain.model.CameraTool.FRAMES) {
                            framesOpened = true
                        }
                    },
                    onCycleFlash = {},
                    onToggleHorizontalLock = {},
                    onCycleTimer = {},
                    onCycleResolution = {},
                    onCycleFps = {},
                    onToggleGrid = {},
                    onToggleLevel = {},
                    onToggleHdr = {},
                    onToggleAudio = {},
                    onSelectAspectRatio = { selectedAspect = it },
                    onToggleAudioMeter = { meterToggled = true },
                    onOpenFullSettings = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("camera_tools_canvas_section").assertIsDisplayed()
        composeRule.onNodeWithTag("camera_canvas_ratio_landscape_4_3").performClick()
        assertEquals(com.kimo.core.model.AspectRatioPreset.LANDSCAPE_4_3, selectedAspect)
        composeRule.onNodeWithTag("camera_canvas_ratio_square_1_1").performClick()
        assertEquals(com.kimo.core.model.AspectRatioPreset.SQUARE_1_1, selectedAspect)
        composeRule.onNodeWithTag("camera_tools_opt_vu_meter").performClick()
        assertTrue(meterToggled)
        composeRule.onNodeWithTag("camera_rail_frames").performClick()
        assertTrue(framesOpened)
    }

    @Test
    fun settingsMultiPanelSidebar_swapsMiddleRegionToStorageMeterAndAdjustsCacheLimit() {
        val settingsState = androidx.compose.runtime.mutableStateOf(
            AppSettings(cacheLimitMb = 512, hapticsEnabled = false)
        )

        composeRule.setContent {
            KimoTheme {
                SettingsScreen(
                    settings = settingsState.value,
                    onThemeModeChange = {},
                    onDynamicColorChange = {},
                    onAccentPaletteChange = {},
                    onDefaultAspectChange = {},
                    onDefaultResolutionChange = {},
                    onDefaultFpsChange = {},
                    onDefaultNoiseCleanChange = {},
                    onDefaultNoisePresetChange = {},
                    onTimelineSnapChange = {},
                    onHapticsChange = {},
                    onReducedMotionChange = {},
                    onWifiOnlyChange = {},
                    onInferenceThreadsChange = {},
                    cacheUsageMb = 128L,
                    onCacheLimitChange = { next ->
                        settingsState.value = settingsState.value.copy(cacheLimitMb = next)
                    }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_sidebar_panel").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_category_editor").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_open_storage_subpage").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_cache_limit_slider").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_cache_preset_1024").performClick()
        composeRule.waitForIdle()
        assertEquals(1024, settingsState.value.cacheLimitMb)
        composeRule.onNodeWithTag("settings_cache_limit_inc").performClick()
        composeRule.waitForIdle()
        assertEquals(1088, settingsState.value.cacheLimitMb)
        composeRule.onNodeWithTag("settings_stack_back_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_open_storage_subpage").performScrollTo().assertIsDisplayed()
    }
}
