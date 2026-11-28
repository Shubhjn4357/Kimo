package com.kimo.features.models

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.kimo.R
import com.kimo.core.ai.ModelDownloadManager
import com.kimo.core.ai.ModelDownloadProgress
import com.kimo.core.database.ModelRegistryEntity
import com.kimo.core.model.LocalModelSpec
import com.kimo.core.model.ModelCategory
import com.kimo.core.model.ModelInstallStatus
import com.kimo.design.components.StudioAlertDialog
import com.kimo.design.components.StudioModelCard
import com.kimo.design.components.StudioNotificationBanner
import com.kimo.design.components.StudioNotificationType
import com.kimo.design.components.StudioSelectableChip
import com.kimo.design.components.StudioSurfaceCard
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoPalette
import com.kimo.design.tokens.KimoSpacing
import com.kimo.features.StudioNotificationMessage

@Composable
fun ModelsScreen(
    catalog: List<LocalModelSpec>,
    modelStates: List<ModelRegistryEntity>,
    modelDownloads: Map<String, ModelDownloadProgress>,
    storageUsedBytes: Long,
    wifiOnlyDownloads: Boolean,
    notification: StudioNotificationMessage?,
    hapticsEnabled: Boolean,
    onDownloadModel: (LocalModelSpec) -> Unit,
    onCancelDownload: (String) -> Unit,
    onVerifyModel: (LocalModelSpec) -> Unit,
    onDeleteModel: (LocalModelSpec) -> Unit,
    onDismissNotification: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    var selectedCategory by rememberSaveable { mutableStateOf<ModelCategory?>(null) }
    var inspectedSpec by remember { mutableStateOf<LocalModelSpec?>(null) }
    var pendingDeleteSpec by remember { mutableStateOf<LocalModelSpec?>(null) }

    val stateMap = remember(modelStates) { modelStates.associateBy { it.id } }
    val installedCount = remember(catalog, stateMap) {
        catalog.count { spec ->
            val st = stateMap[spec.id]?.installStatus?.let {
                runCatching { ModelInstallStatus.valueOf(it) }.getOrNull()
            } ?: if (spec.category == ModelCategory.TEXT_TO_SPEECH) {
                ModelInstallStatus.INSTALLED
            } else {
                ModelInstallStatus.NOT_DOWNLOADED
            }
            st == ModelInstallStatus.INSTALLED
        }
    }
    val filteredCatalog = remember(catalog, selectedCategory) {
        if (selectedCategory == null) catalog else catalog.filter { it.category == selectedCategory }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = KimoSpacing.md),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize()
        ) {
            Spacer(modifier = Modifier.height(KimoSpacing.md))
            Text(
                text = stringResource(R.string.models_title),
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(KimoSpacing.xxs))
            Text(
                text = stringResource(R.string.models_subtitle),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (notification != null) {
                Spacer(modifier = Modifier.height(KimoSpacing.sm))
                StudioNotificationBanner(
                    visible = true,
                    message = notification.message,
                    type = notification.type,
                    onDismiss = onDismissNotification
                )
            }

            Spacer(modifier = Modifier.height(KimoSpacing.sm))

            // Offline storage & Wi-Fi policy summary card
            StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(KimoSpacing.xs),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Storage,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Column {
                            Text(
                                text = "$installedCount of ${catalog.size} packs ready offline",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "App-private weights used: ${ModelDownloadManager.formatMb(storageUsedBytes)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (wifiOnlyDownloads) Icons.Default.Wifi else Icons.Default.CloudOff,
                            contentDescription = null,
                            tint = if (wifiOnlyDownloads) KimoPalette.IceCyan else KimoPalette.MintGlow,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (wifiOnlyDownloads) "Wi-Fi Only" else "Any Network",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(KimoSpacing.md))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(KimoSpacing.xs)) {
                item {
                    StudioSelectableChip(
                        label = "All",
                        selected = selectedCategory == null,
                        onClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            selectedCategory = null
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "models_filter_all"
                    )
                }
                items(ModelCategory.entries, key = { it.name }) { category ->
                    val label = when (category) {
                        ModelCategory.VISION -> "Vision"
                        ModelCategory.SPEECH_TO_TEXT -> "Speech ASR"
                        ModelCategory.TRANSLATION -> "Translation"
                        ModelCategory.TEXT_TO_SPEECH -> "Voiceover"
                    }
                    StudioSelectableChip(
                        label = label,
                        selected = selectedCategory == category,
                        onClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            selectedCategory = category
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "models_filter_${category.name}"
                    )
                }
            }

            Spacer(modifier = Modifier.height(KimoSpacing.md))

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(KimoSpacing.sm),
                contentPadding = PaddingValues(bottom = KimoSpacing.lg),
                modifier = Modifier.fillMaxSize()
            ) {
                items(filteredCatalog, key = { it.id }) { spec ->
                    val entity = stateMap[spec.id]
                    val status = entity?.installStatus?.let {
                        runCatching { ModelInstallStatus.valueOf(it) }.getOrNull()
                    } ?: if (spec.category == ModelCategory.TEXT_TO_SPEECH) {
                        ModelInstallStatus.INSTALLED
                    } else {
                        ModelInstallStatus.NOT_DOWNLOADED
                    }
                    StudioModelCard(
                        spec = spec,
                        status = status,
                        downloadProgress = modelDownloads[spec.id],
                        verifiedSha256 = entity?.verifiedSha256,
                        onDownloadClick = { onDownloadModel(spec) },
                        onCancelClick = { onCancelDownload(spec.id) },
                        onVerifyClick = { onVerifyModel(spec) },
                        onDeleteClick = { pendingDeleteSpec = spec },
                        onActionClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            inspectedSpec = spec
                        },
                        hapticsEnabled = hapticsEnabled
                    )
                }
            }
        }
    }

    val spec = inspectedSpec
    if (spec != null) {
        val entity = stateMap[spec.id]
        StudioAlertDialog(
            title = spec.name,
            body = "Provider: ${spec.provider} (${spec.licenseName})\nLanguages: ${spec.languages.joinToString(", ")}",
            confirmLabel = "Close",
            dismissLabel = "Verify",
            onConfirm = { inspectedSpec = null },
            onDismiss = {
                inspectedSpec = null
                onVerifyModel(spec)
            },
            hapticsEnabled = hapticsEnabled
        ) {
            Text(
                text = when {
                    !entity?.verifiedSha256.isNullOrBlank() ->
                        "Verified SHA-256: ${entity?.verifiedSha256?.take(24)}…"
                    spec.expectedSha256 != null ->
                        "Expected SHA-256: ${spec.expectedSha256.take(24)}…"
                    else ->
                        "Integrity: Streaming SHA-256 digest computed and stored on download."
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "Weights are stored as data-only files in app-private storage (no executable code loading). Resumable HTTPS downloads respect your Wi-Fi Only setting.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    val deleteTarget = pendingDeleteSpec
    if (deleteTarget != null) {
        StudioAlertDialog(
            title = "Remove ${deleteTarget.name}?",
            body = "This deletes the locally stored model weights (~${deleteTarget.approxSizeMb} MB) from app storage. You can re-download anytime.",
            confirmLabel = stringResource(R.string.action_confirm_delete),
            dismissLabel = stringResource(R.string.action_cancel),
            isDestructive = true,
            onConfirm = {
                onDeleteModel(deleteTarget)
                pendingDeleteSpec = null
            },
            onDismiss = { pendingDeleteSpec = null },
            hapticsEnabled = hapticsEnabled
        )
    }
}
