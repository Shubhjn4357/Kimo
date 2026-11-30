package com.kimo.features.studio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.OfflineBolt
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kimo.R
import com.kimo.core.ai.AiAnalysisMode
import com.kimo.core.ai.AiAnalysisUiState
import com.kimo.core.ai.MediaAnalysisResult
import com.kimo.core.ai.NormalizedBoundingBox
import com.kimo.core.ai.SmartClipSuggestion
import com.kimo.design.components.StudioBorderlessButton
import com.kimo.design.components.StudioBottomDrawer
import com.kimo.design.components.StudioNotificationBanner
import com.kimo.design.components.StudioNotificationType
import com.kimo.design.components.StudioPrimaryPillButton
import com.kimo.design.components.StudioSegmentedCapsule
import com.kimo.design.components.StudioSurfaceCard
import com.kimo.design.tokens.KimoDesign
import com.kimo.design.tokens.KimoSpacing

@Composable
fun StudioAiAnalyzeDrawer(
    mode: AiAnalysisMode,
    state: AiAnalysisUiState,
    hapticsEnabled: Boolean,
    onModeChange: (AiAnalysisMode) -> Unit,
    onRunAnalysis: (Boolean) -> Unit,
    onApplySmartFramingAndMotion: (MediaAnalysisResult) -> Unit,
    onApplySmartCut: (MediaAnalysisResult, SmartClipSuggestion) -> Unit,
    onDismiss: () -> Unit
) {
    StudioBottomDrawer(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = KimoSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(KimoSpacing.sm)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = stringResource(R.string.studio_ai_analyze_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                StudioBorderlessButton(
                    text = "Re-run",
                    leadingIcon = Icons.Default.Refresh,
                    enabled = state !is AiAnalysisUiState.Analyzing,
                    onClick = { onRunAnalysis(true) },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "ai_drawer_rerun_button"
                )
            }

            Text(
                text = stringResource(R.string.studio_ai_analyze_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Engine Selector Capsule: Offline Local AI vs Optional Gemini Assist with automatic fallback
            StudioSegmentedCapsule(
                items = AiAnalysisMode.entries,
                selectedItem = mode,
                labelFor = { item ->
                    when (item) {
                        AiAnalysisMode.LOCAL_OFFLINE -> "On-Device (Offline)"
                        AiAnalysisMode.GEMINI_WITH_LOCAL_FALLBACK -> "Cloud AI (Online)"
                    }
                },
                onSelect = onModeChange,
                hapticsEnabled = hapticsEnabled,
                testTagFor = { "ai_mode_${it.name.lowercase()}" }
            )

            when (state) {
                AiAnalysisUiState.Idle -> {
                    StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Automatically find the main subject, suggest smooth camera motion, and highlight the best cut points.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(KimoSpacing.sm))
                        StudioPrimaryPillButton(
                            text = stringResource(R.string.studio_ai_run_cta),
                            leadingIcon = Icons.Default.AutoAwesome,
                            onClick = { onRunAnalysis(false) },
                            hapticsEnabled = hapticsEnabled,
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "ai_drawer_run_button"
                        )
                    }
                }

                is AiAnalysisUiState.Analyzing -> {
                    StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(KimoSpacing.sm)
                        ) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.primary,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(24.dp)
                            )
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                is AiAnalysisUiState.Error -> {
                    StudioNotificationBanner(
                        visible = true,
                        message = state.message,
                        type = StudioNotificationType.WARNING,
                        actionLabel = "Retry",
                        onAction = { onRunAnalysis(true) },
                        onDismiss = onDismiss
                    )
                }

                is AiAnalysisUiState.Ready -> {
                    val result = state.result

                    if (!result.cloudNotice.isNullOrBlank()) {
                        StudioNotificationBanner(
                            visible = true,
                            message = result.cloudNotice,
                            type = StudioNotificationType.INFO,
                            onDismiss = {}
                        )
                    }

                    // Active Engine & Visual Framing Summary Card
                    StudioSurfaceCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ai_analysis_result_card")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = if (result.usedCloudGemini) Icons.Default.CloudDone else Icons.Default.OfflineBolt,
                                contentDescription = null,
                                tint = if (result.usedCloudGemini) KimoDesign.colors.info else KimoDesign.colors.success,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = result.engineLabel,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (result.usedCloudGemini) KimoDesign.colors.info else KimoDesign.colors.success
                            )
                        }
                        Spacer(modifier = Modifier.height(KimoSpacing.xs))
                        Text(
                            text = result.summary,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(KimoSpacing.sm))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(KimoSpacing.sm),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SubjectFramingPreviewBox(
                                subjectBox = result.subjectBox,
                                modifier = Modifier.size(width = 86.dp, height = 64.dp)
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "Motion: ${result.recommendedMotionPreset().label}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                val lookLabel = result.recommendedLook()?.label ?: "Natural Grade"
                                Text(
                                    text = "Look: $lookLabel",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "Exposure ${(result.averageLuminance * 100).toInt()}% • Contrast ${(result.contrastScore * 100).toInt()}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(KimoSpacing.sm))
                        StudioPrimaryPillButton(
                            text = stringResource(R.string.studio_ai_apply_framing),
                            leadingIcon = Icons.Default.CenterFocusStrong,
                            onClick = { onApplySmartFramingAndMotion(result) },
                            hapticsEnabled = hapticsEnabled,
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "ai_apply_smart_framing_button"
                        )
                    }

                    // Smart Highlight Cuts List
                    if (result.smartCutSegments.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.studio_ai_smart_cuts),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        result.smartCutSegments.forEach { cut ->
                            StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = cut.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${formatSeconds(cut.startUs)} – ${formatSeconds(cut.endUs)} • ${cut.reason}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    StudioBorderlessButton(
                                        text = "Split Beat",
                                        leadingIcon = Icons.Default.ContentCut,
                                        selected = true,
                                        onClick = { onApplySmartCut(result, cut) },
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "ai_apply_cut_${cut.id}"
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SubjectFramingPreviewBox(
    subjectBox: NormalizedBoundingBox,
    modifier: Modifier = Modifier
) {
    val accent = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        modifier = modifier
    ) {
        Canvas(modifier = Modifier.fillMaxWidth().height(64.dp)) {
            // Rule of thirds lines
            drawLine(gridColor, Offset(size.width / 3f, 0f), Offset(size.width / 3f, size.height), strokeWidth = 1f)
            drawLine(gridColor, Offset(size.width * 2f / 3f, 0f), Offset(size.width * 2f / 3f, size.height), strokeWidth = 1f)
            drawLine(gridColor, Offset(0f, size.height / 3f), Offset(size.width, size.height / 3f), strokeWidth = 1f)
            drawLine(gridColor, Offset(0f, size.height * 2f / 3f), Offset(size.width, size.height * 2f / 3f), strokeWidth = 1f)

            val leftPx = subjectBox.left * size.width
            val topPx = subjectBox.top * size.height
            val boxW = (subjectBox.width * size.width).coerceAtLeast(8f)
            val boxH = (subjectBox.height * size.height).coerceAtLeast(8f)

            drawRect(
                color = accent.copy(alpha = 0.2f),
                topLeft = Offset(leftPx, topPx),
                size = Size(boxW, boxH)
            )
            drawRect(
                color = accent,
                topLeft = Offset(leftPx, topPx),
                size = Size(boxW, boxH),
                style = Stroke(width = 2.dp.toPx())
            )
            drawCircle(
                color = accent,
                radius = 3.dp.toPx(),
                center = Offset(subjectBox.centerX * size.width, subjectBox.centerY * size.height)
            )
        }
    }
}

private fun formatSeconds(us: Long): String {
    val sec = us.coerceAtLeast(0L) / 1_000_000.0
    return String.format("%.1fs", sec)
}
