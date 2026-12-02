package com.kimo.features.settings
import com.kimo.core.ui.icons.AppIcons

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kimo.R
import com.kimo.core.database.AccentPalette
import com.kimo.core.database.AppSettings
import com.kimo.core.database.ThemeMode
import com.kimo.core.model.AspectRatioPreset
import com.kimo.core.model.ExportResolution
import com.kimo.core.model.NoiseCleanPreset
import com.kimo.design.components.StudioBorderlessButton
import com.kimo.design.components.StudioExpressiveButtonGroup
import com.kimo.design.components.StudioSettingSwitchRow
import com.kimo.design.components.StudioSlider
import com.kimo.design.components.StudioSurfaceCard
import com.kimo.design.tokens.KimoSpacing

@Composable
private fun CollapsibleSettingsCard(
    title: String,
    summary: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    testTag: String,
    content: @Composable () -> Unit
) {
    StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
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
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = if (expanded) AppIcons.ExpandLess else AppIcons.ExpandMore,
                contentDescription = if (expanded) "Collapse $title" else "Expand $title",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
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

@Composable
fun SettingsScreen(
    settings: AppSettings,
    onThemeModeChange: (ThemeMode) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onAccentPaletteChange: (AccentPalette) -> Unit,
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
    var expandEditor by rememberSaveable { mutableStateOf(false) }
    var expandCameraSounds by rememberSaveable { mutableStateOf(true) }
    var expandAudio by rememberSaveable { mutableStateOf(false) }
    var expandPrivacy by rememberSaveable { mutableStateOf(false) }
    var showAdvancedPerformance by remember { mutableStateOf(false) }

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

            // Appearance & Theme
            CollapsibleSettingsCard(
                title = stringResource(R.string.settings_section_theme),
                summary = "${settings.themeMode.label} • ${settings.accentPalette.label}",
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
                    text = "Studio Accent Palette",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(KimoSpacing.xs))
                StudioExpressiveButtonGroup(
                    items = AccentPalette.entries,
                    selectedItem = settings.accentPalette,
                    labelFor = { it.label },
                    onSelect = onAccentPaletteChange,
                    hapticsEnabled = settings.hapticsEnabled,
                    testTagPrefix = "settings_palette"
                )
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
                            onValueChange = { onInferenceThreadsChange(it.toInt().coerceIn(1, 4)) },
                            valueRange = 1f..4f,
                            testTag = "settings_threads_slider"
                        )
                        StudioSlider(
                            label = "Temporary cache limit",
                            valueText = "${settings.cacheLimitMb} MB (${cacheUsageMb} MB used)",
                            value = settings.cacheLimitMb.toFloat(),
                            onValueChange = { onCacheLimitChange(((it.toInt() / 64) * 64).coerceIn(128, 4096)) },
                            valueRange = 128f..2048f,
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
