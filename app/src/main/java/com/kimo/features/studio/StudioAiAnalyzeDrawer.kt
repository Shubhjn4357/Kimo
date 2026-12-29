package com.kimo.features.studio
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.core.ui.icons.MediaIcons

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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import com.kimo.design.components.LocalStudioBorderless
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
    onRunCanvasAiEditDirector: (String) -> Unit = {},
    onRunAutonomousAiEdit: (com.kimo.core.ai.AiAutoEditOptions) -> Unit = {},
    lastAutonomousAiReport: com.kimo.core.ai.AutonomousAiEditReport? = null,
    onUndoAutonomousAiEdit: (() -> Unit)? = null,
    onAiStyleDepthTypography: () -> Unit = {},
    onAiPolishCaptions: () -> Unit = {},
    onRunAiBeatSync: () -> Unit = {},
    onRunAiBrollPunchIn: () -> Unit = {},
    onOpenVisionModelDownload: () -> Unit = {},
    onOpenCopilot: () -> Unit = {},
    onDismiss: () -> Unit
) {
    var directorPrompt by rememberSaveable { mutableStateOf("") }
    var selectedVibe by rememberSaveable { mutableStateOf(com.kimo.core.ai.AiAutoEditVibe.VIRAL_REEL) }
    var optAutoCut by rememberSaveable { mutableStateOf(true) }
    var optCaptions by rememberSaveable { mutableStateOf(true) }
    var optColorFx by rememberSaveable { mutableStateOf(true) }
    var optMotion by rememberSaveable { mutableStateOf(true) }
    var optMusic by rememberSaveable { mutableStateOf(true) }
    var optSfx by rememberSaveable { mutableStateOf(true) }
    var optBroll by rememberSaveable { mutableStateOf(true) }
    var optGifs by rememberSaveable { mutableStateOf(true) }
    var optTitles by rememberSaveable { mutableStateOf(true) }
    val giphyEnabled = com.kimo.core.assets.GiphyMediaClient.isConfigured()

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
                        imageVector = AppIcons.Sparkle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = stringResource(R.string.studio_ai_analyze_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    StudioBorderlessButton(
                        text = "Copilot",
                        leadingIcon = AppIcons.Sparkle,
                        selected = true,
                        onClick = {
                            onDismiss()
                            onOpenCopilot()
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "ai_drawer_open_copilot_button"
                    )
                    StudioBorderlessButton(
                        text = "Models",
                        leadingIcon = MediaIcons.Download,
                        onClick = onOpenVisionModelDownload,
                        hapticsEnabled = hapticsEnabled,
                        testTag = "ai_drawer_vision_models_button"
                    )
                    StudioBorderlessButton(
                        text = "Rescan",
                        leadingIcon = AppIcons.Refresh,
                        enabled = state !is AiAnalysisUiState.Analyzing,
                        onClick = { onRunAnalysis(true) },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "ai_drawer_rerun_button"
                    )
                }
            }

            // Full Autonomous AI Video Director Pipeline Card
            StudioSurfaceCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ai_autonomous_pipeline_card")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Autonomous AI Auto-Edit",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (giphyEnabled) "GIPHY + Free" else "100% Free Assets",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.testTag("ai_autonomous_gif_source_badge")
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Analyzes video frames, motion, speech & beats to auto-cut, grade, animate, caption, and add music, SFX, B-roll & GIFs in one undoable pass.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                AiStyleTemplateStackCarousel(
                    selectedVibe = selectedVibe,
                    onSelectVibe = { selectedVibe = it },
                    hapticsEnabled = hapticsEnabled
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_auto_toggles_row")
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StudioBorderlessButton(
                        text = "Auto-Cut",
                        selected = optAutoCut,
                        onClick = { optAutoCut = !optAutoCut },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "ai_auto_toggle_cut"
                    )
                    StudioBorderlessButton(
                        text = "Captions",
                        selected = optCaptions,
                        onClick = { optCaptions = !optCaptions },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "ai_auto_toggle_captions"
                    )
                    StudioBorderlessButton(
                        text = "Color & FX",
                        selected = optColorFx,
                        onClick = { optColorFx = !optColorFx },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "ai_auto_toggle_color"
                    )
                    StudioBorderlessButton(
                        text = "Motion",
                        selected = optMotion,
                        onClick = { optMotion = !optMotion },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "ai_auto_toggle_motion"
                    )
                    StudioBorderlessButton(
                        text = "Music",
                        selected = optMusic,
                        onClick = { optMusic = !optMusic },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "ai_auto_toggle_music"
                    )
                    StudioBorderlessButton(
                        text = "SFX",
                        selected = optSfx,
                        onClick = { optSfx = !optSfx },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "ai_auto_toggle_sfx"
                    )
                    StudioBorderlessButton(
                        text = "B-Roll",
                        selected = optBroll,
                        onClick = { optBroll = !optBroll },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "ai_auto_toggle_broll"
                    )
                    StudioBorderlessButton(
                        text = if (giphyEnabled) "GIPHY" else "GIFs",
                        selected = optGifs,
                        onClick = { optGifs = !optGifs },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "ai_auto_toggle_gifs"
                    )
                    StudioBorderlessButton(
                        text = "Titles",
                        selected = optTitles,
                        onClick = { optTitles = !optTitles },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "ai_auto_toggle_titles"
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = directorPrompt,
                    onValueChange = { directorPrompt = it },
                    placeholder = { Text("Optional direction, e.g. travel vlog with warm film mist & upbeat cuts") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_director_prompt_input")
                )
                Spacer(modifier = Modifier.height(8.dp))
                StudioPrimaryPillButton(
                    text = "Auto-Edit Full Video (${selectedVibe.label})",
                    leadingIcon = AppIcons.Sparkle,
                    onClick = {
                        onDismiss()
                        onRunAutonomousAiEdit(
                            com.kimo.core.ai.AiAutoEditOptions(
                                vibe = selectedVibe,
                                autoCutSilence = optAutoCut,
                                autoCaptions = optCaptions,
                                autoColorAndFx = optColorFx,
                                autoMotionAndCuts = optMotion,
                                autoMusic = optMusic,
                                autoSfx = optSfx,
                                autoBroll = optBroll,
                                autoGifsAndStickers = optGifs,
                                autoTitles = optTitles,
                                customPrompt = directorPrompt.trim()
                            )
                        )
                    },
                    hapticsEnabled = hapticsEnabled,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "ai_autonomous_run_button"
                )
                if (lastAutonomousAiReport != null) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ai_autonomous_report_row"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = lastAutonomousAiReport.toCompactBadgeSummary(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (onUndoAutonomousAiEdit != null) {
                            Spacer(modifier = Modifier.width(8.dp))
                            StudioBorderlessButton(
                                text = "Undo",
                                onClick = {
                                    onUndoAutonomousAiEdit()
                                    onDismiss()
                                },
                                hapticsEnabled = hapticsEnabled,
                                testTag = "ai_autonomous_undo_button"
                            )
                        }
                    }
                }
            }

            // Quick Single-Task Gemini Recipes Card
            StudioSurfaceCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ai_director_card")
            ) {
                Text(
                    text = "Quick AI Recipes",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StudioBorderlessButton(
                        text = "Behind-Subject Hook",
                        leadingIcon = AppIcons.Sparkle,
                        selected = true,
                        onClick = {
                            onDismiss()
                            onAiStyleDepthTypography()
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "ai_director_quick_depth_type"
                    )
                    StudioBorderlessButton(
                        text = "Cinematic Grade",
                        selected = false,
                        onClick = {
                            onDismiss()
                            onRunCanvasAiEditDirector("Apply cinematic warm color grade, smooth Ken Burns motion, and crisp studio speech denoise")
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "ai_director_quick_cinema"
                    )
                    StudioBorderlessButton(
                        text = "Reel Hook + Cutout",
                        selected = false,
                        onClick = {
                            onDismiss()
                            onRunCanvasAiEditDirector("Create a punchy 9:16 social reel edit with bold behind-subject typography hook, clean speech, and energetic captions")
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "ai_director_quick_reel"
                    )
                    StudioBorderlessButton(
                        text = "AI Beat-Sync",
                        selected = false,
                        onClick = {
                            onDismiss()
                            onRunAiBeatSync()
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "ai_director_quick_beat_sync"
                    )
                    StudioBorderlessButton(
                        text = "AI Punch-In & B-Roll",
                        selected = false,
                        onClick = {
                            onDismiss()
                            onRunAiBrollPunchIn()
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "ai_director_quick_broll_punch_in"
                    )
                    StudioBorderlessButton(
                        text = "Polish Captions",
                        selected = false,
                        onClick = {
                            onDismiss()
                            onAiPolishCaptions()
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "ai_director_quick_polish_captions"
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                StudioBorderlessButton(
                    text = "Run Quick Single-Clip Polish",
                    leadingIcon = AppIcons.Sparkle,
                    onClick = {
                        val prompt = directorPrompt.trim().ifBlank {
                            "Enhance color, camera motion, voice clarity, and bold behind-subject hook title"
                        }
                        onDismiss()
                        onRunCanvasAiEditDirector(prompt)
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "ai_director_run_button"
                )
            }

            // Engine Selector Capsule: Offline Local AI vs Optional Cloud AI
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
                            com.kimo.design.components.StudioLoadingSpinner(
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
        border = if (!LocalStudioBorderless.current) BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)) else null,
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
