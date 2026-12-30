package com.kimo

import android.app.Application
import android.hardware.camera2.CameraCharacteristics
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.kimo.feature.camera.data.camera.CameraHardwareDescriptor
import com.kimo.feature.camera.data.camera.CameraLensOption
import com.kimo.feature.camera.data.camera.CameraLensResolver
import com.kimo.feature.camera.data.camera.MultiCameraStrategy
import com.kimo.feature.camera.domain.model.CameraCapabilities
import com.kimo.feature.camera.presentation.CameraViewModel
import com.kimo.feature.camera.presentation.components.ZoomSelectorPill
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class NothingLensSwitchingAndZoomPillTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `strategy A logical multi camera detects minZoom below 1x and exposes 0_6x 1x 2x`() {
        val result = CameraLensResolver.resolveFromDescriptors(
            descriptors = listOf(
                CameraHardwareDescriptor(
                    cameraId = "0",
                    lensFacing = CameraCharacteristics.LENS_FACING_BACK,
                    focalLengthsMm = listOf(1.8f, 4.7f),
                    sensorWidthMm = 7.1f,
                    minZoomRatio = 0.6f,
                    maxZoomRatio = 4.0f,
                    isLogicalMultiCamera = true,
                    isSelectableViaCameraX = true
                )
            ),
            defaultBackCameraId = "0"
        )

        assertEquals(MultiCameraStrategy.LOGICAL_MULTI_CAMERA, result.strategy)
        assertTrue(result.hasUltrawide)
        assertEquals(0.6f, result.minZoomRatio, 0.01f)
        assertEquals(
            listOf("0.6x", "1x", "2x"),
            result.availableLenses.map { it.label }
        )
        assertTrue(result.availableLenses[0] is CameraLensOption.Ultrawide)
        assertTrue(result.availableLenses[1] is CameraLensOption.Wide)
        assertTrue(result.availableLenses[2] is CameraLensOption.TeleCrop)
    }

    @Test
    fun `strategy B separate physical camera IDs ranks widest FOV as 0_6x and id 0 as 1x`() {
        val result = CameraLensResolver.resolveFromDescriptors(
            descriptors = listOf(
                CameraHardwareDescriptor(
                    cameraId = "0",
                    lensFacing = CameraCharacteristics.LENS_FACING_BACK,
                    focalLengthsMm = listOf(4.7f),
                    sensorWidthMm = 7.0f, // ~24mm equiv
                    minZoomRatio = 1.0f,
                    maxZoomRatio = 4.0f,
                    isSelectableViaCameraX = true
                ),
                CameraHardwareDescriptor(
                    cameraId = "2",
                    lensFacing = CameraCharacteristics.LENS_FACING_BACK,
                    focalLengthsMm = listOf(1.65f),
                    sensorWidthMm = 4.3f, // ~13.8mm equiv, much wider FOV
                    minZoomRatio = 1.0f,
                    maxZoomRatio = 2.0f,
                    isSelectableViaCameraX = true
                )
            ),
            defaultBackCameraId = "0"
        )

        assertEquals(MultiCameraStrategy.PHYSICAL_CAMERA_SWITCH, result.strategy)
        assertEquals("0", result.primaryCameraId)
        assertEquals("2", result.ultrawideStandaloneId)
        assertTrue(result.hasUltrawide)
        val uw = result.availableLenses.first() as CameraLensOption.Ultrawide
        val wide = result.availableLenses[1] as CameraLensOption.Wide
        assertEquals("2", uw.physicalCameraId)
        assertEquals(0.6f, uw.zoomRatio, 0.05f)
        assertEquals("0", wide.physicalCameraId)
        assertEquals(1.0f, wide.zoomRatio, 0.01f)
    }

    @Test
    fun `fallback single 1_0x back camera hides 0_6x gracefully and shows only 1x and 2x`() {
        val result = CameraLensResolver.resolveFromDescriptors(
            descriptors = listOf(
                CameraHardwareDescriptor(
                    cameraId = "0",
                    lensFacing = CameraCharacteristics.LENS_FACING_BACK,
                    focalLengthsMm = listOf(4.5f),
                    sensorWidthMm = 6.4f,
                    minZoomRatio = 1.0f,
                    maxZoomRatio = 4.0f,
                    isSelectableViaCameraX = true
                )
            ),
            defaultBackCameraId = "0"
        )

        assertEquals(MultiCameraStrategy.SINGLE_CAMERA_FALLBACK, result.strategy)
        assertFalse(result.hasUltrawide)
        assertEquals(1.0f, result.minZoomRatio, 0.001f)
        assertEquals(listOf("1x", "2x"), result.availableLenses.map { it.label })
    }

    @Test
    fun `switching between 0_6x and 1x resets tap-to-focus indicator cleanly`() {
        val app = RuntimeEnvironment.getApplication() as Application
        val container = com.kimo.application.KimoContainer(app)
        val viewModel = CameraViewModel(
            appContext = app,
            repository = container.cameraStudioRepository,
            recordingProcessor = container.cameraRecordingProcessor,
            openSourceMusicRepository = container.openSourceMusicRepository,
            isSegmentationModelInstalled = { false }
        )
        try {
            val caps = CameraCapabilities(
                hasUltraWideLens = true,
                minZoomRatio = 0.6f,
                maxZoomRatio = 4.0f
            )
            viewModel.onCapabilitiesReady(caps)
            viewModel.onFocusTap(0.42f, 0.55f, lockAeAf = true)
            assertTrue(viewModel.uiState.value.focusIndicator != null)

            // Switching to ultrawide resets focus reticle
            viewModel.setZoomRatio(0.6f)
            assertNull(viewModel.uiState.value.focusIndicator)
            assertTrue(viewModel.uiState.value.isWideAngleMode)

            // Tapping focus on ultrawide and switching back to 1x via physical switch resets again
            viewModel.onFocusTap(0.60f, 0.40f, lockAeAf = false)
            assertTrue(viewModel.uiState.value.focusIndicator != null)
            viewModel.onPhysicalLensSwitched(enteringUltrawide = false)
            assertNull(viewModel.uiState.value.focusIndicator)
        } finally {
            viewModel.onCameraScreenDisposed()
        }
    }

    @Test
    fun `zoomSelectorPill shows monochrome Nothing badges triggers TextHandleMove and hides 0_6 on fallback`() {
        var hapticEvents = 0
        val recordingHaptic = object : HapticFeedback {
            override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
                if (hapticFeedbackType == HapticFeedbackType.TextHandleMove) {
                    hapticEvents++
                }
            }
        }
        val multiLenses = listOf(
            CameraLensOption.Ultrawide(0.6f),
            CameraLensOption.Wide(1.0f),
            CameraLensOption.TeleCrop(2.0f)
        )
        var activeLenses by androidx.compose.runtime.mutableStateOf<List<CameraLensOption>>(multiLenses)
        var currentZoom by mutableFloatStateOf(1.0f)

        composeRule.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalHapticFeedback provides recordingHaptic) {
                    ZoomSelectorPill(
                        lenses = activeLenses,
                        currentZoom = currentZoom,
                        hapticsEnabled = true,
                        onSelectLens = { currentZoom = it.zoomRatio }
                    )
                }
            }
        }

        composeRule.onNodeWithText("0.6").assertIsDisplayed()
        composeRule.onNodeWithText("1").assertIsDisplayed()
        composeRule.onNodeWithText("2").assertIsDisplayed()

        composeRule.onNodeWithTag("camera_zoom_stop_0.6x").performClick()
        assertEquals(0.6f, currentZoom, 0.001f)
        assertTrue("Expected TextHandleMove haptic on lens tap", hapticEvents >= 1)

        // Single-camera fallback list hides 0.6 gracefully
        activeLenses = listOf(
            CameraLensOption.Wide(1.0f),
            CameraLensOption.TeleCrop(2.0f)
        )
        currentZoom = 1.0f
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("camera_zoom_stop_0.6x").assertDoesNotExist()
        composeRule.onNodeWithTag("camera_zoom_stop_1x").assertIsDisplayed()
        composeRule.onNodeWithTag("camera_zoom_stop_2x").assertIsDisplayed()
    }

    @Test
    fun `logical multi camera bundling multi-focal array detects 0_6x even when initial minZoomRatio reports 1_0f`() {
        val result = CameraLensResolver.resolveFromDescriptors(
            descriptors = listOf(
                CameraHardwareDescriptor(
                    cameraId = "0",
                    lensFacing = CameraCharacteristics.LENS_FACING_BACK,
                    focalLengthsMm = listOf(1.8f, 4.7f),
                    sensorWidthMm = 7.1f,
                    minZoomRatio = 1.0f,
                    maxZoomRatio = 4.0f,
                    isLogicalMultiCamera = true,
                    isSelectableViaCameraX = true
                )
            ),
            defaultBackCameraId = "0"
        )

        assertEquals(MultiCameraStrategy.LOGICAL_MULTI_CAMERA, result.strategy)
        assertTrue(result.hasUltrawide)
        assertTrue(result.hasLogicalUltraWideZoom)
        assertTrue(result.availableLenses.first() is CameraLensOption.Ultrawide)
        assertTrue(result.minZoomRatio in 0.45f..0.7f)
        assertEquals(listOf("1x", "2x"), result.availableLenses.drop(1).map { it.label })
    }

    @Test
    fun `strategy B physical sub-camera lacking BACKWARD_COMPATIBLE is still resolved as 0_6x`() {
        val result = CameraLensResolver.resolveFromDescriptors(
            descriptors = listOf(
                CameraHardwareDescriptor(
                    cameraId = "0",
                    lensFacing = CameraCharacteristics.LENS_FACING_BACK,
                    focalLengthsMm = listOf(4.7f),
                    sensorWidthMm = 7.0f,
                    minZoomRatio = 1.0f,
                    maxZoomRatio = 4.0f,
                    isLogicalMultiCamera = true,
                    physicalSubCameraIds = setOf("2", "3"),
                    isSelectableViaCameraX = true
                ),
                CameraHardwareDescriptor(
                    cameraId = "3",
                    lensFacing = CameraCharacteristics.LENS_FACING_BACK,
                    focalLengthsMm = listOf(1.65f),
                    sensorWidthMm = 4.3f,
                    minZoomRatio = 1.0f,
                    maxZoomRatio = 1.0f,
                    isBackwardCompatible = false,
                    supportsPreviewResolution = false,
                    isSelectableViaCameraX = false
                )
            ),
            defaultBackCameraId = "0"
        )

        assertEquals(MultiCameraStrategy.PHYSICAL_CAMERA_SWITCH, result.strategy)
        assertEquals("3", result.ultrawideLogicalSubId)
        assertTrue(result.hasUltrawide)
        assertEquals(0.6f, result.estimatedUltrawideRatio, 0.05f)
    }

    @Test
    fun `async capabilities refresh from 1x-only to 0_6x unlocks wide zoomRatio cleanly`() {
        val app = RuntimeEnvironment.getApplication() as Application
        val container = com.kimo.application.KimoContainer(app)
        val viewModel = CameraViewModel(
            appContext = app,
            repository = container.cameraStudioRepository,
            recordingProcessor = container.cameraRecordingProcessor,
            openSourceMusicRepository = container.openSourceMusicRepository,
            isSegmentationModelInstalled = { false }
        )
        try {
            viewModel.onCapabilitiesReady(
                CameraCapabilities(
                    hasUltraWideLens = false,
                    minZoomRatio = 1.0f,
                    maxZoomRatio = 4.0f
                )
            )
            assertFalse(viewModel.uiState.value.capabilities.hasUltraWideLens)

            viewModel.onCapabilitiesReady(
                CameraCapabilities(
                    hasUltraWideLens = true,
                    minZoomRatio = 0.6f,
                    maxZoomRatio = 4.0f
                )
            )
            assertTrue(viewModel.uiState.value.capabilities.hasUltraWideLens)
            viewModel.setZoomRatio(0.6f)
            assertEquals(0.6f, viewModel.uiState.value.zoomRatio, 0.001f)
            assertTrue(viewModel.uiState.value.isWideAngleMode)
        } finally {
            viewModel.onCameraScreenDisposed()
        }
    }

    @Test
    fun `hidden OEM-blocked auxiliary ID not in physicalSubCameraIds falls back cleanly and flags unlock probe`() {
        val result = CameraLensResolver.resolveFromDescriptors(
            descriptors = listOf(
                CameraHardwareDescriptor(
                    cameraId = "0",
                    lensFacing = CameraCharacteristics.LENS_FACING_BACK,
                    focalLengthsMm = listOf(4.7f),
                    sensorWidthMm = 7.0f,
                    minZoomRatio = 1.0f,
                    maxZoomRatio = 4.0f,
                    isLogicalMultiCamera = false,
                    physicalSubCameraIds = emptySet(),
                    isSelectableViaCameraX = true
                ),
                CameraHardwareDescriptor(
                    cameraId = "2",
                    lensFacing = CameraCharacteristics.LENS_FACING_BACK,
                    focalLengthsMm = listOf(1.65f),
                    sensorWidthMm = 4.3f,
                    minZoomRatio = 1.0f,
                    maxZoomRatio = 2.0f,
                    isSelectableViaCameraX = false,
                    isHiddenFromCameraIdList = true
                )
            ),
            defaultBackCameraId = "0"
        )

        assertEquals(MultiCameraStrategy.SINGLE_CAMERA_FALLBACK, result.strategy)
        assertFalse(result.hasUltrawide)
        assertTrue(result.shouldProbeWideUnlock)
        assertEquals(listOf("1x", "2x"), result.availableLenses.map { it.label })
        assertTrue(result.diagnosticSummary.contains("id=2"))
        assertTrue(result.diagnosticSummary.contains("blocked by OS HAL"))
    }

    @Test
    fun `hidden sub-ID listed in primary physicalSubCameraIds resolves cleanly as Strategy B sub-ID switch`() {
        val result = CameraLensResolver.resolveFromDescriptors(
            descriptors = listOf(
                CameraHardwareDescriptor(
                    cameraId = "0",
                    lensFacing = CameraCharacteristics.LENS_FACING_BACK,
                    focalLengthsMm = listOf(4.7f),
                    sensorWidthMm = 7.0f,
                    minZoomRatio = 1.0f,
                    maxZoomRatio = 4.0f,
                    isLogicalMultiCamera = true,
                    physicalSubCameraIds = setOf("2"),
                    isSelectableViaCameraX = true
                ),
                CameraHardwareDescriptor(
                    cameraId = "2",
                    lensFacing = CameraCharacteristics.LENS_FACING_BACK,
                    focalLengthsMm = listOf(1.65f),
                    sensorWidthMm = 4.3f,
                    minZoomRatio = 1.0f,
                    maxZoomRatio = 2.0f,
                    isSelectableViaCameraX = false,
                    isHiddenFromCameraIdList = true
                )
            ),
            defaultBackCameraId = "0"
        )

        assertEquals(MultiCameraStrategy.PHYSICAL_CAMERA_SWITCH, result.strategy)
        assertTrue(result.hasUltrawide)
        assertEquals("2", result.ultrawideLogicalSubId)
        assertEquals(setOf("2"), result.primaryPhysicalSubIds)
        assertFalse(result.shouldProbeWideUnlock)
        assertEquals(listOf("0.6x", "1x", "2x"), result.availableLenses.map { it.label })
    }

    @Test
    fun `logical multi-resolution camera reporting initial 1_0x triggers wide unlock probe`() {
        val result = CameraLensResolver.resolveFromDescriptors(
            descriptors = listOf(
                CameraHardwareDescriptor(
                    cameraId = "0",
                    lensFacing = CameraCharacteristics.LENS_FACING_BACK,
                    focalLengthsMm = listOf(4.7f),
                    sensorWidthMm = 7.0f,
                    minZoomRatio = 1.0f,
                    maxZoomRatio = 4.0f,
                    isLogicalMultiCamera = true,
                    hasMultiResolutionStreamMap = true,
                    isSelectableViaCameraX = true
                )
            ),
            defaultBackCameraId = "0"
        )

        assertEquals(MultiCameraStrategy.SINGLE_CAMERA_FALLBACK, result.strategy)
        assertFalse(result.hasUltrawide)
        assertTrue(result.shouldProbeWideUnlock)
        assertEquals(listOf("1x", "2x"), result.availableLenses.map { it.label })
    }

    @Test
    fun `tiny-sensor macro lens with shorter raw focal length is not mistaken for 0_6x ultrawide`() {
        val result = CameraLensResolver.resolveFromDescriptors(
            descriptors = listOf(
                CameraHardwareDescriptor(
                    cameraId = "0",
                    lensFacing = CameraCharacteristics.LENS_FACING_BACK,
                    focalLengthsMm = listOf(4.7f),
                    sensorWidthMm = 7.0f, // ~24.2mm equiv
                    minZoomRatio = 1.0f,
                    maxZoomRatio = 4.0f,
                    isLogicalMultiCamera = true,
                    physicalSubCameraIds = setOf("2"),
                    isSelectableViaCameraX = true
                ),
                CameraHardwareDescriptor(
                    cameraId = "2",
                    lensFacing = CameraCharacteristics.LENS_FACING_BACK,
                    focalLengthsMm = listOf(1.9f),
                    sensorWidthMm = 2.4f, // ~28.5mm equiv macro lens (narrower than 1x!)
                    minZoomRatio = 1.0f,
                    maxZoomRatio = 1.0f,
                    isSelectableViaCameraX = false,
                    isInCameraIdList = false
                )
            ),
            defaultBackCameraId = "0"
        )

        assertEquals(MultiCameraStrategy.SINGLE_CAMERA_FALLBACK, result.strategy)
        assertFalse(result.hasUltrawide)
        assertNull(result.ultrawideLogicalSubId)
        assertEquals(listOf("1x", "2x"), result.availableLenses.map { it.label })
    }

    @Test
    fun `standalone cameraIdList wide sensor omitted from CameraX is not misrouted as logical sub-ID`() {
        val result = CameraLensResolver.resolveFromDescriptors(
            descriptors = listOf(
                CameraHardwareDescriptor(
                    cameraId = "0",
                    lensFacing = CameraCharacteristics.LENS_FACING_BACK,
                    focalLengthsMm = listOf(4.7f),
                    sensorWidthMm = 7.0f,
                    minZoomRatio = 1.0f,
                    maxZoomRatio = 4.0f,
                    isLogicalMultiCamera = false,
                    physicalSubCameraIds = emptySet(),
                    isSelectableViaCameraX = true,
                    isInCameraIdList = true
                ),
                CameraHardwareDescriptor(
                    cameraId = "2",
                    lensFacing = CameraCharacteristics.LENS_FACING_BACK,
                    focalLengthsMm = listOf(1.65f),
                    sensorWidthMm = 4.3f,
                    minZoomRatio = 1.0f,
                    maxZoomRatio = 2.0f,
                    isSelectableViaCameraX = false,
                    isInCameraIdList = true
                )
            ),
            defaultBackCameraId = "0",
            publicCameraIdList = listOf("0", "1", "2"),
            cameraXCameraIds = listOf("0", "1")
        )

        assertNull(result.ultrawideLogicalSubId)
        assertEquals("2", result.directCamera2UltrawideId)
        assertTrue(result.shouldProbeWideUnlock)
        assertTrue(result.diagnosticSummary.contains("camId=2"))
        assertTrue(result.diagnosticSummary.contains("camIds=0,1,2"))
    }
}



