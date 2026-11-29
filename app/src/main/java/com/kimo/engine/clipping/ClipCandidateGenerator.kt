package com.kimo.engine.clipping

import com.kimo.domain.analysis.AssetIntelligenceBundle
import com.kimo.domain.clipping.ClipCandidate
import com.kimo.domain.clipping.TargetClipDuration
import com.kimo.engine.ClipCandidateGeneratorPort
import com.kimo.engine.TopicSegment

/**
 * Multi-modal clip candidate generator combining TextTiling topics, scene boundaries,
 * audio peaks, subject tracks, and sentence/motion-safe boundary snapping.
 */
class ClipCandidateGenerator : ClipCandidateGeneratorPort {

    override fun generateCandidates(
        bundle: AssetIntelligenceBundle,
        topics: List<TopicSegment>,
        targetDuration: TargetClipDuration,
        customDurationSec: Int
    ): List<ClipCandidate> {
        val totalMs = bundle.probe.durationMs.coerceAtLeast(1_000L)
        val targetSec = if (targetDuration == TargetClipDuration.CUSTOM) {
            customDurationSec.coerceIn(5, 180)
        } else {
            targetDuration.targetSeconds
        }
        val targetMs = targetSec * 1_000L
        val minClipMs = maxOf(4_000L, (targetMs * 0.55f).toLong()).coerceAtMost(totalMs)
        val maxClipMs = minOf(totalMs, maxOf(minClipMs + 2_000L, (targetMs * 1.35f).toLong()))

        val editorialScenes = SceneBoundaryAnalyzer.extractEditorialScenes(bundle.scenes)
        val anchors = MomentDetector.detectAnchors(bundle)
        val rawCandidates = mutableListOf<ClipCandidate>()
        var counter = 0

        // 1. Topic-driven windows (TextTiling)
        topics.forEach { topic ->
            val rawStart = topic.startMs
            val rawEnd = (topic.endMs).coerceAtMost(rawStart + maxClipMs)
            addSnappedCandidate(
                out = rawCandidates,
                id = "${bundle.assetId}_cand_${counter++}",
                rawStartMs = rawStart,
                rawEndMs = if (rawEnd - rawStart < minClipMs) (rawStart + targetMs).coerceAtMost(totalMs) else rawEnd,
                minClipMs = minClipMs,
                maxClipMs = maxClipMs,
                totalMs = totalMs,
                bundle = bundle,
                editorialScenes = editorialScenes,
                topicLabel = topic.keywords.take(2).joinToString(" • ").ifBlank { "Topic Segment" },
                trigger = "topic_segment",
                evidence = "TextTiling cohesion ${(topic.cohesionScore * 100).toInt()}%"
            )
        }

        // 2. Anchor-driven windows (audio peaks, scene cuts, subject entries)
        anchors.forEach { anchor ->
            val rawStart = (anchor.timestampMs - (targetMs * 0.15f).toLong()).coerceAtLeast(0L)
            val rawEnd = (rawStart + targetMs).coerceAtMost(totalMs)
            addSnappedCandidate(
                out = rawCandidates,
                id = "${bundle.assetId}_cand_${counter++}",
                rawStartMs = rawStart,
                rawEndMs = rawEnd,
                minClipMs = minClipMs,
                maxClipMs = maxClipMs,
                totalMs = totalMs,
                bundle = bundle,
                editorialScenes = editorialScenes,
                topicLabel = anchor.triggerType.replace('_', ' ').replaceFirstChar { it.uppercase() },
                trigger = anchor.triggerType,
                evidence = "Anchor '${anchor.triggerType}' (${(anchor.strength * 100).toInt()}%)"
            )
        }

        // 3. Fallback sliding windows when video has uniform motion and no topics/anchors
        if (rawCandidates.isEmpty()) {
            var cursor = 0L
            val step = (targetMs * 0.75f).toLong().coerceAtLeast(4_000L)
            while (cursor < totalMs) {
                val end = (cursor + targetMs).coerceAtMost(totalMs)
                if (end - cursor >= minClipMs || rawCandidates.isEmpty()) {
                    addSnappedCandidate(
                        out = rawCandidates,
                        id = "${bundle.assetId}_cand_${counter++}",
                        rawStartMs = cursor,
                        rawEndMs = end,
                        minClipMs = minClipMs,
                        maxClipMs = maxClipMs,
                        totalMs = totalMs,
                        bundle = bundle,
                        editorialScenes = editorialScenes,
                        topicLabel = "Highlight Window ${rawCandidates.size + 1}",
                        trigger = "uniform_window",
                        evidence = "Duration window (${targetSec}s target)"
                    )
                }
                if (end >= totalMs) break
                cursor += step
            }
        }

        return ClipDeduplicator.deduplicateSameAsset(rawCandidates)
    }

    private fun addSnappedCandidate(
        out: MutableList<ClipCandidate>,
        id: String,
        rawStartMs: Long,
        rawEndMs: Long,
        minClipMs: Long,
        maxClipMs: Long,
        totalMs: Long,
        bundle: AssetIntelligenceBundle,
        editorialScenes: List<com.kimo.domain.analysis.SceneBoundary>,
        topicLabel: String,
        trigger: String,
        evidence: String
    ) {
        val snappedStart = SemanticBoundaryAnalyzer.snapStartBoundary(
            rawStartMs = rawStartMs,
            transcript = bundle.transcript,
            audio = bundle.audio,
            tracks = bundle.tracks
        )
        var snappedEnd = SemanticBoundaryAnalyzer.snapEndBoundary(
            rawEndMs = rawEndMs,
            durationMs = totalMs,
            transcript = bundle.transcript,
            audio = bundle.audio,
            tracks = bundle.tracks
        )
        if (snappedEnd - snappedStart < minClipMs) {
            snappedEnd = (snappedStart + minClipMs).coerceAtMost(totalMs)
        }
        if (snappedEnd - snappedStart > maxClipMs) {
            snappedEnd = snappedStart + maxClipMs
        }
        if (snappedEnd - snappedStart < 2_000L) return

        val excerpt = bundle.transcript?.segments
            ?.filter { it.endMs > snappedStart && it.startMs < snappedEnd }
            ?.joinToString(" ") { it.text.trim() }
            .orEmpty()

        val overlappingScenes = editorialScenes
            .filter { it.endMs > snappedStart && it.startMs < snappedEnd }
            .map { it.id }

        val audioPeaks = bundle.audio?.segments
            ?.count { it.startMs in snappedStart..snappedEnd && it.energyDeltaDb >= 5f }
            ?: 0

        val dominantTrack = bundle.tracks.maxByOrNull { track ->
            track.observations.count { it.timestampMs in snappedStart..snappedEnd }
        }?.trackId

        out.add(
            ClipCandidate(
                id = id,
                sourceAssetId = bundle.assetId,
                startTimeMs = snappedStart,
                endTimeMs = snappedEnd,
                topicLabel = topicLabel,
                transcriptExcerpt = excerpt,
                sceneIds = overlappingScenes,
                dominantTrackId = dominantTrack,
                audioPeakCount = audioPeaks,
                boundaryTriggers = listOf(trigger),
                evidenceNotes = listOf(evidence)
            )
        )
    }
}
