package com.kimo.feature.camera.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kimo.core.database.ExportHistoryEntity
import com.kimo.core.database.ProjectEntity
import com.kimo.core.ui.icons.AppIconSize
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.CameraIcons
import com.kimo.core.ui.icons.NavigationIcons
import com.kimo.design.components.StudioProgressBar
import com.kimo.design.components.StudioSurfaceCard
import com.kimo.design.tokens.KimoDesign
import com.kimo.design.tokens.KimoSpacing
import com.kimo.feature.camera.data.repository.CameraStudioRepository
import com.kimo.feature.camera.permissions.CameraPermissionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 100% Offline Creator Insights Screen ("Insights" bottom-nav destination).
 * Displays local Recording History, Project Statistics, Export History, and real Device Storage Usage.
 */
@Composable
fun InsightsStudioScreen(
    projects: List<ProjectEntity>,
    exportHistoryFlow: kotlinx.coroutines.flow.Flow<List<ExportHistoryEntity>>,
    cameraRepository: CameraStudioRepository,
    modelStorageBytes: Long,
    onClearCache: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAiModels: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val recordings by cameraRepository.recordingsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val scripts by cameraRepository.scriptsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val exportHistory by exportHistoryFlow.collectAsStateWithLifecycle(initialValue = emptyList())

    var availableStorageMb by remember { mutableLongStateOf(0L) }
    var recordingsBytes by remember { mutableLongStateOf(0L) }
    var cacheBytes by remember { mutableLongStateOf(0L) }
    var refreshNonce by remember { mutableLongStateOf(0L) }

    LaunchedEffect(recordings.size, refreshNonce) {
        withContext(Dispatchers.IO) {
            val status = CameraPermissionManager.queryStorageStatus(context.filesDir)
            availableStorageMb = status.availableMb
            recordingsBytes = recordings.sumOf { it.fileSizeBytes.coerceAtLeast(0L) }
            cacheBytes = computeDirectoryBytes(context.cacheDir)
        }
    }

    val totalRecordedSec = remember(recordings) { recordings.sumOf { it.durationMs } / 1000L }
    val successfulExports = remember(exportHistory) { exportHistory.count { it.succeeded } }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("insights_studio_screen"),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 860.dp)
                .fillMaxSize()
                .padding(horizontal = KimoSpacing.md),
            contentPadding = PaddingValues(top = KimoSpacing.sm, bottom = 110.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Insights",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Local studio stats, recording log & storage",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        IconButton(
                            onClick = onOpenAiModels,
                            modifier = Modifier.testTag("insights_ai_models_btn")
                        ) {
                            Icon(NavigationIcons.AiModels, contentDescription = "AI Models", modifier = Modifier.size(AppIconSize.Md))
                        }
                        IconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier.testTag("insights_settings_btn")
                        ) {
                            Icon(NavigationIcons.Settings, contentDescription = "Settings", modifier = Modifier.size(AppIconSize.Md))
                        }
                    }
                }
            }

            // 4-Stat Local Studio KPI Grid (2x2)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        InsightKpiTile(
                            label = "Projects",
                            value = "${projects.size}",
                            detail = "${projects.count { it.isFavorite }} starred",
                            modifier = Modifier.weight(1f)
                        )
                        InsightKpiTile(
                            label = "Camera Takes",
                            value = "${recordings.size}",
                            detail = formatDurationTotal(totalRecordedSec),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        InsightKpiTile(
                            label = "Exports",
                            value = "$successfulExports",
                            detail = "${exportHistory.size} total runs",
                            modifier = Modifier.weight(1f)
                        )
                        InsightKpiTile(
                            label = "Scripts",
                            value = "${scripts.size}",
                            detail = "Offline ready",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Real Local Storage Breakdown
            item {
                StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Local Storage",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "$availableStorageMb MB free",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))

                    val totalAppBytes = (recordingsBytes + modelStorageBytes + cacheBytes).coerceAtLeast(1L)
                    StorageUsageRow("Camera Takes", recordingsBytes, recordingsBytes.toFloat() / totalAppBytes)
                    Spacer(modifier = Modifier.height(6.dp))
                    StorageUsageRow("Offline AI Models", modelStorageBytes, modelStorageBytes.toFloat() / totalAppBytes)
                    Spacer(modifier = Modifier.height(6.dp))
                    StorageUsageRow("Temp Cache", cacheBytes, cacheBytes.toFloat() / totalAppBytes)

                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = {
                            onClearCache()
                            refreshNonce++
                        },
                        modifier = Modifier.testTag("insights_clear_cache_btn")
                    ) {
                        Icon(AppIcons.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Clear Temporary Cache")
                    }
                }
            }

            // Export History
            item {
                Text(
                    text = "Export History",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
            if (exportHistory.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No exports yet. Finished MP4 renders appear here with resolution & status.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(exportHistory.take(15), key = { it.id }) { exp ->
                    StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = if (exp.succeeded) AppIcons.CheckCircle else AppIcons.Warning,
                                contentDescription = null,
                                tint = if (exp.succeeded) KimoDesign.colors.success else MaterialTheme.colorScheme.error
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = exp.projectName,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${exp.resolutionLabel} • ${(exp.durationMs / 1000L)}s • ${formatInsightTime(exp.exportedAtMs)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = if (exp.succeeded) "Saved" else "Failed",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (exp.succeeded) KimoDesign.colors.success else MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }

            // Recent Camera Recordings Log
            item {
                Text(
                    text = "Recording History",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
            if (recordings.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No camera takes recorded yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(recordings.take(15), key = { it.id }) { take ->
                    StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(CameraIcons.VideoCamera, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${take.width}x${take.height} @ ${take.fps}fps (${take.speedMultiplier}x)",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "${formatDurationTotal(take.durationMs / 1000L)} • ${formatInsightBytes(take.fileSizeBytes)} • ${formatInsightTime(take.createdAtMs)}",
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
}

@Composable
private fun InsightKpiTile(
    label: String,
    value: String,
    detail: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun StorageUsageRow(label: String, bytes: Long, fraction: Float) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.bodySmall)
            Text(
                formatInsightBytes(bytes),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        StudioProgressBar(
            progress = fraction.coerceIn(0f, 1f),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

private fun computeDirectoryBytes(dir: File?): Long {
    if (dir == null || !dir.exists()) return 0L
    var sum = 0L
    dir.walkTopDown().forEach { if (it.isFile) sum += it.length() }
    return sum
}

private fun formatInsightBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1.0) String.format(Locale.US, "%.1f MB", mb) else "${bytes / 1024L} KB"
}

private fun formatDurationTotal(seconds: Long): String {
    val m = seconds / 60L
    val s = seconds % 60L
    return if (m > 0L) "${m}m ${s}s" else "${s}s"
}

private fun formatInsightTime(epochMs: Long): String {
    if (epochMs <= 0L) return "Recent"
    return SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(epochMs))
}
