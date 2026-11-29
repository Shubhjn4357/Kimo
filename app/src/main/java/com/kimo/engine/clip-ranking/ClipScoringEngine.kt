package com.kimo.engine.clipranking

import com.kimo.domain.analysis.AssetIntelligenceBundle
import com.kimo.domain.clipping.ClipCandidate
import com.kimo.domain.clipping.ClipScore
import com.kimo.domain.clipping.ClipScoreWeights
import com.kimo.domain.clipping.ClipScoringPreset
import com.kimo.engine.ClipScoringEnginePort
import kotlin.math.abs

/**
 * Deterministic 10-factor ClipScoringEngine.
 * Normalizes weights across actually-available signals so unavailable features
 * never receive false high scores. Never claims virality predictions.
 */
class ClipScoringEngine : ClipScoringEnginePort {

    override fun scoreCandidates(
        candidates: List<ClipCandidate>,
        bundlesByAssetId: Map<String, AssetIntelligenceBundle>,
        preset: ClipScoringPreset,
        customWeights: ClipScoreWeights?
    ): List<ClipScore> {
        val weights = (customWeights ?: weightsForPreset(preset)).normalized()
        return candidates.map { cand ->
            val bundle = bundlesByAssetId[cand.sourceAssetId]
            scoreSingleCandidate(cand, bundle, weights)
        }.sortedByDescending { it.overallScore }
    }

