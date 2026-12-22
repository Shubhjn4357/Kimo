package com.kimo.core.timeline

import com.kimo.core.model.ClipTransitionSpec
import com.kimo.core.model.EditorProject
import com.kimo.core.model.TimelineMarkerType
import com.kimo.core.model.TrackType
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * Pure Kotlin smart timeline action engine backing one-tap creator workflows:
 * 1. Alternating Jump-Cut Punch-In (1.0x <-> 1.12x across consecutive talking-head cuts)
 * 2. Auto Beat-Cut Montage Generator (trims and packs video clips onto beat intervals)
 * 3. Close All Gaps (magnetic ripple collapse syncing linked audio, overlays, captions, and markers)
 */
object EditorSmartActionsEngine {

    private const val GAP_TOLERANCE_US = 40_000L // 40ms (~1 frame)

    private data class CollapsedGap(
        val originalStartUs: Long,
        val originalEndUs: Long
    ) {
        val deltaUs: Long get() = (originalEndUs - originalStartUs).coerceAtLeast(0L)
    }

    /**
     * Alternates subtle talking-head zoom across consecutive clips on [trackId] (or primary video track).
     * Calling it again when odd clips are already punched-in toggles them back cleanly to 1.0x.
     *
     * @return Pair(updatedProject, appliedPunchIn) where appliedPunchIn=true means zoom applied, false means reset.
     */
    fun applyAlternatingPunchIn(
        project: EditorProject,
        trackId: String? = null,
        zoomFactor: Float = 1.12f,
        centerOffsetY: Float = -0.04f
    ): Pair<EditorProject, Boolean> {
        val targetTrack = resolvePrimaryVideoTrack(project, trackId) ?: return project to false
        if (targetTrack.clips.size < 2) return project to false

        val sortedIds = targetTrack.clips.sortedBy { it.timelineStartUs }.map { it.id }
        val oddClips = targetTrack.clips.filter { clip ->
            val idx = sortedIds.indexOf(clip.id)
            idx % 2 == 1
        }
        val alreadyPunchedIn = oddClips.isNotEmpty() && oddClips.all {
            abs(it.transform.scaleX - zoomFactor) < 0.025f &&
                abs(it.transform.scaleY - zoomFactor) < 0.025f
        }
        val shouldApply = !alreadyPunchedIn

        val updatedTracks = project.tracks.map { track ->
            if (track.id != targetTrack.id) track
            else {
                track.copy(
                    clips = track.clips.map { clip ->
                        val idx = sortedIds.indexOf(clip.id)
                        if (idx % 2 == 1) {
                            if (shouldApply) {
                                clip.copy(
                                    transform = clip.transform.copy(
                                        scaleX = zoomFactor,
                                        scaleY = zoomFactor,
                                        translateY = centerOffsetY
                                    )
                                )
                            } else {
                                clip.copy(
                                    transform = clip.transform.copy(
                                        scaleX = 1.0f,
                                        scaleY = 1.0f,
                                        translateY = 0.0f
                                    )
                                )
                            }
                        } else {
                            clip
                        }
                    }
                )
            }
        }
        return project.copy(tracks = updatedTracks, updatedAt = System.currentTimeMillis()) to shouldApply
    }

    /**
     * Collects all usable beat marker timestamps across explicit list, project markers, and clip beats.
     */
    fun resolveBeatMarkersUs(
        project: EditorProject,
        explicitBeatMarkersUs: List<Long> = emptyList()
    ): List<Long> {
        val combined = buildList {
            addAll(explicitBeatMarkersUs)
            project.markers.filter { it.type == TimelineMarkerType.BEAT }.forEach { add(it.timeUs) }
            project.tracks.forEach { track ->
                track.clips.forEach { clip ->
                    clip.beatMarkersUs.forEach { beatOffsetUs ->
                        add(clip.timelineStartUs + beatOffsetUs)
                    }
                }
            }
        }
        return combined
            .filter { it >= 0L }
            .distinct()
            .sorted()
    }

