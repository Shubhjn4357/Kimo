package com.kimo

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.test.core.app.ApplicationProvider
import com.kimo.core.ai.AiAnalysisMode
import com.kimo.core.ai.AiAnalysisUiState
import com.kimo.core.ai.AiAutoEditOptions
import com.kimo.core.ai.AiAutoEditVibe
import com.kimo.core.ai.AiBrollCue
import com.kimo.core.ai.AiGifStickerCue
import com.kimo.core.ai.AiPunchInCue
import com.kimo.core.ai.AiSfxCue
import com.kimo.core.ai.AiTextCalloutCue
import com.kimo.core.ai.AutonomousAiEditBlueprint
import com.kimo.core.ai.AutonomousAiEditPipeline
import com.kimo.core.ai.AutonomousAiEditReport
import com.kimo.core.ai.DepthTypographySuggestion
import com.kimo.core.ai.ResolvedAutonomousAssets
import com.kimo.core.ai.ResolvedBrollAsset
import com.kimo.core.ai.ResolvedGifStickerAsset
import com.kimo.core.ai.ResolvedMusicAsset
import com.kimo.core.ai.ResolvedSfxAsset
import com.kimo.core.ai.VideoContextDigest
import com.kimo.core.assets.AssetCategory
import com.kimo.core.assets.BuiltInAssetsCatalog
import com.kimo.core.assets.GiphyMediaClient
import com.kimo.core.audio.SoundLibraryCatalog
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.EditorTrack
import com.kimo.core.model.KeyframeProperty
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import com.kimo.core.model.SubtitleCue
import com.kimo.core.model.TrackType
import com.kimo.core.motion.MotionPresetId
import com.kimo.core.motion.VisualEffectPresetId
import com.kimo.design.tokens.KimoTheme
import com.kimo.features.studio.StudioAiAnalyzeDrawer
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
@Config(sdk = [36])
class AutonomousAiPipelineAndGiphyTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `giphy client parses gif and sticker payloads and treats default placeholder as unconfigured`() {
        assertFalse(
            "Blank GIPHY_API_KEY should be treated as unconfigured",
            GiphyMediaClient.isUsableKey("")
        )
        assertFalse(
            "Placeholder GIPHY_API_KEY should be treated as unconfigured so free fallback runs cleanly",
            GiphyMediaClient.isUsableKey("GIPHY_API_KEY_DEFAULT_VALUE")
        )
        assertTrue(
            "Non-placeholder GIPHY_API_KEY should be treated as configured",
            GiphyMediaClient.isUsableKey("live_giphy_api_key_sample")
        )

        val sampleJson = """
            {
              "data": [
                {
                  "id": "abc123",
                  "title": "Fire Reaction GIF",
                  "images": {
                    "fixed_height": {
                      "url": "https://media.giphy.com/media/abc123/200.gif",
                      "width": "320",
                      "height": "200"
                    },
                    "fixed_height_small": {
                      "url": "https://media.giphy.com/media/abc123/100.gif",
                      "width": "160",
                      "height": "100"
                    }
                  }
                }
              ]
            }
        """.trimIndent()

        val gifs = GiphyMediaClient.parseGiphyResponse(sampleJson, isSticker = false)
        assertEquals(1, gifs.size)
        assertEquals("giphy_gif_abc123", gifs.first().id)
        assertEquals("Fire Reaction", gifs.first().title)
        assertEquals(AssetCategory.GIFS, gifs.first().category)
        assertTrue(gifs.first().isAnimated)
        assertEquals("Powered by GIPHY", gifs.first().licenseAttribution)

