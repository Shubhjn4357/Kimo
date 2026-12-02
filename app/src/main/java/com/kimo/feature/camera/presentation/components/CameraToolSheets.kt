package com.kimo.feature.camera.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kimo.core.audio.SoundLibraryCatalog
import com.kimo.core.audio.SoundLibraryItem
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.AudioIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.core.ui.icons.MediaIcons
import com.kimo.design.components.KimoLiveFilterTile
import com.kimo.design.components.cameraEffectToColorGradeSpec
import com.kimo.design.components.cameraFilterToColorGradeSpec
import com.kimo.feature.camera.domain.model.BuiltInTitleCards
import com.kimo.feature.camera.domain.model.CameraAudioMixMode
import com.kimo.feature.camera.domain.model.CameraEffectKind
import com.kimo.feature.camera.domain.model.CameraFilterCatalog
import com.kimo.feature.camera.domain.model.CameraFilterCategory
import com.kimo.feature.camera.domain.model.CameraMusicConfig
import com.kimo.feature.camera.domain.model.CameraSpeedMode
import com.kimo.feature.camera.domain.model.CameraTool
import com.kimo.feature.camera.domain.model.CameraUiState
import com.kimo.feature.camera.domain.model.GreenScreenConfig
import com.kimo.feature.camera.domain.model.GreenScreenKeyColor
import com.kimo.feature.camera.domain.model.RetouchConfig
import com.kimo.feature.camera.domain.model.TimerCountdownMode
import kotlin.math.roundToInt

/**
 * Contextual floating configuration card for the single currently active camera tool
 * (Music, Green Screen, Timer, Speed, Filters, Retouch, Effects).
 */
@Composable
fun CameraActiveToolSheet(
    state: CameraUiState,
    onDismiss: () -> Unit,
    onSelectSoundItem: (SoundLibraryItem) -> Unit,
    onImportMusic: () -> Unit,
    onToggleMusicPreview: () -> Unit,
    onUpdateMusic: ((CameraMusicConfig) -> CameraMusicConfig) -> Unit,
    onUpdateGreenScreen: ((GreenScreenConfig) -> GreenScreenConfig) -> Unit,
    onSetGreenScreenColor: (GreenScreenKeyColor) -> Unit,
    onPickGreenScreenImage: () -> Unit,
    onPickGreenScreenVideo: () -> Unit,
    onOpenAiModels: () -> Unit,
    onSetTimerMode: (TimerCountdownMode) -> Unit,
    onSetCustomTimerSec: (Int) -> Unit,
    onSetTimerAudioTick: (Boolean) -> Unit,
    onSetTimerHapticTick: (Boolean) -> Unit,
    onSetSpeedMode: (CameraSpeedMode) -> Unit,
    onSelectFilter: (String) -> Unit,
    onSetFilterIntensity: (Float) -> Unit,
    onToggleFavoriteFilter: (String) -> Unit,
    onResetFilter: () -> Unit,
    onUpdateRetouch: ((RetouchConfig) -> RetouchConfig) -> Unit,
    onResetRetouch: () -> Unit,
    onSelectEffect: (CameraEffectKind) -> Unit,
    onSetEffectIntensity: (Float) -> Unit,
    onResetEffect: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeTool = state.activeTool ?: return

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = Color(0xFF14161D).copy(alpha = 0.94f),
        tonalElevation = 6.dp,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .testTag("camera_tool_sheet_${activeTool.name.lowercase()}")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 310.dp)
                .verticalScroll(rememberScrollState())
                .padding(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = activeTool.label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )
                IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                    Icon(AppIcons.Close, contentDescription = "Close ${activeTool.label}", tint = Color.White, modifier = Modifier.size(18.dp))
                }
            }

            when (activeTool) {
                CameraTool.MUSIC -> MusicToolContent(
                    music = state.music,
                    onSelectSoundItem = onSelectSoundItem,
                    onImportMusic = onImportMusic,
                    onToggleMusicPreview = onToggleMusicPreview,
                    onUpdateMusic = onUpdateMusic
                )
                CameraTool.GREEN_SCREEN -> GreenScreenToolContent(
                    config = state.greenScreen,
                    segmentationInstalled = state.segmentationModelInstalled,
                    onUpdate = onUpdateGreenScreen,
                    onSetColor = onSetGreenScreenColor,
                    onPickImage = onPickGreenScreenImage,
                    onPickVideo = onPickGreenScreenVideo,
                    onOpenAiModels = onOpenAiModels
                )
                CameraTool.TIMER -> TimerToolContent(
                    state = state,
                    onSetMode = onSetTimerMode,
                    onSetCustomSec = onSetCustomTimerSec,
                    onSetAudioTick = onSetTimerAudioTick,
                    onSetHapticTick = onSetTimerHapticTick
                )
                CameraTool.SPEED -> SpeedToolContent(
                    current = state.speedMode,
                    onSelect = onSetSpeedMode
                )
                CameraTool.FILTERS -> FiltersToolContent(
                    activeId = state.activeFilterId,
                    intensity = state.filterIntensity,
                    favorites = state.favoriteFilterIds,
                    onSelect = onSelectFilter,
                    onIntensity = onSetFilterIntensity,
                    onToggleFavorite = onToggleFavoriteFilter,
                    onReset = onResetFilter
                )
                CameraTool.RETOUCH -> RetouchToolContent(
                    retouch = state.retouch,
                    onUpdate = onUpdateRetouch,
                    onReset = onResetRetouch
                )
                CameraTool.EFFECTS -> EffectsToolContent(
                    state = state,
                    onSelect = onSelectEffect,
                    onIntensity = onSetEffectIntensity,
                    onReset = onResetEffect,
                    onOpenAiModels = onOpenAiModels
                )
                CameraTool.TELEPROMPTER -> Unit
            }
        }
    }
}

