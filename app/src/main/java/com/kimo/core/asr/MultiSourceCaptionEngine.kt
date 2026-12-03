package com.kimo.core.asr

import android.content.Context
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import com.kimo.core.model.SubtitleCue
import com.kimo.core.model.TrackType
import com.kimo.core.timeline.TimelineEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.util.UUID
import kotlin.math.abs

@Serializable
enum class CaptionSourceTarget(val label: String, val description: String) {
    SELECTED_VIDEO("Selected Video", "Transcribe only the currently selected video clip"),
    ALL_TIMELINE_VIDEOS("All Videos", "Transcribe every visible video clip on the timeline"),
    ALL_VIDEO_AUDIO_TRACKS("Video Audio", "Transcribe extracted/linked video audio tracks"),
    SELECTED_AUDIO_TRACK("Selected Audio", "Transcribe only the currently selected audio clip"),
    VOICEOVER_TRACK("Voiceover", "Transcribe voiceover track clips only"),
    MUSIC_TRACK("Music Track", "Detect speech/vocals on the music track"),
    ENTIRE_TIMELINE_MIX("Entire Mix", "Transcribe all unmuted speech sources across the timeline")
}

@Serializable
data class CaptionGenerationConfig(
    val sourceTarget: CaptionSourceTarget = CaptionSourceTarget.ALL_TIMELINE_VIDEOS,
    val wordLevelCaptions: Boolean = false,
    val includeSpeakerLabels: Boolean = false,
    val autoPunctuation: Boolean = true,
    val detectFillers: Boolean = false
)

data class ResolvedCaptionSource(
    val trackId: String,
    val trackName: String,
    val trackType: TrackType,
    val speakerLabel: String,
    val clip: EditorClip,
    val asset: MediaAsset
)

sealed interface CaptionSourceResolution {
    data class Resolved(val sources: List<ResolvedCaptionSource>) : CaptionSourceResolution
    data class Empty(val reason: String) : CaptionSourceResolution
}

/**
 * Phase 8 multi-source, timeline-accurate caption resolver and generator.
 * - Explicitly honors the user's chosen audio/video target (never silently falls back to an unrelated clip).
 * - Slices PCM to each clip's trimmed [sourceStartUs, sourceEndUs] window.
 * - Maps cue timestamps to timeline positions respecting speed, clip offsets, repeated clips, and gaps.
 * - Deduplicates overlapping cues and optionally formats punctuation, speaker labels, and word-level beats.
 */
object MultiSourceCaptionEngine {

