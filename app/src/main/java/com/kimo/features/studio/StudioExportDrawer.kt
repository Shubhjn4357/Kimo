package com.kimo.features.studio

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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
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
import com.kimo.core.media.AutoClipPipelineEngine
import com.kimo.core.model.EditorProject
import com.kimo.core.model.ExportResolution
import com.kimo.core.model.TrackType
import com.kimo.core.translation.SubtitleDisplayMode
import com.kimo.design.components.StudioBorderlessButton
import com.kimo.design.components.StudioBottomDrawer
import com.kimo.design.components.StudioExpressiveButtonGroup
import com.kimo.design.components.StudioNotificationType
import com.kimo.design.components.StudioPrimaryPillButton
import com.kimo.design.components.StudioSecondaryButton
import com.kimo.design.components.StudioSettingSwitchRow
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
    onToggleSubtitleBurnIn: (Boolean) -> Unit,
    onStartExport: (ExportRenderProfile) -> Unit,
    onCancelExport: () -> Unit,
    onSaveToGallery: (String) -> Unit,
    onShareExport: (String) -> Unit,
    onShowNotification: (String, StudioNotificationType) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    var showAdvancedOptions by remember { mutableStateOf(false) }

    androidx.compose.runtime.LaunchedEffect(exportState) {
        if (exportState is ExportState.Completed) {
            KimoHaptics.performConfirm(view, hapticsEnabled)
        }
    }
    var renderProfile by remember(project.id) {
        mutableStateOf(
            ExportRenderProfile(
                codec = ExportVideoCodec.H264,
                resolution = project.targetResolution,
                fps = project.frameRateNumerator.coerceIn(24, 60),
                bitrateTier = ExportBitrateTier.HIGH,
                customVideoBitrateMbps = null,
                audioBitrateKbps = 192,
                burnInSubtitles = project.subtitleStyle.burnInOnExport,
                includeCleanedAudio = true,
                autoSaveToGallery = true
            )
        )
    }

    val (safePreviewProfile, capabilityNotice) = remember(renderProfile, deviceCapabilities) {
        DeviceCodecProber.resolveSafeProfile(renderProfile, deviceCapabilities)
    }
    val (exportW, exportH) = remember(project.width, project.height, safePreviewProfile.resolution) {
        BasicMediaExporter.resolveExportDimensions(project, safePreviewProfile.resolution)
    }
    val effectiveVideoBitrateMbps = remember(exportW, exportH, safePreviewProfile) {
        DeviceCodecProber.computeTargetBitrateBps(
            width = exportW,
            height = exportH,
            fps = safePreviewProfile.fps,
            codec = safePreviewProfile.codec,
            tier = safePreviewProfile.bitrateTier,
            customBitrateMbps = safePreviewProfile.customVideoBitrateMbps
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
            customBitrateMbps = safePreviewProfile.customVideoBitrateMbps
        )
    }
    val activeVisualLayers = remember(project.tracks) {
        project.tracks.count {
            (it.type == TrackType.VIDEO || it.type == TrackType.OVERLAY || it.type == TrackType.IMAGE) &&
                it.visible && it.clips.isNotEmpty()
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

    val isExporting = exportState is ExportState.Exporting

    StudioBottomDrawer(onDismiss = { if (!isExporting) onDismiss() }) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 660.dp)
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
                    imageVector = Icons.Default.Memory,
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
                                imageVector = Icons.Default.Movie,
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
                                Text(
                                    text = String.format(
                                        "%d×%d • %dfps • %.1f Mbps • %s • ~%.1f MB",
                                        exportW,
                                        exportH,
                                        safePreviewProfile.fps,
                                        effectiveVideoBitrateMbps,
                                        safePreviewProfile.codec.shortLabel,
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
                    labelFor = { it.label },
                    onSelect = { chosen ->
                        renderProfile = renderProfile.copy(resolution = chosen)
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
                        renderProfile = renderProfile.copy(
                            bitrateTier = chosenTier,
                            customVideoBitrateMbps = null
                        )
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTagPrefix = "export_quality"
                )

                Spacer(modifier = Modifier.height(KimoSpacing.sm))

                StudioSettingSwitchRow(
                    title = "Clean background noise",
                    leadingIcon = Icons.Default.GraphicEq,
                    leadingIconTint = KimoDesign.colors.trackAudio,
                    checked = renderProfile.includeCleanedAudio,
                    onCheckedChange = { enabled ->
                        renderProfile = renderProfile.copy(includeCleanedAudio = enabled)
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "export_drawer_noise_clean_switch"
                )
                Spacer(modifier = Modifier.height(6.dp))

                if (project.subtitles.isNotEmpty()) {
                    StudioSettingSwitchRow(
                        title = "Show captions on video (${project.subtitles.size})",
                        leadingIcon = Icons.Default.Subtitles,
                        leadingIconTint = KimoDesign.colors.trackSubtitle,
                        checked = renderProfile.burnInSubtitles,
                        onCheckedChange = { enabled ->
                            renderProfile = renderProfile.copy(burnInSubtitles = enabled)
                            onToggleSubtitleBurnIn(enabled)
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "export_drawer_burn_in_switch"
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                }

                StudioSettingSwitchRow(
                    title = "Save to phone gallery automatically",
                    leadingIcon = Icons.Default.SaveAlt,
                    leadingIconTint = KimoDesign.colors.success,
                    checked = renderProfile.autoSaveToGallery,
                    onCheckedChange = { enabled ->
                        renderProfile = renderProfile.copy(autoSaveToGallery = enabled)
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "export_drawer_auto_save_switch"
                )

                Spacer(modifier = Modifier.height(KimoSpacing.xs))
                StudioBorderlessButton(
                    text = if (showAdvancedOptions) "Hide advanced options" else "Advanced options",
                    leadingIcon = if (showAdvancedOptions) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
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
                                renderProfile = renderProfile.copy(codec = chosen)
                            },
                            hapticsEnabled = hapticsEnabled,
                            testTagPrefix = "export_codec"
                        )

                        val fpsOptions = listOf(24, 30, 60)
                        Text(
                            text = "Smoothness (Frame Rate)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        StudioExpressiveButtonGroup(
                            items = fpsOptions,
                            selectedItem = if (renderProfile.fps in fpsOptions) renderProfile.fps else 30,
                            labelFor = { "${it}fps" },
                            onSelect = { chosenFps ->
                                renderProfile = renderProfile.copy(fps = chosenFps)
                            },
                            hapticsEnabled = hapticsEnabled,
                            testTagPrefix = "export_fps"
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
                                        imageVector = Icons.Default.Tune,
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
                                            renderProfile = renderProfile.copy(customVideoBitrateMbps = null)
                                        },
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "export_bitrate_reset_auto"
                                    )
                                }
                            }
                            Slider(
                                value = effectiveVideoBitrateMbps.coerceIn(2f, 40f),
                                onValueChange = { mbps ->
                                    val snapped = (mbps * 2f).roundToInt() / 2f
                                    renderProfile = renderProfile.copy(customVideoBitrateMbps = snapped)
                                },
                                valueRange = 2f..40f,
                                colors = SliderDefaults.colors(
                                    thumbColor = MaterialTheme.colorScheme.primary,
                                    activeTrackColor = MaterialTheme.colorScheme.primary
                                ),
                                modifier = Modifier.testTag("export_custom_bitrate_slider")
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
                                    renderProfile = renderProfile.copy(audioBitrateKbps = kbps)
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
                        leadingIcon = Icons.Default.Movie,
                        onClick = { onStartExport(safePreviewProfile) },
                        hapticsEnabled = hapticsEnabled,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "export_drawer_start_button"
                    )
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
                        leadingIcon = Icons.Default.Close,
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
                                imageVector = Icons.Default.Verified,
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
                            leadingIcon = Icons.Default.SaveAlt,
                            onClick = { onSaveToGallery(exportState.outputFilePath) },
                            hapticsEnabled = hapticsEnabled,
                            modifier = Modifier.weight(1f),
                            testTag = "export_save_gallery_button"
                        )
                        StudioPrimaryPillButton(
                            text = stringResource(R.string.studio_export_share),
                            leadingIcon = Icons.Default.Share,
                            onClick = { onShareExport(exportState.outputFilePath) },
                            hapticsEnabled = hapticsEnabled,
                            modifier = Modifier.weight(1f),
                            testTag = "export_share_button"
                        )
                    }
                    if (project.subtitles.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(KimoSpacing.sm))
                        val baseName = project.name.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "kimo_captions" }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(KimoSpacing.sm)
                        ) {
                            StudioSecondaryButton(
                                text = "Save .SRT",
                                leadingIcon = Icons.Default.Subtitles,
                                onClick = { exportSrtLauncher.launch("$baseName.srt") },
                                hapticsEnabled = hapticsEnabled,
                                modifier = Modifier.weight(1f),
                                testTag = "export_sidecar_srt_button"
                            )
                            StudioSecondaryButton(
                                text = "Save .VTT",
                                leadingIcon = Icons.Default.Subtitles,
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
                            imageVector = Icons.Default.WarningAmber,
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
                            leadingIcon = Icons.Default.CheckCircle,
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
            Box(
                modifier = Modifier
                    .widthIn(max = 260.dp)
                    .heightIn(max = 216.dp)
                    .aspectRatio(aspectRatio)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xFF0A0D14)),
                contentAlignment = Alignment.Center
            ) {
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
                            .background(
                                Brush.radialGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.24f),
                                        Color(0xFF0B0E16)
                                    )
                                )
                            )
                    )
                }

                // Soft diagonal glass sheen sweep (replaces blocky laser scanline + corner brackets)
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val cx = sheenProgress * w
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.White.copy(alpha = 0.14f),
                                Color.Transparent
                            ),
                            start = Offset(cx - w * 0.25f, 0f),
                            end = Offset(cx + w * 0.25f, h)
                        )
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
                    KimoAnimatedSubtitleOverlay(
                        frame = frame,
                        style = project.subtitleStyle,
                        fontScaleFactor = 0.62f,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 8.dp, vertical = 12.dp)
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
            LinearProgressIndicator(
                progress = { (exportState.progressPercent / 100f).coerceIn(0.02f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(999.dp)),
                color = MaterialTheme.colorScheme.primary,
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
