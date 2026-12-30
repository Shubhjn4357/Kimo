package com.kimo.features.studio

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kimo.R
import com.kimo.core.ai.AiAnalysisMode
import com.kimo.core.ai.AiAnalysisUiState
import com.kimo.core.ai.AiAutoEditOptions
import com.kimo.core.ai.AiAutoEditVibe
import com.kimo.core.ai.AutonomousAiEditReport
import com.kimo.core.ai.MediaAnalysisResult
import com.kimo.core.ai.SmartClipSuggestion
import com.kimo.core.assets.GiphyMediaClient
import com.kimo.core.ui.icons.AppIcons
import com.kimo.design.components.StudioBorderlessButton
import com.kimo.design.components.StudioBottomDrawer
import com.kimo.design.components.StudioPrimaryPillButton
import com.kimo.design.components.StudioSegmentedCapsule
import com.kimo.design.components.StudioSurfaceCard
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoSpacing

private enum class SmartAutoTab(val label: String) {
    AUTO_EDIT("Auto-Edit"),
    ANALYZE("Analyze")
}

@OptIn(ExperimentalLayoutApi::class)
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
    onRunAutonomousAiEdit: (AiAutoEditOptions) -> Unit = {},
    lastAutonomousAiReport: AutonomousAiEditReport? = null,
    onUndoAutonomousAiEdit: (() -> Unit)? = null,
    onAiStyleDepthTypography: () -> Unit = {},
    onAiPolishCaptions: () -> Unit = {},
    onRunAiBeatSync: () -> Unit = {},
    onRunAiBrollPunchIn: () -> Unit = {},
    onOpenVisionModelDownload: () -> Unit = {},
    onOpenCopilot: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val view = LocalView.current
    var activeTab by rememberSaveable { mutableStateOf(SmartAutoTab.AUTO_EDIT) }
    var showQuickRecipes by rememberSaveable { mutableStateOf(false) }
    var directorPrompt by rememberSaveable { mutableStateOf("") }
    var selectedVibe by rememberSaveable { mutableStateOf(AiAutoEditVibe.VIRAL_REEL) }
    var optAutoCut by rememberSaveable { mutableStateOf(true) }
    var optCaptions by rememberSaveable { mutableStateOf(true) }
    var optColorFx by rememberSaveable { mutableStateOf(true) }
    var optMotion by rememberSaveable { mutableStateOf(true) }
    var optMusic by rememberSaveable { mutableStateOf(true) }
    var optSfx by rememberSaveable { mutableStateOf(true) }
    var optBroll by rememberSaveable { mutableStateOf(true) }
    var optGifs by rememberSaveable { mutableStateOf(true) }
    var optTitles by rememberSaveable { mutableStateOf(true) }
    val giphyEnabled = GiphyMediaClient.isConfigured()

    val enabledToggleCount = listOf(
        optAutoCut, optCaptions, optColorFx, optMotion,
        optMusic, optSfx, optBroll, optGifs, optTitles
    ).count { it }

    StudioBottomDrawer(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = KimoSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Calm, uncrowded header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = AppIcons.Sparkle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.studio_ai_analyze_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (giphyEnabled) "Local-first • GIPHY ready" else "On-device AI editor",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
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
                    IconButton(
                        onClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onRunAnalysis(true)
                        },
                        enabled = state !is AiAnalysisUiState.Analyzing,
                        modifier = Modifier.testTag("ai_drawer_rerun_button")
                    ) {
                        Icon(
                            imageVector = AppIcons.Refresh,
                            contentDescription = "Rescan clip",
                            tint = if (state !is AiAnalysisUiState.Analyzing) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                            },
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // Focused 2-tab switcher keeps Auto-Edit calm and Analyze cleanly separated
            StudioSegmentedCapsule(
                items = SmartAutoTab.entries,
                selectedItem = activeTab,
                labelFor = { it.label },
                onSelect = { activeTab = it },
                hapticsEnabled = hapticsEnabled,
                testTagFor = { "smart_auto_tab_${it.name.lowercase()}" }
            )

            when (activeTab) {
                SmartAutoTab.AUTO_EDIT -> {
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
                                text = "One-tap full edit pipeline",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Text(
                                    text = if (giphyEnabled) "GIPHY + Local" else "Local-First",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                        .testTag("ai_autonomous_gif_source_badge")
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        AiStyleTemplateStackCarousel(
                            selectedVibe = selectedVibe,
                            onSelectVibe = { selectedVibe = it },
                            hapticsEnabled = hapticsEnabled
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Include in edit",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "$enabledToggleCount/9 active",
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        // Wrapping FlowRow ensures every toggle is immediately discoverable
                        FlowRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_auto_toggles_row"),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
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

                        Spacer(modifier = Modifier.height(12.dp))

                        TextField(
                            value = directorPrompt,
                            onValueChange = { directorPrompt = it },
                            placeholder = {
                                Text(
                                    text = "Optional note (e.g. punchy hook, warm film)",
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(18.dp),
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent,
                                disabledIndicatorColor = Color.Transparent
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_director_prompt_input")
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        StudioPrimaryPillButton(
                            text = "Auto-Edit (${selectedVibe.label})",
                            leadingIcon = AppIcons.Sparkle,
                            onClick = {
                                onDismiss()
                                onRunAutonomousAiEdit(
                                    AiAutoEditOptions(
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
                            Spacer(modifier = Modifier.height(10.dp))
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("ai_autonomous_report_row")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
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
                    }

                    // Collapsible Quick Recipes keeps the default view clean and scannable
                    StudioSurfaceCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ai_director_card")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    showQuickRecipes = !showQuickRecipes
                                }
                                .minimumInteractiveComponentSize()
                                .padding(vertical = 2.dp)
                                .testTag("ai_quick_recipes_toggle"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Quick Recipes",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "6 one-tap single-clip polishes",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                imageVector = if (showQuickRecipes) AppIcons.ExpandLess else AppIcons.ExpandMore,
                                contentDescription = if (showQuickRecipes) "Collapse quick recipes" else "Expand quick recipes",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        AnimatedVisibility(
                            visible = showQuickRecipes,
                            enter = fadeIn() + expandVertically(),
                            exit = fadeOut() + shrinkVertically()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    StudioBorderlessButton(
                                        text = "Depth Hook",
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
                                        onClick = {
                                            onDismiss()
                                            onRunCanvasAiEditDirector("Apply cinematic warm color grade, smooth Ken Burns motion, and crisp studio speech denoise")
                                        },
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "ai_director_quick_cinema"
                                    )
                                    StudioBorderlessButton(
                                        text = "Reel Hook",
                                        onClick = {
                                            onDismiss()
                                            onRunCanvasAiEditDirector("Create a punchy 9:16 social reel edit with bold behind-subject typography hook, clean speech, and energetic captions")
                                        },
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "ai_director_quick_reel"
                                    )
                                    StudioBorderlessButton(
                                        text = "Beat-Sync",
                                        onClick = {
                                            onDismiss()
                                            onRunAiBeatSync()
                                        },
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "ai_director_quick_beat_sync"
                                    )
                                    StudioBorderlessButton(
                                        text = "Punch-In & B-Roll",
                                        onClick = {
                                            onDismiss()
                                            onRunAiBrollPunchIn()
                                        },
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "ai_director_quick_broll_punch_in"
                                    )
                                    StudioBorderlessButton(
                                        text = "Polish Captions",
                                        onClick = {
                                            onDismiss()
                                            onAiPolishCaptions()
                                        },
                                        hapticsEnabled = hapticsEnabled,
                                        testTag = "ai_director_quick_polish_captions"
                                    )
                                }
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
                        }
                    }
                }

                SmartAutoTab.ANALYZE -> {
                    StudioAiAnalyzeTabContent(
                        mode = mode,
                        state = state,
                        hapticsEnabled = hapticsEnabled,
                        onModeChange = onModeChange,
                        onRunAnalysis = onRunAnalysis,
                        onApplySmartFramingAndMotion = onApplySmartFramingAndMotion,
                        onApplySmartCut = onApplySmartCut,
                        onOpenVisionModelDownload = onOpenVisionModelDownload,
                        onDismiss = onDismiss
                    )
                }
            }
        }
    }
}
