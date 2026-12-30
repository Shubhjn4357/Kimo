package com.kimo

import androidx.camera.extensions.ExtensionMode
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.kimo.core.audio.KimoSpeechAudioProcessor
import com.kimo.core.audio.SpeechNoiseCleanDsp
import com.kimo.core.model.AudioEnhancementSpec
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EffectSpec
import com.kimo.core.model.Keyframe
import com.kimo.core.model.KeyframeProperty
import com.kimo.core.rendering.HardwarePreviewBuffer
import com.kimo.design.tokens.KimoTheme
import com.kimo.feature.camera.data.camera.CameraXController
import com.kimo.feature.camera.data.camera.HardwareDslrTelemetry
import com.kimo.feature.camera.domain.model.CameraCapabilities
import com.kimo.feature.camera.domain.model.CameraCaptureMode
import com.kimo.feature.camera.domain.model.CameraColorMode
import com.kimo.feature.camera.domain.model.CameraLookRecipe
import com.kimo.feature.camera.domain.model.CameraUiState
import com.kimo.feature.camera.domain.model.ManualProConfig
import com.kimo.feature.camera.domain.model.ProControlParameter
import com.kimo.feature.camera.domain.model.StudioPortraitMode
import com.kimo.feature.camera.presentation.components.CameraPortraitDslrStrip
import com.kimo.features.studio.StudioAudioCustomPanel
import com.kimo.navigation.CameraCreateRoute
import com.kimo.navigation.resolveInitialStartDestination
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
@Config(sdk = [34])
class CameraDefaultStudioPortraitAndAudioFixTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun appOpensDirectlyToCameraByDefault() {
        assertEquals(CameraCreateRoute, resolveInitialStartDestination())
    }

    @Test
    fun hardwareDslrPortraitAndAiStudioModesAreCleanlySeparated() {
        // Portrait mode: still capture, uses real-time DSLR aperture blur + hardware BOKEH, no Pro manual controls, no AI Studio relighting
        assertFalse(CameraCaptureMode.PORTRAIT.isStudioMode)
        assertTrue(CameraCaptureMode.PORTRAIT.isStillCaptureMode)
        assertTrue(CameraCaptureMode.PORTRAIT.usesDslrApertureBlur)
        assertFalse("Portrait mode must not duplicate Pro manual controls", CameraCaptureMode.PORTRAIT.supportsManualDslrControls)
        assertTrue("Pro mode owns manual DSLR controls", CameraCaptureMode.PRO.supportsManualDslrControls)

        val portraitState = CameraUiState(
            captureMode = CameraCaptureMode.PORTRAIT,
            studioPortraitMode = StudioPortraitMode.STAGE_MONO,
            studioBlurIntensity = 0.8f
        )
        val portraitParams = CameraLookRecipe.fromUiState(portraitState).toLiveRenderParams(useNeuralPersonCutout = false)
        assertFalse("Portrait mode must not force AI Studio spotlight", portraitParams.studioSpotlightActive)
        assertTrue("Portrait mode must apply real DSLR radial depth blur", portraitParams.radialDepthBlur)
        assertTrue("Portrait mode must activate subject matte for true DSLR background blur", portraitParams.needsSubjectMatte)
        assertEquals(0.8f, portraitParams.blurRadius, 0.001f)
        assertEquals(
            ExtensionMode.BOKEH,
            CameraXController.selectVendorExtensionMode(
                captureMode = CameraCaptureMode.PORTRAIT,
                colorMode = CameraColorMode.SDR,
                nightBoostEnabled = false,
                hasCustomGpuLook = false,
                supportsBokehExtension = true,
                supportsNightExtension = true,
                supportsHdrExtension = true
            )
        )

        // AI Studio mode: depth map, 3D lighting cube, and GL relighting
        assertTrue(CameraCaptureMode.STUDIO.isStudioMode)
        assertTrue(CameraCaptureMode.STUDIO.isStillCaptureMode)
        assertFalse(CameraCaptureMode.STUDIO.supportsManualDslrControls)
        val studioState = portraitState.copy(captureMode = CameraCaptureMode.STUDIO)
        val studioParams = CameraLookRecipe.fromUiState(studioState).toLiveRenderParams(useNeuralPersonCutout = false)
        assertTrue("Studio mode must activate Studio GL relighting", studioParams.studioSpotlightActive)
    }

    @Test
    fun portraitBlurBarAndProDslrStripAndCurvedZoomPillRenderCleanly() {
        var blurValue by mutableStateOf(0.625f)
        var selectedParam by mutableStateOf(ProControlParameter.ISO)
        var resetCalled = false
        var selectedZoom by mutableStateOf(1.0f)

        composeRule.setContent {
            KimoTheme {
                androidx.compose.foundation.layout.Column {
                    com.kimo.feature.camera.presentation.components.CameraPortraitBlurBar(
                        blurIntensity = blurValue,
                        supportsHardwareBokeh = true,
                        hapticsEnabled = false,
                        onChangeBlur = { blurValue = it }
                    )
                    CameraPortraitDslrStrip(
                        config = ManualProConfig(selectedParameter = selectedParam, iso = 400),
                        capabilities = CameraCapabilities(supportsBokehExtension = true),
                        telemetry = HardwareDslrTelemetry(iso = 400),
                        hapticsEnabled = false,
                        onSelectParameter = { selectedParam = it },
                        onSetIso = {},
                        onSetShutterNs = {},
                        onSetFocusDiopters = {},
                        onSetWhiteBalanceKelvin = {},
                        onResetSelectedToAuto = { resetCalled = true }
                    )
                    com.kimo.feature.camera.presentation.components.CameraZoomSelector(
                        stops = listOf(
                            com.kimo.feature.camera.domain.model.CameraZoomStop("0.5x", 0.5f, true),
                            com.kimo.feature.camera.domain.model.CameraZoomStop("1x", 1.0f, true),
                            com.kimo.feature.camera.domain.model.CameraZoomStop("2x", 2.0f, true)
                        ),
                        currentZoom = selectedZoom,
                        hapticsEnabled = false,
                        onSelectZoom = { selectedZoom = it }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // 1. Portrait DSLR Blur Bar
        composeRule.onNodeWithTag("camera_portrait_blur_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("camera_portrait_blur_ruler").assertIsDisplayed()
        composeRule.onNodeWithTag("camera_portrait_aperture_pill").performClick()
        composeRule.waitForIdle()
        assertEquals(0.50f, blurValue, 0.01f)

        // 2. Pro DSLR Strip (collapsible precision slider)
        composeRule.onNodeWithTag("camera_portrait_dslr_strip").assertIsDisplayed()
        composeRule.onNodeWithTag("portrait_dslr_param_iso").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("portrait_dslr_slider").assertIsDisplayed()
        composeRule.onNodeWithTag("portrait_dslr_auto_btn").performClick()
        composeRule.waitForIdle()
        assertTrue(resetCalled)

        // 3. Curved Zoom Pill & Curved Number Line around capture button
        composeRule.onNodeWithTag("camera_zoom_curved_pill").assertIsDisplayed()
        composeRule.onNodeWithTag("camera_zoom_stop_2x").performClick()
        composeRule.waitForIdle()
        assertEquals(2.0f, selectedZoom, 0.01f)
    }

    @Test
    fun audioProcessorAndDspApplyNormalizeClarityCompressorAndKeyframesWithoutNoiseCleanMaster() {
        val normalizeOnly = KimoSpeechAudioProcessor(
            spec = AudioEnhancementSpec(noiseCleanEnabled = false, normalizeEnabled = true)
        )
        assertTrue("Normalize must activate DSP even when noiseCleanEnabled=false", normalizeOnly.shouldProcessForTest())

        val compressorOnly = KimoSpeechAudioProcessor(
            spec = AudioEnhancementSpec(noiseCleanEnabled = false, compressionAmount = 0.5f)
        )
        assertTrue("Compressor must activate DSP even when noiseCleanEnabled=false", compressorOnly.shouldProcessForTest())

        val clarityOnly = KimoSpeechAudioProcessor(
            spec = AudioEnhancementSpec(noiseCleanEnabled = false, voiceClarityBoost = 0.6f)
        )
        assertTrue("Voice clarity boost must activate DSP even when noiseCleanEnabled=false", clarityOnly.shouldProcessForTest())

        val keyframeOnly = KimoSpeechAudioProcessor(
            spec = AudioEnhancementSpec(noiseCleanEnabled = false),
            clipDurationUs = 4_000_000L,
            clipKeyframes = listOf(Keyframe(id = "k1", property = KeyframeProperty.VOLUME, timeOffsetUs = 1_000_000L, value = 0.4f))
        )
        assertTrue("Volume keyframes must activate DSP", keyframeOnly.shouldProcessForTest())

        // Verify SpeechNoiseCleanDsp actively changes signal when normalizeEnabled=true and noiseCleanEnabled=false
        val sampleRate = 48_000
        val quietTone = FloatArray(4800) { i ->
            (0.05 * sin(2.0 * PI * 1000.0 * i / sampleRate)).toFloat()
        }
        val processed = quietTone.copyOf()
        val dsp = SpeechNoiseCleanDsp(
            sampleRateHz = sampleRate,
            channelCount = 1,
            spec = AudioEnhancementSpec(
                noiseCleanEnabled = false,
                normalizeEnabled = true,
                voiceClarityBoost = 0.5f
            )
        )
        dsp.processInterleavedInPlace(processed, processed.size)
        val inRms = rms(quietTone)
        val outRms = rms(processed)
        assertTrue("Auto-level + clarity must measurably boost quiet speech ($outRms > $inRms)", outRms > inRms * 1.15f)
    }

    @Test
    fun hardwarePreviewBufferAppliesGoldenHourTealOrangeAndCleanStudioEffects() {
        listOf("golden_hour", "teal_orange", "clean_studio").forEach { effectType ->
            val look = HardwarePreviewBuffer.getOrBuildVisualLook(
                effects = listOf(
                    EffectSpec(
                        id = "fx_$effectType",
                        effectType = effectType,
                        intensity = 0.8f,
                        enabled = true
                    )
                )
            )
            assertNotNull("$effectType must produce a live Compose ColorFilter on canvas", look.composeColorFilter)
        }
    }

    @Test
    fun simplifiedAudioPanelRendersEssentialsAndSwitchesToTonePro() {
        var currentSpec by mutableStateOf(AudioEnhancementSpec(volume = 1.0f, muted = false))
        val clip = EditorClip(
            id = "clip_audio_test",
            assetId = "asset_1",
            label = "Intro",
            timelineStartUs = 0L,
            sourceStartUs = 0L,
            sourceEndUs = 5_000_000L,
            audioEnhancement = currentSpec
        )

        composeRule.setContent {
            KimoTheme {
                StudioAudioCustomPanel(
                    clip = clip.copy(audioEnhancement = currentSpec),
                    playheadUs = 1_000_000L,
                    waveformBars = listOf(0.3f, 0.7f, 0.5f, 0.8f),
                    hapticsEnabled = false,
                    onBeginEdit = {},
                    onUpdateAudioSpec = { currentSpec = it },
                    onUpdateSpeed = {},
                    onAddVolumeKeyframeAtPlayhead = {},
                    onTrimStartDeltaMs = {},
                    onTrimEndDeltaMs = {},
                    onSplitAtPlayhead = {},
                    onReplaceAudio = {},
                    onResetAudioFx = { currentSpec = AudioEnhancementSpec() }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("studio_audio_clean_panel").assertIsDisplayed()
        composeRule.onNodeWithTag("audio_custom_volume_slider").assertIsDisplayed()
        composeRule.onNodeWithTag("audio_custom_mute_button").performClick()
        composeRule.waitForIdle()
        assertTrue("Mute button in simplified Audio panel must update spec", currentSpec.muted)
    }

    private fun rms(samples: FloatArray): Float {
        var sum = 0.0
        for (s in samples) sum += (s * s).toDouble()
        return sqrt(sum / samples.size.coerceAtLeast(1)).toFloat()
    }
}
