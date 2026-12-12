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

private enum class VoiceDenoisePage(val title: String) {
    MAIN("Voice & Audio"),
    AUDIO_STEMS("Audio Stems"),
    PRESET_ISOLATION("Voice Isolation"),
    DE_ECHO_BUFFER("De-Echo & Buffering"),
    PRO_DSP("Pro Acoustics & Pitch"),
    TRACK_MIXER("Track Mixer")
}

private enum class RecordMicSubPage(val title: String) {
    MAIN("Voice & Audio"),
    VOICE_EQ("Voice EQ & Shaping")
}

private enum class AiVoiceSubPage(val title: String) {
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

@Composable
private fun DenoiseStudioTab(
    currentPage: VoiceDenoisePage,
    onNavigatePage: (VoiceDenoisePage) -> Unit,
    audioSpec: AudioEnhancementSpec,
    waveformPreview: com.kimo.core.audio.WaveformComparison,
    audioCompareBypass: Boolean,
    mixerTracks: List<TrackLayerUiState>,
    hapticsEnabled: Boolean,
    onUpdateAudioSpec: (AudioEnhancementSpec) -> Unit,
    onCaptureNoiseProfile: () -> Unit,
    onResetDenoise: () -> Unit,
    onToggleAbCompareBypass: (Boolean) -> Unit,
    onToggleTrackMute: (String) -> Unit,
    onUpdateTrackVolume: (String, Float) -> Unit,
    simpleStudioMode: Boolean = false
) {
    val context = LocalContext.current
    val deviceTier = remember(context) { DeviceAudioTierDetector.detectTier(context) }
    var showAdvancedAudio by rememberSaveable(simpleStudioMode) { mutableStateOf(!simpleStudioMode) }

    val statusColor by animateColorAsState(
        targetValue = when {
            audioCompareBypass -> KimoDesign.colors.warning
            audioSpec.noiseCleanEnabled -> KimoDesign.colors.success
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "denoise_status_color"
    )

    AnimatedContent(
        targetState = currentPage,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "voice_denoise_multilevel"
    ) { page ->
        when (page) {
            VoiceDenoisePage.MAIN -> {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // 3 Core Essential Audio Controls upfront
                    EditsCustomToggleRow(
                        title = "Noise Reduction",
                        subtitle = "Removes background hum, hiss & room noise",
                        leadingIcon = AudioIcons.Waveform,
                        leadingIconTint = KimoDesign.colors.trackAudio,
                        checked = audioSpec.noiseCleanEnabled,
                        onCheckedChange = { enabled ->
                            onUpdateAudioSpec(audioSpec.copy(noiseCleanEnabled = enabled))
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "audio_drawer_noise_clean_switch"
                    )

                    EditsCustomToggleRow(
                        title = "AI Voice Clean",
                        subtitle = if (audioSpec.deepFilterEnabled && deviceTier == AudioDeviceTier.BUDGET_LOW_RAM) {
                            "Eco Live • Full DeepFilterNet on Export"
                        } else {
                            "Deep neural foreground voice separation"
                        },
                        leadingIcon = AppIcons.Sparkle,
                        leadingIconTint = KimoDesign.colors.info,
                        checked = audioSpec.deepFilterEnabled,
                        onCheckedChange = { neuralOn ->
                            onUpdateAudioSpec(audioSpec.copy(noiseCleanEnabled = true, deepFilterEnabled = neuralOn))
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "audio_drawer_deepfilter_switch"
                    )

                    EditsCustomToggleRow(
                        title = stringResource(R.string.studio_audio_ab_compare),
                        leadingIcon = EditorIcons.Compare,
                        leadingIconTint = if (audioCompareBypass) KimoDesign.colors.warning else KimoDesign.colors.info,
                        checked = audioCompareBypass,
                        onCheckedChange = onToggleAbCompareBypass,
                        hapticsEnabled = hapticsEnabled,
                        testTag = "audio_drawer_ab_compare_switch"
                    )

                    EditsCustomCategoryRow(
                        title = "Audio Stems (Vocals • Music • Drums)",
                        valueText = if (audioSpec.stemSeparationEnabled) {
                            "V ${(audioSpec.stemVocalGain * 100f).roundToInt()}% • M ${(audioSpec.stemMusicGain * 100f).roundToInt()}%"
                        } else {
                            "Off"
                        },
                        leadingIcon = AudioIcons.Waveform,
                        onClick = { onNavigatePage(VoiceDenoisePage.AUDIO_STEMS) },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "audio_open_stems_row"
                    )

                    // Collapsible Basic / Advanced Audio Disclosure
                    EditsCustomActionPill(
                        text = if (showAdvancedAudio) {
                            "Hide advanced audio & mixer"
                        } else {
                            "Advanced audio, EQ & mixer (${audioSpec.preset.label})"
                        },
                        leadingIcon = if (showAdvancedAudio) AppIcons.ExpandLess else AppIcons.ExpandMore,
                        selected = showAdvancedAudio,
                        onClick = { showAdvancedAudio = !showAdvancedAudio },
                        hapticsEnabled = hapticsEnabled,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "audio_basic_advanced_toggle"
                    )

                    androidx.compose.animation.AnimatedVisibility(visible = showAdvancedAudio) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            EditsCustomSectionContainer {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Voice Cleanup Meter",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = when {
                                                audioCompareBypass -> "Auditioning original audio"
                                                audioSpec.noiseCleanEnabled -> "${audioSpec.preset.label} preset active"
                                                else -> "Enable to isolate voice cleanly"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(statusColor.copy(alpha = 0.14f))
                                            .padding(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = when {
                                                audioCompareBypass -> "A/B Raw"
                                                audioSpec.noiseCleanEnabled -> String.format(
                                                    Locale.US,
                                                    "-%.1f dB",
                                                    waveformPreview.estimatedNoiseReductionDb
                                                )
                                                else -> "Bypass"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = statusColor
                                        )
                                    }
                                }

                                val rawWaveColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.24f)
                                val cleanWaveColor = if (audioCompareBypass) KimoDesign.colors.warning else KimoDesign.colors.trackAudio
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                                        .padding(horizontal = 8.dp, vertical = 6.dp)
                                ) {
                                    Canvas(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(42.dp)
                                            .testTag("audio_waveform_comparison_canvas")
                                    ) {
                                        val count = waveformPreview.rawBars.size.coerceAtLeast(1)
                                        val slotW = size.width / count
                                        val barW = (slotW * 0.54f).coerceAtLeast(3f)
                                        val centerY = size.height / 2f

                                        for (i in 0 until count) {
                                            val x = i * slotW + (slotW - barW) / 2f
                                            val rawH = (waveformPreview.rawBars[i] * size.height * 0.92f).coerceAtLeast(4f)
                                            val cleanH = (waveformPreview.cleanedBars[i] * size.height * 0.92f).coerceAtLeast(3f)
                                            drawRoundRect(
                                                color = rawWaveColor,
                                                topLeft = Offset(x, centerY - rawH / 2f),
                                                size = Size(barW, rawH),
                                                cornerRadius = CornerRadius(4f, 4f)
                                            )
                                            drawRoundRect(
                                                color = cleanWaveColor,
                                                topLeft = Offset(x, centerY - cleanH / 2f),
                                                size = Size(barW, cleanH),
                                                cornerRadius = CornerRadius(4f, 4f)
                                            )
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    EditsCustomActionPill(
                                        text = if (audioSpec.capturedNoiseFloorRms != null) "Recalibrate" else "Sample Noise",
                                        leadingIcon = EditorIcons.Tune,
                                        selected = audioSpec.capturedNoiseFloorRms != null,
                                        onClick = onCaptureNoiseProfile,
                                        hapticsEnabled = hapticsEnabled,
                                        modifier = Modifier.weight(1f),
                                        testTag = "audio_capture_noise_profile_button"
                                    )
                                    EditsCustomActionPill(
                                        text = "Reset",
                                        leadingIcon = AppIcons.Reset,
                                        onClick = onResetDenoise,
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "audio_reset_denoise_button"
                                    )
                                }
                            }

                            EditsCustomCategoryRow(
                                title = "Voice Isolation & Clarity",
                                valueText = "${audioSpec.preset.label} • ${(audioSpec.suppressionStrength * 100f).roundToInt()}%",
                                leadingIcon = EditorIcons.Tune,
                                onClick = { onNavigatePage(VoiceDenoisePage.PRESET_ISOLATION) },
                                hapticsEnabled = hapticsEnabled,
                                testTag = "audio_open_isolation_row"
                            )

                            EditsCustomCategoryRow(
                                title = "De-Echo & Buffering",
                                valueText = "${(audioSpec.deReverbStrength * 100f).roundToInt()}%",
                                leadingIcon = AudioIcons.Waveform,
                                onClick = { onNavigatePage(VoiceDenoisePage.DE_ECHO_BUFFER) },
                                hapticsEnabled = hapticsEnabled,
                                testTag = "audio_open_dereverb_row"
                            )

                            EditsCustomCategoryRow(
                                title = "Pro Acoustics & Pitch",
                                valueText = if (audioSpec.denoiseModeAuto) "Auto" else "Manual",
                                leadingIcon = AppIcons.Sparkle,
                                onClick = { onNavigatePage(VoiceDenoisePage.PRO_DSP) },
                                hapticsEnabled = hapticsEnabled,
                                showBottomDivider = mixerTracks.isNotEmpty(),
                                testTag = "audio_toggle_advanced_dsp"
                            )

                            if (mixerTracks.isNotEmpty()) {
                                EditsCustomCategoryRow(
                                    title = "Track Mixer",
                                    valueText = "${mixerTracks.size} tracks",
                                    leadingIcon = AudioIcons.VolumeOn,
                                    onClick = { onNavigatePage(VoiceDenoisePage.TRACK_MIXER) },
                                    hapticsEnabled = hapticsEnabled,
                                    showBottomDivider = false,
                                    testTag = "audio_open_mixer_row"
                                )
                            }
                        }
                    }
                }
            }

            VoiceDenoisePage.PRESET_ISOLATION -> {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    EditsCustomSegmentedBar(
                        items = NoiseCleanPreset.entries,
                        selectedItem = audioSpec.preset,
                        labelFor = { it.label },
                        onSelect = { preset ->
                            onUpdateAudioSpec(
                                audioSpec.copy(
                                    noiseCleanEnabled = true,
                                    preset = preset,
                                    suppressionStrength = preset.suppressionStrength,
                                    voiceIsolationLevel = preset.voiceIsolation,
                                    deReverbStrength = preset.deReverbStrength,
                                    deClickSmoothEnabled = true
                                )
                            )
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTagPrefix = "audio_drawer_preset"
                    )
                    EditsCustomSectionContainer {
                        DspSliderRow(
                            label = "Background Cut",
                            valueText = "${(audioSpec.suppressionStrength * 100f).roundToInt()}%",
                            value = audioSpec.suppressionStrength.coerceIn(0f, 1f),
                            onValueChange = { v ->
                                onUpdateAudioSpec(
                                    audioSpec.copy(
                                        noiseCleanEnabled = true,
                                        suppressionStrength = v,
                                        voiceIsolationLevel = (v * 0.96f).coerceIn(0f, 1f)
                                    )
                                )
                            },
                            testTag = "audio_suppression_slider"
                        )
                        DspSliderRow(
                            label = "Voice Isolation",
                            valueText = "${(audioSpec.voiceIsolationLevel * 100f).roundToInt()}%",
                            value = audioSpec.voiceIsolationLevel.coerceIn(0f, 1f),
                            onValueChange = { v ->
                                onUpdateAudioSpec(audioSpec.copy(noiseCleanEnabled = true, voiceIsolationLevel = v))
                            },
                            testTag = "audio_voice_isolation_slider"
                        )
                        DspSliderRow(
                            label = "Voice Clarity",
                            valueText = "${(audioSpec.voiceClarityBoost * 100f).roundToInt()}%",
                            value = audioSpec.voiceClarityBoost.coerceIn(0f, 1f),
                            onValueChange = { v ->
                                onUpdateAudioSpec(audioSpec.copy(noiseCleanEnabled = true, voiceClarityBoost = v))
                            },
                            testTag = "audio_clarity_slider"
                        )
                    }
                    if (audioSpec.deepFilterEnabled && deviceTier == AudioDeviceTier.BUDGET_LOW_RAM) {
                        EditsCustomActionPill(
                            text = "Preview 5s Neural Sample",
                            leadingIcon = EditorIcons.Play,
                            selected = true,
                            onClick = {
                                StudioAudioCleanupChainFactory.previewFiveSecondNeuralSample(context, audioSpec)
                            },
                            hapticsEnabled = hapticsEnabled,
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "audio_preview_neural_sample_button"
                        )
                        EditsCustomToggleRow(
                            title = "Force Live Neural Preview",
                            leadingIcon = EditorIcons.Tune,
                            checked = audioSpec.forceLiveNeuralPreview,
                            onCheckedChange = { forced ->
                                onUpdateAudioSpec(audioSpec.copy(forceLiveNeuralPreview = forced))
                            },
                            hapticsEnabled = hapticsEnabled,
                            showBottomDivider = false,
                            testTag = "audio_force_live_neural_switch"
                        )
                    }
                }
            }

            VoiceDenoisePage.DE_ECHO_BUFFER -> {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    EditsCustomSectionContainer {
                        DspSliderRow(
                            label = "De-Echo & Reverb",
                            valueText = "${(audioSpec.deReverbStrength * 100f).roundToInt()}%",
                            value = audioSpec.deReverbStrength.coerceIn(0f, 1f),
                            onValueChange = { v ->
                                onUpdateAudioSpec(audioSpec.copy(noiseCleanEnabled = true, deReverbStrength = v))
                            },
                            testTag = "audio_dereverb_slider"
                        )
                    }
                    EditsCustomToggleRow(
                        title = "Smooth Buffering & Clicks",
                        subtitle = "Bridges micro-dropouts and removes mouth clicks",
                        leadingIcon = AudioIcons.Waveform,
                        leadingIconTint = KimoDesign.colors.trackAudio,
                        checked = audioSpec.deClickSmoothEnabled,
                        onCheckedChange = { enabled ->
                            onUpdateAudioSpec(audioSpec.copy(noiseCleanEnabled = true, deClickSmoothEnabled = enabled))
                        },
                        hapticsEnabled = hapticsEnabled,
                        showBottomDivider = false,
                        testTag = "audio_drawer_debuffer_switch"
                    )
                }
            }

            VoiceDenoisePage.PRO_DSP -> {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    EditsCustomSegmentedBar(
                        items = listOf(true, false),
                        selectedItem = audioSpec.denoiseModeAuto,
                        labelFor = { if (it) "Auto Denoise" else "Manual Spectral" },
                        onSelect = { autoMode ->
                            onUpdateAudioSpec(audioSpec.copy(noiseCleanEnabled = true, denoiseModeAuto = autoMode))
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTagPrefix = "audio_denoise_mode"
                    )
                    if (audioSpec.capturedNoiseFloorRms != null) {
                        Text(
                            text = String.format(
                                Locale.US,
                                "Ambient noise floor calibrated (%.4f RMS)",
                                audioSpec.capturedNoiseFloorRms
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = KimoDesign.colors.success
                        )
                    }
                    EditsCustomSectionContainer {
                        DspSliderRow(
                            label = "50/60 Hz Hum Cut",
                            valueText = "${(audioSpec.humReduction * 100f).roundToInt()}%",
                            value = audioSpec.humReduction.coerceIn(0f, 1f),
                            onValueChange = { v ->
                                onUpdateAudioSpec(audioSpec.copy(noiseCleanEnabled = true, denoiseModeAuto = false, humReduction = v))
                            },
                            testTag = "audio_hum_reduction_slider"
                        )
                        DspSliderRow(
                            label = "De-Hiss High Cut",
                            valueText = "${(audioSpec.hissReduction * 100f).roundToInt()}%",
                            value = audioSpec.hissReduction.coerceIn(0f, 1f),
                            onValueChange = { v ->
                                onUpdateAudioSpec(audioSpec.copy(noiseCleanEnabled = true, denoiseModeAuto = false, hissReduction = v))
                            },
                            testTag = "audio_hiss_reduction_slider"
                        )
                        DspSliderRow(
                            label = "Wind Rumble Cut",
                            valueText = "${(audioSpec.windReduction * 100f).roundToInt()}%",
                            value = audioSpec.windReduction.coerceIn(0f, 1f),
                            onValueChange = { v ->
                                onUpdateAudioSpec(audioSpec.copy(noiseCleanEnabled = true, denoiseModeAuto = false, windReduction = v))
                            },
                            testTag = "audio_wind_reduction_slider"
                        )
                        DspSliderRow(
                            label = "Voice Pitch",
                            valueText = String.format(Locale.US, "%.2fx", audioSpec.pitchFactor),
                            value = audioSpec.pitchFactor.coerceIn(0.65f, 1.45f),
                            valueRange = 0.65f..1.45f,
                            onValueChange = { p -> onUpdateAudioSpec(audioSpec.copy(pitchFactor = p)) },
                            testTag = "audio_pitch_slider"
                        )
                    }
                    if (abs(audioSpec.pitchFactor - 1.0f) > 0.02f) {
                        EditsCustomActionPill(
                            text = "Reset Pitch (1.00x)",
                            onClick = {
                                onUpdateAudioSpec(
                                    audioSpec.copy(
                                        pitchFactor = 1.0f,
                                        voiceProfile = VoiceCharacterPreset.NATURAL
                                    )
                                )
                            },
                            hapticsEnabled = hapticsEnabled,
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "audio_reset_pitch_button"
                        )
                    }
                }
            }

            VoiceDenoisePage.TRACK_MIXER -> {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    mixerTracks.forEachIndexed { idx, layer ->
                        Column(
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (layer.muted) MaterialTheme.colorScheme.outline
                                                else KimoDesign.colors.trackAudio
                                            )
                                    )
                                    Text(
                                        text = "${layer.name} (${layer.clips.size})",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = if (layer.muted) "Muted" else "${(layer.averageVolume * 100f).roundToInt()}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (layer.muted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(end = 4.dp)
                                )
                                StudioIconButton(
                                    icon = if (layer.muted) AudioIcons.VolumeMute else AudioIcons.VolumeOn,
                                    contentDescription = if (layer.muted) "Unmute ${layer.name}" else "Mute ${layer.name}",
                                    tint = if (layer.muted) KimoDesign.colors.destructive else KimoDesign.colors.info,
                                    onClick = { onToggleTrackMute(layer.trackId) },
                                    hapticsEnabled = hapticsEnabled,
                                    testTag = "mixer_mute_${layer.trackId}"
                                )
                            }
                            EditsCustomSlider(
                                label = "",
                                valueText = "",
                                value = layer.averageVolume.coerceIn(0f, 1.5f),
                                onValueChange = { gain -> onUpdateTrackVolume(layer.trackId, gain) },
                                valueRange = 0f..1.5f,
                                enabled = !layer.muted && layer.clips.isNotEmpty(),
                                compact = true,
                                hapticsEnabled = hapticsEnabled,
                                testTag = "mixer_gain_${layer.trackId}"
                            )
                            if (idx < mixerTracks.lastIndex) {
                                EditsCustomDivider()
                            }
                        }
                    }
                }
            }

            VoiceDenoisePage.AUDIO_STEMS -> {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    EditsCustomToggleRow(
                        title = "Enable Stem Separation",
                        subtitle = "Real-time Vocals, Music & Drums isolation (Preview + Export)",
                        leadingIcon = AudioIcons.Waveform,
                        leadingIconTint = KimoDesign.colors.trackAudio,
                        checked = audioSpec.stemSeparationEnabled,
                        onCheckedChange = { enabled ->
                            onUpdateAudioSpec(audioSpec.copy(stemSeparationEnabled = enabled))
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "audio_stems_enable_switch"
                    )

                    EditsCustomSectionContainer {
                        Text(
                            text = "Quick Stem Presets",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            EditsCustomActionPill(
                                text = "Vocals Only",
                                selected = audioSpec.stemSeparationEnabled &&
                                    audioSpec.stemVocalGain >= 1.1f &&
                                    audioSpec.stemMusicGain <= 0.1f,
                                onClick = {
                                    onUpdateAudioSpec(
                                        audioSpec.copy(
                                            stemSeparationEnabled = true,
                                            stemVocalGain = 1.25f,
                                            stemMusicGain = 0.0f,
                                            stemDrumsGain = 0.05f
                                        )
                                    )
                                },
                                hapticsEnabled = hapticsEnabled,
                                modifier = Modifier.weight(1f),
                                testTag = "audio_stem_preset_vocals"
                            )
                            EditsCustomActionPill(
                                text = "Karaoke",
                                selected = audioSpec.stemSeparationEnabled &&
                                    audioSpec.stemVocalGain <= 0.1f &&
                                    audioSpec.stemMusicGain >= 1.0f,
                                onClick = {
                                    onUpdateAudioSpec(
                                        audioSpec.copy(
                                            stemSeparationEnabled = true,
                                            stemVocalGain = 0.0f,
                                            stemMusicGain = 1.15f,
                                            stemDrumsGain = 1.05f
                                        )
                                    )
                                },
                                hapticsEnabled = hapticsEnabled,
                                modifier = Modifier.weight(1f),
                                testTag = "audio_stem_preset_karaoke"
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            EditsCustomActionPill(
                                text = "Podcast Focus",
                                selected = audioSpec.stemSeparationEnabled &&
                                    audioSpec.stemVocalGain >= 1.15f &&
                                    audioSpec.stemMusicGain in 0.15f..0.45f,
                                onClick = {
                                    onUpdateAudioSpec(
                                        audioSpec.copy(
                                            stemSeparationEnabled = true,
                                            stemVocalGain = 1.3f,
                                            stemMusicGain = 0.25f,
                                            stemDrumsGain = 0.2f
                                        )
                                    )
                                },
                                hapticsEnabled = hapticsEnabled,
                                modifier = Modifier.weight(1f),
                                testTag = "audio_stem_preset_podcast"
                            )
                            EditsCustomActionPill(
                                text = "Punchy Drums",
                                selected = audioSpec.stemSeparationEnabled &&
                                    audioSpec.stemDrumsGain >= 1.25f,
                                onClick = {
                                    onUpdateAudioSpec(
                                        audioSpec.copy(
                                            stemSeparationEnabled = true,
                                            stemVocalGain = 0.95f,
                                            stemMusicGain = 0.85f,
                                            stemDrumsGain = 1.4f
                                        )
                                    )
                                },
                                hapticsEnabled = hapticsEnabled,
                                modifier = Modifier.weight(1f),
                                testTag = "audio_stem_preset_drums"
                            )
                            EditsCustomActionPill(
                                text = "Reset",
                                onClick = {
                                    onUpdateAudioSpec(
                                        audioSpec.copy(
                                            stemSeparationEnabled = false,
                                            stemVocalGain = 1.0f,
                                            stemMusicGain = 1.0f,
                                            stemDrumsGain = 1.0f
                                        )
                                    )
                                },
                                hapticsEnabled = hapticsEnabled,
                                testTag = "audio_stem_preset_reset"
                            )
                        }
                    }

                    EditsCustomSectionContainer {
                        EditsCustomSlider(
                            label = "Vocals (Speech & Lead)",
                            value = audioSpec.stemVocalGain,
                            valueRange = 0f..1.5f,
                            valueText = "${(audioSpec.stemVocalGain * 100f).roundToInt()}%",
                            onValueChange = { v ->
                                onUpdateAudioSpec(audioSpec.copy(stemSeparationEnabled = true, stemVocalGain = v))
                            },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "audio_stem_vocals_slider"
                        )
                        EditsCustomDivider()
                        EditsCustomSlider(
                            label = "Music & Harmony Bed",
                            value = audioSpec.stemMusicGain,
                            valueRange = 0f..1.5f,
                            valueText = "${(audioSpec.stemMusicGain * 100f).roundToInt()}%",
                            onValueChange = { v ->
                                onUpdateAudioSpec(audioSpec.copy(stemSeparationEnabled = true, stemMusicGain = v))
                            },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "audio_stem_music_slider"
                        )
                        EditsCustomDivider()
                        EditsCustomSlider(
                            label = "Drums & Kick Transients",
                            value = audioSpec.stemDrumsGain,
                            valueRange = 0f..1.5f,
                            valueText = "${(audioSpec.stemDrumsGain * 100f).roundToInt()}%",
                            onValueChange = { v ->
                                onUpdateAudioSpec(audioSpec.copy(stemSeparationEnabled = true, stemDrumsGain = v))
                            },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "audio_stem_drums_slider"
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RecordVoiceoverTab(
    currentPage: RecordMicSubPage,
    onNavigatePage: (RecordMicSubPage) -> Unit,
    recordingState: VoiceoverRecordingSnapshot,
    audioSpec: AudioEnhancementSpec,
    autoDuckMusic: Boolean,
    monitorVideoWhileRecording: Boolean,
    micPermissionDenied: Boolean,
    hapticsEnabled: Boolean,
    onAutoDuckChange: (Boolean) -> Unit,
    onMonitorVideoChange: (Boolean) -> Unit,
    onUpdateAudioSpec: (AudioEnhancementSpec) -> Unit,
    onStartOrRetryRecord: () -> Unit,
    onPauseRecording: () -> Unit,
    onResumeRecording: () -> Unit,
    onStopRecording: () -> Unit,
    onTogglePreview: () -> Unit,
    onDiscardRecording: () -> Unit,
    onSaveToTimeline: () -> Unit
) {
    val view = LocalView.current
    var preRollCountdownEnabled by rememberSaveable { mutableStateOf(false) }
    var countdownRemainingSec by remember { mutableIntStateOf(0) }

    LaunchedEffect(countdownRemainingSec) {
        if (countdownRemainingSec > 0) {
            delay(1000L)
            val next = countdownRemainingSec - 1
            countdownRemainingSec = next
            if (next == 0) {
                KimoHaptics.performPrimaryAction(view, hapticsEnabled)
                onStartOrRetryRecord()
            }
        }
    }

    if (micPermissionDenied) {
        StudioNotificationBanner(
            visible = true,
            message = "Microphone permission is needed for live voiceover recording. Tap Record Voiceover to allow access.",
            type = StudioNotificationType.WARNING,
            onDismiss = {}
        )
    }

    recordingState.errorMessage?.let { err ->
        StudioNotificationBanner(
            visible = true,
            message = err,
            type = StudioNotificationType.WARNING,
            onDismiss = {}
        )
    }

    val totalTenths = (recordingState.elapsedMs / 100L).coerceAtLeast(0L)
    val mins = totalTenths / 600L
    val secs = (totalTenths / 10L) % 60L
    val tenths = totalTenths % 10L
    val timerLabel = String.format(Locale.US, "%02d:%02d.%d", mins, secs, tenths)
    val latestAmp = recordingState.waveformPeaks.lastOrNull()?.coerceIn(0.001f, 1f) ?: 0.001f
    val dbValue = (20.0 * log10(latestAmp.toDouble())).toInt().coerceIn(-60, 0)
    val isLiveRecording = recordingState.status == VoiceoverRecordStatus.RECORDING

    AnimatedContent(
        targetState = currentPage,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "record_mic_multilevel"
    ) { page ->
        when (page) {
            RecordMicSubPage.MAIN -> {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    EditsCustomSectionContainer {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                StudioTallyDot(
                                    active = isLiveRecording || countdownRemainingSec > 0,
                                    color = when {
                                        isLiveRecording || countdownRemainingSec > 0 -> MaterialTheme.colorScheme.error
                                        recordingState.status == VoiceoverRecordStatus.STOPPED_READY -> KimoDesign.colors.success
                                        else -> MaterialTheme.colorScheme.primary
                                    },
                                    dotSize = 9.dp
                                )
                                Column {
                                    Text(
                                        text = when {
                                            countdownRemainingSec > 0 -> "Starting in $countdownRemainingSec…"
                                            recordingState.status == VoiceoverRecordStatus.IDLE -> "Studio Mic Ready"
                                            recordingState.status == VoiceoverRecordStatus.RECORDING -> "Recording Live"
                                            recordingState.status == VoiceoverRecordStatus.PAUSED -> "Paused"
                                            else -> "Take Ready"
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "48 kHz WAV • Voiceover track",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                StudioOdometerText(
                                    text = if (countdownRemainingSec > 0) "00:0$countdownRemainingSec" else timerLabel,
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    color = if (isLiveRecording || countdownRemainingSec > 0) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    },
                                    modifier = Modifier.testTag(
                                        if (countdownRemainingSec > 0) "voiceover_countdown_badge" else "voiceover_record_timer"
                                    )
                                )
                                StudioOdometerText(
                                    text = if (isLiveRecording) "$dbValue dBFS" else "Mic Level",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.testTag("voiceover_db_meter")
                                )
                            }
                        }

                        val barColor = if (isLiveRecording) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                        val placeholderBarColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.2f)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            StudioReactiveWaveform(
                                peaks = recordingState.waveformPeaks,
                                active = isLiveRecording,
                                activeColor = barColor,
                                idleColor = placeholderBarColor,
                                barCount = 44,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp)
                                    .testTag("voiceover_live_waveform")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            when (recordingState.status) {
                                VoiceoverRecordStatus.IDLE -> {
                                    if (countdownRemainingSec > 0) {
                                        EditsCustomActionPill(
                                            text = "Cancel ($countdownRemainingSec)",
                                            leadingIcon = AppIcons.Close,
                                            onClick = { countdownRemainingSec = 0 },
                                            hapticsEnabled = hapticsEnabled,
                                            modifier = Modifier.fillMaxWidth(),
                                            testTag = "voiceover_cancel_countdown_button"
                                        )
                                    } else {
                                        EditsCustomPrimaryCta(
                                            text = if (preRollCountdownEnabled) "Record (3s Countdown)" else "Record Voiceover",
                                            leadingIcon = AudioIcons.Microphone,
                                            onClick = {
                                                if (preRollCountdownEnabled) {
                                                    countdownRemainingSec = 3
                                                } else {
                                                    onStartOrRetryRecord()
                                                }
                                            },
                                            hapticsEnabled = hapticsEnabled,
                                            modifier = Modifier.fillMaxWidth(),
                                            testTag = "voiceover_start_record_button"
                                        )
                                    }
                                }

                                VoiceoverRecordStatus.RECORDING -> {
                                    EditsCustomActionPill(
                                        text = "Pause",
                                        leadingIcon = EditorIcons.Pause,
                                        onClick = onPauseRecording,
                                        hapticsEnabled = hapticsEnabled,
                                        modifier = Modifier.weight(1f),
                                        testTag = "voiceover_pause_record_button"
                                    )
                                    EditsCustomPrimaryCta(
                                        text = "Stop",
                                        leadingIcon = EditorIcons.Stop,
                                        onClick = {
                                            KimoHaptics.performConfirm(view, hapticsEnabled)
                                            onStopRecording()
                                        },
                                        hapticsEnabled = hapticsEnabled,
                                        modifier = Modifier.weight(1f),
                                        testTag = "voiceover_stop_record_button"
                                    )
                                }

                                VoiceoverRecordStatus.PAUSED -> {
                                    EditsCustomPrimaryCta(
                                        text = "Resume",
                                        leadingIcon = AudioIcons.Microphone,
                                        onClick = onResumeRecording,
                                        hapticsEnabled = hapticsEnabled,
                                        modifier = Modifier.weight(1f),
                                        testTag = "voiceover_resume_record_button"
                                    )
                                    EditsCustomActionPill(
                                        text = "Stop",
                                        leadingIcon = EditorIcons.Stop,
                                        onClick = {
                                            KimoHaptics.performConfirm(view, hapticsEnabled)
                                            onStopRecording()
                                        },
                                        hapticsEnabled = hapticsEnabled,
                                        modifier = Modifier.weight(1f),
                                        testTag = "voiceover_stop_record_button"
                                    )
                                }

                                VoiceoverRecordStatus.STOPPED_READY -> {
                                    StudioIconButton(
                                        icon = if (recordingState.isPreviewPlaying) EditorIcons.Pause else EditorIcons.Play,
                                        contentDescription = "Preview Take",
                                        onClick = onTogglePreview,
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "voiceover_preview_take_button"
                                    )
                                    EditsCustomActionPill(
                                        text = "Retake",
                                        leadingIcon = AppIcons.Refresh,
                                        onClick = onStartOrRetryRecord,
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "voiceover_retake_button"
                                    )
                                    StudioIconButton(
                                        icon = AppIcons.Delete,
                                        contentDescription = "Delete Take",
                                        tint = MaterialTheme.colorScheme.error,
                                        onClick = onDiscardRecording,
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "voiceover_delete_take_button"
                                    )
                                    EditsCustomPrimaryCta(
                                        text = "Add Track",
                                        leadingIcon = AppIcons.CheckCircleFilled,
                                        onClick = onSaveToTimeline,
                                        hapticsEnabled = hapticsEnabled,
                                        modifier = Modifier.weight(1f),
                                        testTag = "voiceover_save_take_button"
                                    )
                                }
                            }
                        }
                    }

                    EditsCustomToggleRow(
                        title = "3-Second Pre-Roll Countdown",
                        leadingIcon = CameraIcons.Timer,
                        leadingIconTint = MaterialTheme.colorScheme.primary,
                        checked = preRollCountdownEnabled,
                        onCheckedChange = { preRollCountdownEnabled = it },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "voiceover_countdown_switch"
                    )
                    EditsCustomToggleRow(
                        title = "Monitor Video While Recording",
                        leadingIcon = EditorIcons.Play,
                        leadingIconTint = KimoDesign.colors.info,
                        checked = monitorVideoWhileRecording,
                        onCheckedChange = onMonitorVideoChange,
                        hapticsEnabled = hapticsEnabled,
                        testTag = "voiceover_monitor_video_switch"
                    )
                    EditsCustomToggleRow(
                        title = "Auto-Duck Background Music",
                        leadingIcon = AudioIcons.VolumeOn,
                        leadingIconTint = KimoDesign.colors.trackAudio,
                        checked = autoDuckMusic,
                        onCheckedChange = onAutoDuckChange,
                        hapticsEnabled = hapticsEnabled,
                        testTag = "voiceover_live_autoduck_switch"
                    )
                    EditsCustomCategoryRow(
                        title = "Voice EQ & Shaping",
                        valueText = audioSpec.channelMode.label,
                        leadingIcon = EditorIcons.Tune,
                        onClick = { onNavigatePage(RecordMicSubPage.VOICE_EQ) },
                        hapticsEnabled = hapticsEnabled,
                        showBottomDivider = false,
                        testTag = "voiceover_toggle_voice_fx"
                    )
                }
            }

            RecordMicSubPage.VOICE_EQ -> {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    EditsCustomSegmentedBar(
                        items = AudioChannelMode.entries,
                        selectedItem = audioSpec.channelMode,
                        labelFor = {
                            when (it) {
                                AudioChannelMode.STEREO -> "Stereo"
                                AudioChannelMode.MONO -> "Mono"
                                AudioChannelMode.LEFT_ONLY -> "Left"
                                AudioChannelMode.RIGHT_ONLY -> "Right"
                            }
                        },
                        onSelect = { onUpdateAudioSpec(audioSpec.copy(channelMode = it)) },
                        hapticsEnabled = hapticsEnabled,
                        testTagPrefix = "voiceover_channel_mode"
                    )
                    EditsCustomSectionContainer {
                        DspSliderRow(
                            label = "Compressor",
                            valueText = "${(audioSpec.compressionAmount * 100f).roundToInt()}%",
                            value = audioSpec.compressionAmount.coerceIn(0f, 1f),
                            onValueChange = { onUpdateAudioSpec(audioSpec.copy(compressionAmount = it)) },
                            testTag = "voiceover_compression_slider"
                        )
                        DspSliderRow(
                            label = "Room Reverb",
                            valueText = "${(audioSpec.reverbWetMix * 100f).roundToInt()}%",
                            value = audioSpec.reverbWetMix.coerceIn(0f, 0.75f),
                            valueRange = 0f..0.75f,
                            onValueChange = { onUpdateAudioSpec(audioSpec.copy(reverbWetMix = it)) },
                            testTag = "voiceover_reverb_slider"
                        )
                        DspSliderRow(
                            label = "Low / Warmth",
                            valueText = String.format(Locale.US, "%+.1f dB", audioSpec.eqLowDb),
                            value = audioSpec.eqLowDb.coerceIn(-12f, 12f),
                            valueRange = -12f..12f,
                            onValueChange = { onUpdateAudioSpec(audioSpec.copy(eqLowDb = it)) },
                            testTag = "voiceover_eq_low_slider"
                        )
                        DspSliderRow(
                            label = "Presence / Mid",
                            valueText = String.format(Locale.US, "%+.1f dB", audioSpec.eqMidDb),
                            value = audioSpec.eqMidDb.coerceIn(-12f, 12f),
                            valueRange = -12f..12f,
                            onValueChange = { onUpdateAudioSpec(audioSpec.copy(eqMidDb = it)) },
                            testTag = "voiceover_eq_mid_slider"
                        )
                        DspSliderRow(
                            label = "Air / High",
                            valueText = String.format(Locale.US, "%+.1f dB", audioSpec.eqHighDb),
                            value = audioSpec.eqHighDb.coerceIn(-12f, 12f),
                            valueRange = -12f..12f,
                            onValueChange = { onUpdateAudioSpec(audioSpec.copy(eqHighDb = it)) },
                            testTag = "voiceover_eq_high_slider"
                        )
                    }
                    EditsCustomToggleRow(
                        title = "Loudness Normalize (-14 LUFS)",
                        leadingIcon = AudioIcons.Waveform,
                        leadingIconTint = KimoDesign.colors.trackAudio,
                        checked = audioSpec.normalizeEnabled,
                        onCheckedChange = { onUpdateAudioSpec(audioSpec.copy(normalizeEnabled = it)) },
                        hapticsEnabled = hapticsEnabled,
                        showBottomDivider = false,
                        testTag = "voiceover_normalize_switch"
                    )
                }
            }
        }
    }
}

@Composable
private fun OfflineTtsVoiceoverTab(
    currentPage: AiVoiceSubPage,
    onNavigatePage: (AiVoiceSubPage) -> Unit,
    voiceScript: String,
    onVoiceScriptChange: (String) -> Unit,
    selectedLanguage: VoiceoverLanguage,
    onLanguageChange: (VoiceoverLanguage) -> Unit,
    voiceoverProfile: VoiceCharacterPreset,
    onVoiceProfileChange: (VoiceCharacterPreset) -> Unit,
    speechRate: Float,
    onSpeechRateChange: (Float) -> Unit,
    voicePitch: Float,
    onVoicePitchChange: (Float) -> Unit,
    autoDuckMusic: Boolean,
    onAutoDuckChange: (Boolean) -> Unit,
    projectNotes: String,
    subtitleScriptSummary: String,
    voiceoverState: VoiceoverUiState,
    hapticsEnabled: Boolean,
    onGenerateVoiceover: () -> Unit
) {
    AnimatedContent(
        targetState = currentPage,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "ai_voice_multilevel"
    ) { page ->
        when (page) {
            AiVoiceSubPage.MAIN -> {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    EditsCustomSectionContainer {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Narration Script",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (projectNotes.isNotBlank()) {
                                    EditsCustomActionPill(
                                        text = "Notes",
                                        leadingIcon = MediaIcons.Document,
                                        onClick = { onVoiceScriptChange(projectNotes.take(400)) },
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "voiceover_fill_notes_button"
                                    )
                                }
                                if (subtitleScriptSummary.isNotBlank()) {
                                    EditsCustomActionPill(
                                        text = "Captions",
                                        leadingIcon = EditorIcons.Subtitles,
                                        onClick = { onVoiceScriptChange(subtitleScriptSummary.take(400)) },
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "voiceover_fill_subtitles_button"
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = voiceScript,
                            onValueChange = onVoiceScriptChange,
                            label = { Text("Narration script (offline TTS)") },
                            placeholder = { Text("Type English or Hindi narration to place on Voiceover track…") },
                            minLines = 3,
                            maxLines = 5,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("voiceover_script_input")
                        )
                    }

                    EditsCustomCategoryRow(
                        title = "Language & Voice Tone",
                        valueText = "${selectedLanguage.label} • ${voiceoverProfile.label}",
                        leadingIcon = AudioIcons.Voiceover,
                        onClick = { onNavigatePage(AiVoiceSubPage.LANGUAGE_STYLE) },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "voiceover_open_language_style_row"
                    )

                    EditsCustomToggleRow(
                        title = "Auto-Duck Background Audio",
                        leadingIcon = AudioIcons.VolumeOn,
                        leadingIconTint = KimoDesign.colors.info,
                        checked = autoDuckMusic,
                        onCheckedChange = onAutoDuckChange,
                        hapticsEnabled = hapticsEnabled,
                        showBottomDivider = false,
                        testTag = "voiceover_auto_duck_switch"
                    )

                    EditsCustomPrimaryCta(
                        text = stringResource(R.string.studio_voiceover_generate_cta),
                        leadingIcon = AudioIcons.Voiceover,
                        enabled = voiceScript.isNotBlank() && voiceoverState !is VoiceoverUiState.Generating,
                        onClick = onGenerateVoiceover,
                        hapticsEnabled = hapticsEnabled,
                        testTag = "voiceover_generate_button"
                    )

                    when (voiceoverState) {
                        is VoiceoverUiState.Generating -> {
                            EditsCustomSectionContainer {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(KimoSpacing.sm)
                                ) {
                                    StudioLoadingSpinner(
                                        color = MaterialTheme.colorScheme.primary,
                                        strokeWidth = 2.5.dp,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Text(
                                        text = voiceoverState.message,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                        is VoiceoverUiState.Error -> {
                            StudioNotificationBanner(
                                visible = true,
                                message = voiceoverState.message,
                                type = StudioNotificationType.WARNING,
                                onDismiss = {}
                            )
                        }
                        is VoiceoverUiState.Ready -> {
                            val res = voiceoverState.result
                            if (!res.notice.isNullOrBlank()) {
                                StudioNotificationBanner(
                                    visible = true,
                                    message = res.notice,
                                    type = StudioNotificationType.INFO,
                                    onDismiss = {}
                                )
                            } else {
                                Text(
                                    text = String.format(
                                        Locale.US,
                                        "Offline narration added to Voiceover track (%.1fs).",
                                        res.durationUs / 1_000_000.0
                                    ),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = KimoDesign.colors.success,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                                )
                            }
                        }
                        VoiceoverUiState.Idle -> Unit
                    }
                }
            }

            AiVoiceSubPage.LANGUAGE_STYLE -> {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    EditsCustomSegmentedBar(
                        items = VoiceoverLanguage.entries,
                        selectedItem = selectedLanguage,
                        labelFor = { it.label },
                        onSelect = onLanguageChange,
                        hapticsEnabled = hapticsEnabled,
                        testTagPrefix = "voiceover_lang"
                    )
                    EditsCustomSegmentedBar(
                        items = VoiceCharacterPreset.entries,
                        selectedItem = voiceoverProfile,
                        labelFor = { it.label },
                        onSelect = onVoiceProfileChange,
                        hapticsEnabled = hapticsEnabled,
                        testTagPrefix = "voiceover_character"
                    )
                    EditsCustomSectionContainer {
                        DspSliderRow(
                            label = "Speech Speed",
                            valueText = String.format(Locale.US, "%.2fx", speechRate),
                            value = speechRate,
                            valueRange = 0.75f..1.4f,
                            onValueChange = onSpeechRateChange,
                            testTag = "voiceover_rate_slider"
                        )
                        DspSliderRow(
                            label = "Voice Pitch",
                            valueText = String.format(Locale.US, "%.2fx", voicePitch),
                            value = voicePitch,
                            valueRange = 0.65f..1.45f,
                            onValueChange = onVoicePitchChange,
                            testTag = "voiceover_pitch_slider"
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DspSliderRow(
    label: String,
    valueText: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    testTag: String,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f
) {
    EditsCustomSlider(
        label = label,
        valueText = valueText,
        value = value.coerceIn(valueRange.start, valueRange.endInclusive),
        onValueChange = onValueChange,
        valueRange = valueRange,
        compact = true,
        testTag = testTag
    )
}
