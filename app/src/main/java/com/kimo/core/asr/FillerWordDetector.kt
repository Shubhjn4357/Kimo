package com.kimo.core.asr

import android.content.Context
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.SubtitleCue
import com.kimo.core.model.TrackType
import com.kimo.core.timeline.TimelineEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.util.Locale
import java.util.UUID
import kotlin.math.abs
import kotlin.math.sqrt

@Serializable
enum class FillerRemovalMode(val label: String, val description: String) {
    FILLERS_ONLY("Fillers Only", "Remove hesitation words while preserving natural pauses"),
    FILLERS_AND_PAUSES("Fillers + Pauses", "Remove filler words and cut awkward silent gaps"),
    REDUCE_PAUSES("Reduce Pauses", "Trim long silent pauses down to a crisp 250ms beat"),
    MANUAL_REVIEW_ONLY("Manual Review", "Inspect detections and accept or reject individually")
}

enum class FillerCandidateKind(val label: String) {
    FILLER_WORD("Filler"),
    REPEATED_PHRASE("Repeat"),
    HESITATION_BURST("Hesitation"),
    LONG_PAUSE("Pause")
}

data class FillerCandidate(
    val id: String = "fill_${UUID.randomUUID().toString().take(8)}",
    val clipId: String,
    val trackId: String,
    val linkedPairClipId: String? = null,
    val word: String,
    val kind: FillerCandidateKind,
    val startTimelineUs: Long,
    val endTimelineUs: Long,
    val confidence: Float,
    val suggestedAction: String,
    val accepted: Boolean = true,
    val targetCutEndTimelineUs: Long = endTimelineUs
) {
    val durationMs: Long get() = ((endTimelineUs - startTimelineUs) / 1000L).coerceAtLeast(0L)
}

data class FillerAnalysisSummary(
    val candidates: List<FillerCandidate>,
    val totalSavingsMs: Long,
    val analyzedClips: Int,
    val notice: String? = null
)

object FillerWordDetector {

    private val defaultEnglishFillers = setOf(
        "um", "umm", "uh", "uhh", "uhhh", "erm", "er", "ah", "ahh", "eh", "hmm", "hmmm",
        "mm", "mhm", "you know", "i mean", "sort of", "kind of"
    )

    private val contextSensitiveEnglishFillers = setOf(
        "like", "basically", "literally", "actually"
    )

    private val defaultHindiAndHinglishFillers = setOf(
        "मतलब", "मतलब कि", "अ", "अ...", "अं", "उम", "उम्म", "उह", "उहह",
        "तो", "तो...", "वो", "वो...", "हम्म", "हम्म्म", "आ", "आ...", "ए", "ए...",
        "अच्छा तो", "यानी", "यानि",
        "matlab", "matlab ki", "haan toh", "achha toh", "accha toh", "arey", "woh", "toh..."
    )

    fun parseCustomDictionary(raw: String): Set<String> = raw
        .split(',', '\n', ';')
        .map { it.trim().lowercase(Locale.getDefault()) }
        .filter { it.isNotEmpty() }
        .toSet()

