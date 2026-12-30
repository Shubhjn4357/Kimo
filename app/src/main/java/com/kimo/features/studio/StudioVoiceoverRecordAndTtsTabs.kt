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


@Composable
internal fun RecordVoiceoverTab(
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
internal fun OfflineTtsVoiceoverTab(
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
internal fun DspSliderRow(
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
