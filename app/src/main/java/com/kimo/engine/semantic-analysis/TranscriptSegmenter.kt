package com.kimo.engine.semanticanalysis

import com.kimo.domain.transcription.TranscriptDocument
import com.kimo.domain.transcription.TranscriptSegment
import com.kimo.engine.TopicSegment
import com.kimo.engine.TranscriptSegmentationEngine
import kotlin.math.ln
import kotlin.math.sqrt

/**
 * Optional provider for mobile sentence embeddings (e.g., LiteRT/ONNX MiniLM).
 * When null or unavailable, TranscriptSegmenter uses deterministic TF-IDF TextTiling.
 */
interface SentenceEmbeddingProvider {
    suspend fun embed(texts: List<String>): List<FloatArray>?
}

/**
 * Pure-Kotlin TextTiling topic segmentation engine (inspired by ClipsAI MIT algorithm).
 * Detects semantic topic transitions via block similarity valleys and adaptive depth thresholds.
 */
class TextTilingSegmenter(
    private val embeddingProvider: SentenceEmbeddingProvider? = null,
    private val blockSizeSegments: Int = 2
) : TranscriptSegmentationEngine {

    override suspend fun segmentTopics(transcript: TranscriptDocument): List<TopicSegment> {
        val segments = transcript.segments.filter { it.text.isNotBlank() }.sortedBy { it.startMs }
        if (segments.isEmpty()) return emptyList()
        if (segments.size <= blockSizeSegments * 2) {
            return listOf(
                TopicSegment(
                    id = "${transcript.assetId}_topic_0",
                    startMs = segments.first().startMs,
                    endMs = segments.last().endMs,
                    text = segments.joinToString(" ") { it.text.trim() },
                    cohesionScore = 0.85f,
                    keywords = extractTopKeywords(segments.map { it.text })
                )
            )
        }

        val blocks = buildBlocks(segments, blockSizeSegments)
        val embeddings = embeddingProvider?.embed(blocks.map { it.text })
        val gapSimilarities = FloatArray((blocks.size - 1).coerceAtLeast(1))

        if (embeddings != null && embeddings.size == blocks.size) {
            for (i in 0 until blocks.lastIndex) {
                gapSimilarities[i] = cosineSimilarity(embeddings[i], embeddings[i + 1])
            }
        } else {
            val tfidfVectors = computeTfIdfVectors(blocks.map { tokenize(it.text) })
            for (i in 0 until blocks.lastIndex) {
                gapSimilarities[i] = sparseCosineSimilarity(tfidfVectors[i], tfidfVectors[i + 1])
            }
        }

        val depths = computeDepthScores(gapSimilarities)
        val meanDepth = depths.average().toFloat()
        val stdDepth = sqrt(depths.map { (it - meanDepth) * (it - meanDepth) }.average()).toFloat()
        val threshold = meanDepth + 0.45f * stdDepth

        val splitBlockIndices = mutableListOf<Int>()
        for (i in depths.indices) {
            val isLocalPeak = (i == 0 || depths[i] >= depths[i - 1]) &&
                (i == depths.lastIndex || depths[i] >= depths[i + 1])
            if (isLocalPeak && depths[i] > threshold && depths[i] > 0.04f) {
                splitBlockIndices.add(i)
            }
        }

        // Convert block gap splits to segment groups
        val result = mutableListOf<TopicSegment>()
        var startSegIdx = 0
        splitBlockIndices.forEachIndexed { topicIdx, gapIdx ->
            val splitSegIdx = (gapIdx + blockSizeSegments).coerceIn(startSegIdx + 1, segments.size)
            val slice = segments.subList(startSegIdx, splitSegIdx)
            if (slice.isNotEmpty()) {
                val avgSim = (1f - depths[gapIdx]).coerceIn(0.2f, 0.98f)
                result.add(
                    TopicSegment(
                        id = "${transcript.assetId}_topic_$topicIdx",
                        startMs = slice.first().startMs,
                        endMs = slice.last().endMs,
                        text = slice.joinToString(" ") { it.text.trim() },
                        cohesionScore = avgSim,
                        keywords = extractTopKeywords(slice.map { it.text })
                    )
                )
                startSegIdx = splitSegIdx
            }
        }

        if (startSegIdx < segments.size) {
            val tail = segments.subList(startSegIdx, segments.size)
            result.add(
                TopicSegment(
                    id = "${transcript.assetId}_topic_${result.size}",
                    startMs = tail.first().startMs,
                    endMs = tail.last().endMs,
                    text = tail.joinToString(" ") { it.text.trim() },
                    cohesionScore = 0.8f,
                    keywords = extractTopKeywords(tail.map { it.text })
                )
            )
        }
        return result
    }

    private data class SegmentBlock(val text: String, val startMs: Long, val endMs: Long)

    private fun buildBlocks(segments: List<TranscriptSegment>, size: Int): List<SegmentBlock> {
        val out = mutableListOf<SegmentBlock>()
        var i = 0
        while (i < segments.size) {
            val end = minOf(segments.size, i + size)
            val slice = segments.subList(i, end)
            out.add(
                SegmentBlock(
                    text = slice.joinToString(" ") { it.text },
                    startMs = slice.first().startMs,
                    endMs = slice.last().endMs
                )
            )
            i += 1
        }
        return out
    }

    companion object {
        private val STOP_WORDS = setOf(
            "the", "and", "is", "are", "was", "were", "in", "on", "at", "to", "for", "of",
            "a", "an", "it", "this", "that", "with", "as", "by", "or", "be", "from", "we",
            "you", "they", "he", "she", "but", "not", "so", "if", "do", "hai", "hain", "aur",
            "ki", "ka", "ke", "ko", "mein", "se", "par", "toh", "bhi", "kya", "ye", "wo"
        )

        fun tokenize(text: String): List<String> {
            return text.lowercase()
                .split(Regex("[^\\p{L}\\p{N}]+"))
                .filter { it.length >= 2 && it !in STOP_WORDS }
        }

        fun computeTfIdfVectors(docs: List<List<String>>): List<Map<String, Float>> {
            val df = HashMap<String, Int>()
            docs.forEach { tokens ->
                tokens.toSet().forEach { tok -> df[tok] = (df[tok] ?: 0) + 1 }
            }
            val n = docs.size.toFloat().coerceAtLeast(1f)
            return docs.map { tokens ->
                val tf = HashMap<String, Int>()
                tokens.forEach { tf[it] = (tf[it] ?: 0) + 1 }
                val total = tokens.size.toFloat().coerceAtLeast(1f)
                tf.mapValues { (tok, count) ->
                    val idf = ln((n + 1f) / ((df[tok] ?: 1) + 0.5f)) + 1f
                    (count / total) * idf
                }
            }
        }

        fun sparseCosineSimilarity(a: Map<String, Float>, b: Map<String, Float>): Float {
            if (a.isEmpty() || b.isEmpty()) return 0f
            var dot = 0f
            var normA = 0f
            var normB = 0f
            a.forEach { (k, v) ->
                normA += v * v
                b[k]?.let { bv -> dot += v * bv }
            }
            b.values.forEach { bv -> normB += bv * bv }
            val denom = sqrt(normA) * sqrt(normB)
            return if (denom > 1e-6f) (dot / denom).coerceIn(0f, 1f) else 0f
        }

        fun cosineSimilarity(a: FloatArray, b: FloatArray): Float {
            val n = minOf(a.size, b.size)
            if (n == 0) return 0f
            var dot = 0f
            var na = 0f
            var nb = 0f
            for (i in 0 until n) {
                dot += a[i] * b[i]
                na += a[i] * a[i]
                nb += b[i] * b[i]
            }
            val denom = sqrt(na) * sqrt(nb)
            return if (denom > 1e-6f) (dot / denom).coerceIn(0f, 1f) else 0f
        }

        fun computeDepthScores(sims: FloatArray): FloatArray {
            val depths = FloatArray(sims.size)
            for (i in sims.indices) {
                var leftPeak = sims[i]
                for (l in (i - 1) downTo 0) {
                    if (sims[l] >= leftPeak) leftPeak = sims[l] else break
                }
                var rightPeak = sims[i]
                for (r in (i + 1) until sims.size) {
                    if (sims[r] >= rightPeak) rightPeak = sims[r] else break
                }
                depths[i] = (0.5f * ((leftPeak - sims[i]) + (rightPeak - sims[i]))).coerceAtLeast(0f)
            }
            return depths
        }

        fun extractTopKeywords(texts: List<String>, limit: Int = 5): List<String> {
            val counts = HashMap<String, Int>()
            texts.flatMap { tokenize(it) }.forEach { tok -> counts[tok] = (counts[tok] ?: 0) + 1 }
            return counts.entries
                .sortedByDescending { it.value }
                .take(limit)
                .map { it.key }
        }
    }
}
