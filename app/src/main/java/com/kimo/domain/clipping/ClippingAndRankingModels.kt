package com.kimo.domain.clipping

import kotlinx.serialization.Serializable

@Serializable
enum class TargetClipDuration(val label: String, val targetSeconds: Int) {
    SEC_15("15s", 15),
    SEC_30("30s", 30),
    SEC_45("45s", 45),
    SEC_60("60s", 60),
    SEC_90("90s", 90),
    CUSTOM("Custom", 30)
}

@Serializable
data class ClipCandidate(
    val id: String,
    val sourceAssetId: String,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val topicLabel: String = "",
    val transcriptExcerpt: String = "",
    val sceneIds: List<String> = emptyList(),
    val dominantTrackId: String? = null,
    val audioPeakCount: Int = 0,
    val boundaryTriggers: List<String> = emptyList(),
    val evidenceNotes: List<String> = emptyList()
) {
    val durationMs: Long get() = (endTimeMs - startTimeMs).coerceAtLeast(0L)
}

@Serializable
enum class ClipScoringPreset(val label: String) {
    BALANCED("Balanced"),
    PODCAST("Podcast"),
    INTERVIEW("Interview"),
    GAMING("Gaming"),
    TRAVEL("Travel"),
    EDUCATION("Education"),
    PRODUCT_VIDEO("Product Video"),
    CINEMATIC_MONTAGE("Cinematic Montage")
}

@Serializable
data class ClipScoreWeights(
    val speechImportance: Float = 0.15f,
    val audioDynamics: Float = 0.10f,
    val sceneActivity: Float = 0.10f,
    val subjectVisibility: Float = 0.10f,
    val semanticCoherence: Float = 0.15f,
    val hookPotential: Float = 0.10f,
    val expressionSignals: Float = 0.10f,
    val visualQuality: Float = 0.10f,
    val standaloneContext: Float = 0.05f,
    val endingQuality: Float = 0.05f
) {
    fun normalized(): ClipScoreWeights {
        val sum = speechImportance + audioDynamics + sceneActivity + subjectVisibility +
            semanticCoherence + hookPotential + expressionSignals + visualQuality +
            standaloneContext + endingQuality
        if (sum <= 0.0001f) return ClipScoreWeights()
        return ClipScoreWeights(
            speechImportance = speechImportance / sum,
            audioDynamics = audioDynamics / sum,
            sceneActivity = sceneActivity / sum,
            subjectVisibility = subjectVisibility / sum,
            semanticCoherence = semanticCoherence / sum,
            hookPotential = hookPotential / sum,
            expressionSignals = expressionSignals / sum,
            visualQuality = visualQuality / sum,
            standaloneContext = standaloneContext / sum,
            endingQuality = endingQuality / sum
        )
    }
}

@Serializable
data class ClipScore(
    val candidateId: String,
    val overallScore: Float,
    val individualScores: Map<String, Float>,
    val confidence: Float,
    val positiveSignals: List<String>,
    val negativeSignals: List<String>,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val sourceAssetId: String,
    val explanation: String
)

@Serializable
enum class MontageStrategy(val label: String) {
    BEST_OVERALL("Best Moments"),
    HIGHEST_SPEECH("Highest Speech Clarity"),
    HIGHEST_VISUAL("Highest Visual Quality"),
    BEST_SUBJECT_VISIBILITY("Best Subject Framing"),
    MOST_ENGAGING_AUDIO("Most Engaging Audio"),
    COHERENT_STORY("Most Coherent Story"),
    CHRONOLOGICAL("Chronological Montage"),
    TOPIC_BASED("Topic-Based Montage"),
    DIVERSITY("Diversity Montage")
}
