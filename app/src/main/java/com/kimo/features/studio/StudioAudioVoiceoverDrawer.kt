package com.kimo.features.studio

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.kimo.R
import com.kimo.core.audio.AudioDeviceTier
import com.kimo.core.audio.DeviceAudioTierDetector
import com.kimo.core.audio.SpeechNoiseCleanDsp
import com.kimo.core.audio.StudioAudioCleanupChainFactory
import com.kimo.core.audio.VoiceoverLanguage
import com.kimo.core.audio.VoiceoverRecordStatus
import com.kimo.core.audio.VoiceoverRecordingSnapshot
import com.kimo.core.audio.VoiceoverUiState
import com.kimo.core.model.AudioChannelMode
import com.kimo.core.model.AudioEnhancementSpec
import com.kimo.core.model.NoiseCleanPreset
import com.kimo.core.model.TrackType
import com.kimo.core.model.VoiceCharacterPreset
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.AudioIcons
import com.kimo.core.ui.icons.CameraIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.core.ui.icons.MediaIcons
import com.kimo.design.components.EditsCustomActionPill
import com.kimo.design.components.EditsCustomCategoryRow
import com.kimo.design.components.EditsCustomDivider
import com.kimo.design.components.EditsCustomDrawerHeader
import com.kimo.design.components.EditsCustomPrimaryCta
import com.kimo.design.components.EditsCustomSectionContainer
import com.kimo.design.components.EditsCustomSegmentedBar
import com.kimo.design.components.EditsCustomSlider
import com.kimo.design.components.EditsCustomToggleRow
import com.kimo.design.components.EditsUnderlineTabRow
import com.kimo.design.components.StudioBottomDrawer
import com.kimo.design.components.StudioIconButton
import com.kimo.design.components.StudioLoadingSpinner
import com.kimo.design.components.StudioNotificationBanner
import com.kimo.design.components.StudioNotificationType
import com.kimo.design.components.StudioOdometerText
import com.kimo.design.components.StudioReactiveWaveform
import com.kimo.design.components.StudioTallyDot
import com.kimo.design.tokens.KimoDesign
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoSpacing
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.roundToInt

enum class AudioStudioTab(val label: String) {
    DENOISE("Denoise"),
    RECORD_MIC("Record Mic"),
    AI_VOICE("AI Voice")
}

internal enum class VoiceDenoisePage(val title: String) {
    MAIN("Voice & Audio"),
    AUDIO_STEMS("Audio Stems"),
    PRESET_ISOLATION("Voice Isolation"),
    DE_ECHO_BUFFER("De-Echo & Buffering"),
    PRO_DSP("Pro Acoustics & Pitch"),
    TRACK_MIXER("Track Mixer")
}

internal enum class RecordMicSubPage(val title: String) {
    MAIN("Voice & Audio"),
    VOICE_EQ("Voice EQ & Shaping")
}

internal enum class AiVoiceSubPage(val title: String) {
    MAIN("Voice & Audio"),
    LANGUAGE_STYLE("Language & Voice Tone")
}

