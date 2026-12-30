package com.kimo.features.studio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kimo.R
import com.kimo.core.ai.AiAnalysisMode
import com.kimo.core.ai.AiAnalysisUiState
import com.kimo.core.ai.MediaAnalysisResult
import com.kimo.core.ai.NormalizedBoundingBox
import com.kimo.core.ai.SmartClipSuggestion
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.core.ui.icons.MediaIcons
import com.kimo.design.components.LocalStudioBorderless
import com.kimo.design.components.StudioBorderlessButton
import com.kimo.design.components.StudioLoadingSpinner
import com.kimo.design.components.StudioNotificationBanner
import com.kimo.design.components.StudioNotificationType
import com.kimo.design.components.StudioPrimaryPillButton
import com.kimo.design.components.StudioSegmentedCapsule
import com.kimo.design.components.StudioSurfaceCard
import com.kimo.design.tokens.KimoDesign
import com.kimo.design.tokens.KimoSpacing
import java.util.Locale

@Composable
internal fun StudioAiAnalyzeTabContent(
    mode: AiAnalysisMode,
    state: AiAnalysisUiState,
    hapticsEnabled: Boolean,
    onModeChange: (AiAnalysisMode) -> Unit,
    onRunAnalysis: (Boolean) -> Unit,
    onApplySmartFramingAndMotion: (MediaAnalysisResult) -> Unit,
    onApplySmartCut: (MediaAnalysisResult, SmartClipSuggestion) -> Unit,
    onOpenVisionModelDownload: () -> Unit,
    onDismiss: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "Analysis Engine",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(8.dp))
            StudioSegmentedCapsule(
                items = AiAnalysisMode.entries,
                selectedItem = mode,
                labelFor = { item ->
                    when (item) {
                        AiAnalysisMode.LOCAL_OFFLINE -> "Offline"
                        AiAnalysisMode.GEMINI_WITH_LOCAL_FALLBACK -> "Cloud AI"
                    }
                },
                onSelect = onModeChange,
                hapticsEnabled = hapticsEnabled,
                testTagFor = { "ai_mode_${it.name.lowercase()}" }
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (mode == AiAnalysisMode.LOCAL_OFFLINE) {
                        "Runs privately on-device with no upload."
                    } else {
                        "Uses Cloud AI when available, local fallback offline."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                StudioBorderlessButton(
                    text = "Models",
                    leadingIcon = MediaIcons.Download,
                    onClick = onOpenVisionModelDownload,
                    hapticsEnabled = hapticsEnabled,
                    testTag = "ai_drawer_vision_models_button"
                )
            }
        }

        when (state) {
            AiAnalysisUiState.Idle -> {
                StudioPrimaryPillButton(
                    text = stringResource(R.string.studio_ai_run_cta),
                    leadingIcon = AppIcons.Sparkle,
                    onClick = { onRunAnalysis(false) },
                    hapticsEnabled = hapticsEnabled,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "ai_drawer_run_button"
                )
            }

            is AiAnalysisUiState.Analyzing -> {
                StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(KimoSpacing.sm)
                    ) {
                        StudioLoadingSpinner(
                            color = MaterialTheme.colorScheme.primary,
                            strokeWidth = 2.5.dp,
                            size = 24.dp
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
                            imageVector = if (result.usedCloudGemini) MediaIcons.CloudDone else MediaIcons.OfflineBolt,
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
                        leadingIcon = EditorIcons.FocusCenter,
                        onClick = { onApplySmartFramingAndMotion(result) },
                        hapticsEnabled = hapticsEnabled,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "ai_apply_smart_framing_button"
                    )
                }

                if (result.smartCutSegments.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.studio_ai_smart_cuts),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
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
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${formatAnalysisSeconds(cut.startUs)} – ${formatAnalysisSeconds(cut.endUs)} • ${cut.reason}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                StudioBorderlessButton(
                                    text = "Split Beat",
                                    leadingIcon = EditorIcons.Split,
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
        border = if (!LocalStudioBorderless.current) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
        } else null,
        modifier = modifier
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
        ) {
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

private fun formatAnalysisSeconds(us: Long): String {
    val sec = us.coerceAtLeast(0L) / 1_000_000.0
    return String.format(Locale.US, "%.1fs", sec)
}
