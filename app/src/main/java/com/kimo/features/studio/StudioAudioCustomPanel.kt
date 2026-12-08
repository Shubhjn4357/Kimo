package com.kimo.features.studio

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kimo.core.model.AudioChannelMode
import com.kimo.core.model.AudioEnhancementSpec
import com.kimo.core.model.EditorClip
import com.kimo.core.model.KeyframeProperty
import com.kimo.core.model.VoiceCharacterPreset
import com.kimo.core.playback.StudioCompositionFactory
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.AudioIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.design.components.EditsUnderlineTabRow
import com.kimo.design.components.StudioBorderlessButton
import com.kimo.design.components.StudioExpressiveButtonGroup
import com.kimo.design.components.StudioOdometerText
import com.kimo.design.components.StudioSelectableChip
import com.kimo.design.components.StudioSettingSwitchRow
import com.kimo.design.components.StudioSlider
import com.kimo.design.components.StudioSurfaceCard
import com.kimo.design.components.StudioTactileRotaryDial
import com.kimo.design.tokens.KimoDesign
import com.kimo.design.tokens.KimoHaptics
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

private enum class AudioCustomTab(val label: String) {
    MIX_FADE("Mix"),
    EQ_FX("EQ & Space"),
    DYNAMICS_TRIM("Clean & Trim")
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
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Compact Clip Header + Interactive Waveform Envelope Card
        StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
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
                            "%.1fs • %d%% • %.2fx",
                            clipDurUs / 1_000_000.0,
                            (spec.volume * 100f).roundToInt(),
                            clip.speed
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StudioBorderlessButton(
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
                    StudioBorderlessButton(
                        text = "Reset",
                        leadingIcon = AppIcons.Reset,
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

                    val fadeInX = ((spec.fadeInUs.toFloat() / clipDurUs.toFloat()).coerceIn(0f, 0.5f) * size.width)
                    val fadeOutStartX = (1f - (spec.fadeOutUs.toFloat() / clipDurUs.toFloat()).coerceIn(0f, 0.5f)) * size.width
                    val envPath = Path().apply {
                        moveTo(0f, size.height)
                        lineTo(fadeInX, size.height * 0.14f)
                        lineTo(fadeOutStartX, size.height * 0.14f)
                        lineTo(size.width, size.height)
                    }
                    drawPath(envPath, color = fadeLineColor.copy(alpha = 0.72f), style = Stroke(width = 2.2f))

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

                    val px = playheadFraction * size.width
                    drawLine(
                        color = playheadColor,
                        start = Offset(px, 0f),
                        end = Offset(px, size.height),
                        strokeWidth = 2.5f
                    )
                }
            }
        }

        EditsUnderlineTabRow(
            items = AudioCustomTab.entries,
            selectedItem = activeTab,
            labelProvider = { it.label },
            onSelect = { activeTab = it },
            hapticsEnabled = hapticsEnabled,
            testTagPrefix = "audio_custom_tab"
        )

        when (activeTab) {
            AudioCustomTab.MIX_FADE -> {
                StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Volume",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            StudioOdometerText(
                                text = "(${(spec.volume * 100f).roundToInt()}%)",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Surface(
                            onClick = {
                                KimoHaptics.performPrimaryAction(view, hapticsEnabled)
                                onAddVolumeKeyframeAtPlayhead(spec.volume)
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.testTag("audio_custom_add_vol_keyframe")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = EditorIcons.KeyframeFilled,
                                    contentDescription = "Add Volume Keyframe",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "+ Keyframe",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }
                    StudioSlider(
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
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StudioSlider(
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
                        StudioSlider(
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

                    // Quick Symmetric Audio Crossfade Handles (0.0s – 1.5s)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Crossfade",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        listOf(0L to "Off", 300L to "0.3s", 600L to "0.6s", 1000L to "1.0s", 1500L to "1.5s").forEach { (ms, label) ->
                            val targetUs = ms * 1000L
                            val isSelected = spec.fadeInUs == targetUs && spec.fadeOutUs == targetUs
                            StudioSelectableChip(
                                label = label,
                                selected = isSelected,
                                onClick = {
                                    onBeginEdit()
                                    onUpdateAudioSpec(spec.copy(fadeInUs = targetUs, fadeOutUs = targetUs))
                                },
                                hapticsEnabled = hapticsEnabled,
                                testTag = "audio_crossfade_$ms"
                            )
                        }
                    }

                    // Human-language J-Cut / L-Cut Split Audio Overlap Handles
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("audio_jl_cut_section")
                    ) {
                        Text(
                            text = "Smooth Dialogue Overlap (J-Cut & L-Cut)",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            StudioSlider(
                                label = "Start Early (J-Cut)",
                                valueText = if (spec.jCutLeadMs == 0L) "Off" else String.format(Locale.US, "+%.1fs", spec.jCutLeadMs / 1000f),
                                value = (spec.jCutLeadMs / 1000f).coerceIn(0f, 3f),
                                onValueChange = { sec ->
                                    onUpdateAudioSpec(spec.copy(jCutLeadMs = (sec * 1000f).roundToInt().toLong()))
                                },
                                onValueChangeFinished = onBeginEdit,
                                valueRange = 0f..3f,
                                compact = true,
                                hapticsEnabled = hapticsEnabled,
                                modifier = Modifier.weight(1f),
                                testTag = "audio_jcut_slider"
                            )
                            StudioSlider(
                                label = "Carry Over (L-Cut)",
                                valueText = if (spec.lCutTrailMs == 0L) "Off" else String.format(Locale.US, "+%.1fs", spec.lCutTrailMs / 1000f),
                                value = (spec.lCutTrailMs / 1000f).coerceIn(0f, 3f),
                                onValueChange = { sec ->
                                    onUpdateAudioSpec(spec.copy(lCutTrailMs = (sec * 1000f).roundToInt().toLong()))
                                },
                                onValueChangeFinished = onBeginEdit,
                                valueRange = 0f..3f,
                                compact = true,
                                hapticsEnabled = hapticsEnabled,
                                modifier = Modifier.weight(1f),
                                testTag = "audio_lcut_slider"
                            )
                        }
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
                                val sel = spec.jCutLeadMs == jMs && spec.lCutTrailMs == lMs
                                StudioSelectableChip(
                                    label = label,
                                    selected = sel,
                                    onClick = {
                                        onBeginEdit()
                                        onUpdateAudioSpec(spec.copy(jCutLeadMs = jMs, lCutTrailMs = lMs))
                                    },
                                    hapticsEnabled = hapticsEnabled,
                                    testTag = "audio_jl_preset_$idx"
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StudioSlider(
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
                        StudioSlider(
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
                }

                StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    StudioSettingSwitchRow(
                        title = "Auto-Duck Music",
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
                    StudioSettingSwitchRow(
                        title = "Loop Clip",
                        leadingIcon = AppIcons.Refresh,
                        leadingIconTint = MaterialTheme.colorScheme.primary,
                        checked = spec.loopEnabled,
                        onCheckedChange = {
                            onBeginEdit()
                            onUpdateAudioSpec(spec.copy(loopEnabled = it))
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "audio_custom_loop_switch"
                    )
                }
            }

            AudioCustomTab.EQ_FX -> {
                val eqCurveColor = MaterialTheme.colorScheme.primary
                val eqGuideColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)

                StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "3-Band Equalizer",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    // Live 3-Band EQ Response Curve Visualizer
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val midY = size.height * 0.5f
                            drawLine(
                                color = eqGuideColor,
                                start = Offset(0f, midY),
                                end = Offset(size.width, midY),
                                strokeWidth = 1.5f
                            )
                            val lowY = (midY - (spec.eqLowDb / 12f) * (size.height * 0.42f)).coerceIn(4f, size.height - 4f)
                            val centerY = (midY - (spec.eqMidDb / 12f) * (size.height * 0.42f)).coerceIn(4f, size.height - 4f)
                            val highY = (midY - (spec.eqHighDb / 12f) * (size.height * 0.42f)).coerceIn(4f, size.height - 4f)

                            val curve = Path().apply {
                                moveTo(0f, lowY)
                                cubicTo(
                                    size.width * 0.25f, lowY,
                                    size.width * 0.35f, centerY,
                                    size.width * 0.5f, centerY
                                )
                                cubicTo(
                                    size.width * 0.65f, centerY,
                                    size.width * 0.75f, highY,
                                    size.width, highY
                                )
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
                                    listOf(eqCurveColor.copy(alpha = 0.24f), eqCurveColor.copy(alpha = 0.02f))
                                )
                            )
                            drawPath(
                                path = curve,
                                color = eqCurveColor,
                                style = Stroke(width = 3f, cap = StrokeCap.Round)
                            )
                            drawCircle(eqCurveColor, radius = 4.5f, center = Offset(size.width * 0.14f, lowY))
                            drawCircle(eqCurveColor, radius = 4.5f, center = Offset(size.width * 0.50f, centerY))
                            drawCircle(eqCurveColor, radius = 4.5f, center = Offset(size.width * 0.86f, highY))
                        }
                    }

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
                            StudioSlider(
                                label = "",
                                valueText = "",
                                value = spec.eqLowDb.coerceIn(-12f, 12f),
                                onValueChange = { onUpdateAudioSpec(spec.copy(eqLowDb = it)) },
                                valueRange = -12f..12f,
                                compact = true,
                                hapticsEnabled = hapticsEnabled,
                                testTag = "audio_custom_eq_low_slider"
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Mid ${spec.eqMidDb.roundToInt()}dB",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            StudioSlider(
                                label = "",
                                valueText = "",
                                value = spec.eqMidDb.coerceIn(-12f, 12f),
                                onValueChange = { onUpdateAudioSpec(spec.copy(eqMidDb = it)) },
                                valueRange = -12f..12f,
                                compact = true,
                                hapticsEnabled = hapticsEnabled,
                                testTag = "audio_custom_eq_mid_slider"
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "High ${spec.eqHighDb.roundToInt()}dB",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            StudioSlider(
                                label = "",
                                valueText = "",
                                value = spec.eqHighDb.coerceIn(-12f, 12f),
                                onValueChange = { onUpdateAudioSpec(spec.copy(eqHighDb = it)) },
                                valueRange = -12f..12f,
                                compact = true,
                                hapticsEnabled = hapticsEnabled,
                                testTag = "audio_custom_eq_high_slider"
                            )
                        }
                    }
                }

                StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    StudioTactileRotaryDial(
                        label = "Stereo Pan",
                        value = spec.pan.coerceIn(-1f, 1f),
                        valueRange = -1f..1f,
                        step = 0.05f,
                        majorEverySteps = 5,
                        valueFormatter = { v ->
                            val pct = (v * 100f).roundToInt()
                            when {
                                pct < -3 -> "L ${-pct}%"
                                pct > 3 -> "R ${pct}%"
                                else -> "Center"
                            }
                        },
                        onValueChange = { onUpdateAudioSpec(spec.copy(pan = it)) },
                        onValueChangeFinished = onBeginEdit,
                        hapticsEnabled = hapticsEnabled,
                        testTag = "audio_custom_pan_slider"
                    )

                    StudioSlider(
                        label = "Room Reverb",
                        valueText = "${(spec.reverbWetMix * 100f).roundToInt()}%",
                        value = spec.reverbWetMix.coerceIn(0f, 0.75f),
                        onValueChange = { onUpdateAudioSpec(spec.copy(reverbWetMix = it)) },
                        valueRange = 0f..0.75f,
                        compact = true,
                        hapticsEnabled = hapticsEnabled,
                        testTag = "audio_custom_reverb_slider"
                    )

                    Text(
                        text = "Channel Routing",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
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
                        text = "Voice Character",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        VoiceCharacterPreset.entries.forEach { preset ->
                            StudioSelectableChip(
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
                }
            }

            AudioCustomTab.DYNAMICS_TRIM -> {
                StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    StudioSettingSwitchRow(
                        title = "Noise Reduction",
                        leadingIcon = AudioIcons.Waveform,
                        leadingIconTint = KimoDesign.colors.trackAudio,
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
                            leadingIcon = AppIcons.Sparkle,
                            leadingIconTint = KimoDesign.colors.info,
                            checked = spec.deepFilterEnabled,
                            onCheckedChange = {
                                onBeginEdit()
                                onUpdateAudioSpec(spec.copy(deepFilterEnabled = it))
                            },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "audio_custom_deepfilter_switch"
                        )
                        StudioSlider(
                            label = "Noise Suppression",
                            valueText = "${(spec.suppressionStrength * 100f).roundToInt()}%",
                            value = spec.suppressionStrength.coerceIn(0f, 1f),
                            onValueChange = { onUpdateAudioSpec(spec.copy(suppressionStrength = it)) },
                            valueRange = 0f..1f,
                            compact = true,
                            hapticsEnabled = hapticsEnabled,
                            testTag = "audio_custom_suppression_slider"
                        )
                    }

                    StudioSlider(
                        label = "Dynamics Compressor",
                        valueText = "${(spec.compressionAmount * 100f).roundToInt()}%",
                        value = spec.compressionAmount.coerceIn(0f, 1f),
                        onValueChange = { onUpdateAudioSpec(spec.copy(compressionAmount = it)) },
                        valueRange = 0f..1f,
                        compact = true,
                        hapticsEnabled = hapticsEnabled,
                        testTag = "audio_custom_compressor_slider"
                    )

                    StudioSettingSwitchRow(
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
                }

                StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Trim & Clip Actions",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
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
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StudioBorderlessButton(
                            text = "Split at Playhead",
                            leadingIcon = EditorIcons.Split,
                            onClick = onSplitAtPlayhead,
                            hapticsEnabled = hapticsEnabled,
                            modifier = Modifier.weight(1f),
                            testTag = "audio_custom_split_button"
                        )
                        StudioBorderlessButton(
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