    /**
     * Trims and packs consecutive video clips onto beat intervals derived from [beatMarkersUs].
     * Adds subtle 150ms dissolve transitions between spaced cuts so edits feel musical and smooth.
     *
     * @return Pair(updatedProject, alignedCutCount)
     */
    fun buildBeatCutMontage(
        project: EditorProject,
        trackId: String? = null,
        beatMarkersUs: List<Long> = emptyList(),
        minClipDurationUs: Long = 450_000L
    ): Pair<EditorProject, Int> {
        val targetTrack = resolvePrimaryVideoTrack(project, trackId) ?: return project to 0
        val sortedClips = targetTrack.clips.sortedBy { it.timelineStartUs }
        if (sortedClips.isEmpty()) return project to 0

        val beats = resolveBeatMarkersUs(project, beatMarkersUs)
        if (beats.size < 2) return project to 0

        // Build non-overlapping valid beat intervals >= minClipDurationUs
        val intervals = mutableListOf<Pair<Long, Long>>()
        var startBeat = beats.first()
        for (i in 1 until beats.size) {
            val candidateEnd = beats[i]
            if (candidateEnd - startBeat >= minClipDurationUs) {
                intervals.add(startBeat to candidateEnd)
                startBeat = candidateEnd
            }
        }
        if (intervals.isEmpty()) return project to 0

        val rebuiltClips = sortedClips.mapIndexed { index, clip ->
            val slot = intervals.getOrNull(index)
            if (slot == null) {
                // Keep remaining clips packed right after the last aligned slot
                val lastEnd = if (index > 0) intervals.last().second else clip.timelineStartUs
                clip.copy(timelineStartUs = lastEnd)
            } else {
                val (slotStartUs, slotEndUs) = slot
                val targetTimelineDurUs = (slotEndUs - slotStartUs).coerceAtLeast(minClipDurationUs)
                val safeSpeed = clip.speed.coerceAtLeast(0.1f)
                val availableSourceUs = (clip.sourceEndUs - clip.sourceStartUs).coerceAtLeast(100_000L)
                val desiredSourceUs = (targetTimelineDurUs * safeSpeed).roundToLong()
                    .coerceIn(100_000L, availableSourceUs)
                val newSourceEndUs = clip.sourceStartUs + desiredSourceUs
                val shouldAddFade = index > 0 && targetTimelineDurUs >= 1_200_000L
                val inTx = if (shouldAddFade && clip.inTransition.type == "none") {
                    ClipTransitionSpec(type = "dissolve", durationMs = 150L)
                } else {
                    clip.inTransition
                }
                clip.copy(
                    timelineStartUs = slotStartUs,
                    sourceEndUs = newSourceEndUs,
                    inTransition = inTx
                )
            }
        }

        // Pack any overflow clips consecutively after aligned ones
        val alignedCount = minOf(sortedClips.size, intervals.size)
        val finalClips = rebuiltClips.toMutableList()
        var tailCursorUs = if (alignedCount > 0) {
            val lastAligned = finalClips[alignedCount - 1]
            lastAligned.timelineStartUs + TimelineEngine.clipDurationUs(lastAligned)
        } else 0L
        for (i in alignedCount until finalClips.size) {
            val clip = finalClips[i]
            finalClips[i] = clip.copy(timelineStartUs = tailCursorUs)
            tailCursorUs += TimelineEngine.clipDurationUs(clip)
        }

        val updatedTracks = project.tracks.map { track ->
            if (track.id == targetTrack.id) track.copy(clips = finalClips) else track
        }
        val recalculated = project.copy(tracks = updatedTracks, updatedAt = System.currentTimeMillis())
        return recalculateDuration(recalculated) to alignedCount
    }