    /**
     * Pure-Kotlin textual + word-hesitation analyzer (JVM testable without Android codecs).
     * Distinguishes meaningful words like "I like video" from hesitant ", like," or standalone "like...".
     */
    fun detectTextualFillersInCues(
        cues: List<SubtitleCue>,
        clip: EditorClip,
        trackId: String,
        customWords: Set<String> = emptySet()
    ): List<FillerCandidate> {
        if (cues.isEmpty()) return emptyList()
        val clipEndUs = clip.timelineStartUs + TimelineEngine.clipDurationUs(clip)
        val combinedSingleFillers = defaultEnglishFillers + defaultHindiAndHinglishFillers + customWords
        val candidates = mutableListOf<FillerCandidate>()

        cues.forEach { cue ->
            if (cue.endUs <= clip.timelineStartUs || cue.startUs >= clipEndUs) return@forEach
            val overlapStart = cue.startUs.coerceAtLeast(clip.timelineStartUs)
            val overlapEnd = cue.endUs.coerceAtMost(clipEndUs)
            val cueDurUs = (overlapEnd - overlapStart).coerceAtLeast(180_000L)

            val rawTokens = cue.originalText.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            if (rawTokens.isEmpty()) return@forEach

            val tokenCount = rawTokens.size
            val slotUs = cueDurUs / tokenCount.coerceAtLeast(1)

            // 1. Multi-word & single-word lexicon matching with semantic context awareness
            var idx = 0
            while (idx < rawTokens.size) {
                val rawTok = rawTokens[idx]
                val clean = normalizeToken(rawTok)
                val cleanNext = rawTokens.getOrNull(idx + 1)?.let(::normalizeToken)
                val bigram = if (cleanNext != null) "$clean $cleanNext" else null

                val startUs = overlapStart + idx * slotUs
                val endSingle = (startUs + slotUs).coerceAtMost(overlapEnd)

                when {
                    bigram != null && bigram in combinedSingleFillers -> {
                        val endBi = (startUs + slotUs * 2).coerceAtMost(overlapEnd)
                        candidates += FillerCandidate(
                            clipId = clip.id,
                            trackId = trackId,
                            linkedPairClipId = clip.linkedAudioClipId ?: clip.sourceVideoClipId,
                            word = bigram,
                            kind = FillerCandidateKind.FILLER_WORD,
                            startTimelineUs = startUs,
                            endTimelineUs = endBi,
                            confidence = 0.90f,
                            suggestedAction = "Cut \"$bigram\""
                        )
                        idx += 2
                        continue
                    }

                    clean in combinedSingleFillers -> {
                        // Guard common Hindi functional words ("तो", "वो") unless trailing ellipsis or isolated
                        val isAmbivalentHindi = clean == "तो" || clean == "वो"
                        val looksHesitant = rawTok.contains("...") ||
                            rawTok.endsWith(",") ||
                            rawTokens.size == 1 ||
                            idx == 0 ||
                            cleanNext == clean
                        if (!isAmbivalentHindi || looksHesitant) {
                            candidates += FillerCandidate(
                                clipId = clip.id,
                                trackId = trackId,
                                linkedPairClipId = clip.linkedAudioClipId ?: clip.sourceVideoClipId,
                                word = rawTok.trim(',', '.', ' '),
                                kind = FillerCandidateKind.FILLER_WORD,
                                startTimelineUs = startUs,
                                endTimelineUs = endSingle,
                                confidence = if (clean in customWords) 0.94f else 0.87f,
                                suggestedAction = "Cut \"${rawTok.trim(',', '.', ' ')}\""
                            )
                        }
                    }

                    clean in contextSensitiveEnglishFillers -> {
                        // Meaningful: "I like editing", Filler: "like, I went" / "it was, like, crazy" / standalone "like"
                        val hasPausePunctuation = rawTok.endsWith(",") || rawTok.endsWith("...") ||
                            (idx > 0 && rawTokens[idx - 1].endsWith(",")) ||
                            rawTokens.size == 1
                        val prevClean = rawTokens.getOrNull(idx - 1)?.let(::normalizeToken)
                        val precededBySubjectVerb = prevClean in setOf("i", "we", "you", "they", "would", "to", "really", "don't", "do")
                        if (hasPausePunctuation && !precededBySubjectVerb) {
                            candidates += FillerCandidate(
                                clipId = clip.id,
                                trackId = trackId,
                                linkedPairClipId = clip.linkedAudioClipId ?: clip.sourceVideoClipId,
                                word = clean,
                                kind = FillerCandidateKind.FILLER_WORD,
                                startTimelineUs = startUs,
                                endTimelineUs = endSingle,
                                confidence = 0.74f,
                                suggestedAction = "Cut hesitant \"$clean\"",
                                accepted = true
                            )
                        }
                    }

                    cleanNext != null && clean == cleanNext && clean.length >= 2 -> {
                        // Repeated stutter word ("the the", "and and", "to to")
                        val endRepeat = (startUs + slotUs * 2).coerceAtMost(overlapEnd)
                        candidates += FillerCandidate(
                            clipId = clip.id,
                            trackId = trackId,
                            linkedPairClipId = clip.linkedAudioClipId ?: clip.sourceVideoClipId,
                            word = "$clean $cleanNext",
                            kind = FillerCandidateKind.REPEATED_PHRASE,
                            startTimelineUs = startUs + slotUs, // Trim duplicate second word only
                            endTimelineUs = endRepeat,
                            confidence = 0.86f,
                            suggestedAction = "Trim duplicate \"$clean\""
                        )
                    }
                }
                idx++
            }
        }
        return candidates
    }

