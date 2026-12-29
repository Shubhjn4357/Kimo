package com.kimo.features.studio

import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import com.kimo.ai.critic.SelfGradeReport
import com.kimo.ai.critic.SelfGradeRubricScores
import com.kimo.ai.critic.SelfGradingUiState
import com.kimo.ai.tools.ToolExecutionPill
import com.kimo.core.ai.AiAnalysisMode
import com.kimo.core.ai.AiAnalysisUiState
import com.kimo.design.tokens.KimoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp")
class StudioAiCopilotPhase5Test {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun copilotSheetRendersScorecardSeeksTimelineOnPillClickAndHonorsTouchTargets() {
        var sentPrompt: String? = null
        var appliedBarsol = false
        var ranSelfGrade = false
        var revertedPass = false
        var seekedUs: Long? = null

        val report = SelfGradeReport(
            scores = SelfGradeRubricScores(
                maskIntegrityScore = 18,
                captionSafeZoneScore = 19,
                pacingRhythmScore = 14,
                typographyPaletteScore = 14,
                transitionShaderScore = 13,
                audioVisualSyncScore = 13
            ),
            criticalDefects = emptyList(),
            summary = "Passed Barsol quality rubric.",
            iterationIndex = 2
        )

        val state = StudioCopilotUiState(
            isWorking = false,
            canRevertSnapshot = true,
            selfGradingState = SelfGradingUiState(
                isRunning = false,
                currentIteration = 2,
                maxIterations = 3,
                iterationScores = listOf(68, 91),
                latestReport = report
            ),
            messages = listOf(
                StudioCopilotChatMessage(
                    id = "m1",
                    role = CopilotMessageRole.USER,
                    text = "Make this feel like Barsol Media"
                ),
                StudioCopilotChatMessage(
                    id = "m2",
                    role = CopilotMessageRole.ASSISTANT,
                    text = "Added whip-pan pillar wipe and behind-subject title.",
                    pills = listOf(
                        ToolExecutionPill(
                            id = "p1",
                            toolName = "apply_transition",
                            label = "Applied Whip-Pan @ 1.3s",
                            seekTimeUs = 1_250_000L,
                            didMutate = true
                        )
                    )
                )
            )
        )

        composeRule.setContent {
            KimoTheme {
                StudioAiCopilotSheet(
                    state = state,
                    hapticsEnabled = false,
                    onSendPrompt = { sentPrompt = it },
                    onApplyBarsolTemplate = { appliedBarsol = true },
                    onRunSelfGrade = { ranSelfGrade = true },
                    onRevertLastAiPass = { revertedPass = true },
                    onSeekTimelineUs = { seekedUs = it },
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Verify 6-axis scorecard renders progression and total
        composeRule.onNodeWithTag("copilot_scorecard_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("copilot_score_progression").assertTextContains("68 -> 91")
        composeRule.onNodeWithTag("copilot_score_total").assertTextContains("91/100")

        // Verify clickable tool pill seeks exact timeline timestamp and satisfies 48dp touch target
        composeRule.onNodeWithTag("copilot_tool_pill_apply_transition")
            .performScrollTo()
            .assertHeightIsAtLeast(48.dp)
            .assertIsDisplayed()
            .performClick()
        composeRule.waitForIdle()
        assertEquals(1_250_000L, seekedUs)

        // Verify quick actions and minimum 48dp touch targets (pinned header & quick-action bar)
        composeRule.onNodeWithTag("copilot_apply_barsol_button")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeRule.waitForIdle()
        assertTrue(appliedBarsol)

        composeRule.onNodeWithTag("copilot_self_grade_button")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeRule.waitForIdle()
        assertTrue(ranSelfGrade)

        composeRule.onNodeWithTag("copilot_revert_button")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeRule.waitForIdle()
        assertTrue(revertedPass)

        composeRule.onNodeWithTag("copilot_close_button").assertHeightIsAtLeast(48.dp)

        // Verify sending prompt
        composeRule.onNodeWithTag("copilot_prompt_input").performTextInput("Less red flash")
        composeRule.onNodeWithTag("copilot_send_button")
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeRule.waitForIdle()
        assertEquals("Less red flash", sentPrompt)
    }

    @Test
    fun analyzeDrawerExposesCopilotLauncherButton() {
        var openedCopilot = false
        composeRule.setContent {
            KimoTheme {
                StudioAiAnalyzeDrawer(
                    mode = AiAnalysisMode.LOCAL_OFFLINE,
                    state = AiAnalysisUiState.Idle,
                    hapticsEnabled = false,
                    onModeChange = {},
                    onRunAnalysis = {},
                    onApplySmartFramingAndMotion = {},
                    onApplySmartCut = { _, _ -> },
                    onOpenCopilot = { openedCopilot = true },
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithTag("ai_drawer_open_copilot_button").performClick()
        assertTrue(openedCopilot)
    }
}
