package com.kimo.features.settings

import android.net.Uri
import android.os.Build
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.kimo.BuildConfig
import com.kimo.R
import com.kimo.core.database.AccentPalette
import com.kimo.core.database.AppSettings
import com.kimo.core.database.ThemeMode
import com.kimo.core.model.AspectRatioPreset
import com.kimo.core.model.ExportResolution
import com.kimo.core.model.NoiseCleanPreset
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.AudioIcons
import com.kimo.core.ui.icons.CameraIcons
import com.kimo.core.ui.icons.MediaIcons
import com.kimo.core.version.AppChangelog
import com.kimo.design.components.KimoRulerSlider
import com.kimo.design.components.StudioBorderlessButton
import com.kimo.design.components.StudioExpressiveButtonGroup
import com.kimo.design.components.StudioPrimaryPillButton
import com.kimo.design.components.StudioSecondaryButton
import com.kimo.design.components.StudioSelectableChip
import com.kimo.design.components.StudioSettingSwitchRow
import com.kimo.design.components.StudioSlider
import com.kimo.design.components.StudioSurfaceCard
import com.kimo.design.tokens.JetBrainsMonoFontFamily
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoSpacing
import java.util.Locale
import kotlin.math.roundToInt

internal data class CuratedAccentOption(
    val label: String,
    val subtitle: String,
    val argb: Long
)

internal val CuratedAccentSwatches = listOf(
    CuratedAccentOption("Ice Cyan", "Clean cool sky tint", 0xFFBCE3FAL),
    CuratedAccentOption("Mint", "Crisp studio emerald", 0xFFA8F0D8L),
    CuratedAccentOption("Lavender", "Soft atmospheric violet", 0xFFB8B5FFL),
    CuratedAccentOption("Studio Amber", "Warm focus highlight", 0xFFF6C667L),
    CuratedAccentOption("Coral", "Vibrant creator coral", 0xFFFF7A85L),
    CuratedAccentOption("Cobalt", "Precision lens blue", 0xFF3E8EDEL)
)

@Composable
internal fun SettingsCategoryHubRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    testTag: String,
    hapticsEnabled: Boolean,
    onClick: () -> Unit
) {
    val view = LocalView.current
    Surface(
        onClick = {
            KimoHaptics.performSnapTick(view, hapticsEnabled)
            onClick()
        },
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 62.dp)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(iconTint.copy(alpha = 0.14f))
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = AppIcons.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
internal fun AppearanceCategoryPage(
    settings: AppSettings,
    activeAccentSummary: String,
    onThemeModeChange: (ThemeMode) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onOpenAccentColorSubPage: () -> Unit,
    onHapticsChange: (Boolean) -> Unit,
    onReducedMotionChange: (Boolean) -> Unit
) {
    StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Theme Mode",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            StudioExpressiveButtonGroup(
                items = ThemeMode.entries,
                selectedItem = settings.themeMode,
                labelFor = { it.label },
                onSelect = onThemeModeChange,
                hapticsEnabled = settings.hapticsEnabled,
                testTagPrefix = "settings_theme"
            )
            StudioSettingSwitchRow(
                title = "Match phone wallpaper colors",
                subtitle = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    "Use colors from your device wallpaper automatically"
                } else {
                    "Available on Android 12 or newer"
                },
                checked = settings.dynamicColorEnabled,
                enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
                hapticsEnabled = settings.hapticsEnabled,
                onCheckedChange = onDynamicColorChange,
                testTag = "settings_dynamic_color_switch"
            )
        }
    }

    SettingsCategoryHubRow(
        icon = AppIcons.Sparkle,
        iconTint = MaterialTheme.colorScheme.primary,
        title = "Studio Accent Color",
        subtitle = "Active: $activeAccentSummary (6 curated tints + Auto)",
        testTag = "settings_open_accent_subpage",
        hapticsEnabled = settings.hapticsEnabled,
        onClick = onOpenAccentColorSubPage
    )

    StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
    }
}

