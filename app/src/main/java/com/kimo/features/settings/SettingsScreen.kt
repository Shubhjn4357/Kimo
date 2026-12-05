package com.kimo.features.settings

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kimo.R
import com.kimo.core.database.AccentPalette
import com.kimo.core.database.AppSettings
import com.kimo.core.database.ThemeMode
import com.kimo.core.model.AspectRatioPreset
import com.kimo.core.model.ExportResolution
import com.kimo.core.model.NoiseCleanPreset
import com.kimo.core.ui.icons.AppIcons
import com.kimo.design.components.KimoColorPickerSheet
import com.kimo.design.components.KimoCustomColorTriggerDot
import com.kimo.design.components.KimoRulerSlider
import com.kimo.design.components.StudioBorderlessButton
import com.kimo.design.components.StudioExpressiveButtonGroup
import com.kimo.design.components.StudioSelectableChip
import com.kimo.design.components.StudioSettingSwitchRow
import com.kimo.design.components.StudioSlider
import com.kimo.design.components.StudioSurfaceCard
import com.kimo.design.tokens.KimoPalette
import com.kimo.design.tokens.KimoSpacing
import kotlin.math.roundToInt

private data class AccentSwatchOption(
    val label: String,
    val argb: Long
)

private val SettingsAccentSwatches = listOf(
    AccentSwatchOption("Ice Cyan", 0xFFBCE3FAL),
    AccentSwatchOption("Mint", 0xFFA8F0D8L),
    AccentSwatchOption("Lavender", 0xFFB8B5FFL),
    AccentSwatchOption("Studio Amber", 0xFFF6C667L),
    AccentSwatchOption("Coral", 0xFFFF7A85L),
    AccentSwatchOption("Hardware Red", 0xFFD71921L),
    AccentSwatchOption("Cobalt", 0xFF3E8EDEL)
)