    /**
     * Pure-Kotlin acoustic pause & micro-hesitation burst detector operating on sliced 16kHz PCM.
     */
    fun detectAcousticPausesAndHesitations(
        pcm: DecodedAudioPcm,
        clip: EditorClip,
        trackId: String,
        minPauseMs: Long = 650L,
        reducePauseTargetMs: Long = 250L,
        mode: FillerRemovalMode
    ): List<FillerCandidate> {
        if (pcm.samples.isEmpty() || pcm.sampleRateHz <= 0) return emptyList()
        val speechSegments = AudioPcmExtractor.segmentSpeechWindows(
            samples = pcm.samples,
            sampleRateHz = pcm.sampleRateHz,
            minSpeechMs = 140L,
            minSilenceMs = 240L,
            maxSegmentMs = 6000L
        )
        val candidates = mutableListOf<FillerCandidate>()
        val speed = clip.speed.coerceIn(0.25f, 4.0f)
        val clipTimelineEnd = clip.timelineStartUs + TimelineEngine.clipDurationUs(clip)
        val targetRemainUs = (reducePauseTargetMs.coerceIn(120L, 600L) * 1000L)

        // Short isolated vocal micro-bursts (140ms..430ms) with low spectral complexity & clear gaps on both sides
        for (i in speechSegments.indices) {
            val seg = speechSegments[i]
            val segDurMs = (seg.endUs - seg.startUs) / 1000L
            val prevGapMs = if (i == 0) seg.startUs / 1000L else (seg.startUs - speechSegments[i - 1].endUs) / 1000L
            val nextGapMs = if (i == speechSegments.lastIndex) (pcm.durationUs - seg.endUs) / 1000L else (speechSegments[i + 1].startUs - seg.endUs) / 1000L

            if (segDurMs in 140L..440L && prevGapMs >= 260L && nextGapMs >= 260L) {
                val zcr = computeZeroCrossingRate(pcm, seg.startUs, seg.endUs)
                // Voiced nasal hesitations ("um", "uh", "hmm") tend to have lower ZCR (< 0.16)
                if (zcr in 0.015f..0.17f) {
                    val tStart = (clip.timelineStartUs + (seg.startUs / speed).toLong())
                        .coerceIn(clip.timelineStartUs, clipTimelineEnd)
                    val tEnd = (clip.timelineStartUs + (seg.endUs / speed).toLong())
                        .coerceIn(tStart + 140_000L, clipTimelineEnd)
                    if (tEnd - tStart >= 140_000L) {
                        candidates += FillerCandidate(
                            clipId = clip.id,
                            trackId = trackId,
                            linkedPairClipId = clip.linkedAudioClipId ?: clip.sourceVideoClipId,
                            word = "um / uh (${segDurMs}ms)",
                            kind = FillerCandidateKind.HESITATION_BURST,
                            startTimelineUs = tStart,
                            endTimelineUs = tEnd,
                            confidence = (0.72f + seg.confidence * 0.18f).coerceIn(0.65f, 0.92f),
                            suggestedAction = "Cut hesitation burst"
                        )
                    }
                }
            }
        }

        // Long silent pauses between speech windows
        if (mode == FillerRemovalMode.FILLERS_AND_PAUSES ||
            mode == FillerRemovalMode.REDUCE_PAUSES ||
            mode == FillerRemovalMode.MANUAL_REVIEW_ONLY
        ) {
            val minPauseUs = minPauseMs.coerceIn(350L, 4000L) * 1000L
            for (i in 0 until speechSegments.lastIndex) {
                val gapStartSrc = speechSegments[i].endUs
                val gapEndSrc = speechSegments[i + 1].startUs
                val gapDurSrc = gapEndSrc - gapStartSrc
                if (gapDurSrc >= minPauseUs) {
                    val tStart = (clip.timelineStartUs + (gapStartSrc / speed).toLong())
                        .coerceIn(clip.timelineStartUs, clipTimelineEnd)
                    val fullTEnd = (clip.timelineStartUs + (gapEndSrc / speed).toLong())
                        .coerceIn(tStart, clipTimelineEnd)
                    val trimEnd = if (mode == FillerRemovalMode.REDUCE_PAUSES) {
                        (fullTEnd - targetRemainUs).coerceAtLeast(tStart)
                    } else {
                        fullTEnd
                    }
                    if (trimEnd - tStart >= 200_000L) {
                        val msTotal = (fullTEnd - tStart) / 1000L
                        candidates += FillerCandidate(
                            clipId = clip.id,
                            trackId = trackId,
                            linkedPairClipId = clip.linkedAudioClipId ?: clip.sourceVideoClipId,
                            word = "Silent pause (${msTotal}ms)",
                            kind = FillerCandidateKind.LONG_PAUSE,
                            startTimelineUs = tStart,
                            endTimelineUs = fullTEnd,
                            targetCutEndTimelineUs = trimEnd,
                            confidence = 0.95f,
                            suggestedAction = if (mode == FillerRemovalMode.REDUCE_PAUSES) {
                                "Tighten pause to ${reducePauseTargetMs}ms"
                            } else {
                                "Cut ${msTotal}ms silence"
                            }
                        )
                    }
                }
            }
        }

        return candidates
    }

