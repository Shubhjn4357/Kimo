package com.kimo

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.kimo.core.model.EditorClip
import com.kimo.core.model.KeyframeProperty
import com.kimo.core.model.TrackType
import com.kimo.core.model.TrackingMode
import com.kimo.core.model.TrackingSelectionMode
import com.kimo.core.model.TrackingTargetType
import com.kimo.core.model.TransformSpec
import com.kimo.core.motion.MotionTrackerEngine
import com.kimo.core.motion.TrackSamplePoint
import com.kimo.feature.camera.domain.model.CameraCaptureMode
import com.kimo.feature.camera.domain.model.CameraFlashMode
import com.kimo.feature.camera.domain.model.CameraQualityConfig
import com.kimo.feature.camera.domain.model.CameraResolution
import com.kimo.feature.camera.domain.model.CameraTrackedTargetBox
import com.kimo.feature.camera.domain.model.CameraUiState
import com.kimo.feature.camera.domain.model.TimerCountdownMode
import com.kimo.feature.camera.presentation.components.CameraFaceTrackingOverlay
import com.kimo.feature.camera.presentation.components.CameraToolsOptionWindow
import com.kimo.features.studio.StudioContextualTools
import com.kimo.features.studio.StudioDockHierarchy
import com.kimo.features.studio.StudioGlobalHub
import com.kimo.features.studio.StudioToolOption
import com.kimo.features.studio.StudioTrackingPanel
import com.kimo.features.studio.TrackingReticleDraft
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
class FaceSubjectTrackingAndWideAngleTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `tracking tool is exposed across video overlay text global and effects hub`() {
        val globalTools = StudioContextualTools.resolveTools(null, forceGlobalTools = false, simpleMode = false)
        val videoTools = StudioContextualTools.resolveTools(TrackType.VIDEO, forceGlobalTools = false, simpleMode = false)
        val overlayTools = StudioContextualTools.resolveTools(TrackType.OVERLAY, forceGlobalTools = false, simpleMode = false)
        val textTools = StudioContextualTools.resolveTools(TrackType.TEXT, forceGlobalTools = false, simpleMode = true)

        assertTrue(StudioToolOption.TRACKING in globalTools)
        assertTrue(StudioToolOption.TRACKING in videoTools)
        assertTrue(StudioToolOption.TRACKING in overlayTools)
        assertTrue(StudioToolOption.TRACKING in textTools)
        assertTrue(StudioToolOption.TRACKING in StudioGlobalHub.EFFECTS.tools)
        assertTrue(StudioToolOption.TRACKING in StudioDockHierarchy.resolvePrimaryClipTools(TrackType.VIDEO))