    private fun scoreSingleCandidate(
        cand: ClipCandidate,
        bundle: AssetIntelligenceBundle?,
        weights: ClipScoreWeights
    ): ClipScore {
        if (bundle == null) {
            return ClipScore(
                candidateId = cand.id,
                overallScore = 0.25f,
                individualScores = emptyMap(),
                confidence = 0.2f,
                positiveSignals = emptyList(),
                negativeSignals = listOf("Missing analysis bundle for source asset"),
                startTimeMs = cand.startTimeMs,
                endTimeMs = cand.endTimeMs,
                sourceAssetId = cand.sourceAssetId,
                explanation = "Insufficient analysis data; using baseline duration score."
            )
        }

        val start = cand.startTimeMs
        val end = cand.endTimeMs
        val durationMs = (end - start).coerceAtLeast(1L)

        val audioWin = bundle.audio?.segments?.filter { it.endMs > start && it.startMs < end }.orEmpty()
        val hasAudio = bundle.probe.audioAvailable && audioWin.isNotEmpty()
        val transcriptWin = bundle.transcript?.segments?.filter { it.endMs > start && it.startMs < end }.orEmpty()
        val hasTranscript = transcriptWin.isNotEmpty()
        val trackObs = bundle.tracks.flatMap { trk ->
            trk.observations.filter { it.timestampMs in start..end }.map { trk to it }
        }
        val hasSubjects = trackObs.isNotEmpty()

        val scores = LinkedHashMap<String, Float>()
        val availableWeights = LinkedHashMap<String, Float>()
        val positives = mutableListOf<String>()
        val negatives = mutableListOf<String>()

        // 1. Speech importance (15%)
        if (hasAudio || hasTranscript) {
            val speechRatio = if (hasAudio) {
                audioWin.count { it.isSpeech }.toFloat() / audioWin.size.coerceAtLeast(1)
            } else {
                0f
            }
            val wordDensity = if (hasTranscript) {
                val words = transcriptWin.sumOf { it.text.split(Regex("\\s+")).count { w -> w.isNotBlank() } }
                (words / (durationMs / 1000f) / 2.6f).coerceIn(0f, 1f)
            } else {
                speechRatio
            }
            val speechScore = (speechRatio * 0.55f + wordDensity * 0.45f).coerceIn(0f, 1f)
            scores["speechImportance"] = speechScore
            availableWeights["speechImportance"] = weights.speechImportance
            if (speechScore >= 0.65f) positives.add("Strong spoken clarity & cadence")
            else if (speechScore < 0.25f) negatives.add("Sparse speech presence")
        }

        // 2. Audio dynamics (10%) - capped to avoid double-counting speech
        if (hasAudio) {
            val rmsVals = audioWin.map { it.rmsDb }
            val avgDelta = audioWin.map { abs(it.energyDeltaDb) }.average().toFloat()
            val dynamicRange = ((rmsVals.maxOrNull() ?: -40f) - (rmsVals.minOrNull() ?: -40f)).coerceAtLeast(0f)
            val clipPenalty = if (audioWin.any { it.isClipping }) 0.15f else 0f
            val dynScore = ((avgDelta / 10f) * 0.55f + (dynamicRange / 22f) * 0.45f - clipPenalty).coerceIn(0f, 1f)
            scores["audioDynamics"] = dynScore
            availableWeights["audioDynamics"] = weights.audioDynamics
            if (dynScore >= 0.65f) positives.add("Expressive audio energy dynamics")
            if (clipPenalty > 0f) negatives.add("Audio clipping detected in segment")
        }

        // 3. Scene activity (10%)
        val overlappingScenes = bundle.scenes.filter { it.endMs > start && it.startMs < end }
        val cutsPerMin = (overlappingScenes.size.toFloat() / (durationMs / 60_000f).coerceAtLeast(0.1f))
        val sceneScore = (cutsPerMin / 6f).coerceIn(0.2f, 0.95f)
        scores["sceneActivity"] = sceneScore
        availableWeights["sceneActivity"] = weights.sceneActivity
        if (overlappingScenes.size >= 2) positives.add("Dynamic multi-shot visual pacing")

        // 4. Subject visibility (10%)
        if (bundle.tracks.isNotEmpty()) {
            val visRatio = if (hasSubjects) {
                val maxTrackObs = trackObs.groupBy { it.first.trackId }.maxOf { it.value.size }
                val avgConf = trackObs.map { it.second.confidence }.average().toFloat()
                ((maxTrackObs / 4f).coerceIn(0.2f, 1f) * avgConf).coerceIn(0f, 1f)
            } else {
                0.15f
            }
            scores["subjectVisibility"] = visRatio
            availableWeights["subjectVisibility"] = weights.subjectVisibility
            if (visRatio >= 0.65f) positives.add("Consistent subject framing")
            else if (visRatio < 0.3f) negatives.add("Subject visibility low or off-frame")
        }

        // 5. Semantic coherence (15%)
        if (hasTranscript) {
            val text = cand.transcriptExcerpt.trim()
            val endsCleanly = text.endsWith(".") || text.endsWith("!") || text.endsWith("?") || text.endsWith("।")
            val wordCount = text.split(Regex("\\s+")).count { it.isNotBlank() }
            val semScore = ((wordCount / 35f).coerceIn(0.25f, 0.85f) + if (endsCleanly) 0.15f else 0f).coerceIn(0f, 1f)
            scores["semanticCoherence"] = semScore
            availableWeights["semanticCoherence"] = weights.semanticCoherence
            if (semScore >= 0.7f) positives.add("Coherent topical block")
        }

        // 6. Hook potential (10% - opening 3s energy/subject/speech)
        val hookEnd = (start + 3_000L).coerceAtMost(end)
        val hookAudio = audioWin.filter { it.startMs < hookEnd }
        val hookSubjects = trackObs.any { it.second.timestampMs in start..hookEnd }
        val hookAudioScore = if (hookAudio.isNotEmpty()) {
            val peak = hookAudio.maxOf { it.rmsDb }
            ((peak + 45f) / 35f).coerceIn(0f, 1f)
        } else {
            0.35f
        }
        val hookScore = (hookAudioScore * 0.65f + (if (hookSubjects) 0.35f else 0.15f)).coerceIn(0f, 1f)
        scores["hookPotential"] = hookScore
        availableWeights["hookPotential"] = weights.hookPotential
        if (hookScore >= 0.7f) positives.add("Strong opening 3s presence")

        // 7. Expression / engagement cadence signals (10% - motion + cadence variation)
        val motionVar = bundle.visualQuality.motionIntensity.coerceIn(0f, 1f)
        val expScore = (motionVar * 0.55f + (if (hasSubjects) 0.40f else 0.15f)).coerceIn(0f, 1f)
        scores["expressionSignals"] = expScore
        availableWeights["expressionSignals"] = weights.expressionSignals

        // 8. Visual quality (10%)
        val vq = bundle.visualQuality
        val visualScore = (vq.sharpness * 0.35f + vq.exposure * 0.35f + (vq.contrast * 2.2f).coerceIn(0f, 1f) * 0.30f)
            .coerceIn(0f, 1f)
        scores["visualQuality"] = visualScore
        availableWeights["visualQuality"] = weights.visualQuality
        if (visualScore >= 0.68f) positives.add("Crisp exposure and sharpness")
        else if (visualScore < 0.35f) negatives.add("Low exposure or soft focus")

        // 9. Standalone context (5%)
        val standalone = if (hasTranscript) {
            if (cand.transcriptExcerpt.length >= 25) 0.8f else 0.45f
        } else {
            if (overlappingScenes.isNotEmpty()) 0.6f else 0.4f
        }
        scores["standaloneContext"] = standalone
        availableWeights["standaloneContext"] = weights.standaloneContext

        // 10. Ending quality (5% - ends near pause or sentence boundary)
        val tailAudio = audioWin.lastOrNull()
        val endingPause = tailAudio?.isPause == true
        val endingPunct = cand.transcriptExcerpt.trim().let {
            it.endsWith(".") || it.endsWith("!") || it.endsWith("?") || it.endsWith("।")
        }
        val endingScore = when {
            endingPunct || endingPause -> 0.88f
            hasAudio -> 0.52f
            else -> 0.55f
        }
        scores["endingQuality"] = endingScore
        availableWeights["endingQuality"] = weights.endingQuality

        // Normalize strictly over available factors so missing modalities never inflate scores
        val activeWeightSum = availableWeights.values.sum().coerceAtLeast(0.0001f)
        var weightedSum = 0f
        scores.forEach { (key, value) ->
            val w = (availableWeights[key] ?: 0f) / activeWeightSum
            weightedSum += value * w
        }

        val coverage = (activeWeightSum / 1.0f).coerceIn(0.25f, 1.0f)
        // Missing modalities are omitted from individualScores (never fabricated), and missing high-weight
        // modalities gently dampen overallScore via coverage alignment so silent clips cannot outrank speech in PODCAST mode.
        val modalityAlignment = (0.58f + 0.42f * coverage).coerceIn(0.58f, 1.0f)
        val finalOverall = (weightedSum * modalityAlignment).coerceIn(0f, 1f)
        val explanation = buildString {
            append("Score ${(finalOverall * 100).toInt()}/100 (confidence ${(coverage * 100).toInt()}%)")
            if (positives.isNotEmpty()) append(" • Strengths: ${positives.take(2).joinToString(", ")}")
            if (negatives.isNotEmpty()) append(" • Notes: ${negatives.take(1).joinToString(", ")}")
        }

        return ClipScore(
            candidateId = cand.id,
            overallScore = finalOverall,
            individualScores = scores,
            confidence = coverage,
            positiveSignals = positives,
            negativeSignals = negatives,
            startTimeMs = start,
            endTimeMs = end,
            sourceAssetId = cand.sourceAssetId,
            explanation = explanation
        )
    }

