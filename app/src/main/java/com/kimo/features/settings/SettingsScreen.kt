package com.kimo.features.settings

import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.design.components.KIMO_EDITS_SUGGESTED_COLORS
import com.kimo.design.components.KimoEditsColorPanel
import com.kimo.design.components.StudioBorderlessButton
import com.kimo.design.components.StudioExpressiveButtonGroup
import com.kimo.design.components.StudioPrimaryPillButton
import com.kimo.design.components.StudioSecondaryButton
import com.kimo.design.components.StudioSelectableChip
import com.kimo.design.components.StudioSettingSwitchRow
import com.kimo.design.components.StudioSlider
import com.kimo.design.components.StudioSurfaceCard
import com.kimo.design.tokens.KimoHaptics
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

private enum class SettingsPanelId(
    val title: String,
    val shortLabel: String,
    val icon: ImageVector,
    val parent: SettingsPanelId? = null
) {
    OVERVIEW("Studio", "Studio", AppIcons.Settings),
    APPEARANCE("Appearance & Theme", "Theme", AppIcons.Sparkle),
    MODELS("AI Models", "Models", CameraIcons.Effects),
    EDITOR("Editor & Capture", "Editor", EditorIcons.AspectRatio),
    CAMERA_SOUNDS("Camera Sounds", "Sounds", AudioIcons.VolumeOn),
    AUDIO("Audio & Cleanup", "Audio", AudioIcons.Waveform),
    PRIVACY("Privacy & Offline", "Privacy", AppIcons.Settings),
    ADVANCED_PERFORMANCE(
        title = "Advanced Performance",
        shortLabel = "Perf",
        icon = CameraIcons.Sliders,
        parent = PRIVACY
    ),
    STORAGE("Storage & Cache", "Storage", AppIcons.Storage),
    HARDWARE("Camera Hardware", "Camera", CameraIcons.Camera),
    BACKUP("Backup & Info", "Backup", AppIcons.Info)
}

private val SIDEBAR_ROOT_PANELS = listOf(
    SettingsPanelId.OVERVIEW,
    SettingsPanelId.APPEARANCE,
    SettingsPanelId.MODELS,
    SettingsPanelId.EDITOR,
    SettingsPanelId.CAMERA_SOUNDS,
    SettingsPanelId.AUDIO,
    SettingsPanelId.PRIVACY,
    SettingsPanelId.STORAGE,
    SettingsPanelId.HARDWARE,
    SettingsPanelId.BACKUP
)

