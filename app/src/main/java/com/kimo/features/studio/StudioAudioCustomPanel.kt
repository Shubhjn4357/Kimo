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
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kimo.core.model.AudioChannelMode
import com.kimo.core.model.AudioEnhancementSpec
import com.kimo.core.model.EditorClip
import com.kimo.core.model.KeyframeProperty
import com.kimo.core.model.NoiseCleanPreset
import com.kimo.core.model.VoiceCharacterPreset
import com.kimo.core.playback.StudioCompositionFactory
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.AudioIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.design.components.EditsCustomActionPill
import com.kimo.design.components.EditsCustomChip
import com.kimo.design.components.EditsCustomDivider
import com.kimo.design.components.EditsCustomSectionContainer
import com.kimo.design.components.EditsCustomSegmentedBar
import com.kimo.design.components.EditsCustomSlider
import com.kimo.design.components.EditsCustomToggleRow
import com.kimo.design.components.EditsUnderlineTabRow
import com.kimo.design.components.StudioOdometerText
import com.kimo.design.tokens.KimoDesign
import com.kimo.design.tokens.KimoHaptics
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

private enum class AudioSimpleTab(val label: String) {
    ESSENTIALS("Essentials"),
    TONE_PRO("Tone & Pro")
}

@Composable
fun StudioAudioGlobalQuickPanel(
    noiseCleanEnabled: Boolean,
    noisePreset: NoiseCleanPreset,
    subtitlesCount: Int,
    canExtractAudio: Boolean,
    hapticsEnabled: Boolean,
    onNoiseCleanChange: (Boolean, NoiseCleanPreset) -> Unit,
    onOpenSoundLibrary: () -> Unit,
    onOpenVoiceoverRecordBar: () -> Unit,
    onOpenSubtitlesDrawer: () -> Unit,
    onOpenAudioMixerDrawer: () -> Unit,
    onOpenFillerRemovalDrawer: () -> Unit,
    onExtractAudioFromVideo: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("studio_audio_global_panel"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        EditsCustomToggleRow(
            title = "Auto Voice Clean",
            leadingIcon = AudioIcons.Waveform,
            leadingIconTint = KimoDesign.colors.trackAudio,
            checked = noiseCleanEnabled,
            onCheckedChange = { checked -> onNoiseCleanChange(checked, noisePreset) },
            showBottomDivider = false,
            hapticsEnabled = hapticsEnabled,
            testTag = "studio_noise_clean_switch"
        )
        AnimatedVisibility(visible = noiseCleanEnabled) {
            EditsCustomSegmentedBar(
                items = NoiseCleanPreset.entries,
                selectedItem = noisePreset,
                labelFor = { it.label },
                onSelect = { preset -> onNoiseCleanChange(true, preset) },
                scrollable = true,
                hapticsEnabled = hapticsEnabled,
                testTagPrefix = "studio_noise_preset"
            )
        }
        AudioStudioActionTilesRow(
            subtitlesCount = subtitlesCount,
            hapticsEnabled = hapticsEnabled,
            onOpenSoundLibrary = onOpenSoundLibrary,
            onOpenVoiceoverRecordBar = onOpenVoiceoverRecordBar,
            onOpenSubtitlesDrawer = onOpenSubtitlesDrawer
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            EditsCustomActionPill(
                text = "Mixer & AI",
                leadingIcon = AudioIcons.Waveform,
                selected = true,
                onClick = onOpenAudioMixerDrawer,
                hapticsEnabled = hapticsEnabled,
                testTag = "audio_open_mixer_voiceover_button"
            )
            EditsCustomActionPill(
                text = "Remove Fillers",
                leadingIcon = EditorIcons.Effects,
                onClick = onOpenFillerRemovalDrawer,
                hapticsEnabled = hapticsEnabled,
                testTag = "audio_open_filler_removal_button"
            )
            if (canExtractAudio) {
                EditsCustomActionPill(
                    text = "Extract Audio",
                    leadingIcon = AudioIcons.MusicNote,
                    onClick = onExtractAudioFromVideo,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "audio_extract_from_video_button"
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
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
    isEnvelopeEditMode: Boolean = false,
    onToggleEnvelopeEditMode: ((Boolean) -> Unit)? = null,
    onApplyAutoDuckingEnvelope: ((Float) -> Unit)? = null,
    onClearVolumeEnvelope: (() -> Unit)? = null,
    noiseCleanEnabled: Boolean? = null,
    noisePreset: NoiseCleanPreset = NoiseCleanPreset.STUDIO_SPEECH,
    onNoiseCleanChange: ((Boolean, NoiseCleanPreset) -> Unit)? = null,
    onOpenSoundLibrary: (() -> Unit)? = null,
    onOpenVoiceoverRecordBar: (() -> Unit)? = null,
    onOpenSubtitlesDrawer: (() -> Unit)? = null,
    subtitlesCount: Int = 0,
    onOpenAudioMixerDrawer: (() -> Unit)? = null,
    onOpenFillerRemovalDrawer: (() -> Unit)? = null,
    canExtractAudio: Boolean = false,
    onExtractAudioFromVideo: (() -> Unit)? = null,
    isAudioLinked: Boolean = false,
    canToggleAudioLink: Boolean = false,
    onRelinkOrDetachAudio: (() -> Unit)? = null,
    onDetectBeats: (() -> Unit)? = null,
    onSplitClipAtNextBeat: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    var activeTab by rememberSaveable { mutableStateOf(AudioSimpleTab.ESSENTIALS) }
    var showOverlapAndTrim by rememberSaveable { mutableStateOf(false) }
    val spec = clip.audioEnhancement
    val effectiveNoiseClean = noiseCleanEnabled ?: spec.noiseCleanEnabled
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
        modifier = modifier
            .fillMaxWidth()
            .testTag("studio_audio_clean_panel"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = clip.label.ifBlank { "Audio Clip" },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = String.format(
                        Locale.US,
                        "%.1fs · %d%% · %.2fx",
                        clipDurUs / 1_000_000.0,
                        (spec.volume * 100f).roundToInt(),
                        clip.speed
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                EditsCustomActionPill(
                    text = if (spec.muted) "Muted" else "Mute",
                    leadingIcon = if (spec.muted) AudioIcons.VolumeMute else AudioIcons.VolumeOn,
                    selected = spec.muted,
                    onClick = {
                        onBeginEdit()
                        onUpdateAudioSpec(spec.copy(muted = !spec.muted))
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "audio_custom_mute_button"
                )
                EditsCustomActionPill(
                    text = "Reset",
                    leadingIcon = AppIcons.Reset,
                    onClick = onResetAudioFx,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "audio_custom_reset_button"
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .padding(horizontal = 6.dp, vertical = 4.dp)
                .testTag("audio_waveform_card")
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

                val fadeInX = ((spec.fadeInUs.toFloat() / clipDurUs.toFloat()).coerceIn(0f, 0.5f) * size.width)
                val fadeOutStartX = (1f - (spec.fadeOutUs.toFloat() / clipDurUs.toFloat()).coerceIn(0f, 0.5f)) * size.width
                val envPath = Path().apply {
                    moveTo(0f, size.height)
                    lineTo(fadeInX, size.height * 0.14f)
                    lineTo(fadeOutStartX, size.height * 0.14f)
                    lineTo(size.width, size.height)
                }
                drawPath(envPath, color = fadeLineColor.copy(alpha = 0.72f), style = Stroke(width = 2f))

                volKeyframes.forEach { kf ->
                    val kx = ((kf.timeOffsetUs.toFloat() / clipDurUs.toFloat()).coerceIn(0f, 1f)) * size.width
                    val ky = ((1f - (kf.value / 1.5f).coerceIn(0f, 1f)) * size.height).coerceIn(5f, size.height - 5f)
                    val r = 5f
                    val dPath = Path().apply {
                        moveTo(kx, ky - r)
                        lineTo(kx + r, ky)
                        lineTo(kx, ky + r)
                        lineTo(kx - r, ky)
                        close()
                    }
                    drawPath(dPath, color = kfColor)
                }

                val px = playheadFraction * size.width
                drawLine(
                    color = playheadColor,
                    start = Offset(px, 0f),
                    end = Offset(px, size.height),
                    strokeWidth = 2.2f
                )
            }
        }

        EditsUnderlineTabRow(
            items = AudioSimpleTab.entries,
            selectedItem = activeTab,
            labelProvider = { it.label },
            onSelect = { activeTab = it },
            hapticsEnabled = hapticsEnabled,
            testTagPrefix = "audio_custom_tab"
        )

        when (activeTab) {
            AudioSimpleTab.ESSENTIALS -> {
                EditsCustomSectionContainer {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Volume",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            StudioOdometerText(
                                text = "${(spec.volume * 100f).roundToInt()}%",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        EditsCustomChip(
                            label = "+ Keyframe",
                            leadingIcon = EditorIcons.KeyframeFilled,
                            selected = true,
                            onClick = { onAddVolumeKeyframeAtPlayhead(spec.volume) },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "audio_custom_add_vol_keyframe"
                        )
                    }
                    EditsCustomSlider(
                        label = "",
                        valueText = "",
                        value = spec.volume.coerceIn(0f, 1.5f),
                        onValueChange = { onUpdateAudioSpec(spec.copy(volume = it)) },
                        onValueChangeFinished = onBeginEdit,
                        valueRange = 0f..1.5f,
                        compact = true,
                        hapticsEnabled = hapticsEnabled,
                        testTag = "audio_custom_volume_slider"
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Fade In / Out",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    listOf(0L to "Off", 300L to "0.3s", 600L to "0.6s", 1000L to "1.0s").forEach { (ms, label) ->
                        val targetUs = ms * 1000L
                        EditsCustomChip(
                            label = label,
                            selected = spec.fadeInUs == targetUs && spec.fadeOutUs == targetUs,
                            onClick = {
                                onBeginEdit()
                                onUpdateAudioSpec(spec.copy(fadeInUs = targetUs, fadeOutUs = targetUs))
                            },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "audio_crossfade_$ms"
                        )
                    }
                }

                EditsCustomToggleRow(
                    title = "Pro Voice Clean & De-Echo",
                    leadingIcon = AudioIcons.Waveform,
                    leadingIconTint = KimoDesign.colors.trackAudio,
                    checked = effectiveNoiseClean,
                    onCheckedChange = { checked ->
                        onBeginEdit()
                        onUpdateAudioSpec(
                            spec.copy(
                                noiseCleanEnabled = checked,
                                deClickSmoothEnabled = checked
                            )
                        )
                        onNoiseCleanChange?.invoke(checked, noisePreset)
                    },
                    showBottomDivider = effectiveNoiseClean,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "studio_noise_clean_switch"
                )
                AnimatedVisibility(visible = effectiveNoiseClean) {
                    EditsCustomSectionContainer {
                        if (onNoiseCleanChange != null) {
                            EditsCustomSegmentedBar(
                                items = NoiseCleanPreset.entries,
                                selectedItem = noisePreset,
                                labelFor = { it.label },
                                onSelect = { preset ->
                                    onBeginEdit()
                                    onUpdateAudioSpec(
                                        spec.copy(
                                            noiseCleanEnabled = true,
                                            preset = preset,
                                            suppressionStrength = preset.suppressionStrength,
                                            voiceIsolationLevel = preset.voiceIsolation,
                                            deReverbStrength = preset.deReverbStrength,
                                            deClickSmoothEnabled = true
                                        )
                                    )
                                    onNoiseCleanChange(true, preset)
                                },
                                scrollable = true,
                                hapticsEnabled = hapticsEnabled,
                                testTagPrefix = "studio_noise_preset"
                            )
                        }
                        EditsCustomSlider(
                            label = "Voice Clean Strength",
                            valueText = "${(spec.suppressionStrength * 100f).roundToInt()}%",
                            value = spec.suppressionStrength.coerceIn(0f, 1f),
                            onValueChange = { strength ->
                                onUpdateAudioSpec(
                                    spec.copy(
                                        noiseCleanEnabled = true,
                                        suppressionStrength = strength,
                                        voiceIsolationLevel = (strength * 0.96f).coerceIn(0f, 1f),
                                        deReverbStrength = (strength * 0.85f).coerceIn(0f, 1f),
                                        deClickSmoothEnabled = true
                                    )
                                )
                            },
                            valueRange = 0f..1f,
                            compact = true,
                            hapticsEnabled = hapticsEnabled,
                            testTag = "audio_custom_suppression_slider"
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            EditsCustomChip(
                                label = "Smooth Buffer & Clicks",
                                selected = spec.deClickSmoothEnabled,
                                onClick = {
                                    onBeginEdit()
                                    onUpdateAudioSpec(spec.copy(deClickSmoothEnabled = !spec.deClickSmoothEnabled))
                                },
                                hapticsEnabled = hapticsEnabled,
                                testTag = "audio_custom_debuffer_chip"
                            )
                        }
                    }
                }

                if (onOpenSoundLibrary != null && onOpenVoiceoverRecordBar != null && onOpenSubtitlesDrawer != null) {
                    AudioStudioActionTilesRow(
                        subtitlesCount = subtitlesCount,
                        hapticsEnabled = hapticsEnabled,
                        onOpenSoundLibrary = onOpenSoundLibrary,
                        onOpenVoiceoverRecordBar = onOpenVoiceoverRecordBar,
                        onOpenSubtitlesDrawer = onOpenSubtitlesDrawer
                    )
                }
            }

            AudioSimpleTab.TONE_PRO -> {
                if (onOpenAudioMixerDrawer != null || onOpenFillerRemovalDrawer != null ||
                    canExtractAudio || canToggleAudioLink || onDetectBeats != null
                ) {
                    Text(
                        text = "Studio Tools",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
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
                    EditsCustomDivider()
                }

                Text(
                    text = "Voice Tone",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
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
                EditsCustomToggleRow(
                    title = "Normalize Loudness (-16 LUFS)",
                    leadingIcon = EditorIcons.Tune,
                    leadingIconTint = MaterialTheme.colorScheme.primary,
                    checked = spec.normalizeEnabled,
                    onCheckedChange = {
                        onBeginEdit()
                        onUpdateAudioSpec(spec.copy(normalizeEnabled = it))
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "audio_custom_normalize_switch"
                )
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
                        val isMatch = kotlin.math.abs(spec.eqLowDb - lo) < 0.25f &&
                            kotlin.math.abs(spec.eqMidDb - mid) < 0.25f &&
                            kotlin.math.abs(spec.eqHighDb - hi) < 0.25f
                        EditsCustomChip(
                            label = label,
                            selected = isMatch,
                            onClick = {
                                onBeginEdit()
                                onUpdateAudioSpec(
                                    spec.copy(eqLowDb = lo, eqMidDb = mid, eqHighDb = hi)
                                )
                            },
                            hapticsEnabled = hapticsEnabled,
                            testTag = tag
                        )
                    }
                }

                val eqCurveColor = MaterialTheme.colorScheme.primary
                val eqGuideColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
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
                            brush = Brush.verticalGradient(listOf(eqCurveColor.copy(alpha = 0.22f), eqCurveColor.copy(alpha = 0.02f)))
                        )
                        drawPath(curve, color = eqCurveColor, style = Stroke(width = 2.6f, cap = StrokeCap.Round))
                    }
                }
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
                    showBottomDivider = effectiveNoiseClean,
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
                            showOverlapAndTrim = !showOverlapAndTrim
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
}

@Composable
private fun AudioStudioActionTilesRow(
    subtitlesCount: Int,
    hapticsEnabled: Boolean,
    onOpenSoundLibrary: () -> Unit,
    onOpenVoiceoverRecordBar: () -> Unit,
    onOpenSubtitlesDrawer: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AudioBigTile(
            label = "Music & SFX",
            icon = AudioIcons.MusicNote,
            active = false,
            hapticsEnabled = hapticsEnabled,
            onClick = onOpenSoundLibrary,
            testTag = "audio_open_sound_library_button",
            modifier = Modifier.weight(1f)
        )
        AudioBigTile(
            label = "Voiceover",
            icon = AudioIcons.Voiceover,
            active = false,
            hapticsEnabled = hapticsEnabled,
            onClick = onOpenVoiceoverRecordBar,
            testTag = "audio_open_record_voiceover_button",
            modifier = Modifier.weight(1f)
        )
        AudioBigTile(
            label = if (subtitlesCount > 0) "Captions ($subtitlesCount)" else "Captions",
            icon = EditorIcons.Subtitles,
            active = subtitlesCount > 0,
            hapticsEnabled = hapticsEnabled,
            onClick = onOpenSubtitlesDrawer,
            testTag = "audio_open_subtitles_button",
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun AudioBigTile(
    label: String,
    icon: ImageVector,
    active: Boolean,
    hapticsEnabled: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val bgColor = if (active) {
        MaterialTheme.colorScheme.onSurface
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.78f)
    }
    val fgColor = if (active) {
        MaterialTheme.colorScheme.surface
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically),
        modifier = modifier
            .defaultMinSize(minHeight = 56.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(bgColor)
            .clickable {
                KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                onClick()
            }
            .padding(horizontal = 8.dp, vertical = 10.dp)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = fgColor,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = fgColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
