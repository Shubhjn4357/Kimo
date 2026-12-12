package com.kimo.core.audio

import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.SubtitleCue
import com.kimo.core.model.TrackType
import com.kimo.core.timeline.TimelineEngine
import java.util.UUID
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class SilenceGapInterval(
    val startUs: Long,
    val endUs: Long,
    val avgLevelNorm: Float = 0f
) {
    val durationUs: Long get() = (endUs - startUs).coerceAtLeast(0L)
}

data class SilenceDetectionResult(
    val gaps: List<SilenceGapInterval> = emptyList(),
    val waveformOverview: List<Float> = emptyList(),
    val timelineDurationUs: Long = 0L
) {
    val totalSavedUs: Long get() = gaps.sumOf { it.durationUs }
    val gapCount: Int get() = gaps.size
}

/**
 * Real amplitude/waveform silence & dead-air detector + ripple-cut timeline transformer.
 * Scans timeline audio waveforms (and falls back cleanly to subtitle inter-cue gaps when
 * clips have silent or unextracted audio) to detect pauses, then splits & ripple-closes
 * video, linked audio, and subtitle tracks in one undoable pass.
 */
object StudioSilenceTrimEngine {

    private const val MIN_KEEP_SEGMENT_US = 80_000L

    private fun clipDurationUs(clip: EditorClip): Long = TimelineEngine.clipDurationUs(clip)
    private fun clipEndUs(clip: EditorClip): Long = clip.timelineStartUs + clipDurationUs(clip)

    fun detectSilenceGaps(
        project: EditorProject,
        waveformsByKey: Map<String, List<Float>>,
        thresholdNorm: Float = 0.14f,
        minSilenceMs: Long = 450L,
        paddingMs: Long = 70L,
        overviewBuckets: Int = 96
    ): SilenceDetectionResult {
        val videoTrack = project.tracks.firstOrNull { it.type == TrackType.VIDEO && it.clips.isNotEmpty() }
            ?: return SilenceDetectionResult()
        val totalDurationUs = videoTrack.clips.maxOfOrNull { clipEndUs(it) } ?: 0L
        if (totalDurationUs <= 250_000L) return SilenceDetectionResult(timelineDurationUs = totalDurationUs)

        val buckets = overviewBuckets.coerceIn(32, 160)
        val bucketDurationUs = (totalDurationUs / buckets).coerceAtLeast(10_000L)
        val bucketLevels = FloatArray(buckets) { 0f }
        var hasWaveformEnergy = false

        val relevantClips = project.tracks
            .filter { it.type == TrackType.VIDEO || it.type == TrackType.AUDIO || it.type == TrackType.VOICEOVER }
            .filterNot { it.muted }
            .flatMap { it.clips }
            .filterNot { it.audioEnhancement.muted }

        for (clip in relevantClips) {
            val peaks = waveformsByKey[clip.waveformCacheKey]
                ?: waveformsByKey["wf_${clip.assetId}"]
                ?: continue
            if (peaks.isEmpty()) continue
            hasWaveformEnergy = true
            val clipDur = clipDurationUs(clip).coerceAtLeast(1L)
            val startBucket = ((clip.timelineStartUs * buckets) / totalDurationUs).toInt().coerceIn(0, buckets - 1)
            val endBucket = ((clipEndUs(clip) * buckets) / totalDurationUs).toInt().coerceIn(startBucket, buckets - 1)
            for (b in startBucket..endBucket) {
                val bCenterUs = b * bucketDurationUs + bucketDurationUs / 2L
                val rel = ((bCenterUs - clip.timelineStartUs).toFloat() / clipDur.toFloat()).coerceIn(0f, 1f)
                val peakIdx = (rel * (peaks.size - 1)).toInt().coerceIn(0, peaks.lastIndex)
                val v = abs(peaks[peakIdx]).coerceIn(0f, 1f)
                if (v > bucketLevels[b]) bucketLevels[b] = v
            }
        }

        if (!hasWaveformEnergy && project.subtitles.isNotEmpty()) {
            for (cue in project.subtitles) {
                val startBucket = ((cue.startUs * buckets) / totalDurationUs).toInt().coerceIn(0, buckets - 1)
                val endBucket = ((cue.endUs * buckets) / totalDurationUs).toInt().coerceIn(startBucket, buckets - 1)
                for (b in startBucket..endBucket) {
                    bucketLevels[b] = max(bucketLevels[b], 0.72f)
                }
            }
            hasWaveformEnergy = true
        }

        if (!hasWaveformEnergy) {
            return SilenceDetectionResult(
                gaps = emptyList(),
                waveformOverview = bucketLevels.toList(),
                timelineDurationUs = totalDurationUs
            )
        }

        val safeThreshold = thresholdNorm.coerceIn(0.03f, 0.45f)
        val minSilenceUs = minSilenceMs.coerceIn(200L, 2_000L) * 1_000L
        val padUs = paddingMs.coerceIn(20L, 180L) * 1_000L

        val detected = mutableListOf<SilenceGapInterval>()
        var runStartBucket = -1
        var levelSum = 0f
        var levelCount = 0

        fun flushRun(endBucketExclusive: Int) {
            if (runStartBucket < 0) return
            val rawStartUs = runStartBucket * bucketDurationUs
            val rawEndUs = min(totalDurationUs, endBucketExclusive * bucketDurationUs)
            val trimmedStart = if (rawStartUs == 0L) 0L else rawStartUs + padUs
            val trimmedEnd = if (rawEndUs >= totalDurationUs) totalDurationUs else rawEndUs - padUs
            if (trimmedEnd - trimmedStart >= minSilenceUs) {
                detected += SilenceGapInterval(
                    startUs = trimmedStart,
                    endUs = trimmedEnd,
                    avgLevelNorm = if (levelCount > 0) levelSum / levelCount else 0f
                )
            }
            runStartBucket = -1
            levelSum = 0f
            levelCount = 0
        }

        for (b in 0 until buckets) {
            val lvl = bucketLevels[b]
            if (lvl <= safeThreshold) {
                if (runStartBucket < 0) runStartBucket = b
                levelSum += lvl
                levelCount++
            } else {
                flushRun(b)
            }
        }
        flushRun(buckets)

        return SilenceDetectionResult(
            gaps = detected,
            waveformOverview = bucketLevels.toList(),
            timelineDurationUs = totalDurationUs
        )
    }

