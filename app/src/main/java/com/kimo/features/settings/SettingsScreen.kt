package com.kimo.features.settings

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.kimo.R
import com.kimo.core.database.AccentPalette
import com.kimo.core.database.AppSettings
import com.kimo.core.database.ThemeMode
import com.kimo.core.model.AspectRatioPreset
import com.kimo.core.model.ExportResolution
import com.kimo.core.model.NoiseCleanPreset
import com.kimo.design.components.StudioExpressiveButtonGroup
import com.kimo.design.components.StudioSettingSwitchRow
import com.kimo.design.components.StudioSlider
import com.kimo.design.components.StudioSurfaceCard
import com.kimo.design.tokens.KimoSpacing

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
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = KimoSpacing.md, vertical = KimoSpacing.md),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(KimoSpacing.md)
        ) {
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground
            )

            // Appearance & Theme
            StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.settings_section_theme),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(KimoSpacing.sm))
                StudioExpressiveButtonGroup(
                    items = ThemeMode.entries,
                    selectedItem = settings.themeMode,
                    labelFor = { it.label },
                    onSelect = onThemeModeChange,
                    hapticsEnabled = settings.hapticsEnabled,
                    testTagPrefix = "settings_theme"
                )
                Spacer(modifier = Modifier.height(KimoSpacing.md))
                StudioSettingSwitchRow(
                    title = "Dynamic Material You",
                    subtitle = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        "Adapt studio accents from your device wallpaper palette"
                    } else {
                        "Available on Android 12+ devices"
                    },
                    checked = settings.dynamicColorEnabled,
                    enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
                    hapticsEnabled = settings.hapticsEnabled,
                    onCheckedChange = onDynamicColorChange,
                    testTag = "settings_dynamic_color_switch"
                )
                Spacer(modifier = Modifier.height(KimoSpacing.sm))
                Text(
                    text = "Studio Accent Palette",
                    style = MaterialTheme.typography.bodyMedium,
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
            StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.settings_section_editor),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(KimoSpacing.sm))
                Text("Default Aspect Ratio", style = MaterialTheme.typography.bodyMedium)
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
                Text("Default Resolution & Frame Rate", style = MaterialTheme.typography.bodyMedium)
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
                    title = "Timeline Magnetic Snap",
                    subtitle = "Snap clips and playhead cleanly to boundaries",
                    checked = settings.timelineSnapEnabled,
                    hapticsEnabled = settings.hapticsEnabled,
                    onCheckedChange = onTimelineSnapChange,
                    testTag = "settings_snap_switch"
                )
                StudioSettingSwitchRow(
                    title = "Tactile Haptics",
                    subtitle = "Subtle tick feedback on trim, snap, and toggles",
                    checked = settings.hapticsEnabled,
                    hapticsEnabled = settings.hapticsEnabled,
                    onCheckedChange = onHapticsChange,
                    testTag = "settings_haptics_switch"
                )
                StudioSettingSwitchRow(
                    title = "Reduced Motion UI",
                    subtitle = "Minimize spring transitions across studio panels",
                    checked = settings.reducedMotion,
                    hapticsEnabled = settings.hapticsEnabled,
                    onCheckedChange = onReducedMotionChange,
                    testTag = "settings_reduced_motion_switch"
                )
            }

            // Auto Noise Clean & Audio
            StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.settings_section_audio),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(KimoSpacing.xs))
                StudioSettingSwitchRow(
                    title = "Auto Noise Clean by Default",
                    subtitle = "Suppress loud background voices, wind, and room echo on new projects",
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
            StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.settings_section_ai),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(KimoSpacing.xs))
                StudioSettingSwitchRow(
                    title = "Download AI Packs on Wi-Fi Only",
                    subtitle = "Prevent mobile data usage when fetching Mirage or Shruti packs",
                    checked = settings.wifiOnlyDownloads,
                    hapticsEnabled = settings.hapticsEnabled,
                    onCheckedChange = onWifiOnlyChange,
                    testTag = "settings_wifi_only_switch"
                )
                Spacer(modifier = Modifier.height(KimoSpacing.sm))
                StudioSlider(
                    label = "Local AI Inference Threads",
                    valueText = "${settings.inferenceThreads} threads",
                    value = settings.inferenceThreads.toFloat(),
                    onValueChange = { onInferenceThreadsChange(it.toInt().coerceIn(1, 4)) },
                    valueRange = 1f..4f,
                    testTag = "settings_threads_slider"
                )
                Spacer(modifier = Modifier.height(KimoSpacing.xs))
                Text(
                    text = "All editing, speech noise cleaning, and local AI models stay on-device. Optional Gemini assist runs only when explicitly triggered online and falls back automatically offline.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(KimoSpacing.md))
        }
    }
}