    suspend fun analyzeProject(
        context: Context,
        project: EditorProject,
        sources: List<ResolvedCaptionSource>,
        mode: FillerRemovalMode,
        customDictionaryRaw: String,
        minPauseMs: Long = 650L
    ): FillerAnalysisSummary = withContext(Dispatchers.Default) {
        if (sources.isEmpty()) {
            return@withContext FillerAnalysisSummary(
                candidates = emptyList(),
                totalSavingsMs = 0L,
                analyzedClips = 0,
                notice = "No audio or video clips found for the selected source."
            )
        }
        val customWords = parseCustomDictionary(customDictionaryRaw)
        val pcmCache = HashMap<String, DecodedAudioPcm?>()
        val allCandidates = mutableListOf<FillerCandidate>()

        sources.forEach { src ->
            val clipEndUs = src.clip.timelineStartUs + TimelineEngine.clipDurationUs(src.clip)
            val overlappingCues = project.subtitles.filter { cue ->
                cue.endUs > src.clip.timelineStartUs && cue.startUs < clipEndUs
            }
            allCandidates += detectTextualFillersInCues(
                cues = overlappingCues,
                clip = src.clip,
                trackId = src.trackId,
                customWords = customWords
            )

            val fullPcm = pcmCache.getOrPut(src.asset.id) {
                AudioPcmExtractor.extractMono16kPcm(context, src.asset)
            }
            if (fullPcm != null) {
                val sliced = MultiSourceCaptionEngine.slicePcm(
                    pcm = fullPcm,
                    sourceStartUs = src.clip.sourceStartUs,
                    sourceEndUs = src.clip.sourceEndUs
                )
                allCandidates += detectAcousticPausesAndHesitations(
                    pcm = sliced,
                    clip = src.clip,
                    trackId = src.trackId,
                    minPauseMs = minPauseMs,
                    mode = mode
                )
            }
        }

        val merged = mergeOverlappingCandidates(allCandidates)
        val acceptedSavings = merged.filter { it.accepted }.sumOf { (it.targetCutEndTimelineUs - it.startTimelineUs) / 1000L }
        FillerAnalysisSummary(
            candidates = merged,
            totalSavingsMs = acceptedSavings.coerceAtLeast(0L),
            analyzedClips = sources.size,
            notice = if (merged.isEmpty()) {
                "Audio looks clean! Try lowering pause sensitivity or adding custom words."
            } else {
                "Found ${merged.size} removable segments saving ${acceptedSavings / 1000f}s."
            }
        )
    }

    private fun mergeOverlappingCandidates(list: List<FillerCandidate>): List<FillerCandidate> {
        val sorted = list.sortedBy { it.startTimelineUs }
        val result = mutableListOf<FillerCandidate>()
        for (item in sorted) {
            val prev = result.lastOrNull()
            if (prev != null && item.startTimelineUs < prev.endTimelineUs - 60_000L && prev.clipId == item.clipId) {
                // Keep the higher-confidence or textual candidate when acoustic burst overlaps textual match
                if (item.kind == FillerCandidateKind.FILLER_WORD && prev.kind != FillerCandidateKind.FILLER_WORD) {
                    result[result.lastIndex] = item
                }
            } else {
                result += item
            }
        }
        return result
    }

    private fun normalizeToken(token: String): String = token
        .trim()
        .trim(',', '.', '!', '?', ';', ':', '"', '\'', '(', ')')
        .lowercase(Locale.getDefault())

    private fun computeZeroCrossingRate(pcm: DecodedAudioPcm, startUs: Long, endUs: Long): Float {
        val sIdx = ((startUs * pcm.sampleRateHz) / 1_000_000L).toInt().coerceIn(0, pcm.samples.size)
        val eIdx = ((endUs * pcm.sampleRateHz) / 1_000_000L).toInt().coerceIn(sIdx, pcm.samples.size)
        val len = eIdx - sIdx
        if (len < 4) return 0.5f
        var crossings = 0
        for (i in (sIdx + 1) until eIdx) {
            val a = pcm.samples[i - 1]
            val b = pcm.samples[i]
            if ((a >= 0 && b < 0) || (a < 0 && b >= 0)) crossings++
        }
        return crossings.toFloat() / len.toFloat()
    }
}

