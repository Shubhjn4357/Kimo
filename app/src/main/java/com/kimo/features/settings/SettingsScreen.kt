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
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
import com.kimo.core.ui.icons.MediaIcons
import com.kimo.design.tokens.KimoHaptics
import java.io.File

private enum class SettingsPanelId(
    val title: String,
    val shortLabel: String,
    val icon: ImageVector,
    val sidebarParent: SettingsPanelId? = null
) {
    OVERVIEW("Studio", "Studio", AppIcons.Settings),
    PROFILE_DETAIL("Workflow Profile", "Profile", AppIcons.Sparkle, sidebarParent = OVERVIEW),
    APPEARANCE("Appearance & Theme", "Theme", AppIcons.Sparkle),
    ACCENT_COLOR("Studio Accent Color", "Accent", AppIcons.Sparkle, sidebarParent = APPEARANCE),
    MODELS("AI Models & Privacy", "Models", CameraIcons.Effects),
    VIDEO_AUDIO("Video & Audio Defaults", "Video", MediaIcons.FilmStrip),
    FORMAT_DEFAULTS("Capture & Export Format", "Format", MediaIcons.FilmStrip, sidebarParent = VIDEO_AUDIO),
    AUDIO_CLEANUP("Noise Clean & Audio", "Audio", AudioIcons.Waveform, sidebarParent = VIDEO_AUDIO),
    EDITOR("Editor & Performance", "Editor", EditorIcons.AspectRatio),
    STORAGE("Storage & Cache Manager", "Storage", AppIcons.Storage, sidebarParent = EDITOR),
    HARDWARE("Camera & Hardware", "Camera", CameraIcons.Camera),
    CAMERA_SOUNDS("Camera Sounds", "Sounds", AudioIcons.VolumeOn, sidebarParent = HARDWARE),
    DIAGNOSTICS("Camera Diagnostics", "Diag", CameraIcons.Camera, sidebarParent = HARDWARE),
    BACKUP("Backup & Help", "Backup", AppIcons.Info),
    CHANGELOG("What's New & Changelog", "Log", AppIcons.Info)
}

private val SIDEBAR_ROOT_PANELS = listOf(
    SettingsPanelId.OVERVIEW,
    SettingsPanelId.APPEARANCE,
    SettingsPanelId.EDITOR,
    SettingsPanelId.VIDEO_AUDIO,
    SettingsPanelId.HARDWARE,
    SettingsPanelId.MODELS,
    SettingsPanelId.STORAGE,
    SettingsPanelId.BACKUP,
    SettingsPanelId.CHANGELOG
)

