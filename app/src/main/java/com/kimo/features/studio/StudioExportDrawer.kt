package com.kimo.features.studio
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.AudioIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.core.ui.icons.MediaIcons
import com.kimo.core.ui.icons.NavigationIcons

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import com.kimo.design.components.LocalStudioBorderless
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.kimo.R
import com.kimo.core.asr.SubtitleFormatter
import com.kimo.core.export.BasicMediaExporter
import com.kimo.core.export.DeviceCodecProber
import com.kimo.core.export.DeviceCodecProfile
import com.kimo.core.export.ExportBitrateTier
import com.kimo.core.export.ExportRenderProfile
import com.kimo.core.export.ExportState
import com.kimo.core.export.ExportVideoCodec
import com.kimo.core.export.SocialExportPresets
import com.kimo.core.media.AutoClipPipelineEngine
import com.kimo.core.model.AspectRatioPreset
import com.kimo.core.model.EditorProject
import com.kimo.core.model.ExportResolution
import com.kimo.core.model.TrackType
import com.kimo.core.translation.SubtitleDisplayMode
import com.kimo.design.components.StudioBorderlessButton
import com.kimo.design.components.StudioBottomDrawer
import com.kimo.design.components.StudioExpressiveButtonGroup
import com.kimo.design.components.StudioNotificationType
import com.kimo.design.components.StudioPrimaryPillButton
import com.kimo.design.components.StudioProgressBar
import com.kimo.design.components.StudioSecondaryButton
import com.kimo.design.components.StudioSettingSwitchRow
import com.kimo.design.components.StudioSlider
import com.kimo.design.components.StudioSurfaceCard
import com.kimo.design.tokens.KimoDesign
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoSpacing
import kotlin.math.roundToInt

