package com.kimo.ai.inspector

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Word-level ASR timestamp token with speech emphasis flag for Barsol kinetic punch-ins,
 * curved captions, and behind-subject word reveals.
 */
@Serializable
data class WordTimestampToken(
    val word: String,
    val startMs: Long,
    val endMs: Long,
    val confidence: Float = 0.9f,
    val isEmphasized: Boolean = false
)

/**
 * Detected dead-air interval where audio level drops below [thresholdDbfs] (default -38 dBFS)
 * for longer than [durationMs] (> 280 ms).
 */
@Serializable
data class SilenceGapMs(
    val startMs: Long,
    val endMs: Long,
    val avgDbfs: Float = -48f
) {
    val durationMs: Long get() = (endMs - startMs).coerceAtLeast(0L)
}

/**
 * 50 ms audio energy window sampled from mono 16 kHz PCM.
 */
@Serializable
data class AudioEnergyRmsSample(
    val timeMs: Long,
    val rmsLinear: Float,
    val dbfs: Float
)

/**
 * Normalized [0f..1f] subject & face safe-zone box detected by ML Kit Face Detection / saliency.
 * Captions, 3D fanned cards, and silhouettes avoid overlapping [left..right, top..bottom].
 */
@Serializable
data class SubjectSafeZone(
    val left: Float = 0.28f,
    val top: Float = 0.18f,
    val right: Float = 0.72f,
    val bottom: Float = 0.68f,
    val confidence: Float = 0.5f,
    val hasDetectedFace: Boolean = false
) {
    val centerX: Float get() = ((left + right) * 0.5f).coerceIn(0.1f, 0.9f)
    val centerY: Float get() = ((top + bottom) * 0.5f).coerceIn(0.1f, 0.9f)

    /**
     * Suggests a safe normalized vertical anchor for captions below the speaker's chin/shoulders.
     */
    fun recommendedCaptionY(): Float = (bottom + 0.14f).coerceIn(0.68f, 0.88f)

    /**
     * Suggests a safe normalized vertical center for behind-subject giant headlines (upper torso / behind head).
     */
    fun recommendedBehindHeadlineY(): Float = (top + (bottom - top) * 0.28f).coerceIn(0.18f, 0.48f)

    /**
     * Suggests left or right normalized X anchor on whichever side has more open negative space.
     */
    fun recommendedSideCardAnchorX(): Float = if (centerX >= 0.5f) 0.22f else 0.78f

    fun clamped(): SubjectSafeZone {
        val l = left.coerceIn(0f, 0.92f)
        val t = top.coerceIn(0f, 0.92f)
        val r = right.coerceIn((l + 0.06f).coerceAtMost(1f), 1f)
        val b = bottom.coerceIn((t + 0.06f).coerceAtMost(1f), 1f)
        return copy(left = l, top = t, right = r, bottom = b)
    }
}

/**
 * Metadata for an individual sampled frame included in the contact sheet.
 */
@Serializable
data class SampledFrameEntry(
    val index: Int,
    val timestampMs: Long,
    val isShotBoundary: Boolean = false,
    val avgLuma: Float = 0.5f
)

/**
 * Structured pre-edit footage manifest produced by [VideoInspectorEngine] before Gemini plans
 * or calls any timeline mutation tools ("watch before editing").
 */
@Serializable
data class MediaManifest(
    val projectId: String,
    val primarySourceUri: String = "",
    val durationMs: Long = 0L,
    val width: Int = 1080,
    val height: Int = 1920,
    val fps: Float = 30f,
    val contactSheetPath: String? = null,
    val sampledFrames: List<SampledFrameEntry> = emptyList(),
    val wordTimestamps: List<WordTimestampToken> = emptyList(),
    val silenceIntervals: List<SilenceGapMs> = emptyList(),
    val beatPeaksMs: List<Long> = emptyList(),
    val audioRmsEnvelope: List<AudioEnergyRmsSample> = emptyList(),
    val subjectBounds: SubjectSafeZone = SubjectSafeZone(),
    val frameSubjectBounds: Map<Long, SubjectSafeZone> = emptyMap()
) {
    val transcriptText: String
        get() = wordTimestamps.joinToString(" ") { it.word }

    val shotBoundaryTimestampsMs: List<Long>
        get() = sampledFrames.filter { it.isShotBoundary }.map { it.timestampMs }
}