    fun resolveSources(
        project: EditorProject,
        selectedTrackId: String?,
        selectedClipId: String?,
        target: CaptionSourceTarget
    ): CaptionSourceResolution {
        val assetMap = project.assets.associateBy { it.id }

        fun findClip(trackId: String?, clipId: String?): ResolvedCaptionSource? {
            if (trackId == null || clipId == null) return null
            val track = project.tracks.firstOrNull { it.id == trackId } ?: return null
            val clip = track.clips.firstOrNull { it.id == clipId } ?: return null
            val asset = assetMap[clip.assetId] ?: return null
            return ResolvedCaptionSource(
                trackId = track.id,
                trackName = track.name,
                trackType = track.type,
                speakerLabel = speakerLabelFor(track.type, track.name, 1),
                clip = clip,
                asset = asset
            )
        }

        val resolved: List<ResolvedCaptionSource> = when (target) {
            CaptionSourceTarget.SELECTED_VIDEO -> {
                val sel = findClip(selectedTrackId, selectedClipId)
                if (sel == null || (sel.trackType != TrackType.VIDEO && sel.asset.mediaType != MediaType.VIDEO)) {
                    return CaptionSourceResolution.Empty(
                        "Select a video clip on the timeline first, or switch Source to 'All Videos'."
                    )
                }
                listOf(sel)
            }

            CaptionSourceTarget.ALL_TIMELINE_VIDEOS -> {
                project.tracks
                    .filter { it.type == TrackType.VIDEO && it.visible }
                    .flatMap { track ->
                        track.clips.mapIndexedNotNull { idx, clip ->
                            val asset = assetMap[clip.assetId]
                            if (asset != null && asset.mediaType == MediaType.VIDEO) {
                                ResolvedCaptionSource(
                                    trackId = track.id,
                                    trackName = track.name,
                                    trackType = track.type,
                                    speakerLabel = "Speaker ${idx + 1}",
                                    clip = clip,
                                    asset = asset
                                )
                            } else null
                        }
                    }
                    .sortedBy { it.clip.timelineStartUs }
            }

            CaptionSourceTarget.ALL_VIDEO_AUDIO_TRACKS -> {
                val linkedAudio = project.tracks
                    .filter { it.type == TrackType.AUDIO && !it.muted }
                    .flatMap { track ->
                        track.clips.mapIndexedNotNull { idx, clip ->
                            val asset = assetMap[clip.assetId] ?: return@mapIndexedNotNull null
                            if (clip.sourceVideoClipId != null || asset.mediaType == MediaType.AUDIO || asset.mediaType == MediaType.VIDEO) {
                                ResolvedCaptionSource(
                                    trackId = track.id,
                                    trackName = track.name,
                                    trackType = track.type,
                                    speakerLabel = "Speaker ${idx + 1}",
                                    clip = clip,
                                    asset = asset
                                )
                            } else null
                        }
                    }
                val videoWithoutLinked = project.tracks
                    .filter { it.type == TrackType.VIDEO && it.visible }
                    .flatMap { track ->
                        track.clips.mapNotNull { clip ->
                            val asset = assetMap[clip.assetId]
                            if (asset != null && asset.mediaType == MediaType.VIDEO &&
                                (clip.linkedAudioClipId == null || clip.audioDetached)
                            ) {
                                ResolvedCaptionSource(
                                    trackId = track.id,
                                    trackName = track.name,
                                    trackType = track.type,
                                    speakerLabel = "Video Audio",
                                    clip = clip,
                                    asset = asset
                                )
                            } else null
                        }
                    }
                (linkedAudio + videoWithoutLinked).sortedBy { it.clip.timelineStartUs }
            }

            CaptionSourceTarget.SELECTED_AUDIO_TRACK -> {
                val sel = findClip(selectedTrackId, selectedClipId)
                if (sel == null || (!sel.trackType.isAudioTrack && sel.asset.mediaType != MediaType.AUDIO)) {
                    return CaptionSourceResolution.Empty(
                        "Select an audio, music, or voiceover clip on the timeline first."
                    )
                }
                listOf(sel)
            }

            CaptionSourceTarget.VOICEOVER_TRACK -> {
                project.tracks
                    .filter { it.type == TrackType.VOICEOVER && !it.muted }
                    .flatMap { track ->
                        track.clips.mapNotNull { clip ->
                            val asset = assetMap[clip.assetId] ?: return@mapNotNull null
                            ResolvedCaptionSource(
                                trackId = track.id,
                                trackName = track.name,
                                trackType = track.type,
                                speakerLabel = "Voiceover",
                                clip = clip,
                                asset = asset
                            )
                        }
                    }
                    .sortedBy { it.clip.timelineStartUs }
            }

            CaptionSourceTarget.MUSIC_TRACK -> {
                project.tracks
                    .filter { it.type == TrackType.MUSIC && !it.muted }
                    .flatMap { track ->
                        track.clips.mapNotNull { clip ->
                            val asset = assetMap[clip.assetId] ?: return@mapNotNull null
                            ResolvedCaptionSource(
                                trackId = track.id,
                                trackName = track.name,
                                trackType = track.type,
                                speakerLabel = "Vocals",
                                clip = clip,
                                asset = asset
                            )
                        }
                    }
                    .sortedBy { it.clip.timelineStartUs }
            }

            CaptionSourceTarget.ENTIRE_TIMELINE_MIX -> {
                val linkedVideoIds = project.tracks
                    .filter { it.type.isAudioTrack && !it.muted }
                    .flatMap { it.clips }
                    .mapNotNull { it.sourceVideoClipId }
                    .toSet()

                val allSources = mutableListOf<ResolvedCaptionSource>()
                project.tracks.forEach { track ->
                    if (track.muted) return@forEach
                    if (track.type == TrackType.VIDEO && track.visible) {
                        track.clips.forEachIndexed { idx, clip ->
                            if (clip.id in linkedVideoIds && !clip.audioDetached) return@forEachIndexed
                            val asset = assetMap[clip.assetId] ?: return@forEachIndexed
                            if (asset.mediaType == MediaType.VIDEO) {
                                allSources += ResolvedCaptionSource(
                                    trackId = track.id,
                                    trackName = track.name,
                                    trackType = track.type,
                                    speakerLabel = "Speaker ${idx + 1}",
                                    clip = clip,
                                    asset = asset
                                )
                            }
                        }
                    } else if (track.type.isAudioTrack) {
                        track.clips.forEachIndexed { idx, clip ->
                            val asset = assetMap[clip.assetId] ?: return@forEachIndexed
                            allSources += ResolvedCaptionSource(
                                trackId = track.id,
                                trackName = track.name,
                                trackType = track.type,
                                speakerLabel = speakerLabelFor(track.type, track.name, idx + 1),
                                clip = clip,
                                asset = asset
                            )
                        }
                    }
                }
                allSources.sortedBy { it.clip.timelineStartUs }
            }
        }

        return if (resolved.isEmpty()) {
            CaptionSourceResolution.Empty(
                when (target) {
                    CaptionSourceTarget.VOICEOVER_TRACK -> "No unmuted voiceover clips found on the timeline."
                    CaptionSourceTarget.MUSIC_TRACK -> "No unmuted music track clips found on the timeline."
                    CaptionSourceTarget.ALL_VIDEO_AUDIO_TRACKS -> "No unmuted video audio clips found on the timeline."
                    else -> "No playable audio or video clips found for '${target.label}'."
                }
            )
        } else {
            CaptionSourceResolution.Resolved(resolved)
        }
    }

