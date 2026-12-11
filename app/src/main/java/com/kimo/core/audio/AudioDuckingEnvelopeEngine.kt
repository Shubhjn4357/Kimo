package com.kimo.core.audio

import com.kimo.core.model.EasingSpec
import com.kimo.core.model.EasingType
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.Keyframe
import com.kimo.core.model.KeyframeProperty
import com.kimo.core.model.TrackType
import com.kimo.core.timeline.TimelineEngine
import java.util.UUID
import kotlin.math.log10
import kotlin.math.pow

/**
 * Speech-aware Audio Auto-Ducking & Volume Envelope utility.
 *
 * Scans dialogue/voiceover/primary speech tracks across the project (using cached waveform
 * energy peaks when available, or subtitle/clip spans as exact fallback) and synthesizes
 * smooth musical attack/release [KeyframeProperty.VOLUME] keyframes onto target Music/Audio
 * clips. Because `KimoSpeechAudioProcessor` + `SpeechNoiseCleanDsp` already sample-accurately
 * evaluate `KeyframeProperty.VOLUME`, ducking curves play identically in live preview and export
 * while rendering visually right on the clip's interactive rubber-band curve!
 */
object AudioDuckingEnvelopeEngine {

    private const val DEFAULT_ATTACK_US = 180_000L
    private const val DEFAULT_RELEASE_US = 320_000L
    private const val SPEECH_ENERGY_THRESHOLD = 0.16f
    private const val MERGE_GAP_US = 450_000L

    data class SpeechIntervalUs(
        val startUs: Long,
        val endUs: Long
    )

    fun dbToLinearGain(db: Float): Float {
        if (db <= -48f) return 0f
        return 10.0.pow((db.coerceIn(-48f, 12f) / 20.0)).toFloat().coerceIn(0f, 4f)
    }

    fun linearGainToDb(linear: Float): Float {
        if (linear <= 0.001f) return -60f
        return (20.0 * log10(linear.toDouble())).toFloat().coerceIn(-60f, 12f)
    }

    fun formatGainDbLabel(linear: Float): String {
        if (linear <= 0.005f) return "-∞ dB"
        val db = linearGainToDb(linear)
        val sign = if (db >= 0.05f) "+" else ""
        return String.format("%s%.1f dB", sign, db)
    }

    /**
     * Collects active speech intervals across Voiceover tracks, Dialogue/Video tracks, and
     * Subtitle cues, merging adjacent spans within [MERGE_GAP_US] so music doesn't pump.
     */
    fun detectSpeechIntervalsUs(
        project: EditorProject,
        targetClipId: String,
        waveformsByKey: Map<String, List<Float>> = emptyMap()
    ): List<SpeechIntervalUs> {
        val rawSpans = mutableListOf<SpeechIntervalUs>()

        // 1. Voiceover tracks (highest priority dialogue source)
        val voiceTracks = project.tracks.filter {
            !it.muted && it.type == TrackType.VOICEOVER
        }
        voiceTracks.flatMap { it.clips }
            .filter { it.id != targetClipId && !it.audioEnhancement.muted }
            .forEach { clip ->
                rawSpans.addAll(extractSpeechSpansFromClip(clip, waveformsByKey))
            }

        // 2. Primary Video / Dialogue tracks (only if target is Music/SFX/Audio)
        val videoSpeechTracks = project.tracks.filter {
            !it.muted && it.type == TrackType.VIDEO
        }
        videoSpeechTracks.flatMap { it.clips }
            .filter { it.id != targetClipId && !it.audioEnhancement.muted && !it.audioDetached }
            .forEach { clip ->
                val peaks = waveformsByKey[clip.waveformCacheKey]
                    ?: waveformsByKey["wf_${clip.assetId}"]
                    ?: emptyList()
                if (peaks.isNotEmpty()) {
                    rawSpans.addAll(extractSpeechSpansFromClip(clip, waveformsByKey))
                }
            }

        // 3. Subtitle cues are exact speech timestamps if present
        project.subtitles.forEach { cue ->
            if (cue.endUs > cue.startUs + 60_000L && cue.originalText.isNotBlank()) {
                rawSpans.add(SpeechIntervalUs(cue.startUs.coerceAtLeast(0L), cue.endUs))
            }
        }

        return mergeIntervals(rawSpans, MERGE_GAP_US)
    }

