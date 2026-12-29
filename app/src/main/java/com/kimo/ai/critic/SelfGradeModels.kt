package com.kimo.ai.critic

import com.kimo.ai.inspector.MediaManifest
import com.kimo.ai.tools.ToolExecutionPill
import com.kimo.core.model.EditorProject
import kotlinx.serialization.Serializable

/**
 * 6-axis 100-point rubric evaluated by the Closed-Loop Self-Grading Critic Agent.
 * - Mask Integrity (0-20)
 * - Caption Safe-Zone (0-20)
 * - Pacing & Rhythm (0-15)
 * - Typography & 4-Color Palette (0-15)
 * - Transitions & Shaders (0-15)
 * - Audio-Visual Sync (0-15)
 */
@Serializable
data class SelfGradeRubricScores(
    val maskIntegrityScore: Int = 0,
    val captionSafeZoneScore: Int = 0,
    val pacingRhythmScore: Int = 0,
    val typographyPaletteScore: Int = 0,
    val transitionShaderScore: Int = 0,
    val audioVisualSyncScore: Int = 0
) {
    val totalScore: Int
        get() = maskIntegrityScore.coerceIn(0, 20) +
            captionSafeZoneScore.coerceIn(0, 20) +
            pacingRhythmScore.coerceIn(0, 15) +
            typographyPaletteScore.coerceIn(0, 15) +
            transitionShaderScore.coerceIn(0, 15) +
            audioVisualSyncScore.coerceIn(0, 15)
}

@Serializable
data class SelfGradePatchAction(
    val toolName: String,
    val argsJson: Map<String, String> = emptyMap(),
    val reason: String = ""
)

@Serializable
data class SelfGradeReport(
    val scores: SelfGradeRubricScores,
    val criticalDefects: List<String> = emptyList(),
    val summary: String = "",
    val suggestedPatches: List<SelfGradePatchAction> = emptyList(),
    val iterationIndex: Int = 1
) {
    val meetsTargetQuality: Boolean
        get() = scores.totalScore >= 85 && criticalDefects.isEmpty()
}

data class SelfGradingLoopResult(
    val finalProject: EditorProject,
    val finalManifest: MediaManifest?,
    val finalReport: SelfGradeReport,
    val reports: List<SelfGradeReport>,
    val iterationScores: List<Int>,
    val appliedPatches: List<ToolExecutionPill>,
    val rolledBackDueToRegression: Boolean,
    val bestSnapshotId: String?
)

data class SelfGradingUiState(
    val isRunning: Boolean = false,
    val currentIteration: Int = 0,
    val maxIterations: Int = 3,
    val iterationScores: List<Int> = emptyList(),
    val latestReport: SelfGradeReport? = null,
    val appliedPatches: List<ToolExecutionPill> = emptyList(),
    val rolledBackDueToRegression: Boolean = false,
    val statusLabel: String = ""
)