        val stickers = GiphyMediaClient.parseGiphyResponse(sampleJson, isSticker = true)
        assertEquals(1, stickers.size)
        assertEquals("giphy_stk_abc123", stickers.first().id)
        assertEquals(AssetCategory.ANIMATED, stickers.first().category)
    }

    @Test
    fun `autonomous ai pipeline applies full multi-layer edit atomically with ducked music, sfx, broll, gifs, fx and titles`() = runBlocking {
        val context: Context = ApplicationProvider.getApplicationContext()
        val mainAsset = MediaAsset(
            id = "asset_main",
            uri = "file:///tmp/main.mp4",
            displayName = "Vlog Clip",
            mediaType = MediaType.VIDEO,
            durationUs = 10_000_000L,
            width = 1080,
            height = 1920
        )
        val brollAsset = MediaAsset(
            id = "asset_broll",
            uri = "file:///tmp/tokyo.mp4",
            displayName = "Tokyo Street",
            mediaType = MediaType.VIDEO,
            durationUs = 6_000_000L,
            width = 1080,
            height = 1920
        )
        val project = EditorProject(
            id = "proj_auto_ai",
            name = "Tokyo Coffee Vlog",
            assets = listOf(mainAsset),
            tracks = listOf(
                EditorTrack(
                    id = "track_vid",
                    name = "Video",
                    type = TrackType.VIDEO,
                    clips = listOf(
                        EditorClip(
                            id = "clip_1",
                            assetId = mainAsset.id,
                            timelineStartUs = 0L,
                            sourceStartUs = 0L,
                            sourceEndUs = 10_000_000L
                        )
                    )
                )
            ),
            subtitles = listOf(
                SubtitleCue(
                    id = "cue_1",
                    startUs = 1_000_000L,
                    endUs = 4_000_000L,
                    originalText = "Welcome to morning coffee in Tokyo"
                )
            )
        )

        val tempMusic = File(context.cacheDir, "ai_test_music.wav").apply {
            writeBytes(ByteArray(2048) { 1 })
        }
        val readySfx = SoundLibraryCatalog.ensureSoundFileReady(
            context,
            SoundLibraryCatalog.builtInSounds.first()
        )
        val builtInSticker = BuiltInAssetsCatalog.items.first()

        val blueprint = AutonomousAiEditBlueprint(
            summary = "Applied cinematic Tokyo vlog grade, halation, beat-synced punch-ins, B-roll, SFX & ducked lo-fi.",
            detectedTopic = "Tokyo Coffee Vlog",
            detectedMood = "Warm",
            colorPresetId = "film_fuji_pastel",
            colorIntensity = 0.82,
            cameraGpuFx = VisualEffectPresetId.FILM_HALATION.name,
            cameraGpuFxIntensity = 0.52,
            motionPreset = MotionPresetId.KEN_BURNS.name,
            transitionType = "WHIP_PAN",
            speedRampStyle = "SMOOTH_SURGE",
            enableVoiceDenoise = true,
            captionStyleId = "hormozi",
            musicMood = "LOFI",
            musicSearchQuery = "lofi coffee chill",
            musicVolume = 0.30,
            applyDepthTypography = true,
            depthTypography = DepthTypographySuggestion(headline = "TOKYO MORNING", kicker = "VLOG 01"),
            punchIns = listOf(AiPunchInCue(timeSec = 2.0, durationSec = 1.5, zoomScale = 1.15)),
            brollCues = listOf(AiBrollCue(timeSec = 4.0, durationSec = 2.2, searchQuery = "coffee pour", styleMode = "PIP_CORNER")),
            gifStickerCues = listOf(AiGifStickerCue(timeSec = 1.5, durationSec = 1.8, searchQuery = "fire", anchorX = 0.78, anchorY = 0.22)),
            sfxCues = listOf(AiSfxCue(timeSec = 1.4, soundQuery = "whoosh", category = "WHOOSHES", volume = 0.7)),
            textCallouts = listOf(AiTextCalloutCue(timeSec = 5.0, durationSec = 1.8, text = "BEST ESPRESSO"))
        )

        val digest = VideoContextDigest(
            durationSec = 10.0,
            clipCount = 1,
            avgMotionIntensity = 0.25f,
            avgLuminance = 0.52f,
            safeOverlayAnchorX = 0.78f,
            safeOverlayAnchorY = 0.22f,
            silenceGapCount = 0,
            silenceDurationSec = 0.0,
            beatTimesSec = listOf(1.0, 2.0, 3.0, 4.0),
            motionSegments = emptyList(),
            transcriptExcerpt = "Welcome to morning coffee in Tokyo"
        )

        val (updated, report) = AutonomousAiEditPipeline.applyBlueprintToProject(
            context = context,
            project = project,
            blueprint = blueprint,
            options = AiAutoEditOptions(vibe = AiAutoEditVibe.CINEMATIC_VLOG, autoCutSilence = false),
            digest = digest,
            resolvedAssets = ResolvedAutonomousAssets(
                music = ResolvedMusicAsset(
                    title = "Lo-Fi Tokyo Drift",
                    localFile = tempMusic,
                    durationMs = 15_000L,
                    volume = 0.30f
                ),
                sfx = listOf(ResolvedSfxAsset(blueprint.sfxCues.first(), readySfx)),
                broll = listOf(ResolvedBrollAsset(blueprint.brollCues.first(), brollAsset)),
                gifStickers = listOf(ResolvedGifStickerAsset(blueprint.gifStickerCues.first(), builtInSticker, fromGiphy = true))
            )
        )

        val mainClip = updated.tracks.first { it.type == TrackType.VIDEO }.clips.first()
        assertTrue(mainClip.colorGrade.enabled)
        assertEquals("film_fuji_pastel", mainClip.colorGrade.presetId)
        assertTrue(mainClip.effects.any { it.effectType == VisualEffectPresetId.FILM_HALATION.effectType && it.enabled })
        assertTrue(mainClip.audioEnhancement.noiseCleanEnabled)
        assertTrue(mainClip.keyframes.any { it.property == KeyframeProperty.SCALE_X })
        assertTrue(updated.depthTypography.enabled)
        assertEquals("TOKYO MORNING", updated.depthTypography.headline)

        assertTrue(updated.tracks.any { it.type == TrackType.OVERLAY && it.clips.isNotEmpty() })
        assertTrue(updated.tracks.any { it.type == TrackType.STICKER && it.clips.isNotEmpty() })
        assertTrue(updated.tracks.any { it.type == TrackType.TEXT && it.clips.isNotEmpty() })
        assertTrue(updated.tracks.any { it.type == TrackType.SFX && it.clips.isNotEmpty() })

        val musicTrack = updated.tracks.firstOrNull { it.type == TrackType.MUSIC }
        assertNotNull(musicTrack)
        val musicClip = musicTrack!!.clips.first()
        assertTrue("Expected speech-aware ducking volume keyframes on AI music clip", musicClip.keyframes.any { it.property == KeyframeProperty.VOLUME })

        assertEquals(1, report.brollAddedCount)
        assertEquals(1, report.sfxAddedCount)
        assertEquals(1, report.gifStickersAddedCount)
        assertEquals("GIPHY", report.gifSourceLabel)
        assertEquals(1, report.punchInsAddedCount)
        assertEquals(1, report.textCalloutsAddedCount)
        assertTrue(report.musicDuckedUnderSpeech)
        assertTrue(report.toCompactBadgeSummary().contains("GIPHY"))
    }

    @Test
    fun `studio ai analyze drawer exposes autonomous pipeline vibe, toggles, run button and undoable report`() {
        var capturedOptions: AiAutoEditOptions? = null
        var undoClicked = false
        val sampleReport = AutonomousAiEditReport(
            summary = "Done",
            detectedTopic = "Travel",
            detectedMood = "Warm",
            modelUsed = "gemini-4-hydrogen",
            appliedColorPresetName = "Fuji Pro 400H",
            sfxAddedCount = 2,
            brollAddedCount = 1,
            gifStickersAddedCount = 1
        )

        composeTestRule.setContent {
            KimoTheme {
                StudioAiAnalyzeDrawer(
                    mode = AiAnalysisMode.GEMINI_WITH_LOCAL_FALLBACK,
                    state = AiAnalysisUiState.Idle,
                    hapticsEnabled = false,
                    onModeChange = {},
                    onRunAnalysis = {},
                    onApplySmartFramingAndMotion = {},
                    onApplySmartCut = { _, _ -> },
                    onRunAutonomousAiEdit = { capturedOptions = it },
                    lastAutonomousAiReport = sampleReport,
                    onUndoAutonomousAiEdit = { undoClicked = true },
                    onDismiss = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("ai_autonomous_pipeline_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ai_style_stack_carousel").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("ai_style_active_card_viral_reel").assertIsDisplayed()

        // Gesture swipe left advances the stacked template deck from Viral Reel -> Cinematic Vlog
        composeTestRule.onNodeWithTag("ai_style_active_card_viral_reel").performTouchInput {
            swipeLeft()
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("ai_style_active_card_cinematic_vlog").assertIsDisplayed()

        // Next/Prev controls also cycle through the 6 stacked templates cleanly
        composeTestRule.onNodeWithTag("ai_style_stack_next_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("ai_style_active_card_clean_explainer").assertIsDisplayed()

        composeTestRule.onNodeWithTag("ai_style_vibe_pills_row").performScrollTo()
        composeTestRule.onNodeWithTag("ai_auto_vibe_cinematic_vlog").performScrollTo().assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("ai_auto_toggles_row").performScrollTo()
        composeTestRule.onNodeWithTag("ai_auto_toggle_cut").performScrollTo().assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("ai_autonomous_run_button").performScrollTo().assertIsDisplayed().performClick()

        val opts = checkNotNull(capturedOptions)
        assertEquals(AiAutoEditVibe.CINEMATIC_VLOG, opts.vibe)
        assertFalse(opts.autoCutSilence)
        assertTrue(opts.autoGifsAndStickers)

        composeTestRule.onNodeWithTag("ai_autonomous_undo_button").performScrollTo().assertIsDisplayed().performClick()
        assertTrue(undoClicked)
    }
}