@Composable
internal fun AccentColorOptionPage(
    settings: AppSettings,
    onDynamicColorChange: (Boolean) -> Unit,
    onAccentPaletteChange: (AccentPalette) -> Unit,
    onCustomAccentChange: (Long?) -> Unit
) {
    val view = LocalView.current
    val isAutoSelected = settings.customAccentArgb == null

    StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Curated Accent Palette",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "6 precision studio accents tuned for contrast",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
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
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CuratedAccentSwatches.chunked(2).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowItems.forEach { option ->
                            val selected = !isAutoSelected &&
                                ((settings.customAccentArgb ?: 0L) and 0x00FFFFFFL) == (option.argb and 0x00FFFFFFL)
                            Surface(
                                onClick = {
                                    KimoHaptics.performSegmentSelect(view, settings.hapticsEnabled)
                                    onDynamicColorChange(false)
                                    onCustomAccentChange(option.argb)
                                },
                                shape = RoundedCornerShape(16.dp),
                                color = if (selected) Color(option.argb).copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) Color(option.argb) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 60.dp)
                                    .testTag("settings_accent_${option.label.lowercase().replace(' ', '_')}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(26.dp)
                                            .clip(CircleShape)
                                            .background(Color(option.argb)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (selected) {
                                            Icon(
                                                imageVector = AppIcons.Check,
                                                contentDescription = "${option.label} selected",
                                                tint = Color.Black,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = option.label,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = option.subtitle,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun VideoAudioCategoryPage(
    settings: AppSettings,
    onOpenFormatDefaults: () -> Unit,
    onOpenAudioDefaults: () -> Unit,
    onAutoSaveExportsToGalleryChange: (Boolean) -> Unit
) {
    SettingsCategoryHubRow(
        icon = MediaIcons.FilmStrip,
        iconTint = MaterialTheme.colorScheme.primary,
        title = "Capture & Export Format",
        subtitle = "${settings.defaultAspectRatio.label} • ${settings.defaultResolution.label} • ${settings.defaultFps}fps",
        testTag = "settings_open_format_subpage",
        hapticsEnabled = settings.hapticsEnabled,
        onClick = onOpenFormatDefaults
    )
    SettingsCategoryHubRow(
        icon = AudioIcons.Waveform,
        iconTint = MaterialTheme.colorScheme.secondary,
        title = "Noise Clean & Audio Presets",
        subtitle = if (settings.defaultNoiseCleanEnabled) "Auto-Clean On • ${settings.defaultNoiseCleanPreset.label}" else "Auto-Clean Off",
        testTag = "settings_open_audio_subpage",
        hapticsEnabled = settings.hapticsEnabled,
        onClick = onOpenAudioDefaults
    )
    StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
        StudioSettingSwitchRow(
            title = stringResource(R.string.settings_auto_save_gallery_title),
            subtitle = stringResource(R.string.settings_auto_save_gallery_subtitle),
            checked = settings.autoSaveExportsToGallery,
            hapticsEnabled = settings.hapticsEnabled,
            onCheckedChange = onAutoSaveExportsToGalleryChange,
            testTag = "settings_auto_save_gallery_switch"
        )
    }
}

@Composable
internal fun FormatDefaultsOptionPage(
    settings: AppSettings,
    onDefaultAspectChange: (AspectRatioPreset) -> Unit,
    onDefaultResolutionChange: (ExportResolution) -> Unit,
    onDefaultFpsChange: (Int) -> Unit
) {
    StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Default Aspect Ratio", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            StudioExpressiveButtonGroup(
                items = AspectRatioPreset.entries.filter { it != AspectRatioPreset.CUSTOM },
                selectedItem = settings.defaultAspectRatio,
                labelFor = { it.label },
                onSelect = onDefaultAspectChange,
                hapticsEnabled = settings.hapticsEnabled,
                testTagPrefix = "settings_aspect"
            )
            Text("Default Resolution", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            StudioExpressiveButtonGroup(
                items = ExportResolution.entries,
                selectedItem = settings.defaultResolution,
                labelFor = { it.label },
                onSelect = onDefaultResolutionChange,
                hapticsEnabled = settings.hapticsEnabled,
                testTagPrefix = "settings_res"
            )
            Text("Default Frame Rate", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            StudioExpressiveButtonGroup(
                items = listOf(24, 30, 60),
                selectedItem = settings.defaultFps,
                labelFor = { "${it}fps" },
                onSelect = onDefaultFpsChange,
                hapticsEnabled = settings.hapticsEnabled,
                testTagPrefix = "settings_fps"
            )
        }
    }
}

@Composable
internal fun AudioCleanupOptionPage(
    settings: AppSettings,
    onDefaultNoiseCleanChange: (Boolean) -> Unit,
    onDefaultNoisePresetChange: (NoiseCleanPreset) -> Unit
) {
    StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            StudioSettingSwitchRow(
                title = "Clean background noise automatically",
                subtitle = "Reduce chatter, wind, and room echo on new projects",
                checked = settings.defaultNoiseCleanEnabled,
                hapticsEnabled = settings.hapticsEnabled,
                onCheckedChange = onDefaultNoiseCleanChange,
                testTag = "settings_noise_clean_switch"
            )
            Text("Cleanup Preset", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            StudioExpressiveButtonGroup(
                items = NoiseCleanPreset.entries,
                selectedItem = settings.defaultNoiseCleanPreset,
                labelFor = { it.label },
                onSelect = onDefaultNoisePresetChange,
                hapticsEnabled = settings.hapticsEnabled,
                testTagPrefix = "settings_noise_preset"
            )
        }
    }
}

@Composable
internal fun EditorCategoryPage(
    settings: AppSettings,
    cacheUsageMb: Long,
    onOptimizeForFasterEditingChange: (Boolean) -> Unit,
    onPreviewFrameRateCapChange: (Int) -> Unit,
    onShowTimelineWaveformsChange: (Boolean) -> Unit,
    onTimelineSnapChange: (Boolean) -> Unit,
    onOpenStorageManager: () -> Unit
) {
    StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            StudioSettingSwitchRow(
                title = stringResource(R.string.settings_optimize_faster_editing_title),
                subtitle = stringResource(R.string.settings_optimize_faster_editing_subtitle),
                checked = settings.optimizeForFasterEditing,
                hapticsEnabled = settings.hapticsEnabled,
                onCheckedChange = onOptimizeForFasterEditingChange,
                testTag = "settings_optimize_faster_editing_switch"
            )
            Text(
                text = stringResource(R.string.settings_preview_fps_title),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            StudioExpressiveButtonGroup(
                items = listOf(30, 60),
                selectedItem = if (settings.previewFrameRateCap <= 30) 30 else 60,
                labelFor = { "$it fps" },
                onSelect = onPreviewFrameRateCapChange,
                hapticsEnabled = settings.hapticsEnabled,
                testTagPrefix = "settings_preview_fps"
            )
            StudioSettingSwitchRow(
                title = stringResource(R.string.settings_show_waveforms_title),
                subtitle = stringResource(R.string.settings_show_waveforms_subtitle),
                checked = settings.showTimelineWaveforms,
                hapticsEnabled = settings.hapticsEnabled,
                onCheckedChange = onShowTimelineWaveformsChange,
                testTag = "settings_show_waveforms_switch"
            )
            StudioSettingSwitchRow(
                title = "Snap clips while dragging",
                subtitle = "Line up clips neatly with the playhead and edges",
                checked = settings.timelineSnapEnabled,
                hapticsEnabled = settings.hapticsEnabled,
                onCheckedChange = onTimelineSnapChange,
                testTag = "settings_snap_switch"
            )
        }
    }

    SettingsCategoryHubRow(
        icon = AppIcons.Storage,
        iconTint = MaterialTheme.colorScheme.tertiary,
        title = "Storage & Cache Manager",
        subtitle = "$cacheUsageMb MB proxy & render cache",
        testTag = "settings_open_storage_subpage",
        hapticsEnabled = settings.hapticsEnabled,
        onClick = onOpenStorageManager
    )
}

@Composable
internal fun StorageManagerOptionPage(
    settings: AppSettings,
    storageStats: Triple<Double, Double, Double>,
    onCacheLimitChange: (Int) -> Unit,
    onClearTemporaryCache: () -> Unit
) {
    StudioSurfaceCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_storage_manager_card")
    ) {
        val (projectsMb, takesMb, cacheMb) = storageStats
        val totalMb = (projectsMb + takesMb + cacheMb).coerceAtLeast(0.1)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Storage Breakdown",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = String.format(Locale.US, "%.1f MB", projectsMb + takesMb + cacheMb),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                val pFrac = (projectsMb / totalMb).toFloat().coerceIn(0.04f, 1f)
                val tFrac = (takesMb / totalMb).toFloat().coerceIn(0.04f, 1f)
                val cFrac = (cacheMb / totalMb).toFloat().coerceIn(0.04f, 1f)
                Box(modifier = Modifier.weight(pFrac).fillMaxSize().background(MaterialTheme.colorScheme.primary))
                Box(modifier = Modifier.weight(tFrac).fillMaxSize().background(MaterialTheme.colorScheme.secondary))
                Box(modifier = Modifier.weight(cFrac).fillMaxSize().background(MaterialTheme.colorScheme.tertiary))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = String.format(Locale.US, "Projects %.1f MB", projectsMb),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = String.format(Locale.US, "Takes %.1f MB", takesMb),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
                Text(
                    text = String.format(Locale.US, "Cache %.1f MB", cacheMb),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.tertiary
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Temporary cache limit",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Drag meter, tap presets, or use -/+ steps",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = if (settings.cacheLimitMb >= 1024) {
                            String.format(Locale.US, "%.2f GB", settings.cacheLimitMb / 1024f)
                        } else {
                            "${settings.cacheLimitMb} MB"
                        },
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            AccessibleTempCacheDragMeter(
                currentLimitMb = settings.cacheLimitMb,
                usedCacheMb = cacheMb.toFloat(),
                hapticsEnabled = settings.hapticsEnabled,
                onLimitChange = onCacheLimitChange
            )

            // Quick accessible one-tap cache limit presets
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(256 to "256 MB", 512 to "512 MB", 1024 to "1 GB", 2048 to "2 GB").forEach { (presetMb, label) ->
                    val selected = settings.cacheLimitMb == presetMb
                    StudioSelectableChip(
                        label = label,
                        selected = selected,
                        onClick = { onCacheLimitChange(presetMb) },
                        hapticsEnabled = settings.hapticsEnabled,
                        testTag = "settings_cache_preset_$presetMb",
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            StudioSecondaryButton(
                text = "Clear Render & Proxy Cache",
                onClick = onClearTemporaryCache,
                hapticsEnabled = settings.hapticsEnabled,
                testTag = "settings_storage_clear_cache_btn",
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun AccessibleTempCacheDragMeter(
    currentLimitMb: Int,
    usedCacheMb: Float,
    hapticsEnabled: Boolean,
    onLimitChange: (Int) -> Unit
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val minMb = 128
    val maxMb = 2048
    val stepMb = 64
    val latestLimit by rememberUpdatedState(currentLimitMb)
    val latestOnChange by rememberUpdatedState(onLimitChange)
    val latestHaptics by rememberUpdatedState(hapticsEnabled)
    var isDragging by remember { mutableStateOf(false) }

    fun snapMb(raw: Float): Int {
        val snapped = ((raw / stepMb).roundToInt() * stepMb).coerceIn(minMb, maxMb)
        return snapped
    }

    val limitFraction = ((currentLimitMb - minMb).toFloat() / (maxMb - minMb).toFloat()).coerceIn(0f, 1f)
    val usedFraction = ((usedCacheMb - minMb).coerceAtLeast(0f) / (maxMb - minMb).toFloat()).coerceIn(0f, limitFraction)

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Accessible -64 MB stepper button (48dp touch target)
        Surface(
            onClick = {
                val next = (currentLimitMb - stepMb).coerceAtLeast(minMb)
                if (next != currentLimitMb) {
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                    onLimitChange(next)
                }
            },
            enabled = currentLimitMb > minMb,
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .size(48.dp)
                .semantics { contentDescription = "Decrease temporary cache limit by 64 megabytes" }
                .testTag("settings_cache_limit_dec")
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                Text(
                    text = "−",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (currentLimitMb > minMb) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                )
            }
        }

        // Large 48dp-tall accessible interactive drag meter with crisp circular drag handle
        BoxWithConstraints(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .semantics {
                    contentDescription = "Temporary cache limit drag meter"
                    stateDescription = "$currentLimitMb megabytes limit, ${usedCacheMb.roundToInt()} megabytes used"
                }
                .testTag("settings_cache_limit_slider")
        ) {
            val thumbVisualDp = 30.dp
            val thumbVisualPx = with(density) { thumbVisualDp.toPx() }
            val trackUsablePx = (with(density) { maxWidth.toPx() } - thumbVisualPx).coerceAtLeast(1f)
            val thumbOffsetX = (limitFraction * trackUsablePx).roundToInt()

            Box(
                contentAlignment = Alignment.CenterStart,
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(trackUsablePx) {
                        detectTapGestures { offset ->
                            val frac = ((offset.x - thumbVisualPx * 0.5f) / trackUsablePx).coerceIn(0f, 1f)
                            val next = snapMb(minMb + frac * (maxMb - minMb))
                            if (next != latestLimit) {
                                KimoHaptics.performSnapTick(view, latestHaptics)
                                latestOnChange(next)
                            }
                        }
                    }
                    .pointerInput(trackUsablePx) {
                        detectHorizontalDragGestures(
                            onDragStart = {
                                isDragging = true
                                KimoHaptics.performSnapTick(view, latestHaptics)
                            },
                            onDragEnd = { isDragging = false },
                            onDragCancel = { isDragging = false },
                            onHorizontalDrag = { change, _ ->
                                change.consume()
                                val frac = ((change.position.x - thumbVisualPx * 0.5f) / trackUsablePx).coerceIn(0f, 1f)
                                val next = snapMb(minMb + frac * (maxMb - minMb))
                                if (next != latestLimit) {
                                    KimoHaptics.performSnapTick(view, latestHaptics)
                                    latestOnChange(next)
                                }
                            }
                        )
                    }
            ) {
                // Meter background rail
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(14.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    // Allocated limit fill
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(limitFraction.coerceIn(0.04f, 1f))
                            .height(14.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.72f))
                    )
                    // Current live cache usage sub-bar
                    if (usedFraction > 0.01f) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(usedFraction.coerceIn(0.02f, 1f))
                                .height(14.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.tertiary)
                        )
                    }
                }

                // High-contrast accessible tactile drag thumb
                Surface(
                    shape = CircleShape,
                    color = if (isDragging) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        width = if (isDragging) 2.5.dp else 2.dp,
                        color = MaterialTheme.colorScheme.primary
                    ),
                    shadowElevation = if (isDragging) 6.dp else 2.dp,
                    modifier = Modifier
                        .offset { IntOffset(thumbOffsetX, 0) }
                        .size(thumbVisualDp)
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(2.5.dp)) {
                            Box(
                                modifier = Modifier
                                    .width(2.dp)
                                    .height(10.dp)
                                    .clip(CircleShape)
                                    .background(if (isDragging) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary)
                            )
                            Box(
                                modifier = Modifier
                                    .width(2.dp)
                                    .height(10.dp)
                                    .clip(CircleShape)
                                    .background(if (isDragging) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary)
                            )
                        }
                    }
                }
            }
        }

        // Accessible +64 MB stepper button (48dp touch target)
        Surface(
            onClick = {
                val next = (currentLimitMb + stepMb).coerceAtMost(maxMb)
                if (next != currentLimitMb) {
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                    onLimitChange(next)
                }
            },
            enabled = currentLimitMb < maxMb,
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .size(48.dp)
                .semantics { contentDescription = "Increase temporary cache limit by 64 megabytes" }
                .testTag("settings_cache_limit_inc")
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                Text(
                    text = "+",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (currentLimitMb < maxMb) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                )
            }
        }
    }
}

