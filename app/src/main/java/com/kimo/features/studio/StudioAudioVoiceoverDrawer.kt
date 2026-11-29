package com.kimo.features.studio

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.TextSnippet
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.kimo.R
import com.kimo.core.audio.SpeechNoiseCleanDsp
import com.kimo.core.audio.VoiceoverLanguage
import com.kimo.core.audio.VoiceoverUiState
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
import com.kimo.design.tokens.KimoPalette
import com.kimo.design.tokens.KimoSpacing
import java.util.Locale
import kotlin.math.roundToInt

private enum class AudioStudioTab(val label: String) {
    NOISE_CLEAN("Noise Clean & Mix"),
    VOICEOVER("Offline Voiceover")
}

@Composable
fun StudioAudioVoiceoverDrawer(
    audioSpec: AudioEnhancementSpec,
    timelineState: MultiTrackTimelineUiState,
    projectNotes: String,
    subtitleScriptSummary: String,
    voiceoverState: VoiceoverUiState,
    hapticsEnabled: Boolean,
    onUpdateAudioSpec: (AudioEnhancementSpec) -> Unit,
    onToggleAbCompareBypass: (Boolean) -> Unit,
    onToggleTrackMute: (String) -> Unit,
    onUpdateTrackVolume: (String, Float) -> Unit,
    onGenerateVoiceover: (String, VoiceoverLanguage, Float, Float, Boolean, VoiceCharacterPreset) -> Unit,
    onDismiss: () -> Unit
) {
    var activeTab by rememberSaveable { mutableStateOf(AudioStudioTab.NOISE_CLEAN) }
    var voiceScript by rememberSaveable {
        mutableStateOf(
            projectNotes.ifBlank { subtitleScriptSummary }.take(400)
        )
    }
    var selectedLanguage by rememberSaveable { mutableStateOf(VoiceoverLanguage.ENGLISH) }
    var speechRate by rememberSaveable { mutableFloatStateOf(1.0f) }
    var voicePitch by rememberSaveable { mutableFloatStateOf(1.0f) }
    var voiceoverProfile by rememberSaveable { mutableStateOf(VoiceCharacterPreset.NATURAL) }
    var autoDuckMusic by rememberSaveable { mutableStateOf(true) }

    val waveformPreview = remember(
        audioSpec.noiseCleanEnabled,
        audioSpec.suppressionStrength,
        audioSpec.voiceIsolationLevel,
        audioSpec.voiceClarityBoost,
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
            it.type == TrackType.VIDEO || it.type == TrackType.AUDIO || it.type == TrackType.VOICEOVER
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
                    imageVector = if (activeTab == AudioStudioTab.VOICEOVER) {
                        Icons.Default.RecordVoiceOver
                    } else {
                        Icons.Default.GraphicEq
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
                AudioStudioTab.NOISE_CLEAN -> {
                    StudioSettingSwitchRow(
                        title = "Auto Noise Clean & Speech Isolation",
                        leadingIcon = Icons.Default.GraphicEq,
                        leadingIconTint = KimoPalette.MintGlow,
                        checked = audioSpec.noiseCleanEnabled,
                        onCheckedChange = { enabled ->
                            onUpdateAudioSpec(audioSpec.copy(noiseCleanEnabled = enabled))
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "audio_drawer_noise_clean_switch"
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

                    // Live A/B Raw vs Clean Preview Compare Toggle
                    StudioSettingSwitchRow(
                        title = stringResource(R.string.studio_audio_ab_compare),
                        leadingIcon = Icons.Default.Compare,
                        leadingIconTint = if (timelineState.audioCompareBypass) KimoPalette.WarningAmber else KimoPalette.IceCyan,
                        checked = timelineState.audioCompareBypass,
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
                                text = if (timelineState.audioCompareBypass) {
                                    "Monitoring Raw Audio (Bypass)"
                                } else if (audioSpec.noiseCleanEnabled) {
                                    "Cleaned Speech Profile"
                                } else {
                                    "Noise Clean Off"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (audioSpec.noiseCleanEnabled && !timelineState.audioCompareBypass) {
                                    String.format(Locale.US, "+%.1f dB SNR", waveformPreview.estimatedNoiseReductionDb)
                                } else {
                                    "0.0 dB"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (audioSpec.noiseCleanEnabled && !timelineState.audioCompareBypass) {
                                    KimoPalette.SuccessMint
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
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

                                // Raw background silhouette
                                drawRoundRect(
                                    color = KimoPalette.TextSecondary.copy(alpha = 0.28f),
                                    topLeft = Offset(x, centerY - rawH / 2f),
                                    size = Size(barW, rawH),
                                    cornerRadius = CornerRadius(4f, 4f)
                                )
                                // Cleaned speech foreground bar
                                drawRoundRect(
                                    color = if (timelineState.audioCompareBypass) {
                                        KimoPalette.WarningAmber
                                    } else {
                                        KimoPalette.MintGlow
                                    },
                                    topLeft = Offset(x, centerY - cleanH / 2f),
                                    size = Size(barW, cleanH),
                                    cornerRadius = CornerRadius(4f, 4f)
                                )
                            }
                        }
                    }

                    // Fine-tune DSP Sliders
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
                            label = "Background Voice Isolation",
                            valueText = "${(audioSpec.voiceIsolationLevel * 100f).roundToInt()}%",
                            value = audioSpec.voiceIsolationLevel.coerceIn(0f, 1f),
                            onValueChange = { v ->
                                onUpdateAudioSpec(audioSpec.copy(noiseCleanEnabled = true, voiceIsolationLevel = v))
                            },
                            testTag = "audio_voice_isolation_slider"
                        )
                        DspSliderRow(
                            label = "Vocal Presence Clarity",
                            valueText = "${(audioSpec.voiceClarityBoost * 100f).roundToInt()}%",
                            value = audioSpec.voiceClarityBoost.coerceIn(0f, 1f),
                            onValueChange = { v ->
                                onUpdateAudioSpec(audioSpec.copy(noiseCleanEnabled = true, voiceClarityBoost = v))
                            },
                            testTag = "audio_clarity_slider"
                        )
                        DspSliderRow(
                            label = "Voice Pitch",
                            valueText = String.format(Locale.US, "%.2fx", audioSpec.pitchFactor),
                            value = audioSpec.pitchFactor.coerceIn(0.65f, 1.45f),
                            valueRange = 0.65f..1.45f,
                            onValueChange = { p ->
                                onUpdateAudioSpec(audioSpec.copy(pitchFactor = p))
                            },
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

                    Text(
                        text = "Voice Character & Tone EQ",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    StudioExpressiveButtonGroup(
                        items = VoiceCharacterPreset.entries,
                        selectedItem = audioSpec.voiceProfile,
                        labelFor = { it.label },
                        onSelect = { profile ->
                            onUpdateAudioSpec(
                                audioSpec.copy(
                                    voiceProfile = profile,
                                    pitchFactor = profile.pitchBias
                                )
                            )
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTagPrefix = "audio_voice_profile"
                    )

                    // Multi-Track Audio Mixer backed by MultiTrackTimelineUiState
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
                                    tint = if (layer.muted) KimoPalette.ErrorCoral else KimoPalette.IceCyan,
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

                AudioStudioTab.VOICEOVER -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (projectNotes.isNotBlank()) {
                            StudioBorderlessButton(
                                text = "Use Notes",
                                leadingIcon = Icons.Default.TextSnippet,
                                onClick = { voiceScript = projectNotes.take(400) },
                                hapticsEnabled = hapticsEnabled,
                                testTag = "voiceover_fill_notes_button"
                            )
                        }
                        if (subtitleScriptSummary.isNotBlank()) {
                            StudioBorderlessButton(
                                text = "Use Subtitles",
                                leadingIcon = Icons.Default.Subtitles,
                                onClick = { voiceScript = subtitleScriptSummary.take(400) },
                                hapticsEnabled = hapticsEnabled,
                                testTag = "voiceover_fill_subtitles_button"
                            )
                        }
                    }

                    OutlinedTextField(
                        value = voiceScript,
                        onValueChange = { voiceScript = it },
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
                        onSelect = { selectedLanguage = it },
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
                        onSelect = { preset ->
                            voiceoverProfile = preset
                            voicePitch = preset.pitchBias
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTagPrefix = "voiceover_character"
                    )

                    StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                        DspSliderRow(
                            label = "Speech Speed",
                            valueText = String.format(Locale.US, "%.2fx", speechRate),
                            value = speechRate,
                            valueRange = 0.75f..1.4f,
                            onValueChange = { speechRate = it },
                            testTag = "voiceover_rate_slider"
                        )
                        DspSliderRow(
                            label = "Voice Pitch",
                            valueText = String.format(Locale.US, "%.2fx", voicePitch),
                            value = voicePitch,
                            valueRange = 0.65f..1.45f,
                            onValueChange = { voicePitch = it },
                            testTag = "voiceover_pitch_slider"
                        )
                    }

                    StudioSettingSwitchRow(
                        title = "Auto-Duck Background Audio Track",
                        leadingIcon = Icons.AutoMirrored.Filled.VolumeUp,
                        leadingIconTint = KimoPalette.IceCyan,
                        checked = autoDuckMusic,
                        onCheckedChange = { autoDuckMusic = it },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "voiceover_auto_duck_switch"
                    )

                    StudioPrimaryPillButton(
                        text = stringResource(R.string.studio_voiceover_generate_cta),
                        leadingIcon = Icons.Default.RecordVoiceOver,
                        enabled = voiceScript.isNotBlank() && voiceoverState !is VoiceoverUiState.Generating,
                        onClick = {
                            onGenerateVoiceover(
                                voiceScript.trim(),
                                selectedLanguage,
                                speechRate,
                                voicePitch,
                                autoDuckMusic,
                                voiceoverProfile
                            )
                        },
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
                                    color = KimoPalette.SuccessMint
                                )
                            }
                        }
                        VoiceoverUiState.Idle -> Unit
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
