package com.kimo.features.studio

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kimo.core.model.AudioChannelMode
import com.kimo.core.model.AudioEnhancementSpec
import com.kimo.core.model.EasingSpec
import com.kimo.core.model.EditorClip
import com.kimo.core.model.KeyframeProperty
import com.kimo.core.model.VoiceCharacterPreset
import com.kimo.core.playback.StudioCompositionFactory
import com.kimo.design.components.StudioBorderlessButton
import com.kimo.design.components.StudioExpressiveButtonGroup
import com.kimo.design.components.StudioSegmentedCapsule
import com.kimo.design.components.StudioSettingSwitchRow
import com.kimo.design.tokens.KimoDesign
import com.kimo.design.tokens.KimoHaptics
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

private enum class AudioCustomTab(val label: String) {
    MIX_FADE("Mix & Fade"),
    EQ_FX("EQ & Space"),
    DYNAMICS_TRIM("Dynamics & Trim")
}

@Composable
fun StudioAudioCustomPanel(
    clip: EditorClip,
    playheadUs: Long,
    waveformBars: List<Float>,
    hapticsEnabled: Boolean,
    onBeginEdit: () -> Unit,
    onUpdateAudioSpec: (AudioEnhancementSpec) -> Unit,
    onUpdateSpeed: (Float) -> Unit,
    onAddVolumeKeyframeAtPlayhead: (Float) -> Unit,
    onTrimStartDeltaMs: (Long) -> Unit,
    onTrimEndDeltaMs: (Long) -> Unit,
    onSplitAtPlayhead: () -> Unit,
    onReplaceAudio: () -> Unit,
    onResetAudioFx: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    var activeTab by rememberSaveable { mutableStateOf(AudioCustomTab.MIX_FADE) }
    val spec = clip.audioEnhancement
    val clipDurUs = remember(clip) { StudioCompositionFactory.clipDurationUs(clip).coerceAtLeast(250_000L) }
    val localOffsetUs = (playheadUs - clip.timelineStartUs).coerceIn(0L, clipDurUs)
    val playheadFraction = (localOffsetUs.toFloat() / clipDurUs.toFloat()).coerceIn(0f, 1f)

    val displayBars = remember(waveformBars, clip.id) {
        if (waveformBars.isNotEmpty()) waveformBars
        else List(36) { i ->
            (0.25f + 0.55f * abs(sin((i + clip.id.hashCode()) * 0.42f))).coerceIn(0.15f, 0.95f)
        }
    }

    val waveColor = KimoDesign.colors.trackAudio
    val fadeLineColor = MaterialTheme.colorScheme.primary
    val playheadColor = MaterialTheme.colorScheme.secondary
    val kfColor = MaterialTheme.colorScheme.tertiary

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Header + Waveform envelope preview
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Audio Studio • ${clip.label.ifBlank { "Clip" }}",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                StudioBorderlessButton(
                    text = if (spec.muted) "Muted" else "Mute",
                    leadingIcon = if (spec.muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                    selected = spec.muted,
                    onClick = {
                        onBeginEdit()
                        onUpdateAudioSpec(spec.copy(muted = !spec.muted))
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "audio_custom_mute_button"
                )
                StudioBorderlessButton(
                    text = "Reset",
                    leadingIcon = Icons.Default.RestartAlt,
                    onClick = onResetAudioFx,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "audio_custom_reset_button"
                )
            }
        }

        // Waveform preview with Fade In / Fade Out ramps + Playhead + Volume Keyframes
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                .padding(horizontal = 6.dp, vertical = 4.dp)
        ) {
            val volKeyframes = remember(clip.keyframes, clipDurUs) {
                clip.keyframes.filter { it.enabled && it.property == KeyframeProperty.VOLUME }
            }
            Canvas(modifier = Modifier.fillMaxSize()) {
                val barCount = displayBars.size
                val slotW = size.width / barCount.coerceAtLeast(1)
                val barW = (slotW * 0.62f).coerceAtLeast(2f)
                val volScale = if (spec.muted) 0.1f else (spec.volume / 1.5f).coerceIn(0.15f, 1.0f)

                displayBars.forEachIndexed { idx, amp ->
                    val frac = idx.toFloat() / barCount.coerceAtLeast(1).toFloat()
                    val tUs = (frac * clipDurUs).toLong()
                    var fadeMul = 1f
                    if (spec.fadeInUs > 10_000L && tUs < spec.fadeInUs) {
                        fadeMul *= (tUs.toFloat() / spec.fadeInUs.toFloat()).coerceIn(0f, 1f)
                    }
                    val remUs = clipDurUs - tUs
                    if (spec.fadeOutUs > 10_000L && remUs < spec.fadeOutUs) {
                        fadeMul *= (remUs.toFloat() / spec.fadeOutUs.toFloat()).coerceIn(0f, 1f)
                    }
                    val h = (amp * volScale * fadeMul * size.height).coerceAtLeast(3f)
                    drawRoundRect(
                        color = waveColor.copy(alpha = if (spec.muted) 0.3f else 0.85f),
                        topLeft = Offset(idx * slotW, (size.height - h) / 2f),
                        size = Size(barW, h),
                        cornerRadius = CornerRadius(3f, 3f)
                    )
                }

                // Fade envelope overlay curve
                val fadeInX = ((spec.fadeInUs.toFloat() / clipDurUs.toFloat()).coerceIn(0f, 0.5f) * size.width)
                val fadeOutStartX = (1f - (spec.fadeOutUs.toFloat() / clipDurUs.toFloat()).coerceIn(0f, 0.5f)) * size.width
                val envPath = Path().apply {
                    moveTo(0f, size.height)
                    lineTo(fadeInX, size.height * 0.14f)
                    lineTo(fadeOutStartX, size.height * 0.14f)
                    lineTo(size.width, size.height)
                }
                drawPath(envPath, color = fadeLineColor.copy(alpha = 0.72f), style = Stroke(width = 2.2f))

                // Volume keyframe diamonds
                volKeyframes.forEach { kf ->
                    val kx = ((kf.timeOffsetUs.toFloat() / clipDurUs.toFloat()).coerceIn(0f, 1f)) * size.width
                    val ky = ((1f - (kf.value / 1.5f).coerceIn(0f, 1f)) * size.height).coerceIn(6f, size.height - 6f)
                    val r = 6f
                    val dPath = Path().apply {
                        moveTo(kx, ky - r)
                        lineTo(kx + r, ky)
                        lineTo(kx, ky + r)
                        lineTo(kx - r, ky)
                        close()
                    }
                    drawPath(dPath, color = kfColor)
                }

                // Current playhead indicator
                val px = playheadFraction * size.width
                drawLine(
                    color = playheadColor,
                    start = Offset(px, 0f),
                    end = Offset(px, size.height),
                    strokeWidth = 2.5f
                )
            }
        }

        StudioSegmentedCapsule(
            items = AudioCustomTab.entries,
            selectedItem = activeTab,
            labelFor = { it.label },
            onSelect = { activeTab = it },
            hapticsEnabled = hapticsEnabled,
            modifier = Modifier.fillMaxWidth()
        )

        when (activeTab) {
            AudioCustomTab.MIX_FADE -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Volume (${(spec.volume * 100f).roundToInt()}%)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Surface(
                        onClick = {
                            KimoHaptics.performPrimaryAction(view, hapticsEnabled)
                            onAddVolumeKeyframeAtPlayhead(spec.volume)
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                        modifier = Modifier.testTag("audio_custom_add_vol_keyframe")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Diamond,
                                contentDescription = "Add Volume Keyframe",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "+ Volume ◆",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
                Slider(
                    value = spec.volume.coerceIn(0f, 1.5f),
                    onValueChange = { onUpdateAudioSpec(spec.copy(volume = it)) },
                    onValueChangeFinished = onBeginEdit,
                    valueRange = 0f..1.5f,
                    modifier = Modifier.testTag("audio_custom_volume_slider")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Fade In (${spec.fadeInUs / 1000L}ms)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Slider(
                            value = (spec.fadeInUs / 1000L).toFloat().coerceIn(0f, 3000f),
                            onValueChange = { ms -> onUpdateAudioSpec(spec.copy(fadeInUs = ms.roundToInt() * 1000L)) },
                            onValueChangeFinished = onBeginEdit,
                            valueRange = 0f..3000f,
                            modifier = Modifier.testTag("audio_custom_fade_in_slider")
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Fade Out (${spec.fadeOutUs / 1000L}ms)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Slider(
                            value = (spec.fadeOutUs / 1000L).toFloat().coerceIn(0f, 3000f),
                            onValueChange = { ms -> onUpdateAudioSpec(spec.copy(fadeOutUs = ms.roundToInt() * 1000L)) },
                            onValueChangeFinished = onBeginEdit,
                            valueRange = 0f..3000f,
                            modifier = Modifier.testTag("audio_custom_fade_out_slider")
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Speed (${String.format(Locale.US, "%.2fx", clip.speed)})",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Slider(
                            value = clip.speed.coerceIn(0.25f, 4.0f),
                            onValueChange = onUpdateSpeed,
                            valueRange = 0.25f..4.0f,
                            modifier = Modifier.testTag("audio_custom_speed_slider")
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Pitch (${String.format(Locale.US, "%.2fx", spec.pitchFactor)})",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Slider(
                            value = spec.pitchFactor.coerceIn(0.65f, 1.45f),
                            onValueChange = { onUpdateAudioSpec(spec.copy(pitchFactor = it)) },
                            onValueChangeFinished = onBeginEdit,
                            valueRange = 0.65f..1.45f,
                            modifier = Modifier.testTag("audio_custom_pitch_slider")
                        )
                    }
                }

                StudioSettingSwitchRow(
                    title = "Auto-Duck Under Voiceover",
                    checked = spec.autoDuckEnabled,
                    onCheckedChange = {
                        onBeginEdit()
                        onUpdateAudioSpec(spec.copy(autoDuckEnabled = it))
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "audio_custom_duck_switch"
                )
                StudioSettingSwitchRow(
                    title = "Loop Audio Clip",
                    checked = spec.loopEnabled,
                    onCheckedChange = {
                        onBeginEdit()
                        onUpdateAudioSpec(spec.copy(loopEnabled = it))
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "audio_custom_loop_switch"
                )
            }

            AudioCustomTab.EQ_FX -> {
                val panPct = (spec.pan * 100f).roundToInt()
                val panLabel = when {
                    panPct < -3 -> "L ${-panPct}%"
                    panPct > 3 -> "R ${panPct}%"
                    else -> "Center"
                }
                Text(
                    text = "Stereo Pan ($panLabel)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Slider(
                    value = spec.pan.coerceIn(-1f, 1f),
                    onValueChange = { onUpdateAudioSpec(spec.copy(pan = it)) },
                    onValueChangeFinished = onBeginEdit,
                    valueRange = -1f..1f,
                    modifier = Modifier.testTag("audio_custom_pan_slider")
                )

                Text(
                    text = "Channel Routing",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                StudioExpressiveButtonGroup(
                    items = AudioChannelMode.entries,
                    selectedItem = spec.channelMode,
                    labelFor = { it.label },
                    onSelect = { mode ->
                        onBeginEdit()
                        onUpdateAudioSpec(spec.copy(channelMode = mode))
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTagPrefix = "audio_custom_channel"
                )

                Text(
                    text = "3-Band Equalizer (Low / Mid / High)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Low ${spec.eqLowDb.roundToInt()}dB",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Slider(
                            value = spec.eqLowDb.coerceIn(-12f, 12f),
                            onValueChange = { onUpdateAudioSpec(spec.copy(eqLowDb = it)) },
                            valueRange = -12f..12f
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Mid ${spec.eqMidDb.roundToInt()}dB",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Slider(
                            value = spec.eqMidDb.coerceIn(-12f, 12f),
                            onValueChange = { onUpdateAudioSpec(spec.copy(eqMidDb = it)) },
                            valueRange = -12f..12f
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "High ${spec.eqHighDb.roundToInt()}dB",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Slider(
                            value = spec.eqHighDb.coerceIn(-12f, 12f),
                            onValueChange = { onUpdateAudioSpec(spec.copy(eqHighDb = it)) },
                            valueRange = -12f..12f
                        )
                    }
                }

                Text(
                    text = "Voice Character",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    VoiceCharacterPreset.entries.forEach { preset ->
                        StudioBorderlessButton(
                            text = preset.label,
                            selected = spec.voiceProfile == preset,
                            onClick = {
                                onBeginEdit()
                                onUpdateAudioSpec(spec.copy(voiceProfile = preset, pitchFactor = preset.pitchBias))
                            },
                            hapticsEnabled = hapticsEnabled
                        )
                    }
                }

                Text(
                    text = "Room Reverb (${(spec.reverbWetMix * 100f).roundToInt()}%)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Slider(
                    value = spec.reverbWetMix.coerceIn(0f, 0.75f),
                    onValueChange = { onUpdateAudioSpec(spec.copy(reverbWetMix = it)) },
                    valueRange = 0f..0.75f,
                    modifier = Modifier.testTag("audio_custom_reverb_slider")
                )
            }

            AudioCustomTab.DYNAMICS_TRIM -> {
                StudioSettingSwitchRow(
                    title = "Noise Reduction",
                    checked = spec.noiseCleanEnabled,
                    onCheckedChange = {
                        onBeginEdit()
                        onUpdateAudioSpec(spec.copy(noiseCleanEnabled = it))
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "audio_custom_noise_switch"
                )
                if (spec.noiseCleanEnabled) {
                    StudioSettingSwitchRow(
                        title = "DeepFilterNet AI Echo & Noise",
                        checked = spec.deepFilterEnabled,
                        onCheckedChange = {
                            onBeginEdit()
                            onUpdateAudioSpec(spec.copy(deepFilterEnabled = it))
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "audio_custom_deepfilter_switch"
                    )
                    Text(
                        text = "Noise Suppression (${(spec.suppressionStrength * 100f).roundToInt()}%)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Slider(
                        value = spec.suppressionStrength.coerceIn(0f, 1f),
                        onValueChange = { onUpdateAudioSpec(spec.copy(suppressionStrength = it)) },
                        valueRange = 0f..1f
                    )
                }

                Text(
                    text = "Dynamics Compressor (${(spec.compressionAmount * 100f).roundToInt()}%)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Slider(
                    value = spec.compressionAmount.coerceIn(0f, 1f),
                    onValueChange = { onUpdateAudioSpec(spec.copy(compressionAmount = it)) },
                    valueRange = 0f..1f,
                    modifier = Modifier.testTag("audio_custom_compressor_slider")
                )

                StudioSettingSwitchRow(
                    title = "Normalize Loudness (-16 LUFS)",
                    checked = spec.normalizeEnabled,
                    onCheckedChange = {
                        onBeginEdit()
                        onUpdateAudioSpec(spec.copy(normalizeEnabled = it))
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "audio_custom_normalize_switch"
                )

                Text(
                    text = "Trim & Edit Actions",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StudioBorderlessButton(
                        text = "Start -0.25s",
                        onClick = { onTrimStartDeltaMs(-250L) },
                        hapticsEnabled = hapticsEnabled
                    )
                    StudioBorderlessButton(
                        text = "Start +0.25s",
                        onClick = { onTrimStartDeltaMs(250L) },
                        hapticsEnabled = hapticsEnabled
                    )
                    StudioBorderlessButton(
                        text = "End -0.25s",
                        onClick = { onTrimEndDeltaMs(-250L) },
                        hapticsEnabled = hapticsEnabled
                    )
                    StudioBorderlessButton(
                        text = "End +0.25s",
                        onClick = { onTrimEndDeltaMs(250L) },
                        hapticsEnabled = hapticsEnabled
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StudioBorderlessButton(
                        text = "Split at Playhead",
                        leadingIcon = Icons.Default.ContentCut,
                        onClick = onSplitAtPlayhead,
                        hapticsEnabled = hapticsEnabled,
                        testTag = "audio_custom_split_button"
                    )
                    StudioBorderlessButton(
                        text = "Replace Audio",
                        leadingIcon = Icons.Default.Audiotrack,
                        selected = true,
                        onClick = onReplaceAudio,
                        hapticsEnabled = hapticsEnabled,
                        testTag = "audio_custom_replace_button"
                    )
                }
            }
        }
    }
}
