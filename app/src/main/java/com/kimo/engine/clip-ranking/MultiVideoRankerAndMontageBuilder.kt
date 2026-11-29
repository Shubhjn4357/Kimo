package com.kimo.engine.clipranking

import com.kimo.domain.clipping.ClipCandidate
import com.kimo.domain.clipping.ClipScore
import com.kimo.domain.clipping.MontageStrategy
import com.kimo.domain.media.StudioMediaAsset
import com.kimo.engine.semanticanalysis.TextTilingSegmenter

data class RankedClipEntry(
    val candidate: ClipCandidate,
    val score: ClipScore,
    val sourceAsset: StudioMediaAsset?,
    val globalRank: Int
)

data class MontageAssemblyPlan(
    val strategy: MontageStrategy,
    val selectedClips: List<RankedClipEntry>,
    val totalDurationMs: Long,
    val sourceAssetCount: Int,
    val skippedDuplicateCount: Int
)

/**
 * Phase 7 Multi-Video Global Comparison & Montage Builder.
 * Ranks candidates across all imported videos, suppresses repetitive/overlapping moments,
 * and preserves exact sourceAssetId + [startTimeMs, endTimeMs] traceability.
 */
object MultiVideoRankerAndMontageBuilder {

    fun buildGlobalIndex(
        candidates: List<ClipCandidate>,
        scores: List<ClipScore>,
        assetsById: Map<String, StudioMediaAsset>
    ): List<RankedClipEntry> {
        val candMap = candidates.associateBy { it.id }
        return scores
            .sortedByDescending { it.overallScore }
            .mapIndexedNotNull { idx, score ->
                val cand = candMap[score.candidateId] ?: return@mapIndexedNotNull null
                RankedClipEntry(
                    candidate = cand,
                    score = score,
                    sourceAsset = assetsById[cand.sourceAssetId],
                    globalRank = idx + 1
                )
            }
    }

    fun buildMontage(
        globalEntries: List<RankedClipEntry>,
        strategy: MontageStrategy,
        maxClips: Int = 6,
        maxTotalDurationMs: Long = 90_000L
    ): MontageAssemblyPlan {
        if (globalEntries.isEmpty()) {
            return MontageAssemblyPlan(strategy, emptyList(), 0L, 0, 0)
        }

        val sortedPool = when (strategy) {
            MontageStrategy.BEST_OVERALL -> globalEntries.sortedByDescending { it.score.overallScore }
            MontageStrategy.HIGHEST_SPEECH -> globalEntries.sortedByDescending {
                it.score.individualScores["speechImportance"] ?: 0f
            }
            MontageStrategy.HIGHEST_VISUAL -> globalEntries.sortedByDescending {
                it.score.individualScores["visualQuality"] ?: 0f
            }
            MontageStrategy.BEST_SUBJECT_VISIBILITY -> globalEntries.sortedByDescending {
                it.score.individualScores["subjectVisibility"] ?: 0f
            }
            MontageStrategy.MOST_ENGAGING_AUDIO -> globalEntries.sortedByDescending {
                it.score.individualScores["audioDynamics"] ?: 0f
            }
            MontageStrategy.COHERENT_STORY -> globalEntries.sortedByDescending {
                (it.score.individualScores["semanticCoherence"] ?: 0f) * 0.6f +
                    (it.score.individualScores["standaloneContext"] ?: 0f) * 0.4f
            }
            MontageStrategy.CHRONOLOGICAL -> globalEntries.sortedWith(
                compareBy<RankedClipEntry> { it.sourceAsset?.orderIndex ?: 0 }
                    .thenBy { it.candidate.startTimeMs }
            )
            MontageStrategy.TOPIC_BASED -> globalEntries.sortedWith(
                compareBy<RankedClipEntry> { it.candidate.topicLabel }
                    .thenByDescending { it.score.overallScore }
            )
            MontageStrategy.DIVERSITY -> reorderForAssetDiversity(globalEntries)
        }

        val chosen = mutableListOf<RankedClipEntry>()
        var totalMs = 0L
        var skippedDuplicates = 0

        for (entry in sortedPool) {
            if (chosen.size >= maxClips) break
            val dur = entry.candidate.durationMs
            if (chosen.isNotEmpty() && totalMs + dur > maxTotalDurationMs) continue

            // Avoid overlapping intervals in the same source video
            val overlapsSameAsset = chosen.any { existing ->
                existing.candidate.sourceAssetId == entry.candidate.sourceAssetId &&
                    intervalOverlaps(
                        existing.candidate.startTimeMs,
                        existing.candidate.endTimeMs,
                        entry.candidate.startTimeMs,
                        entry.candidate.endTimeMs
                    )
            }
            if (overlapsSameAsset) {
                skippedDuplicates++
                continue
            }

            // Detect duplicate/repetitive moments across different videos (e.g. multiple takes)
            val isCrossVideoDup = chosen.any { existing ->
                existing.candidate.sourceAssetId != entry.candidate.sourceAssetId &&
                    isSimilarTranscriptMoment(
                        existing.candidate.transcriptExcerpt,
                        entry.candidate.transcriptExcerpt
                    )
            }
            if (isCrossVideoDup) {
                skippedDuplicates++
                continue
            }

            chosen.add(entry)
            totalMs += dur
        }

        val finalOrder = if (strategy == MontageStrategy.CHRONOLOGICAL) {
            chosen.sortedWith(
                compareBy<RankedClipEntry> { it.sourceAsset?.orderIndex ?: 0 }
                    .thenBy { it.candidate.startTimeMs }
            )
        } else {
            chosen
        }

        return MontageAssemblyPlan(
            strategy = strategy,
            selectedClips = finalOrder,
            totalDurationMs = totalMs,
            sourceAssetCount = finalOrder.map { it.candidate.sourceAssetId }.distinct().size,
            skippedDuplicateCount = skippedDuplicates
        )
    }

    private fun reorderForAssetDiversity(entries: List<RankedClipEntry>): List<RankedClipEntry> {
        val queues = entries
            .sortedByDescending { it.score.overallScore }
            .groupBy { it.candidate.sourceAssetId }
            .values
            .map { ArrayDeque(it) }
            .toMutableList()
        val interleaved = mutableListOf<RankedClipEntry>()
        while (queues.any { it.isNotEmpty() }) {
            queues.forEach { q ->
                if (q.isNotEmpty()) interleaved.add(q.removeFirst())
            }
        }
        return interleaved
    }

    fun isSimilarTranscriptMoment(textA: String, textB: String, threshold: Float = 0.70f): Boolean {
        val a = TextTilingSegmenter.tokenize(textA).toSet()
        val b = TextTilingSegmenter.tokenize(textB).toSet()
        if (a.size < 4 || b.size < 4) return false
        val inter = a.intersect(b).size.toFloat()
        val union = a.union(b).size.toFloat().coerceAtLeast(1f)
        return (inter / union) >= threshold
    }

    private fun intervalOverlaps(s1: Long, e1: Long, s2: Long, e2: Long): Boolean {
        val inter = minOf(e1, e2) - maxOf(s1, s2)
        if (inter <= 0L) return false
        val minLen = minOf(e1 - s1, e2 - s2).coerceAtLeast(1L)
        return (inter.toFloat() / minLen.toFloat()) > 0.20f
    }
}
