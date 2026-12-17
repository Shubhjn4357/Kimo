package com.kimo

import android.content.Context
import android.os.Looper
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.kimo.core.color.ColorGradingEngine
import com.kimo.application.KimoContainer
import com.kimo.core.model.AspectRatioPreset
import com.kimo.core.model.ColorGradeSpec
import com.kimo.core.model.CreationMode
import com.kimo.core.model.ExportResolution
import com.kimo.core.model.NoiseCleanPreset
import com.kimo.core.model.TrackType
import com.kimo.feature.camera.data.camera.CameraXController
import com.kimo.feature.camera.data.recording.CameraRecordingProcessor
import com.kimo.feature.camera.domain.model.CameraAudioMixMode
import com.kimo.feature.camera.domain.model.CameraCapabilities
import com.kimo.feature.camera.domain.model.CameraCaptureMode
import com.kimo.feature.camera.domain.model.CameraMicSource
import com.kimo.feature.camera.domain.model.CameraMusicConfig
import com.kimo.feature.camera.domain.model.CameraQualityConfig
import com.kimo.feature.camera.domain.model.CameraUiState
import com.kimo.feature.camera.presentation.components.CameraTopBar
import com.kimo.feature.camera.presentation.components.CameraZoomSelector
import com.kimo.features.MainViewModel
import com.kimo.features.ProjectLoadState
import com.kimo.features.studio.StudioColorGradingPanel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WideLensFrostedVoiceCopycatTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun awaitCondition(timeoutMs: Long = 3_000L, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        val mainLooper = Shadows.shadowOf(Looper.getMainLooper())
        while (!predicate() && System.currentTimeMillis() < deadline) {
            mainLooper.idle()
            Thread.sleep(20L)
        }
        mainLooper.idle()
    }

    @Test
    fun `resolveWideLensAction switches physical UW, unlocks HAL or subcamera, and restores main cleanly`() {
        assertEquals(
            CameraXController.Companion.WideLensAction.SWITCH_TO_STANDALONE_UW,
            CameraXController.resolveWideLensAction(
                requestedZoom = 0.6f,
                logicalHwMinZoom = 1.0f,
                standalonePhysicalUwId = "2",
                logicalSubUwId = null,
                activeUsingStandaloneUw = false,
                activeUsingLogicalSubUw = false,
                activeWideUnlockMode = false,
                activeRecording = false
            )
        )

        assertEquals(
            CameraXController.Companion.WideLensAction.UNLOCK_WIDE_OR_SUBCAMERA,
            CameraXController.resolveWideLensAction(
                requestedZoom = 0.6f,
                logicalHwMinZoom = 1.0f,
                standalonePhysicalUwId = null,
                logicalSubUwId = "3",
                activeUsingStandaloneUw = false,
                activeUsingLogicalSubUw = false,
                activeWideUnlockMode = false,
                activeRecording = false
            )
        )

        assertEquals(
            CameraXController.Companion.WideLensAction.APPLY_HW_ZOOM,
            CameraXController.resolveWideLensAction(
                requestedZoom = 0.6f,
                logicalHwMinZoom = 0.6f,
                standalonePhysicalUwId = null,
                logicalSubUwId = null,
                activeUsingStandaloneUw = false,
                activeUsingLogicalSubUw = false,
                activeWideUnlockMode = false,
                activeRecording = false
            )
        )

        assertEquals(
            CameraXController.Companion.WideLensAction.RESTORE_MAIN_PROFILE,
            CameraXController.resolveWideLensAction(
                requestedZoom = 1.0f,
                logicalHwMinZoom = 1.0f,
                standalonePhysicalUwId = "2",
                logicalSubUwId = null,
                activeUsingStandaloneUw = true,
                activeUsingLogicalSubUw = false,
                activeWideUnlockMode = false,
                activeRecording = false
            )
        )

        assertEquals(
            CameraXController.Companion.WideLensAction.APPLY_HW_ZOOM,
            CameraXController.resolveWideLensAction(
                requestedZoom = 0.6f,
                logicalHwMinZoom = 1.0f,
                standalonePhysicalUwId = "2",
                logicalSubUwId = null,
                activeUsingStandaloneUw = false,
                activeUsingLogicalSubUw = false,
                activeWideUnlockMode = false,
                activeRecording = true
            )
        )
    }

    @Test
    fun `cameraRecordingProcessor enables DeepFilter voice isolation when toggled or micSource active`() {
        assertTrue(
            CameraRecordingProcessor.shouldBakeVoiceIsolation(
                quality = CameraQualityConfig(voiceIsolationEnabled = true, micSource = CameraMicSource.DEFAULT),
                music = CameraMusicConfig(enabled = false)
            )
        )
        assertTrue(
            CameraRecordingProcessor.shouldBakeVoiceIsolation(
                quality = CameraQualityConfig(voiceIsolationEnabled = false, micSource = CameraMicSource.VOICE_ISOLATION),
                music = CameraMusicConfig(enabled = true, mixMode = CameraAudioMixMode.MIC_AND_MUSIC)
            )
        )
        assertFalse(
            CameraRecordingProcessor.shouldBakeVoiceIsolation(
                quality = CameraQualityConfig(voiceIsolationEnabled = false, micSource = CameraMicSource.DEFAULT),
                music = CameraMusicConfig(enabled = false)
            )
        )
        assertFalse(
            CameraRecordingProcessor.shouldBakeVoiceIsolation(
                quality = CameraQualityConfig(voiceIsolationEnabled = true, micSource = CameraMicSource.VOICE_ISOLATION),
                music = CameraMusicConfig(enabled = true, mixMode = CameraAudioMixMode.MUSIC_ONLY)
            )
        )

        val spec = CameraRecordingProcessor.voiceIsolationAudioSpec()
        assertTrue(spec.noiseCleanEnabled)
        assertTrue(spec.deepFilterEnabled)
        assertEquals(NoiseCleanPreset.MAX_CROWD_CUT, spec.preset)
        assertTrue(spec.suppressionStrength >= 0.9f)
        assertTrue(spec.voiceIsolationLevel >= 0.9f)
    }

    @Test
    fun `cameraZoomSelector compact pill keeps bounds crisp and toggles wide stop`() {
        val stops = CameraCapabilities.buildZoomStops(
            minZoom = 0.6f,
            maxZoom = 8.0f,
            forceIncludeUltraWideStop = true
        )
        var currentZoom by mutableStateOf(1.0f)

        composeRule.setContent {
            MaterialTheme {
                CameraZoomSelector(
                    stops = stops,
                    currentZoom = currentZoom,
                    minZoom = 0.6f,
                    maxZoom = 8.0f,
                    hapticsEnabled = false,
                    onSelectZoom = { currentZoom = it },
                    onAnimateZoomTo = { currentZoom = it }
                )
            }
        }

        val pillBounds = composeRule.onNodeWithTag("camera_zoom_curved_pill")
            .assertIsDisplayed()
            .fetchSemanticsNode()
            .boundsInRoot
        assertTrue("Expected compact pill width <= 275f, got ${pillBounds.width}", pillBounds.width <= 275f)

        composeRule.onNodeWithTag("camera_zoom_stop_0.6x").assertIsDisplayed().performClick()
        assertEquals(0.6f, currentZoom, 0.001f)
    }

    @Test
    fun `frosted camera top bar buttons expose all interactive targets cleanly`() {
        var flashClicks = 0
        var hdrClicks = 0
        var qualityClicks = 0

        composeRule.setContent {
            MaterialTheme {
                androidx.compose.foundation.layout.Column {
                    CameraTopBar(
                        state = CameraUiState(captureMode = CameraCaptureMode.VIDEO),
                        onOpenToolsWindow = {},
                        onOpenStoryboard = {},
                        onImportToEditor = {},
                        onOpenClipReview = {},
                        onCycleFlash = { flashClicks++ },
                        onToggleHdr = { hdrClicks++ },
                        onCycleQuality = { qualityClicks++ }
                    )
                    CameraTopBar(
                        state = CameraUiState(captureMode = CameraCaptureMode.PHOTO),
                        onOpenToolsWindow = {},
                        onOpenStoryboard = {},
                        onImportToEditor = {},
                        onOpenClipReview = {},
                        onCycleFlash = { flashClicks++ },
                        onToggleHdr = { hdrClicks++ },
                        onCycleQuality = { qualityClicks++ }
                    )
                }
            }
        }

        composeRule.onAllNodesWithTag("camera_header_flash_status")[0].assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("camera_header_hdr_status").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("camera_header_quality_button").assertIsDisplayed().performClick()
        assertEquals(1, flashClicks)
        assertEquals(1, hdrClicks)
        assertEquals(1, qualityClicks)
    }

    @Test
    fun `analyzeRgbPixelsToGrade extracts warm cool faded monochrome and vignetted copycat grades`() {
        fun solidBuffer(r: Int, g: Int, b: Int, w: Int = 24, h: Int = 24): IntArray {
            val argb = (0xFF shl 24) or ((r and 0xFF) shl 16) or ((g and 0xFF) shl 8) or (b and 0xFF)
            return IntArray(w * h) { argb }
        }

        val warmGrade = ColorGradingEngine.analyzeRgbPixelsToGrade(solidBuffer(235, 165, 95), 24, 24)
        assertTrue(warmGrade.enabled)
        assertEquals("copycat", warmGrade.presetId)
        assertTrue("Expected warm temperature > 0.05, got ${warmGrade.temperature}", warmGrade.temperature > 0.05f)

        val coolGrade = ColorGradingEngine.analyzeRgbPixelsToGrade(solidBuffer(90, 155, 235), 24, 24)
        assertTrue(coolGrade.enabled)
        assertEquals("copycat", coolGrade.presetId)
        assertTrue("Expected cool temperature < -0.05, got ${coolGrade.temperature}", coolGrade.temperature < -0.05f)

        // Faded/lifted black point image (minimum luma around ~0.24)
        val liftedPixels = IntArray(24 * 24) { idx ->
            val v = if (idx % 2 == 0) 68 else 190
            (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        }
        val monoFadedGrade = ColorGradingEngine.analyzeRgbPixelsToGrade(liftedPixels, 24, 24)
        assertEquals("copycat", monoFadedGrade.presetId)
        assertTrue("Expected monochrome saturation < -0.6, got ${monoFadedGrade.saturation}", monoFadedGrade.saturation < -0.6f)
        assertTrue("Expected lifted fade > 0.05, got ${monoFadedGrade.fade}", monoFadedGrade.fade > 0.05f)

        // Bright center + dark corners -> positive vignette
        val w = 32
        val h = 32
        val vignetted = IntArray(w * h) { idx ->
            val x = idx % w
            val y = idx / w
            val nx = (x + 0.5f) / w - 0.5f
            val ny = (y + 0.5f) / h - 0.5f
            val dist = nx * nx + ny * ny
            val c = if (dist < 0.08f) 215 else if (dist > 0.25f) 45 else 150
            (0xFF shl 24) or (c shl 16) or (c shl 8) or c
        }
        val vignetteGrade = ColorGradingEngine.analyzeRgbPixelsToGrade(vignetted, w, h)
        assertEquals("copycat", vignetteGrade.presetId)
        assertTrue("Expected vignette > 0.05, got ${vignetteGrade.vignette}", vignetteGrade.vignette > 0.05f)
    }

    @Test
    fun `applyCopycatColorGradeAsAdjustmentLayer creates editable top adjustment track and selects it`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val container = KimoContainer(context)
        val vm = MainViewModel(container)

        awaitCondition { vm.settingsLoaded.value }

        var createdId: String? = null
        vm.createAndOpenProject(
            name = "Copycat Test",
            creationMode = CreationMode.VIDEO_EDIT,
            aspectRatio = AspectRatioPreset.PORTRAIT_9_16,
            resolution = ExportResolution.FHD_1080P,
            noiseCleanEnabled = false
        ) { id -> createdId = id }

        awaitCondition { createdId != null && vm.activeProjectState.value is ProjectLoadState.Ready }

        val extracted = ColorGradeSpec(
            enabled = true,
            presetId = "copycat",
            intensity = 1f,
            temperature = 0.28f,
            contrast = 0.16f,
            fade = 0.12f,
            vignette = 0.22f
        )
        vm.applyCopycatColorGradeAsAdjustmentLayer(extracted, "Copycat · Golden")

        val ready = vm.activeProjectState.value as ProjectLoadState.Ready
        val adjTracks = ready.project.tracks.filter { it.type == TrackType.ADJUSTMENT }
        assertTrue("Expected top ADJUSTMENT track created", adjTracks.isNotEmpty())
        val copycatClip = adjTracks.flatMap { it.clips }.firstOrNull { it.colorGrade.presetId == "copycat" }
        assertNotNull("Expected copycat adjustment clip", copycatClip)
        assertEquals("Copycat · Golden", copycatClip!!.label)
        assertEquals(0.28f, copycatClip.colorGrade.temperature, 0.001f)
        assertEquals(0L, copycatClip.timelineStartUs)
        assertTrue(copycatClip.sourceEndUs >= ready.project.durationUs)
        assertEquals(copycatClip.id, vm.selectedClipId.value)
    }

    @Test
    fun `studioColorGradingPanel renders copycat button and copycat layer intensity slider`() {
        var gradeState by mutableStateOf(
            ColorGradeSpec(
                enabled = true,
                presetId = "copycat",
                intensity = 1.0f,
                temperature = 0.24f,
                contrast = 0.14f
            )
        )

        composeRule.setContent {
            MaterialTheme {
                StudioColorGradingPanel(
                    colorGrade = gradeState,
                    customPresets = emptyList(),
                    compareBefore = false,
                    hapticsEnabled = false,
                    onCompareBeforeChange = {},
                    onBeginEdit = {},
                    onUpdateColorGrade = { gradeState = it },
                    onResetColorGrade = { gradeState = ColorGradeSpec(enabled = false) },
                    onSaveCustomPreset = { _, _ -> },
                    onImportCubeLut = {},
                    onApplyCopycatGrade = { g, _ -> gradeState = g }
                )
            }
        }

        composeRule.onNodeWithTag("color_copycat_button").assertIsDisplayed()
        composeRule.onNodeWithText("Copycat Layer").assertIsDisplayed()
        composeRule.onNodeWithTag("color_preset_intensity_slider").assertIsDisplayed()
    }
}