@Composable
internal fun CameraHardwareCategoryPage(
    settings: AppSettings,
    cameraDiagnostics: List<Pair<String, String>>,
    onOpenCameraSounds: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenBackupRestore: () -> Unit
) {
    SettingsCategoryHubRow(
        icon = AudioIcons.VolumeOn,
        iconTint = MaterialTheme.colorScheme.primary,
        title = "Camera Sounds",
        subtitle = if (settings.cameraSoundsEnabled) "Shutter, zoom & record tones active" else "Muted",
        testTag = "settings_open_camera_sounds_subpage",
        hapticsEnabled = settings.hapticsEnabled,
        onClick = onOpenCameraSounds
    )
    SettingsCategoryHubRow(
        icon = CameraIcons.Camera,
        iconTint = MaterialTheme.colorScheme.secondary,
        title = "Camera Hardware Diagnostics",
        subtitle = cameraDiagnostics.firstOrNull()?.let { "${it.first}: ${it.second}" } ?: "Sensor Capabilities",
        testTag = "settings_open_diagnostics_subpage",
        hapticsEnabled = settings.hapticsEnabled,
        onClick = onOpenDiagnostics
    )
    SettingsCategoryHubRow(
        icon = MediaIcons.CloudUpload,
        iconTint = MaterialTheme.colorScheme.tertiary,
        title = "Settings & Pro Presets Backup",
        subtitle = "Export or restore C1–C3 presets & preferences as JSON",
        testTag = "settings_open_backup_subpage",
        hapticsEnabled = settings.hapticsEnabled,
        onClick = onOpenBackupRestore
    )
}