    suspend fun generateMultiSourceCaptions(
        context: Context,
        hybridAsrEngine: HybridAsrEngine,
        sources: List<ResolvedCaptionSource>,
        mode: AsrEngineMode,
        language: AsrLanguage,
        config: CaptionGenerationConfig,
        scriptNotes: String,
        shrutiModelInstalled: Boolean,
        preferredModelId: String? = null,
        forceRefresh: Boolean = false
    ): AsrTranscriptionResult = withContext(Dispatchers.Default) {
        val pcmCacheByAssetId = HashMap<String, DecodedAudioPcm?>()
        val allMappedCues = mutableListOf<SubtitleCue>()
        var totalSpeechSegments = 0
        var usedCloud = false
        var detectedLang = if (language == AsrLanguage.AUTO) "en" else language.code
        var lastEngineLabel = if (shrutiModelInstalled) "Offline Speech" else "Kimo Offline VAD"
        val notices = LinkedHashSet<String>()

        // Distribute script notes proportionally across multiple clips if script notes exist
        val scriptChunks = if (scriptNotes.isNotBlank() && sources.size > 1) {
            val lines = LocalShrutiAsrEngine.splitScriptIntoCaptionLines(scriptNotes)
            val perClip = (lines.size / sources.size).coerceAtLeast(1)
            sources.indices.map { idx ->
                val from = (idx * perClip).coerceAtMost(lines.size)
                val to = if (idx == sources.lastIndex) lines.size else ((idx + 1) * perClip).coerceAtMost(lines.size)
                if (from < to) lines.subList(from, to).joinToString(". ") else ""
            }
        } else {
            sources.map { scriptNotes }
        }

        sources.forEachIndexed { idx, src ->
            val fullPcm = pcmCacheByAssetId.getOrPut(src.asset.id) {
                AudioPcmExtractor.extractMono16kPcm(context, src.asset)
            }
            val clipSourceDurationUs = (src.clip.sourceEndUs - src.clip.sourceStartUs)
                .coerceAtLeast(TimelineEngine.MIN_CLIP_DURATION_US)
            val slicedPcm = fullPcm?.let { slicePcm(it, src.clip.sourceStartUs, src.clip.sourceEndUs) }

            val clipResult = hybridAsrEngine.generateSubtitles(
                asset = src.asset,
                mode = mode,
                language = language,
                scriptNotes = scriptChunks.getOrElse(idx) { "" },
                totalDurationUs = clipSourceDurationUs,
                shrutiModelInstalled = shrutiModelInstalled,
                preferredModelId = preferredModelId,
                forceRefresh = forceRefresh,
                preExtractedPcmOverride = slicedPcm
            )

            usedCloud = usedCloud || clipResult.usedCloudGemini
            if (clipResult.detectedLanguage.isNotBlank()) detectedLang = clipResult.detectedLanguage
            lastEngineLabel = clipResult.engineLabel
            totalSpeechSegments += clipResult.speechSegmentsDetected
            clipResult.notice?.takeIf { it.isNotBlank() }?.let { notices.add(it) }

            val clipTimelineDurUs = TimelineEngine.clipDurationUs(src.clip)
            val clipTimelineEndUs = src.clip.timelineStartUs + clipTimelineDurUs
            val speed = src.clip.speed.coerceIn(0.25f, 4.0f)

            clipResult.cues.forEach { rawCue ->
                val mappedStartUs = (src.clip.timelineStartUs + (rawCue.startUs / speed).toLong())
                    .coerceIn(src.clip.timelineStartUs, (clipTimelineEndUs - 200_000L).coerceAtLeast(src.clip.timelineStartUs))
                val mappedEndUs = (src.clip.timelineStartUs + (rawCue.endUs / speed).toLong())
                    .coerceIn(mappedStartUs + 220_000L, clipTimelineEndUs.coerceAtLeast(mappedStartUs + 220_000L))

                val formattedText = formatCueText(
                    raw = rawCue.originalText,
                    autoPunctuation = config.autoPunctuation,
                    speakerPrefix = if (config.includeSpeakerLabels && sources.size > 1) src.speakerLabel else null
                )
                if (formattedText.isNotBlank()) {
                    val baseCue = rawCue.copy(
                        id = "cue_${UUID.randomUUID().toString().take(8)}",
                        startUs = mappedStartUs,
                        endUs = mappedEndUs,
                        originalText = formattedText
                    )
                    if (config.wordLevelCaptions) {
                        allMappedCues.addAll(expandToWordLevelCues(baseCue))
                    } else {
                        allMappedCues.add(baseCue)
                    }
                }
            }
        }

        val normalized = deduplicateAndNormalizeCues(allMappedCues)
        val summaryNotice = when {
            normalized.isNotEmpty() && sources.size > 1 ->
                "Transcribed ${sources.size} clips (${config.sourceTarget.label}) into ${normalized.size} timeline-synced captions."
            notices.isNotEmpty() -> notices.first()
            else -> null
        }

        AsrTranscriptionResult(
            engineLabel = lastEngineLabel,
            usedCloudGemini = usedCloud,
            notice = summaryNotice,
            detectedLanguage = detectedLang,
            cues = normalized,
            speechSegmentsDetected = totalSpeechSegments
        )
    }

