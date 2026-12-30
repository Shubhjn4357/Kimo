package com.kimo.features.studio

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kimo.R
import com.kimo.ai.critic.SelfGradeReport
import com.kimo.ai.critic.SelfGradingUiState
import com.kimo.ai.inspector.MediaManifest
import com.kimo.ai.tools.ToolExecutionPill
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.design.components.StudioBorderlessButton
import com.kimo.design.components.StudioBottomDrawer
import com.kimo.design.components.StudioLoadingSpinner
import com.kimo.design.components.StudioPrimaryPillButton
import com.kimo.design.components.StudioSurfaceCard
import com.kimo.design.tokens.KimoDesign
import com.kimo.design.tokens.KimoSpacing

enum class CopilotMessageRole {
    USER,
    ASSISTANT
}

data class StudioCopilotChatMessage(
    val id: String,
    val role: CopilotMessageRole,
    val text: String,
    val pills: List<ToolExecutionPill> = emptyList(),
    val gradeReport: SelfGradeReport? = null
)

data class StudioCopilotUiState(
    val isWorking: Boolean = false,
    val activeStatusText: String = "",
    val messages: List<StudioCopilotChatMessage> = emptyList(),
    val selfGradingState: SelfGradingUiState = SelfGradingUiState(),
    val canRevertSnapshot: Boolean = false,
    val lastManifest: MediaManifest? = null,
    val livePills: List<ToolExecutionPill> = emptyList()
)

