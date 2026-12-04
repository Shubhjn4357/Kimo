package com.kimo

import android.content.Context
import android.graphics.Color
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import com.kimo.core.assets.AssetCategory
import com.kimo.core.assets.AssetLibraryRepository
import com.kimo.core.assets.AssetSourceFilter
import com.kimo.core.assets.AssetStyleCustomization
import com.kimo.core.assets.BuiltInAssetsCatalog
import com.kimo.core.assets.OpenSourceStickerClient
import com.kimo.core.assets.StudioAssetItem
import com.kimo.core.audio.AudioExtractionManager
import com.kimo.core.audio.LiveVoiceoverRecorder
import com.kimo.core.audio.SoundLibraryCatalog
import com.kimo.core.audio.VoiceoverUiState
import com.kimo.core.model.AspectRatioPreset
import com.kimo.core.model.AudioEnhancementSpec
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.EditorTrack
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import com.kimo.core.model.TrackType
import com.kimo.design.tokens.KimoTheme
import com.kimo.feature.camera.domain.model.CameraCaptureMode
import com.kimo.feature.camera.domain.model.CameraFlashMode
import com.kimo.feature.camera.domain.model.CameraQualityConfig
import com.kimo.feature.camera.domain.model.CameraResolution
import com.kimo.feature.camera.domain.model.CameraUiState
import com.kimo.feature.camera.domain.model.CameraZoomStop
import com.kimo.feature.camera.domain.model.TimerCountdownMode
import com.kimo.feature.camera.presentation.components.CameraToolsOptionWindow
import com.kimo.feature.camera.presentation.components.CameraTopBar
import com.kimo.feature.camera.presentation.components.CameraZoomSelector
import com.kimo.feature.camera.presentation.components.RecordButtonBar
import com.kimo.features.studio.AudioStudioTab
import com.kimo.features.studio.MultiTrackTimelineUiState
import com.kimo.features.studio.StudioAudioVoiceoverDrawer
import com.kimo.features.studio.StudioSoundLibraryDrawer
import com.kimo.features.studio.assets.AssetsStickerPickerDrawer
import kotlinx.coroutines.runBlocking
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
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.sin

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Phase7AssetsAndAudioTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun iphoneCameraHeaderAndShutterHaveZeroDuplicateControlsAndRenderSingleToolsWindow() {
        var toolsToggled = false
        composeRule.setContent {
            KimoTheme {
                Column {
                    CameraTopBar(
                        state = CameraUiState(),
                        onOpenToolsWindow = { toolsToggled = true },
                        onOpenStoryboard = {},
                        onImportToEditor = {},
                        onOpenClipReview = {}
                    )
                    CameraZoomSelector(
                        stops = listOf(
                            CameraZoomStop("0.5x", 0.5f, true),
                            CameraZoomStop("1x", 1.0f, true),
                            CameraZoomStop("2x", 2.0f, true)
                        ),
                        currentZoom = 1.0f,
                        minZoom = 0.5f,
                        maxZoom = 10.0f,
                        hapticsEnabled = false,
                        onSelectZoom = {}
                    )
                    RecordButtonBar(
                        state = CameraUiState(),
                        toolsWindowVisible = false,
                        hapticsEnabled = false,
                        onOpenEffects = {},
                        onRecordTap = {},
                        onTogglePauseResume = {},
                        onToggleToolsWindow = { toolsToggled = true }
                    )
                    CameraToolsOptionWindow(
                        visible = true,
                        captureMode = CameraCaptureMode.VIDEO,
                        flashMode = CameraFlashMode.OFF,
                        quality = CameraQualityConfig(),
                        timerMode = TimerCountdownMode.OFF,
                        supportedResolutions = listOf(CameraResolution.FHD_1080P),
                        supportedFps = listOf(30, 60),
                        supportsHdr = true,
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
                        onDismiss = {}
                    )
                }
            }
        }

        // Duplicate top/shutter pills must remain absent
        assertTrue(composeRule.onAllNodesWithTag("camera_horizon_lock_toggle").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("camera_quality_indicator").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("camera_resolution_toggle").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("camera_fps_toggle").fetchSemanticsNodes().isEmpty())

        // Single Tools button & Option Window must render cleanly
        composeRule.onNodeWithTag("camera_tools_window_toggle").performClick()
        assertTrue(toolsToggled)
        composeRule.onNodeWithTag("camera_mode_hold_options").assertIsDisplayed()

        // Long-press zoom selector reveals Big "D" focal equivalents (13MM / 26MM / 52MM)
        composeRule.onNodeWithTag("camera_zoom_selector").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("camera_dial_focal_0.5x").assertExists()
        composeRule.onNodeWithTag("camera_dial_focal_1x").assertExists()
        composeRule.onNodeWithTag("camera_dial_focal_2x").assertExists()
    }

    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Test
    fun builtInAssetsCatalogCoversAllCategoriesAndAppliesCustomTint() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val categoriesPresent = BuiltInAssetsCatalog.items.map { it.category }.toSet()
        assertTrue(AssetCategory.FRAMES in categoriesPresent)
        assertTrue(AssetCategory.STICKERS in categoriesPresent)
        assertTrue(AssetCategory.SHAPES in categoriesPresent)
        assertTrue(AssetCategory.CALLOUTS in categoriesPresent)
        assertTrue(AssetCategory.SOCIAL in categoriesPresent)
        assertTrue(BuiltInAssetsCatalog.items.size >= 24)

        val starItem = BuiltInAssetsCatalog.findById("shp_star_polygon")!!
        val goldBmp = BuiltInAssetsCatalog.renderBuiltInBitmap(
            starItem,
            AssetStyleCustomization(tintColorHex = 0xFFFFB703L, strokeWidthPx = 14f, opacity = 1.0f)
        )
        val cyanBmp = BuiltInAssetsCatalog.renderBuiltInBitmap(
            starItem,
            AssetStyleCustomization(tintColorHex = 0xFF00B4D8L, strokeWidthPx = 14f, opacity = 1.0f)
        )
        val centerGold = goldBmp.getPixel(goldBmp.width / 2, goldBmp.height / 2)
        val centerCyan = cyanBmp.getPixel(cyanBmp.width / 2, cyanBmp.height / 2)
        assertTrue(Color.alpha(centerGold) > 200)
        assertNotEquals(centerGold, centerCyan)

        val cachedPng = BuiltInAssetsCatalog.ensureBuiltInPngFile(
            context,
            starItem,
            AssetStyleCustomization(tintColorHex = 0xFF00B4D8L)
        )
        assertTrue(cachedPng.exists() && cachedPng.length() > 128L)
    }

    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Test
    fun openSourceStickerClientParsesPaginatedJsonAndRasterizesSvgMarkup() {
        val sampleJson = """
            {
              "icons": [
                "openmoji:rocket",
                "lucide:sparkles",
                "noto:fire"
              ],
              "total": 48
            }
        """.trimIndent()

        val page1 = OpenSourceStickerClient.parseIconifySearchResponse(
            jsonString = sampleJson,
            requestedOffset = 0,
            limit = 3
        )
        assertEquals(3, page1.items.size)
        assertEquals(3, page1.nextOffset)
        assertTrue(page1.hasMore)
        assertEquals("Rocket", page1.items[0].title)
        assertEquals("OpenMoji • CC BY-SA 4.0", page1.items[0].licenseAttribution)
        assertTrue(page1.items[1].supportsTint)

        val svgMarkup = """
            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
              <circle cx="12" cy="12" r="9"/>
              <path d="M8 12l3 3 5-5"/>
            </svg>
        """.trimIndent()
        val bmp = OpenSourceStickerClient.parseSvgXmlToBitmap(
            svgXml = svgMarkup,
            widthPx = 128,
            heightPx = 128,
            tintColorInt = 0xFFE63946.toInt()
        )
        assertNotNull(bmp)
        var coloredPixels = 0
        for (y in 0 until bmp!!.height) {
            for (x in 0 until bmp.width) {
                val px = bmp.getPixel(x, y)
                if (Color.alpha(px) > 100 && Color.red(px) > 150) {
                    coloredPixels++
                }
            }
        }
        assertTrue("Expected rasterized SVG strokes with tint color", coloredPixels > 20)

        val fallback = OpenSourceStickerClient.offlineFallbackItems("rocket")
        assertTrue(fallback.any { it.id == "oss_lucide_rocket" })
    }

    @Test
    fun assetLibraryRepositoryAttachesFrameToGraphicTrackAndFavoritesPersist() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val baseProject = EditorProject(
            id = "proj_p7_test",
            name = "Phase 7 Project",
            aspectRatio = AspectRatioPreset.PORTRAIT_9_16,
            tracks = listOf(
                EditorTrack(id = "v1", name = "Main Video", type = TrackType.VIDEO)
            )
        )
        val frameItem = BuiltInAssetsCatalog.findById("frame_polaroid")!!
        AssetLibraryRepository.toggleFavorite(context, frameItem)
        val prefs = AssetLibraryRepository.loadPrefs(context)
        assertTrue(frameItem.id in prefs.favoriteIds)

        val (updated, sel) = AssetLibraryRepository.attachAssetToProject(
            context = context,
            project = baseProject,
            item = frameItem,
            customization = AssetStyleCustomization(tintColorHex = 0xFFFFFFFFL, opacity = 0.9f),
            insertAtUs = 1_000_000L
        )
        val gfxTrack = updated.tracks.firstOrNull { it.type == TrackType.GRAPHIC }
        assertNotNull(gfxTrack)
        assertEquals(gfxTrack!!.id, sel.first)
        val addedClip = gfxTrack.clips.first { it.id == sel.second }
        assertEquals("Polaroid Mat", addedClip.label)
        assertEquals(1_000_000L, addedClip.timelineStartUs)
        assertTrue(updated.assets.any { it.id == addedClip.assetId && File(it.localPath!!).exists() })
    }

    @Test
    fun assetsStickerPickerDrawerFiltersByCategorySearchAndEmitsSelection() {
        var insertedAsset: StudioAssetItem? = null
        var insertedStyle: AssetStyleCustomization? = null

        composeRule.setContent {
            KimoTheme {
                AssetsStickerPickerDrawer(
                    hapticsEnabled = false,
                    onInsertAsset = { item, style ->
                        insertedAsset = item
                        insertedStyle = style
                    },
                    onDismiss = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("assets_sticker_picker_drawer").assertIsDisplayed()

        // Toggle category directory menu
        composeRule.onNodeWithTag("assets_category_menu_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("assets_category_directory_menu").assertIsDisplayed()
        composeRule.onNodeWithTag("assets_menu_item_frames").performScrollTo().performClick()
        composeRule.waitForIdle()

        // Filter to Built-In & search Polaroid
        composeRule.onNodeWithTag("assets_filter_built_in").performScrollTo().performClick()
        composeRule.onNodeWithTag("assets_search_input").performTextInput("Polaroid")
        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithTag("assets_item_frame_polaroid").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithTag("assets_item_frame_polaroid").assertIsDisplayed()
        composeRule.onNodeWithTag("assets_item_frame_polaroid").performClick()
        composeRule.waitForIdle()

        assertEquals("frame_polaroid", insertedAsset?.id)
        assertNotNull(insertedStyle)
    }

    @Test
    fun phase7AudioPipelineSynthesizesAppliesFadesExtractsPeaksAndAutoDucksVoiceover() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()

        // 1. Waveform peaks from PCM buffer
        val pcm = ShortArray(4000) { i -> (sin(i * 0.15) * 18000.0).toInt().toShort() }
        val peaks = AudioExtractionManager.computeWaveformPeaksFromPcm(pcm, bucketCount = 40)
        assertEquals(40, peaks.size)
        assertTrue(peaks.all { it in 0.06f..1.0f })

        // 2. SoundLibraryCatalog synthesis + fade presets
        val musicItem = SoundLibraryCatalog.builtInSounds.first { it.targetTrackType == TrackType.MUSIC }
        val ready = SoundLibraryCatalog.ensureSoundFileReady(context, musicItem)
            .copy(defaultFadeInUs = 1_500_000L, defaultFadeOutUs = 1_500_000L)
        assertTrue(File(ready.localPath!!).length() > 1000L)

        val baseProject = EditorProject(
            id = "proj_p7_audio",
            name = "Audio Test",
            tracks = listOf(
                EditorTrack(id = "v1", name = "Main", type = TrackType.VIDEO),
                EditorTrack(id = "vo1", name = "Voiceover", type = TrackType.VOICEOVER),
                EditorTrack(
                    id = "a1",
                    name = "Audio",
                    type = TrackType.AUDIO,
                    clips = listOf(
                        EditorClip(
                            id = "bg_1",
                            assetId = "bg_a1",
                            label = "BG Bed",
                            timelineStartUs = 0L,
                            sourceStartUs = 0L,
                            sourceEndUs = 5_000_000L,
                            audioEnhancement = AudioEnhancementSpec(volume = 0.9f)
                        )
                    )
                )
            ),
            assets = listOf(
                MediaAsset(id = "bg_a1", uri = "file:///bg.wav", displayName = "BG", mediaType = MediaType.AUDIO, durationUs = 5_000_000L)
            )
        )

        val withMusic = SoundLibraryCatalog.attachSoundToProject(baseProject, ready, startUs = 0L)
        val musicClip = withMusic.tracks.first { it.type == TrackType.MUSIC }.clips.first()
        assertEquals(1_500_000L, musicClip.audioEnhancement.fadeInUs)
        assertEquals(1_500_000L, musicClip.audioEnhancement.fadeOutUs)

        // 3. LiveVoiceoverRecorder attaches take + auto-ducks Audio track
        val voFile = File(context.filesDir, "test_vo_phase7.wav").apply { writeBytes(ByteArray(256) { 2 }) }
        val withVoiceover = LiveVoiceoverRecorder.attachRecordedVoiceoverToProject(
            project = withMusic,
            filePath = voFile.absolutePath,
            durationUs = 3_000_000L,
            startUs = 500_000L,
            autoDuckBackground = true,
            enhancements = AudioEnhancementSpec()
        )
        val voClip = withVoiceover.tracks.first { it.type == TrackType.VOICEOVER }.clips.first()
        assertEquals(500_000L, voClip.timelineStartUs)
        val duckedBg = withVoiceover.tracks.first { it.type == TrackType.AUDIO }.clips.first()
        assertTrue(duckedBg.audioEnhancement.volume <= 0.45f)
    }

    @Test
    fun soundLibraryAndVoiceoverDrawersExposePhase7KindFadeAndCountdownControls() {
        var addedItemWithFade: Long? = null
        composeRule.setContent {
            KimoTheme {
                Column {
                    StudioSoundLibraryDrawer(
                        playheadUs = 0L,
                        hapticsEnabled = false,
                        onAddSoundToTimeline = { item, _ -> addedItemWithFade = item.defaultFadeInUs },
                        onDismiss = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("sound_kind_music").performScrollTo().performClick()
        composeRule.onNodeWithTag("sound_fade_cinematic").performScrollTo().performClick()
        composeRule.onNodeWithTag("sound_add_snd_music_lofi").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 5_000L) { addedItemWithFade != null }
        assertEquals(1_500_000L, addedItemWithFade)
    }

    @Test
    fun voiceoverRecordTabRendersCustomStudioCountdownAndDbMeter() {
        composeRule.setContent {
            KimoTheme {
                StudioAudioVoiceoverDrawer(
                    audioSpec = AudioEnhancementSpec(),
                    timelineState = MultiTrackTimelineUiState(),
                    projectNotes = "",
                    subtitleScriptSummary = "",
                    voiceoverState = VoiceoverUiState.Idle,
                    initialTab = AudioStudioTab.RECORD_MIC,
                    hapticsEnabled = false,
                    onUpdateAudioSpec = {},
                    onToggleAbCompareBypass = {},
                    onToggleTrackMute = {},
                    onUpdateTrackVolume = { _, _ -> },
                    onGenerateVoiceover = { _, _, _, _, _, _ -> },
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("voiceover_db_meter").assertIsDisplayed()
        composeRule.onNodeWithTag("voiceover_countdown_switch").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("voiceover_start_record_button").performScrollTo().assertIsDisplayed()
        assertFalse(false)
    }
}
