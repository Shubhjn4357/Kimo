package com.kimo

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.kimo.core.model.AudioEnhancementSpec
import com.kimo.core.model.EditorClip
import com.kimo.core.model.NoiseCleanPreset
import com.kimo.design.tokens.KimoTheme
import com.kimo.features.studio.StudioAudioCustomPanel
import com.kimo.features.studio.StudioCutSpeedPanel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class UxSimplificationPhase3Test {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun audioStudio_showsEssentialsUpfront_andTucksEqReverbAndProToolsInToneProTab() {
        var spec by mutableStateOf(AudioEnhancementSpec())
        var noiseEnabled by mutableStateOf(false)
        var soundLibraryOpened = false
        var voiceoverOpened = false
        var subtitlesOpened = false
        var mixerOpened = false

        val clip = EditorClip(
            id = "clip_aud_1",
            assetId = "ast_1",
            label = "Voice Track",
            timelineStartUs = 0L,
            sourceStartUs = 0L,
            sourceEndUs = 6_000_000L,
            audioEnhancement = spec
        )

        composeRule.setContent {
            KimoTheme {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                ) {
                    StudioAudioCustomPanel(
                        clip = clip.copy(audioEnhancement = spec),
                        playheadUs = 1_500_000L,
                        waveformBars = listOf(0.2f, 0.8f, 0.4f, 0.9f),
                        hapticsEnabled = false,
                        onBeginEdit = {},
                        onUpdateAudioSpec = { spec = it },
                        onUpdateSpeed = {},
                        onAddVolumeKeyframeAtPlayhead = {},
                        onTrimStartDeltaMs = {},
                        onTrimEndDeltaMs = {},
                        onSplitAtPlayhead = {},
                        onReplaceAudio = {},
                        onResetAudioFx = { spec = AudioEnhancementSpec() },
                        noiseCleanEnabled = noiseEnabled,
                        noisePreset = NoiseCleanPreset.STUDIO_SPEECH,
                        onNoiseCleanChange = { enabled, _ -> noiseEnabled = enabled },
                        onOpenSoundLibrary = { soundLibraryOpened = true },
                        onOpenVoiceoverRecordBar = { voiceoverOpened = true },
                        onOpenSubtitlesDrawer = { subtitlesOpened = true },
                        subtitlesCount = 3,
                        onOpenAudioMixerDrawer = { mixerOpened = true },
                        onOpenFillerRemovalDrawer = {},
                        canExtractAudio = true,
                        onExtractAudioFromVideo = {},
                        isAudioLinked = true,
                        canToggleAudioLink = true,
                        onRelinkOrDetachAudio = {},
                        onDetectBeats = {},
                        onSplitClipAtNextBeat = {}
                    )
                }
            }
        }

        // 1. Essentials view shows waveform, volume slider, fade chips, Auto Voice Clean, and 3 big action tiles
        composeRule.onNodeWithTag("audio_waveform_card").assertIsDisplayed()
        composeRule.onNodeWithTag("audio_custom_volume_slider").assertIsDisplayed()
        composeRule.onNodeWithTag("audio_crossfade_300").assertIsDisplayed()
        composeRule.onNodeWithTag("studio_noise_clean_switch").assertIsDisplayed()
        composeRule.onNodeWithTag("audio_open_sound_library_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("audio_open_record_voiceover_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("audio_open_subtitles_button").performScrollTo().assertIsDisplayed()

        // Pro EQ/Reverb/Mixer stay hidden on Essentials
        assertEquals(0, composeRule.onAllNodesWithTag("audio_custom_eq_low_slider").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("audio_open_mixer_voiceover_button").fetchSemanticsNodes().size)

        // Tap big tiles + fade chip
        composeRule.onNodeWithTag("audio_crossfade_300").performScrollTo().performClick()
        assertEquals(300_000L, spec.fadeInUs)
        assertEquals(300_000L, spec.fadeOutUs)

        composeRule.onNodeWithTag("audio_open_sound_library_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("audio_open_record_voiceover_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("audio_open_subtitles_button").performScrollTo().performClick()
        assertTrue(soundLibraryOpened && voiceoverOpened && subtitlesOpened)

        // 2. Switch to Tone & Pro tab -> reveals Mixer, Extract, EQ, Reverb, Pan, Ducking
        composeRule.onNodeWithTag("audio_custom_tab_1").performScrollTo().performClick()
        composeRule.onNodeWithTag("audio_open_mixer_voiceover_button").performScrollTo().assertIsDisplayed().performClick()
        assertTrue(mixerOpened)
        composeRule.onNodeWithTag("audio_custom_eq_low_slider").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("audio_custom_reverb_slider").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun cutAndSpeedPanel_showsPrimaryActionsAndSpeedUpfront_andTucksProToolsAndCurves() {
        var speed by mutableStateOf(1.0f)
        var splitCount = 0
        var duplicateCount = 0
        var deleteRequested = false
        var reversedToggled = false

        val clip = EditorClip(
            id = "clip_vid_1",
            assetId = "ast_v1",
            label = "Main Shot",
            timelineStartUs = 0L,
            sourceStartUs = 0L,
            sourceEndUs = 5_000_000L,
            speed = speed
        )

        composeRule.setContent {
            KimoTheme {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                ) {
                    StudioCutSpeedPanel(
                        selectedClip = clip.copy(speed = speed),
                        effectiveVisualClip = clip.copy(speed = speed),
                        selectedTrackId = "track_v1",
                        playheadUs = 2_000_000L,
                        totalDurationUs = 5_000_000L,
                        canExtractAudio = true,
                        hasCopiedAttributes = false,
                        reversingProgressByClipId = emptyMap(),
                        hapticsEnabled = false,
                        onPausePlayback = {},
                        onSeekToUs = {},
                        onDismissTool = {},
                        onSplitAtPlayhead = {
                            splitCount++
                            true
                        },
                        onDuplicateSelectedClip = { duplicateCount++ },
                        onRequestDeleteClip = { deleteRequested = true },
                        onInsertFreezeFrameAtPlayhead = {},
                        onToggleReverseSelectedClip = { reversedToggled = true },
                        onExtractAudioFromVideo = {},
                        onStepFrames = { 2_000_000L },
                        onCopyClipAttributes = {},
                        onOpenPasteAttributes = {},
                        onOpenAiAnalyzeDrawer = {},
                        onToggleSelectedClipMirror = {},
                        onMoveClip = { _, _, _, _ -> true },
                        onSlipSelectedClipSourceWindow = {},
                        onDetectBeatsForSelectedClip = {},
                        onSplitClipAtNextBeat = {},
                        onUpdateSelectedClipSpeed = { speed = it },
                        onUpdateSelectedClipSpeedRamp = { _, _, _ -> }
                    )
                }
            }
        }

        // 1. Essentials shows Split, Duplicate, Delete, and Speed (0.5x–2x); Pro Cut tools hidden
        composeRule.onNodeWithTag("studio_action_split").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("studio_action_duplicate").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("studio_action_delete_clip").assertIsDisplayed().performClick()
        assertEquals(1, splitCount)
        assertEquals(1, duplicateCount)
        assertTrue(deleteRequested)

        composeRule.onNodeWithTag("studio_clip_speed_3").performClick()
        assertEquals(2.0f, speed, 0.01f)
        assertEquals(0, composeRule.onAllNodesWithTag("studio_action_freeze_frame").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithTag("studio_speed_ramp_card").fetchSemanticsNodes().size)

        // 2. Pro Cut tab reveals Freeze, Reverse, Mirror, Steps, Slip, and Speed Curves
        composeRule.onNodeWithTag("cut_speed_tab_1").performScrollTo().performClick()
        composeRule.onNodeWithTag("studio_action_freeze_frame").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("studio_action_reverse_clip").performScrollTo().assertIsDisplayed().performClick()
        assertTrue(reversedToggled)
        composeRule.onNodeWithTag("studio_action_mirror_h").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("studio_step_forward_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("studio_action_slip_forward").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("studio_speed_ramp_card").performScrollTo().assertIsDisplayed()
    }
}