/**
 * Non-destructive synchronized ripple-cut engine.
 * - Splits/removes accepted cut ranges from both linked video & audio tracks cleanly.
 * - Applies 15ms micro-fade guards at edit boundaries to avoid clicks.
 * - Preserves independent MUSIC & VOICEOVER tracks and source assets completely untouched.
 * - Shifts subtitle cues & ripple-compacts remaining linked clips cleanly.
 */
object FillerCutEngine {

    private const val MICRO_CROSSFADE_GUARD_US = 15_000L

    fun applyAcceptedFillerCuts(
        project: EditorProject,
        candidates: List<FillerCandidate>,
        preserveIndependentMusicAndVoiceover: Boolean = true
    ): EditorProject {
        val cuts = candidates
            .filter { it.accepted && it.targetCutEndTimelineUs > it.startTimelineUs + 80_000L }
            .sortedBy { it.startTimelineUs }
        if (cuts.isEmpty()) return project

        val projectFps = (project.frameRateNumerator / project.frameRateDenominator.coerceAtLeast(1)).coerceIn(24, 60)
        // Merge nearby/overlapping cut intervals into normalized non-overlapping timeline ranges
        val mergedRanges = mutableListOf<LongRange>()
        for (c in cuts) {
            val rStart = snapToFrameGridUs(c.startTimelineUs, projectFps)
            val rEnd = snapToFrameGridUs(c.targetCutEndTimelineUs, projectFps)
                .coerceAtLeast(rStart + 80_000L)
            val last = mergedRanges.lastOrNull()
            if (last != null && rStart <= last.last + 60_000L) {
                mergedRanges[mergedRanges.lastIndex] = last.first..maxOf(last.last, rEnd)
            } else {
                mergedRanges += rStart..rEnd
            }
        }
        if (mergedRanges.isEmpty()) return project

        // Affected track IDs + linked pair clips (VIDEO <-> linked AUDIO)
        val explicitlyTargetedClipIds = cuts.map { it.clipId }.toSet()
        val linkedPairIds = project.tracks.flatMap { it.clips }
            .filter { it.id in explicitlyTargetedClipIds || it.linkedAudioClipId in explicitlyTargetedClipIds || it.sourceVideoClipId in explicitlyTargetedClipIds }
            .flatMap { listOfNotNull(it.id, it.linkedAudioClipId, it.sourceVideoClipId) }
            .toSet()

        fun shouldRippleTrack(type: TrackType): Boolean {
            if (!preserveIndependentMusicAndVoiceover) return true
            return type == TrackType.VIDEO || type == TrackType.AUDIO || type == TrackType.SUBTITLE
        }

        val updatedTracks = project.tracks.map { track ->
            if (!shouldRippleTrack(track.type)) return@map track
            val nextClips = mutableListOf<EditorClip>()
            for (clip in track.clips) {
                val clipIsLinkedTarget = clip.id in linkedPairIds ||
                    track.type == TrackType.VIDEO ||
                    (track.type == TrackType.AUDIO && clip.sourceVideoClipId != null)
                if (!clipIsLinkedTarget) {
                    nextClips += clip.copy(timelineStartUs = remapTimelinePos(clip.timelineStartUs, mergedRanges))
                    continue
                }
                nextClips += carveAndRippleClip(clip, mergedRanges)
            }
            track.copy(clips = nextClips.sortedBy { it.timelineStartUs })
        }

        // Shift and trim subtitle cues synchronously
        val updatedSubtitles = project.subtitles.mapNotNull { cue ->
            if (mergedRanges.any { r -> cue.startUs >= r.first && cue.endUs <= r.last }) {
                null
            } else {
                val nStart = remapTimelinePos(cue.startUs, mergedRanges)
                val nEnd = remapTimelinePos(cue.endUs, mergedRanges).coerceAtLeast(nStart + 180_000L)
                cue.copy(startUs = nStart, endUs = nEnd)
            }
        }

        val next = project.copy(tracks = updatedTracks, subtitles = updatedSubtitles)
        return next.copy(durationUs = TimelineEngine.computeProjectDurationUs(next))
    }