    /**
     * Collapses empty gaps on the primary video track (or [primaryTrackId]) and shifts
     * linked/subsequent clips on all other tracks, subtitles, and markers by the exact collapsed delta.
     *
     * @return Pair(updatedProject, gapsClosedCount)
     */
    fun closeAllGaps(
        project: EditorProject,
        primaryTrackId: String? = null
    ): Pair<EditorProject, Int> {
        val primaryTrack = resolvePrimaryVideoTrack(project, primaryTrackId) ?: return project to 0
        val sortedPrimary = primaryTrack.clips.sortedBy { it.timelineStartUs }
        if (sortedPrimary.isEmpty()) return project to 0

        val collapsedGaps = mutableListOf<CollapsedGap>()
        var cursorUs = 0L
        val compactPrimaryClips = sortedPrimary.map { clip ->
            val gap = clip.timelineStartUs - cursorUs
            if (gap > GAP_TOLERANCE_US) {
                collapsedGaps.add(CollapsedGap(originalStartUs = cursorUs, originalEndUs = clip.timelineStartUs))
            }
            val shifted = clip.copy(timelineStartUs = cursorUs)
            cursorUs += TimelineEngine.clipDurationUs(shifted)
            shifted
        }

        if (collapsedGaps.isEmpty()) return project to 0

        fun shiftTimestampUs(originalUs: Long): Long {
            var totalShift = 0L
            for (gap in collapsedGaps) {
                if (originalUs >= gap.originalEndUs) {
                    totalShift += gap.deltaUs
                } else if (originalUs > gap.originalStartUs) {
                    totalShift += (originalUs - gap.originalStartUs)
                }
            }
            return (originalUs - totalShift).coerceAtLeast(0L)
        }

        val updatedTracks = project.tracks.map { track ->
            if (track.id == primaryTrack.id) {
                track.copy(clips = compactPrimaryClips)
            } else {
                track.copy(
                    clips = track.clips.map { clip ->
                        clip.copy(timelineStartUs = shiftTimestampUs(clip.timelineStartUs))
                    }.sortedBy { it.timelineStartUs }
                )
            }
        }

        val updatedSubtitles = project.subtitles.map { cue ->
            val newStart = shiftTimestampUs(cue.startUs)
            val duration = (cue.endUs - cue.startUs).coerceAtLeast(150_000L)
            cue.copy(startUs = newStart, endUs = newStart + duration)
        }

        val updatedMarkers = project.markers.map { marker ->
            marker.copy(timeUs = shiftTimestampUs(marker.timeUs))
        }

        val updated = project.copy(
            tracks = updatedTracks,
            subtitles = updatedSubtitles,
            markers = updatedMarkers,
            updatedAt = System.currentTimeMillis()
        )
        return recalculateDuration(updated) to collapsedGaps.size
    }

    /**
     * Toggles subtle J-Cut / L-Cut audio overlaps across consecutive cuts on the primary video track
     * so dialogue and ambience glide naturally across shot changes without abrupt pops.
     * Calling again when already polished resets overlaps back to 0ms.
     *
     * @return Pair(updatedProject, appliedPolish)
     */
    fun applyAutoJLCutPolish(
        project: EditorProject,
        trackId: String? = null,
        overlapMs: Long = 180L
    ): Pair<EditorProject, Boolean> {
        val targetTrack = resolvePrimaryVideoTrack(project, trackId) ?: return project to false
        if (targetTrack.clips.size < 2) return project to false

        val sortedIds = targetTrack.clips.sortedBy { it.timelineStartUs }.map { it.id }
        val alreadyPolished = targetTrack.clips.any {
            it.audioEnhancement.jCutLeadMs >= overlapMs / 2 || it.audioEnhancement.lCutTrailMs >= overlapMs / 2
        }
        val shouldApply = !alreadyPolished

        val updatedTracks = project.tracks.map { track ->
            if (track.id != targetTrack.id) track
            else {
                track.copy(
                    clips = track.clips.map { clip ->
                        val idx = sortedIds.indexOf(clip.id)
                        val lead = if (shouldApply && idx > 0) overlapMs else 0L
                        val trail = if (shouldApply && idx < sortedIds.lastIndex) overlapMs else 0L
                        clip.copy(
                            audioEnhancement = clip.audioEnhancement.copy(
                                jCutLeadMs = lead,
                                lCutTrailMs = trail
                            )
                        )
                    }
                )
            }
        }
        return project.copy(tracks = updatedTracks, updatedAt = System.currentTimeMillis()) to shouldApply
    }

