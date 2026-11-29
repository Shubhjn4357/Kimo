package com.kimo.domain.analysis

import com.kimo.domain.transcription.TranscriptDocument
import kotlinx.serialization.Serializable

@Serializable
data class MediaProbeReport(
    val assetId: String,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val frameRate: Float,
    val isVariableFrameRate: Boolean,
    val videoCodec: String?,
    val audioCodec: String?,
    val audioAvailable: Boolean,
    val rotationDegrees: Int,
    val aspectRatio: Float,
    val bitrateBps: Long,
    val audioSampleRateHz: Int = 0,
    val audioChannelCount: Int = 0,
    val isIntegrityValid: Boolean = true,
    val failureReason: String? = null
)

@Serializable
enum class SceneTransitionType {
    ABRUPT_CUT,
    GRADUAL_DISSOLVE,
    FADE_TRANSITION,
    MOTION_SHIFT
}

@Serializable
data class SceneBoundary(
    val id: String,
    val assetId: String,
    val startMs: Long,
    val endMs: Long,
    val transitionType: SceneTransitionType,
    val confidence: Float,
    val histogramDelta: Float,
    val motionDelta: Float
)

@Serializable
data class AudioSegmentStats(
    val startMs: Long,
    val endMs: Long,
    val rmsDb: Float,
    val peakDb: Float,
    val noiseFloorDb: Float,
    val speechProbability: Float,
    val isClipping: Boolean,
    val isPause: Boolean,
    val isSpeech: Boolean,
    val isMusicLikely: Boolean,
    val energyDeltaDb: Float
)

@Serializable
data class AudioIntelligenceReport(
    val assetId: String,
    val avgRmsDb: Float,
    val peakDb: Float,
    val estimatedNoiseFloorDb: Float,
    val clippingRatio: Float,
    val speechCoverageRatio: Float,
    val pauseCount: Int,
    val segments: List<AudioSegmentStats>
)

@Serializable
data class NormalizedRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)
    val centerX: Float get() = ((left + right) * 0.5f).coerceIn(0f, 1f)
    val centerY: Float get() = ((top + bottom) * 0.5f).coerceIn(0f, 1f)
}

@Serializable
enum class DetectedSubjectKind {
    FACE,
    PERSON,
    OBJECT,
    SALIENT_REGION
}

@Serializable
data class TrackedObjectObservation(
    val timestampMs: Long,
    val detectionId: String,
    val box: NormalizedRect,
    val confidence: Float,
    val velocityX: Float = 0f,
    val velocityY: Float = 0f,
    val isOccluded: Boolean = false
)

@Serializable
data class ObjectTrack(
    val trackId: String,
    val assetId: String,
    val kind: DetectedSubjectKind,
    val label: String,
    val firstSeenMs: Long,
    val lastSeenMs: Long,
    val avgConfidence: Float,
    val visibilityRatio: Float,
    val motionIntensity: Float,
    val observations: List<TrackedObjectObservation>
)

@Serializable
data class VisualQualitySummary(
    val assetId: String,
    val sharpness: Float,
    val exposure: Float,
    val contrast: Float,
    val compositionScore: Float,
    val motionIntensity: Float,
    val cameraMotionScore: Float,
    val hasForegroundMask: Boolean = false,
    val dominantSubjectBox: NormalizedRect? = null
)

@Serializable
data class AssetIntelligenceBundle(
    val assetId: String,
    val probe: MediaProbeReport,
    val scenes: List<SceneBoundary>,
    val audio: AudioIntelligenceReport?,
    val transcript: TranscriptDocument?,
    val tracks: List<ObjectTrack>,
    val visualQuality: VisualQualitySummary,
    val detailedModeUsed: Boolean = false,
    val analyzedAtMs: Long = 0L
)