    /**
     * Ripple-removes the given timeline cut intervals `[startUs, endUs]` across primary video,
     * linked audio/voiceover tracks, and subtitle cues, keeping everything tightly synced.
     */
    fun removeIntervalsRipple(
        project: EditorProject,
        rawIntervals: List<SilenceGapInterval>
    ): EditorProject {
        val merged = mergeIntervals(rawIntervals)
        if (merged.isEmpty()) return project

        val updatedTracks = project.tracks.map { track ->
            val shouldRippleCut = track.type == TrackType.VIDEO ||
                track.type == TrackType.AUDIO ||
                track.type == TrackType.VOICEOVER
            if (!shouldRippleCut || track.clips.isEmpty()) {
                track
            } else {
                val rebuilt = mutableListOf<EditorClip>()
                for (clip in track.clips.sortedBy { it.timelineStartUs }) {
                    rebuilt += sliceAndShiftClip(clip, merged)
                }
                if (track.type == TrackType.VIDEO) {
                    var cursorUs = 0L
                    val magnetic = rebuilt.map { c ->
                        val dur = clipDurationUs(c).coerceAtLeast(MIN_KEEP_SEGMENT_US)
                        val shifted = c.copy(timelineStartUs = cursorUs)
                        cursorUs += dur
                        shifted
                    }
                    track.copy(clips = magnetic)
                } else {
                    track.copy(clips = rebuilt)
                }
            }
        }

        val updatedSubtitles = project.subtitles.mapNotNull { cue ->
            shiftOrDropSubtitleCue(cue, merged)
        }

        return project.copy(
            tracks = updatedTracks,
            subtitles = updatedSubtitles,
            updatedAt = System.currentTimeMillis()
        )
    }