        assertEquals(StudioToolOption.CUT, overlayTools.first())
        assertTrue(StudioToolOption.TRANSFORM in overlayTools)
        assertEquals(StudioToolOption.CUT, textTools.first())
        assertTrue(StudioToolOption.EDIT_TEXT in textTools)
    }

    @Test
    fun `bakeVideoFollowTrackingKeyframes centers moving face and subject`() {
        val points = listOf(
            TrackSamplePoint(0L, 0.25f, 0.30f, 0.18f, 0.22f),
            TrackSamplePoint(500_000L, 0.50f, 0.44f, 0.16f, 0.20f),
            TrackSamplePoint(1_000_000L, 0.72f, 0.58f, 0.14f, 0.18f)
        )

        val faceKfs = MotionTrackerEngine.bakeVideoFollowTrackingKeyframes(
            points = points,
            initialTransform = TransformSpec(),
            targetType = TrackingTargetType.FACE,
            pinPosition = true,
            pinScale = true
        )
        val subjectKfs = MotionTrackerEngine.bakeVideoFollowTrackingKeyframes(
            points = points,
            initialTransform = TransformSpec(),
            targetType = TrackingTargetType.SUBJECT,
            pinPosition = true,
            pinScale = false
        )

        val faceTx = faceKfs.filter { it.property == KeyframeProperty.TRANSLATE_X }
        val faceScale = faceKfs.filter { it.property == KeyframeProperty.SCALE }
        assertEquals(3, faceTx.size)
        assertTrue("Expected positive shift when face starts left of center", faceTx.first().value > 0.1f)
        assertTrue("Expected negative shift when face moves right of center", faceTx.last().value < -0.1f)
        assertTrue(faceScale.isNotEmpty())
        assertTrue("Expected dynamic scale adaptation when pinScale is enabled", faceScale.last().value > faceScale.first().value)

        val subjectScale = subjectKfs.filter { it.property == KeyframeProperty.SCALE }
        assertTrue(subjectKfs.any { it.property == KeyframeProperty.TRANSLATE_Y })
        assertTrue(subjectScale.all { kotlin.math.abs(it.value - subjectScale.first().value) < 0.001f })
    }

    @Test
    fun `studioTrackingPanel switches face subject and auto manual modes`() {
        var draftState by mutableStateOf(
            TrackingReticleDraft(
                targetType = TrackingTargetType.FACE,
                selectionMode = TrackingSelectionMode.AUTO
            )
        )
        var rescanCount = 0
        var startedDraft: TrackingReticleDraft? = null

        val sampleClip = EditorClip(
            id = "clip_v1",
            assetId = "asset_v1",
            label = "Main Video",
            timelineStartUs = 0L,
            sourceStartUs = 0L,
            sourceEndUs = 3_000_000L
        )

        composeRule.setContent {
            MaterialTheme {
                StudioTrackingPanel(
                    effectiveVisualClip = sampleClip,
                    selectedTrackType = TrackType.VIDEO,
                    draft = draftState,
                    isTrackingReticleOpen = true,
                    trackingProgress = null,
                    hapticsEnabled = false,
                    onDraftChange = { draftState = it },
                    onToggleReticle = {},
                    onAutoRescan = { rescanCount++ },
                    onStartTrack = { startedDraft = it },
                    onUpdateTrackSmoothness = {},
                    onClearTrack = {}
                )
            }
        }

        composeRule.onNodeWithTag("studio_tracking_panel").assertIsDisplayed()
        composeRule.onNodeWithTag("tracking_auto_start_button").assertIsDisplayed()
        composeRule.onNodeWithTag("tracking_auto_rescan_button").performClick()
        assertEquals(1, rescanCount)

        composeRule.onNodeWithTag("tracking_target_subject").performClick()
        assertEquals(TrackingTargetType.SUBJECT, draftState.targetType)
        assertEquals(TrackingMode.PATCH_2D, draftState.mode)

        composeRule.onNodeWithTag("tracking_mode_manual").performClick()
        assertEquals(TrackingSelectionMode.MANUAL, draftState.selectionMode)

        composeRule.onNodeWithTag("tracking_manual_start_button").assertIsDisplayed().performClick()
        assertEquals(TrackingTargetType.SUBJECT, startedDraft?.targetType)
        assertEquals(TrackingSelectionMode.MANUAL, startedDraft?.selectionMode)
    }

    @Test
    fun `cameraUiState defaults faceTracking on and tools window hides wide angle button`() {
        val defaults = CameraUiState()
        assertTrue(defaults.faceTrackingEnabled)
        assertFalse(defaults.isWideAngleMode)

        var faceTrackToggled = 0

        composeRule.setContent {
            MaterialTheme {
                CameraToolsOptionWindow(
                    visible = true,
                    captureMode = CameraCaptureMode.VIDEO,
                    flashMode = CameraFlashMode.OFF,
                    quality = CameraQualityConfig(),
                    timerMode = TimerCountdownMode.OFF,
                    supportedResolutions = listOf(CameraResolution.FHD_1080P),
                    supportedFps = listOf(30),
                    supportsHdr = false,
                    hapticsEnabled = false,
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
                    onDismiss = {},
                    faceTrackingEnabled = true,
                    onToggleFaceTracking = { faceTrackToggled++ }
                )
            }
        }

        composeRule.onNodeWithTag("camera_tools_opt_wide_angle").assertDoesNotExist()
        composeRule.onNodeWithTag("camera_tools_opt_face_track").assertIsDisplayed().performClick()
        assertEquals(1, faceTrackToggled)
    }

    @Test
    fun `cameraZoomSelector preserves 0_6x and 0_5x wide stops and auto switches with dial`() {
        val stops06 = com.kimo.feature.camera.domain.model.CameraCapabilities.buildZoomStops(
            minZoom = 0.6f,
            maxZoom = 8.0f
        )
        assertEquals("0.6x", stops06.first().label)
        assertEquals(0.6f, stops06.first().ratio, 0.001f)

        val stops05 = com.kimo.feature.camera.domain.model.CameraCapabilities.buildZoomStops(
            minZoom = 0.5f,
            maxZoom = 8.0f
        )
        assertEquals("0.5x", stops05.first().label)
        assertEquals(0.5f, stops05.first().ratio, 0.001f)

        var selectedZoom by mutableStateOf(1.0f)
        composeRule.setContent {
            MaterialTheme {
                com.kimo.feature.camera.presentation.components.CameraZoomSelector(
                    stops = stops06,
                    currentZoom = selectedZoom,
                    minZoom = 0.6f,
                    maxZoom = 8.0f,
                    hapticsEnabled = false,
                    onSelectZoom = { selectedZoom = it },
                    onAnimateZoomTo = { selectedZoom = it }
                )
            }
        }

        composeRule.onNodeWithTag("camera_zoom_stop_0.6x").assertIsDisplayed().performClick()
        assertEquals(0.6f, selectedZoom, 0.001f)
        assertTrue(selectedZoom < 0.92f)

        composeRule.onNodeWithTag("camera_zoom_stop_1x").assertIsDisplayed().performClick()
        assertEquals(1.0f, selectedZoom, 0.001f)
        assertFalse(selectedZoom < 0.92f)
    }

    @Test
    fun `cameraFaceTrackingOverlay renders default bounding box for detected faces`() {
        composeRule.setContent {
            MaterialTheme {
                Box(modifier = Modifier.size(300.dp, 500.dp)) {
                    CameraFaceTrackingOverlay(
                        targets = listOf(
                            CameraTrackedTargetBox(
                                id = "face_0",
                                left = 0.25f,
                                top = 0.20f,
                                right = 0.72f,
                                bottom = 0.58f,
                                confidence = 0.96f,
                                isFace = true
                            )
                        )
                    )
                }
            }
        }

        composeRule.onNodeWithTag("camera_face_tracking_overlay").assertIsDisplayed()
        composeRule.onNodeWithTag("camera_face_tracking_box_0").assertIsDisplayed()
        composeRule.onNodeWithTag("camera_face_tracking_label").assertIsDisplayed()
    }

    @Test
    fun `wide angle dial preserves 0_6x stop and controller keeps wide zoom across capability refresh`() {
        val back06Stops = com.kimo.feature.camera.domain.model.CameraCapabilities.buildZoomStops(
            minZoom = 0.6f,
            maxZoom = 4.0f,
            physicalOpticalRatios = listOf(0.6f, 1.0f),
            forceIncludeUltraWideStop = true
        )
        assertEquals("0.6x", back06Stops.first().label)
        assertEquals(0.6f, back06Stops.first().ratio, 0.001f)
        assertTrue(back06Stops.first().isOpticalEquivalent)

        val narrowMaxStops = com.kimo.feature.camera.domain.model.CameraCapabilities.buildZoomStops(
            minZoom = 0.6f,
            maxZoom = 1.0f,
            forceIncludeUltraWideStop = true
        )
        assertEquals(listOf("0.6x", "1x"), narrowMaxStops.map { it.label })

        val frontDefaultStops = com.kimo.feature.camera.domain.model.CameraCapabilities.buildZoomStops(
            minZoom = 1.0f,
            maxZoom = 2.0f,
            forceIncludeUltraWideStop = false
        )
        assertEquals(listOf("1x", "2x"), frontDefaultStops.map { it.label })

        val controller = com.kimo.feature.camera.presentation.controller.CameraCaptureSettingsController()
        val wideCaps = com.kimo.feature.camera.domain.model.CameraCapabilities(
            hasUltraWideLens = true,
            minZoomRatio = 0.6f,
            maxZoomRatio = 4.0f,
            zoomStops = back06Stops
        )
        val initialWide = CameraUiState(
            zoomRatio = 0.6f,
            isWideAngleMode = true,
            capabilities = wideCaps
        )
        val refreshed = controller.applyCapabilities(initialWide, wideCaps)
        assertEquals(0.6f, refreshed.zoomRatio, 0.001f)
        assertTrue(refreshed.isWideAngleMode)

        val actionTransition = controller.transitionCaptureMode(
            CameraUiState(zoomRatio = 1.0f, capabilities = wideCaps),
            CameraCaptureMode.ACTION
        )
        assertEquals(0.6f, actionTransition.nextState.zoomRatio, 0.001f)
        assertEquals(0.6f, actionTransition.hardwareZoomToApply ?: 1.0f, 0.001f)
    }

    @Test
    fun `zoomRatioToFocalMm maps 0_6x to 14mm and 1x to 24mm`() {
        assertEquals(12, com.kimo.feature.camera.presentation.components.zoomRatioToFocalMm(0.5f))
        assertEquals(14, com.kimo.feature.camera.presentation.components.zoomRatioToFocalMm(0.6f))
        assertEquals(24, com.kimo.feature.camera.presentation.components.zoomRatioToFocalMm(1.0f))
        assertEquals(48, com.kimo.feature.camera.presentation.components.zoomRatioToFocalMm(2.0f))
        assertEquals(72, com.kimo.feature.camera.presentation.components.zoomRatioToFocalMm(3.0f))
        assertEquals(120, com.kimo.feature.camera.presentation.components.zoomRatioToFocalMm(5.0f))
    }

    @Test
    fun `selectVendorExtensionMode bypasses extensions when zoom is in wide range`() {
        assertEquals(
            androidx.camera.extensions.ExtensionMode.BOKEH,
            com.kimo.feature.camera.data.camera.CameraXController.selectVendorExtensionMode(
                captureMode = CameraCaptureMode.PORTRAIT,
                colorMode = com.kimo.feature.camera.domain.model.CameraColorMode.SDR,
                nightBoostEnabled = false,
                hasCustomGpuLook = false,
                supportsBokehExtension = true,
                supportsNightExtension = true,
                supportsHdrExtension = true,
                zoomRatio = 1.0f
            )
        )
        assertEquals(
            androidx.camera.extensions.ExtensionMode.NONE,
            com.kimo.feature.camera.data.camera.CameraXController.selectVendorExtensionMode(
                captureMode = CameraCaptureMode.PORTRAIT,
                colorMode = com.kimo.feature.camera.domain.model.CameraColorMode.HDR,
                nightBoostEnabled = true,
                hasCustomGpuLook = false,
                supportsBokehExtension = true,
                supportsNightExtension = true,
                supportsHdrExtension = true,
                zoomRatio = 0.6f
            )
        )
    }

    @Test
    fun `cameraTopBar flash hdr and quality buttons toggle directly without opening tools window`() {
        var toolsOpened = 0
        var flashCycled = 0
        var hdrToggled = 0
        var qualityCycled = 0

        composeRule.setContent {
            MaterialTheme {
                androidx.compose.foundation.layout.Column {
                    com.kimo.feature.camera.presentation.components.CameraTopBar(
                        state = CameraUiState(captureMode = CameraCaptureMode.VIDEO),
                        onOpenToolsWindow = { toolsOpened++ },
                        onOpenStoryboard = {},
                        onImportToEditor = {},
                        onOpenClipReview = {},
                        onCycleFlash = { flashCycled++ },
                        onToggleHdr = { hdrToggled++ },
                        onCycleQuality = { qualityCycled++ }
                    )
                    com.kimo.feature.camera.presentation.components.CameraTopBar(
                        state = CameraUiState(captureMode = CameraCaptureMode.PHOTO),
                        onOpenToolsWindow = { toolsOpened++ },
                        onOpenStoryboard = {},
                        onImportToEditor = {},
                        onOpenClipReview = {},
                        onCycleFlash = { flashCycled++ },
                        onToggleHdr = { hdrToggled++ },
                        onCycleQuality = { qualityCycled++ }
                    )
                }
            }
        }

        composeRule.onAllNodesWithTag("camera_header_flash_status")[0].assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("camera_header_quality_button").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("camera_header_hdr_status").assertIsDisplayed().performClick()
        assertEquals(1, flashCycled)
        assertEquals(1, qualityCycled)
        assertEquals(1, hdrToggled)
        assertEquals(0, toolsOpened)
    }

    @Test
    fun `cameraModeCarousel renders frosted active pill`() {
        composeRule.setContent {
            MaterialTheme {
                com.kimo.feature.camera.presentation.components.CameraModeCarousel(
                    currentMode = CameraCaptureMode.VIDEO,
                    maxSlowMoFps = 120,
                    quality = CameraQualityConfig(),
                    supportedResolutions = listOf(CameraResolution.FHD_1080P),
                    supportedFps = listOf(30),
                    timerMode = TimerCountdownMode.OFF,
                    hapticsEnabled = false,
                    onSelectMode = {},
                    showInlineToolsWindow = false
                )
            }
        }

        composeRule.onNodeWithTag("camera_capture_mode_strip").assertIsDisplayed()
        composeRule.onNodeWithTag("camera_mode_active_frosted_pill").assertIsDisplayed()
        composeRule.onNodeWithTag("camera_mode_video").assertIsDisplayed()
    }

    @Test
    fun `shouldDelayPhysicalLensSwitch enforces 180ms cooldown safely`() {
        assertTrue(com.kimo.feature.camera.data.camera.CameraXController.shouldDelayPhysicalLensSwitch(0L))
        assertTrue(com.kimo.feature.camera.data.camera.CameraXController.shouldDelayPhysicalLensSwitch(179L))
        assertFalse(com.kimo.feature.camera.data.camera.CameraXController.shouldDelayPhysicalLensSwitch(180L))
        assertFalse(com.kimo.feature.camera.data.camera.CameraXController.shouldDelayPhysicalLensSwitch(450L))
        assertFalse(com.kimo.feature.camera.data.camera.CameraXController.shouldDelayPhysicalLensSwitch(-1L))
    }

    @Test
    fun `smoothFaceBoxBounds damps sub-1pct jitter while following real movement`() {
        val jittered = com.kimo.feature.camera.data.camera.CameraXController.smoothFaceBoxBounds(
            prevLeft = 0.300f,
            prevTop = 0.250f,
            prevRight = 0.600f,
            prevBottom = 0.550f,
            targetLeft = 0.304f,
            targetTop = 0.253f,
            targetRight = 0.604f,
            targetBottom = 0.553f
        )
        val jitterCenterDelta = kotlin.math.abs(((jittered[0] + jittered[2]) * 0.5f) - 0.450f)
        assertTrue("Expected micro-jitter < 0.002f delta, got $jitterCenterDelta", jitterCenterDelta < 0.002f)

        val realMove = com.kimo.feature.camera.data.camera.CameraXController.smoothFaceBoxBounds(
            prevLeft = 0.300f,
            prevTop = 0.250f,
            prevRight = 0.600f,
            prevBottom = 0.550f,
            targetLeft = 0.450f,
            targetTop = 0.250f,
            targetRight = 0.750f,
            targetBottom = 0.550f
        )
        val moveCenterDelta = ((realMove[0] + realMove[2]) * 0.5f) - 0.450f
        assertTrue("Expected meaningful tracking step > 0.04f, got $moveCenterDelta", moveCenterDelta > 0.04f)
    }

    @Test
    fun `liveCameraRenderParams activates GL for pro focus peaking zebra falseColor and cineMist`() {
        val identity = com.kimo.feature.camera.effects.LiveCameraRenderParams.fromCameraState(
            activeGrade = null,
            activeFilter = com.kimo.feature.camera.domain.model.CameraFilterCatalog.NONE,
            filterIntensity = 1f,
            retouch = com.kimo.feature.camera.domain.model.RetouchConfig(),
            activeEffect = com.kimo.feature.camera.domain.model.CameraEffectSpec(),
            captureMode = CameraCaptureMode.PRO,
            studioPortraitMode = com.kimo.feature.camera.domain.model.StudioPortraitMode.NATURAL,
            studioBlurIntensity = 0f,
            greenScreen = com.kimo.feature.camera.domain.model.GreenScreenConfig(),
            useNeuralPersonCutout = false
        )
        assertTrue(identity.isIdentity)

        val peaking = com.kimo.feature.camera.effects.LiveCameraRenderParams.fromCameraState(
            activeGrade = null,
            activeFilter = com.kimo.feature.camera.domain.model.CameraFilterCatalog.NONE,
            filterIntensity = 1f,
            retouch = com.kimo.feature.camera.domain.model.RetouchConfig(),
            activeEffect = com.kimo.feature.camera.domain.model.CameraEffectSpec(),
            captureMode = CameraCaptureMode.PRO,
            studioPortraitMode = com.kimo.feature.camera.domain.model.StudioPortraitMode.NATURAL,
            studioBlurIntensity = 0f,
            greenScreen = com.kimo.feature.camera.domain.model.GreenScreenConfig(),
            useNeuralPersonCutout = false,
            focusPeakingEnabled = true
        )
        assertFalse(peaking.isIdentity)

        val zebra = com.kimo.feature.camera.effects.LiveCameraRenderParams.fromCameraState(
            activeGrade = null,
            activeFilter = com.kimo.feature.camera.domain.model.CameraFilterCatalog.NONE,
            filterIntensity = 1f,
            retouch = com.kimo.feature.camera.domain.model.RetouchConfig(),
            activeEffect = com.kimo.feature.camera.domain.model.CameraEffectSpec(),
            captureMode = CameraCaptureMode.PRO,
            studioPortraitMode = com.kimo.feature.camera.domain.model.StudioPortraitMode.NATURAL,
            studioBlurIntensity = 0f,
            greenScreen = com.kimo.feature.camera.domain.model.GreenScreenConfig(),
            useNeuralPersonCutout = false,
            zebraThreshold = 0.85f
        )
        assertFalse(zebra.isIdentity)

        val falseColor = com.kimo.feature.camera.effects.LiveCameraRenderParams.fromCameraState(
            activeGrade = null,
            activeFilter = com.kimo.feature.camera.domain.model.CameraFilterCatalog.NONE,
            filterIntensity = 1f,
            retouch = com.kimo.feature.camera.domain.model.RetouchConfig(),
            activeEffect = com.kimo.feature.camera.domain.model.CameraEffectSpec(),
            captureMode = CameraCaptureMode.PRO,
            studioPortraitMode = com.kimo.feature.camera.domain.model.StudioPortraitMode.NATURAL,
            studioBlurIntensity = 0f,
            greenScreen = com.kimo.feature.camera.domain.model.GreenScreenConfig(),
            useNeuralPersonCutout = false,
            falseColorEnabled = true
        )
        assertFalse(falseColor.isIdentity)

        val cineMist = com.kimo.feature.camera.effects.LiveCameraRenderParams.fromCameraState(
            activeGrade = null,
            activeFilter = com.kimo.feature.camera.domain.model.CameraFilterCatalog.NONE,
            filterIntensity = 1f,
            retouch = com.kimo.feature.camera.domain.model.RetouchConfig(),
            activeEffect = com.kimo.feature.camera.domain.model.CameraEffectSpec(),
            captureMode = CameraCaptureMode.PRO,
            studioPortraitMode = com.kimo.feature.camera.domain.model.StudioPortraitMode.NATURAL,
            studioBlurIntensity = 0f,
            greenScreen = com.kimo.feature.camera.domain.model.GreenScreenConfig(),
            useNeuralPersonCutout = false,
            cineMistIntensity = 0.45f
        )
        assertFalse(cineMist.isIdentity)
    }

    @Test
    fun `computeBitmapLuminanceHistogramBins normalizes Rec709 luma bins`() {
        val whitePixels = IntArray(64) { 0xFFFFFFFF.toInt() }
        val bins = com.kimo.feature.camera.presentation.components.computeBitmapLuminanceHistogramBins(
            pixels = whitePixels,
            binCount = 32
        )
        assertEquals(32, bins.size)
        assertEquals(1.0f, bins.last(), 0.001f)
        assertEquals(0.0f, bins.first(), 0.001f)
    }

    @Test
    fun `cameraFaceTrackingOverlay shows EV slider and meters on tap`() {
        var tappedX = -1f
        var tappedY = -1f
        var tappedLock = true

        composeRule.setContent {
            MaterialTheme {
                Box(modifier = Modifier.size(300.dp, 500.dp)) {
                    CameraFaceTrackingOverlay(
                        targets = listOf(
                            CameraTrackedTargetBox(
                                id = "face_0",
                                left = 0.20f,
                                top = 0.20f,
                                right = 0.60f,
                                bottom = 0.50f,
                                confidence = 0.98f,
                                isFace = true
                            )
                        ),
                        exposureIndex = 0,
                        exposureMin = -12,
                        exposureMax = 12,
                        hapticsEnabled = false,
                        onTapTarget = { nx, ny, lock ->
                            tappedX = nx
                            tappedY = ny
                            tappedLock = lock
                        }
                    )
                }
            }
        }

        composeRule.onNodeWithTag("camera_subject_exposure_slider").assertIsDisplayed()
        composeRule.onNodeWithTag("camera_face_tracking_hit_0").assertIsDisplayed().performClick()
        assertFalse(tappedLock)
        assertEquals(0.40f, tappedX, 0.02f)
        assertEquals(0.35f, tappedY, 0.02f)
    }

    @Test
    fun `frontCameraScreenFlashOverlay activates only on front lens with active flash`() {
        var lensFacing by mutableStateOf(com.kimo.feature.camera.domain.model.CameraLensFacing.FRONT)
        var flashMode by mutableStateOf(CameraFlashMode.ON)

        composeRule.setContent {
            MaterialTheme {
                Box(modifier = Modifier.size(300.dp, 500.dp)) {
                    com.kimo.feature.camera.presentation.components.FrontCameraScreenFlashOverlay(
                        lensFacing = lensFacing,
                        flashMode = flashMode,
                        screenFlashActive = false,
                        shutterFlashNonce = 0
                    )
                }
            }
        }

        composeRule.onNodeWithTag("camera_front_screen_flash_overlay").assertIsDisplayed()

        flashMode = CameraFlashMode.OFF
        composeRule.mainClock.advanceTimeBy(400L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("camera_front_screen_flash_overlay").assertDoesNotExist()

        flashMode = CameraFlashMode.AUTO
        lensFacing = com.kimo.feature.camera.domain.model.CameraLensFacing.BACK
        composeRule.mainClock.advanceTimeBy(400L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("camera_front_screen_flash_overlay").assertDoesNotExist()

        lensFacing = com.kimo.feature.camera.domain.model.CameraLensFacing.FRONT
        composeRule.mainClock.advanceTimeBy(400L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("camera_front_screen_flash_overlay").assertIsDisplayed()
    }

    @Test
    fun `selecting frames creator tool opens FramesDeck hud mode`() {
        val framesState = CameraUiState(activeTool = com.kimo.feature.camera.domain.model.CameraTool.FRAMES)
        val resolvedMode = com.kimo.feature.camera.presentation.state.CameraHudMode.resolve(
            state = framesState,
            showNothingLutStrip = false
        )
        assertEquals(com.kimo.feature.camera.presentation.state.CameraHudMode.FramesDeck, resolvedMode)

        var invokedFrames = 0
        composeRule.setContent {
            MaterialTheme {
                CameraToolsOptionWindow(
                    visible = true,
                    captureMode = CameraCaptureMode.PHOTO,
                    flashMode = CameraFlashMode.OFF,
                    quality = CameraQualityConfig(),
                    timerMode = TimerCountdownMode.OFF,
                    supportedResolutions = listOf(CameraResolution.FHD_1080P),
                    supportedFps = listOf(30),
                    supportsHdr = false,
                    hapticsEnabled = false,
                    availableCreatorTools = listOf(com.kimo.feature.camera.domain.model.CameraTool.FRAMES),
                    onSelectCreatorTool = { tool ->
                        if (tool == com.kimo.feature.camera.domain.model.CameraTool.FRAMES) invokedFrames++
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
                    onOpenFullSettings = {},
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithTag("camera_rail_frames").assertIsDisplayed().performClick()
        assertEquals(1, invokedFrames)
    }
}
