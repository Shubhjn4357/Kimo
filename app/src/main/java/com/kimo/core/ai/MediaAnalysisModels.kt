package com.kimo.core.ai

import com.kimo.core.motion.MotionPresetId
import com.kimo.core.motion.VisualEffectPresetId
import kotlinx.serialization.Serializable

@Serializable
enum class AiAnalysisMode {
    LOCAL_OFFLINE,
    GEMINI_WITH_LOCAL_FALLBACK
}

@Serializable
data class NormalizedBoundingBox(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val centerX: Float get() = ((left + right) * 0.5f).coerceIn(0f, 1f)
    val centerY: Float get() = ((top + bottom) * 0.5f).coerceIn(0f, 1f)
    val width: Float get() = (right - left).coerceIn(0f, 1f)
    val height: Float get() = (bottom - top).coerceIn(0f, 1f)
}

@Serializable
data class SmartClipSuggestion(
    val id: String,
    val title: String,
    val startUs: Long,
    val endUs: Long,
    val energyScore: Float,
    val reason: String
)

@Serializable
data class MediaAnalysisResult(
    val assetId: String,
    val engineLabel: String,
    val usedCloudGemini: Boolean,
    val cloudNotice: String? = null,
    val summary: String,
    val subjectBox: NormalizedBoundingBox,
    val averageLuminance: Float,
    val contrastScore: Float,
    val warmthScore: Float,
    val recommendedMotionPresetName: String,
    val recommendedLookName: String? = null,
    val smartCutSegments: List<SmartClipSuggestion> = emptyList(),
    val analyzedAtEpochMs: Long = System.currentTimeMillis()
) {
    fun recommendedMotionPreset(): MotionPresetId =
        runCatching { MotionPresetId.valueOf(recommendedMotionPresetName) }
            .getOrDefault(MotionPresetId.KEN_BURNS)

    fun recommendedLook(): VisualEffectPresetId? =
        recommendedLookName?.let { name ->
            runCatching { VisualEffectPresetId.valueOf(name) }.getOrNull()
        }
}

sealed interface AiAnalysisUiState {
    data object Idle : AiAnalysisUiState
    data class Analyzing(val message: String) : AiAnalysisUiState
    data class Ready(val result: MediaAnalysisResult) : AiAnalysisUiState
    data class Error(val message: String) : AiAnalysisUiState
}
