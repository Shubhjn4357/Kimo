package com.kimo.engine.clipping

import com.kimo.domain.clipping.ClipCandidate

/**
 * Removes overlapping or redundant candidate intervals from the same source video.
 */
object ClipDeduplicator {

    fun deduplicateSameAsset(
        candidates: List<ClipCandidate>,
        maxOverlapRatio: Float = 0.55f
    ): List<ClipCandidate> {
        if (candidates.size <= 1) return candidates
        val sorted = candidates.sortedWith(
            compareByDescending<ClipCandidate> { it.boundaryTriggers.size + it.audioPeakCount }
                .thenBy { it.startTimeMs }
        )

        val kept = mutableListOf<ClipCandidate>()
        for (candidate in sorted) {
            val overlapsExisting = kept.any { existing ->
                existing.sourceAssetId == candidate.sourceAssetId &&
                    overlapRatio(existing, candidate) > maxOverlapRatio
            }
            if (!overlapsExisting) {
                kept.add(candidate)
            }
        }
        return kept.sortedBy { it.startTimeMs }
    }

    fun overlapRatio(a: ClipCandidate, b: ClipCandidate): Float {
        if (a.sourceAssetId != b.sourceAssetId) return 0f
        val interStart = maxOf(a.startTimeMs, b.startTimeMs)
        val interEnd = minOf(a.endTimeMs, b.endTimeMs)
        val inter = (interEnd - interStart).coerceAtLeast(0L).toFloat()
        if (inter <= 0f) return 0f
        val minLen = minOf(a.durationMs, b.durationMs).coerceAtLeast(1L).toFloat()
        return (inter / minLen).coerceIn(0f, 1f)
    }
}