    companion object {
        fun weightsForPreset(preset: ClipScoringPreset): ClipScoreWeights = when (preset) {
            ClipScoringPreset.BALANCED -> ClipScoreWeights()
            ClipScoringPreset.PODCAST -> ClipScoreWeights(
                speechImportance = 0.25f,
                audioDynamics = 0.10f,
                sceneActivity = 0.04f,
                subjectVisibility = 0.10f,
                semanticCoherence = 0.22f,
                hookPotential = 0.10f,
                expressionSignals = 0.05f,
                visualQuality = 0.04f,
                standaloneContext = 0.05f,
                endingQuality = 0.05f
            )
            ClipScoringPreset.INTERVIEW -> ClipScoreWeights(
                speechImportance = 0.22f,
                audioDynamics = 0.10f,
                sceneActivity = 0.06f,
                subjectVisibility = 0.15f,
                semanticCoherence = 0.18f,
                hookPotential = 0.10f,
                expressionSignals = 0.08f,
                visualQuality = 0.03f,
                standaloneContext = 0.04f,
                endingQuality = 0.04f
            )
            ClipScoringPreset.GAMING -> ClipScoreWeights(
                speechImportance = 0.08f,
                audioDynamics = 0.22f,
                sceneActivity = 0.18f,
                subjectVisibility = 0.06f,
                semanticCoherence = 0.06f,
                hookPotential = 0.15f,
                expressionSignals = 0.13f,
                visualQuality = 0.06f,
                standaloneContext = 0.03f,
                endingQuality = 0.03f
            )
            ClipScoringPreset.TRAVEL -> ClipScoreWeights(
                speechImportance = 0.04f,
                audioDynamics = 0.08f,
                sceneActivity = 0.18f,
                subjectVisibility = 0.12f,
                semanticCoherence = 0.05f,
                hookPotential = 0.10f,
                expressionSignals = 0.12f,
                visualQuality = 0.23f,
                standaloneContext = 0.04f,
                endingQuality = 0.04f
            )
            ClipScoringPreset.EDUCATION -> ClipScoreWeights(
                speechImportance = 0.24f,
                audioDynamics = 0.06f,
                sceneActivity = 0.05f,
                subjectVisibility = 0.08f,
                semanticCoherence = 0.25f,
                hookPotential = 0.08f,
                expressionSignals = 0.04f,
                visualQuality = 0.06f,
                standaloneContext = 0.07f,
                endingQuality = 0.07f
            )
            ClipScoringPreset.PRODUCT_VIDEO -> ClipScoreWeights(
                speechImportance = 0.10f,
                audioDynamics = 0.08f,
                sceneActivity = 0.14f,
                subjectVisibility = 0.18f,
                semanticCoherence = 0.08f,
                hookPotential = 0.12f,
                expressionSignals = 0.06f,
                visualQuality = 0.16f,
                standaloneContext = 0.04f,
                endingQuality = 0.04f
            )
            ClipScoringPreset.CINEMATIC_MONTAGE -> ClipScoreWeights(
                speechImportance = 0.03f,
                audioDynamics = 0.12f,
                sceneActivity = 0.18f,
                subjectVisibility = 0.14f,
                semanticCoherence = 0.04f,
                hookPotential = 0.10f,
                expressionSignals = 0.11f,
                visualQuality = 0.22f,
                standaloneContext = 0.03f,
                endingQuality = 0.03f
            )
        }
    }
}