    /**
     * Slices decoded 16 kHz mono PCM to the exact trimmed source window [sourceStartUs, sourceEndUs].
     */
    fun slicePcm(
        pcm: DecodedAudioPcm,
        sourceStartUs: Long,
        sourceEndUs: Long
    ): DecodedAudioPcm {
        if (pcm.samples.isEmpty() || pcm.sampleRateHz <= 0) return pcm
        val startSample = ((sourceStartUs.coerceAtLeast(0L) * pcm.sampleRateHz) / 1_000_000L)
            .toInt()
            .coerceIn(0, pcm.samples.size)
        val endSample = ((sourceEndUs.coerceAtLeast(sourceStartUs) * pcm.sampleRateHz) / 1_000_000L)
            .toInt()
            .coerceIn(startSample, pcm.samples.size)
        if (startSample == 0 && endSample == pcm.samples.size) return pcm
        val slice = pcm.samples.copyOfRange(startSample, endSample)
        val durUs = (slice.size.toLong() * 1_000_000L) / pcm.sampleRateHz.toLong()
        return DecodedAudioPcm(
            samples = slice,
            sampleRateHz = pcm.sampleRateHz,
            durationUs = durUs
        )
    }

    fun formatCueText(
        raw: String,
        autoPunctuation: Boolean,
        speakerPrefix: String?
    ): String {
        var text = raw.trim().replace(Regex("\\s+"), " ")
        if (text.isEmpty()) return ""
        if (autoPunctuation) {
            text = text.replaceFirstChar { ch ->
                if (ch.isLowerCase()) ch.titlecase() else ch.toString()
            }
            val last = text.last()
            if (last !in charArrayOf('.', '!', '?', '।', ',', ';', ':')) {
                text = "$text."
            }
        }
        return if (!speakerPrefix.isNullOrBlank()) "$speakerPrefix: $text" else text
    }