/**
 * Multi-Panel / Drill-Down Sidebar Settings Screen:
 * - Zero redundant top/bottom black padding: fills the viewport cleanly edge-to-edge inside Scaffold.
 * - Left persistent sidebar rail (`settings_sidebar_panel`) + swappable middle scrollable region
 *   (`settings_drilldown_region`). Clicking any category row or nested sub-menu swaps the middle
 *   scrollable region cleanly onto a drill-down stack with a pinned Back button (`settings_stack_back_button`).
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
    var stackSerialized by rememberSaveable { mutableStateOf(SettingsPanelId.OVERVIEW.name) }
    var inspectedProfileId by rememberSaveable { mutableStateOf(CREATOR_WORKFLOW_PROFILES.first().id) }
    var storageRefreshNonce by remember { mutableIntStateOf(0) }

    val navStack: List<SettingsPanelId> = remember(stackSerialized) {
        stackSerialized
            .split(",")
            .mapNotNull { token -> SettingsPanelId.entries.firstOrNull { it.name == token } }
            .ifEmpty { listOf(SettingsPanelId.OVERVIEW) }
    }
    val activePanel = navStack.last()
    val canNavigateBack = navStack.size > 1

    fun pushPanel(target: SettingsPanelId) {
        KimoHaptics.performSnapTick(view, settings.hapticsEnabled)
        val next = if (navStack.lastOrNull() == target) navStack else navStack + target
        stackSerialized = next.joinToString(",") { it.name }
    }

    fun selectSidebarRoot(target: SettingsPanelId) {
        KimoHaptics.performSnapTick(view, settings.hapticsEnabled)
        stackSerialized = if (target == SettingsPanelId.OVERVIEW) {
            SettingsPanelId.OVERVIEW.name
        } else {
            "${SettingsPanelId.OVERVIEW.name},${target.name}"
        }
    }

    fun popPanel() {
        if (navStack.size > 1) {
            KimoHaptics.performSnapTick(view, settings.hapticsEnabled)
            stackSerialized = navStack.dropLast(1).joinToString(",") { it.name }
        }
    }

    BackHandler(enabled = canNavigateBack) {
        popPanel()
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
            CuratedAccentSwatches.firstOrNull { it.argb == settings.customAccentArgb }?.label ?: "Custom Tint"
        }
        else -> settings.accentPalette.label
    }

    val inspectedProfile = remember(inspectedProfileId) {
        CREATOR_WORKFLOW_PROFILES.firstOrNull { it.id == inspectedProfileId } ?: CREATOR_WORKFLOW_PROFILES.first()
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
            // Persistent Multi-Panel Sidebar Rail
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
                    val isSelected = activePanel == panel || activePanel.sidebarParent == panel
                    Surface(
                        onClick = { selectSidebarRoot(panel) },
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

            // Swappable Middle Scrollable Drill-Down Region
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .testTag("settings_drilldown_region")
            ) {
                // Pinned compact header with Back button & breadcrumb
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    if (canNavigateBack) {
                        Surface(
                            onClick = { popPanel() },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(38.dp)
                                .testTag("settings_stack_back_button")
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
                        val headerTitle = when (activePanel) {
                            SettingsPanelId.OVERVIEW -> stringResource(R.string.settings_title)
                            SettingsPanelId.PROFILE_DETAIL -> inspectedProfile.title
                            else -> activePanel.title
                        }
                        Text(
                            text = headerTitle,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val breadcrumb = when {
                            navStack.size > 2 -> navStack.dropLast(1).joinToString(" › ") { it.shortLabel }
                            canNavigateBack -> "${stringResource(R.string.settings_title)} › ${activePanel.shortLabel}"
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
                                CreatorWorkflowProfilesSection(
                                    settings = settings,
                                    onApplyProfile = { profile ->
                                        onDefaultAspectChange(profile.aspectPreset)
                                        onDefaultResolutionChange(profile.resolution)
                                        onDefaultFpsChange(profile.fps)
                                        onDefaultNoiseCleanChange(profile.noiseCleanEnabled)
                                        onDefaultNoisePresetChange(profile.noiseCleanPreset)
                                    },
                                    onInspectProfile = { profile ->
                                        inspectedProfileId = profile.id
                                        pushPanel(SettingsPanelId.PROFILE_DETAIL)
                                    }
                                )

                                SettingsCategoryHubRow(
                                    icon = AppIcons.Sparkle,
                                    iconTint = MaterialTheme.colorScheme.primary,
                                    title = stringResource(R.string.settings_section_theme),
                                    subtitle = "${settings.themeMode.label} • $activeAccentSummary",
                                    testTag = "settings_category_appearance",
                                    hapticsEnabled = settings.hapticsEnabled,
                                    onClick = { pushPanel(SettingsPanelId.APPEARANCE) }
                                )
                                SettingsCategoryHubRow(
                                    icon = EditorIcons.AspectRatio,
                                    iconTint = MaterialTheme.colorScheme.primary,
                                    title = "Editor & Performance",
                                    subtitle = "${settings.cacheLimitMb} MB cache • ${if (settings.optimizeForFasterEditing) "Fast proxies on" else "Full decode"}",
                                    testTag = "settings_category_editor",
                                    hapticsEnabled = settings.hapticsEnabled,
                                    onClick = { pushPanel(SettingsPanelId.EDITOR) }
                                )
                                SettingsCategoryHubRow(
                                    icon = MediaIcons.FilmStrip,
                                    iconTint = MaterialTheme.colorScheme.secondary,
                                    title = "Video & Audio Defaults",
                                    subtitle = "${settings.defaultAspectRatio.label} • ${settings.defaultResolution.label} • ${settings.defaultFps}fps",
                                    testTag = "settings_category_video_audio",
                                    hapticsEnabled = settings.hapticsEnabled,
                                    onClick = { pushPanel(SettingsPanelId.VIDEO_AUDIO) }
                                )
                                SettingsCategoryHubRow(
                                    icon = CameraIcons.Camera,
                                    iconTint = MaterialTheme.colorScheme.tertiary,
                                    title = "Camera Hardware, Sounds & Backup",
                                    subtitle = if (settings.cameraSoundsEnabled) "Sounds On • Sensor probe & JSON" else "Muted • Sensor probe & JSON",
                                    testTag = "settings_category_camera",
                                    hapticsEnabled = settings.hapticsEnabled,
                                    onClick = { pushPanel(SettingsPanelId.HARDWARE) }
                                )
                                SettingsCategoryHubRow(
                                    icon = CameraIcons.Effects,
                                    iconTint = MaterialTheme.colorScheme.primary,
                                    title = "AI Models & Privacy",
                                    subtitle = "Speech: ${selectedAsrModelLabel ?: "None"} • Vision: ${selectedVisionModelLabel ?: "None"}",
                                    testTag = "settings_category_models",
                                    hapticsEnabled = settings.hapticsEnabled,
                                    onClick = { pushPanel(SettingsPanelId.MODELS) }
                                )
                                SettingsCategoryHubRow(
                                    icon = AppIcons.Storage,
                                    iconTint = MaterialTheme.colorScheme.secondary,
                                    title = "Storage & Temp Cache",
                                    subtitle = "${settings.cacheLimitMb} MB limit • $cacheUsageMb MB used",
                                    testTag = "settings_category_storage",
                                    hapticsEnabled = settings.hapticsEnabled,
                                    onClick = { pushPanel(SettingsPanelId.STORAGE) }
                                )
                                SettingsCategoryHubRow(
                                    icon = AppIcons.Info,
                                    iconTint = MaterialTheme.colorScheme.tertiary,
                                    title = "What's New & Changelog",
                                    subtitle = "Installed ${BuildConfig.GIT_TAG_REF} • Release history",
                                    testTag = "settings_category_changelog",
                                    hapticsEnabled = settings.hapticsEnabled,
                                    onClick = { pushPanel(SettingsPanelId.CHANGELOG) }
                                )
                            }

                            SettingsPanelId.PROFILE_DETAIL -> {
                                CreatorWorkflowProfileDetailPage(
                                    profile = inspectedProfile,
                                    isSelected = inspectedProfile.isSelectedFor(settings),
                                    hapticsEnabled = settings.hapticsEnabled,
                                    onApplyProfile = {
                                        onDefaultAspectChange(inspectedProfile.aspectPreset)
                                        onDefaultResolutionChange(inspectedProfile.resolution)
                                        onDefaultFpsChange(inspectedProfile.fps)
                                        onDefaultNoiseCleanChange(inspectedProfile.noiseCleanEnabled)
                                        onDefaultNoisePresetChange(inspectedProfile.noiseCleanPreset)
                                    }
                                )
                            }

                            SettingsPanelId.APPEARANCE -> {
                                AppearanceCategoryPage(
                                    settings = settings,
                                    activeAccentSummary = activeAccentSummary,
                                    onThemeModeChange = onThemeModeChange,
                                    onDynamicColorChange = onDynamicColorChange,
                                    onOpenAccentColorSubPage = { pushPanel(SettingsPanelId.ACCENT_COLOR) },
                                    onHapticsChange = onHapticsChange,
                                    onReducedMotionChange = onReducedMotionChange
                                )
                            }

                            SettingsPanelId.ACCENT_COLOR -> {
                                AccentColorOptionPage(
                                    settings = settings,
                                    onDynamicColorChange = onDynamicColorChange,
                                    onAccentPaletteChange = onAccentPaletteChange,
                                    onCustomAccentChange = onCustomAccentChange
                                )
                            }

                            SettingsPanelId.MODELS -> {
                                ModelsPrivacyCategoryPage(
                                    settings = settings,
                                    selectedAsrModelLabel = selectedAsrModelLabel,
                                    selectedVisionModelLabel = selectedVisionModelLabel,
                                    onChooseAsrModel = onChooseAsrModel,
                                    onClearAsrModel = onClearAsrModel,
                                    onChooseVisionModel = onChooseVisionModel,
                                    onClearVisionModel = onClearVisionModel,
                                    onWifiOnlyChange = onWifiOnlyChange,
                                    onInferenceThreadsChange = onInferenceThreadsChange
                                )
                            }

                            SettingsPanelId.VIDEO_AUDIO -> {
                                VideoAudioCategoryPage(
                                    settings = settings,
                                    onOpenFormatDefaults = { pushPanel(SettingsPanelId.FORMAT_DEFAULTS) },
                                    onOpenAudioDefaults = { pushPanel(SettingsPanelId.AUDIO_CLEANUP) },
                                    onAutoSaveExportsToGalleryChange = onAutoSaveExportsToGalleryChange
                                )
                            }

                            SettingsPanelId.FORMAT_DEFAULTS -> {
                                FormatDefaultsOptionPage(
                                    settings = settings,
                                    onDefaultAspectChange = onDefaultAspectChange,
                                    onDefaultResolutionChange = onDefaultResolutionChange,
                                    onDefaultFpsChange = onDefaultFpsChange
                                )
                            }

                            SettingsPanelId.AUDIO_CLEANUP -> {
                                AudioCleanupOptionPage(
                                    settings = settings,
                                    onDefaultNoiseCleanChange = onDefaultNoiseCleanChange,
                                    onDefaultNoisePresetChange = onDefaultNoisePresetChange
                                )
                            }

                            SettingsPanelId.EDITOR -> {
                                EditorCategoryPage(
                                    settings = settings,
                                    cacheUsageMb = cacheUsageMb,
                                    onOptimizeForFasterEditingChange = onOptimizeForFasterEditingChange,
                                    onPreviewFrameRateCapChange = onPreviewFrameRateCapChange,
                                    onShowTimelineWaveformsChange = onShowTimelineWaveformsChange,
                                    onTimelineSnapChange = onTimelineSnapChange,
                                    onOpenStorageManager = { pushPanel(SettingsPanelId.STORAGE) }
                                )
                            }

                            SettingsPanelId.STORAGE -> {
                                StorageManagerOptionPage(
                                    settings = settings,
                                    storageStats = storageStats,
                                    onCacheLimitChange = onCacheLimitChange,
                                    onClearTemporaryCache = {
                                        onClearTemporaryCache()
                                        storageRefreshNonce++
                                    }
                                )
                            }

                            SettingsPanelId.HARDWARE -> {
                                CameraHardwareCategoryPage(
                                    settings = settings,
                                    cameraDiagnostics = cameraDiagnostics,
                                    onOpenCameraSounds = { pushPanel(SettingsPanelId.CAMERA_SOUNDS) },
                                    onOpenDiagnostics = { pushPanel(SettingsPanelId.DIAGNOSTICS) },
                                    onOpenBackupRestore = { pushPanel(SettingsPanelId.BACKUP) }
                                )
                            }

                            SettingsPanelId.CAMERA_SOUNDS -> {
                                CameraSoundsOptionPage(
                                    settings = settings,
                                    onCameraSoundsChange = onCameraSoundsChange,
                                    onCameraZoomSoundChange = onCameraZoomSoundChange,
                                    onCameraShutterSoundChange = onCameraShutterSoundChange,
                                    onCameraRecordSoundChange = onCameraRecordSoundChange,
                                    onCameraCountdownSoundChange = onCameraCountdownSoundChange
                                )
                            }

                            SettingsPanelId.DIAGNOSTICS -> {
                                CameraDiagnosticsOptionPage(
                                    cameraDiagnostics = cameraDiagnostics
                                )
                            }

                            SettingsPanelId.BACKUP -> {
                                BackupRestoreOptionPage(
                                    hapticsEnabled = settings.hapticsEnabled,
                                    settingsExportLauncher = settingsExportLauncher,
                                    settingsImportLauncher = settingsImportLauncher
                                )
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

                            SettingsPanelId.CHANGELOG -> {
                                ChangelogCategoryPage()
                            }
                        }

                        // Compact breathing space only — Scaffold innerPadding already reserves bottom nav height.
                        Spacer(modifier = Modifier.height(14.dp))
                    }
                }
            }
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