/**
 * Pure-Kotlin signal processing helpers for 50 ms RMS audio envelopes, silence interval detection,
 * onset beat grid calculation, and ASR word-token extraction. Tested standalone in JVM unit tests.
 */
object InspectorSignalMath {

    const val DEFAULT_RMS_WINDOW_MS = 50
    const val DEFAULT_SILENCE_THRESHOLD_DBFS = -38f
    const val DEFAULT_MIN_SILENCE_MS = 280L

    fun computeRmsEnvelope(
        samples: ShortArray,
        sampleRateHz: Int,
        windowMs: Int = DEFAULT_RMS_WINDOW_MS
    ): List<AudioEnergyRmsSample> {
        if (samples.isEmpty() || sampleRateHz <= 0 || windowMs <= 0) return emptyList()
        val windowSamples = ((sampleRateHz * windowMs) / 1000).coerceAtLeast(160)
        val result = ArrayList<AudioEnergyRmsSample>(samples.size / windowSamples + 1)
        var offset = 0
        while (offset < samples.size) {
            val end = min(samples.size, offset + windowSamples)
            val count = (end - offset).coerceAtLeast(1)
            var sumSq = 0.0
            for (i in offset until end) {
                val norm = samples[i] / 32768.0
                sumSq += norm * norm
            }
            val rms = sqrt(sumSq / count).toFloat().coerceIn(0f, 1f)
            val dbfs = if (rms <= 1e-5f) -80f else (20f * log10(rms)).coerceIn(-80f, 0f)
            val timeMs = (offset.toLong() * 1000L) / sampleRateHz
            result.add(AudioEnergyRmsSample(timeMs = timeMs, rmsLinear = rms, dbfs = dbfs))
            offset = end
        }
        return result
    }

    fun detectSilenceIntervals(
        envelope: List<AudioEnergyRmsSample>,
        windowMs: Int = DEFAULT_RMS_WINDOW_MS,
        thresholdDbfs: Float = DEFAULT_SILENCE_THRESHOLD_DBFS,
        minDurationMs: Long = DEFAULT_MIN_SILENCE_MS,
        padMs: Long = 45L
    ): List<SilenceGapMs> {
        if (envelope.isEmpty()) return emptyList()
        val gaps = mutableListOf<SilenceGapMs>()
        var runStartMs = -1L
        var runEndMs = -1L
        var dbSum = 0f
        var count = 0

        fun flush() {
            if (runStartMs >= 0L && runEndMs > runStartMs) {
                val adjStart = if (runStartMs == 0L) 0L else runStartMs + padMs
                val adjEnd = runEndMs - padMs
                if (adjEnd - adjStart >= minDurationMs) {
                    gaps.add(
                        SilenceGapMs(
                            startMs = adjStart,
                            endMs = adjEnd,
                            avgDbfs = if (count > 0) dbSum / count else thresholdDbfs
                        )
                    )
                }
            }
            runStartMs = -1L
            runEndMs = -1L
            dbSum = 0f
            count = 0
        }

        for (sample in envelope) {
            if (sample.dbfs < thresholdDbfs) {
                if (runStartMs < 0L) runStartMs = sample.timeMs
                runEndMs = sample.timeMs + windowMs
                dbSum += sample.dbfs
                count++
            } else {
                flush()
            }
        }
        flush()
        return gaps
    }

