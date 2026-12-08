package com.kimo.features.settings

import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import com.kimo.design.components.KIMO_EDITS_SUGGESTED_COLORS
import com.kimo.design.components.KimoEditsColorPanel
import com.kimo.design.components.KimoRulerSlider
import com.kimo.design.components.StudioBorderlessButton
import com.kimo.design.components.StudioExpressiveButtonGroup
import com.kimo.design.components.StudioSelectableChip
import com.kimo.design.components.StudioSettingSwitchRow
import com.kimo.design.components.StudioSlider
import com.kimo.design.components.StudioSurfaceCard
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.kimo.design.components.StudioPrimaryPillButton
import com.kimo.design.components.StudioSecondaryButton
import com.kimo.design.tokens.KimoSpacing
import java.io.File
import java.util.Locale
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
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 90f else 0f,
        animationSpec = spring(dampingRatio = 0.74f, stiffness = 480f),
        label = "settings_card_chevron_$testTag"
    )
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(
                animationSpec = spring(dampingRatio = 0.82f, stiffness = 480f)
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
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
                    imageVector = AppIcons.ChevronRight,
                    contentDescription = if (expanded) "Collapse $title" else "Expand $title",
                    tint = if (expanded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(20.dp)
                        .graphicsLayer { rotationZ = chevronRotation }
                )
            }
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(
                    animationSpec = spring(dampingRatio = 0.82f, stiffness = 480f)
                ) + fadeIn(tween(150)),
                exit = shrinkVertically(
                    animationSpec = spring(dampingRatio = 0.86f, stiffness = 520f)
                ) + fadeOut(tween(120))
            ) {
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
    onOptimizeForFasterEditingChange: (Boolean) -> Unit = {},
    onAutoSaveExportsToGalleryChange: (Boolean) -> Unit = {},
    onShowTimelineWaveformsChange: (Boolean) -> Unit = {},
    onPreviewFrameRateCapChange: (Int) -> Unit = {},
    onOpenHelp: () -> Unit = {},
    onOpenAbout: () -> Unit = {},
    cacheUsageMb: Long = 0L,
    onCacheLimitChange: (Int) -> Unit = {},
    onClearTemporaryCache: () -> Unit = {},
    onExportSettingsBackup: (Uri) -> Unit = {},
    onImportSettingsBackup: (Uri) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var expandAppearance by rememberSaveable { mutableStateOf(true) }
    var expandModels by rememberSaveable { mutableStateOf(true) }
    var expandEditor by rememberSaveable { mutableStateOf(true) }
    var expandCameraSounds by rememberSaveable { mutableStateOf(false) }
    var expandAudio by rememberSaveable { mutableStateOf(false) }
    var expandPrivacy by rememberSaveable { mutableStateOf(false) }
    var expandDiagnostics by rememberSaveable { mutableStateOf(false) }
    var showAdvancedPerformance by remember { mutableStateOf(false) }
    var storageRefreshNonce by remember { mutableStateOf(0) }

    val settingsExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> if (uri != null) onExportSettingsBackup(uri) }

    val settingsImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) onImportSettingsBackup(uri) }

    val storageStats = remember(cacheUsageMb, storageRefreshNonce) {
        fun dirBytes(dir: File): Long =
            if (!dir.exists()) 0L else dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        val projectsBytes = dirBytes(File(context.filesDir, "projects")) + dirBytes(File(context.filesDir, "media"))
        val takesBytes = dirBytes(File(context.filesDir, "camera_takes")) + dirBytes(File(context.filesDir, "recordings"))
        Triple(
            projectsBytes / (1024.0 * 1024.0),
            takesBytes / (1024.0 * 1024.0),
            cacheUsageMb.toDouble()
        )
    }

    val cameraDiagnostics = remember(context) {
        runCatching {
            val mgr = context.getSystemService(CameraManager::class.java) ?: return@runCatching null
            val backId = mgr.cameraIdList.firstOrNull { id ->
                mgr.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
            } ?: mgr.cameraIdList.firstOrNull() ?: return@runCatching null
            val chars = mgr.getCameraCharacteristics(backId)
            val hwLevel = when (chars.get(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL)) {
                CameraMetadata.INFO_SUPPORTED_HARDWARE_LEVEL_3 -> "LEVEL 3 (Pro)"
                CameraMetadata.INFO_SUPPORTED_HARDWARE_LEVEL_FULL -> "FULL (Manual)"
                CameraMetadata.INFO_SUPPORTED_HARDWARE_LEVEL_LIMITED -> "LIMITED"
                CameraMetadata.INFO_SUPPORTED_HARDWARE_LEVEL_EXTERNAL -> "EXTERNAL"
                else -> "LEGACY"
            }
            val caps = chars.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)?.toSet().orEmpty()
            val rawDng = CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW in caps
            val tenBit = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_DYNAMIC_RANGE_TEN_BIT in caps
            } else false
            val concurrentDual = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                mgr.concurrentCameraIds.any { it.size >= 2 }
            } else false
            val isoRange = chars.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)
            val isoLabel = if (isoRange != null) "${isoRange.lower}–${isoRange.upper}" else "Auto"
            listOf(
                "Hardware Level" to hwLevel,
                "RAW DNG Capture" to if (rawDng) "Supported" else "Not reported",
                "10-bit HDR Pipeline" to if (tenBit) "Supported" else "8-bit SDR",
                "Concurrent Dual-Cam" to if (concurrentDual) "Supported" else "Single sensor",
                "Manual ISO Range" to isoLabel
            )
        }.getOrNull() ?: listOf("Hardware Probe" to "Unavailable on this device")
    }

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

            // Creator Workflow Profiles (One-tap global preset switch)
            StudioSurfaceCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_workflow_profiles_card")
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Creator Workflow Profiles",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Configure default aspect ratio, resolution, FPS & audio cleanup in one tap.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val isReels = settings.defaultAspectRatio == AspectRatioPreset.PORTRAIT_9_16 &&
                            settings.defaultFps == 60
                        val isCinema = settings.defaultAspectRatio == AspectRatioPreset.LANDSCAPE_16_9 &&
                            settings.defaultFps == 24 &&
                            settings.defaultResolution == ExportResolution.UHD_4K
                        val isVlog = settings.defaultAspectRatio == AspectRatioPreset.LANDSCAPE_16_9 &&
                            settings.defaultFps == 30
                        StudioSelectableChip(
                            label = "Reels 9:16 60fps",
                            selected = isReels,
                            onClick = {
                                onDefaultAspectChange(AspectRatioPreset.PORTRAIT_9_16)
                                onDefaultResolutionChange(ExportResolution.FHD_1080P)
                                onDefaultFpsChange(60)
                                onDefaultNoiseCleanChange(true)
                            },
                            hapticsEnabled = settings.hapticsEnabled,
                            testTag = "settings_profile_reels"
                        )
                        StudioSelectableChip(
                            label = "Cinema 16:9 24fps",
                            selected = isCinema,
                            onClick = {
                                onDefaultAspectChange(AspectRatioPreset.LANDSCAPE_16_9)
                                onDefaultResolutionChange(ExportResolution.UHD_4K)
                                onDefaultFpsChange(24)
                                onDefaultNoiseCleanChange(false)
                            },
                            hapticsEnabled = settings.hapticsEnabled,
                            testTag = "settings_profile_cinema"
                        )
                        StudioSelectableChip(
                            label = "Vlog 16:9 30fps",
                            selected = isVlog,
                            onClick = {
                                onDefaultAspectChange(AspectRatioPreset.LANDSCAPE_16_9)
                                onDefaultResolutionChange(ExportResolution.FHD_1080P)
                                onDefaultFpsChange(30)
                                onDefaultNoiseCleanChange(true)
                            },
                            hapticsEnabled = settings.hapticsEnabled,
                            testTag = "settings_profile_vlog"
                        )
                    }
                }
            }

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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Studio Accent Tint",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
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
                }
                Spacer(modifier = Modifier.height(KimoSpacing.xs))
                KimoEditsColorPanel(
                    selectedHex = settings.customAccentArgb,
                    onSelectHex = { picked ->
                        onDynamicColorChange(false)
                        onCustomAccentChange(picked)
                    },
                    suggestedSwatches = (SettingsAccentSwatches.map { it.argb } + KIMO_EDITS_SUGGESTED_COLORS)
                        .distinctBy { it and 0x00FFFFFFL }
                        .take(20),
                    darkChrome = false,
                    hapticsEnabled = settings.hapticsEnabled,
                    pickerTitle = "Studio Accent Color",
                    testTagPrefix = "settings_accent"
                )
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
                    title = stringResource(R.string.settings_optimize_faster_editing_title),
                    subtitle = stringResource(R.string.settings_optimize_faster_editing_subtitle),
                    checked = settings.optimizeForFasterEditing,
                    hapticsEnabled = settings.hapticsEnabled,
                    onCheckedChange = onOptimizeForFasterEditingChange,
                    testTag = "settings_optimize_faster_editing_switch"
                )
                Spacer(modifier = Modifier.height(KimoSpacing.xs))
                Text(
                    text = stringResource(R.string.settings_preview_fps_title),
                    style = MaterialTheme.typography.labelMedium
                )
                Spacer(modifier = Modifier.height(KimoSpacing.xs))
                StudioExpressiveButtonGroup(
                    items = listOf(30, 60),
                    selectedItem = if (settings.previewFrameRateCap <= 30) 30 else 60,
                    labelFor = { "$it fps" },
                    onSelect = onPreviewFrameRateCapChange,
                    hapticsEnabled = settings.hapticsEnabled,
                    testTagPrefix = "settings_preview_fps"
                )
                Spacer(modifier = Modifier.height(KimoSpacing.xs))
                StudioSettingSwitchRow(
                    title = stringResource(R.string.settings_show_waveforms_title),
                    subtitle = stringResource(R.string.settings_show_waveforms_subtitle),
                    checked = settings.showTimelineWaveforms,
                    hapticsEnabled = settings.hapticsEnabled,
                    onCheckedChange = onShowTimelineWaveformsChange,
                    testTag = "settings_show_waveforms_switch"
                )
                StudioSettingSwitchRow(
                    title = stringResource(R.string.settings_auto_save_gallery_title),
                    subtitle = stringResource(R.string.settings_auto_save_gallery_subtitle),
                    checked = settings.autoSaveExportsToGallery,
                    hapticsEnabled = settings.hapticsEnabled,
                    onCheckedChange = onAutoSaveExportsToGalleryChange,
                    testTag = "settings_auto_save_gallery_switch"
                )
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

            // Interactive Storage & Cache Manager Card
            StudioSurfaceCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_storage_manager_card")
            ) {
                val (projectsMb, takesMb, cacheMb) = storageStats
                val totalMb = (projectsMb + takesMb + cacheMb).coerceAtLeast(0.1)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Storage & Cache Manager",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = String.format(Locale.US, "%.1f MB", projectsMb + takesMb + cacheMb),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    // Visual segmented usage bar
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
                    StudioSecondaryButton(
                        text = "Clear Render & Proxy Cache",
                        onClick = {
                            onClearTemporaryCache()
                            storageRefreshNonce++
                        },
                        hapticsEnabled = settings.hapticsEnabled,
                        testTag = "settings_storage_clear_cache_btn",
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Device Camera Capabilities Diagnostics Card
            CollapsibleSettingsCard(
                title = "Camera Hardware Diagnostics",
                summary = cameraDiagnostics.firstOrNull()?.let { "${it.first}: ${it.second}" } ?: "Sensor Capabilities",
                expanded = expandDiagnostics,
                onToggle = { expandDiagnostics = !expandDiagnostics },
                testTag = "settings_camera_diagnostics_card"
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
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

            // Full Settings & Pro C1-C3 Presets Backup / Restore Card
            StudioSurfaceCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_backup_restore_card")
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Settings & Pro Presets Backup",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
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
                            hapticsEnabled = settings.hapticsEnabled,
                            testTag = "settings_export_backup_btn",
                            modifier = Modifier.weight(1f)
                        )
                        StudioPrimaryPillButton(
                            text = "Restore JSON",
                            onClick = { settingsImportLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                            hapticsEnabled = settings.hapticsEnabled,
                            testTag = "settings_import_backup_btn",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Support, Help & Legal Information
            SettingsLinkGlassCard(
                title = stringResource(R.string.help_title),
                subtitle = stringResource(R.string.help_subtitle),
                onClick = onOpenHelp,
                testTag = "settings_help_row"
            )
            SettingsLinkGlassCard(
                title = stringResource(R.string.about_title),
                subtitle = "v${BuildConfig.VERSION_NAME} • Terms, Third-Party Notices & Privacy",
                onClick = onOpenAbout,
                testTag = "settings_about_row"
            )

            Spacer(modifier = Modifier.height(104.dp))
        }
    }
}

@Composable
private fun SettingsLinkGlassCard(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 60.dp)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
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
                contentDescription = title,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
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
