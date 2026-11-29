package com.kimo.engine.clipping

import com.kimo.domain.analysis.AssetIntelligenceBundle
import com.kimo.domain.analysis.AudioIntelligenceReport
import com.kimo.domain.analysis.ObjectTrack
import com.kimo.domain.analysis.SceneBoundary
import com.kimo.domain.transcription.TranscriptDocument
import kotlin.math.abs

/**
 * Normalizes raw shot boundaries by merging micro-shots (< 1.4s) so editorial cuts stay stable.
 */
object SceneBoundaryAnalyzer {
    fun extractEditorialScenes(scenes: List<SceneBoundary>, minShotMs: Long = 1_400L): List<SceneBoundary> {
        if (scenes.size <= 1) return scenes
        val sorted = scenes.sortedBy { it.startMs }
        val merged = mutableListOf<SceneBoundary>()
        var current = sorted.first()
        for (i in 1 until sorted.size) {
            val next = sorted[i]
            if ((current.endMs - current.startMs) < minShotMs) {
                current = current.copy(
                    endMs = next.endMs,
                    confidence = maxOf(current.confidence, next.confidence),
                    histogramDelta = maxOf(current.histogramDelta, next.histogramDelta),
                    motionDelta = maxOf(current.motionDelta, next.motionDelta)
                )
            } else {
                merged.add(current)
                current = next
            }
        }
        merged.add(current)
        return merged
    }
}

/**
 * Aligns clip start/end cut points to safe linguistic, motion, and audio boundaries.
 */
object SemanticBoundaryAnalyzer {

    fun snapStartBoundary(
        rawStartMs: Long,
        transcript: TranscriptDocument?,
        audio: AudioIntelligenceReport?,
        tracks: List<ObjectTrack>,
        maxSnapWindowMs: Long = 1_800L
    ): Long {
        var best = rawStartMs.coerceAtLeast(0L)

        // 1. Prefer starting cleanly at a TranscriptSegment boundary (never mid-word/mid-sentence)
        val seg = transcript?.segments?.minByOrNull { abs(it.startMs - rawStartMs) }
        if (seg != null && abs(seg.startMs - rawStartMs) <= maxSnapWindowMs) {
            best = seg.startMs
        } else {
            // 2. Otherwise snap to nearest pause valley to avoid abrupt audio cut-ins
            val pause = audio?.segments
                ?.filter { it.isPause }
                ?.minByOrNull { abs(it.endMs - rawStartMs) }
            if (pause != null && abs(pause.endMs - rawStartMs) <= maxSnapWindowMs) {
                best = pause.endMs
            }
        }

        // 3. Avoid cutting right inside a rapid subject movement spike
        if (hasHighSubjectMovementNear(best, tracks)) {
            val calmer = (best - 450L).coerceAtLeast(0L)
            if (!hasHighSubjectMovementNear(calmer, tracks)) best = calmer
        }
        return best.coerceAtLeast(0L)
    }

    fun snapEndBoundary(
        rawEndMs: Long,
        durationMs: Long,
        transcript: TranscriptDocument?,
        audio: AudioIntelligenceReport?,
        tracks: List<ObjectTrack>,
        maxSnapWindowMs: Long = 2_200L
    ): Long {
        var best = rawEndMs.coerceAtMost(durationMs)

        // 1. Complete the active sentence/conclusion instead of cutting immediately before it finishes
        val coveringSeg = transcript?.segments?.firstOrNull { rawEndMs in it.startMs..it.endMs }
        if (coveringSeg != null) {
            val distToEnd = coveringSeg.endMs - rawEndMs
            if (distToEnd in 0L..maxSnapWindowMs) {
                best = coveringSeg.endMs
            } else if (coveringSeg.hasWordTimings && coveringSeg.words.isNotEmpty()) {
                val nearestWordEnd = coveringSeg.words.minByOrNull { abs(it.endMs - rawEndMs) }
                if (nearestWordEnd != null) best = nearestWordEnd.endMs
            }
        } else {
            val pause = audio?.segments
                ?.filter { it.isPause }
                ?.minByOrNull { abs(it.startMs - rawEndMs) }
            if (pause != null && abs(pause.startMs - rawEndMs) <= maxSnapWindowMs) {
                best = pause.startMs
            }
        }

        if (hasHighSubjectMovementNear(best, tracks)) {
            val extended = (best + 450L).coerceAtMost(durationMs)
            if (!hasHighSubjectMovementNear(extended, tracks)) best = extended
        }
        return best.coerceIn(0L, durationMs)
    }

    private fun hasHighSubjectMovementNear(timestampMs: Long, tracks: List<ObjectTrack>): Boolean {
        return tracks.any { track ->
            track.observations.any { obs ->
                abs(obs.timestampMs - timestampMs) <= 350L &&
                    (abs(obs.velocityX) + abs(obs.velocityY)) > 0.35f
            }
        }
    }
}

data class DetectedMomentAnchor(
    val timestampMs: Long,
    val triggerType: String,
    val strength: Float
)

/**
 * Extracts multi-modal highlight anchors across audio peaks, speech starts, scene cuts, and face appearances.
 */
object MomentDetector {
    fun detectAnchors(bundle: AssetIntelligenceBundle): List<DetectedMomentAnchor> {
        val anchors = mutableListOf<DetectedMomentAnchor>()

        bundle.audio?.segments?.forEach { seg ->
            if (seg.energyDeltaDb >= 6.0f && seg.isSpeech) {
                anchors.add(DetectedMomentAnchor(seg.startMs, "audio_speech_peak", 0.85f))
            } else if (seg.rmsDb > (bundle.audio.avgRmsDb + 4.5f)) {
                anchors.add(DetectedMomentAnchor(seg.startMs, "audio_energy_peak", 0.72f))
            }
        }

        bundle.scenes.forEach { scene ->
            if (scene.startMs > 0L) {
                anchors.add(
                    DetectedMomentAnchor(
                        scene.startMs,
                        "scene_cut",
                        (scene.confidence * 0.85f).coerceIn(0.3f, 0.95f)
                    )
                )
            }
        }

        bundle.tracks.forEach { track ->
            anchors.add(DetectedMomentAnchor(track.firstSeenMs, "subject_entry", track.avgConfidence))
        }

        if (anchors.isEmpty() && bundle.probe.durationMs > 0L) {
            anchors.add(DetectedMomentAnchor(0L, "opening_frame", 0.6f))
        }
        return anchors.sortedBy { it.timestampMs }
    }
}
