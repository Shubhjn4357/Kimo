package com.kimo.feature.clipstudio

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kimo.design.components.StudioBorderlessButton
import com.kimo.design.components.StudioNotificationBanner
import com.kimo.design.components.StudioNotificationType
import com.kimo.design.components.StudioPrimaryPillButton
import com.kimo.design.components.StudioSelectableChip
import com.kimo.design.components.StudioSurfaceCard
import com.kimo.design.tokens.KimoSpacing
import com.kimo.domain.clipping.ClipScoringPreset
import com.kimo.domain.clipping.MontageStrategy
import com.kimo.domain.clipping.TargetClipDuration
import com.kimo.domain.media.AssetAnalysisStatus
import com.kimo.engine.clipranking.RankedClipEntry

@Composable
fun ClipStudioScreen(
    viewModel: ClipStudioViewModel,
    hapticsEnabled: Boolean,
    onOpenMontageProject: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var reviewingEntry by remember { mutableStateOf<RankedClipEntry?>(null) }

    // Zero-permission Android Photo Picker for selecting multiple local videos
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 20)
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.importVideos(uris)
    }

    // SAF OpenMultipleDocuments fallback for external files/folders
    val documentsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.importVideos(uris)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = KimoSpacing.md),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(KimoSpacing.md),
            contentPadding = PaddingValues(top = KimoSpacing.md, bottom = 112.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Smart Clip Studio",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Pick one or more videos from your phone. Kimo finds the strongest moments offline and combines them into an editable montage.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (uiState.errorMessage != null) {
                item {
                    StudioNotificationBanner(
                        visible = true,
                        message = uiState.errorMessage!!,
                        type = StudioNotificationType.WARNING,
                        onDismiss = viewModel::dismissMessages
                    )
                }
            } else if (uiState.statusMessage != null) {
                item {
                    StudioNotificationBanner(
                        visible = true,
                        message = uiState.statusMessage!!,
                        type = StudioNotificationType.INFO,
                        onDismiss = viewModel::dismissMessages
                    )
                }
            }

            // 1. Multi-video import & queue card
            item {
                StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "1. Choose Your Videos",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            val totalSec = (uiState.assets.sumOf { it.durationMs } / 1000L).toInt()
                            Text(
                                text = if (uiState.assets.isEmpty()) {
                                    "No videos selected yet — add 1 or multiple clips"
                                } else {
                                    "${uiState.assets.size} video${if (uiState.assets.size == 1) "" else "s"} • ${formatClockMs(totalSec * 1000L)} total"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(KimoSpacing.sm))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StudioPrimaryPillButton(
                            text = "Add Videos",
                            leadingIcon = Icons.Default.VideoLibrary,
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                )
                            },
                            hapticsEnabled = hapticsEnabled,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("clip_studio_add_videos_button")
                        )
                        StudioBorderlessButton(
                            text = "Files",
                            leadingIcon = Icons.Default.FolderOpen,
                            onClick = { documentsLauncher.launch(arrayOf("video/*")) },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "clip_studio_add_files_button"
                        )
                    }

                    if (uiState.importProgress.isImporting) {
                        Spacer(modifier = Modifier.height(KimoSpacing.sm))
                        Text(
                            text = "Checking ${uiState.importProgress.currentFileName} (${uiState.importProgress.processedCount}/${uiState.importProgress.totalCount})…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp)
                        )
                    }

                    if (uiState.assets.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(KimoSpacing.sm))
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            uiState.assets.forEachIndexed { idx, asset ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = asset.displayName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val statusLabel = when (asset.analysisStatus) {
                                            AssetAnalysisStatus.COMPLETED -> "Analyzed"
                                            AssetAnalysisStatus.ANALYZING -> "Analyzing…"
                                            AssetAnalysisStatus.UNSUPPORTED_CODEC -> "Unsupported format"
                                            AssetAnalysisStatus.FAILED -> asset.failureReason ?: "Needs retry"
                                            else -> "Ready"
                                        }
                                        Text(
                                            text = "${formatClockMs(asset.durationMs)} • $statusLabel",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (asset.analysisStatus == AssetAnalysisStatus.COMPLETED) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                        )
                                    }
                                    if (idx > 0) {
                                        IconButton(
                                            onClick = { viewModel.moveAsset(asset.id, -1) },
                                            modifier = Modifier.size(40.dp)
                                        ) {
                                            Icon(Icons.Default.ArrowUpward, contentDescription = "Move up")
                                        }
                                    }
                                    if (idx < uiState.assets.lastIndex) {
                                        IconButton(
                                            onClick = { viewModel.moveAsset(asset.id, 1) },
                                            modifier = Modifier.size(40.dp)
                                        ) {
                                            Icon(Icons.Default.ArrowDownward, contentDescription = "Move down")
                                        }
                                    }
                                    IconButton(
                                        onClick = { viewModel.removeAsset(asset.id) },
                                        modifier = Modifier.size(40.dp)
                                    ) {
                                        Icon(Icons.Default.DeleteOutline, contentDescription = "Remove video")
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(KimoSpacing.sm))

                        if (uiState.isAnalyzing) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Step ${uiState.activeStage.stepIndex} of ${uiState.activeStage.totalSteps}: ${uiState.activeStage.label}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "${uiState.completedAssetCount}/${uiState.totalAssetCount} videos",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (uiState.currentAssetName.isNotBlank()) {
                                    Text(
                                        text = uiState.currentAssetName,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { uiState.overallProgress.coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                StudioBorderlessButton(
                                    text = "Pause Analysis",
                                    leadingIcon = Icons.Default.Close,
                                    onClick = viewModel::cancelAnalysis,
                                    hapticsEnabled = hapticsEnabled,
                                    testTag = "clip_studio_cancel_analysis_button"
                                )
                            }
                        } else {
                            StudioPrimaryPillButton(
                                text = if (uiState.canResumeSession) "Resume Offline Analysis" else "Find Best Moments Offline",
                                leadingIcon = Icons.Default.AutoAwesome,
                                onClick = { viewModel.startOrResumeOfflineAnalysis(detailedMode = false) },
                                hapticsEnabled = hapticsEnabled,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("clip_studio_analyze_button")
                            )
                        }
                    }
                }
            }

            // 2. Ranked Highlights & Filters (also live-updated with partial results!)
            if (uiState.rankedEntries.isNotEmpty()) {
                item {
                    StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "2. Ranked Highlights (${uiState.rankedEntries.size})",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(KimoSpacing.xs))
                        Text(
                            text = "Pick a style and clip length. Tap any moment to inspect why it scored high or fine-tune its edges.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(KimoSpacing.sm))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ClipScoringPreset.entries.forEach { preset ->
                                StudioSelectableChip(
                                    label = preset.label,
                                    selected = uiState.scoringPreset == preset,
                                    onClick = { viewModel.updateScoringPreset(preset) },
                                    hapticsEnabled = hapticsEnabled,
                                    testTag = "clip_preset_${preset.name.lowercase()}"
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TargetClipDuration.entries.filter { it != TargetClipDuration.CUSTOM }.forEach { dur ->
                                StudioSelectableChip(
                                    label = dur.label,
                                    selected = uiState.targetDuration == dur,
                                    onClick = { viewModel.updateTargetDuration(dur) },
                                    hapticsEnabled = hapticsEnabled,
                                    testTag = "clip_dur_${dur.name.lowercase()}"
                                )
                            }
                        }
                    }
                }

                items(uiState.rankedEntries.take(15), key = { it.candidate.id }) { entry ->
                    val selected = entry.candidate.id in uiState.selectedCandidateIds
                    StudioSurfaceCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { reviewingEntry = entry }
                            .testTag("clip_result_card_${entry.globalRank}")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            IconButton(
                                onClick = { viewModel.toggleClipSelection(entry.candidate.id) },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("clip_select_${entry.globalRank}")
                            ) {
                                Icon(
                                    imageVector = if (selected) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                                    contentDescription = if (selected) "Selected for montage" else "Select for montage",
                                    tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "#${entry.globalRank} • ${entry.candidate.topicLabel.ifBlank { "Best Moment" }}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${entry.sourceAsset?.displayName ?: "Video"} • ${formatRangeMs(entry.candidate.startTimeMs, entry.candidate.endTimeMs)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (entry.score.explanation.isNotBlank()) {
                                    Text(
                                        text = entry.score.explanation,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Text(
                                text = "${entry.score.overallScore.toInt()}%",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                // 3. Montage Builder & Offline Prompt-to-Edit
                item {
                    StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "3. Build Your Montage",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(KimoSpacing.xs))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MontageStrategy.entries.forEach { strategy ->
                                StudioSelectableChip(
                                    label = strategy.label,
                                    selected = uiState.montageStrategy == strategy,
                                    onClick = { viewModel.updateMontageStrategy(strategy) },
                                    hapticsEnabled = hapticsEnabled,
                                    testTag = "montage_strategy_${strategy.name.lowercase()}"
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(KimoSpacing.sm))

                        OutlinedTextField(
                            value = uiState.promptText,
                            onValueChange = viewModel::updatePromptText,
                            label = { Text("Optional: Describe your edit") },
                            placeholder = { Text("e.g. 30s vertical highlight reel with bold captions") },
                            singleLine = false,
                            maxLines = 3,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("clip_studio_prompt_input")
                        )

                        Spacer(modifier = Modifier.height(KimoSpacing.xs))

                        StudioBorderlessButton(
                            text = "Create Offline Edit Plan",
                            leadingIcon = Icons.Default.AutoAwesome,
                            onClick = viewModel::generatePromptPlan,
                            hapticsEnabled = hapticsEnabled,
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "clip_studio_generate_plan_button"
                        )

                        uiState.generatedPlan?.let { plan ->
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Plan ready: ${plan.summary}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        Spacer(modifier = Modifier.height(KimoSpacing.sm))

                        StudioPrimaryPillButton(
                            text = "Open Montage in Studio",
                            leadingIcon = Icons.Default.MovieCreation,
                            onClick = { viewModel.openMontageInStudio(onOpenMontageProject) },
                            hapticsEnabled = hapticsEnabled,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("clip_studio_open_montage_button")
                        )
                    }
                }
            }
        }
    }

    val activeReview = reviewingEntry?.let { current ->
        uiState.rankedEntries.firstOrNull { it.candidate.id == current.candidate.id } ?: current
    }
    if (activeReview != null) {
        ClipReviewSheet(
            entry = activeReview,
            isSelectedForMontage = activeReview.candidate.id in uiState.selectedCandidateIds,
            hapticsEnabled = hapticsEnabled,
            onToggleSelect = { viewModel.toggleClipSelection(activeReview.candidate.id) },
            onNudgeStartMs = { delta -> viewModel.adjustCandidateRange(activeReview.candidate.id, delta, 0L) },
            onNudgeEndMs = { delta -> viewModel.adjustCandidateRange(activeReview.candidate.id, 0L, delta) },
            onDismiss = { reviewingEntry = null }
        )
    }
}