@Composable
private fun MusicToolContent(
    music: CameraMusicConfig,
    onSelectSoundItem: (SoundLibraryItem) -> Unit,
    onImportMusic: () -> Unit,
    onToggleMusicPreview: () -> Unit,
    onUpdateMusic: ((CameraMusicConfig) -> CameraMusicConfig) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CameraCompactActionPill(
            label = "Import",
            icon = AudioIcons.AudioFile,
            onClick = onImportMusic,
            testTag = "camera_music_import_btn"
        )
        if (music.enabled && !music.localPath.isNullOrBlank()) {
            Button(onClick = onToggleMusicPreview, modifier = Modifier.testTag("camera_music_preview_btn")) {
                Icon(EditorIcons.Play, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Preview")
            }
            IconButton(onClick = { onUpdateMusic { it.copy(enabled = false, title = "", localPath = null) } }) {
                Icon(AppIcons.Delete, contentDescription = "Remove music", tint = Color(0xFFF87171))
            }
        }
    }

    // Built-in local offline catalog
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        SoundLibraryCatalog.builtInSounds.take(10).forEach { item ->
            FilterChip(
                selected = music.trackId == item.id && music.enabled,
                onClick = { onSelectSoundItem(item) },
                label = { Text(item.name, maxLines = 1) }
            )
        }
    }

    if (music.enabled) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            CameraAudioMixMode.entries.forEach { mode ->
                FilterChip(
                    selected = music.mixMode == mode,
                    onClick = { onUpdateMusic { it.copy(mixMode = mode) } },
                    label = { Text(mode.label) }
                )
            }
        }

        DarkSlider("Music Volume", "${(music.volume * 100).roundToInt()}%", music.volume, 0f..1.2f) { v ->
            onUpdateMusic { it.copy(volume = v) }
        }
        val maxTrim = music.durationMs.coerceAtLeast(2_000L).toFloat()
        DarkSlider("Trim Start", "${music.trimStartMs / 1000}s", music.trimStartMs.toFloat(), 0f..(maxTrim * 0.8f)) { v ->
            onUpdateMusic { it.copy(trimStartMs = v.toLong(), trimEndMs = it.trimEndMs.coerceAtLeast(v.toLong() + 1000L)) }
        }
        DarkSlider("Fade In / Out", "${music.fadeInMs}ms", music.fadeInMs.toFloat(), 0f..3000f) { v ->
            onUpdateMusic { it.copy(fadeInMs = v.toLong(), fadeOutMs = v.toLong()) }
        }
        DarkToggle("Loop soundtrack", music.loop) { v -> onUpdateMusic { it.copy(loop = v) } }
        DarkToggle("Preserve separate audio track for Editor", music.preserveSeparateAudioTrack) { v ->
            onUpdateMusic { it.copy(preserveSeparateAudioTrack = v) }
        }
    }
}