    /**
     * Swaps the underlying media asset of [clipId] inside [trackId] while preserving its
     * exact timeline placement, speed ramp, color grade, masks, transitions, keyframes, and transform.
     */
    fun replaceClipMediaAsset(
        project: EditorProject,
        trackId: String?,
        clipId: String,
        newAsset: com.kimo.core.model.MediaAsset
    ): EditorProject {
        val mergedAssets = (project.assets.filterNot { it.id == newAsset.id } + newAsset)
        val updatedTracks = project.tracks.map { track ->
            if (trackId != null && track.id != trackId) track
            else {
                track.copy(
                    clips = track.clips.map { clip ->
                        if (clip.id != clipId) clip
                        else {
                            val currentSourceSpan = (clip.sourceEndUs - clip.sourceStartUs).coerceAtLeast(300_000L)
                            val newAssetDurUs = newAsset.durationUs?.takeIf { it > 0L }
                            val (nextStart, nextEnd) = when {
                                newAsset.mediaType == com.kimo.core.model.MediaType.IMAGE -> 0L to currentSourceSpan
                                newAssetDurUs == null -> clip.sourceStartUs to clip.sourceEndUs
                                clip.sourceStartUs + currentSourceSpan <= newAssetDurUs -> clip.sourceStartUs to (clip.sourceStartUs + currentSourceSpan)
                                currentSourceSpan <= newAssetDurUs -> 0L to currentSourceSpan
                                else -> 0L to newAssetDurUs
                            }
                            clip.copy(
                                assetId = newAsset.id,
                                label = newAsset.displayName.ifBlank { clip.label },
                                sourceStartUs = nextStart,
                                sourceEndUs = nextEnd,
                                reversedAssetPath = null,
                                isReversed = false,
                                waveformCacheKey = null
                            )
                        }
                    }
                )
            }
        }
        return recalculateDuration(
            project.copy(
                assets = mergedAssets,
                tracks = updatedTracks,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    /**
     * Duplicates a punchy [teaserDurationUs] highlight (from [selectedClipId] or the peak audio
     * waveform window) to t=0s, shifts existing timeline content forward cleanly, and adds a
     * crisp flash transition into the intro.
     *
     * @return Pair(updatedProject, createdTeaser)
     */
    fun buildHookTeaser(
        project: EditorProject,
        trackId: String? = null,
        selectedClipId: String? = null,
        waveformsByKey: Map<String, List<Float>> = emptyMap(),
        teaserDurationUs: Long = 2_400_000L
    ): Pair<EditorProject, Boolean> {
        val primaryTrack = resolvePrimaryVideoTrack(project, trackId) ?: return project to false
        val sortedClips = primaryTrack.clips.sortedBy { it.timelineStartUs }
        if (sortedClips.isEmpty()) return project to false

        val sourceClip = sortedClips.firstOrNull { it.id == selectedClipId }
            ?: sortedClips.maxByOrNull { clip ->
                val wf = clip.waveformCacheKey?.let { waveformsByKey[it] }
                    ?: waveformsByKey[clip.assetId]
                wf?.maxOrNull() ?: 0f
            }
            ?: sortedClips.last()

        val availSourceUs = (sourceClip.sourceEndUs - sourceClip.sourceStartUs).coerceAtLeast(300_000L)
        val safeSpeed = sourceClip.speed.coerceAtLeast(0.1f)
        val desiredSourceSpanUs = (teaserDurationUs * safeSpeed).roundToLong().coerceAtMost(availSourceUs)
        val peakFraction = run {
            val wf = sourceClip.waveformCacheKey?.let { waveformsByKey[it] }
                ?: waveformsByKey[sourceClip.assetId]
            if (wf.isNullOrEmpty()) 0.35f
            else {
                var bestIdx = 0
                var bestVal = -1f
                wf.forEachIndexed { idx, v ->
                    if (v > bestVal) {
                        bestVal = v
                        bestIdx = idx
                    }
                }
                (bestIdx.toFloat() / wf.size.coerceAtLeast(1).toFloat()).coerceIn(0f, 0.85f)
            }
        }
        val maxOffset = (availSourceUs - desiredSourceSpanUs).coerceAtLeast(0L)
        val teaserSourceStartUs = sourceClip.sourceStartUs + (maxOffset * peakFraction).roundToLong()
        val teaserSourceEndUs = (teaserSourceStartUs + desiredSourceSpanUs).coerceAtMost(sourceClip.sourceEndUs)

        val teaserClip = sourceClip.copy(
            id = "hook_${System.currentTimeMillis()}_${(100..999).random()}",
            label = "Hook Teaser",
            timelineStartUs = 0L,
            sourceStartUs = teaserSourceStartUs,
            sourceEndUs = teaserSourceEndUs,
            inTransition = ClipTransitionSpec(type = "none", durationMs = 0L),
            outTransition = ClipTransitionSpec(type = "flash", durationMs = 220L)
        )
        val shiftUs = TimelineEngine.clipDurationUs(teaserClip).coerceAtLeast(300_000L)

        val updatedTracks = project.tracks.map { track ->
            val shifted = track.clips.map { clip ->
                clip.copy(timelineStartUs = clip.timelineStartUs + shiftUs)
            }
            if (track.id == primaryTrack.id) {
                track.copy(clips = listOf(teaserClip) + shifted)
            } else {
                track.copy(clips = shifted)
            }
        }
        val updatedSubtitles = project.subtitles.map {
            it.copy(startUs = it.startUs + shiftUs, endUs = it.endUs + shiftUs)
        }
        val updatedMarkers = project.markers.map {
            it.copy(timeUs = it.timeUs + shiftUs)
        }
        return recalculateDuration(
            project.copy(
                tracks = updatedTracks,
                subtitles = updatedSubtitles,
                markers = updatedMarkers,
                updatedAt = System.currentTimeMillis()
            )
        ) to true
    }

    /**
     * Re-centers and smart-scales every video/image clip on [trackId] so landscape footage
     * fills portrait 9:16 frames (or vice-versa) cleanly without harsh black letterboxing.
     *
     * @return Pair(updatedProject, reframedClipCount)
     */
    fun batchAutoReframe(
        project: EditorProject,
        trackId: String? = null
    ): Pair<EditorProject, Int> {
        val targetTrack = resolvePrimaryVideoTrack(project, trackId) ?: return project to 0
        val targetAspect = project.width.coerceAtLeast(1).toFloat() / project.height.coerceAtLeast(1).toFloat()
        val assetMap = project.assets.associateBy { it.id }

        var reframedCount = 0
        val updatedTracks = project.tracks.map { track ->
            if (track.id != targetTrack.id) track
            else {
                track.copy(
                    clips = track.clips.map { clip ->
                        val asset = assetMap[clip.assetId]
                        val aw = asset?.width ?: 0
                        val ah = asset?.height ?: 0
                        val effectiveW = if (asset?.rotation == 90 || asset?.rotation == 270) ah else aw
                        val effectiveH = if (asset?.rotation == 90 || asset?.rotation == 270) aw else ah
                        val fillScale = if (effectiveW > 0 && effectiveH > 0) {
                            val srcAspect = effectiveW.toFloat() / effectiveH.toFloat()
                            val rawRatio = maxOf(targetAspect / srcAspect, srcAspect / targetAspect)
                            rawRatio.coerceIn(1.0f, 1.85f)
                        } else {
                            1.0f
                        }
                        if (abs(clip.transform.scaleX - fillScale) > 0.02f ||
                            abs(clip.transform.translateX) > 0.01f
                        ) {
                            reframedCount++
                            clip.copy(
                                transform = clip.transform.copy(
                                    scaleX = fillScale,
                                    scaleY = fillScale,
                                    translateX = 0f,
                                    translateY = if (fillScale > 1.15f) -0.02f else 0f
                                )
                            )
                        } else {
                            clip
                        }
                    }
                )
            }
        }
        return project.copy(tracks = updatedTracks, updatedAt = System.currentTimeMillis()) to reframedCount
    }

    private fun resolvePrimaryVideoTrack(project: EditorProject, preferredTrackId: String?) =
        preferredTrackId?.let { id -> project.tracks.firstOrNull { it.id == id && it.clips.isNotEmpty() } }
            ?: project.tracks.firstOrNull { it.type == TrackType.VIDEO && it.clips.isNotEmpty() }

    private fun recalculateDuration(project: EditorProject): EditorProject {
        val maxClipEndUs = project.tracks.flatMap { it.clips }
            .maxOfOrNull { it.timelineStartUs + TimelineEngine.clipDurationUs(it) } ?: 0L
        return project.copy(durationUs = maxClipEndUs)
    }
}