@Composable
fun StudioAudioVoiceoverDrawer(
    audioSpec: AudioEnhancementSpec,
    timelineState: MultiTrackTimelineUiState,
    projectNotes: String,
    subtitleScriptSummary: String,
    voiceoverState: VoiceoverUiState,
    recordingState: VoiceoverRecordingSnapshot = VoiceoverRecordingSnapshot(),
    initialTab: AudioStudioTab = AudioStudioTab.DENOISE,
    monitorVideoWhileRecording: Boolean = true,
    onMonitorVideoWhileRecordingChange: (Boolean) -> Unit = {},
    hapticsEnabled: Boolean,
    onUpdateAudioSpec: (AudioEnhancementSpec) -> Unit,
    onCaptureNoiseProfile: () -> Unit = {},
    onResetDenoise: () -> Unit = {},
    onOpenAiModels: () -> Unit = {},
    onToggleAbCompareBypass: (Boolean) -> Unit,
    onToggleTrackMute: (String) -> Unit,
    onUpdateTrackVolume: (String, Float) -> Unit,
    onStartRecording: () -> Unit = {},
    onPauseRecording: () -> Unit = {},
    onResumeRecording: () -> Unit = {},
    onStopRecording: () -> Unit = {},
    onToggleRecordPreview: () -> Unit = {},
    onDiscardRecording: () -> Unit = {},
    onSaveRecordingToTimeline: (autoDuck: Boolean, spec: AudioEnhancementSpec) -> Unit = { _, _ -> },
    onGenerateVoiceover: (String, VoiceoverLanguage, Float, Float, Boolean, VoiceCharacterPreset) -> Unit,
    simpleStudioMode: Boolean = false,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    var activeTab by rememberSaveable(initialTab) { mutableStateOf(initialTab) }
    var micPermissionDenied by rememberSaveable { mutableStateOf(false) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            micPermissionDenied = false
            onStartRecording()
        } else {
            micPermissionDenied = true
        }
    }

    var voiceScript by rememberSaveable {
        mutableStateOf(projectNotes.ifBlank { subtitleScriptSummary }.take(400))
    }
    var selectedLanguage by rememberSaveable { mutableStateOf(VoiceoverLanguage.ENGLISH) }
    var speechRate by rememberSaveable { mutableFloatStateOf(1.0f) }
    var voicePitch by rememberSaveable { mutableFloatStateOf(1.0f) }
    var voiceoverProfile by rememberSaveable { mutableStateOf(VoiceCharacterPreset.NATURAL) }
    var autoDuckMusic by rememberSaveable { mutableStateOf(true) }
    var denoisePage by rememberSaveable { mutableStateOf(VoiceDenoisePage.MAIN) }
    var recordMicPage by rememberSaveable { mutableStateOf(RecordMicSubPage.MAIN) }
    var aiVoicePage by rememberSaveable { mutableStateOf(AiVoiceSubPage.MAIN) }

    val isNestedPage = when (activeTab) {
        AudioStudioTab.DENOISE -> denoisePage != VoiceDenoisePage.MAIN
        AudioStudioTab.RECORD_MIC -> recordMicPage != RecordMicSubPage.MAIN
        AudioStudioTab.AI_VOICE -> aiVoicePage != AiVoiceSubPage.MAIN
    }
    val headerTitle = when (activeTab) {
        AudioStudioTab.DENOISE -> denoisePage.title
        AudioStudioTab.RECORD_MIC -> recordMicPage.title
        AudioStudioTab.AI_VOICE -> aiVoicePage.title
    }

    BackHandler(enabled = isNestedPage) {
        when (activeTab) {
            AudioStudioTab.DENOISE -> denoisePage = VoiceDenoisePage.MAIN
            AudioStudioTab.RECORD_MIC -> recordMicPage = RecordMicSubPage.MAIN
            AudioStudioTab.AI_VOICE -> aiVoicePage = AiVoiceSubPage.MAIN
        }
    }

    val waveformPreview = remember(
        audioSpec.noiseCleanEnabled,
        audioSpec.suppressionStrength,
        audioSpec.voiceIsolationLevel,
        audioSpec.voiceClarityBoost,
        audioSpec.humReduction,
        audioSpec.hissReduction,
        audioSpec.windReduction,
        timelineState.audioCompareBypass
    ) {
        val effectiveSpec = if (timelineState.audioCompareBypass) {
            audioSpec.copy(noiseCleanEnabled = false)
        } else {
            audioSpec
        }
        SpeechNoiseCleanDsp.buildPreviewWaveformComparison(effectiveSpec, barCount = 30)
    }

    val mixerTracks = remember(timelineState.trackLayers) {
        timelineState.trackLayers.filter {
            it.type == TrackType.VIDEO ||
                it.type == TrackType.AUDIO ||
                it.type == TrackType.VOICEOVER ||
                it.type == TrackType.MUSIC ||
                it.type == TrackType.SFX
        }
    }

    StudioBottomDrawer(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = KimoSpacing.md),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            EditsCustomDrawerHeader(
                title = headerTitle,
                isSubPage = isNestedPage,
                onBack = {
                    when (activeTab) {
                        AudioStudioTab.DENOISE -> denoisePage = VoiceDenoisePage.MAIN
                        AudioStudioTab.RECORD_MIC -> recordMicPage = RecordMicSubPage.MAIN
                        AudioStudioTab.AI_VOICE -> aiVoicePage = AiVoiceSubPage.MAIN
                    }
                },
                onClose = onDismiss,
                hapticsEnabled = hapticsEnabled,
                backTestTag = "audio_subpage_back",
                closeTestTag = "audio_drawer_close"
            )

            if (!isNestedPage) {
                EditsUnderlineTabRow(
                    items = AudioStudioTab.entries,
                    selectedItem = activeTab,
                    labelProvider = { it.label },
                    onSelect = { activeTab = it },
                    hapticsEnabled = hapticsEnabled,
                    testTagPrefix = "audio_drawer_tab"
                )
            }

            when (activeTab) {
                AudioStudioTab.DENOISE -> {
                    DenoiseStudioTab(
                        currentPage = denoisePage,
                        onNavigatePage = { denoisePage = it },
                        audioSpec = audioSpec,
                        waveformPreview = waveformPreview,
                        audioCompareBypass = timelineState.audioCompareBypass,
                        mixerTracks = mixerTracks,
                        hapticsEnabled = hapticsEnabled,
                        onUpdateAudioSpec = onUpdateAudioSpec,
                        onCaptureNoiseProfile = onCaptureNoiseProfile,
                        onResetDenoise = onResetDenoise,
                        onToggleAbCompareBypass = onToggleAbCompareBypass,
                        onToggleTrackMute = onToggleTrackMute,
                        onUpdateTrackVolume = onUpdateTrackVolume,
                        simpleStudioMode = simpleStudioMode
                    )
                }

                AudioStudioTab.RECORD_MIC -> {
                    RecordVoiceoverTab(
                        currentPage = recordMicPage,
                        onNavigatePage = { recordMicPage = it },
                        recordingState = recordingState,
                        audioSpec = audioSpec,
                        autoDuckMusic = autoDuckMusic,
                        monitorVideoWhileRecording = monitorVideoWhileRecording,
                        micPermissionDenied = micPermissionDenied,
                        hapticsEnabled = hapticsEnabled,
                        onAutoDuckChange = { autoDuckMusic = it },
                        onMonitorVideoChange = onMonitorVideoWhileRecordingChange,
                        onUpdateAudioSpec = onUpdateAudioSpec,
                        onStartOrRetryRecord = {
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) {
                                micPermissionDenied = false
                                KimoHaptics.performPrimaryAction(view, hapticsEnabled)
                                onStartRecording()
                            } else {
                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        onPauseRecording = onPauseRecording,
                        onResumeRecording = onResumeRecording,
                        onStopRecording = onStopRecording,
                        onTogglePreview = onToggleRecordPreview,
                        onDiscardRecording = onDiscardRecording,
                        onSaveToTimeline = { onSaveRecordingToTimeline(autoDuckMusic, audioSpec) }
                    )
                }

                AudioStudioTab.AI_VOICE -> {
                    OfflineTtsVoiceoverTab(
                        currentPage = aiVoicePage,
                        onNavigatePage = { aiVoicePage = it },
                        voiceScript = voiceScript,
                        onVoiceScriptChange = { voiceScript = it },
                        selectedLanguage = selectedLanguage,
                        onLanguageChange = { selectedLanguage = it },
                        voiceoverProfile = voiceoverProfile,
                        onVoiceProfileChange = { preset ->
                            voiceoverProfile = preset
                            voicePitch = preset.pitchBias
                        },
                        speechRate = speechRate,
                        onSpeechRateChange = { speechRate = it },
                        voicePitch = voicePitch,
                        onVoicePitchChange = { voicePitch = it },
                        autoDuckMusic = autoDuckMusic,
                        onAutoDuckChange = { autoDuckMusic = it },
                        projectNotes = projectNotes,
                        subtitleScriptSummary = subtitleScriptSummary,
                        voiceoverState = voiceoverState,
                        hapticsEnabled = hapticsEnabled,
                        onGenerateVoiceover = {
                            onGenerateVoiceover(
                                voiceScript.trim(),
                                selectedLanguage,
                                speechRate,
                                voicePitch,
                                autoDuckMusic,
                                voiceoverProfile
                            )
                        }
                    )
                }
            }
        }
    }
}

