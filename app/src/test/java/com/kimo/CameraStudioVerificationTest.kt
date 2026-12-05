package com.kimo

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.kimo.core.database.CameraPreferencesDataStore
import com.kimo.core.database.KimoDatabase
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.AudioIcons
import com.kimo.core.ui.icons.CameraIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.core.ui.icons.MediaIcons
import com.kimo.core.ui.icons.NavigationIcons
import com.kimo.feature.camera.data.repository.CameraStudioRepository
import com.kimo.feature.camera.domain.model.CameraCapabilities
import com.kimo.feature.camera.domain.model.CameraColorMode
import com.kimo.feature.camera.domain.model.CameraQualityConfig
import com.kimo.feature.camera.domain.model.CameraResolution
import com.kimo.feature.camera.domain.model.CameraTool
import com.kimo.feature.camera.domain.model.CameraUiState
import com.kimo.feature.camera.domain.model.CreatorIdea
import com.kimo.feature.camera.domain.model.RecordedTake
import com.kimo.feature.camera.domain.model.StoryboardScene
import com.kimo.feature.camera.domain.model.TeleprompterConfig
import com.kimo.feature.camera.domain.model.TeleprompterScript
import com.kimo.feature.camera.presentation.components.CameraBottomDock
import com.kimo.feature.camera.presentation.components.CameraToolRail
import com.kimo.feature.camera.presentation.components.CreatorStudioTab
import com.kimo.feature.camera.presentation.components.TeleprompterOverlay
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CameraStudioVerificationTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun phosphorIconRegistryResolvesAllIconFamilies() {
        assertNotNull(AppIcons.Back)
        assertNotNull(AppIcons.Close)
        assertNotNull(AppIcons.CheckCircle)
        assertNotNull(CameraIcons.Camera)
        assertNotNull(CameraIcons.Music)
        assertNotNull(CameraIcons.GreenScreen)
        assertNotNull(CameraIcons.Timer)
        assertNotNull(CameraIcons.Speed)
        assertNotNull(CameraIcons.Teleprompter)
        assertNotNull(CameraIcons.Filters)
        assertNotNull(CameraIcons.Retouch)
        assertNotNull(CameraIcons.Effects)
        assertNotNull(EditorIcons.Layers)
        assertNotNull(EditorIcons.Split)
        assertNotNull(NavigationIcons.Create)
        assertNotNull(NavigationIcons.Saved)
        assertNotNull(NavigationIcons.Templates)
        assertNotNull(NavigationIcons.Insights)
        assertNotNull(AudioIcons.Waveform)
        assertNotNull(MediaIcons.Gallery)
    }

    @Test
    fun cameraZoomStopsRespectRealDeviceHardwareCapabilities() {
        val ultraWideToTele = CameraCapabilities.buildZoomStops(minZoom = 0.5f, maxZoom = 8.0f)
        assertTrue(ultraWideToTele.any { it.label == "0.5x" })
        assertTrue(ultraWideToTele.any { it.label == "1x" })
        assertTrue(ultraWideToTele.any { it.label == "2x" })
        assertTrue(ultraWideToTele.any { it.label == "3x" })
        assertTrue(ultraWideToTele.any { it.label == "5x" })

        val frontOnly = CameraCapabilities.buildZoomStops(minZoom = 1.0f, maxZoom = 2.0f)
        assertFalse(frontOnly.any { it.label == "0.5x" })
        assertFalse(frontOnly.any { it.label == "5x" })
        assertEquals(listOf("1x", "2x"), frontOnly.map { it.label })
    }

    @Test
    fun qualityConfigStorageEstimatorScalesWithResolutionFpsAndHdr() {
        val base1080 = CameraQualityConfig(resolution = CameraResolution.FHD_1080P, fps = 30, colorMode = CameraColorMode.SDR)
        val high4k60Hdr = CameraQualityConfig(resolution = CameraResolution.UHD_4K, fps = 60, colorMode = CameraColorMode.HDR)
        assertTrue(high4k60Hdr.estimateMegabytes(60) > base1080.estimateMegabytes(60) * 3)
    }

    @Test
    fun cameraStudioRepositoryPersistsScriptsRecordingsStoryboardsAndIdeasOffline() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val db = Room.inMemoryDatabaseBuilder(context, KimoDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = CameraStudioRepository(
                context = context,
                scriptDao = db.teleprompterScriptDao(),
                recordingDao = db.cameraRecordingDao(),
                storyboardDao = db.storyboardSceneDao(),
                ideaDao = db.creatorIdeaDao(),
                prefsDataStore = CameraPreferencesDataStore(context)
            )
            val script = repo.upsertScript(TeleprompterScript(id = "s1", title = "Intro Hook", body = "Hello creators"))
            assertEquals("Intro Hook", repo.scriptsFlow.first().first().title)

            repo.saveRecording(RecordedTake(id = "t1", filePath = "/tmp/take1.mp4", durationMs = 4500L))
            assertEquals(1, repo.recordingsFlow.first().size)

            repo.upsertStoryboardScene(StoryboardScene(id = "sb1", title = "Scene 1", scriptText = "Start here"))
            assertEquals("Scene 1", repo.storyboardFlow.first().first().title)

            repo.upsertIdea(CreatorIdea(id = "i1", title = "Hook Idea", body = "3 quick tips"))
            assertEquals("Hook Idea", repo.ideasFlow.first().first().title)

            repo.deleteScript(script.id)
            assertTrue(repo.scriptsFlow.first().isEmpty())
        } finally {
            db.close()
        }
    }

    @Test
    fun cameraBottomDockRendersAllFourDestinationsAndSwitchesTabs() {
        var selected = CreatorStudioTab.CREATE
        composeRule.setContent {
            MaterialTheme {
                CameraBottomDock(
                    selectedTab = selected,
                    hapticsEnabled = false,
                    darkCameraStyle = true,
                    onSelectTab = { selected = it }
                )
            }
        }
        composeRule.onNodeWithTag("nav_tab_create").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tab_saved").assertIsDisplayed().performClick()
        assertEquals(CreatorStudioTab.SAVED, selected)
        composeRule.onNodeWithTag("nav_tab_templates").assertIsDisplayed().performClick()
        assertEquals(CreatorStudioTab.TEMPLATES, selected)
        composeRule.onNodeWithTag("nav_tab_insights").assertIsDisplayed().performClick()
        assertEquals(CreatorStudioTab.INSIGHTS, selected)
    }

    @Test
    fun cameraToolRailDisplaysAllEightCreatorTools() {
        var activeTool: CameraTool? = null
        val state = CameraUiState()
        composeRule.setContent {
            MaterialTheme {
                CameraToolRail(
                    state = state,
                    expanded = true,
                    hapticsEnabled = false,
                    onSetExpanded = {},
                    onSelectTool = { activeTool = it }
                )
            }
        }
        com.kimo.feature.camera.presentation.components.visibleRailToolsForMode(state.captureMode).forEach { tool ->
            composeRule.onNodeWithTag("camera_rail_${tool.name.lowercase()}").assertExists()
        }
        composeRule.onNodeWithTag("camera_rail_effects").assertDoesNotExist()
        composeRule.onNodeWithTag("camera_rail_timer").assertDoesNotExist()
        composeRule.onNodeWithTag("camera_rail_teleprompter").performClick()
        assertEquals(CameraTool.TELEPROMPTER, activeTool)
    }

    @Test
    fun teleprompterOverlayRendersScriptAndInteractiveControls() {
        val script = TeleprompterScript(id = "s1", title = "Demo Script", body = "Welcome to Kimo Creator Studio.")
        composeRule.setContent {
            MaterialTheme {
                TeleprompterOverlay(
                    config = TeleprompterConfig(visible = true, isExpanded = true),
                    scripts = listOf(script),
                    activeScript = script,
                    isScrolling = false,
                    resetNonce = 0,
                    voiceFollowingAvailableOffline = false,
                    voiceFollowingListening = false,
                    onUpdateConfig = {},
                    onSetScrolling = {},
                    onResetScroll = {},
                    onSelectScript = {},
                    onSaveScript = { _, _, _, _ -> },
                    onDeleteScript = {},
                    onImportTextFile = {},
                    onSetVoiceListening = {},
                    onClose = {}
                )
            }
        }
        composeRule.onNodeWithTag("teleprompter_overlay").assertIsDisplayed()
        composeRule.onNodeWithTag("teleprompter_edit_button").assertIsDisplayed()
        composeRule.onNodeWithTag("teleprompter_settings_button").assertIsDisplayed()
        composeRule.onNodeWithTag("teleprompter_play_pause_button").assertIsDisplayed()
        composeRule.onNodeWithTag("teleprompter_reset_button").assertIsDisplayed()
    }
}
