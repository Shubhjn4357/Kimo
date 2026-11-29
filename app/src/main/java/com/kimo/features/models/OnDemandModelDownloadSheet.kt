package com.kimo.features.models

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kimo.core.ai.ModelDownloadProgress
import com.kimo.core.database.ModelRegistryEntity
import com.kimo.core.model.LocalModelSpec
import com.kimo.core.model.ModelInstallStatus
import com.kimo.features.OnDemandModelPrompt

/**
 * Task-scoped On-Demand Model Download bottom sheet triggered whenever a creator runs
 * Auto Subtitles, Clip Video, or Offline Translation without the required local AI pack installed.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnDemandModelDownloadSheet(
    prompt: OnDemandModelPrompt,
    modelStates: List<ModelRegistryEntity>,
    modelDownloads: Map<String, ModelDownloadProgress>,
    onDownloadModel: (LocalModelSpec) -> Unit,
    onCancelDownload: (String) -> Unit,
    onDismiss: () -> Unit,
    onOpenModelsLibrary: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val stateById = modelStates.associateBy { it.id }
    val anyListedInstalled = prompt.requiredModels.any { spec ->
        stateById[spec.id]?.installStatus == ModelInstallStatus.INSTALLED.name
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = prompt.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = prompt.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close model download drawer")
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(prompt.requiredModels, key = { it.id }) { spec ->
                    val entity = stateById[spec.id]
                    val progress = modelDownloads[spec.id]
                    val installed = entity?.installStatus == ModelInstallStatus.INSTALLED.name
                    val isFailed = !installed && (progress?.errorMessage != null ||
                        entity?.installStatus == ModelInstallStatus.FAILED.name)
                    val isDownloading = !installed && !isFailed && (progress != null ||
                        entity?.installStatus == ModelInstallStatus.DOWNLOADING.name)

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = MaterialTheme.shapes.large
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = spec.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${spec.provider} • ${spec.approxSizeMb} MB • ${spec.languages.joinToString(", ").uppercase()}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                when {
                                    installed -> {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.CheckCircle,
                                                contentDescription = "Installed",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(
                                                text = "Ready",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                    isDownloading -> {
                                        TextButton(
                                            onClick = { onCancelDownload(spec.id) },
                                            modifier = Modifier.testTag("ondemand_cancel_${spec.id}")
                                        ) {
                                            Text("Cancel")
                                        }
                                    }
                                    isFailed -> {
                                        FilledTonalButton(
                                            onClick = { onDownloadModel(spec) },
                                            modifier = Modifier.testTag("ondemand_retry_${spec.id}")
                                        ) {
                                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Text(" Retry", maxLines = 1)
                                        }
                                    }
                                    else -> {
                                        Button(
                                            onClick = { onDownloadModel(spec) },
                                            modifier = Modifier.testTag("ondemand_download_${spec.id}")
                                        ) {
                                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Text(" Download", maxLines = 1)
                                        }
                                    }
                                }
                            }

                            Text(
                                text = spec.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )

                            if (isDownloading && progress != null) {
                                val pct = (progress.progressFraction * 100).toInt().coerceIn(0, 100)
                                LinearProgressIndicator(
                                    progress = { progress.progressFraction.coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Text(
                                    text = progress.statusText.ifBlank {
                                        "Downloading $pct% (${progress.bytesDownloaded / 1_048_576} / ${(progress.totalBytes / 1_048_576).coerceAtLeast(1)} MB)"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            } else if (isFailed) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ErrorOutline,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = progress?.errorMessage ?: "Download failed. Check network and retry.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (prompt.allowContinueWithoutModel && prompt.onContinueWithoutModel != null) {
                    OutlinedButton(
                        onClick = {
                            val action = prompt.onContinueWithoutModel
                            onDismiss()
                            action()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ondemand_continue_without_model")
                    ) {
                        Text(prompt.skipActionLabel ?: "Skip", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                } else {
                    TextButton(
                        onClick = {
                            onDismiss()
                            onOpenModelsLibrary()
                        },
                        modifier = Modifier.testTag("ondemand_open_all_models")
                    ) {
                        Text("All Models")
                    }
                }

                Button(
                    onClick = {
                        val action = prompt.onContinue
                        onDismiss()
                        action()
                    },
                    enabled = anyListedInstalled,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ondemand_continue_with_model")
                ) {
                    Text(prompt.continueLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