/**
 * Multi-Panel / Drill-Down Sidebar Settings Screen:
 * - Zero top/bottom wasted black padding: fills the Scaffold viewport cleanly with edge-to-edge layout.
 * - Persistent left sidebar rail (`settings_sidebar_panel`) + swappable middle scrollable region
 *   (`settings_drilldown_region`). Clicking a section or nested option swaps the detail region cleanly
 *   with a pinned Back button & breadcrumb instead of expanding inline accordions.
 * - Includes an accessible 48dp Temp Cache drag meter with +/-64 MB steppers and quick preset chips.
 */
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
    val view = LocalView.current
    var activePanelName by rememberSaveable { mutableStateOf(SettingsPanelId.OVERVIEW.name) }
    val activePanel = remember(activePanelName) {
        SettingsPanelId.entries.firstOrNull { it.name == activePanelName } ?: SettingsPanelId.OVERVIEW
    }
    var storageRefreshNonce by remember { mutableIntStateOf(0) }

    fun navigateToPanel(target: SettingsPanelId) {
        KimoHaptics.performSnapTick(view, settings.hapticsEnabled)
        activePanelName = target.name
    }

    val canNavigateBack = activePanel != SettingsPanelId.OVERVIEW
    fun navigateBack() {
        val target = activePanel.parent ?: SettingsPanelId.OVERVIEW
        KimoHaptics.performSnapTick(view, settings.hapticsEnabled)
        activePanelName = target.name
    }

    BackHandler(enabled = canNavigateBack) {
        navigateBack()
    }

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

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("settings_screen_root")
    ) {
        val isWideSidebar = maxWidth >= 560.dp
        val sidebarWidth = if (isWideSidebar) 188.dp else 72.dp

        Row(modifier = Modifier.fillMaxSize()) {
            // Left Persistent Multi-Panel Sidebar Rail
            Column(
                modifier = Modifier
                    .width(sidebarWidth)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp, vertical = 6.dp)
                    .testTag("settings_sidebar_panel"),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                SIDEBAR_ROOT_PANELS.forEach { panel ->
                    val isSelected = activePanel == panel || activePanel.parent == panel
                    Surface(
                        onClick = { navigateToPanel(panel) },
                        shape = RoundedCornerShape(14.dp),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            Color.Transparent
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("settings_sidebar_${panel.name.lowercase()}")
                    ) {
                        if (isWideSidebar) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                Icon(
                                    imageVector = panel.icon,
                                    contentDescription = panel.title,
                                    tint = if (isSelected) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(19.dp)
                                )
                                Text(
                                    text = panel.shortLabel,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        } else {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
                            ) {
                                Icon(
                                    imageVector = panel.icon,
                                    contentDescription = panel.title,
                                    tint = if (isSelected) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(19.dp)
                                )
                                Text(
                                    text = panel.shortLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }

            VerticalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
            )

            // Right Swappable Drill-Down Detail Region (NO redundant top/bottom black slabs)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .testTag("settings_drilldown_region")
            ) {
                // Pinned compact header with contextual Back button + breadcrumb
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    if (canNavigateBack) {
                        Surface(
                            onClick = { navigateBack() },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(38.dp)
                                .testTag("settings_drilldown_back_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = AppIcons.Back,
                                    contentDescription = "Back to previous settings panel",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (activePanel == SettingsPanelId.OVERVIEW) {
                                stringResource(R.string.settings_title)
                            } else {
                                activePanel.title
                            },
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val breadcrumb = when {
                            activePanel.parent != null -> "${stringResource(R.string.settings_title)} › ${activePanel.parent.title}"
                            activePanel != SettingsPanelId.OVERVIEW -> "${stringResource(R.string.settings_title)} › ${activePanel.shortLabel}"
                            else -> "All preferences & studio controls"
                        }
                        Text(
                            text = breadcrumb,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                HorizontalDivider(
                    thickness = 0.75.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                )

                // Swappable scrollable content pane (fresh scroll state per panel, clean 16dp bottom breathing room)
                AnimatedContent(
                    targetState = activePanel,
                    transitionSpec = {
                        val forward = targetState.ordinal >= initialState.ordinal
                        val enter = fadeIn() + slideInHorizontally { if (forward) it / 8 else -it / 8 }
                        val exit = fadeOut() + slideOutHorizontally { if (forward) -it / 8 else it / 8 }
                        enter togetherWith exit
                    },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    label = "settings_panel_swap"
                ) { panel ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        when (panel) {
                            SettingsPanelId.OVERVIEW -> {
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

                                // Drill-down navigation cards (click swaps middle panel cleanly!)
                                SettingsDrillDownRowCard(
                                    title = stringResource(R.string.settings_section_theme),
                                    summary = "${settings.themeMode.label} • $activeAccentSummary",
                                    onClick = { navigateToPanel(SettingsPanelId.APPEARANCE) },
                                    testTag = "settings_section_appearance_toggle"
                                )
                                SettingsDrillDownRowCard(
                                    title = "AI Models (On-Demand)",
                                    summary = "Speech: ${selectedAsrModelLabel ?: "None"} • Vision: ${selectedVisionModelLabel ?: "None"}",
                                    onClick = { navigateToPanel(SettingsPanelId.MODELS) },
                                    testTag = "settings_section_models_toggle"
                                )
                                SettingsDrillDownRowCard(
                                    title = stringResource(R.string.settings_section_editor),
                                    summary = "${settings.defaultAspectRatio.label} • ${settings.defaultResolution.label} • ${settings.defaultFps}fps",
                                    onClick = { navigateToPanel(SettingsPanelId.EDITOR) },
                                    testTag = "settings_section_editor_toggle"
                                )
                                SettingsDrillDownRowCard(
                                    title = "Camera Sounds",
                                    summary = if (settings.cameraSoundsEnabled) "Sounds On" else "Muted",
                                    onClick = { navigateToPanel(SettingsPanelId.CAMERA_SOUNDS) },
                                    testTag = "settings_section_camera_sounds_toggle"
                                )
                                SettingsDrillDownRowCard(
                                    title = stringResource(R.string.settings_section_audio),
                                    summary = if (settings.defaultNoiseCleanEnabled) "Auto-Clean On • ${settings.defaultNoiseCleanPreset.label}" else "Auto-Clean Off",
                                    onClick = { navigateToPanel(SettingsPanelId.AUDIO) },
                                    testTag = "settings_section_audio_toggle"
                                )
                                SettingsDrillDownRowCard(
                                    title = stringResource(R.string.settings_section_ai),
                                    summary = "${if (settings.wifiOnlyDownloads) "Wi-Fi only" else "Any network"} • ${cacheUsageMb} MB cache",
                                    onClick = { navigateToPanel(SettingsPanelId.PRIVACY) },
                                    testTag = "settings_section_privacy_toggle"
                                )
                                SettingsDrillDownRowCard(
                                    title = "Storage & Temp Cache",
                                    summary = "${settings.cacheLimitMb} MB limit • $cacheUsageMb MB used",
                                    onClick = { navigateToPanel(SettingsPanelId.STORAGE) },
                                    testTag = "settings_section_storage_toggle"
                                )
                                SettingsDrillDownRowCard(
                                    title = "Camera Hardware Diagnostics",
                                    summary = cameraDiagnostics.firstOrNull()?.let { "${it.first}: ${it.second}" } ?: "Sensor Capabilities",
                                    onClick = { navigateToPanel(SettingsPanelId.HARDWARE) },
                                    testTag = "settings_camera_diagnostics_card"
                                )
                                SettingsDrillDownRowCard(
                                    title = "Backup, Help & About",
                                    summary = "v${BuildConfig.VERSION_NAME} • Export JSON, Help & Privacy",
                                    onClick = { navigateToPanel(SettingsPanelId.BACKUP) },
                                    testTag = "settings_section_backup_toggle"
                                )
                            }

                            SettingsPanelId.APPEARANCE -> {
                                StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                                            StudioSelectableChip(
                                                label = "Auto",
                                                selected = settings.customAccentArgb == null,
                                                onClick = {
                                                    onCustomAccentChange(null)
                                                    onAccentPaletteChange(AccentPalette.ICE_MINT)
                                                },
                                                hapticsEnabled = settings.hapticsEnabled,
                                                testTag = "settings_accent_auto"
                                            )
                                        }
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
                                }
                            }

                            SettingsPanelId.MODELS -> {
                                StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                        SettingsModelSlotRow(
                                            title = "Speech Recognition",
                                            selectedLabel = selectedAsrModelLabel,
                                            onChoose = onChooseAsrModel,
                                            onClear = onClearAsrModel,
                                            hapticsEnabled = settings.hapticsEnabled,
                                            chooseTag = "settings_choose_asr_model",
                                            clearTag = "settings_clear_asr_model"
                                        )
                                        SettingsModelSlotRow(
                                            title = "Camera & Vision Effects",
                                            selectedLabel = selectedVisionModelLabel,
                                            onChoose = onChooseVisionModel,
                                            onClear = onClearVisionModel,
                                            hapticsEnabled = settings.hapticsEnabled,
                                            chooseTag = "settings_choose_vision_model",
                                            clearTag = "settings_clear_vision_model"
                                        )
                                    }
                                }
                            }

                            SettingsPanelId.EDITOR -> {
                                StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("Default Aspect Ratio", style = MaterialTheme.typography.labelMedium)
                                        StudioExpressiveButtonGroup(
                                            items = AspectRatioPreset.entries.filter { it != AspectRatioPreset.CUSTOM },
                                            selectedItem = settings.defaultAspectRatio,
                                            labelFor = { it.label },
                                            onSelect = onDefaultAspectChange,
                                            hapticsEnabled = settings.hapticsEnabled,
                                            testTagPrefix = "settings_aspect"
                                        )
                                        Spacer(modifier = Modifier.height(KimoSpacing.xs))
                                        Text("Default Resolution & Frame Rate", style = MaterialTheme.typography.labelMedium)
                                        StudioExpressiveButtonGroup(
                                            items = ExportResolution.entries,
                                            selectedItem = settings.defaultResolution,
                                            labelFor = { it.label },
                                            onSelect = onDefaultResolutionChange,
                                            hapticsEnabled = settings.hapticsEnabled,
                                            testTagPrefix = "settings_res"
                                        )
                                        StudioExpressiveButtonGroup(
                                            items = listOf(24, 30, 60),
                                            selectedItem = settings.defaultFps,
                                            labelFor = { "${it}fps" },
                                            onSelect = onDefaultFpsChange,
                                            hapticsEnabled = settings.hapticsEnabled,
                                            testTagPrefix = "settings_fps"
                                        )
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
                                            style = MaterialTheme.typography.labelMedium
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
                                }
                            }

                            SettingsPanelId.CAMERA_SOUNDS -> {
                                StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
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

                            SettingsPanelId.AUDIO -> {
                                StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        StudioSettingSwitchRow(
                                            title = "Clean background noise automatically",
                                            subtitle = "Reduce background chatter, wind, and echo on new projects",
                                            checked = settings.defaultNoiseCleanEnabled,
                                            hapticsEnabled = settings.hapticsEnabled,
                                            onCheckedChange = onDefaultNoiseCleanChange,
                                            testTag = "settings_noise_clean_switch"
                                        )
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

                            SettingsPanelId.PRIVACY -> {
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
                                        Text(
                                            text = "Your videos, captions, and downloaded packs stay privately on your phone.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                // Nested sub-panel drill-down (swaps region instead of accordion)
                                SettingsDrillDownRowCard(
                                    title = "Advanced Performance & Cache",
                                    summary = "${settings.inferenceThreads} CPU cores • ${settings.cacheLimitMb} MB temp cache limit",
                                    onClick = { navigateToPanel(SettingsPanelId.ADVANCED_PERFORMANCE) },
                                    testTag = "settings_advanced_toggle"
                                )
                            }

                            SettingsPanelId.ADVANCED_PERFORMANCE -> {
                                StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                        StudioSlider(
                                            label = "Processing speed",
                                            valueText = "${settings.inferenceThreads} CPU cores",
                                            value = settings.inferenceThreads.toFloat(),
                                            onValueChange = { onInferenceThreadsChange(it.roundToInt().coerceIn(1, 4)) },
                                            valueRange = 1f..4f,
                                            hapticsEnabled = settings.hapticsEnabled,
                                            testTag = "settings_threads_slider"
                                        )
                                        AccessibleTempCacheDragMeter(
                                            cacheLimitMb = settings.cacheLimitMb,
                                            cacheUsageMb = cacheUsageMb,
                                            hapticsEnabled = settings.hapticsEnabled,
                                            onCacheLimitChange = onCacheLimitChange
                                        )
                                        StudioBorderlessButton(
                                            text = "Clear Temporary Cache (Keeps Your Videos Safe)",
                                            onClick = {
                                                onClearTemporaryCache()
                                                storageRefreshNonce++
                                            },
                                            hapticsEnabled = settings.hapticsEnabled,
                                            modifier = Modifier.fillMaxWidth(),
                                            testTag = "settings_clear_cache_button"
                                        )
                                    }
                                }
                            }

                            SettingsPanelId.STORAGE -> {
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
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(10.dp)
                                                .clip(RoundedCornerShape(5.dp))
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
                                        AccessibleTempCacheDragMeter(
                                            cacheLimitMb = settings.cacheLimitMb,
                                            cacheUsageMb = cacheUsageMb,
                                            hapticsEnabled = settings.hapticsEnabled,
                                            onCacheLimitChange = onCacheLimitChange
                                        )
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
                            }

                            SettingsPanelId.HARDWARE -> {
                                StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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

                            SettingsPanelId.BACKUP -> {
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
                            }
                        }

                        // Compact breathing space only — Scaffold innerPadding already reserves bottom nav height!
                        Spacer(modifier = Modifier.height(14.dp))
                    }
                }
            }
        }
    }
}

