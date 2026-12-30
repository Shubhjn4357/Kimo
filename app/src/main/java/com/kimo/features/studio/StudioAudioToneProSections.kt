package com.kimo.features.studio

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kimo.core.model.AudioChannelMode
import com.kimo.core.model.AudioEnhancementSpec
import com.kimo.core.model.EditorClip
import com.kimo.core.model.KeyframeProperty
import com.kimo.core.model.VoiceCharacterPreset
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.AudioIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.design.components.EditsCustomActionPill
import com.kimo.design.components.EditsCustomChip
import com.kimo.design.components.EditsCustomSectionContainer
import com.kimo.design.components.EditsCustomSegmentedBar
import com.kimo.design.components.EditsCustomSlider
import com.kimo.design.components.EditsCustomToggleRow
import com.kimo.design.tokens.KimoDesign
import com.kimo.design.tokens.KimoHaptics
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StudioAudioToneProSections(
    clip: EditorClip,
    spec: AudioEnhancementSpec,
    effectiveNoiseClean: Boolean,
    showOverlapAndTrim: Boolean,
    onToggleOverlapAndTrim: () -> Unit,
    hapticsEnabled: Boolean,
    onBeginEdit: () -> Unit,
    onUpdateAudioSpec: (AudioEnhancementSpec) -> Unit,
    onUpdateSpeed: (Float) -> Unit,
    onTrimStartDeltaMs: (Long) -> Unit,
    onTrimEndDeltaMs: (Long) -> Unit,
    onSplitAtPlayhead: () -> Unit,
    onReplaceAudio: () -> Unit,
    isEnvelopeEditMode: Boolean,
    onToggleEnvelopeEditMode: ((Boolean) -> Unit)?,
    onApplyAutoDuckingEnvelope: ((Float) -> Unit)?,
    onClearVolumeEnvelope: (() -> Unit)?,
    onOpenAudioMixerDrawer: (() -> Unit)?,
    onOpenFillerRemovalDrawer: (() -> Unit)?,
    canExtractAudio: Boolean,
    onExtractAudioFromVideo: (() -> Unit)?,
    isAudioLinked: Boolean,
    canToggleAudioLink: Boolean,
    onRelinkOrDetachAudio: (() -> Unit)?,
    onDetectBeats: (() -> Unit)?,
    onSplitClipAtNextBeat: (() -> Unit)?
) {
    val view = LocalView.current

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Studio Tools Card
        if (onOpenAudioMixerDrawer != null || onOpenFillerRemovalDrawer != null ||
            canExtractAudio || canToggleAudioLink || onDetectBeats != null
        ) {
            EditsCustomSectionContainer {
                AudioSectionMicroHeader("Studio Tools")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (onOpenAudioMixerDrawer != null) {
                        EditsCustomActionPill(
                            text = "Mixer & AI",
                            leadingIcon = AudioIcons.Waveform,
                            selected = true,
                            onClick = onOpenAudioMixerDrawer,
                            hapticsEnabled = hapticsEnabled,
                            testTag = "audio_open_mixer_voiceover_button"
                        )
                    }
                    if (onOpenFillerRemovalDrawer != null) {
                        EditsCustomActionPill(
                            text = "Remove Fillers",
                            leadingIcon = EditorIcons.Effects,
                            onClick = onOpenFillerRemovalDrawer,
                            hapticsEnabled = hapticsEnabled,
                            testTag = "audio_open_filler_removal_button"
                        )
                    }
                    if (canExtractAudio && onExtractAudioFromVideo != null) {
                        EditsCustomActionPill(
                            text = "Extract Audio",
                            leadingIcon = AudioIcons.Waveform,
                            onClick = onExtractAudioFromVideo,
                            hapticsEnabled = hapticsEnabled,
                            testTag = "audio_extract_from_video_button"
                        )
                    }
                    if (canToggleAudioLink && onRelinkOrDetachAudio != null) {
                        EditsCustomActionPill(
                            text = if (isAudioLinked) "Unlink Audio" else "Link Audio",
                            leadingIcon = if (isAudioLinked) AppIcons.LinkOff else AppIcons.Link,
                            selected = isAudioLinked,
                            onClick = onRelinkOrDetachAudio,
                            hapticsEnabled = hapticsEnabled,
                            testTag = "audio_toggle_link_button"
                        )
                    }
                    if (onDetectBeats != null) {
                        EditsCustomActionPill(
                            text = "Detect Beats",
                            leadingIcon = AudioIcons.Waveform,
                            selected = clip.beatMarkersUs.isNotEmpty(),
                            onClick = onDetectBeats,
                            hapticsEnabled = hapticsEnabled,
                            testTag = "audio_detect_beats_button"
                        )
                    }
                    if (onSplitClipAtNextBeat != null) {
                        EditsCustomActionPill(
                            text = "Split Beat",
                            leadingIcon = EditorIcons.Split,
                            onClick = onSplitClipAtNextBeat,
                            hapticsEnabled = hapticsEnabled,
                            testTag = "audio_split_beat_button"
                        )
                    }
                }
            }
        }

        // 2. EQ & Dynamics Card
        EditsCustomSectionContainer {
            AudioSectionMicroHeader("EQ & Dynamics")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val eqPresets = listOf(
                    Triple("Flat", Triple(0f, 0f, 0f), "audio_eq_preset_flat"),
                    Triple("Podcast", Triple(2f, 3.5f, 2.5f), "audio_eq_preset_podcast"),
                    Triple("Warm", Triple(4f, 0.5f, -1.5f), "audio_eq_preset_warm"),
                    Triple("Crisp", Triple(-1.5f, 1.5f, 4.5f), "audio_eq_preset_crisp"),
                    Triple("Voice Boost", Triple(-2f, 5f, 2f), "audio_eq_preset_voice_boost"),
                    Triple("De-ess", Triple(0f, 1.5f, -4f), "audio_eq_preset_deess")
                )
                eqPresets.forEach { (label, gains, tag) ->
                    val (lo, mid, hi) = gains
                    val isMatch = abs(spec.eqLowDb - lo) < 0.25f &&
                        abs(spec.eqMidDb - mid) < 0.25f &&
                        abs(spec.eqHighDb - hi) < 0.25f
                    EditsCustomChip(
                        label = label,
                        selected = isMatch,
                        onClick = {
                            onBeginEdit()
                            onUpdateAudioSpec(spec.copy(eqLowDb = lo, eqMidDb = mid, eqHighDb = hi))
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTag = tag
                    )
                }
            }

            AudioEqCurvePreview(spec = spec)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EditsCustomSlider(
                    label = "Low",
                    valueText = "${spec.eqLowDb.roundToInt()}dB",
                    value = spec.eqLowDb.coerceIn(-12f, 12f),
                    onValueChange = { onUpdateAudioSpec(spec.copy(eqLowDb = it)) },
                    valueRange = -12f..12f,
                    bipolar = true,
                    compact = true,
                    hapticsEnabled = hapticsEnabled,
                    modifier = Modifier.weight(1f),
                    testTag = "audio_custom_eq_low_slider"
                )
                EditsCustomSlider(
                    label = "Mid",
                    valueText = "${spec.eqMidDb.roundToInt()}dB",
                    value = spec.eqMidDb.coerceIn(-12f, 12f),
                    onValueChange = { onUpdateAudioSpec(spec.copy(eqMidDb = it)) },
                    valueRange = -12f..12f,
                    bipolar = true,
                    compact = true,
                    hapticsEnabled = hapticsEnabled,
                    modifier = Modifier.weight(1f),
                    testTag = "audio_custom_eq_mid_slider"
                )
                EditsCustomSlider(
                    label = "High",
                    valueText = "${spec.eqHighDb.roundToInt()}dB",
                    value = spec.eqHighDb.coerceIn(-12f, 12f),
                    onValueChange = { onUpdateAudioSpec(spec.copy(eqHighDb = it)) },
                    valueRange = -12f..12f,
                    bipolar = true,
                    compact = true,
                    hapticsEnabled = hapticsEnabled,
                    modifier = Modifier.weight(1f),
                    testTag = "audio_custom_eq_high_slider"
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                EditsCustomSlider(
                    label = "Compressor",
                    valueText = "${(spec.compressionAmount * 100f).roundToInt()}%",
                    value = spec.compressionAmount.coerceIn(0f, 1f),
                    onValueChange = { onUpdateAudioSpec(spec.copy(compressionAmount = it)) },
                    valueRange = 0f..1f,
                    compact = true,
                    hapticsEnabled = hapticsEnabled,
                    modifier = Modifier.weight(1f),
                    testTag = "audio_custom_compressor_slider"
                )
                EditsCustomSlider(
                    label = "Room Reverb",
                    valueText = "${(spec.reverbWetMix * 100f).roundToInt()}%",
                    value = spec.reverbWetMix.coerceIn(0f, 0.75f),
                    onValueChange = { onUpdateAudioSpec(spec.copy(reverbWetMix = it)) },
                    valueRange = 0f..0.75f,
                    compact = true,
                    hapticsEnabled = hapticsEnabled,
                    modifier = Modifier.weight(1f),
                    testTag = "audio_custom_reverb_slider"
                )
            }

            EditsCustomToggleRow(
                title = "Normalize Loudness (-16 LUFS)",
                leadingIcon = EditorIcons.Tune,
                leadingIconTint = MaterialTheme.colorScheme.primary,
                checked = spec.normalizeEnabled,
                onCheckedChange = {
                    onBeginEdit()
                    onUpdateAudioSpec(spec.copy(normalizeEnabled = it))
                },
                showBottomDivider = false,
                hapticsEnabled = hapticsEnabled,
                testTag = "audio_custom_normalize_switch"
            )
        }

        // 3. Voice, Speed & Timing Card
        EditsCustomSectionContainer {
            AudioSectionMicroHeader("Voice & Timing")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                VoiceCharacterPreset.entries.forEach { preset ->
                    EditsCustomChip(
                        label = preset.label,
                        selected = spec.voiceProfile == preset,
                        onClick = {
                            onBeginEdit()
                            onUpdateAudioSpec(spec.copy(voiceProfile = preset, pitchFactor = preset.pitchBias))
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "audio_custom_voice_${preset.name.lowercase()}"
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                EditsCustomSlider(
                    label = "Fade In",
                    valueText = "${spec.fadeInUs / 1000L}ms",
                    value = (spec.fadeInUs / 1000L).toFloat().coerceIn(0f, 3000f),
                    onValueChange = { ms -> onUpdateAudioSpec(spec.copy(fadeInUs = ms.roundToInt() * 1000L)) },
                    onValueChangeFinished = onBeginEdit,
                    valueRange = 0f..3000f,
                    compact = true,
                    hapticsEnabled = hapticsEnabled,
                    modifier = Modifier.weight(1f),
                    testTag = "audio_custom_fade_in_slider"
                )
                EditsCustomSlider(
                    label = "Fade Out",
                    valueText = "${spec.fadeOutUs / 1000L}ms",
                    value = (spec.fadeOutUs / 1000L).toFloat().coerceIn(0f, 3000f),
                    onValueChange = { ms -> onUpdateAudioSpec(spec.copy(fadeOutUs = ms.roundToInt() * 1000L)) },
                    onValueChangeFinished = onBeginEdit,
                    valueRange = 0f..3000f,
                    compact = true,
                    hapticsEnabled = hapticsEnabled,
                    modifier = Modifier.weight(1f),
                    testTag = "audio_custom_fade_out_slider"
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                EditsCustomSlider(
                    label = "Speed",
                    valueText = String.format(Locale.US, "%.2fx", clip.speed),
                    value = clip.speed.coerceIn(0.25f, 4.0f),
                    onValueChange = onUpdateSpeed,
                    valueRange = 0.25f..4.0f,
                    compact = true,
                    hapticsEnabled = hapticsEnabled,
                    modifier = Modifier.weight(1f),
                    testTag = "audio_custom_speed_slider"
                )
                EditsCustomSlider(
                    label = "Pitch",
                    valueText = String.format(Locale.US, "%.2fx", spec.pitchFactor),
                    value = spec.pitchFactor.coerceIn(0.65f, 1.45f),
                    onValueChange = { onUpdateAudioSpec(spec.copy(pitchFactor = it)) },
                    onValueChangeFinished = onBeginEdit,
                    valueRange = 0.65f..1.45f,
                    compact = true,
                    hapticsEnabled = hapticsEnabled,
                    modifier = Modifier.weight(1f),
                    testTag = "audio_custom_pitch_slider"
                )
            }

            if (effectiveNoiseClean) {
                EditsCustomSlider(
                    label = "Voice Clarity",
                    valueText = "${(spec.voiceClarityBoost * 100f).roundToInt()}%",
                    value = spec.voiceClarityBoost.coerceIn(0f, 1f),
                    onValueChange = { onUpdateAudioSpec(spec.copy(voiceClarityBoost = it)) },
                    valueRange = 0f..1f,
                    compact = true,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "audio_custom_clarity_slider"
                )
            }
        }

        // 4. Stereo, Ducking & Trim Card
        EditsCustomSectionContainer {
            AudioSectionMicroHeader("Stereo, Ducking & Trim")
            val panPct = (spec.pan * 100f).roundToInt()
            val panLabel = when {
                panPct < -3 -> "L ${-panPct}%"
                panPct > 3 -> "R ${panPct}%"
                else -> "Center"
            }
            EditsCustomSlider(
                label = "Stereo Pan",
                valueText = panLabel,
                value = spec.pan.coerceIn(-1f, 1f),
                onValueChange = { onUpdateAudioSpec(spec.copy(pan = it)) },
                onValueChangeFinished = onBeginEdit,
                valueRange = -1f..1f,
                bipolar = true,
                compact = true,
                hapticsEnabled = hapticsEnabled,
                testTag = "audio_custom_pan_slider"
            )

            EditsCustomSegmentedBar(
                items = AudioChannelMode.entries,
                selectedItem = spec.channelMode,
                labelFor = { it.label },
                onSelect = { mode ->
                    onBeginEdit()
                    onUpdateAudioSpec(spec.copy(channelMode = mode))
                },
                scrollable = true,
                hapticsEnabled = hapticsEnabled,
                testTagPrefix = "audio_custom_channel"
            )

            EditsCustomToggleRow(
                title = "Auto-Duck Music under Voice",
                leadingIcon = AudioIcons.VolumeOn,
                leadingIconTint = KimoDesign.colors.trackAudio,
                checked = spec.autoDuckEnabled,
                onCheckedChange = {
                    onBeginEdit()
                    onUpdateAudioSpec(spec.copy(autoDuckEnabled = it))
                },
                showBottomDivider = false,
                hapticsEnabled = hapticsEnabled,
                testTag = "audio_custom_duck_switch"
            )

            if (onApplyAutoDuckingEnvelope != null || onToggleEnvelopeEditMode != null) {
                val hasEnvelopePoints = remember(clip.keyframes) {
                    clip.keyframes.any { it.enabled && it.property == KeyframeProperty.VOLUME }
                }
                EditsCustomSlider(
                    label = "Duck Depth",
                    valueText = "${spec.autoDuckDepthDb.roundToInt()} dB",
                    value = spec.autoDuckDepthDb.coerceIn(-24f, -4f),
                    onValueChange = { depthDb ->
                        onUpdateAudioSpec(spec.copy(autoDuckDepthDb = depthDb))
                    },
                    onValueChangeFinished = onBeginEdit,
                    valueRange = -24f..-4f,
                    compact = true,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "audio_custom_duck_depth_slider"
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (onApplyAutoDuckingEnvelope != null) {
                        EditsCustomActionPill(
                            text = "Apply Speech Duck",
                            leadingIcon = AppIcons.Sparkle,
                            selected = spec.autoDuckEnabled && hasEnvelopePoints,
                            onClick = { onApplyAutoDuckingEnvelope(spec.autoDuckDepthDb) },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "audio_apply_speech_duck_button"
                        )
                    }
                    if (onToggleEnvelopeEditMode != null) {
                        EditsCustomActionPill(
                            text = if (isEnvelopeEditMode) "Envelope ON" else "Edit Curve",
                            leadingIcon = AudioIcons.VolumeOn,
                            selected = isEnvelopeEditMode,
                            onClick = { onToggleEnvelopeEditMode(!isEnvelopeEditMode) },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "audio_toggle_envelope_mode_button"
                        )
                    }
                    if (onClearVolumeEnvelope != null && hasEnvelopePoints) {
                        EditsCustomActionPill(
                            text = "Clear Curve",
                            leadingIcon = AppIcons.Refresh,
                            onClick = onClearVolumeEnvelope,
                            hapticsEnabled = hapticsEnabled,
                            testTag = "audio_clear_envelope_button"
                        )
                    }
                }
            }

            EditsCustomToggleRow(
                title = "Loop Clip",
                leadingIcon = AppIcons.Refresh,
                leadingIconTint = MaterialTheme.colorScheme.primary,
                checked = spec.loopEnabled,
                onCheckedChange = {
                    onBeginEdit()
                    onUpdateAudioSpec(spec.copy(loopEnabled = it))
                },
                showBottomDivider = false,
                hapticsEnabled = hapticsEnabled,
                testTag = "audio_custom_loop_switch"
            )

            if (effectiveNoiseClean) {
                EditsCustomToggleRow(
                    title = "DeepFilterNet AI Echo & Noise",
                    leadingIcon = AppIcons.Sparkle,
                    leadingIconTint = KimoDesign.colors.info,
                    checked = spec.deepFilterEnabled,
                    onCheckedChange = {
                        onBeginEdit()
                        onUpdateAudioSpec(spec.copy(deepFilterEnabled = it))
                    },
                    showBottomDivider = false,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "audio_custom_deepfilter_switch"
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onToggleOverlapAndTrim()
                    }
                    .minimumInteractiveComponentSize()
                    .padding(vertical = 4.dp)
                    .testTag("audio_custom_more_trim_toggle"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "J/L-Cut Overlap & Clip Trim",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Icon(
                    imageVector = if (showOverlapAndTrim) AppIcons.ExpandLess else AppIcons.ExpandMore,
                    contentDescription = if (showOverlapAndTrim) "Collapse trim options" else "Expand trim options",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }

            AnimatedVisibility(visible = showOverlapAndTrim) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("audio_jl_cut_section")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            Triple("Off", 0L, 0L),
                            Triple("J-Cut 0.8s", 800L, 0L),
                            Triple("L-Cut 0.8s", 0L, 800L),
                            Triple("Both 0.6s", 600L, 600L)
                        ).forEachIndexed { idx, (label, jMs, lMs) ->
                            EditsCustomChip(
                                label = label,
                                selected = spec.jCutLeadMs == jMs && spec.lCutTrailMs == lMs,
                                onClick = {
                                    onBeginEdit()
                                    onUpdateAudioSpec(spec.copy(jCutLeadMs = jMs, lCutTrailMs = lMs))
                                },
                                hapticsEnabled = hapticsEnabled,
                                testTag = "audio_jl_preset_$idx"
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        EditsCustomActionPill(
                            text = "Start -0.25s",
                            onClick = { onTrimStartDeltaMs(-250L) },
                            hapticsEnabled = hapticsEnabled
                        )
                        EditsCustomActionPill(
                            text = "Start +0.25s",
                            onClick = { onTrimStartDeltaMs(250L) },
                            hapticsEnabled = hapticsEnabled
                        )
                        EditsCustomActionPill(
                            text = "End -0.25s",
                            onClick = { onTrimEndDeltaMs(-250L) },
                            hapticsEnabled = hapticsEnabled
                        )
                        EditsCustomActionPill(
                            text = "End +0.25s",
                            onClick = { onTrimEndDeltaMs(250L) },
                            hapticsEnabled = hapticsEnabled
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        EditsCustomActionPill(
                            text = "Split at Playhead",
                            leadingIcon = EditorIcons.Split,
                            onClick = onSplitAtPlayhead,
                            hapticsEnabled = hapticsEnabled,
                            modifier = Modifier.weight(1f),
                            testTag = "audio_custom_split_button"
                        )
                        EditsCustomActionPill(
                            text = "Replace Audio",
                            leadingIcon = AudioIcons.MusicNote,
                            selected = true,
                            onClick = onReplaceAudio,
                            hapticsEnabled = hapticsEnabled,
                            modifier = Modifier.weight(1f),
                            testTag = "audio_custom_replace_button"
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AudioSectionMicroHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = 2.dp)
    )
}

@Composable
private fun AudioEqCurvePreview(spec: AudioEnhancementSpec) {
    val eqCurveColor = MaterialTheme.colorScheme.primary
    val eqGuideColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f))
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val midY = size.height * 0.5f
            drawLine(eqGuideColor, Offset(0f, midY), Offset(size.width, midY), strokeWidth = 1.2f)
            val lowY = (midY - (spec.eqLowDb / 12f) * (size.height * 0.42f)).coerceIn(4f, size.height - 4f)
            val centerY = (midY - (spec.eqMidDb / 12f) * (size.height * 0.42f)).coerceIn(4f, size.height - 4f)
            val highY = (midY - (spec.eqHighDb / 12f) * (size.height * 0.42f)).coerceIn(4f, size.height - 4f)
            val curve = Path().apply {
                moveTo(0f, lowY)
                cubicTo(size.width * 0.25f, lowY, size.width * 0.35f, centerY, size.width * 0.5f, centerY)
                cubicTo(size.width * 0.65f, centerY, size.width * 0.75f, highY, size.width, highY)
            }
            val fill = Path().apply {
                addPath(curve)
                lineTo(size.width, size.height)
                lineTo(0f, size.height)
                close()
            }
            drawPath(
                path = fill,
                brush = Brush.verticalGradient(
                    listOf(eqCurveColor.copy(alpha = 0.22f), eqCurveColor.copy(alpha = 0.02f))
                )
            )
            drawPath(curve, color = eqCurveColor, style = Stroke(width = 2.6f, cap = StrokeCap.Round))
        }
    }
}