    fun detectBeatPeaksMs(
        envelope: List<AudioEnergyRmsSample>,
        minSpacingMs: Long = 280L,
        fluxThresholdLinear: Float = 0.045f
    ): List<Long> {
        if (envelope.size < 3) return emptyList()
        val peaks = mutableListOf<Long>()
        val meanRms = envelope.map { it.rmsLinear }.average().toFloat()
        var lastPeakMs = -minSpacingMs

        for (i in 1 until envelope.lastIndex) {
            val prev = envelope[i - 1]
            val cur = envelope[i]
            val next = envelope[i + 1]
            val localStart = max(0, i - 3)
            val localEnd = min(envelope.lastIndex, i + 3)
            var localSum = 0f
            for (j in localStart..localEnd) localSum += envelope[j].rmsLinear
            val localAvg = localSum / (localEnd - localStart + 1)

            val flux = cur.rmsLinear - prev.rmsLinear
            val nextFlux = next.rmsLinear - cur.rmsLinear
            val isPeakOrAttackEdge = (cur.rmsLinear >= prev.rmsLinear && cur.rmsLinear > next.rmsLinear) ||
                (flux >= fluxThresholdLinear && nextFlux <= fluxThresholdLinear * 0.5f)
            val aboveGate = cur.rmsLinear >= max(localAvg * 1.24f, meanRms * 0.90f)
            if (isPeakOrAttackEdge && aboveGate && flux >= fluxThresholdLinear) {
                if (cur.timeMs - lastPeakMs >= minSpacingMs) {
                    peaks.add(cur.timeMs)
                    lastPeakMs = cur.timeMs
                }
            }
        }
        return peaks
    }

    /**
     * Derives word-level millisecond tokens from existing SubtitleCues, flagging high-energy or
     * punchline tokens (`isEmphasized`) aligned with RMS peaks / stop-word filtering.
     */
    fun tokenizeSubtitlesToWords(
        cues: List<com.kimo.core.model.SubtitleCue>,
        envelope: List<AudioEnergyRmsSample> = emptyList()
    ): List<WordTimestampToken> {
        if (cues.isEmpty()) return emptyList()
        val stopWords = setOf(
            "the", "a", "an", "and", "or", "to", "of", "in", "on", "is", "it",
            "that", "this", "we", "you", "for", "with", "at", "by", "as"
        )
        val peakRms = envelope.maxOfOrNull { it.rmsLinear }?.coerceAtLeast(0.05f) ?: 0.5f
        val tokens = mutableListOf<WordTimestampToken>()

        cues.sortedBy { it.startUs }.forEach { cue ->
            val rawWords = cue.originalText.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
            if (rawWords.isEmpty()) return@forEach
            val cueStartMs = (cue.startUs / 1000L).coerceAtLeast(0L)
            val cueEndMs = (cue.endUs / 1000L).coerceAtLeast(cueStartMs + rawWords.size * 120L)
            val totalChars = rawWords.sumOf { it.length.coerceAtLeast(2) }.coerceAtLeast(1)
            val totalSpanMs = (cueEndMs - cueStartMs).coerceAtLeast(rawWords.size * 90L)

            var cursorMs = cueStartMs
            rawWords.forEachIndexed { idx, rawWord ->
                val weight = rawWord.length.coerceAtLeast(2).toDouble() / totalChars.toDouble()
                val wordDurMs = if (idx == rawWords.lastIndex) {
                    (cueEndMs - cursorMs).coerceAtLeast(80L)
                } else {
                    (totalSpanMs * weight).toLong().coerceAtLeast(80L)
                }
                val endMs = (cursorMs + wordDurMs).coerceAtMost(cueEndMs)
                val clean = rawWord.trim { !it.isLetterOrDigit() && it != '\'' && it != '-' }.lowercase()
                val localEnergy = envelope.filter { it.timeMs in cursorMs..endMs }
                    .maxOfOrNull { it.rmsLinear } ?: 0f
                val emphatic = (clean.length >= 4 && clean !in stopWords && (localEnergy >= peakRms * 0.62f || idx == rawWords.lastIndex)) ||
                    rawWord.endsWith("!") ||
                    (rawWord.length >= 3 && rawWord == rawWord.uppercase() && rawWord.any { it.isLetter() })

                tokens.add(
                    WordTimestampToken(
                        word = rawWord,
                        startMs = cursorMs,
                        endMs = endMs,
                        confidence = 0.92f,
                        isEmphasized = emphatic
                    )
                )
                cursorMs = endMs
            }
        }
        return tokens
    }
}