    private fun carveAndRippleClip(
        clip: EditorClip,
        cutRanges: List<LongRange>
    ): List<EditorClip> {
        val speed = clip.speed.coerceIn(0.25f, 4.0f)
        val clipDurTimeline = TimelineEngine.clipDurationUs(clip)
        val clipEndTimeline = clip.timelineStartUs + clipDurTimeline

        // Find overlapping cut intervals inside [clip.timelineStartUs, clipEndTimeline]
        val overlaps = cutRanges.mapNotNull { range ->
            val oStart = maxOf(range.first, clip.timelineStartUs)
            val oEnd = minOf(range.last, clipEndTimeline)
            if (oEnd - oStart >= 80_000L) oStart..oEnd else null
        }

        if (overlaps.isEmpty()) {
            val shiftedStart = remapTimelinePos(clip.timelineStartUs, cutRanges)
            return listOf(clip.copy(timelineStartUs = shiftedStart))
        }

        // Build surviving segments in original timeline coordinates
        val pieces = mutableListOf<EditorClip>()
        var cursorTimeline = clip.timelineStartUs
        var partIndex = 0
        for (cut in overlaps) {
            if (cut.first - cursorTimeline >= 160_000L) {
                pieces += buildTrimmedSegment(
                    original = clip,
                    segTimelineStart = cursorTimeline,
                    segTimelineEnd = cut.first,
                    cutRanges = cutRanges,
                    speed = speed,
                    partIndex = partIndex++,
                    applyFadeOutGuard = true,
                    applyFadeInGuard = partIndex > 1
                )
            }
            cursorTimeline = cut.last
        }
        if (clipEndTimeline - cursorTimeline >= 160_000L) {
            pieces += buildTrimmedSegment(
                original = clip,
                segTimelineStart = cursorTimeline,
                segTimelineEnd = clipEndTimeline,
                cutRanges = cutRanges,
                speed = speed,
                partIndex = partIndex,
                applyFadeOutGuard = false,
                applyFadeInGuard = true
            )
        }
        return pieces
    }

    private fun buildTrimmedSegment(
        original: EditorClip,
        segTimelineStart: Long,
        segTimelineEnd: Long,
        cutRanges: List<LongRange>,
        speed: Float,
        partIndex: Int,
        applyFadeOutGuard: Boolean,
        applyFadeInGuard: Boolean
    ): EditorClip {
        val offsetFromOrigStart = (segTimelineStart - original.timelineStartUs).coerceAtLeast(0L)
        val segDurationTimeline = (segTimelineEnd - segTimelineStart).coerceAtLeast(160_000L)
        val srcStart = (original.sourceStartUs + (offsetFromOrigStart * speed).toLong())
            .coerceIn(original.sourceStartUs, original.sourceEndUs)
        val srcEnd = (srcStart + (segDurationTimeline * speed).toLong())
            .coerceIn(srcStart + 160_000L, original.sourceEndUs)
        val newTimelineStart = remapTimelinePos(segTimelineStart, cutRanges)
        val nextFadeIn = if (applyFadeInGuard) {
            maxOf(original.audioEnhancement.fadeInUs, MICRO_CROSSFADE_GUARD_US)
        } else {
            original.audioEnhancement.fadeInUs
        }
        val nextFadeOut = if (applyFadeOutGuard) {
            maxOf(original.audioEnhancement.fadeOutUs, MICRO_CROSSFADE_GUARD_US)
        } else {
            original.audioEnhancement.fadeOutUs
        }
        return original.copy(
            id = if (partIndex == 0) original.id else "${original.id}_f$partIndex",
            timelineStartUs = newTimelineStart,
            sourceStartUs = srcStart,
            sourceEndUs = srcEnd,
            audioEnhancement = original.audioEnhancement.copy(
                fadeInUs = nextFadeIn,
                fadeOutUs = nextFadeOut
            )
        )
    }

    private fun remapTimelinePos(posUs: Long, cutRanges: List<LongRange>): Long {
        var removedBefore = 0L
        for (range in cutRanges) {
            if (posUs >= range.last) {
                removedBefore += (range.last - range.first)
            } else if (posUs > range.first) {
                removedBefore += (posUs - range.first)
            }
        }
        return (posUs - removedBefore).coerceAtLeast(0L)
    }

    private fun snapToFrameGridUs(timeUs: Long, fps: Int): Long {
        val safeFps = fps.coerceIn(24, 60)
        val frameUs = 1_000_000L / safeFps
        return ((timeUs + frameUs / 2L) / frameUs) * frameUs
    }
}
