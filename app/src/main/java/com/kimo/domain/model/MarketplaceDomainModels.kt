package com.kimo.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class RecommendationTier(val label: String) {
    GOOD("Good"),
    RECOMMENDED("Recommended"),
    BEST("Best")
}

@Serializable
enum class ModelTask(val label: String) {
    AUTO_SUBTITLES("Automatic Subtitles"),
    BACKGROUND_REMOVAL("Background Removal"),
    MULTI_PERSON_TRACKING("Multi-Person Tracking"),
    VOICEOVER_TTS("Voiceover Synthesis"),
    TRANSLATION("Automatic Translation"),
    PROMPT_TO_EDIT("Prompt-to-Edit Planner"),
    DEPTH_EFFECTS("Depth Cinematic Effects"),
    VISION_ANALYSIS("Visual Scene Analysis"),
    SENTENCE_EMBEDDING("Semantic Embeddings")
}

@Serializable
enum class ModelRuntimeKind(val label: String) {
    SYSTEM_ANDROID("Android Platform"),
    ONNX_RUNTIME("ONNX Runtime Mobile"),
    SHERPA_ONNX("Sherpa-ONNX"),
    MEDIA_PIPE("MediaPipe Tasks"),
    LITERT("LiteRT / TFLite"),
    CACTUS_LOCAL("Cactus Local Runtime"),
    PURE_KOTLIN_FALLBACK("Deterministic Kotlin")
}

@Serializable
enum class ModelLifecycleState {
    UNLOADED,
    DOWNLOADING,
    VERIFYING,
    INSTALLING,
    READY,
    LOADING,
    RUNNING,
    UNLOADING,
    FAILED
}

@Serializable
data class ModelBenchmarkProfile(
    val measuredTokensOrFramesPerSec: Float? = null,
    val measuredLatencyMsFor10sClip: Long? = null,
    val accuracySummary: String = "Unmeasured on this device",
    val sampleCount: Int = 0
)

@Serializable
data class MarketplaceModelSpec(
    val id: String,
    val name: String,
    val provider: String,
    val version: String,
    val downloadUrl: String,
    val pinnedRevision: String,
    val expectedSha256: String?,
    val sizeBytes: Long,
    val licenseName: String,
    val runtime: ModelRuntimeKind,
    val supportedAbis: List<String>,
    val supportedTasks: List<ModelTask>,
    val supportedLanguages: List<String>,
    val ramRequirementMb: Int,
    val storageRequirementMb: Int,
    val minAndroidSdk: Int,
    val benchmarkProfile: ModelBenchmarkProfile = ModelBenchmarkProfile(),
    val dependencies: List<String> = emptyList(),
    val description: String = ""
) {
    val approxSizeMb: Double get() = sizeBytes / (1024.0 * 1024.0)
}

@Serializable
data class DeviceCapabilityProfile(
    val totalRamMb: Int,
    val availableRamMb: Int,
    val availableStorageMb: Long,
    val androidApiLevel: Int,
    val supportedAbis: List<String>,
    val cpuCores: Int,
    val hasGpuDelegate: Boolean = false,
    val thermalStatusCode: Int = 0
)

@Serializable
data class ModelRecommendation(
    val model: MarketplaceModelSpec,
    val tier: RecommendationTier,
    val isCompatible: Boolean,
    val compatibilityNotes: String,
    val installState: ModelLifecycleState
)
