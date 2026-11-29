package com.kimo.engine.analysis

import com.kimo.domain.analysis.AssetIntelligenceBundle
import com.kimo.domain.common.OperationResult
import com.kimo.domain.media.AnalysisPipelineStage
import com.kimo.domain.media.StudioMediaAsset
import com.kimo.engine.AudioAnalysisEngine
import com.kimo.engine.MediaProbeEngine
import com.kimo.engine.SceneDetectionEngine
import com.kimo.engine.SpeechTranscriptionEngine
import com.kimo.engine.TemporalTracker
import com.kimo.engine.VisionIntelligenceEngine

/**
 * Multi-stage offline intelligence coordinator running Probing -> Audio DSP ->
 * Scene Cuts -> Speech/Transcript -> Vision Quality -> Temporal Tracking per asset.
 */
class LocalMediaIntelligenceOrchestrator(
    private val probeEngine: MediaProbeEngine,
    private val audioEngine: AudioAnalysisEngine,
    private val sceneEngine: SceneDetectionEngine,
    private val speechEngine: SpeechTranscriptionEngine,
    private val visionEngine: VisionIntelligenceEngine,
    private val temporalTracker: TemporalTracker
) {
    suspend fun analyzeAsset(
        asset: StudioMediaAsset,
        languageHint: String = "auto",
        detailedMode: Boolean = false,
        onStageChanged: suspend (AnalysisPipelineStage) -> Unit = {}
    ): OperationResult<AssetIntelligenceBundle> {
        onStageChanged(AnalysisPipelineStage.PROBING)
        val probeOutcome = probeEngine.probe(asset)
        val probe = when (probeOutcome) {
            is OperationResult.Success -> probeOutcome.data
            is OperationResult.Failure -> return probeOutcome
        }

        onStageChanged(AnalysisPipelineStage.EXTRACTING_AUDIO)
        val audioReport = audioEngine.analyzeAudio(asset, probe)

        onStageChanged(AnalysisPipelineStage.DETECTING_SCENES)
        val scenes = sceneEngine.detectScenes(asset, probe, detailedMode)

        onStageChanged(AnalysisPipelineStage.TRANSCRIBING)
        val transcript = if (probe.audioAvailable) {
            when (val asrOutcome = speechEngine.transcribe(asset, languageHint, audioReport)) {
                is OperationResult.Success -> asrOutcome.data
                is OperationResult.Failure -> null // Transcription is optional; deterministic DSP still succeeds
            }
        } else {
            null
        }

        onStageChanged(AnalysisPipelineStage.DETECTING_SUBJECTS)
        val (visualQuality, frameSamples) = visionEngine.analyzeVisual(asset, probe, detailedMode)
        val tracks = temporalTracker.associateTracks(asset.id, frameSamples)

        return OperationResult.Success(
            AssetIntelligenceBundle(
                assetId = asset.id,
                probe = probe,
                scenes = scenes,
                audio = audioReport,
                transcript = transcript,
                tracks = tracks,
                visualQuality = visualQuality,
                detailedModeUsed = detailedMode,
                analyzedAtMs = System.currentTimeMillis()
            )
        )
    }
}