@Composable
private fun GreenScreenToolContent(
    config: GreenScreenConfig,
    segmentationInstalled: Boolean,
    onUpdate: ((GreenScreenConfig) -> GreenScreenConfig) -> Unit,
    onSetColor: (GreenScreenKeyColor) -> Unit,
    onPickImage: () -> Unit,
    onPickVideo: () -> Unit,
    onOpenAiModels: () -> Unit
) {
    DarkToggle("Enable GPU Green Screen (applied to final recording)", config.enabled) { v ->
        onUpdate { it.copy(enabled = v) }
    }

    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        GreenScreenKeyColor.entries.forEach { color ->
            val selected = config.keyColor == color
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(Color(color.swatchHex))
                    .border(if (selected) 2.5.dp else 1.dp, Color.White, CircleShape)
                    .clickable { onSetColor(color) }
                    .testTag("camera_gs_color_${color.name.lowercase()}")
            )
        }
        Text(config.keyColor.label, style = MaterialTheme.typography.labelMedium, color = Color.White)
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CameraCompactActionPill(
            label = "Photo BG",
            icon = MediaIcons.Image,
            onClick = onPickImage,
            testTag = "camera_gs_pick_image"
        )
        CameraCompactActionPill(
            label = "Video BG",
            icon = MediaIcons.Video,
            onClick = onPickVideo,
            testTag = "camera_gs_pick_video"
        )
    }

    DarkSlider("Chroma Threshold", "${(config.threshold * 100).roundToInt()}%", config.threshold, 0.05f..0.85f) { v ->
        onUpdate { it.copy(threshold = v, enabled = true) }
    }
    DarkSlider("Edge Softness", "${(config.edgeSoftness * 100).roundToInt()}%", config.edgeSoftness, 0.01f..0.45f) { v ->
        onUpdate { it.copy(edgeSoftness = v) }
    }
    DarkSlider("Spill Suppression", "${(config.spillSuppression * 100).roundToInt()}%", config.spillSuppression, 0f..1f) { v ->
        onUpdate { it.copy(spillSuppression = v) }
    }
    DarkSlider("Background Scale", String.format("%.2fx", config.backgroundScale), config.backgroundScale, 0.5f..2.5f) { v ->
        onUpdate { it.copy(backgroundScale = v) }
    }
    DarkSlider("BG Position X", String.format("%+.2f", config.backgroundOffsetX), config.backgroundOffsetX, -0.5f..0.5f) { v ->
        onUpdate { it.copy(backgroundOffsetX = v) }
    }
    DarkSlider("BG Position Y", String.format("%+.2f", config.backgroundOffsetY), config.backgroundOffsetY, -0.5f..0.5f) { v ->
        onUpdate { it.copy(backgroundOffsetY = v) }
    }

    if (segmentationInstalled) {
        DarkToggle("Offline Cutout", config.useOfflinePersonSegmentation) { v ->
            onUpdate { it.copy(useOfflinePersonSegmentation = v, enabled = true) }
        }
    } else {
        CameraCompactActionPill(
            label = "Get Cutout",
            icon = MediaIcons.Download,
            onClick = onOpenAiModels,
            testTag = "camera_gs_download_seg"
        )
    }
}

