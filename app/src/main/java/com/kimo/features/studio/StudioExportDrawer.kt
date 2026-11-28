package com.kimo.features.studio

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kimo.R
import com.kimo.core.export.BasicMediaExporter
import com.kimo.core.export.DeviceCodecProber
import com.kimo.core.export.DeviceCodecProfile
import com.kimo.core.export.ExportBitrateTier
import com.kimo.core.export.ExportRenderProfile
import com.kimo.core.export.ExportState
import com.kimo.core.export.ExportVideoCodec
import com.kimo.core.model.EditorProject
import com.kimo.core.model.ExportResolution
import com.kimo.core.model.TrackType
import com.kimo.core.asr.SubtitleFormatter
import com.kimo.core.translation.SubtitleDisplayMode
import com.kimo.design.components.StudioBorderlessButton
import com.kimo.design.components.StudioBottomDrawer
import com.kimo.design.components.StudioExpressiveButtonGroup
import com.kimo.design.components.StudioNotificationType
import com.kimo.design.components.StudioPrimaryPillButton
import com.kimo.design.components.StudioSecondaryButton
import com.kimo.design.components.StudioSettingSwitchRow
import com.kimo.design.components.StudioSurfaceCard
import com.kimo.design.tokens.KimoPalette
import com.kimo.design.tokens.KimoSpacing