/**
 * Accessible 48dp Temp Cache Limit Drag Meter with:
 * - Full-width 48dp hit target, tap-to-jump + smooth horizontal drag + large circular thumb handle.
 * - Direct -64 MB / +64 MB accessible stepper buttons for precision & motor accessibility.
 * - Quick preset chips (256 MB, 512 MB, 1 GB, 2 GB) and full TalkBack progress semantics.
 */
@Composable
fun AccessibleTempCacheDragMeter(
    cacheLimitMb: Int,
    cacheUsageMb: Long,
    hapticsEnabled: Boolean,
    onCacheLimitChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val minMb = 128
    val maxMb = 2048
    val stepMb = 64
    val clampedLimit = cacheLimitMb.coerceIn(minMb, maxMb)
    val fraction = ((clampedLimit - minMb).toFloat() / (maxMb - minMb).toFloat()).coerceIn(0f, 1f)
    val usageFraction = (cacheUsageMb.toFloat() / clampedLimit.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
    val latestOnChange by rememberUpdatedState(onCacheLimitChange)
    val latestHaptics by rememberUpdatedState(hapticsEnabled)

    fun quantize(rawMb: Float): Int {
        val snapped = ((rawMb / stepMb).roundToInt() * stepMb).coerceIn(minMb, maxMb)
        return snapped
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Temporary Cache Limit",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "$clampedLimit MB ($cacheUsageMb MB used)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )
        }

        // 48dp accessible drag bar + steppers row
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Surface(
                onClick = {
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                    onCacheLimitChange((clampedLimit - stepMb).coerceAtLeast(minMb))
                },
                enabled = clampedLimit > minMb,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(40.dp)
                    .testTag("settings_cache_decrement_btn")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "−",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            BoxWithConstraints(
                contentAlignment = Alignment.CenterStart,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .semantics {
                        contentDescription = "Temporary cache limit slider"
                        stateDescription = "$clampedLimit megabytes, $cacheUsageMb megabytes used"
                        progressBarRangeInfo = ProgressBarRangeInfo(
                            current = clampedLimit.toFloat(),
                            range = minMb.toFloat()..maxMb.toFloat(),
                            steps = ((maxMb - minMb) / stepMb) - 1
                        )
                        setProgress { targetVal ->
                            val next = quantize(targetVal)
                            latestOnChange(next)
                            true
                        }
                    }
                    .pointerInput(Unit) {
                        detectTapGestures { offset ->
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val f = (offset.x / w).coerceIn(0f, 1f)
                            val next = quantize(minMb + f * (maxMb - minMb))
                            KimoHaptics.performSnapTick(view, latestHaptics)
                            latestOnChange(next)
                        }
                    }
                    .pointerInput(Unit) {
                        var lastEmitted = clampedLimit
                        detectHorizontalDragGestures(
                            onDragStart = { lastEmitted = clampedLimit },
                            onHorizontalDrag = { change, _ ->
                                change.consume()
                                val w = size.width.toFloat().coerceAtLeast(1f)
                                val f = (change.position.x / w).coerceIn(0f, 1f)
                                val next = quantize(minMb + f * (maxMb - minMb))
                                if (next != lastEmitted) {
                                    lastEmitted = next
                                    KimoHaptics.performSnapTick(view, latestHaptics)
                                    latestOnChange(next)
                                }
                            }
                        )
                    }
                    .testTag("settings_cache_limit_slider")
            ) {
                val trackWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
                val thumbSizeDp = 28.dp
                val thumbPx = with(density) { thumbSizeDp.toPx() }
                val usableW = (trackWidthPx - thumbPx).coerceAtLeast(1f)
                val thumbOffsetX = (fraction * usableW).roundToInt()

                // Track background
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(14.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f), CircleShape)
                ) {
                    // Active limit fill
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(fraction.coerceAtLeast(0.03f))
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.85f))
                    )
                    // Current usage marker inside track
                    if (usageFraction > 0.01f) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth((usageFraction * fraction).coerceIn(0.02f, 1f))
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.tertiary)
                        )
                    }
                }

                // High-contrast accessible grab thumb
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .offset { IntOffset(thumbOffsetX, 0) }
                        .size(thumbSizeDp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                        .border(2.5.dp, MaterialTheme.colorScheme.surface, CircleShape)
                ) {
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .height(10.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.onPrimary)
                    )
                }
            }

            Surface(
                onClick = {
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                    onCacheLimitChange((clampedLimit + stepMb).coerceAtMost(maxMb))
                },
                enabled = clampedLimit < maxMb,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(40.dp)
                    .testTag("settings_cache_increment_btn")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "+",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        // Quick preset chips for one-tap accessible selection
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(256 to "256 MB", 512 to "512 MB", 1024 to "1 GB", 2048 to "2 GB").forEach { (mb, label) ->
                StudioSelectableChip(
                    label = label,
                    selected = clampedLimit == mb,
                    onClick = { onCacheLimitChange(mb) },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "settings_cache_preset_$mb"
                )
            }
        }
    }
}

@Composable
private fun SettingsDrillDownRowCard(
    title: String,
    summary: String,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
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
                contentDescription = "Open $title",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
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
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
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
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun SettingsModelSlotRow(
    title: String,
    selectedLabel: String?,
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
