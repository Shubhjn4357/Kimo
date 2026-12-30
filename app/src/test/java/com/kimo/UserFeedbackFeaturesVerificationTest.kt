package com.kimo

import android.util.Size as AndroidSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import com.kimo.core.asr.AsrEngineMode
import com.kimo.core.asr.AsrLanguage
import com.kimo.core.asr.AsrUiState
import com.kimo.core.asr.CaptionGenerationConfig
import com.kimo.core.asr.CaptionSourceTarget
import com.kimo.core.audio.SpectralVoiceIsolationEngine
import com.kimo.core.audio.SpeechNoiseCleanDsp
import com.kimo.core.model.AudioEnhancementSpec
import com.kimo.core.model.BrandKitSpec
import com.kimo.core.model.NoiseCleanPreset
import com.kimo.core.model.SubtitleCue
import com.kimo.core.model.SubtitleStyleSpec
import com.kimo.core.translation.SubtitleDisplayMode
import com.kimo.core.translation.TranslationEngineMode
import com.kimo.core.translation.TranslationLanguage
import com.kimo.core.translation.TranslationUiState
import com.kimo.design.tokens.KimoTheme
import com.kimo.feature.camera.data.camera.CameraXController
import com.kimo.features.studio.StudioAutoSubtitlesDrawer
import com.kimo.features.studio.StudioTransportBar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class UserFeedbackFeaturesVerificationTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `pro denoise engine reduces late echo tail and conceals buffering dropouts cleanly`() {
        val sampleRate = 48_000
        val engineNoReverb = SpectralVoiceIsolationEngine(
            sampleRateHz = sampleRate,
            initialAttenuationLimitDb = 30f,
            initialDeReverbStrength = 0f,
            initialDeClickSmoothEnabled = true
        )
        val engineWithDeReverb = SpectralVoiceIsolationEngine(
            sampleRateHz = sampleRate,
            initialAttenuationLimitDb = 30f,
            initialDeReverbStrength = 0.88f,
            initialDeClickSmoothEnabled = true
        )

        // Quiet stationary room ambiance (0..0.15s) -> loud voice burst (0.15..0.38s) -> diffuse echo decay tail (0.38..0.75s)
        val totalLen = (sampleRate * 0.75f).toInt()
        val burstStart = (sampleRate * 0.15f).toInt()
        val tailStart = (sampleRate * 0.38f).toInt()
        val echoSignal = FloatArray(totalLen) { i ->
            val t = i.toDouble() / sampleRate
            val roomBed = 0.035 * sin(2.0 * PI * 140.0 * t) + 0.015 * sin(2.0 * PI * 5400.0 * t)
            val voiceBurst = if (i in burstStart until tailStart) 0.52 * sin(2.0 * PI * 980.0 * t) else 0.0
            val lateEcho = if (i >= tailStart) {
                val tailAge = (i - tailStart).toDouble() / sampleRate
                val env = kotlin.math.exp(-tailAge * 3.8)
                0.28 * env * sin(2.0 * PI * 980.0 * t)
            } else 0.0
            (roomBed + voiceBurst + lateEcho).toFloat()
        }

        val outDry = echoSignal.copyOf()
        val outDeReverb = echoSignal.copyOf()
        engineNoReverb.processFloatInPlace(outDry)
        engineWithDeReverb.processFloatInPlace(outDeReverb)

        val dryTailRms = rms(outDry, (sampleRate * 0.44f).toInt(), (sampleRate * 0.68f).toInt())
        val deReverbTailRms = rms(outDeReverb, (sampleRate * 0.44f).toInt(), (sampleRate * 0.68f).toInt())
        assertTrue(
            "De-reverb tail ($deReverbTailRms) should be lower than dry baseline ($dryTailRms)",
            deReverbTailRms < dryTailRms * 0.92f
        )

        // Verify mid-speech buffer dropout concealment (18 samples dropped to zero inside active speech)
        val dropoutEngine = SpectralVoiceIsolationEngine(
            sampleRateHz = sampleRate,
            initialDeClickSmoothEnabled = true
        )
        val bufferedSpeech = FloatArray(12_000) { i ->
            val t = i.toDouble() / sampleRate
            (0.45 * sin(2.0 * PI * 640.0 * t)).toFloat()
        }
        for (drop in 7_000 until 7_018) {
            bufferedSpeech[drop] = 0f
        }
        dropoutEngine.processFloatInPlace(bufferedSpeech)
        assertTrue(bufferedSpeech.all { it.isFinite() && abs(it) <= 1.0f })
        val latencyOffset = SpectralVoiceIsolationEngine.FFT_SIZE
        val bridgedPeak = ((7_002 + latencyOffset) until (7_016 + latencyOffset)).maxOf { abs(bufferedSpeech[it]) }
        assertTrue(
            "Dropout gap inside active speech should be bridged smoothly (peak=$bridgedPeak)",
            bridgedPeak > 0.03f
        )
    }

    @Test
    fun `speech noise clean dsp cuts background noise cleanly with pro defaults`() {
        val sampleRate = 48_000
        val spec = AudioEnhancementSpec(
            noiseCleanEnabled = true,
            preset = NoiseCleanPreset.MAX_CROWD_CUT,
            suppressionStrength = NoiseCleanPreset.MAX_CROWD_CUT.suppressionStrength,
            voiceIsolationLevel = NoiseCleanPreset.MAX_CROWD_CUT.voiceIsolation,
            deReverbStrength = NoiseCleanPreset.MAX_CROWD_CUT.deReverbStrength,
            deClickSmoothEnabled = true,
            voiceClarityBoost = 0.65f,
            humReduction = 0.55f,
            hissReduction = 0.50f,
            windReduction = 0.45f
        )
        val dsp = SpeechNoiseCleanDsp(sampleRateHz = sampleRate, channelCount = 1, spec = spec)

        // 0.40s stationary hum+hiss followed by 0.40s clean voice
        val noiseEnd = (sampleRate * 0.40f).toInt()
        val noiseThenSpeech = FloatArray((sampleRate * 0.80f).toInt()) { i ->
            val t = i.toDouble() / sampleRate
            val bg = 0.14 * sin(2.0 * PI * 60.0 * t) + 0.07 * sin(2.0 * PI * 7200.0 * t)
            val voice = if (i >= noiseEnd) 0.42 * sin(2.0 * PI * 1150.0 * t) else 0.0
            (bg + voice).toFloat()
        }
        val inputNoiseRms = rms(noiseThenSpeech, (sampleRate * 0.22f).toInt(), noiseEnd - 256)
        dsp.processInterleavedInPlace(noiseThenSpeech)
        val outputNoiseRms = rms(noiseThenSpeech, (sampleRate * 0.22f).toInt(), noiseEnd - 256)
        val outputSpeechRms = rms(noiseThenSpeech, noiseEnd + 3072, noiseThenSpeech.size)

        assertTrue(noiseThenSpeech.all { it.isFinite() && abs(it) <= 1.0f })
        assertTrue(
            "Noise segment ($outputNoiseRms) must be heavily attenuated vs input ($inputNoiseRms)",
            outputNoiseRms < inputNoiseRms * 0.35f
        )
        assertTrue(
            "Speech energy ($outputSpeechRms) should clearly stand out over cleaned background ($outputNoiseRms)",
            outputSpeechRms > outputNoiseRms * 3.0f
        )
    }

    @Test
    fun `camera video readiness recognizes standard recorder output sizes even without camcorder db`() {
        assertFalse(
            "Empty output sizes with no cameraInfo should not report ready",
            CameraXController.hasNativeCamcorderProfiles(
                c2Info = null,
                outputSizes = emptyList(),
                cameraInfo = null
            )
        )
        assertTrue(
            "Standard 1080p stream sizes should enable video capture readiness",
            CameraXController.hasNativeCamcorderProfiles(
                c2Info = null,
                outputSizes = listOf(AndroidSize(1920, 1080), AndroidSize(1280, 720)),
                cameraInfo = null
            )
        )
        assertTrue(
            "Standard 480p stream size in portrait orientation should also be valid",
            CameraXController.hasNativeCamcorderProfiles(
                c2Info = null,
                outputSizes = listOf(AndroidSize(480, 640)),
                cameraInfo = null
            )
        )
    }

    @Test
    fun `video capability resolver skips recorder query on emulator without camcorder profile and caches per camera`() {
        CameraXController.clearVideoCapabilityCacheForTest()
        val fakeCameraInfo = java.lang.reflect.Proxy.newProxyInstance(
            androidx.camera.core.CameraInfo::class.java.classLoader,
            arrayOf(androidx.camera.core.CameraInfo::class.java)
        ) { _, method, _ ->
            when (method.returnType) {
                Boolean::class.javaPrimitiveType -> false
                Int::class.javaPrimitiveType -> 0
                Float::class.javaPrimitiveType -> 0f
                Long::class.javaPrimitiveType -> 0L
                Double::class.javaPrimitiveType -> 0.0
                else -> null
            }
        } as androidx.camera.core.CameraInfo
        val standardSizes = listOf(AndroidSize(1920, 1080), AndroidSize(1280, 720))

        var emuQueries = 0
        val emuResult = CameraXController.resolveCachedVideoCapabilities(
            cameraInfo = fakeCameraInfo,
            c2Info = null,
            outputSizes = standardSizes,
            cameraIdOverride = "emu_0",
            assumeEmulator = true,
            matchesCamcorderOverride = false,
            recorderCapsProvider = {
                emuQueries += 1
                null
            }
        )
        assertFalse(emuResult.hasEncoderProfiles)
        assertEquals(0, emuQueries)
        assertTrue(CameraXController.hasCachedUnsupportedEncoderProfiles("emu_0"))

        var deviceQueries = 0
        val firstDeviceResult = CameraXController.resolveCachedVideoCapabilities(
            cameraInfo = fakeCameraInfo,
            c2Info = null,
            outputSizes = standardSizes,
            cameraIdOverride = "dev_0",
            assumeEmulator = false,
            matchesCamcorderOverride = false,
            recorderCapsProvider = {
                deviceQueries += 1
                CameraXController.Companion.CachedVideoCapability(
                    hasEncoderProfiles = false,
                    supportedQualities = emptyList(),
                    isStabilizationSupported = false
                )
            }
        )
        val secondDeviceResult = CameraXController.resolveCachedVideoCapabilities(
            cameraInfo = fakeCameraInfo,
            c2Info = null,
            outputSizes = standardSizes,
            cameraIdOverride = "dev_0",
            assumeEmulator = false,
            matchesCamcorderOverride = false,
            recorderCapsProvider = {
                deviceQueries += 1
                CameraXController.Companion.CachedVideoCapability(
                    hasEncoderProfiles = true,
                    supportedQualities = listOf(androidx.camera.video.Quality.HD),
                    isStabilizationSupported = true
                )
            }
        )
        assertFalse(firstDeviceResult.hasEncoderProfiles)
        assertFalse(secondDeviceResult.hasEncoderProfiles)
        assertEquals(1, deviceQueries)

        var supportedQueries = 0
        val supportedResult = CameraXController.resolveCachedVideoCapabilities(
            cameraInfo = fakeCameraInfo,
            c2Info = null,
            outputSizes = standardSizes,
            cameraIdOverride = "dev_1",
            assumeEmulator = true,
            matchesCamcorderOverride = true,
            recorderCapsProvider = {
                supportedQueries += 1
                CameraXController.Companion.CachedVideoCapability(
                    hasEncoderProfiles = true,
                    supportedQualities = listOf(androidx.camera.video.Quality.FHD, androidx.camera.video.Quality.HD),
                    isStabilizationSupported = true
                )
            }
        )
        assertTrue(supportedResult.hasEncoderProfiles)
        assertEquals(1, supportedQueries)
        assertFalse(CameraXController.hasCachedUnsupportedEncoderProfiles("dev_1"))
        CameraXController.clearVideoCapabilityCacheForTest()
    }

    @Test
    fun `integrated video timeline divider shows clean timecode without duplicate ruler and scrubs horizontally`() {
        var timelineFraction by mutableFloatStateOf(0.46f)
        var committedFraction = 0.46f
        var seekedUs = -1L

        composeRule.setContent {
            KimoTheme {
                Box(modifier = Modifier.width(360.dp)) {
                    StudioTransportBar(
                        isPlaying = false,
                        canUndo = false,
                        canRedo = false,
                        isFullscreenPreview = false,
                        showMoreMenu = false,
                        hapticsEnabled = false,
                        playheadUs = 14_000_000L,
                        totalDurationUs = 35_000_000L,
                        onUndo = {},
                        onRedo = {},
                        onPrevClip = {},
                        onTogglePlayPause = {},
                        onNextClip = {},
                        onToggleFullscreen = {},
                        onSetShowMoreMenu = {},
                        onAddMediaInline = {},
                        onStackMediaLayer = {},
                        onOpenAiAnalyze = {},
                        onOpenSubtitles = {},
                        onOpenBrandKit = {},
                        workspaceHeightPx = 1000f,
                        timelineHeightFraction = timelineFraction,
                        onTimelineHeightFractionChange = { timelineFraction = it },
                        onCommitTimelineHeightFraction = { committedFraction = it },
                        onSeekToUs = { seekedUs = it },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        composeRule.onNodeWithTag("studio_video_timeline_divider").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithTag("studio_timeline_resize_handle").fetchSemanticsNodes().size)
        composeRule.onNodeWithContentDescription("00:14").assertIsDisplayed()
        composeRule.onNodeWithText("00:35").assertIsDisplayed()
        composeRule.onNodeWithText("0s").assertDoesNotExist()
        composeRule.onNodeWithText("10s").assertDoesNotExist()
        composeRule.onNodeWithText("30s").assertDoesNotExist()

        // Horizontal swipe scrubs full timeline
        composeRule.onNodeWithTag("studio_video_timeline_divider").performTouchInput {
            swipeRight(startX = centerX * 0.65f, endX = width * 0.90f, durationMillis = 120)
        }
        assertTrue("Horizontal drag across divider should seek timeline playhead", seekedUs > 14_000_000L)

        // Double tap expands / toggles height fraction
        composeRule.onNodeWithTag("studio_video_timeline_divider").performTouchInput {
            doubleClick(center)
        }
        assertEquals(0.70f, committedFraction, 0.01f)
    }

    @Test
    fun `captions sheet opens in clean Edits layout and navigates cleanly to styles language and controls`() {
        var captionConfig by mutableStateOf(CaptionGenerationConfig())
        var selectedLanguage by mutableStateOf(AsrLanguage.AUTO)
        var subtitleStyle by mutableStateOf(SubtitleStyleSpec())
        var generateClicked = false
        val sampleCues = listOf(
            SubtitleCue(
                id = "cue_1",
                startUs = 0L,
                endUs = 2_000_000L,
                originalText = "Hello world"
            )
        )

        composeRule.setContent {
            KimoTheme {
                StudioAutoSubtitlesDrawer(
                    projectName = "Demo Reel",
                    subtitles = sampleCues,
                    subtitleStyle = subtitleStyle,
                    brandKit = BrandKitSpec(),
                    playheadUs = 0L,
                    asrMode = AsrEngineMode.LOCAL_OFFLINE,
                    asrLanguage = selectedLanguage,
                    asrState = AsrUiState.Idle,
                    translationMode = TranslationEngineMode.LOCAL_OFFLINE,
                    targetTranslationLanguage = TranslationLanguage.HINDI,
                    subtitleDisplayMode = SubtitleDisplayMode.ORIGINAL,
                    translationState = TranslationUiState.Idle,
                    hapticsEnabled = false,
                    onModeChange = {},
                    onLanguageChange = { selectedLanguage = it },
                    onGenerateSubtitles = { generateClicked = true },
                    onAddManualCue = { _, _, _ -> },
                    onUpdateCue = { _, _, _, _ -> },
                    onDeleteCue = {},
                    onTranslationModeChange = {},
                    onTargetTranslationLanguageChange = {},
                    onSubtitleDisplayModeChange = {},
                    onTranslateSubtitles = {},
                    onUpdateCueTranslation = { _, _ -> },
                    onClearTranslations = {},
                    onUpdateSubtitleStyle = { subtitleStyle = it },
                    onApplySubtitlePreset = {},
                    onSeekToUs = {},
                    onExportFeedback = { _, _ -> },
                    captionConfig = captionConfig,
                    onCaptionConfigChange = { captionConfig = it },
                    onDismiss = {}
                )
            }
        }

        // Main Captions sheet is uncluttered and shows the clean Edits rows + bottom CTA
        composeRule.onNodeWithTag("subtitles_drawer_close").assertIsDisplayed()
        composeRule.onNodeWithTag("subtitles_source_row").assertIsDisplayed()
        composeRule.onNodeWithTag("subtitles_open_language_row").assertIsDisplayed()
        composeRule.onNodeWithTag("subtitles_open_styles_row").assertIsDisplayed()
        composeRule.onNodeWithTag("subtitles_open_controls_row").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("subtitles_generate_button").assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithTag("subtitle_size_slider").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("caption_word_level_toggle").fetchSemanticsNodes().size)

        // Tapping Generate from cycles source target cleanly (ALL_TIMELINE_VIDEOS -> ALL_VIDEO_AUDIO_TRACKS)
        composeRule.onNodeWithTag("subtitles_source_row").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(CaptionSourceTarget.ALL_VIDEO_AUDIO_TRACKS, captionConfig.sourceTarget)

        // Navigate into Styles sub-page -> shows live preview & size slider, then navigate back
        composeRule.onNodeWithTag("subtitles_open_styles_row").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("subtitle_live_preview_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("subtitle_size_slider").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("subtitles_subpage_back").performClick()
        composeRule.waitForIdle()

        // Navigate into Spoken Language sub-page -> select entry & returns cleanly
        composeRule.onNodeWithTag("subtitles_open_language_row").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("asr_lang_1").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(AsrLanguage.entries[1], selectedLanguage)

        // Navigate into Transcription Controls -> verify toggles
        composeRule.onNodeWithTag("subtitles_open_controls_row").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("caption_word_level_toggle").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("subtitles_import_file_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("subtitles_subpage_back").performClick()
        composeRule.waitForIdle()

        // Primary generate CTA is pinned cleanly at bottom and fires callback
        composeRule.onNodeWithTag("subtitles_generate_button").assertIsDisplayed().performClick()
        assertTrue(generateClicked)
    }

    private fun rms(samples: FloatArray, start: Int, end: Int): Float {
        var sumSq = 0.0
        val count = (end - start).coerceAtLeast(1)
        for (i in start until end) {
            val s = samples[i].toDouble()
            sumSq += s * s
        }
        return sqrt(sumSq / count).toFloat()
    }
}