@Composable
fun StudioExportDrawer(
    project: EditorProject,
    exportState: ExportState,
    deviceCapabilities: DeviceCodecProfile,
    subtitleDisplayMode: SubtitleDisplayMode,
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
    var renderProfile by remember(project.id) {
        mutableStateOf(
            ExportRenderProfile(
                codec = ExportVideoCodec.H264,
                resolution = project.targetResolution,
                fps = project.frameRateNumerator.coerceIn(24, 60),
                bitrateTier = ExportBitrateTier.HIGH,
                burnInSubtitles = project.subtitleStyle.burnInOnExport,
                includeCleanedAudio = true
            )
        )
    }

    val (safePreviewProfile, capabilityNotice) = remember(renderProfile, deviceCapabilities) {
        DeviceCodecProber.resolveSafeProfile(renderProfile, deviceCapabilities)
    }
    val (exportW, exportH) = remember(project.width, project.height, safePreviewProfile.resolution) {
        BasicMediaExporter.resolveExportDimensions(project, safePreviewProfile.resolution)
    }
    val estimatedBytes = remember(project.durationUs, exportW, exportH, safePreviewProfile) {
        DeviceCodecProber.estimateOutputSizeBytes(
            durationUs = project.durationUs,
            width = exportW,
            height = exportH,
            fps = safePreviewProfile.fps,
            codec = safePreviewProfile.codec,
            tier = safePreviewProfile.bitrateTier
        )
    }
    val activeVisualLayers = remember(project.tracks) {
        project.tracks.count {
            (it.type == TrackType.VIDEO || it.type == TrackType.OVERLAY || it.type == TrackType.IMAGE) &&
                it.visible && it.clips.isNotEmpty()
        }
    }
    val hasNoiseCleanClips = remember(project.tracks) {
        project.tracks.any { track -> track.clips.any { it.audioEnhancement.noiseCleanEnabled } }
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

    StudioBottomDrawer(onDismiss = onDismiss) {
        Text(
            text = stringResource(R.string.studio_export_title),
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
                tint = KimoPalette.IceCyan,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = deviceCapabilities.summaryLabel,
                style = MaterialTheme.typography.labelMedium,
                color = KimoPalette.IceCyan,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.height(KimoSpacing.md))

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
                            text = "${exportW}×${exportH} • ${safePreviewProfile.fps}fps • ${safePreviewProfile.codec.shortLabel} • ~${String.format("%.1f MB", estMb)}",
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
                    color = KimoPalette.MintGlow
                )
            }
        }

        if (!isExporting && exportState !is ExportState.Completed) {
            Spacer(modifier = Modifier.height(KimoSpacing.sm))

            Text(
                text = "Codec & Container (MP4 + AAC)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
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

            Spacer(modifier = Modifier.height(KimoSpacing.sm))
            Text(
                text = "Resolution",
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
            val fpsOptions = listOf(24, 30, 60)
            Text(
                text = "Frame Rate & Quality",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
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
            Spacer(modifier = Modifier.height(6.dp))
            StudioExpressiveButtonGroup(
                items = ExportBitrateTier.entries,
                selectedItem = renderProfile.bitrateTier,
                labelFor = { it.label },
                onSelect = { chosenTier ->
                    renderProfile = renderProfile.copy(bitrateTier = chosenTier)
                },
                hapticsEnabled = hapticsEnabled,
                testTagPrefix = "export_quality"
            )

            if (capabilityNotice != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = capabilityNotice,
                    style = MaterialTheme.typography.labelSmall,
                    color = KimoPalette.WarningAmber
                )
            }

            Spacer(modifier = Modifier.height(KimoSpacing.sm))

            if (hasNoiseCleanClips) {
                StudioSettingSwitchRow(
                    title = "Export with Auto Noise Clean DSP",
                    leadingIcon = Icons.Default.GraphicEq,
                    leadingIconTint = KimoPalette.IceCyan,
                    checked = renderProfile.includeCleanedAudio,
                    onCheckedChange = { enabled ->
                        renderProfile = renderProfile.copy(includeCleanedAudio = enabled)
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "export_drawer_noise_clean_switch"
                )
                Spacer(modifier = Modifier.height(6.dp))
            }

            if (project.subtitles.isNotEmpty()) {
                StudioSettingSwitchRow(
                    title = "Burn-in ${subtitleDisplayMode.label} Subtitles (${project.subtitles.size} cues)",
                    leadingIcon = Icons.Default.Subtitles,
                    leadingIconTint = KimoPalette.MintGlow,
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
        }

        Spacer(modifier = Modifier.height(KimoSpacing.sm))

        when (exportState) {
            ExportState.Idle, ExportState.Cancelled -> {
                if (exportState is ExportState.Cancelled) {
                    Text(
                        text = "Export cancelled. Adjust your timeline or restart anytime.",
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = exportState.stageLabel,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    val etaText = exportState.estimatedRemainingMs?.let { eta ->
                        val sec = (eta / 1000L).coerceAtLeast(1L)
                        "~${sec}s left"
                    } ?: "${exportState.progressPercent}%"
                    Text(
                        text = "${exportState.progressPercent}% • $etaText",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (exportState.fallbackNotice != null) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = exportState.fallbackNotice,
                        style = MaterialTheme.typography.labelSmall,
                        color = KimoPalette.WarningAmber
                    )
                }
                Spacer(modifier = Modifier.height(KimoSpacing.xs))
                LinearProgressIndicator(
                    progress = { (exportState.progressPercent / 100f).coerceIn(0.02f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
                Spacer(modifier = Modifier.height(KimoSpacing.md))
                StudioBorderlessButton(
                    text = stringResource(R.string.studio_export_cancel),
                    leadingIcon = Icons.Default.Close,
                    tint = KimoPalette.ErrorCoral,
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
                            tint = KimoPalette.SuccessMint,
                            modifier = Modifier.size(22.dp)
                        )
                        Column {
                            val mb = exportState.fileSizeBytes / (1024.0 * 1024.0)
                            Text(
                                text = String.format("Export Ready • %.2f MB", mb),
                                style = MaterialTheme.typography.titleMedium,
                                color = KimoPalette.SuccessMint
                            )
                            val reportLine = exportState.verifiedReport?.summaryLine
                                ?: "Verified MP4 • ${exportState.appliedProfile.codec.shortLabel} + AAC"
                            Text(
                                text = reportLine,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(KimoSpacing.md))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(KimoSpacing.sm)
                ) {
                    StudioSecondaryButton(
                        text = stringResource(R.string.studio_export_save_gallery),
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
                        tint = KimoPalette.ErrorCoral
                    )
                    Text(
                        text = exportState.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = KimoPalette.ErrorCoral
                    )
                }
                Spacer(modifier = Modifier.height(KimoSpacing.md))
                if (exportState.canRetryWithSafeFallback) {
                    StudioPrimaryPillButton(
                        text = "Retry Safe 1080p H.264",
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
                        text = "Retry Current Settings",
                        onClick = { onStartExport(safePreviewProfile) },
                        hapticsEnabled = hapticsEnabled,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "export_retry_button"
                    )
                } else {
                    StudioPrimaryPillButton(
                        text = "Retry Export",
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