    /**
     * Generates smooth attack/release [KeyframeProperty.VOLUME] keyframes for [targetClip]
     * dipping from [baseGain] down to `baseGain * dbToLinearGain(duckDepthDb)` under every
     * overlapping speech interval.
     */
    fun generateDuckingVolumeKeyframes(
        targetClip: EditorClip,
        speechIntervals: List<SpeechIntervalUs>,
        duckDepthDb: Float = -12f,
        attackUs: Long = DEFAULT_ATTACK_US,
        releaseUs: Long = DEFAULT_RELEASE_US
    ): List<Keyframe> {
        val clipStart = targetClip.timelineStartUs
        val clipDur = TimelineEngine.clipDurationUs(targetClip).coerceAtLeast(250_000L)
        val clipEnd = clipStart + clipDur
        val baseGain = targetClip.audioEnhancement.volume.coerceIn(0.1f, 2.0f)
        val duckMultiplier = dbToLinearGain(duckDepthDb.coerceIn(-30f, -2f)).coerceIn(0.05f, 0.90f)
        val duckedGain = (baseGain * duckMultiplier).coerceIn(0.02f, 2.0f)

        val localIntervals = speechIntervals.mapNotNull { span ->
            val overlapStart = maxOf(span.startUs, clipStart) - clipStart
            val overlapEnd = minOf(span.endUs, clipEnd) - clipStart
            if (overlapEnd > overlapStart + 80_000L) {
                SpeechIntervalUs(overlapStart.coerceIn(0L, clipDur), overlapEnd.coerceIn(0L, clipDur))
            } else null
        }
        if (localIntervals.isEmpty()) return emptyList()

        val merged = mergeIntervals(localIntervals, attackUs + releaseUs)
        val points = mutableListOf<Pair<Long, Float>>()

        // Anchor clip start at baseGain unless speech starts immediately
        if (merged.first().startUs > attackUs) {
            points.add(0L to baseGain)
        }

        merged.forEach { span ->
            val preStart = (span.startUs - attackUs).coerceAtLeast(0L)
            val holdStart = span.startUs.coerceIn(0L, clipDur)
            val holdEnd = span.endUs.coerceIn(holdStart, clipDur)
            val postEnd = (span.endUs + releaseUs).coerceAtMost(clipDur)

            if (preStart < holdStart) {
                points.add(preStart to baseGain)
            }
            points.add(holdStart to duckedGain)
            if (holdEnd > holdStart + 40_000L) {
                points.add(holdEnd to duckedGain)
            }
            if (postEnd > holdEnd) {
                points.add(postEnd to baseGain)
            }
        }

        if (points.last().first < clipDur - 40_000L) {
            points.add(clipDur to baseGain)
        }

        // Deduplicate near-identical timestamps while keeping crisp ramps
        val deduped = mutableListOf<Pair<Long, Float>>()
        points.sortedBy { it.first }.forEach { pt ->
            val prev = deduped.lastOrNull()
            if (prev != null && kotlin.math.abs(prev.first - pt.first) <= 25_000L) {
                // Keep lower gain when points collide at speech boundary
                deduped[deduped.lastIndex] = pt.first to minOf(prev.second, pt.second)
            } else {
                deduped.add(pt)
            }
        }

        return deduped.map { (offsetUs, gain) ->
            Keyframe(
                id = "kf_duck_${UUID.randomUUID().toString().take(8)}",
                timeOffsetUs = offsetUs.coerceIn(0L, clipDur),
                property = KeyframeProperty.VOLUME,
                value = gain.coerceIn(0f, 2.0f),
                easing = EasingSpec(EasingType.EASE_IN_OUT),
                enabled = true
            )
        }
    }

    private fun extractSpeechSpansFromClip(
        clip: EditorClip,
        waveformsByKey: Map<String, List<Float>>
    ): List<SpeechIntervalUs> {
        val clipStart = clip.timelineStartUs
        val clipDur = TimelineEngine.clipDurationUs(clip).coerceAtLeast(100_000L)
        val peaks = waveformsByKey[clip.waveformCacheKey]
            ?: waveformsByKey["wf_${clip.assetId}"]
            ?: emptyList()
        if (peaks.size < 4) {
            return listOf(SpeechIntervalUs(clipStart, clipStart + clipDur))
        }
        val binDurUs = clipDur / peaks.size
        val spans = mutableListOf<SpeechIntervalUs>()
        var activeStart: Long? = null
        peaks.forEachIndexed { idx, amp ->
            val t = clipStart + idx.toLong() * binDurUs
            if (amp >= SPEECH_ENERGY_THRESHOLD) {
                if (activeStart == null) activeStart = t
            } else if (activeStart != null) {
                spans.add(SpeechIntervalUs(activeStart!!, t))
                activeStart = null
            }
        }
        if (activeStart != null) {
            spans.add(SpeechIntervalUs(activeStart!!, clipStart + clipDur))
        }
        return spans
    }

    fun mergeIntervals(intervals: List<SpeechIntervalUs>, mergeGapUs: Long): List<SpeechIntervalUs> {
        if (intervals.isEmpty()) return emptyList()
        val sorted = intervals.sortedBy { it.startUs }
        val result = mutableListOf(sorted.first())
        for (i in 1 until sorted.size) {
            val cur = sorted[i]
            val last = result.last()
            if (cur.startUs <= last.endUs + mergeGapUs) {
                result[result.lastIndex] = SpeechIntervalUs(last.startUs, maxOf(last.endUs, cur.endUs))
            } else {
                result.add(cur)
            }
        }
        return result
    }
}