    fun expandToWordLevelCues(cue: SubtitleCue): List<SubtitleCue> {
        val words = cue.originalText.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.size <= 2) return listOf(cue)
        val totalUs = (cue.endUs - cue.startUs).coerceAtLeast(300_000L)
        val totalChars = words.sumOf { it.length.coerceAtLeast(1) }.toDouble()
        var cursorUs = cue.startUs
        val result = mutableListOf<SubtitleCue>()
        // Group into punchy 2-word or single-word captions (minimum 220ms each)
        var i = 0
        while (i < words.size) {
            val chunkEnd = (i + 2).coerceAtMost(words.size)
            val chunkWords = words.subList(i, chunkEnd)
            val weight = chunkWords.sumOf { it.length.coerceAtLeast(1) } / totalChars
            val durUs = (totalUs * weight).toLong().coerceAtLeast(220_000L)
            val endUs = if (chunkEnd == words.size) cue.endUs else (cursorUs + durUs).coerceAtMost(cue.endUs)
            result += cue.copy(
                id = "cue_${UUID.randomUUID().toString().take(8)}",
                startUs = cursorUs,
                endUs = endUs.coerceAtLeast(cursorUs + 180_000L),
                originalText = chunkWords.joinToString(" ")
            )
            cursorUs = endUs
            i = chunkEnd
        }
        return result
    }

    fun deduplicateAndNormalizeCues(cues: List<SubtitleCue>): List<SubtitleCue> {
        val sorted = cues.sortedWith(compareBy<SubtitleCue> { it.startUs }.thenBy { it.endUs })
        val out = mutableListOf<SubtitleCue>()
        for (cue in sorted) {
            val prev = out.lastOrNull()
            if (prev != null) {
                val sameText = prev.originalText.equals(cue.originalText, ignoreCase = true)
                val nearSameTime = abs(prev.startUs - cue.startUs) < 350_000L
                if (sameText && nearSameTime) continue
                // Prevent visual overlap between sequential cues
                if (cue.startUs < prev.endUs) {
                    val trimmedPrevEnd = cue.startUs.coerceAtLeast(prev.startUs + 180_000L)
                    out[out.lastIndex] = prev.copy(endUs = trimmedPrevEnd)
                }
            }
            if (cue.endUs > cue.startUs) {
                out.add(cue)
            }
        }
        return out
    }

    private fun speakerLabelFor(trackType: TrackType, trackName: String, index: Int): String = when (trackType) {
        TrackType.VOICEOVER -> "Voiceover"
        TrackType.MUSIC -> "Vocals"
        TrackType.AUDIO -> "Speaker $index"
        else -> trackName.ifBlank { "Speaker $index" }
    }
}
