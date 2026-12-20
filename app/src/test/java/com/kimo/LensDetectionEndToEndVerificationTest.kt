package com.kimo

import android.app.Application
import android.hardware.camera2.CameraCharacteristics
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import com.kimo.application.KimoContainer
import com.kimo.core.database.AppSettings
import com.kimo.feature.camera.data.camera.CameraHardwareDescriptor
import com.kimo.feature.camera.data.camera.CameraLensOption
import com.kimo.feature.camera.data.camera.CameraLensResolver
import com.kimo.feature.camera.data.camera.CameraXController
import com.kimo.feature.camera.data.camera.MultiCameraStrategy
import com.kimo.feature.camera.domain.model.CameraCapabilities
import com.kimo.feature.camera.presentation.CameraSettingsScreen
import com.kimo.feature.camera.presentation.CameraViewModel
import com.kimo.feature.camera.presentation.components.CameraZoomSelector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LensDetectionEndToEndVerificationTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun createViewModel(): CameraViewModel {
        val app = RuntimeEnvironment.getApplication() as Application
        val container = KimoContainer(app)
        return CameraViewModel(
            appContext = app,
            repository = container.cameraStudioRepository,
            recordingProcessor = container.cameraRecordingProcessor,
            openSourceMusicRepository = container.openSourceMusicRepository,
            isSegmentationModelInstalled = { false }
        )
    }

    @Test
    fun `strategy A logical zoom matrix handles 0_5x 0_6x and 0_67x cleanly without rebind`() {
        listOf(0.5f to "0.5x", 0.6f to "0.6x", 0.67f to "0.6x").forEach { (minZ, expectedLabel) ->
            val res = CameraLensResolver.resolveFromDescriptors(
                descriptors = listOf(
                    CameraHardwareDescriptor(
                        cameraId = "0",
                        lensFacing = CameraCharacteristics.LENS_FACING_BACK,
                        focalLengthsMm = listOf(4.7f),
                        sensorWidthMm = 7.0f,
                        minZoomRatio = minZ,
                        maxZoomRatio = 8.0f,
                        isLogicalMultiCamera = true,
                        isSelectableViaCameraX = true
                    )
                ),
                defaultBackCameraId = "0",
                publicCameraIdList = listOf("0", "1"),
                cameraXCameraIds = listOf("0", "1")
            )
            assertEquals("Failed strategy for minZ=$minZ", MultiCameraStrategy.LOGICAL_MULTI_CAMERA, res.strategy)
            assertTrue("Expected ultrawide for minZ=$minZ", res.hasUltrawide)
            assertEquals("Unexpected label for minZ=$minZ", expectedLabel, res.availableLenses.first().label)
            assertEquals(
                CameraXController.Companion.WideLensAction.APPLY_HW_ZOOM,
                CameraXController.resolveWideLensAction(
                    requestedZoom = minZ,
                    logicalHwMinZoom = minZ,
                    standalonePhysicalUwId = res.ultrawideStandaloneId,
                    logicalSubUwId = res.ultrawideLogicalSubId,
                    activeUsingStandaloneUw = false,
                    activeUsingLogicalSubUw = false,
                    activeWideUnlockMode = false,
                    activeRecording = false
                )
            )
        }
    }

    @Test
    fun `strategy B picks widest of three rear sensors and performs full 1x to 0_6x to 1x handoff`() {
        val res = CameraLensResolver.resolveFromDescriptors(
            descriptors = listOf(
                CameraHardwareDescriptor(
                    cameraId = "0",
                    lensFacing = CameraCharacteristics.LENS_FACING_BACK,
                    focalLengthsMm = listOf(4.8f),
                    sensorWidthMm = 7.2f, // ~24mm
                    minZoomRatio = 1.0f,
                    maxZoomRatio = 5.0f,
                    isSelectableViaCameraX = true
                ),
                CameraHardwareDescriptor(
                    cameraId = "2",
                    lensFacing = CameraCharacteristics.LENS_FACING_BACK,
                    focalLengthsMm = listOf(2.8f),
                    sensorWidthMm = 5.6f, // ~18mm (wide)
                    minZoomRatio = 1.0f,
                    maxZoomRatio = 2.0f,
                    isSelectableViaCameraX = true
                ),
                CameraHardwareDescriptor(
                    cameraId = "3",
                    lensFacing = CameraCharacteristics.LENS_FACING_BACK,
                    focalLengthsMm = listOf(1.65f),
                    sensorWidthMm = 4.6f, // ~12.9mm (widest!)
                    minZoomRatio = 1.0f,
                    maxZoomRatio = 2.0f,
                    isSelectableViaCameraX = true
                )
            ),
            defaultBackCameraId = "0",
            publicCameraIdList = listOf("0", "1", "2", "3"),
            cameraXCameraIds = listOf("0", "1", "2", "3")
        )

        assertEquals(MultiCameraStrategy.PHYSICAL_CAMERA_SWITCH, res.strategy)
        assertEquals("3", res.ultrawideStandaloneId)
        assertEquals("0", res.primaryCameraId)
        assertTrue(res.hasUltrawide)
        assertTrue(res.diagnosticSummary.contains("id=3"))

        // 1x -> 0.6x triggers standalone physical switch
        assertEquals(
            CameraXController.Companion.WideLensAction.SWITCH_TO_STANDALONE_UW,
            CameraXController.resolveWideLensAction(
                requestedZoom = 0.6f,
                logicalHwMinZoom = 1.0f,
                standalonePhysicalUwId = res.ultrawideStandaloneId,
                logicalSubUwId = null,
                activeUsingStandaloneUw = false,
                activeUsingLogicalSubUw = false,
                activeWideUnlockMode = false,
                activeRecording = false
            )
        )
        // Pinch zoom within 0.6x..0.9x stays on active UW without rebind churn
        assertEquals(
            CameraXController.Companion.WideLensAction.APPLY_HW_ZOOM,
            CameraXController.resolveWideLensAction(
                requestedZoom = 0.78f,
                logicalHwMinZoom = 1.0f,
                standalonePhysicalUwId = res.ultrawideStandaloneId,
                logicalSubUwId = null,
                activeUsingStandaloneUw = true,
                activeUsingLogicalSubUw = false,
                activeWideUnlockMode = true,
                activeRecording = false
            )
        )
        // Crossing 1.0x restores primary sensor cleanly
        assertEquals(
            CameraXController.Companion.WideLensAction.RESTORE_MAIN_PROFILE,
            CameraXController.resolveWideLensAction(
                requestedZoom = 1.0f,
                logicalHwMinZoom = 1.0f,
                standalonePhysicalUwId = res.ultrawideStandaloneId,
                logicalSubUwId = null,
                activeUsingStandaloneUw = true,
                activeUsingLogicalSubUw = false,
                activeWideUnlockMode = true,
                activeRecording = false
            )
        )
    }

    @Test
    fun `strategy B handles missing sensor width by falling back to raw focal length ratio`() {
        val res = CameraLensResolver.resolveFromDescriptors(
            descriptors = listOf(
                CameraHardwareDescriptor(
                    cameraId = "0",
                    lensFacing = CameraCharacteristics.LENS_FACING_BACK,
                    focalLengthsMm = listOf(4.7f),
                    sensorWidthMm = null,
                    minZoomRatio = 1.0f,
                    maxZoomRatio = 4.0f,
                    isSelectableViaCameraX = true
                ),
                CameraHardwareDescriptor(
                    cameraId = "2",
                    lensFacing = CameraCharacteristics.LENS_FACING_BACK,
                    focalLengthsMm = listOf(2.4f), // ~0.51x raw ratio
                    sensorWidthMm = null,
                    minZoomRatio = 1.0f,
                    maxZoomRatio = 2.0f,
                    isSelectableViaCameraX = true
                )
            ),
            defaultBackCameraId = "0"
        )

        assertEquals(MultiCameraStrategy.PHYSICAL_CAMERA_SWITCH, res.strategy)
        assertEquals("2", res.ultrawideStandaloneId)
        assertTrue(res.hasUltrawide)
        assertTrue(res.availableLenses.first() is CameraLensOption.Ultrawide)
    }

    @Test
    fun `buildZoomStops generates accurate stops across multi-cam and fallback zoom ranges`() {
        val uw5 = CameraCapabilities.buildZoomStops(minZoom = 0.5f, maxZoom = 10.0f)
        assertEquals(listOf("0.5x", "1x", "2x", "3x", "5x"), uw5.map { it.label })

        val uw6 = CameraCapabilities.buildZoomStops(minZoom = 0.6f, maxZoom = 4.0f)
        assertEquals(listOf("0.6x", "1x", "2x", "3x"), uw6.map { it.label })
        assertTrue(uw6.first { it.label == "0.6x" }.isOpticalEquivalent)
        assertFalse(uw6.first { it.label == "3x" }.isOpticalEquivalent)

        val fallback = CameraCapabilities.buildZoomStops(minZoom = 1.0f, maxZoom = 4.0f)
        assertEquals(listOf("1x", "2x", "3x"), fallback.map { it.label })

        val lowMax = CameraCapabilities.buildZoomStops(minZoom = 1.0f, maxZoom = 1.5f)
        assertEquals(listOf("1x"), lowMax.map { it.label })
    }

    @Test
    fun `viewModel toggleWideAngleMode and pinch crossing 1x syncs state and resets focus reticle`() {
        val vm = createViewModel()
        try {
            vm.onCapabilitiesReady(
                CameraCapabilities(
                    hasUltraWideLens = true,
                    minZoomRatio = 0.6f,
                    maxZoomRatio = 4.0f,
                    zoomStops = CameraCapabilities.buildZoomStops(0.6f, 4.0f)
                )
            )
            vm.onFocusTap(0.5f, 0.5f, lockAeAf = true)
            assertNotNull(vm.uiState.value.focusIndicator)

            // Jump to 0.6x -> clears focus reticle & marks wide mode
            vm.setZoomRatio(0.6f)
            assertEquals(0.6f, vm.uiState.value.zoomRatio, 0.001f)
            assertTrue(vm.uiState.value.isWideAngleMode)
            assertNull(vm.uiState.value.focusIndicator)

            // Tap focus while on 0.6x, then cross 1.0x boundary -> clears focus reticle & disables wide mode
            vm.onFocusTap(0.3f, 0.4f, lockAeAf = false)
            assertNotNull(vm.uiState.value.focusIndicator)
            vm.setZoomRatio(1.05f)
            assertFalse(vm.uiState.value.isWideAngleMode)
            assertNull(vm.uiState.value.focusIndicator)

            // Stale echo immediately after user zoom dispatch is ignored
            vm.onZoomObserved(0.6f)
            assertEquals(1.05f, vm.uiState.value.zoomRatio, 0.01f)
        } finally {
            vm.onCameraScreenDisposed()
        }
    }

    @Test
    fun `cameraZoomSelector horizontal drag expands dial triggers haptics and sweeps across 1x detent`() {
        var detentHaptics = 0
        val recordingHaptic = object : HapticFeedback {
            override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
                if (hapticFeedbackType == HapticFeedbackType.TextHandleMove) detentHaptics++
            }
        }
        val stops = CameraCapabilities.buildZoomStops(minZoom = 0.6f, maxZoom = 4.0f)
        var currentZoom by mutableFloatStateOf(1.1f)
        var minSeenZoom = 1.1f

        composeRule.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalHapticFeedback provides recordingHaptic) {
                    CameraZoomSelector(
                        stops = stops,
                        currentZoom = currentZoom,
                        minZoom = 0.6f,
                        maxZoom = 4.0f,
                        hapticsEnabled = true,
                        onSelectZoom = {
                            currentZoom = it
                            if (it < minSeenZoom) minSeenZoom = it
                        },
                        onAnimateZoomTo = {
                            currentZoom = it
                            if (it < minSeenZoom) minSeenZoom = it
                        }
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("camera_zoom_stop_0.6x").assertIsDisplayed()
        composeRule.onNodeWithTag("camera_zoom_selector").performTouchInput {
            swipeRight(startX = width * 0.25f, endX = width * 0.85f, durationMillis = 150L)
        }
        composeRule.waitForIdle()

        assertTrue("Expected drag to zoom out below 1.0x, minSeen=$minSeenZoom", minSeenZoom < 1.0f)
        assertTrue("Expected TextHandleMove haptic crossing 1.0x detent", detentHaptics >= 1)
    }

    @Test
    fun `cameraSettingsScreen renders diagnostic Lenses readout when populated and hides when blank`() {
        val vm = createViewModel()
        var summary by mutableStateOf("")
        try {
            vm.onCapabilitiesReady(
                CameraCapabilities(
                    hasUltraWideLens = false,
                    minZoomRatio = 1.0f,
                    maxZoomRatio = 4.0f,
                    lensDiscoverySummary = ""
                )
            )
            composeRule.setContent {
                MaterialTheme {
                    CameraSettingsScreen(
                        cameraViewModel = vm,
                        appSettings = AppSettings(),
                        onSetCameraSoundsEnabled = {},
                        onSetCameraZoomSoundEnabled = {},
                        onSetCameraShutterSoundEnabled = {},
                        onSetCameraRecordSoundEnabled = {},
                        onSetCameraCountdownSoundEnabled = {},
                        onBack = {}
                    )
                }
            }
            composeRule.waitForIdle()
            composeRule.onNodeWithText("Lenses:", substring = true).assertDoesNotExist()

            summary = "Strategy B • Physical (0.6x id=2, 1x=0)"
            vm.onCapabilitiesReady(
                CameraCapabilities(
                    hasUltraWideLens = true,
                    minZoomRatio = 0.6f,
                    maxZoomRatio = 4.0f,
                    lensDiscoverySummary = summary
                )
            )
            composeRule.waitForIdle()
            composeRule.onNodeWithText("Lenses: $summary").assertIsDisplayed()
        } finally {
            vm.onCameraScreenDisposed()
        }
    }

    @Test
    fun `cameraZoomSelector hides 0_6x button when hardware reports 1x-only fallback`() {
        val fallbackStops = CameraCapabilities.buildZoomStops(minZoom = 1.0f, maxZoom = 4.0f)
        composeRule.setContent {
            MaterialTheme {
                CameraZoomSelector(
                    stops = fallbackStops,
                    currentZoom = 1.0f,
                    minZoom = 1.0f,
                    maxZoom = 4.0f,
                    hapticsEnabled = false,
                    onSelectZoom = {},
                    onAnimateZoomTo = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("camera_zoom_stop_0.6x").assertDoesNotExist()
        composeRule.onNodeWithTag("camera_zoom_stop_0.5x").assertDoesNotExist()
        composeRule.onNodeWithTag("camera_zoom_stop_1x").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("camera_zoom_stop_2x").assertIsDisplayed()
    }

    @Test
    fun `fixed focus ultrawide disables AF flag and dual camera requests COMPATIBLE preview mode`() {
        assertFalse(
            CameraXController.supportsAutofocus(
                intArrayOf(android.hardware.camera2.CaptureRequest.CONTROL_AF_MODE_OFF)
            )
        )
        assertTrue(
            CameraXController.supportsAutofocus(
                intArrayOf(
                    android.hardware.camera2.CaptureRequest.CONTROL_AF_MODE_OFF,
                    android.hardware.camera2.CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE
                )
            )
        )
        assertTrue(CameraXController.supportsAutofocus(null))
        assertTrue(CameraXController.supportsAutofocus(intArrayOf()))

        assertEquals(
            androidx.camera.view.PreviewView.ImplementationMode.COMPATIBLE,
            CameraXController.preferredPreviewImplementationMode(useCompatibleForDual = true)
        )
        assertEquals(
            androidx.camera.view.PreviewView.ImplementationMode.PERFORMANCE,
            CameraXController.preferredPreviewImplementationMode(useCompatibleForDual = false)
        )
    }

    @Test
    fun `non-zero logical multi-cam wins Strategy A and depth sensors without YUV are filtered`() {
        val logicalRes = CameraLensResolver.resolveFromDescriptors(
            descriptors = listOf(
                CameraHardwareDescriptor(
                    cameraId = "0",
                    lensFacing = CameraCharacteristics.LENS_FACING_BACK,
                    focalLengthsMm = listOf(4.7f),
                    sensorWidthMm = 6.4f,
                    minZoomRatio = 1.0f,
                    maxZoomRatio = 4.0f,
                    isSelectableViaCameraX = true
                ),
                CameraHardwareDescriptor(
                    cameraId = "4",
                    lensFacing = CameraCharacteristics.LENS_FACING_BACK,
                    focalLengthsMm = listOf(1.8f, 4.7f),
                    sensorWidthMm = 6.4f,
                    minZoomRatio = 0.6f,
                    maxZoomRatio = 10.0f,
                    isLogicalMultiCamera = true,
                    isSelectableViaCameraX = true
                )
            ),
            defaultBackCameraId = "0"
        )
        assertEquals(MultiCameraStrategy.LOGICAL_MULTI_CAMERA, logicalRes.strategy)
        assertEquals("4", logicalRes.primaryCameraId)
        assertTrue(logicalRes.hasUltrawide)
        assertEquals(0.6f, logicalRes.minZoomRatio, 0.01f)

        val subAndDepthRes = CameraLensResolver.resolveFromDescriptors(
            descriptors = listOf(
                CameraHardwareDescriptor(
                    cameraId = "0",
                    lensFacing = CameraCharacteristics.LENS_FACING_BACK,
                    focalLengthsMm = listOf(4.7f),
                    sensorWidthMm = 6.4f,
                    minZoomRatio = 1.0f,
                    maxZoomRatio = 4.0f,
                    isLogicalMultiCamera = true,
                    physicalSubCameraIds = setOf("2"),
                    isSelectableViaCameraX = true
                ),
                // Standalone depth sensor without YUV must be ignored
                CameraHardwareDescriptor(
                    cameraId = "3",
                    lensFacing = CameraCharacteristics.LENS_FACING_BACK,
                    focalLengthsMm = listOf(1.4f),
                    sensorWidthMm = 4.8f,
                    isSelectableViaCameraX = true,
                    hasYuvOutput = false
                ),
                // Logical sub-camera whose standalone map omits YUV must still be recognized
                CameraHardwareDescriptor(
                    cameraId = "2",
                    lensFacing = CameraCharacteristics.LENS_FACING_BACK,
                    focalLengthsMm = listOf(1.8f),
                    sensorWidthMm = 4.8f,
                    isSelectableViaCameraX = false,
                    hasYuvOutput = false
                )
            ),
            defaultBackCameraId = "0"
        )
        assertEquals(MultiCameraStrategy.PHYSICAL_CAMERA_SWITCH, subAndDepthRes.strategy)
        assertEquals("2", subAndDepthRes.ultrawideLogicalSubId)
        assertNull(subAndDepthRes.ultrawideStandaloneId)
    }
}