@Composable
fun StudioExportDrawer(
    project: EditorProject,
    exportState: ExportState,
    deviceCapabilities: DeviceCodecProfile,
    subtitleDisplayMode: SubtitleDisplayMode,
    leadPreviewModel: Any? = null,
    hapticsEnabled: Boolean,
    missingAssetIds: Set<String> = emptySet(),
    onPersistExportSettings: (ExportRenderProfile) -> Unit = {},
    onSaveExportCopyToUri: (String, Uri) -> Unit = { _, _ -> },
    onToggleSubtitleBurnIn: (Boolean) -> Unit,
    onStartExport: (ExportRenderProfile) -> Unit,
    onCancelExport: () -> Unit,
    batchExportState: com.kimo.core.export.BatchExportState = com.kimo.core.export.BatchExportState.Idle,
    onStartBatchExport: (List<AspectRatioPreset>, ExportRenderProfile) -> Unit = { _, _ -> },
    onCancelBatchExport: () -> Unit = {},
    onSaveToGallery: (String) -> Unit,
    onShareExport: (String) -> Unit,
    onShowNotification: (String, StudioNotificationType) -> Unit,
    simpleStudioMode: Boolean = false,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    var showAdvancedOptions by remember { mutableStateOf(false) }
    var showBatchExportCard by remember(project.id, simpleStudioMode) { mutableStateOf(!simpleStudioMode) }
    var selectedBatchRatios by remember(project.id) {
        mutableStateOf(
            setOf(
                AspectRatioPreset.PORTRAIT_9_16,
                AspectRatioPreset.SQUARE_1_1,
                AspectRatioPreset.LANDSCAPE_16_9
            )
        )
    }

    androidx.compose.runtime.LaunchedEffect(exportState) {
        if (exportState is ExportState.Completed) {
            KimoHaptics.performConfirm(view, hapticsEnabled)
        }
    }
    var renderProfile by remember(project.id) {
        mutableStateOf(ExportRenderProfile.fromProject(project))
    }
    fun updateProfile(next: ExportRenderProfile) {
        renderProfile = next
        onPersistExportSettings(next)
    }

    val (safePreviewProfile, capabilityNotice) = remember(renderProfile, deviceCapabilities) {
        DeviceCodecProber.resolveSafeProfile(renderProfile, deviceCapabilities)
    }
    val (exportW, exportH) = remember(
        project.width,
        project.height,
        safePreviewProfile.resolution,
        safePreviewProfile.aspectRatioOverride
    ) {
        BasicMediaExporter.resolveExportDimensions(
            project = project,
            overrideResolution = safePreviewProfile.resolution,
            overrideAspectRatio = safePreviewProfile.aspectRatioOverride
        )
    }
    val effectiveVideoBitrateMbps = remember(exportW, exportH, safePreviewProfile) {
        DeviceCodecProber.computeTargetBitrateBps(
            width = exportW,
            height = exportH,
            fps = safePreviewProfile.fps,
            codec = safePreviewProfile.codec,
            tier = safePreviewProfile.bitrateTier,
            customBitrateMbps = safePreviewProfile.customVideoBitrateMbps,
            hdrEnabled = safePreviewProfile.hdrEnabled
        ) / 1_000_000f
    }
    val estimatedBytes = remember(project.durationUs, exportW, exportH, safePreviewProfile) {
        DeviceCodecProber.estimateOutputSizeBytes(
            durationUs = project.durationUs,
            width = exportW,
            height = exportH,
            fps = safePreviewProfile.fps,
            codec = safePreviewProfile.codec,
            tier = safePreviewProfile.bitrateTier,
            audioBitrateBps = safePreviewProfile.audioBitrateKbps * 1000,
            customBitrateMbps = safePreviewProfile.customVideoBitrateMbps,
            hdrEnabled = safePreviewProfile.hdrEnabled
        )
    }
    val activeVisualLayers = remember(project.tracks) {
        project.tracks.count {
            (it.type == TrackType.VIDEO || it.type == TrackType.OVERLAY || it.type == TrackType.IMAGE) &&
                it.visible && it.clips.isNotEmpty()
        }
    }

    var pendingSaveAsSourcePath by remember { mutableStateOf<String?>(null) }
    val saveAsMp4Launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("video/mp4")
    ) { uri ->
        val src = pendingSaveAsSourcePath
        pendingSaveAsSourcePath = null
        if (uri != null && !src.isNullOrBlank()) {
            onSaveExportCopyToUri(src, uri)
        }
    }

    val exportSrtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/x-subrip")
    ) { uri ->
        if (uri != null) {
            val srt = SubtitleFormatter.toSrt(project.subtitles, displayMode = subtitleDisplayMode)
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { it.write(srt.toByteArray(Charsets.UTF_8)) }
            }.onSuccess {
                onShowNotification("Exported .SRT sidecar subtitles.", StudioNotificationType.SUCCESS)
            }.onFailure {
                onShowNotification("Unable to write .SRT file.", StudioNotificationType.WARNING)
            }
        }
    }

    val exportVttLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/vtt")
    ) { uri ->
        if (uri != null) {
            val vtt = SubtitleFormatter.toVtt(project.subtitles, displayMode = subtitleDisplayMode)
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { it.write(vtt.toByteArray(Charsets.UTF_8)) }
            }.onSuccess {
                onShowNotification("Exported .VTT sidecar subtitles.", StudioNotificationType.SUCCESS)
            }.onFailure {
                onShowNotification("Unable to write .VTT file.", StudioNotificationType.WARNING)
            }
        }
    }

    val isBatchRunning = batchExportState is com.kimo.core.export.BatchExportState.Running
    val isExporting = exportState is ExportState.Exporting || isBatchRunning

    StudioBottomDrawer(onDismiss = { if (!isExporting) onDismiss() }) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
        ) {
            Text(
                text = if (isExporting) "Generating Video" else stringResource(R.string.studio_export_title),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = NavigationIcons.AiModels,
                    contentDescription = null,
                    tint = KimoDesign.colors.info,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = deviceCapabilities.summaryLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = KimoDesign.colors.info,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(KimoSpacing.md))

            if (!isExporting) {
                StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = MediaIcons.FilmSlate,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column {
                                Text(
                                    text = project.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val estMb = estimatedBytes / (1024.0 * 1024.0)
                                val hdrSuffix = if (safePreviewProfile.hdrEnabled) " • HDR10" else ""
                                Text(
                                    text = String.format(
                                        "%d×%d • %dfps • %.1f Mbps • %s%s • ~%.1f MB",
                                        exportW,
                                        exportH,
                                        safePreviewProfile.fps,
                                        effectiveVideoBitrateMbps,
                                        safePreviewProfile.codec.shortLabel,
                                        hdrSuffix,
                                        estMb
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Text(
                            text = "${activeVisualLayers.coerceAtLeast(1)}L",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = KimoDesign.colors.success
                        )
                    }
                }

                // One-tap social & delivery presets
                var activeSocialPresetId by remember(project.id) { mutableStateOf<String?>(null) }
                Spacer(modifier = Modifier.height(KimoSpacing.sm))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .testTag("export_social_presets_row"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SocialExportPresets.ALL.forEach { preset ->
                        val selected = activeSocialPresetId == preset.id || (
                            activeSocialPresetId == null &&
                                renderProfile.resolution == preset.resolution &&
                                renderProfile.fps == preset.fps &&
                                renderProfile.codec == preset.codec &&
                                (preset.maxFileSizeMb == null) == (renderProfile.customVideoBitrateMbps == null)
                            )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            border = if (selected) {
                                BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                            } else if (!LocalStudioBorderless.current) {
                                BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant)
                            } else {
                                null
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    activeSocialPresetId = preset.id
                                    updateProfile(
                                        SocialExportPresets.applyPreset(
                                            current = renderProfile,
                                            preset = preset,
                                            durationUs = project.durationUs
                                        )
                                    )
                                }
                                .testTag("export_preset_${preset.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = preset.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    maxLines = 1
                                )
                                Text(
                                    text = preset.badge,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                // Pre-export Safe-Zone Check warning for Reels/Shorts/TikTok overlays
                val safeZoneWarnings = remember(
                    project.depthTypography,
                    project.depthTypographyItems,
                    project.subtitles,
                    project.subtitleStyle,
                    project.tracks
                ) {
                    SocialExportPresets.checkSafeZoneViolations(project)
                }
                if (safeZoneWarnings.isNotEmpty() && exportState !is ExportState.Completed) {
                    Spacer(modifier = Modifier.height(KimoSpacing.sm))
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = KimoDesign.colors.warning.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, KimoDesign.colors.warning.copy(alpha = 0.42f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("export_safe_zone_warning_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = "Safe-Zone Check (${safeZoneWarnings.size})",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = KimoDesign.colors.warning
                            )
                            safeZoneWarnings.forEach { warning ->
                                Text(
                                    text = "• $warning",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            if (missingAssetIds.isNotEmpty() && !isExporting && exportState !is ExportState.Completed) {
                Spacer(modifier = Modifier.height(KimoSpacing.sm))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = KimoDesign.colors.warning.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, KimoDesign.colors.warning.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("export_missing_media_warning")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = AppIcons.Warning,
                            contentDescription = null,
                            tint = KimoDesign.colors.warning,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "${missingAssetIds.size} media file(s) missing or moved. Relink them in Media Library before exporting for complete visuals.",
                            style = MaterialTheme.typography.labelSmall,
                            color = KimoDesign.colors.warning
                        )
                    }
                }
            }

            // Clean Default Export Options + Collapsible Advanced Settings
            if (!isExporting && exportState !is ExportState.Completed) {
                Spacer(modifier = Modifier.height(KimoSpacing.sm))

                Text(
                    text = "Video Size",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                StudioExpressiveButtonGroup(
                    items = ExportResolution.entries,
                    selectedItem = renderProfile.resolution,
                    labelFor = { res ->
                        if (deviceCapabilities.supportsResolutionAnyCodec(res)) res.label else "${res.label}*"
                    },
                    onSelect = { chosen ->
                        updateProfile(renderProfile.copy(resolution = chosen))
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTagPrefix = "export_resolution"
                )

                Spacer(modifier = Modifier.height(KimoSpacing.sm))
                Text(
                    text = "Video Quality",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                StudioExpressiveButtonGroup(
                    items = ExportBitrateTier.entries,
                    selectedItem = renderProfile.bitrateTier,
                    labelFor = { it.label },
                    onSelect = { chosenTier ->
                        updateProfile(
                            renderProfile.copy(
                                bitrateTier = chosenTier,
                                customVideoBitrateMbps = null
                            )
                        )
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTagPrefix = "export_quality"
                )

                Spacer(modifier = Modifier.height(KimoSpacing.sm))

                StudioSettingSwitchRow(
                    title = "Clean background noise",
                    leadingIcon = AudioIcons.Waveform,
                    leadingIconTint = KimoDesign.colors.trackAudio,
                    checked = renderProfile.includeCleanedAudio,
                    onCheckedChange = { enabled ->
                        updateProfile(renderProfile.copy(includeCleanedAudio = enabled))
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "export_drawer_noise_clean_switch"
                )
                Spacer(modifier = Modifier.height(6.dp))

                if (project.subtitles.isNotEmpty()) {
                    StudioSettingSwitchRow(
                        title = "Show captions on video (${project.subtitles.size})",
                        leadingIcon = EditorIcons.Subtitles,
                        leadingIconTint = KimoDesign.colors.trackSubtitle,
                        checked = renderProfile.burnInSubtitles,
                        onCheckedChange = { enabled ->
                            updateProfile(renderProfile.copy(burnInSubtitles = enabled))
                            onToggleSubtitleBurnIn(enabled)
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "export_drawer_burn_in_switch"
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                }

                StudioSettingSwitchRow(
                    title = "Save to gallery (Movies/Kimo Editor)",
                    leadingIcon = MediaIcons.Download,
                    leadingIconTint = KimoDesign.colors.success,
                    checked = renderProfile.autoSaveToGallery,
                    onCheckedChange = { enabled ->
                        updateProfile(renderProfile.copy(autoSaveToGallery = enabled))
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "export_drawer_auto_save_switch"
                )

                Spacer(modifier = Modifier.height(KimoSpacing.xs))
                StudioBorderlessButton(
                    text = if (showAdvancedOptions) {
                        "Hide advanced options"
                    } else {
                        "Advanced (${safePreviewProfile.codec.shortLabel} • ${safePreviewProfile.fps}fps)"
                    },
                    leadingIcon = if (showAdvancedOptions) AppIcons.ExpandLess else AppIcons.ExpandMore,
                    onClick = { showAdvancedOptions = !showAdvancedOptions },
                    hapticsEnabled = hapticsEnabled,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "export_advanced_toggle"
                )

                AnimatedVisibility(visible = showAdvancedOptions) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = KimoSpacing.xs),
                        verticalArrangement = Arrangement.spacedBy(KimoSpacing.sm)
                    ) {
                        Text(
                            text = "Video Format (MP4)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        StudioExpressiveButtonGroup(
                            items = ExportVideoCodec.entries,
                            selectedItem = renderProfile.codec,
                            labelFor = { codec ->
                                if (codec == ExportVideoCodec.HEVC && !deviceCapabilities.supportsHevc) {
                                    "HEVC (N/A)"
                                } else {
                                    codec.shortLabel
                                }
                            },
                            onSelect = { chosen ->
                                updateProfile(renderProfile.copy(codec = chosen))
                            },
                            hapticsEnabled = hapticsEnabled,
                            testTagPrefix = "export_codec"
                        )

                        val fpsOptions = listOf(24, 25, 30, 50, 60, 120)
                        Text(
                            text = "Smoothness (Frame Rate)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        StudioExpressiveButtonGroup(
                            items = fpsOptions,
                            selectedItem = if (renderProfile.fps in fpsOptions) renderProfile.fps else 30,
                            labelFor = { fps ->
                                val maxAllowed = if (deviceCapabilities.supports120fps) {
                                    maxOf(deviceCapabilities.maxSupportedFps, 120)
                                } else {
                                    deviceCapabilities.maxSupportedFps
                                }
                                if (fps > maxAllowed) "${fps}fps*" else "${fps}fps"
                            },
                            onSelect = { chosenFps ->
                                updateProfile(renderProfile.copy(fps = chosenFps))
                            },
                            hapticsEnabled = hapticsEnabled,
                            testTagPrefix = "export_fps"
                        )

                        StudioSettingSwitchRow(
                            title = if (deviceCapabilities.supportsHdr10Hevc) {
                                "10-bit HDR10 Color (HEVC)"
                            } else {
                                "10-bit HDR10 (Auto SDR fallback)"
                            },
                            leadingIcon = AppIcons.Sparkle,
                            leadingIconTint = if (deviceCapabilities.supportsHdr10Hevc) {
                                KimoDesign.colors.info
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            checked = renderProfile.hdrEnabled,
                            onCheckedChange = { enabled ->
                                val nextCodec = if (enabled && deviceCapabilities.supportsHevc) {
                                    ExportVideoCodec.HEVC
                                } else {
                                    renderProfile.codec
                                }
                                updateProfile(renderProfile.copy(hdrEnabled = enabled, codec = nextCodec))
                            },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "export_hdr_switch"
                        )

                        val aspectChoices: List<AspectRatioPreset?> = listOf(
                            null,
                            AspectRatioPreset.PORTRAIT_9_16,
                            AspectRatioPreset.SOCIAL_4_5,
                            AspectRatioPreset.SQUARE_1_1,
                            AspectRatioPreset.LANDSCAPE_16_9
                        )
                        Text(
                            text = "Aspect Ratio",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        StudioExpressiveButtonGroup(
                            items = aspectChoices,
                            selectedItem = renderProfile.aspectRatioOverride,
                            labelFor = { preset -> preset?.label ?: "Project (${project.aspectRatio.label})" },
                            onSelect = { chosenAspect ->
                                updateProfile(renderProfile.copy(aspectRatioOverride = chosenAspect))
                            },
                            hapticsEnabled = hapticsEnabled,
                            testTagPrefix = "export_aspect"
                        )

                        StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = EditorIcons.Tune,
                                        contentDescription = null,
                                        tint = KimoDesign.colors.info,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = if (renderProfile.customVideoBitrateMbps == null) {
                                            String.format("Video Clarity • Auto (%.1f Mbps)", effectiveVideoBitrateMbps)
                                        } else {
                                            String.format("Video Clarity • Custom (%.1f Mbps)", effectiveVideoBitrateMbps)
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                if (renderProfile.customVideoBitrateMbps != null) {
                                    StudioBorderlessButton(
                                        text = "Auto",
                                        onClick = {
                                            updateProfile(renderProfile.copy(customVideoBitrateMbps = null))
                                        },
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "export_bitrate_reset_auto"
                                    )
                                }
                            }
                            StudioSlider(
                                label = "",
                                valueText = "",
                                value = effectiveVideoBitrateMbps.coerceIn(2f, 80f),
                                onValueChange = { mbps ->
                                    val snapped = (mbps * 2f).roundToInt() / 2f
                                    updateProfile(renderProfile.copy(customVideoBitrateMbps = snapped))
                                },
                                valueRange = 2f..80f,
                                compact = true,
                                hapticsEnabled = hapticsEnabled,
                                testTag = "export_custom_bitrate_slider"
                            )

                            Spacer(modifier = Modifier.height(4.dp))
                            val audioBitrates = listOf(128, 192, 320)
                            Text(
                                text = "Sound Quality",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            StudioExpressiveButtonGroup(
                                items = audioBitrates,
                                selectedItem = if (renderProfile.audioBitrateKbps in audioBitrates) {
                                    renderProfile.audioBitrateKbps
                                } else {
                                    192
                                },
                                labelFor = { "${it} kbps" },
                                onSelect = { kbps ->
                                    updateProfile(renderProfile.copy(audioBitrateKbps = kbps))
                                },
                                hapticsEnabled = hapticsEnabled,
                                testTagPrefix = "export_audio_bitrate"
                            )
                        }
                    }
                }

                if (capabilityNotice != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = capabilityNotice,
                        style = MaterialTheme.typography.labelSmall,
                        color = KimoDesign.colors.warning
                    )
                }
            }

            Spacer(modifier = Modifier.height(KimoSpacing.md))

            when (exportState) {
                ExportState.Idle, ExportState.Cancelled -> {
                    if (exportState is ExportState.Cancelled) {
                        Text(
                            text = "Export cancelled. Adjust your custom config or restart anytime.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(KimoSpacing.sm))
                    }
                    StudioPrimaryPillButton(
                        text = stringResource(R.string.studio_export_start),
                        leadingIcon = MediaIcons.FilmSlate,
                        onClick = { onStartExport(safePreviewProfile) },
                        hapticsEnabled = hapticsEnabled,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "export_drawer_start_button"
                    )

                    Spacer(modifier = Modifier.height(KimoSpacing.sm))

                    if (simpleStudioMode && !showBatchExportCard) {
                        StudioBorderlessButton(
                            text = "Multi-ratio batch export (9:16, 1:1, 16:9, 4:5)",
                            leadingIcon = EditorIcons.AspectRatio,
                            onClick = { showBatchExportCard = true },
                            hapticsEnabled = hapticsEnabled,
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "export_batch_reveal_button"
                        )
                    }

                    AnimatedVisibility(visible = showBatchExportCard || !simpleStudioMode) {
                        // Batch Multi-Ratio Export & Auto-Adapt Card
                        StudioSurfaceCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("export_batch_ratio_card")
                        ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = EditorIcons.AspectRatio,
                                    contentDescription = "Batch multi-ratio export",
                                    tint = KimoDesign.colors.info,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Batch Multi-Ratio Auto-Adapt",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Text(
                                text = "Auto-reframes behind-subject titles & captions across selected formats in one run.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            val batchPresets = listOf(
                                AspectRatioPreset.PORTRAIT_9_16 to "9:16 Reels",
                                AspectRatioPreset.SQUARE_1_1 to "1:1 Square",
                                AspectRatioPreset.LANDSCAPE_16_9 to "16:9 Wide",
                                AspectRatioPreset.SOCIAL_4_5 to "4:5 Feed"
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                batchPresets.forEach { (preset, chipLabel) ->
                                    val chosen = preset in selectedBatchRatios
                                    Surface(
                                        onClick = {
                                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                                            selectedBatchRatios = if (chosen && selectedBatchRatios.size > 1) {
                                                selectedBatchRatios - preset
                                            } else {
                                                selectedBatchRatios + preset
                                            }
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (chosen) {
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainerHigh
                                        },
                                        border = BorderStroke(
                                            1.dp,
                                            if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(40.dp)
                                            .testTag("batch_ratio_chip_${preset.name.lowercase()}")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = chipLabel.substringBefore(" "),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                            StudioSecondaryButton(
                                text = "Batch Export ${selectedBatchRatios.size} Formats",
                                leadingIcon = MediaIcons.FilmStrip,
                                onClick = {
                                    val ordered = listOf(
                                        AspectRatioPreset.PORTRAIT_9_16,
                                        AspectRatioPreset.SQUARE_1_1,
                                        AspectRatioPreset.LANDSCAPE_16_9,
                                        AspectRatioPreset.SOCIAL_4_5
                                    ).filter { it in selectedBatchRatios }
                                    onStartBatchExport(ordered, safePreviewProfile)
                                },
                                hapticsEnabled = hapticsEnabled,
                                modifier = Modifier.fillMaxWidth(),
                                testTag = "export_batch_start_button"
                            )
                        }
                    }
                    }
                }

                is ExportState.Exporting -> {
                    LiveExportGenerationPreviewCard(
                        project = project,
                        leadPreviewModel = leadPreviewModel,
                        exportState = exportState,
                        exportW = exportW,
                        exportH = exportH,
                        profile = safePreviewProfile,
                        videoBitrateMbps = effectiveVideoBitrateMbps
                    )
                    Spacer(modifier = Modifier.height(KimoSpacing.md))
                    StudioBorderlessButton(
                        text = stringResource(R.string.studio_export_cancel),
                        leadingIcon = AppIcons.Close,
                        tint = KimoDesign.colors.destructive,
                        onClick = onCancelExport,
                        hapticsEnabled = hapticsEnabled,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "export_drawer_cancel_button"
                    )
                }

                is ExportState.Completed -> {
                    StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = AppIcons.Verified,
                                contentDescription = null,
                                tint = KimoDesign.colors.success,
                                modifier = Modifier.size(22.dp)
                            )
                            Column {
                                val mb = exportState.fileSizeBytes / (1024.0 * 1024.0)
                                Text(
                                    text = if (exportState.savedToGallery) {
                                        String.format("Saved to Device • %.2f MB", mb)
                                    } else {
                                        String.format("Export Ready • %.2f MB", mb)
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = KimoDesign.colors.success
                                )
                                val reportLine = exportState.verifiedReport?.summaryLine
                                    ?: "Verified MP4 • ${exportState.appliedProfile.codec.shortLabel} + AAC"
                                Text(
                                    text = reportLine,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (exportState.savedToGallery) {
                                    Text(
                                        text = "Location: Movies/Kimo Editor",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = KimoDesign.colors.info
                                    )
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(KimoSpacing.md))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(KimoSpacing.sm)
                    ) {
                        StudioSecondaryButton(
                            text = if (exportState.savedToGallery) "Save Copy" else stringResource(R.string.studio_export_save_gallery),
                            leadingIcon = MediaIcons.Download,
                            onClick = { onSaveToGallery(exportState.outputFilePath) },
                            hapticsEnabled = hapticsEnabled,
                            modifier = Modifier.weight(1f),
                            testTag = "export_save_gallery_button"
                        )
                        StudioPrimaryPillButton(
                            text = stringResource(R.string.studio_export_share),
                            leadingIcon = MediaIcons.Share,
                            onClick = { onShareExport(exportState.outputFilePath) },
                            hapticsEnabled = hapticsEnabled,
                            modifier = Modifier.weight(1f),
                            testTag = "export_share_button"
                        )
                    }
                    Spacer(modifier = Modifier.height(KimoSpacing.xs))
                    val safeFileName = project.name.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "kimo_export" }
                    StudioSecondaryButton(
                        text = "Save to Custom Folder…",
                        leadingIcon = MediaIcons.FolderOpen,
                        onClick = {
                            pendingSaveAsSourcePath = exportState.outputFilePath
                            saveAsMp4Launcher.launch("${safeFileName}.mp4")
                        },
                        hapticsEnabled = hapticsEnabled,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "export_save_as_folder_button"
                    )
                    if (project.subtitles.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(KimoSpacing.sm))
                        val baseName = project.name.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "kimo_captions" }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(KimoSpacing.sm)
                        ) {
                            StudioSecondaryButton(
                                text = "Save .SRT",
                                leadingIcon = EditorIcons.Subtitles,
                                onClick = { exportSrtLauncher.launch("$baseName.srt") },
                                hapticsEnabled = hapticsEnabled,
                                modifier = Modifier.weight(1f),
                                testTag = "export_sidecar_srt_button"
                            )
                            StudioSecondaryButton(
                                text = "Save .VTT",
                                leadingIcon = EditorIcons.Subtitles,
                                onClick = { exportVttLauncher.launch("$baseName.vtt") },
                                hapticsEnabled = hapticsEnabled,
                                modifier = Modifier.weight(1f),
                                testTag = "export_sidecar_vtt_button"
                            )
                        }
                    }
                }

                is ExportState.Failed -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = AppIcons.Warning,
                            contentDescription = null,
                            tint = KimoDesign.colors.destructive
                        )
                        Text(
                            text = exportState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = KimoDesign.colors.destructive
                        )
                    }
                    Spacer(modifier = Modifier.height(KimoSpacing.md))
                    if (exportState.canRetryWithSafeFallback) {
                        StudioPrimaryPillButton(
                            text = "Try Safe Mode (Compatible 1080p)",
                            leadingIcon = AppIcons.CheckCircleFilled,
                            onClick = {
                                val safe = DeviceCodecProber.safeFallbackProfile(renderProfile)
                                renderProfile = safe
                                onStartExport(safe)
                            },
                            hapticsEnabled = hapticsEnabled,
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "export_safe_fallback_button"
                        )
                        Spacer(modifier = Modifier.height(KimoSpacing.xs))
                        StudioBorderlessButton(
                            text = "Try Again",
                            onClick = { onStartExport(safePreviewProfile) },
                            hapticsEnabled = hapticsEnabled,
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "export_retry_button"
                        )
                    } else {
                        StudioPrimaryPillButton(
                            text = "Try Again",
                            onClick = { onStartExport(safePreviewProfile) },
                            hapticsEnabled = hapticsEnabled,
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "export_retry_button"
                        )
                    }
                }
            }

            // Live Batch Export Progress & Multi-File Output Cards
            when (batchExportState) {
                is com.kimo.core.export.BatchExportState.Running -> {
                    Spacer(modifier = Modifier.height(KimoSpacing.md))
                    StudioSurfaceCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("export_batch_running_card")
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Batch ${batchExportState.currentIndex}/${batchExportState.totalCount}: Exporting ${batchExportState.currentRatio.label} (${batchExportState.currentProgressPercent}%)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            StudioProgressBar(
                                progress = (batchExportState.currentProgressPercent / 100f).coerceIn(0f, 1f),
                                modifier = Modifier.fillMaxWidth()
                            )
                            StudioBorderlessButton(
                                text = "Cancel Batch Export",
                                leadingIcon = AppIcons.Close,
                                tint = KimoDesign.colors.destructive,
                                onClick = onCancelBatchExport,
                                hapticsEnabled = hapticsEnabled,
                                modifier = Modifier.fillMaxWidth(),
                                testTag = "export_batch_cancel_button"
                            )
                        }
                    }
                }

                is com.kimo.core.export.BatchExportState.Completed -> {
                    Spacer(modifier = Modifier.height(KimoSpacing.md))
                    StudioSurfaceCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("export_batch_completed_card")
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Batch Export Ready (${batchExportState.outputs.size} MP4s)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = KimoDesign.colors.success
                            )
                            batchExportState.outputs.forEach { item ->
                                val mb = item.fileSizeBytes / (1024.0 * 1024.0)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${item.aspectRatio.label} • ${String.format("%.1f MB", mb)}",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = if (item.savedToGallery) "Saved to Movies/Kimo Editor" else "Ready to save or share",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        StudioBorderlessButton(
                                            text = "Save",
                                            onClick = { onSaveToGallery(item.outputFilePath) },
                                            hapticsEnabled = hapticsEnabled,
                                            testTag = "batch_save_${item.aspectRatio.name.lowercase()}"
                                        )
                                        StudioBorderlessButton(
                                            text = "Share",
                                            onClick = { onShareExport(item.outputFilePath) },
                                            hapticsEnabled = hapticsEnabled,
                                            testTag = "batch_share_${item.aspectRatio.name.lowercase()}"
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                is com.kimo.core.export.BatchExportState.Failed -> {
                    Spacer(modifier = Modifier.height(KimoSpacing.sm))
                    Text(
                        text = batchExportState.message,
                        style = MaterialTheme.typography.labelSmall,
                        color = KimoDesign.colors.destructive
                    )
                }

                com.kimo.core.export.BatchExportState.Idle -> Unit
            }

            Spacer(modifier = Modifier.height(KimoSpacing.md))
        }
    }
}

@Composable
private fun LiveExportGenerationPreviewCard(
    project: EditorProject,
    leadPreviewModel: Any?,
    exportState: ExportState.Exporting,
    exportW: Int,
    exportH: Int,
    profile: ExportRenderProfile,
    videoBitrateMbps: Float
) {
    val transition = rememberInfiniteTransition(label = "export_live_preview")
    val sheenProgress by transition.animateFloat(
        initialValue = -0.35f,
        targetValue = 1.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "export_sheen"
    )
    val zoomPulse by transition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.055f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "export_zoom_pulse"
    )

    val aspectRatio = (project.width.toFloat() / project.height.toFloat().coerceAtLeast(1f))
        .coerceIn(0.56f, 1.8f)
    val totalFrames = ((project.durationUs / 1_000_000.0) * profile.fps).roundToInt().coerceAtLeast(1)
    val renderedFrames = ((exportState.progressPercent / 100.0) * totalFrames).roundToInt().coerceIn(0, totalFrames)
    val elapsedSec = (exportState.elapsedMs / 1000L).coerceAtLeast(0L)
    val elapsedText = String.format("%d:%02d", elapsedSec / 60L, elapsedSec % 60L)
    val etaText = exportState.estimatedRemainingMs?.let { remMs ->
        val remSec = (remMs / 1000L).coerceAtLeast(1L)
        "~${remSec}s left"
    } ?: "Estimating…"
    val activeSubCue = remember(project.subtitles, exportState.progressPercent) {
        if (project.subtitles.isEmpty()) null else {
            val targetUs = ((exportState.progressPercent / 100.0) * project.durationUs).toLong()
            project.subtitles.firstOrNull { targetUs in it.startUs..it.endUs } ?: project.subtitles.first()
        }
    }

    StudioSurfaceCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("export_live_generating_preview")
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Smooth Studio Live Render Viewport
            BoxWithConstraints(
                modifier = Modifier
                    .widthIn(max = 260.dp)
                    .heightIn(max = 216.dp)
                    .aspectRatio(aspectRatio)
                    .clip(RoundedCornerShape(18.dp))
                    .background(KimoDesign.colors.mediaStageBackground),
                contentAlignment = Alignment.Center
            ) {
                val previewWpx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                val previewHpx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
                if (leadPreviewModel != null) {
                    AsyncImage(
                        model = leadPreviewModel,
                        contentDescription = "Generating video frame preview",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = zoomPulse
                                scaleY = zoomPulse
                            }
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(KimoDesign.colors.elevatedBackground)
                            .border(
                                width = 1.dp,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                                shape = RoundedCornerShape(18.dp)
                            )
                    )
                }

                // Crisp angled optical glass sweep without gradient blur
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val cx = sheenProgress * w
                    drawLine(
                        color = Color.White.copy(alpha = 0.08f),
                        start = Offset(cx - w * 0.14f, 0f),
                        end = Offset(cx + w * 0.14f, h),
                        strokeWidth = (w * 0.16f).coerceAtLeast(12f)
                    )
                }

                // Live subtitle preview inside generating frame
                if (activeSubCue != null && project.subtitleStyle.burnInOnExport) {
                    val targetUs = ((exportState.progressPercent / 100.0) * project.durationUs).toLong()
                        .coerceIn(activeSubCue.startUs, activeSubCue.endUs)
                    val frame = com.kimo.core.subtitles.SubtitleStyleEngine.evaluateRenderFrame(
                        cue = activeSubCue,
                        playheadUs = targetUs,
                        style = project.subtitleStyle,
                        displayMode = com.kimo.core.translation.SubtitleDisplayMode.ORIGINAL
                    )
                    val verticalBias = (project.subtitleStyle.verticalPosition.coerceIn(0.12f, 0.90f) * 2f - 1f)
                        .coerceIn(-0.82f, 0.86f)
                    KimoAnimatedSubtitleOverlay(
                        frame = frame,
                        style = project.subtitleStyle,
                        frameWidthPx = previewWpx,
                        frameHeightPx = previewHpx,
                        modifier = Modifier.align(BiasAlignment(0f, verticalBias))
                    )
                }

                // Clean frosted progress chip + bottom hairline progress
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.62f),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                ) {
                    Text(
                        text = "${exportState.progressPercent}% • $renderedFrames/$totalFrames",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth((exportState.progressPercent / 100f).coerceIn(0.03f, 1f))
                        .height(3.dp)
                        .background(MaterialTheme.colorScheme.primary)
                )
            }

            Spacer(modifier = Modifier.height(KimoSpacing.md))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = exportState.stageLabel,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "${exportState.progressPercent}%",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = String.format(
                    "%d×%d • %dfps • %.1f Mbps • %s • %dk AAC",
                    exportW,
                    exportH,
                    profile.fps,
                    videoBitrateMbps,
                    profile.codec.shortLabel,
                    profile.audioBitrateKbps
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth()
            )

            if (exportState.fallbackNotice != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = exportState.fallbackNotice,
                    style = MaterialTheme.typography.labelSmall,
                    color = KimoDesign.colors.warning,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(modifier = Modifier.height(KimoSpacing.sm))
            StudioProgressBar(
                progress = (exportState.progressPercent / 100f).coerceIn(0.02f, 1f),
                height = 8.dp,
                fillColor = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Elapsed $elapsedText",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = etaText,
                    style = MaterialTheme.typography.labelMedium,
                    color = KimoDesign.colors.info
                )
            }
        }
    }
}
