package com.kimo.features.studio

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kimo.core.model.AudioEnhancementSpec
import com.kimo.core.model.EditorClip
import com.kimo.core.model.KeyframeProperty
import com.kimo.core.model.NoiseCleanPreset
import com.kimo.core.playback.StudioCompositionFactory
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.AudioIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.design.components.EditsCustomActionPill
import com.kimo.design.components.EditsCustomChip
import com.kimo.design.components.EditsCustomSectionContainer
import com.kimo.design.components.EditsCustomSegmentedBar
import com.kimo.design.components.EditsCustomSlider
import com.kimo.design.components.EditsCustomToggleRow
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
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        EditsCustomSectionContainer {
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

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("studio_audio_clean_panel"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Calm clip header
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
                        "%s · %.1fs · %d%% · %.2fx",
                        activeTab.label,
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

        // Sleek tonal waveform container
        AudioClipWaveformStrip(
            clip = clip,
            spec = spec,
            clipDurUs = clipDurUs,
            playheadFraction = playheadFraction,
            displayBars = displayBars
        )

        val audioIconTabs = remember {
            listOf(
                EditsIconTabItem(AudioSimpleTab.ESSENTIALS, "Essentials", "audio_custom_tab_0", icon = EditorIcons.Tune),
                EditsIconTabItem(AudioSimpleTab.TONE_PRO, "Tone & Pro", "audio_custom_tab_1", icon = AudioIcons.Waveform)
            )
        }
        EditsIconTabBar(
            items = audioIconTabs,
            selectedItem = activeTab,
            onSelect = { activeTab = it },
            hapticsEnabled = hapticsEnabled
        )

        when (activeTab) {
            AudioSimpleTab.ESSENTIALS -> {
                // Volume & Fade grouped neatly inside one tonal card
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
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Fade",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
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
                }

                // Cohesive Voice Clean card
                EditsCustomSectionContainer {
                    EditsCustomToggleRow(
                        title = "Voice Clean & De-Echo",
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
                        showBottomDivider = false,
                        hapticsEnabled = hapticsEnabled,
                        testTag = "studio_noise_clean_switch"
                    )
                    AnimatedVisibility(visible = effectiveNoiseClean) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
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
                                label = "Strength",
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
                StudioAudioToneProSections(
                    clip = clip,
                    spec = spec,
                    effectiveNoiseClean = effectiveNoiseClean,
                    showOverlapAndTrim = showOverlapAndTrim,
                    onToggleOverlapAndTrim = { showOverlapAndTrim = !showOverlapAndTrim },
                    hapticsEnabled = hapticsEnabled,
                    onBeginEdit = onBeginEdit,
                    onUpdateAudioSpec = onUpdateAudioSpec,
                    onUpdateSpeed = onUpdateSpeed,
                    onTrimStartDeltaMs = onTrimStartDeltaMs,
                    onTrimEndDeltaMs = onTrimEndDeltaMs,
                    onSplitAtPlayhead = onSplitAtPlayhead,
                    onReplaceAudio = onReplaceAudio,
                    isEnvelopeEditMode = isEnvelopeEditMode,
                    onToggleEnvelopeEditMode = onToggleEnvelopeEditMode,
                    onApplyAutoDuckingEnvelope = onApplyAutoDuckingEnvelope,
                    onClearVolumeEnvelope = onClearVolumeEnvelope,
                    onOpenAudioMixerDrawer = onOpenAudioMixerDrawer,
                    onOpenFillerRemovalDrawer = onOpenFillerRemovalDrawer,
                    canExtractAudio = canExtractAudio,
                    onExtractAudioFromVideo = onExtractAudioFromVideo,
                    isAudioLinked = isAudioLinked,
                    canToggleAudioLink = canToggleAudioLink,
                    onRelinkOrDetachAudio = onRelinkOrDetachAudio,
                    onDetectBeats = onDetectBeats,
                    onSplitClipAtNextBeat = onSplitClipAtNextBeat
                )
            }
        }
    }
}

@Composable
private fun AudioClipWaveformStrip(
    clip: EditorClip,
    spec: AudioEnhancementSpec,
    clipDurUs: Long,
    playheadFraction: Float,
    displayBars: List<Float>
) {
    val waveColor = KimoDesign.colors.trackAudio
    val fadeLineColor = MaterialTheme.colorScheme.primary
    val playheadColor = MaterialTheme.colorScheme.secondary
    val kfColor = MaterialTheme.colorScheme.tertiary
    val volKeyframes = remember(clip.keyframes, clipDurUs) {
        clip.keyframes.filter { it.enabled && it.property == KeyframeProperty.VOLUME }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(horizontal = 8.dp, vertical = 5.dp)
            .testTag("audio_waveform_card")
    ) {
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
