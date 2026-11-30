package com.kimo.features.studio

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TextSnippet
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import com.kimo.design.components.StudioBorderlessButton
import com.kimo.design.components.StudioBottomDrawer
import com.kimo.design.components.StudioExpressiveButtonGroup
import com.kimo.design.components.StudioIconButton
import com.kimo.design.components.StudioNotificationBanner
import com.kimo.design.components.StudioNotificationType
import com.kimo.design.components.StudioPrimaryPillButton
import com.kimo.design.components.StudioSegmentedCapsule
import com.kimo.design.components.StudioSettingSwitchRow
import com.kimo.design.components.StudioSurfaceCard
import com.kimo.design.tokens.KimoDesign
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoSpacing
import java.util.Locale
import kotlin.math.roundToInt

enum class AudioStudioTab(val label: String) {
    DENOISE("Denoise"),
    RECORD_MIC("Record Mic"),
    AI_VOICE("AI Voice")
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
    var showAdvancedDsp by rememberSaveable { mutableStateOf(false) }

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
        SpeechNoiseCleanDsp.buildPreviewWaveformComparison(effectiveSpec, barCount = 26)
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
                .padding(bottom = KimoSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(KimoSpacing.sm)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = when (activeTab) {
                        AudioStudioTab.DENOISE -> Icons.Default.GraphicEq
                        AudioStudioTab.RECORD_MIC -> Icons.Default.Mic
                        AudioStudioTab.AI_VOICE -> Icons.Default.RecordVoiceOver
                    },
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = stringResource(R.string.studio_audio_mixer_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Text(
                text = stringResource(R.string.studio_audio_mixer_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            StudioSegmentedCapsule(
                items = AudioStudioTab.entries,
                selectedItem = activeTab,
                labelFor = { it.label },
                onSelect = { activeTab = it },
                hapticsEnabled = hapticsEnabled,
                testTagFor = { "audio_drawer_tab_${it.name.lowercase()}" }
            )

            when (activeTab) {
                AudioStudioTab.DENOISE -> {
                    DenoiseStudioTab(
                        audioSpec = audioSpec,
                        waveformPreview = waveformPreview,
                        audioCompareBypass = timelineState.audioCompareBypass,
                        mixerTracks = mixerTracks,
                        showAdvancedDsp = showAdvancedDsp,
                        onToggleAdvancedDsp = { showAdvancedDsp = !showAdvancedDsp },
                        hapticsEnabled = hapticsEnabled,
                        onUpdateAudioSpec = onUpdateAudioSpec,
                        onCaptureNoiseProfile = onCaptureNoiseProfile,
                        onResetDenoise = onResetDenoise,
                        onOpenAiModels = onOpenAiModels,
                        onToggleAbCompareBypass = onToggleAbCompareBypass,
                        onToggleTrackMute = onToggleTrackMute,
                        onUpdateTrackVolume = onUpdateTrackVolume
                    )
                }

                AudioStudioTab.RECORD_MIC -> {
                    RecordVoiceoverTab(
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
    audioSpec: AudioEnhancementSpec,
    waveformPreview: com.kimo.core.audio.WaveformComparison,
    audioCompareBypass: Boolean,
    mixerTracks: List<TrackLayerUiState>,
    showAdvancedDsp: Boolean,
    onToggleAdvancedDsp: () -> Unit,
    hapticsEnabled: Boolean,
    onUpdateAudioSpec: (AudioEnhancementSpec) -> Unit,
    onCaptureNoiseProfile: () -> Unit,
    onResetDenoise: () -> Unit,
    onOpenAiModels: () -> Unit,
    onToggleAbCompareBypass: (Boolean) -> Unit,
    onToggleTrackMute: (String) -> Unit,
    onUpdateTrackVolume: (String, Float) -> Unit
) {
    val context = LocalContext.current
    val deviceTier = remember(context) { DeviceAudioTierDetector.detectTier(context) }

    StudioSettingSwitchRow(
        title = "Enable Audio Denoise Studio",
        leadingIcon = Icons.Default.GraphicEq,
        leadingIconTint = KimoDesign.colors.trackAudio,
        checked = audioSpec.noiseCleanEnabled,
        onCheckedChange = { enabled ->
            onUpdateAudioSpec(audioSpec.copy(noiseCleanEnabled = enabled))
        },
        hapticsEnabled = hapticsEnabled,
        testTag = "audio_drawer_noise_clean_switch"
    )

    StudioSettingSwitchRow(
        title = "DeepFilterNet AI Noise & Echo Suppressor",
        leadingIcon = Icons.Default.AutoAwesome,
        leadingIconTint = KimoDesign.colors.info,
        checked = audioSpec.deepFilterEnabled,
        onCheckedChange = { neuralOn ->
            onUpdateAudioSpec(audioSpec.copy(noiseCleanEnabled = true, deepFilterEnabled = neuralOn))
        },
        hapticsEnabled = hapticsEnabled,
        testTag = "audio_drawer_deepfilter_switch"
    )

    if (audioSpec.deepFilterEnabled && deviceTier == AudioDeviceTier.BUDGET_LOW_RAM) {
        StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "Eco Live Mode • Full DeepFilterNet applies on Export",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = KimoDesign.colors.info
            )
            Text(
                text = "Keeps live preview smooth with 85Hz Butterworth HPF & expander. Audition a 4s offline neural sample below or enable live neural preview.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StudioBorderlessButton(
                    text = "Preview 5s Neural Sample",
                    leadingIcon = Icons.Default.PlayArrow,
                    selected = true,
                    onClick = {
                        StudioAudioCleanupChainFactory.previewFiveSecondNeuralSample(context, audioSpec)
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "audio_preview_neural_sample_button"
                )
            }
            StudioSettingSwitchRow(
                title = "Force Live Neural Preview",
                leadingIcon = Icons.Default.Tune,
                checked = audioSpec.forceLiveNeuralPreview,
                onCheckedChange = { forced ->
                    onUpdateAudioSpec(audioSpec.copy(forceLiveNeuralPreview = forced))
                },
                hapticsEnabled = hapticsEnabled,
                testTag = "audio_force_live_neural_switch"
            )
        }
    }

    StudioExpressiveButtonGroup(
        items = listOf(true, false),
        selectedItem = audioSpec.denoiseModeAuto,
        labelFor = { if (it) "Auto Denoise" else "Manual Spectral" },
        onSelect = { autoMode ->
            onUpdateAudioSpec(audioSpec.copy(noiseCleanEnabled = true, denoiseModeAuto = autoMode))
        },
        hapticsEnabled = hapticsEnabled,
        testTagPrefix = "audio_denoise_mode"
    )

    StudioExpressiveButtonGroup(
        items = NoiseCleanPreset.entries,
        selectedItem = audioSpec.preset,
        labelFor = { it.label },
        onSelect = { preset ->
            onUpdateAudioSpec(
                audioSpec.copy(
                    noiseCleanEnabled = true,
                    preset = preset,
                    suppressionStrength = preset.suppressionStrength,
                    voiceIsolationLevel = preset.voiceIsolation
                )
            )
        },
        hapticsEnabled = hapticsEnabled,
        testTagPrefix = "audio_drawer_preset"
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        StudioBorderlessButton(
            text = if (audioSpec.capturedNoiseFloorRms != null) "Recalibrate Noise" else "Capture Noise Profile",
            leadingIcon = Icons.Default.Tune,
            selected = audioSpec.capturedNoiseFloorRms != null,
            onClick = onCaptureNoiseProfile,
            hapticsEnabled = hapticsEnabled,
            testTag = "audio_capture_noise_profile_button"
        )
        StudioBorderlessButton(
            text = "Reset",
            leadingIcon = Icons.Default.RestartAlt,
            onClick = onResetDenoise,
            hapticsEnabled = hapticsEnabled,
            testTag = "audio_reset_denoise_button"
        )
    }

    if (audioSpec.capturedNoiseFloorRms != null) {
        Text(
            text = String.format(
                Locale.US,
                "Calibrated ambient floor: %.4f RMS (adaptive spectral gate active)",
                audioSpec.capturedNoiseFloorRms
            ),
            style = MaterialTheme.typography.labelSmall,
            color = KimoDesign.colors.success
        )
    }

    StudioSettingSwitchRow(
        title = stringResource(R.string.studio_audio_ab_compare),
        leadingIcon = Icons.Default.Compare,
        leadingIconTint = if (audioCompareBypass) KimoDesign.colors.warning else KimoDesign.colors.info,
        checked = audioCompareBypass,
        onCheckedChange = onToggleAbCompareBypass,
        hapticsEnabled = hapticsEnabled,
        testTag = "audio_drawer_ab_compare_switch"
    )

    // Visual Raw vs Cleaned Waveform Preview Card
    StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (audioCompareBypass) {
                    "Listening to original sound"
                } else if (audioSpec.noiseCleanEnabled) {
                    "Cleaned voice sound"
                } else {
                    "Noise reduction off"
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = if (audioSpec.noiseCleanEnabled && !audioCompareBypass) {
                    String.format(Locale.US, "-%.1f dB noise", waveformPreview.estimatedNoiseReductionDb)
                } else {
                    "Off"
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (audioSpec.noiseCleanEnabled && !audioCompareBypass) {
                    KimoDesign.colors.success
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        val rawWaveColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.28f)
        val cleanWaveColor = if (audioCompareBypass) {
            KimoDesign.colors.warning
        } else {
            KimoDesign.colors.trackAudio
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("audio_waveform_comparison_canvas")
        ) {
            val count = waveformPreview.rawBars.size.coerceAtLeast(1)
            val slotW = size.width / count
            val barW = (slotW * 0.52f).coerceAtLeast(3f)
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

    StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
        DspSliderRow(
            label = "Noise Suppression",
            valueText = "${(audioSpec.suppressionStrength * 100f).roundToInt()}%",
            value = audioSpec.suppressionStrength.coerceIn(0f, 1f),
            onValueChange = { v ->
                onUpdateAudioSpec(audioSpec.copy(noiseCleanEnabled = true, suppressionStrength = v))
            },
            testTag = "audio_suppression_slider"
        )
        DspSliderRow(
            label = "Voice Preservation / Isolation",
            valueText = "${(audioSpec.voiceIsolationLevel * 100f).roundToInt()}%",
            value = audioSpec.voiceIsolationLevel.coerceIn(0f, 1f),
            onValueChange = { v ->
                onUpdateAudioSpec(audioSpec.copy(noiseCleanEnabled = true, voiceIsolationLevel = v))
            },
            testTag = "audio_voice_isolation_slider"
        )
        DspSliderRow(
            label = "Vocal Clarity",
            valueText = "${(audioSpec.voiceClarityBoost * 100f).roundToInt()}%",
            value = audioSpec.voiceClarityBoost.coerceIn(0f, 1f),
            onValueChange = { v ->
                onUpdateAudioSpec(audioSpec.copy(noiseCleanEnabled = true, voiceClarityBoost = v))
            },
            testTag = "audio_clarity_slider"
        )

        StudioBorderlessButton(
            text = if (showAdvancedDsp) "Hide Spectral Hum / Hiss / Wind" else "Hum, Hiss, Wind & Pitch Controls",
            leadingIcon = Icons.Default.Tune,
            selected = showAdvancedDsp,
            onClick = onToggleAdvancedDsp,
            hapticsEnabled = hapticsEnabled,
            testTag = "audio_toggle_advanced_dsp"
        )

        AnimatedVisibility(visible = showAdvancedDsp) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                DspSliderRow(
                    label = "50/60 Hz Hum Reduction",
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
                    label = "Wind Rumble High-Pass",
                    valueText = "${(audioSpec.windReduction * 100f).roundToInt()}%",
                    value = audioSpec.windReduction.coerceIn(0f, 1f),
                    onValueChange = { v ->
                        onUpdateAudioSpec(audioSpec.copy(noiseCleanEnabled = true, denoiseModeAuto = false, windReduction = v))
                    },
                    testTag = "audio_wind_reduction_slider"
                )
                DspSliderRow(
                    label = "Voice Pitch (Duration Preserved)",
                    valueText = String.format(Locale.US, "%.2fx", audioSpec.pitchFactor),
                    value = audioSpec.pitchFactor.coerceIn(0.65f, 1.45f),
                    valueRange = 0.65f..1.45f,
                    onValueChange = { p -> onUpdateAudioSpec(audioSpec.copy(pitchFactor = p)) },
                    testTag = "audio_pitch_slider"
                )
                if (kotlin.math.abs(audioSpec.pitchFactor - 1.0f) > 0.02f) {
                    StudioBorderlessButton(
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
                        testTag = "audio_reset_pitch_button"
                    )
                }
            }
        }
    }

    StudioBorderlessButton(
        text = "Optional Neural Audio Packs (AI Models)",
        leadingIcon = Icons.Default.AutoAwesome,
        onClick = onOpenAiModels,
        hapticsEnabled = hapticsEnabled,
        testTag = "audio_denoise_open_models_button"
    )

    Text(
        text = "Track Mixer",
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface
    )
    mixerTracks.forEach { layer ->
        StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${layer.name} (${layer.clips.size} clips)",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (layer.muted) "Muted" else "${(layer.averageVolume * 100f).roundToInt()}% gain",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StudioIconButton(
                    icon = if (layer.muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = if (layer.muted) "Unmute ${layer.name}" else "Mute ${layer.name}",
                    tint = if (layer.muted) KimoDesign.colors.destructive else KimoDesign.colors.info,
                    onClick = { onToggleTrackMute(layer.trackId) },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "mixer_mute_${layer.trackId}"
                )
            }
            Slider(
                value = layer.averageVolume.coerceIn(0f, 1.5f),
                onValueChange = { gain -> onUpdateTrackVolume(layer.trackId, gain) },
                valueRange = 0f..1.5f,
                enabled = !layer.muted && layer.clips.isNotEmpty(),
                modifier = Modifier.testTag("mixer_gain_${layer.trackId}")
            )
        }
    }
}

@Composable
private fun RecordVoiceoverTab(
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
    if (micPermissionDenied) {
        StudioNotificationBanner(
            visible = true,
            message = "Microphone permission is needed for live voiceover recording. Tap Record Mic to grant permission.",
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

    StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = when (recordingState.status) {
                        VoiceoverRecordStatus.IDLE -> "Ready to Record"
                        VoiceoverRecordStatus.RECORDING -> "Recording Live Audio…"
                        VoiceoverRecordStatus.PAUSED -> "Recording Paused"
                        VoiceoverRecordStatus.STOPPED_READY -> "Take Ready to Preview & Save"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "44.1 kHz 16-bit Mono WAV • Non-destructive Voiceover track",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = timerLabel,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = if (recordingState.status == VoiceoverRecordStatus.RECORDING) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.primary
                },
                modifier = Modifier.testTag("voiceover_record_timer")
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Live peak meter waveform canvas
        val barColor = if (recordingState.status == VoiceoverRecordStatus.RECORDING) {
            MaterialTheme.colorScheme.error
        } else {
            MaterialTheme.colorScheme.primary
        }
        val placeholderBarColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.2f)
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("voiceover_live_waveform")
        ) {
            val peaks = recordingState.waveformPeaks
            val count = 48
            val slotW = size.width / count
            val barW = (slotW * 0.56f).coerceAtLeast(3f)
            val centerY = size.height / 2f
            for (i in 0 until count) {
                val pIdx = peaks.size - count + i
                val amp = if (pIdx in peaks.indices) peaks[pIdx] else 0.06f
                val c = if (pIdx in peaks.indices) barColor else placeholderBarColor
                val h = (amp * size.height * 0.9f).coerceAtLeast(4f)
                val x = i * slotW + (slotW - barW) / 2f
                drawRoundRect(
                    color = c,
                    topLeft = Offset(x, centerY - h / 2f),
                    size = Size(barW, h),
                    cornerRadius = CornerRadius(4f, 4f)
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            when (recordingState.status) {
                VoiceoverRecordStatus.IDLE -> {
                    Button(
                        onClick = onStartOrRetryRecord,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("voiceover_start_record_button")
                    ) {
                        Icon(Icons.Default.Mic, contentDescription = null)
                        Spacer(modifier = Modifier.size(8.dp))
                        Text("Record Voiceover")
                    }
                }

                VoiceoverRecordStatus.RECORDING -> {
                    OutlinedButton(
                        onClick = onPauseRecording,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("voiceover_pause_record_button")
                    ) {
                        Icon(Icons.Default.Pause, contentDescription = null)
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Pause")
                    }
                    Button(
                        onClick = {
                            KimoHaptics.performConfirm(view, hapticsEnabled)
                            onStopRecording()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("voiceover_stop_record_button")
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = null)
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Stop")
                    }
                }

                VoiceoverRecordStatus.PAUSED -> {
                    Button(
                        onClick = onResumeRecording,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("voiceover_resume_record_button")
                    ) {
                        Icon(Icons.Default.Mic, contentDescription = null)
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Resume")
                    }
                    OutlinedButton(
                        onClick = {
                            KimoHaptics.performConfirm(view, hapticsEnabled)
                            onStopRecording()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("voiceover_stop_record_button")
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = null)
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Stop")
                    }
                }

                VoiceoverRecordStatus.STOPPED_READY -> {
                    FilledTonalIconButton(
                        onClick = onTogglePreview,
                        modifier = Modifier.testTag("voiceover_preview_take_button")
                    ) {
                        Icon(
                            imageVector = if (recordingState.isPreviewPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = "Preview Take"
                        )
                    }
                    OutlinedButton(
                        onClick = onStartOrRetryRecord,
                        modifier = Modifier.testTag("voiceover_retake_button")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null)
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("Retake")
                    }
                    FilledTonalIconButton(
                        onClick = onDiscardRecording,
                        modifier = Modifier.testTag("voiceover_delete_take_button")
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete Take", tint = MaterialTheme.colorScheme.error)
                    }
                    Button(
                        onClick = onSaveToTimeline,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("voiceover_save_take_button")
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null)
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Add Track")
                    }
                }
            }
        }
    }

    StudioSettingSwitchRow(
        title = "Monitor Timeline Video While Recording",
        leadingIcon = Icons.Default.PlayArrow,
        leadingIconTint = KimoDesign.colors.info,
        checked = monitorVideoWhileRecording,
        onCheckedChange = onMonitorVideoChange,
        hapticsEnabled = hapticsEnabled,
        testTag = "voiceover_monitor_video_switch"
    )

    StudioSettingSwitchRow(
        title = "Auto-Duck Background Music Track",
        leadingIcon = Icons.AutoMirrored.Filled.VolumeUp,
        leadingIconTint = KimoDesign.colors.trackAudio,
        checked = autoDuckMusic,
        onCheckedChange = onAutoDuckChange,
        hapticsEnabled = hapticsEnabled,
        testTag = "voiceover_live_autoduck_switch"
    )

    Text(
        text = "Voiceover DSP & Channel Shaping",
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface
    )

    StudioExpressiveButtonGroup(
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

    StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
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
            label = "3-Band EQ: Low / Warmth",
            valueText = String.format(Locale.US, "%+.1f dB", audioSpec.eqLowDb),
            value = audioSpec.eqLowDb.coerceIn(-12f, 12f),
            valueRange = -12f..12f,
            onValueChange = { onUpdateAudioSpec(audioSpec.copy(eqLowDb = it)) },
            testTag = "voiceover_eq_low_slider"
        )
        DspSliderRow(
            label = "3-Band EQ: Presence / Mid",
            valueText = String.format(Locale.US, "%+.1f dB", audioSpec.eqMidDb),
            value = audioSpec.eqMidDb.coerceIn(-12f, 12f),
            valueRange = -12f..12f,
            onValueChange = { onUpdateAudioSpec(audioSpec.copy(eqMidDb = it)) },
            testTag = "voiceover_eq_mid_slider"
        )
        DspSliderRow(
            label = "3-Band EQ: Air / High",
            valueText = String.format(Locale.US, "%+.1f dB", audioSpec.eqHighDb),
            value = audioSpec.eqHighDb.coerceIn(-12f, 12f),
            valueRange = -12f..12f,
            onValueChange = { onUpdateAudioSpec(audioSpec.copy(eqHighDb = it)) },
            testTag = "voiceover_eq_high_slider"
        )
        StudioSettingSwitchRow(
            title = "Loudness Normalize (-14 LUFS)",
            leadingIcon = Icons.Default.GraphicEq,
            leadingIconTint = KimoDesign.colors.trackAudio,
            checked = audioSpec.normalizeEnabled,
            onCheckedChange = { onUpdateAudioSpec(audioSpec.copy(normalizeEnabled = it)) },
            hapticsEnabled = hapticsEnabled,
            testTag = "voiceover_normalize_switch"
        )
    }
}

@Composable
private fun OfflineTtsVoiceoverTab(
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
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (projectNotes.isNotBlank()) {
            StudioBorderlessButton(
                text = "Use Notes",
                leadingIcon = Icons.AutoMirrored.Filled.TextSnippet,
                onClick = { onVoiceScriptChange(projectNotes.take(400)) },
                hapticsEnabled = hapticsEnabled,
                testTag = "voiceover_fill_notes_button"
            )
        }
        if (subtitleScriptSummary.isNotBlank()) {
            StudioBorderlessButton(
                text = "Use Subtitles",
                leadingIcon = Icons.Default.Subtitles,
                onClick = { onVoiceScriptChange(subtitleScriptSummary.take(400)) },
                hapticsEnabled = hapticsEnabled,
                testTag = "voiceover_fill_subtitles_button"
            )
        }
    }

    OutlinedTextField(
        value = voiceScript,
        onValueChange = onVoiceScriptChange,
        label = { Text("Narration script (offline on-device TTS)") },
        placeholder = { Text("Enter English or Hindi narration to place on the Voiceover track…") },
        minLines = 3,
        maxLines = 5,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("voiceover_script_input")
    )

    StudioExpressiveButtonGroup(
        items = VoiceoverLanguage.entries,
        selectedItem = selectedLanguage,
        labelFor = { it.label },
        onSelect = onLanguageChange,
        hapticsEnabled = hapticsEnabled,
        testTagPrefix = "voiceover_lang"
    )

    Text(
        text = "Voice Character",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    StudioExpressiveButtonGroup(
        items = VoiceCharacterPreset.entries,
        selectedItem = voiceoverProfile,
        labelFor = { it.label },
        onSelect = onVoiceProfileChange,
        hapticsEnabled = hapticsEnabled,
        testTagPrefix = "voiceover_character"
    )

    StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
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

    StudioSettingSwitchRow(
        title = "Auto-Duck Background Audio Track",
        leadingIcon = Icons.AutoMirrored.Filled.VolumeUp,
        leadingIconTint = KimoDesign.colors.info,
        checked = autoDuckMusic,
        onCheckedChange = onAutoDuckChange,
        hapticsEnabled = hapticsEnabled,
        testTag = "voiceover_auto_duck_switch"
    )

    StudioPrimaryPillButton(
        text = stringResource(R.string.studio_voiceover_generate_cta),
        leadingIcon = Icons.Default.RecordVoiceOver,
        enabled = voiceScript.isNotBlank() && voiceoverState !is VoiceoverUiState.Generating,
        onClick = onGenerateVoiceover,
        hapticsEnabled = hapticsEnabled,
        modifier = Modifier.fillMaxWidth(),
        testTag = "voiceover_generate_button"
    )

    when (voiceoverState) {
        is VoiceoverUiState.Generating -> {
            StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(KimoSpacing.sm)
                ) {
                    CircularProgressIndicator(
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
                    color = KimoDesign.colors.success
                )
            }
        }
        VoiceoverUiState.Idle -> Unit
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
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = valueText,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary
        )
    }
    Slider(
        value = value.coerceIn(valueRange.start, valueRange.endInclusive),
        onValueChange = onValueChange,
        valueRange = valueRange,
        modifier = Modifier.testTag(testTag)
    )
}
