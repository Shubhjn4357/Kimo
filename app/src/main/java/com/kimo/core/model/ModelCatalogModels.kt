package com.kimo.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class ModelCategory {
    VISION,
    SPEECH_TO_TEXT,
    TRANSLATION,
    TEXT_TO_SPEECH
}

@Serializable
enum class ModelInstallStatus {
    NOT_DOWNLOADED,
    DOWNLOADING,
    VERIFYING,
    INSTALLED,
    FAILED
}

@Serializable
data class ModelCompanionFile(
    val fileName: String,
    val downloadUrl: String,
    val expectedSha256: String? = null,
    val approxSizeMb: Double = 0.0
)

@Serializable
data class LocalModelSpec(
    val id: String,
    val name: String,
    val provider: String,
    val category: ModelCategory,
    val version: String,
    val approxSizeMb: Double,
    val downloadUrl: String,
    val expectedSha256: String?,
    val languages: List<String>,
    val licenseName: String,
    val description: String,
    val isRecommendedStarter: Boolean = false,
    val companionFiles: List<ModelCompanionFile> = emptyList()
)

@Serializable
data class MotionTemplatePreset(
    val id: String,
    val name: String,
    val category: String,
    val description: String,
    val defaultAspect: AspectRatioPreset,
    val defaultDurationSec: Int,
    val tags: List<String>,
    val colorPresetId: String = "cinematic_teal_amber",
    val motionPresetId: String = "KEN_BURNS",
    val subtitleTemplateId: String = "hormozi",
    val transitionType: String = "dissolve",
    val accentHex: Long = 0xFF38BDF8L,
    val secondaryHex: Long = 0xFFEF232CL,
    val headlineSample: String = "KIMO STUDIO",
    val captionSample: String = "Smooth creator motion"
)