@Composable
private fun TimerToolContent(
    state: CameraUiState,
    onSetMode: (TimerCountdownMode) -> Unit,
    onSetCustomSec: (Int) -> Unit,
    onSetAudioTick: (Boolean) -> Unit,
    onSetHapticTick: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        TimerCountdownMode.entries.forEach { mode ->
            FilterChip(
                selected = state.timerMode == mode,
                onClick = { onSetMode(mode) },
                label = { Text(if (mode == TimerCountdownMode.CUSTOM) "${state.customTimerSeconds}s" else mode.label) },
                modifier = Modifier.testTag("camera_timer_${mode.name.lowercase()}")
            )
        }
    }
    if (state.timerMode == TimerCountdownMode.CUSTOM) {
        DarkSlider("Custom Countdown", "${state.customTimerSeconds}s", state.customTimerSeconds.toFloat(), 1f..30f) {
            onSetCustomSec(it.roundToInt())
        }
    }
    DarkToggle("Audio countdown tone", state.timerAudioTickEnabled, onSetAudioTick)
    DarkToggle("Haptic countdown pulse", state.timerHapticTickEnabled, onSetHapticTick)
}

@Composable
private fun SpeedToolContent(
    current: CameraSpeedMode,
    onSelect: (CameraSpeedMode) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        CameraSpeedMode.entries.forEach { mode ->
            FilterChip(
                selected = current == mode,
                onClick = { onSelect(mode) },
                label = { Text(mode.label) },
                modifier = Modifier.testTag("camera_speed_${mode.name.lowercase()}")
            )
        }
    }
    Text(
        text = current.captureNote,
        style = MaterialTheme.typography.bodySmall,
        color = Color.White.copy(alpha = 0.78f)
    )
}

@Composable
private fun FiltersToolContent(
    activeId: String,
    intensity: Float,
    favorites: Set<String>,
    onSelect: (String) -> Unit,
    onIntensity: (Float) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onReset: () -> Unit
) {
    var selectedCategory by remember { mutableStateOf<CameraFilterCategory?>(null) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        FilterChip(
            selected = selectedCategory == null,
            onClick = { selectedCategory = null },
            label = { Text("All", fontSize = 11.sp) }
        )
        CameraFilterCategory.entries.forEach { cat ->
            FilterChip(
                selected = selectedCategory == cat,
                onClick = { selectedCategory = cat },
                label = { Text(cat.label, fontSize = 11.sp) }
            )
        }
    }

    val visible = remember(selectedCategory) {
        if (selectedCategory == null) CameraFilterCatalog.presets
        else CameraFilterCatalog.presets.filter { it.category == selectedCategory || it.id == CameraFilterCatalog.NONE.id }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        visible.forEach { preset ->
            val selected = preset.id == activeId
            val isFav = preset.id in favorites
            val tileGrade = remember(preset.id, selected, intensity) {
                cameraFilterToColorGradeSpec(
                    preset = preset,
                    intensity = if (selected) intensity else 1f
                )
            }
            KimoLiveFilterTile(
                label = preset.name,
                gradeSpec = tileGrade,
                selected = selected,
                showFavoriteButton = preset.id != CameraFilterCatalog.NONE.id,
                isFavorite = isFav,
                onToggleFavorite = { onToggleFavorite(preset.id) },
                accentHintColor = Color(preset.previewSwatchHex),
                darkChrome = true,
                tileWidth = 76.dp,
                previewHeight = 56.dp,
                onClick = { onSelect(preset.id) },
                testTag = "camera_filter_${preset.id}"
            )
        }
    }

    if (activeId != CameraFilterCatalog.NONE.id) {
        DarkSlider("Intensity", "${(intensity * 100).roundToInt()}%", intensity, 0f..1f, onIntensity)
        CameraCompactActionPill(
            label = "Reset",
            icon = AppIcons.Reset,
            onClick = onReset,
            testTag = "camera_filter_reset"
        )
    }
}

