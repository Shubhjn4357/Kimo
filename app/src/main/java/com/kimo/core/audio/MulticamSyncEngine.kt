package com.kimo.core.audio

import kotlin.math.sqrt

/**
 * Result of audio-waveform cross-correlation between two camera angles.
 */
data class MulticamSyncResult(
    val offsetMs: Long,
    val offsetUs: Long,
    val confidence: Float
)

/**
 * Recorded angle switch point for partitioning a multicam timeline.
 */
data class MulticamSwitchEvent(
    val timeUs: Long,
    val angleIndex: Int
)

/**
 * Resulting timeline segment after applying multicam angle switches.
 */
data class MulticamCutSegment(
    val startUs: Long,
    val endUs: Long,
    val angleIndex: Int
)

/**
 * Normalized cross-correlation waveform sync engine for aligning 2+ camera angles by audio.
 */
object MulticamSyncEngine {

    /**
     * Finds the best lag offset (in ms) such that shifting [targetEnvelope] by `offsetMs`
     * maximally aligns its audio energy peaks with [referenceEnvelope].
     *
     * Positive `offsetMs` means the target clip started *later* than the reference clip
     * (so target audio at t=0 lines up with reference audio at t=offsetMs).
     */
    fun computeSyncOffsetMs(
        referenceEnvelope: FloatArray,
        targetEnvelope: FloatArray,
        stepMs: Int = 50,
        maxLagMs: Int = 15_000
    ): MulticamSyncResult {
        if (referenceEnvelope.size < 4 || targetEnvelope.size < 4 || stepMs <= 0) {
            return MulticamSyncResult(offsetMs = 0L, offsetUs = 0L, confidence = 0f)
        }
        val refNorm = zeroMeanNormalize(referenceEnvelope)
        val tgtNorm = zeroMeanNormalize(targetEnvelope)
        val maxLagSteps = (maxLagMs / stepMs).coerceIn(1, maxOf(refNorm.size, tgtNorm.size) - 2)

        var bestLag = 0
        var bestScore = -1.0

        for (lag in -maxLagSteps..maxLagSteps) {
            val startRef = maxOf(0, lag)
            val endRef = minOf(refNorm.size, tgtNorm.size + lag)
            val overlap = endRef - startRef
            if (overlap < 4) continue

            var dot = 0.0
            var eRef = 0.0
            var eTgt = 0.0
            for (rIdx in startRef until endRef) {
                val tIdx = rIdx - lag
                val rv = refNorm[rIdx].toDouble()
                val tv = tgtNorm[tIdx].toDouble()
                dot += rv * tv
                eRef += rv * rv
                eTgt += tv * tv
            }
            val denom = sqrt(eRef * eTgt)
            if (denom < 1e-6) continue
            val corr = dot / denom
            // Slightly prefer larger overlaps when correlation ties
            val overlapWeight = 0.85 + 0.15 * (overlap.toDouble() / minOf(refNorm.size, tgtNorm.size).toDouble())
            val weighted = corr * overlapWeight
            if (weighted > bestScore) {
                bestScore = weighted
                bestLag = lag
            }
        }

        val offsetMs = bestLag.toLong() * stepMs.toLong()
        val confidence = bestScore.toFloat().coerceIn(0f, 1f)
        return MulticamSyncResult(
            offsetMs = offsetMs,
            offsetUs = offsetMs * 1_000L,
            confidence = confidence
        )
    }

    /**
     * Partitions `[0, totalDurationUs]` into non-overlapping angle segments from user switch markers.
     */
    fun buildAngleSwitchSegments(
        switchEvents: List<MulticamSwitchEvent>,
        totalDurationUs: Long
    ): List<MulticamCutSegment> {
        if (totalDurationUs <= 0L) return emptyList()
        val sorted = switchEvents
            .map { it.copy(timeUs = it.timeUs.coerceIn(0L, totalDurationUs)) }
            .sortedBy { it.timeUs }
        if (sorted.isEmpty()) {
            return listOf(MulticamCutSegment(startUs = 0L, endUs = totalDurationUs, angleIndex = 0))
        }
        val result = mutableListOf<MulticamCutSegment>()
        var currentAngle = if (sorted.first().timeUs == 0L) sorted.first().angleIndex else 0
        var cursorUs = 0L
        for (event in sorted) {
            if (event.timeUs > cursorUs) {
                result += MulticamCutSegment(startUs = cursorUs, endUs = event.timeUs, angleIndex = currentAngle)
                cursorUs = event.timeUs
            }
            currentAngle = event.angleIndex
        }
        if (cursorUs < totalDurationUs) {
            result += MulticamCutSegment(startUs = cursorUs, endUs = totalDurationUs, angleIndex = currentAngle)
        }
        // Merge adjacent identical angles
        val merged = mutableListOf<MulticamCutSegment>()
        for (seg in result) {
            val prev = merged.lastOrNull()
            if (prev != null && prev.angleIndex == seg.angleIndex) {
                merged[merged.lastIndex] = prev.copy(endUs = seg.endUs)
            } else {
                merged += seg
            }
        }
        return merged
    }

    private fun zeroMeanNormalize(values: FloatArray): FloatArray {
        val mean = values.average().toFloat()
        var sqSum = 0.0
        val out = FloatArray(values.size)
        for (i in values.indices) {
            val v = values[i] - mean
            out[i] = v
            sqSum += (v * v).toDouble()
        }
        val std = sqrt(sqSum / values.size.coerceAtLeast(1)).toFloat()
        if (std > 1e-6f) {
            for (i in out.indices) {
                out[i] /= std
            }
        }
        return out
    }
}
