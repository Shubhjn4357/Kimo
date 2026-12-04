package com.kimo.features.models

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.MediaIcons
import com.kimo.design.components.StudioBorderlessButton
import com.kimo.design.components.StudioBottomDrawer
import com.kimo.design.components.StudioIconButton
import com.kimo.design.components.StudioPrimaryPillButton
import com.kimo.design.components.StudioProgressBar
import com.kimo.design.components.StudioSecondaryButton
import com.kimo.design.components.StudioSelectableChip
import com.kimo.features.OnDemandModelPrompt

/**
 * Task-scoped On-Demand Model Selection & Download bottom drawer triggered whenever a creator
 * runs Auto Subtitles, Clip Video, Camera Effects, or Offline Translation without an explicit
 * active model selected and installed.
 */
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
    val stateById = modelStates.associateBy { it.id }
    val selectedSpec = prompt.requiredModels.firstOrNull { it.id == prompt.selectedModelId }
    val selectedInstalled = selectedSpec != null &&
        stateById[selectedSpec.id]?.installStatus == ModelInstallStatus.INSTALLED.name
    val anyListedInstalled = prompt.requiredModels.any { spec ->
        stateById[spec.id]?.installStatus == ModelInstallStatus.INSTALLED.name
    }
    val canContinue = if (prompt.onSelectModel != null) {
        selectedSpec != null && selectedInstalled
    } else {
        anyListedInstalled
    }

    StudioBottomDrawer(
        onDismiss = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.testTag("ondemand_model_drawer")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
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
                StudioIconButton(
                    icon = AppIcons.Close,
                    contentDescription = "Close model selection drawer",
                    onClick = onDismiss,
                    testTag = "ondemand_close_drawer"
                )
            }

            if (prompt.onSelectModel != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Selected: ${selectedSpec?.name ?: "None (choose below)"}",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selectedSpec != null) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ondemand_selected_label")
                    )
                    if (selectedSpec != null) {
                        StudioSelectableChip(
                            label = "Clear",
                            selected = false,
                            onClick = { prompt.onSelectModel.invoke(null) },
                            testTag = "ondemand_clear_selection"
                        )
                    }
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 340.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(prompt.requiredModels, key = { it.id }) { spec ->
                    val entity = stateById[spec.id]
                    val progress = modelDownloads[spec.id]
                    val installed = entity?.installStatus == ModelInstallStatus.INSTALLED.name
                    val isSelected = prompt.selectedModelId == spec.id
                    val isFailed = !installed && (progress?.errorMessage != null ||
                        entity?.installStatus == ModelInstallStatus.FAILED.name)
                    val isDownloading = !installed && !isFailed && (progress != null ||
                        entity?.installStatus == ModelInstallStatus.DOWNLOADING.name)

                    Surface(
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        shape = MaterialTheme.shapes.large,
                        border = if (isSelected) {
                            BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                        } else {
                            BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.16f))
                        },
                        onClick = {
                            if (prompt.onSelectModel != null) {
                                prompt.onSelectModel.invoke(if (isSelected) null else spec.id)
                            }
                        },
                        modifier = Modifier.testTag("ondemand_card_${spec.id}")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = spec.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${spec.approxSizeMb.toInt()} MB • ${spec.languages.take(3).joinToString("/").uppercase()}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                when {
                                    isDownloading -> {
                                        StudioBorderlessButton(
                                            text = "Cancel",
                                            onClick = { onCancelDownload(spec.id) },
                                            testTag = "ondemand_cancel_${spec.id}"
                                        )
                                    }
                                    isFailed -> {
                                        StudioSecondaryButton(
                                            text = "Retry",
                                            leadingIcon = AppIcons.Refresh,
                                            onClick = {
                                                prompt.onSelectModel?.invoke(spec.id)
                                                onDownloadModel(spec)
                                            },
                                            testTag = "ondemand_retry_${spec.id}"
                                        )
                                    }
                                    installed && prompt.onSelectModel != null -> {
                                        StudioSelectableChip(
                                            label = if (isSelected) "Active" else "Use",
                                            selected = isSelected,
                                            leadingIcon = if (isSelected) AppIcons.CheckCircleFilled else null,
                                            onClick = {
                                                prompt.onSelectModel.invoke(if (isSelected) null else spec.id)
                                            },
                                            testTag = "ondemand_select_${spec.id}"
                                        )
                                    }
                                    installed -> {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = AppIcons.CheckCircleFilled,
                                                contentDescription = "Installed",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = "Ready",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                    else -> {
                                        StudioBorderlessButton(
                                            text = "Get",
                                            leadingIcon = MediaIcons.Download,
                                            selected = true,
                                            onClick = {
                                                prompt.onSelectModel?.invoke(spec.id)
                                                onDownloadModel(spec)
                                            },
                                            testTag = "ondemand_download_${spec.id}"
                                        )
                                    }
                                }
                            }

                            Text(
                                text = spec.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )

                            if (isDownloading && progress != null) {
                                val pct = (progress.progressFraction * 100).toInt().coerceIn(0, 100)
                                StudioProgressBar(
                                    progress = progress.progressFraction.coerceIn(0f, 1f)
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
                                        imageVector = AppIcons.ErrorCircle,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = progress?.errorMessage ?: "Download failed. Tap Retry.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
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
                    StudioSecondaryButton(
                        text = prompt.skipActionLabel ?: "Skip",
                        onClick = {
                            val action = prompt.onContinueWithoutModel
                            onDismiss()
                            action()
                        },
                        modifier = Modifier.weight(1f),
                        testTag = "ondemand_continue_without_model"
                    )
                } else {
                    StudioBorderlessButton(
                        text = "All Models",
                        onClick = {
                            onDismiss()
                            onOpenModelsLibrary()
                        },
                        testTag = "ondemand_open_all_models"
                    )
                }

                StudioPrimaryPillButton(
                    text = prompt.continueLabel,
                    enabled = canContinue,
                    onClick = {
                        val action = prompt.onContinue
                        onDismiss()
                        action()
                    },
                    modifier = Modifier.weight(1f),
                    testTag = "ondemand_continue_with_model"
                )
            }
        }
    }
}