@Composable
private fun RetouchToolContent(
    retouch: RetouchConfig,
    onUpdate: ((RetouchConfig) -> RetouchConfig) -> Unit,
    onReset: () -> Unit
) {
    DarkToggle("GPU Retouch", retouch.enabled) { v -> onUpdate { it.copy(enabled = v) } }
    DarkSlider("Smooth", "${(retouch.skinSmoothing * 100).roundToInt()}%", retouch.skinSmoothing, 0f..1f) { v ->
        onUpdate { it.copy(enabled = true, skinSmoothing = v) }
    }
    DarkSlider("Brightness", String.format("%+.0f%%", retouch.brightness * 100), retouch.brightness, -0.35f..0.35f) { v ->
        onUpdate { it.copy(enabled = true, brightness = v) }
    }
    DarkSlider("Exposure", String.format("%+.0f%%", retouch.exposure * 100), retouch.exposure, -0.35f..0.35f) { v ->
        onUpdate { it.copy(enabled = true, exposure = v) }
    }
    DarkSlider("Contrast", String.format("%+.0f%%", retouch.contrast * 100), retouch.contrast, -0.30f..0.30f) { v ->
        onUpdate { it.copy(enabled = true, contrast = v) }
    }
    DarkSlider("Balance", String.format("%+.0f%%", retouch.colorBalance * 100), retouch.colorBalance, -0.40f..0.40f) { v ->
        onUpdate { it.copy(enabled = true, colorBalance = v) }
    }
    CameraCompactActionPill(
        label = "Reset",
        icon = AppIcons.Reset,
        onClick = onReset,
        testTag = "camera_retouch_reset"
    )
}

@Composable
private fun EffectsToolContent(
    state: CameraUiState,
    onSelect: (CameraEffectKind) -> Unit,
    onIntensity: (Float) -> Unit,
    onReset: () -> Unit,
    onOpenAiModels: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        CameraEffectKind.entries.forEach { kind ->
            val unavailableAi = kind.requiresOptionalModel && !state.segmentationModelInstalled
            val selected = state.activeEffect.kind == kind && (kind == CameraEffectKind.NONE || state.activeEffect.enabled)
            val gradeSpec = remember(kind, selected, state.activeEffect.intensity) {
                cameraEffectToColorGradeSpec(
                    kind = kind,
                    intensity = if (selected) state.activeEffect.intensity else 0.7f
                )
            }
            KimoLiveFilterTile(
                label = if (unavailableAi) "Get Blur" else kind.label,
                gradeSpec = gradeSpec,
                selected = selected,
                blurRadius = if (kind == CameraEffectKind.BG_BLUR) 2.5.dp else 0.dp,
                grainAmount = if (kind == CameraEffectKind.SUBTLE_GRAIN) 0.55f else 0f,
                darkChrome = true,
                tileWidth = 82.dp,
                previewHeight = 56.dp,
                onClick = {
                    if (unavailableAi) onOpenAiModels() else onSelect(kind)
                },
                testTag = "camera_effect_${kind.name.lowercase()}"
            )
        }
    }
    if (state.activeEffect.enabled && state.activeEffect.kind != CameraEffectKind.NONE) {
        DarkSlider(
            label = "Intensity",
            valueText = "${(state.activeEffect.intensity * 100).roundToInt()}%",
            value = state.activeEffect.intensity,
            range = 0f..1f,
            onChange = onIntensity
        )
        CameraCompactActionPill(
            label = "Reset",
            icon = AppIcons.Reset,
            onClick = onReset,
            testTag = "camera_effect_reset"
        )
    }

    Text(
        text = "Openers",
        style = MaterialTheme.typography.labelSmall,
        color = Color.White.copy(alpha = 0.72f),
        maxLines = 1,
        softWrap = false
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        BuiltInTitleCards.cards.forEach { card ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(card.backgroundHex),
                border = BorderStroke(1.dp, Color(card.accentHex).copy(alpha = 0.65f)),
                modifier = Modifier.width(106.dp)
            ) {
                Column(modifier = Modifier.padding(8.dp)) {
                    Text(
                        text = card.title,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = card.animationLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = Color(card.accentHex),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@Composable
private fun CameraCompactActionPill(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = Color.White.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
        modifier = Modifier.testTag(testTag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
        ) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun DarkSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.85f))
            Text(valueText, style = MaterialTheme.typography.labelSmall, color = Color.White, fontWeight = FontWeight.SemiBold)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            modifier = Modifier.height(28.dp)
        )
    }
}

@Composable
private fun DarkToggle(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.9f), modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