    private fun mergeIntervals(intervals: List<SilenceGapInterval>): List<SilenceGapInterval> {
        val valid = intervals
            .filter { it.endUs > it.startUs + 20_000L }
            .sortedBy { it.startUs }
        if (valid.isEmpty()) return emptyList()
        val out = mutableListOf<SilenceGapInterval>()
        var current = valid.first()
        for (i in 1 until valid.size) {
            val next = valid[i]
            if (next.startUs <= current.endUs + 30_000L) {
                current = current.copy(endUs = max(current.endUs, next.endUs))
            } else {
                out += current
                current = next
            }
        }
        out += current
        return out
    }

    private fun removedDurationBefore(timeUs: Long, cuts: List<SilenceGapInterval>): Long {
        var removed = 0L
        for (cut in cuts) {
            if (cut.endUs <= timeUs) {
                removed += cut.durationUs
            } else if (cut.startUs < timeUs) {
                removed += (timeUs - cut.startUs)
            } else {
                break
            }
        }
        return removed
    }

    private fun sliceAndShiftClip(
        clip: EditorClip,
        cuts: List<SilenceGapInterval>
    ): List<EditorClip> {
        val clipStart = clip.timelineStartUs
        val clipEnd = clipEndUs(clip)
        val speed = clip.speed.coerceIn(0.1f, 8.0f)

        val keptSlices = mutableListOf<Pair<Long, Long>>()
        var cursor = clipStart
        for (cut in cuts) {
            if (cut.endUs <= cursor) continue
            if (cut.startUs >= clipEnd) break
            if (cut.startUs > cursor) {
                keptSlices += cursor to min(cut.startUs, clipEnd)
            }
            cursor = max(cursor, cut.endUs)
            if (cursor >= clipEnd) break
        }
        if (cursor < clipEnd) {
            keptSlices += cursor to clipEnd
        }

        return keptSlices.mapIndexedNotNull { idx, (segStart, segEnd) ->
            val segTimelineDur = segEnd - segStart
            if (segTimelineDur < MIN_KEEP_SEGMENT_US) return@mapIndexedNotNull null
            val offsetFromClipStartUs = segStart - clipStart
            val sourceDeltaStart = (offsetFromClipStartUs * speed).toLong()
            val sourceSegDur = (segTimelineDur * speed).toLong().coerceAtLeast(MIN_KEEP_SEGMENT_US)
            val newSrcStart = (clip.sourceStartUs + sourceDeltaStart).coerceAtLeast(0L)
            val newSrcEnd = (newSrcStart + sourceSegDur).coerceAtMost(clip.sourceEndUs.coerceAtLeast(newSrcStart + MIN_KEEP_SEGMENT_US))
            val newTimelineStart = (segStart - removedDurationBefore(segStart, cuts)).coerceAtLeast(0L)
            clip.copy(
                id = if (idx == 0) clip.id else "clip_${UUID.randomUUID().toString().take(8)}",
                sourceStartUs = newSrcStart,
                sourceEndUs = newSrcEnd,
                timelineStartUs = newTimelineStart
            )
        }
    }

    private fun shiftOrDropSubtitleCue(
        cue: SubtitleCue,
        cuts: List<SilenceGapInterval>
    ): SubtitleCue? {
        var overlapUs = 0L
        for (cut in cuts) {
            val s = max(cue.startUs, cut.startUs)
            val e = min(cue.endUs, cut.endUs)
            if (e > s) overlapUs += (e - s)
        }
        val cueDur = (cue.endUs - cue.startUs).coerceAtLeast(1L)
        if (overlapUs >= (cueDur * 0.75f).toLong()) {
            return null
        }
        val newStart = (cue.startUs - removedDurationBefore(cue.startUs, cuts)).coerceAtLeast(0L)
        val newEnd = (cue.endUs - removedDurationBefore(cue.endUs, cuts)).coerceAtLeast(newStart + 150_000L)
        return cue.copy(startUs = newStart, endUs = newEnd)
    }
}
