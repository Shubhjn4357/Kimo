package com.kimo.engine

import com.kimo.domain.analysis.AudioIntelligenceReport
import com.kimo.domain.analysis.AssetIntelligenceBundle
import com.kimo.domain.analysis.MediaProbeReport
import com.kimo.domain.analysis.NormalizedRect
import com.kimo.domain.analysis.ObjectTrack
import com.kimo.domain.analysis.SceneBoundary
import com.kimo.domain.analysis.VisualQualitySummary
import com.kimo.domain.clipping.ClipCandidate
import com.kimo.domain.clipping.ClipScore
import com.kimo.domain.clipping.ClipScoreWeights
import com.kimo.domain.clipping.ClipScoringPreset
import com.kimo.domain.clipping.EditPlan
import com.kimo.domain.clipping.TargetClipDuration
import com.kimo.domain.common.OperationResult
import com.kimo.domain.media.StudioMediaAsset
import com.kimo.domain.transcription.TranscriptDocument

interface MediaProbeEngine {
    suspend fun probe(asset: StudioMediaAsset): OperationResult<MediaProbeReport>
}

interface SceneDetectionEngine {
    suspend fun detectScenes(
        asset: StudioMediaAsset,
        probe: MediaProbeReport,
        detailedMode: Boolean = false
    ): List<SceneBoundary>
}

interface AudioAnalysisEngine {
    suspend fun analyzeAudio(
        asset: StudioMediaAsset,
        probe: MediaProbeReport
    ): AudioIntelligenceReport?
}

interface SpeechTranscriptionEngine {
    val providerId: String
    suspend fun transcribe(
        asset: StudioMediaAsset,
        languageHint: String,
        audioReport: AudioIntelligenceReport?
    ): OperationResult<TranscriptDocument>
}

data class FrameDetectionSample(
    val timestampMs: Long,
    val faces: List<NormalizedRect>,
    val persons: List<NormalizedRect>,
    val objects: List<Pair<String, NormalizedRect>>,
    val sharpness: Float,
    val exposure: Float,
    val contrast: Float,
    val motionIntensity: Float,
    val hasMask: Boolean = false
)

interface VisionIntelligenceEngine {
    suspend fun analyzeVisual(
        asset: StudioMediaAsset,
        probe: MediaProbeReport,
        detailedMode: Boolean = false
    ): Pair<VisualQualitySummary, List<FrameDetectionSample>>
}

interface TemporalTracker {
    fun associateTracks(
        assetId: String,
        samples: List<FrameDetectionSample>
    ): List<ObjectTrack>
}

data class TopicSegment(
    val id: String,
    val startMs: Long,
    val endMs: Long,
    val text: String,
    val cohesionScore: Float,
    val keywords: List<String>
)

interface TranscriptSegmentationEngine {
    suspend fun segmentTopics(transcript: TranscriptDocument): List<TopicSegment>
}

interface ClipCandidateGeneratorPort {
    fun generateCandidates(
        bundle: AssetIntelligenceBundle,
        topics: List<TopicSegment>,
        targetDuration: TargetClipDuration,
        customDurationSec: Int = 30
    ): List<ClipCandidate>
}

interface ClipScoringEnginePort {
    fun scoreCandidates(
        candidates: List<ClipCandidate>,
        bundlesByAssetId: Map<String, AssetIntelligenceBundle>,
        preset: ClipScoringPreset = ClipScoringPreset.BALANCED,
        customWeights: ClipScoreWeights? = null
    ): List<ClipScore>
}

data class ReframeCropKeyframe(
    val timestampMs: Long,
    val cropBox: NormalizedRect,
    val secondaryBox: NormalizedRect? = null,
    val layoutMode: String = "SINGLE_CENTERED"
)

interface AutoReframeEnginePort {
    fun computeCropPath(
        bundle: AssetIntelligenceBundle,
        targetAspectWidth: Int,
        targetAspectHeight: Int,
        startMs: Long,
        endMs: Long,
        preferTwoPersonStacked: Boolean = false
    ): List<ReframeCropKeyframe>
}

interface PromptEditPlannerPort {
    suspend fun generateEditPlan(
        prompt: String,
        bundles: List<AssetIntelligenceBundle>,
        rankedScores: List<ClipScore>,
        allowCloudAssist: Boolean = false
    ): OperationResult<EditPlan>
}