@Composable
internal fun CameraSoundsOptionPage(
    settings: AppSettings,
    onCameraSoundsChange: (Boolean) -> Unit,
    onCameraZoomSoundChange: (Boolean) -> Unit,
    onCameraShutterSoundChange: (Boolean) -> Unit,
    onCameraRecordSoundChange: (Boolean) -> Unit,
    onCameraCountdownSoundChange: (Boolean) -> Unit
) {
    StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
    }
}

@Composable
internal fun CameraDiagnosticsOptionPage(
    cameraDiagnostics: List<Pair<String, String>>
) {
    StudioSurfaceCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_camera_diagnostics_card")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Camera2 Hardware Probe",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            cameraDiagnostics.forEach { (label, value) ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = value,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
internal fun BackupRestoreOptionPage(
    hapticsEnabled: Boolean,
    settingsExportLauncher: ManagedActivityResultLauncher<String, Uri?>,
    settingsImportLauncher: ManagedActivityResultLauncher<Array<String>, Uri?>
) {
    StudioSurfaceCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_backup_restore_card")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Settings & Pro Presets Backup",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Export or restore app preferences and your custom C1–C3 Pro Camera presets as JSON.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StudioSecondaryButton(
                    text = "Export JSON",
                    onClick = { settingsExportLauncher.launch("kimo_studio_backup.json") },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "settings_export_backup_btn",
                    modifier = Modifier.weight(1f)
                )
                StudioPrimaryPillButton(
                    text = "Restore JSON",
                    onClick = { settingsImportLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "settings_import_backup_btn",
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
internal fun ModelsPrivacyCategoryPage(
    settings: AppSettings,
    selectedAsrModelLabel: String?,
    selectedVisionModelLabel: String?,
    onChooseAsrModel: () -> Unit,
    onClearAsrModel: () -> Unit,
    onChooseVisionModel: () -> Unit,
    onClearVisionModel: () -> Unit,
    onWifiOnlyChange: (Boolean) -> Unit,
    onInferenceThreadsChange: (Int) -> Unit
) {
    StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("On-Demand AI Packs", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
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

    StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            StudioSettingSwitchRow(
                title = "Download packs on Wi-Fi only",
                subtitle = "Avoid mobile data when downloading offline packs",
                checked = settings.wifiOnlyDownloads,
                hapticsEnabled = settings.hapticsEnabled,
                onCheckedChange = onWifiOnlyChange,
                testTag = "settings_wifi_only_switch"
            )
            StudioSlider(
                label = "Processing speed",
                valueText = "${settings.inferenceThreads} CPU cores",
                value = settings.inferenceThreads.toFloat(),
                onValueChange = { onInferenceThreadsChange(it.roundToInt().coerceIn(1, 4)) },
                valueRange = 1f..4f,
                hapticsEnabled = settings.hapticsEnabled,
                testTag = "settings_threads_slider"
            )
            Text(
                text = "Your videos, captions, and downloaded packs stay privately on your phone.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
internal fun ChangelogCategoryPage(
    modifier: Modifier = Modifier
) {
    val entries = AppChangelog.buildChangelogForCurrentRelease()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("settings_changelog_page"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Installed Version",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${BuildConfig.GIT_TAG_REF} (Build ${BuildConfig.VERSION_CODE})",
                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = "Git Synced",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }

        entries.forEach { release ->
            StudioSurfaceCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_changelog_entry_${release.tag}")
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = release.tag,
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = release.dateLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = release.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    release.highlights.forEach { line ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(
                                text = "•",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = line,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun SettingsModelSlotRow(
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
                    text = selectedLabel ?: "None ($placeholder)",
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
