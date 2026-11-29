package com.kimo.domain.media

import kotlinx.serialization.Serializable

@Serializable
enum class MediaKind {
    VIDEO,
    IMAGE,
    AUDIO
}

@Serializable
enum class AssetAnalysisStatus {
    PENDING,
    PROBING,
    ANALYZING,
    PARTIAL,
    COMPLETED,
    FAILED,
    UNSUPPORTED_CODEC
}

@Serializable
enum class AnalysisPipelineStage(val label: String, val stepIndex: Int, val totalSteps: Int = 9) {
    IMPORTING("Importing", 1),
    PROBING("Probing", 2),
    EXTRACTING_AUDIO("Extracting Audio", 3),
    DETECTING_SCENES("Detecting Scenes", 4),
    TRANSCRIBING("Transcribing", 5),
    DETECTING_SUBJECTS("Detecting Subjects", 6),
    GENERATING_CANDIDATES("Generating Candidates", 7),
    SCORING("Scoring", 8),
    PREPARING_RESULTS("Preparing Results", 9)
}

@Serializable
data class StudioMediaAsset(
    val id: String,
    val uri: String,
    val displayName: String,
    val mimeType: String,
    val mediaKind: MediaKind = MediaKind.VIDEO,
    val fileSize: Long = 0L,
    val durationMs: Long = 0L,
    val width: Int = 0,
    val height: Int = 0,
    val frameRate: Float = 0f,
    val videoCodec: String? = null,
    val audioCodec: String? = null,
    val audioAvailable: Boolean = false,
    val importTimestamp: Long = 0L,
    val analysisStatus: AssetAnalysisStatus = AssetAnalysisStatus.PENDING,
    val thumbnailReference: String? = null,
    val checksum: String = "",
    val rotationDegrees: Int = 0,
    val bitrateBps: Long = 0L,
    val isVariableFrameRate: Boolean = false,
    val orderIndex: Int = 0,
    val failureReason: String? = null
)

@Serializable
data class ClipAnalysisSession(
    val id: String,
    val title: String,
    val assetIds: List<String> = emptyList(),
    val stage: AnalysisPipelineStage = AnalysisPipelineStage.IMPORTING,
    val progress: Float = 0f,
    val isRunning: Boolean = false,
    val completedAssetIds: List<String> = emptyList(),
    val errorMessage: String? = null,
    val createdAtMs: Long = 0L,
    val updatedAtMs: Long = 0L
)
