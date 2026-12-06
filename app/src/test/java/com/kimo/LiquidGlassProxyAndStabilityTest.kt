package com.kimo

import android.content.Context
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.kimo.core.database.AppSettings
import com.kimo.core.database.SettingsRepository
import com.kimo.core.media.ProxyMediaManager
import com.kimo.core.media.UploadProcessingState
import com.kimo.core.model.AspectRatioPreset
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import com.kimo.core.model.MotionTemplatePreset
import com.kimo.design.tokens.KimoTheme
import com.kimo.feature.camera.effects.CameraLiveGlSurfaceProcessor
import com.kimo.features.settings.AboutScreen
import com.kimo.features.settings.HelpScreen
import com.kimo.features.settings.PrivacyPolicyScreen
import com.kimo.features.settings.SettingsScreen
import com.kimo.features.settings.TermsOfUseScreen
import com.kimo.features.settings.ThirdPartyNoticesScreen
import com.kimo.features.templates.resolveWebPreviewUrlForPreset
import com.kimo.features.upload.BulkMediaUploadSheet
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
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
class LiquidGlassProxyAndStabilityTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `app settings defaults enable faster editing and clamp drawer height to 70 percent`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val defaults = AppSettings()
        assertTrue(defaults.optimizeForFasterEditing)
        assertEquals(60, defaults.previewFrameRateCap)
        assertTrue(defaults.showTimelineWaveforms)

        val repo = SettingsRepository(context)
        repo.setTimelineHeightFraction(0.95f)
        repo.setPreviewFrameRateCap(24)
        val saved = repo.settingsFlow.first()
        assertEquals(0.70f, saved.timelineHeightFraction, 0.001f)
        assertEquals(30, saved.previewFrameRateCap)
    }

    @Test
    fun `proxy manager uses proxy for editing when enabled and preserves original for export`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = ProxyMediaManager(context)
        val origFile = File(context.filesDir, "orig_4k_test.mp4").apply { writeBytes(ByteArray(32) { 1 }) }
        val proxyFile = File(context.filesDir, "proxy_540p_test.mp4").apply { writeBytes(ByteArray(16) { 2 }) }

        val asset = MediaAsset(
            id = "asset_proxy_1",
            uri = Uri.fromFile(origFile).toString(),
            localPath = origFile.absolutePath,
            proxyPath = proxyFile.absolutePath,
            displayName = "Clip.mp4",
            mediaType = MediaType.VIDEO,
            width = 1920,
            height = 1080
        )

        val editingUri = manager.resolvePlayableModel(asset, optimizeForFasterEditing = true)
        assertEquals(Uri.fromFile(proxyFile), editingUri)

        val fullResUri = manager.resolvePlayableModel(asset, optimizeForFasterEditing = false)
        assertEquals(Uri.fromFile(origFile), fullResUri)
        assertEquals(origFile.absolutePath, asset.localPath)
        assertFalse(origFile.absolutePath == proxyFile.absolutePath)

        origFile.delete()
        proxyFile.delete()
    }

    @Test
    fun `camera live gl processor recording toggle is safe off GL thread`() {
        val processor = CameraLiveGlSurfaceProcessor()
        processor.setRecordingActive(true)
        processor.setRecordingActive(false)
    }

    @Test
    fun `template web footage resolver returns valid HTTPS mp4 URLs`() {
        val preset = MotionTemplatePreset(
            id = "tpl_cinematic_test",
            name = "Cinema Test",
            category = "Cinema",
            description = "Test",
            defaultAspect = AspectRatioPreset.PORTRAIT_9_16,
            defaultDurationSec = 10,
            motionPresetId = "ZOOM_IN_FOCUS",
            colorPresetId = "cin_teal",
            tags = listOf("Cinema")
        )
        val url = resolveWebPreviewUrlForPreset(preset)
        assertTrue(url.startsWith("https://"))
        assertTrue(url.endsWith(".mp4"))
    }

    @Test
    fun `settings help about and legal subpages render and trigger navigation`() {
        var openedHelp = false
        var openedAbout = false

        composeRule.setContent {
            KimoTheme {
                SettingsScreen(
                    settings = AppSettings(),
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
                    onOpenHelp = { openedHelp = true },
                    onOpenAbout = { openedAbout = true }
                )
            }
        }

        composeRule.onNodeWithTag("settings_optimize_faster_editing_switch")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithTag("settings_help_row")
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithTag("settings_about_row")
            .performScrollTo()
            .performClick()
        assertTrue(openedHelp)
        assertTrue(openedAbout)
    }

    @Test
    fun `help screen renders FAQs`() {
        composeRule.setContent {
            KimoTheme {
                HelpScreen(hapticsEnabled = true, onBack = {})
            }
        }
        composeRule.onNodeWithTag("help_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("help_faq_faster_editing").assertIsDisplayed()
    }

    @Test
    fun `about screen renders legal links`() {
        composeRule.setContent {
            KimoTheme {
                AboutScreen(
                    hapticsEnabled = true,
                    onOpenTerms = {},
                    onOpenThirdPartyNotices = {},
                    onOpenPrivacyPolicy = {},
                    onBack = {}
                )
            }
        }
        composeRule.onNodeWithTag("about_terms_row").assertIsDisplayed()
        composeRule.onNodeWithTag("about_third_party_row").assertIsDisplayed()
        composeRule.onNodeWithTag("about_privacy_row").assertIsDisplayed()
    }

    @Test
    fun `terms of use screen renders`() {
        composeRule.setContent {
            KimoTheme {
                TermsOfUseScreen(hapticsEnabled = true, onBack = {})
            }
        }
        composeRule.onNodeWithTag("terms_screen").assertIsDisplayed()
    }

    @Test
    fun `third party notices screen renders`() {
        composeRule.setContent {
            KimoTheme {
                ThirdPartyNoticesScreen(hapticsEnabled = true, onBack = {})
            }
        }
        composeRule.onNodeWithTag("third_party_screen").assertIsDisplayed()
    }

    @Test
    fun `privacy policy screen renders`() {
        composeRule.setContent {
            KimoTheme {
                PrivacyPolicyScreen(hapticsEnabled = true, onBack = {})
            }
        }
        composeRule.onNodeWithTag("privacy_screen").assertIsDisplayed()
    }

    @Test
    fun `bulk media upload sheet displays photos drive downloads and sd usb sources`() {
        composeRule.setContent {
            KimoTheme {
                BulkMediaUploadSheet(
                    stagedItems = emptyList(),
                    processingState = UploadProcessingState.Idle,
                    hapticsEnabled = true,
                    onDismiss = {},
                    onPickMultipleMediaUris = {},
                    onRemoveStagedItem = {},
                    onClearStaged = {},
                    onConfirmUpload = {},
                    onCancelProcessing = {}
                )
            }
        }

        composeRule.onNodeWithTag("upload_source_photos").assertIsDisplayed()
        composeRule.onNodeWithTag("upload_source_drive_files").assertIsDisplayed()
        composeRule.onNodeWithTag("upload_source_sd_usb").assertIsDisplayed()
    }
}
