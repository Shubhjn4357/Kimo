package com.kimo

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import com.kimo.application.KimoContainer
import com.kimo.core.database.CameraPreferencesDataStore
import com.kimo.core.model.AspectRatioPreset
import com.kimo.core.model.TrackType
import com.kimo.design.tokens.KimoTheme
import com.kimo.feature.camera.domain.model.BuiltInTitleCards
import com.kimo.feature.camera.domain.model.CameraCaptureMode
import com.kimo.feature.camera.domain.model.CameraQualityConfig
import com.kimo.feature.camera.domain.model.CameraResolution
import com.kimo.feature.camera.domain.model.CameraUiState
import com.kimo.feature.camera.domain.model.RecordedTake
import com.kimo.feature.camera.domain.model.TeleprompterConfig
import com.kimo.feature.camera.domain.model.TimerCountdownMode
import com.kimo.feature.camera.presentation.components.CameraModeCarousel
import com.kimo.feature.camera.presentation.components.ClipReviewSheet
import com.kimo.features.projects.ProjectsScreen
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Phase6CameraAndProjectsTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun cameraPreferencesDataStoreDefaultsToUnlimitedDurationAndPersistsTeleprompterAndHLock(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dataStore = CameraPreferencesDataStore(context)

        val initial = dataStore.prefsFlow.first()
        assertEquals(0, initial.quality.maxDurationSeconds)

        dataStore.saveQuality(CameraQualityConfig(horizontalLockEnabled = true, maxDurationSeconds = 0))
        dataStore.saveTeleprompter(
            TeleprompterConfig(
                horizontalOffsetFraction = 0.14f,
                heightDp = 240f
            )
        )

        val updated = dataStore.prefsFlow.first()
        assertTrue(updated.quality.horizontalLockEnabled)
        assertEquals(0, updated.quality.maxDurationSeconds)
        assertEquals(0.14f, updated.teleprompter.horizontalOffsetFraction, 0.005f)
        assertEquals(240f, updated.teleprompter.heightDp, 0.5f)
    }

    @Test
    fun recordingProcessorEmitsEditableOpenerTextClipAndHonorsPerTakeTrimBounds(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val container = KimoContainer(context)
        val tempTakeFile = File(container.cameraRecordingProcessor.recordingsDirectory(), "test_take_phase6.mp4").apply {
            writeBytes(ByteArray(256) { 1 })
        }

        val openerState = CameraUiState(
            activeOpenerId = BuiltInTitleCards.cards.first().id,
            customOpenerTitle = "Custom Hook Title",
            customOpenerSubtitle = "Tap to edit text",
            customOpenerDurationSec = 5
        )
        val trimmedTake = RecordedTake(
            id = "take_trim_1",
            filePath = tempTakeFile.absolutePath,
            durationMs = 8_000L,
            trimStartMs = 1_500L,
            trimEndMs = 5_500L,
            width = 1080,
            height = 1920,
            fps = 30
        )

        val project = container.cameraRecordingProcessor.buildEditorProjectFromTakes(
            projectName = "Phase6 Opener Project",
            takes = listOf(trimmedTake),
            aspectRatio = AspectRatioPreset.PORTRAIT_9_16,
            resolution = CameraResolution.FHD_1080P,
            fps = 30,
            activeOpener = openerState.activeOpener
        )

        val videoClip = project.tracks.first { it.type == TrackType.VIDEO }.clips.first()
        assertEquals(1_500_000L, videoClip.sourceStartUs)
        assertEquals(5_500_000L, videoClip.sourceEndUs)
        assertEquals(4_000_000L, project.durationUs)

        val textTrack = project.tracks.firstOrNull { it.type == TrackType.TEXT }
        assertNotNull("Opener should emit an editable TrackType.TEXT track", textTrack)
        val openerClip = textTrack!!.clips.first()
        assertTrue(openerClip.label.contains("Custom Hook Title"))
        assertTrue(openerClip.label.contains("Tap to edit text"))
        assertEquals(4_000_000L, openerClip.sourceEndUs)
        assertNotNull(openerClip.textStyle)
    }

    @Test
    fun cameraModeCarouselSupportsSwitchAndHoldQuickOptions() {
        var mode = CameraCaptureMode.VIDEO
        composeRule.setContent {
            KimoTheme {
                CameraModeCarousel(
                    currentMode = mode,
                    maxSlowMoFps = 120,
                    quality = CameraQualityConfig(),
                    supportedResolutions = listOf(CameraResolution.HD_720P, CameraResolution.FHD_1080P),
                    supportedFps = listOf(30, 60),
                    timerMode = TimerCountdownMode.OFF,
                    hapticsEnabled = false,
                    onSelectMode = { mode = it },
                    onCycleResolution = {},
                    onCycleFps = {},
                    onToggleHorizontalLock = {},
                    onCycleTimer = {}
                )
            }
        }

        composeRule.onNodeWithTag("camera_capture_mode_strip").assertIsDisplayed()
        composeRule.onNodeWithTag("camera_mode_photo").performClick()
        assertEquals(CameraCaptureMode.PHOTO, mode)

        composeRule.onNodeWithTag("camera_mode_video").performTouchInput { longClick() }
        composeRule.onNodeWithTag("camera_mode_hold_options").assertIsDisplayed()
    }

    @Test
    fun clipReviewSheetRendersStudioControlsAndTrimSliders() {
        val sampleTake = RecordedTake(
            id = "take_ui_1",
            filePath = "/nonexistent_sample.mp4",
            durationMs = 5_000L,
            width = 1080,
            height = 1920,
            fps = 30
        )
        composeRule.setContent {
            KimoTheme {
                ClipReviewSheet(
                    takes = listOf(sampleTake),
                    onRetakeLast = {},
                    onDeleteTake = {},
                    onReorderTake = { _, _ -> },
                    onTrimTake = { _, _, _ -> },
                    onContinueRecording = {},
                    onEditInFullEditor = {},
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithTag("camera_clip_review_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("clip_review_dynamic_preview").assertIsDisplayed()
        composeRule.onNodeWithTag("camera_continue_recording_button").assertIsDisplayed()
        composeRule.onNodeWithTag("camera_open_in_editor_button").assertIsDisplayed()
        composeRule.onNodeWithTag("clip_review_trim_start_slider").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("clip_review_trim_end_slider").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun projectsScreenRoundedFabOpensUploadAndPromptMenuOptions() {
        var uploadOpened = false
        var promptOpened = false
        composeRule.setContent {
            KimoTheme {
                ProjectsScreen(
                    projects = emptyList(),
                    hapticsEnabled = false,
                    onOpenUploadDrawer = { uploadOpened = true },
                    onOpenPromptDrawer = { promptOpened = true },
                    onOpenProject = {},
                    onRenameProject = { _, _ -> },
                    onDuplicateProject = {},
                    onDeleteProject = {}
                )
            }
        }

        composeRule.onNodeWithTag("projects_fab_add").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("projects_fab_menu").assertIsDisplayed()
        composeRule.onNodeWithTag("projects_menu_upload").assertIsDisplayed().performClick()
        assertTrue(uploadOpened)

        composeRule.onNodeWithTag("projects_fab_add").performClick()
        composeRule.onNodeWithTag("projects_menu_prompt").assertIsDisplayed().performClick()
        assertTrue(promptOpened)
    }

    @Test
    fun oriserveHinglishModelsUseVerifiedHuggingFaceOnnxUrlsInRegistryAndCatalog() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val container = KimoContainer(context)

        val swift = container.modelRegistryRepository.catalog.first { it.id == "oriserve_hinglish_swift_onnx" }
        val apex = container.modelRegistryRepository.catalog.first { it.id == "oriserve_hinglish_apex_onnx" }

        assertTrue(swift.downloadUrl.contains("di12355/whisper-hinglish-swift-onnx"))
        assertTrue(apex.downloadUrl.contains("onnx-community/Whisper-Hindi2Hinglish-Apex-ONNX"))
        assertFalse(swift.downloadUrl.contains("Oriserve/Whisper-Hindi2Hinglish-"))
        assertFalse(apex.downloadUrl.contains("Oriserve/Whisper-Hindi2Hinglish-"))

        val swiftMarketplace = container.modelMarketplaceRepository.findSpec("oriserve_hinglish_swift_onnx")
        val apexMarketplace = container.modelMarketplaceRepository.findSpec("oriserve_hinglish_apex_onnx")
        assertTrue(swiftMarketplace?.downloadUrl?.contains("di12355/whisper-hinglish-swift-onnx") == true)
        assertTrue(apexMarketplace?.downloadUrl?.contains("onnx-community/Whisper-Hindi2Hinglish-Apex-ONNX") == true)
    }
}