@Composable
fun StudioAiCopilotSheet(
    state: StudioCopilotUiState,
    hapticsEnabled: Boolean,
    onSendPrompt: (String) -> Unit,
    onApplyBarsolTemplate: () -> Unit,
    onRunSelfGrade: () -> Unit,
    onRevertLastAiPass: () -> Unit,
    onSeekTimelineUs: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    var promptDraft by rememberSaveable { mutableStateOf("") }
    val scrollState = rememberScrollState()

    LaunchedEffect(state.messages.size) {
        if (state.messages.isNotEmpty()) {
            runCatching { scrollState.animateScrollTo(scrollState.maxValue) }
        }
    }

    StudioBottomDrawer(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = KimoSpacing.sm)
                .testTag("copilot_sheet_root"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Calm, spacious single-line header (zero title truncation)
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
                    Box(
                        modifier = Modifier
                            .size(32.dp)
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.studio_copilot_title),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                Text(
                                    text = stringResource(R.string.studio_copilot_badge),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = if (state.isWorking) {
                                state.activeStatusText.ifBlank { "Working on timeline…" }
                            } else {
                                "On-device analysis • Undoable edits"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (state.isWorking) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("copilot_close_button")
                ) {
                    Icon(
                        imageVector = AppIcons.Close,
                        contentDescription = stringResource(R.string.studio_copilot_close_cd),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Clean 1-row action strip: Primary + Self-Grade + Undo AI
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StudioPrimaryPillButton(
                    text = "Barsol Cut",
                    leadingIcon = AppIcons.Sparkle,
                    enabled = !state.isWorking,
                    onClick = onApplyBarsolTemplate,
                    hapticsEnabled = hapticsEnabled,
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp),
                    testTag = "copilot_apply_barsol_button"
                )
                StudioBorderlessButton(
                    text = "Grade",
                    leadingIcon = EditorIcons.FocusCenter,
                    selected = state.selfGradingState.latestReport != null,
                    enabled = !state.isWorking,
                    onClick = onRunSelfGrade,
                    hapticsEnabled = hapticsEnabled,
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                    testTag = "copilot_self_grade_button"
                )
                StudioBorderlessButton(
                    text = "Undo",
                    leadingIcon = EditorIcons.Undo,
                    enabled = state.canRevertSnapshot && !state.isWorking,
                    onClick = onRevertLastAiPass,
                    hapticsEnabled = hapticsEnabled,
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                    testTag = "copilot_revert_button"
                )
            }

            // Scrollable Scorecard & Conversation Stream
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(scrollState),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (state.isWorking) {
                    StudioSurfaceCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("copilot_working_banner")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            StudioLoadingSpinner(
                                color = MaterialTheme.colorScheme.primary,
                                strokeWidth = 2.5.dp,
                                size = 18.dp
                            )
                            Text(
                                text = state.activeStatusText.ifBlank { "Applying timeline edits…" },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        if (state.livePills.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            ToolPillStrip(
                                pills = state.livePills,
                                hapticsEnabled = hapticsEnabled,
                                onSeekTimelineUs = onSeekTimelineUs
                            )
                        }
                    }
                }

                val latestReport = state.selfGradingState.latestReport
                if (latestReport != null) {
                    SelfGradeScorecardCard(
                        report = latestReport,
                        gradingState = state.selfGradingState
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("copilot_chat_list"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (state.messages.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "Ready to edit",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Tap a starter below or describe cuts, titles, captions, grade, or audio cleanup.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        state.messages.takeLast(30).forEach { msg ->
                            CopilotMessageBubble(
                                message = msg,
                                hapticsEnabled = hapticsEnabled,
                                onSeekTimelineUs = onSeekTimelineUs
                            )
                        }
                    }
                }
            }

            // Sleek horizontal quick prompts strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .testTag("copilot_quick_prompts_row"),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val quickPrompts = listOf(
                    "Trim pauses" to "Trim silent pauses cleanly",
                    "Hook title" to "Add a bold behind-subject hook title",
                    "Curved caption" to "Add a curved caption below shoulders",
                    "Punch-ins" to "Add punch-in zooms on beats",
                    "Cinema grade" to "Apply high-contrast cinema color grade"
                )
                quickPrompts.forEach { (label, fullPrompt) ->
                    StudioBorderlessButton(
                        text = label,
                        enabled = !state.isWorking,
                        onClick = { onSendPrompt(fullPrompt) },
                        hapticsEnabled = hapticsEnabled,
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                        testTag = "copilot_quick_${label.lowercase().replace(' ', '_').replace('-', '_')}"
                    )
                }
            }

            // Soft borderless pill composer
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 4.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    TextField(
                        value = promptDraft,
                        onValueChange = { promptDraft = it },
                        placeholder = {
                            Text(
                                text = stringResource(R.string.studio_copilot_prompt_hint),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        singleLine = true,
                        enabled = !state.isWorking,
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            disabledContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                            disabledIndicatorColor = Color.Transparent
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                val clean = promptDraft.trim()
                                if (clean.isNotEmpty() && !state.isWorking) {
                                    promptDraft = ""
                                    onSendPrompt(clean)
                                }
                            }
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("copilot_prompt_input")
                    )
                    IconButton(
                        onClick = {
                            val clean = promptDraft.trim()
                            if (clean.isNotEmpty() && !state.isWorking) {
                                promptDraft = ""
                                onSendPrompt(clean)
                            }
                        },
                        enabled = promptDraft.isNotBlank() && !state.isWorking,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(
                                if (promptDraft.isNotBlank() && !state.isWorking) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    Color.Transparent
                                }
                            )
                            .testTag("copilot_send_button")
                    ) {
                        Icon(
                            imageVector = AppIcons.ArrowUpBold,
                            contentDescription = stringResource(R.string.studio_copilot_send_cd),
                            tint = if (promptDraft.isNotBlank() && !state.isWorking) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CopilotMessageBubble(
    message: StudioCopilotChatMessage,
    hapticsEnabled: Boolean,
    onSeekTimelineUs: (Long) -> Unit
) {
    val isUser = message.role == CopilotMessageRole.USER
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("copilot_message_${message.id}"),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = if (isUser) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            },
            modifier = Modifier.widthIn(max = 340.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isUser) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )
                if (message.pills.isNotEmpty()) {
                    ToolPillStrip(
                        pills = message.pills,
                        hapticsEnabled = hapticsEnabled,
                        onSeekTimelineUs = onSeekTimelineUs
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ToolPillStrip(
    pills: List<ToolExecutionPill>,
    hapticsEnabled: Boolean,
    onSeekTimelineUs: (Long) -> Unit
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        pills.forEach { pill ->
            val canSeek = pill.seekTimeUs != null
            StudioBorderlessButton(
                text = pill.label,
                leadingIcon = if (canSeek) EditorIcons.Play else AppIcons.CheckCircle,
                selected = canSeek,
                enabled = canSeek,
                onClick = { pill.seekTimeUs?.let(onSeekTimelineUs) },
                hapticsEnabled = hapticsEnabled,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                testTag = "copilot_tool_pill_${pill.toolName}"
            )
        }
    }
}

@Composable
private fun SelfGradeScorecardCard(
    report: SelfGradeReport,
    gradingState: SelfGradingUiState
) {
    val scores = report.scores
    val total = scores.totalScore
    val progressionText = if (gradingState.iterationScores.size >= 2) {
        gradingState.iterationScores.joinToString(" -> ")
    } else {
        "Pass ${report.iterationIndex}: $total/100"
    }

    StudioSurfaceCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("copilot_scorecard_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.studio_copilot_scorecard_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = progressionText,
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = if (gradingState.rolledBackDueToRegression) KimoDesign.colors.warning else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("copilot_score_progression")
                )
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (total >= 85) KimoDesign.colors.success.copy(alpha = 0.16f) else MaterialTheme.colorScheme.primaryContainer
            ) {
                Text(
                    text = "$total/100",
                    style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.Bold,
                    color = if (total >= 85) KimoDesign.colors.success else MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                        .testTag("copilot_score_total")
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        // Compact 2-column × 3-row rubric grid (replaces 6 tall stacked bars)
        val pairs = listOf(
            Triple("Masks", scores.maskIntegrityScore, 20) to Triple("Safe-Zone", scores.captionSafeZoneScore, 20),
            Triple("Pacing", scores.pacingRhythmScore, 15) to Triple("Type & Color", scores.typographyPaletteScore, 15),
            Triple("Transitions", scores.transitionShaderScore, 15) to Triple("Audio Sync", scores.audioVisualSyncScore, 15)
        )
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            pairs.forEach { (left, right) ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CompactRubricCell(left.first, left.second, left.third, Modifier.weight(1f))
                    CompactRubricCell(right.first, right.second, right.third, Modifier.weight(1f))
                }
            }
        }

        if (report.criticalDefects.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Defects: ${report.criticalDefects.joinToString(" • ")}",
                style = MaterialTheme.typography.labelSmall,
                color = KimoDesign.colors.warning,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("copilot_defects_text")
            )
        }
    }
}

@Composable
private fun CompactRubricCell(
    label: String,
    score: Int,
    maxScore: Int,
    modifier: Modifier = Modifier
) {
    val fraction = (score.toFloat() / maxScore.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "$score/$maxScore",
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        LinearProgressIndicator(
            progress = { fraction },
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(4.dp)),
            color = if (fraction >= 0.8f) KimoDesign.colors.success else MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
        )
    }
}