@Composable
private fun CollapsibleSettingsCard(
    title: String,
    summary: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    testTag: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .clickable(onClick = onToggle)
                    .testTag(testTag),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = if (expanded) AppIcons.ExpandLess else AppIcons.ChevronRight,
                    contentDescription = if (expanded) "Collapse $title" else "Expand $title",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = KimoSpacing.sm)
                ) {
                    content()
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(
    settings: AppSettings,
    onThemeModeChange: (ThemeMode) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onAccentPaletteChange: (AccentPalette) -> Unit,
    onCustomAccentChange: (Long?) -> Unit = {},
    selectedAsrModelLabel: String? = null,
    selectedVisionModelLabel: String? = null,
    onChooseAsrModel: () -> Unit = {},
    onClearAsrModel: () -> Unit = {},
    onChooseVisionModel: () -> Unit = {},
    onClearVisionModel: () -> Unit = {},
    onDefaultAspectChange: (AspectRatioPreset) -> Unit,
    onDefaultResolutionChange: (ExportResolution) -> Unit,
    onDefaultFpsChange: (Int) -> Unit,
    onDefaultNoiseCleanChange: (Boolean) -> Unit,
    onDefaultNoisePresetChange: (NoiseCleanPreset) -> Unit,
    onTimelineSnapChange: (Boolean) -> Unit,
    onHapticsChange: (Boolean) -> Unit,
    onReducedMotionChange: (Boolean) -> Unit,
    onWifiOnlyChange: (Boolean) -> Unit,
    onInferenceThreadsChange: (Int) -> Unit,
    onCameraSoundsChange: (Boolean) -> Unit = {},
    onCameraZoomSoundChange: (Boolean) -> Unit = {},
    onCameraShutterSoundChange: (Boolean) -> Unit = {},
    onCameraRecordSoundChange: (Boolean) -> Unit = {},
    onCameraCountdownSoundChange: (Boolean) -> Unit = {},
    cacheUsageMb: Long = 0L,
    onCacheLimitChange: (Int) -> Unit = {},
    onClearTemporaryCache: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var expandAppearance by rememberSaveable { mutableStateOf(true) }
    var expandModels by rememberSaveable { mutableStateOf(true) }
    var expandEditor by rememberSaveable { mutableStateOf(false) }
    var expandCameraSounds by rememberSaveable { mutableStateOf(false) }
    var expandAudio by rememberSaveable { mutableStateOf(false) }
    var expandPrivacy by rememberSaveable { mutableStateOf(false) }
    var showAdvancedPerformance by remember { mutableStateOf(false) }
    var showAccentColorPicker by remember { mutableStateOf(false) }

    val activeAccentSummary = when {
        settings.dynamicColorEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> "Wallpaper Dynamic"
        settings.customAccentArgb != null -> {
            SettingsAccentSwatches.firstOrNull { it.argb == settings.customAccentArgb }?.label ?: "Custom Tint"
        }
        else -> settings.accentPalette.label
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = KimoSpacing.md, vertical = KimoSpacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )

            // Appearance & Theme (Single ThemeMode group + Wallpaper toggle + Compact Accent Swatch Strip)
            CollapsibleSettingsCard(
                title = stringResource(R.string.settings_section_theme),
                summary = "${settings.themeMode.label} • $activeAccentSummary",
                expanded = expandAppearance,
                onToggle = { expandAppearance = !expandAppearance },
                testTag = "settings_section_appearance_toggle"
            ) {
                StudioExpressiveButtonGroup(
                    items = ThemeMode.entries,
                    selectedItem = settings.themeMode,
                    labelFor = { it.label },
                    onSelect = onThemeModeChange,
                    hapticsEnabled = settings.hapticsEnabled,
                    testTagPrefix = "settings_theme"
                )
                Spacer(modifier = Modifier.height(KimoSpacing.sm))
                StudioSettingSwitchRow(
                    title = "Match phone wallpaper colors",
                    subtitle = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        "Use colors from your device theme automatically"
                    } else {
                        "Available on Android 12 or newer"
                    },
                    checked = settings.dynamicColorEnabled,
                    enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
                    hapticsEnabled = settings.hapticsEnabled,
                    onCheckedChange = onDynamicColorChange,
                    testTag = "settings_dynamic_color_switch"
                )
                Spacer(modifier = Modifier.height(KimoSpacing.xs))
                Text(
                    text = "Studio Accent Tint",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(KimoSpacing.xs))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val isAutoSelected = settings.customAccentArgb == null
                    StudioSelectableChip(
                        label = "Auto",
                        selected = isAutoSelected,
                        onClick = {
                            onCustomAccentChange(null)
                            onAccentPaletteChange(AccentPalette.ICE_MINT)
                        },
                        hapticsEnabled = settings.hapticsEnabled,
                        testTag = "settings_accent_auto"
                    )
                    val isCustomAccent = settings.customAccentArgb != null &&
                        SettingsAccentSwatches.none { it.argb == settings.customAccentArgb }
                    KimoCustomColorTriggerDot(
                        size = 38.dp,
                        customHex = if (isCustomAccent) settings.customAccentArgb else null,
                        darkChrome = false,
                        testTag = "settings_accent_custom_picker",
                        onClick = { showAccentColorPicker = true }
                    )
                    SettingsAccentSwatches.forEach { swatch ->
                        val selected = settings.customAccentArgb == swatch.argb
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color(swatch.argb))
                                .border(
                                    width = if (selected) 3.dp else 1.5.dp,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.onSurface
                                    } else {
                                        MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                                    },
                                    shape = CircleShape
                                )
                                .clickable(role = Role.Button) {
                                    onDynamicColorChange(false)
                                    onCustomAccentChange(swatch.argb)
                                }
                                .semantics {
                                    contentDescription = "Select ${swatch.label} accent color"
                                }
                                .testTag("settings_accent_swatch_${swatch.label.lowercase().replace(" ", "_")}"),
                            contentAlignment = Alignment.Center
                        ) {
                            if (selected) {
                                Icon(
                                    imageVector = AppIcons.Check,
                                    contentDescription = "${swatch.label} selected",
                                    tint = KimoPalette.OnAccentDark,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
                if (showAccentColorPicker) {
                    KimoColorPickerSheet(
                        title = "Studio Accent Color",
                        initialHex = settings.customAccentArgb ?: SettingsAccentSwatches.first().argb,
                        presets = SettingsAccentSwatches.map { it.argb },
                        darkChrome = false,
                        hapticsEnabled = settings.hapticsEnabled,
                        onConfirm = { picked ->
                            onDynamicColorChange(false)
                            onCustomAccentChange(picked)
                            showAccentColorPicker = false
                        },
                        onDismiss = { showAccentColorPicker = false }
                    )
                }
            }

            // AI Models (Zero Default)
            CollapsibleSettingsCard(
                title = "AI Models (On-Demand)",
                summary = "Speech: ${selectedAsrModelLabel ?: "None"} • Vision: ${selectedVisionModelLabel ?: "None"}",
                expanded = expandModels,
                onToggle = { expandModels = !expandModels },
                testTag = "settings_section_models_toggle"
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SettingsModelSlotRow(
                        title = "Speech Recognition",
                        selectedLabel = selectedAsrModelLabel,
                        placeholder = "None selected — choose Oriserve Hinglish, Whisper, or Indic",
                        onChoose = onChooseAsrModel,
                        onClear = onClearAsrModel,
                        hapticsEnabled = settings.hapticsEnabled,
                        chooseTag = "settings_choose_asr_model",
                        clearTag = "settings_clear_asr_model"
                    )
                    SettingsModelSlotRow(
                        title = "Camera & Vision Effects",
                        selectedLabel = selectedVisionModelLabel,
                        placeholder = "None selected — choose Camera Segmentation / Vision pack",
                        onChoose = onChooseVisionModel,
                        onClear = onClearVisionModel,
                        hapticsEnabled = settings.hapticsEnabled,
                        chooseTag = "settings_choose_vision_model",
                        clearTag = "settings_clear_vision_model"
                    )
                }
            }

            // Editor Defaults
            CollapsibleSettingsCard(
                title = stringResource(R.string.settings_section_editor),
                summary = "${settings.defaultAspectRatio.label} • ${settings.defaultResolution.label} • ${settings.defaultFps}fps",
                expanded = expandEditor,
                onToggle = { expandEditor = !expandEditor },
                testTag = "settings_section_editor_toggle"
            ) {
                Text("Default Aspect Ratio", style = MaterialTheme.typography.labelMedium)
                Spacer(modifier = Modifier.height(KimoSpacing.xs))
                StudioExpressiveButtonGroup(
                    items = AspectRatioPreset.entries.filter { it != AspectRatioPreset.CUSTOM },
                    selectedItem = settings.defaultAspectRatio,
                    labelFor = { it.label },
                    onSelect = onDefaultAspectChange,
                    hapticsEnabled = settings.hapticsEnabled,
                    testTagPrefix = "settings_aspect"
                )
                Spacer(modifier = Modifier.height(KimoSpacing.sm))
                Text("Default Resolution & Frame Rate", style = MaterialTheme.typography.labelMedium)
                Spacer(modifier = Modifier.height(KimoSpacing.xs))
                StudioExpressiveButtonGroup(
                    items = ExportResolution.entries,
                    selectedItem = settings.defaultResolution,
                    labelFor = { it.label },
                    onSelect = onDefaultResolutionChange,
                    hapticsEnabled = settings.hapticsEnabled,
                    testTagPrefix = "settings_res"
                )
                Spacer(modifier = Modifier.height(KimoSpacing.xs))
                StudioExpressiveButtonGroup(
                    items = listOf(24, 30, 60),
                    selectedItem = settings.defaultFps,
                    labelFor = { "${it}fps" },
                    onSelect = onDefaultFpsChange,
                    hapticsEnabled = settings.hapticsEnabled,
                    testTagPrefix = "settings_fps"
                )
                Spacer(modifier = Modifier.height(KimoSpacing.sm))
                StudioSettingSwitchRow(
                    title = "Snap clips while dragging",
                    subtitle = "Line up clips neatly with the playhead and edges",
                    checked = settings.timelineSnapEnabled,
                    hapticsEnabled = settings.hapticsEnabled,
                    onCheckedChange = onTimelineSnapChange,
                    testTag = "settings_snap_switch"
                )
                StudioSettingSwitchRow(
                    title = "Vibration feedback",
                    subtitle = "Light tap feel when snapping or toggling tools",
                    checked = settings.hapticsEnabled,
                    hapticsEnabled = settings.hapticsEnabled,
                    onCheckedChange = onHapticsChange,
                    testTag = "settings_haptics_switch"
                )
                StudioSettingSwitchRow(
                    title = "Simpler animations",
                    subtitle = "Use gentler transitions across menus and drawers",
                    checked = settings.reducedMotion,
                    hapticsEnabled = settings.hapticsEnabled,
                    onCheckedChange = onReducedMotionChange,
                    testTag = "settings_reduced_motion_switch"
                )
            }

            // Camera Sounds (master + per-effect switches)
            CollapsibleSettingsCard(
                title = "Camera Sounds",
                summary = if (settings.cameraSoundsEnabled) "Sounds On" else "Muted",
                expanded = expandCameraSounds,
                onToggle = { expandCameraSounds = !expandCameraSounds },
                testTag = "settings_section_camera_sounds_toggle"
            ) {
                StudioSettingSwitchRow(
                    title = "Camera Sounds",
                    subtitle = "Mechanical shutter, zoom ticks, and record tones",
                    checked = settings.cameraSoundsEnabled,
                    hapticsEnabled = settings.hapticsEnabled,
                    onCheckedChange = onCameraSoundsChange,
                    testTag = "settings_camera_sounds_master_switch"
                )
                StudioSettingSwitchRow(
                    title = "Zoom Ticks",
                    subtitle = "Subtle tick-tick when zooming",
                    checked = settings.cameraZoomSoundEnabled,
                    enabled = settings.cameraSoundsEnabled,
                    hapticsEnabled = settings.hapticsEnabled,
                    onCheckedChange = onCameraZoomSoundChange,
                    testTag = "settings_camera_zoom_sound_switch"
                )
                StudioSettingSwitchRow(
                    title = "Shutter Click",
                    subtitle = "Classic DSLR sound on photo capture",
                    checked = settings.cameraShutterSoundEnabled,
                    enabled = settings.cameraSoundsEnabled,
                    hapticsEnabled = settings.hapticsEnabled,
                    onCheckedChange = onCameraShutterSoundChange,
                    testTag = "settings_camera_shutter_sound_switch"
                )
                StudioSettingSwitchRow(
                    title = "Record Clicks",
                    subtitle = "Start and stop chimes on video capture",
                    checked = settings.cameraRecordSoundEnabled,
                    enabled = settings.cameraSoundsEnabled,
                    hapticsEnabled = settings.hapticsEnabled,
                    onCheckedChange = onCameraRecordSoundChange,
                    testTag = "settings_camera_record_sound_switch"
                )
                StudioSettingSwitchRow(
                    title = "Timer Beeps",
                    subtitle = "Countdown chime before recording",
                    checked = settings.cameraCountdownSoundEnabled,
                    enabled = settings.cameraSoundsEnabled,
                    hapticsEnabled = settings.hapticsEnabled,
                    onCheckedChange = onCameraCountdownSoundChange,
                    testTag = "settings_camera_countdown_sound_switch"
                )
            }

            // Auto Noise Clean & Audio
            CollapsibleSettingsCard(
                title = stringResource(R.string.settings_section_audio),
                summary = if (settings.defaultNoiseCleanEnabled) "Auto-Clean On • ${settings.defaultNoiseCleanPreset.label}" else "Auto-Clean Off",
                expanded = expandAudio,
                onToggle = { expandAudio = !expandAudio },
                testTag = "settings_section_audio_toggle"
            ) {
                StudioSettingSwitchRow(
                    title = "Clean background noise automatically",
                    subtitle = "Reduce background chatter, wind, and echo on new projects",
                    checked = settings.defaultNoiseCleanEnabled,
                    hapticsEnabled = settings.hapticsEnabled,
                    onCheckedChange = onDefaultNoiseCleanChange,
                    testTag = "settings_noise_clean_switch"
                )
                Spacer(modifier = Modifier.height(KimoSpacing.xs))
                StudioExpressiveButtonGroup(
                    items = NoiseCleanPreset.entries,
                    selectedItem = settings.defaultNoiseCleanPreset,
                    labelFor = { it.label },
                    onSelect = onDefaultNoisePresetChange,
                    hapticsEnabled = settings.hapticsEnabled,
                    testTagPrefix = "settings_noise_preset"
                )
            }

            // Offline AI & Privacy
            CollapsibleSettingsCard(
                title = stringResource(R.string.settings_section_ai),
                summary = "${if (settings.wifiOnlyDownloads) "Wi-Fi only" else "Any network"} • ${cacheUsageMb} MB cache",
                expanded = expandPrivacy,
                onToggle = { expandPrivacy = !expandPrivacy },
                testTag = "settings_section_privacy_toggle"
            ) {
                StudioSettingSwitchRow(
                    title = "Download packs on Wi-Fi only",
                    subtitle = "Avoid mobile data when downloading offline packs",
                    checked = settings.wifiOnlyDownloads,
                    hapticsEnabled = settings.hapticsEnabled,
                    onCheckedChange = onWifiOnlyChange,
                    testTag = "settings_wifi_only_switch"
                )
                Spacer(modifier = Modifier.height(KimoSpacing.xs))
                StudioBorderlessButton(
                    text = if (showAdvancedPerformance) "Hide advanced performance" else "Advanced performance",
                    leadingIcon = if (showAdvancedPerformance) AppIcons.ExpandLess else AppIcons.ExpandMore,
                    onClick = { showAdvancedPerformance = !showAdvancedPerformance },
                    hapticsEnabled = settings.hapticsEnabled,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "settings_advanced_toggle"
                )
                AnimatedVisibility(visible = showAdvancedPerformance) {
                    Column(
                        modifier = Modifier.padding(top = KimoSpacing.xs),
                        verticalArrangement = Arrangement.spacedBy(KimoSpacing.xs)
                    ) {
                        StudioSlider(
                            label = "Processing speed",
                            valueText = "${settings.inferenceThreads} CPU cores",
                            value = settings.inferenceThreads.toFloat(),
                            onValueChange = { onInferenceThreadsChange(it.roundToInt().coerceIn(1, 4)) },
                            valueRange = 1f..4f,
                            hapticsEnabled = settings.hapticsEnabled,
                            testTag = "settings_threads_slider"
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Temporary cache limit",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${settings.cacheLimitMb} MB (${cacheUsageMb} MB used)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        KimoRulerSlider(
                            value = settings.cacheLimitMb.toFloat(),
                            onValueChange = { onCacheLimitChange(((it.roundToInt() / 64) * 64).coerceIn(128, 2048)) },
                            valueRange = 128f..2048f,
                            step = 64f,
                            hapticsEnabled = settings.hapticsEnabled,
                            testTag = "settings_cache_limit_slider"
                        )
                        StudioBorderlessButton(
                            text = "Clear Temporary Cache (Keeps Your Videos Safe)",
                            onClick = onClearTemporaryCache,
                            hapticsEnabled = settings.hapticsEnabled,
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "settings_clear_cache_button"
                        )
                    }
                }
                Spacer(modifier = Modifier.height(KimoSpacing.xs))
                Text(
                    text = "Your videos, captions, and downloaded packs stay privately on your phone.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(104.dp))
        }
    }
}

@Composable
private fun SettingsModelSlotRow(
    title: String,
    selectedLabel: String?,
    placeholder: String,
    onChoose: () -> Unit,
    onClear: () -> Unit,
    hapticsEnabled: Boolean,
    chooseTag: String,
    clearTag: String
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onChoose)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = selectedLabel ?: "None (ask per task)",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (selectedLabel != null) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (selectedLabel != null) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (selectedLabel != null) {
                    StudioSelectableChip(
                        label = "Clear",
                        selected = false,
                        onClick = onClear,
                        hapticsEnabled = hapticsEnabled,
                        testTag = clearTag
                    )
                }
                StudioSelectableChip(
                    label = if (selectedLabel != null) "Change" else "Choose",
                    selected = true,
                    onClick = onChoose,
                    hapticsEnabled = hapticsEnabled,
                    testTag = chooseTag
                )
            }
        }
    }
}
