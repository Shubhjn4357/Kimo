package com.kimo.domain.clipping

import kotlinx.serialization.Serializable

@Serializable
data class EditPlanClipInstruction(
    val sourceAssetId: String,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val timelineOrder: Int,
    val motionPresetId: String,
    val transitionType: String = "CROSS_DISSOLVE",
    val transitionDurationMs: Long = 350L,
    val reframeTarget: String = "FACE_CENTERED",
    val reason: String = ""
)

@Serializable
data class EditPlanSubtitleConfig(
    val enabled: Boolean = true,
    val languageCode: String = "en",
    val targetTranslationCode: String? = null,
    val templateId: String = "hormozi",
    val burnInOnExport: Boolean = true
)

@Serializable
data class EditPlanAudioConfig(
    val noiseCleanEnabled: Boolean = true,
    val presetName: String = "STUDIO_SPEECH",
    val musicPlacementVolume: Float = 0.35f,
    val fadeInMs: Long = 350L,
    val fadeOutMs: Long = 600L
)

@Serializable
data class EditPlan(
    val id: String,
    val prompt: String,
    val targetDurationSec: Int,
    val aspectRatioLabel: String = "9:16",
    val clips: List<EditPlanClipInstruction>,
    val subtitles: EditPlanSubtitleConfig = EditPlanSubtitleConfig(),
    val audio: EditPlanAudioConfig = EditPlanAudioConfig(),
    val plannerSource: String = "Deterministic Local Planner",
    val summary: String = ""
)
