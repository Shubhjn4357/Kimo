package com.kimo.core.timeline

import com.kimo.core.model.EasingSpec
import com.kimo.core.model.EasingType
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.EditorTrack
import com.kimo.core.model.Keyframe
import com.kimo.core.model.KeyframeProperty
import com.kimo.core.model.MediaType
import com.kimo.core.model.TrackType
import com.kimo.core.model.TransformSpec
import java.util.UUID
import kotlin.math.abs

data class EditHistoryEntry(
    val index: Int,
    val label: String,
    val timestampMs: Long,
    val snapshot: EditorProject
)

class TimelineCommandStack(private val maxDepth: Int = 60) {
    private data class HistoryRecord(
        val snapshot: EditorProject,
        val label: String,
        val timestampMs: Long
    )

    private val undoStack = ArrayDeque<HistoryRecord>()
    private val redoStack = ArrayDeque<HistoryRecord>()

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    @JvmOverloads
    fun pushBeforeEdit(snapshot: EditorProject, label: String = "Edit") {
        if (undoStack.lastOrNull()?.snapshot == snapshot) return
        undoStack.addLast(
            HistoryRecord(
                snapshot = snapshot,
                label = label.ifBlank { "Edit" },
                timestampMs = System.currentTimeMillis()
            )
        )
        while (undoStack.size > maxDepth) {
            undoStack.removeFirst()
        }
        redoStack.clear()
    }

    fun historyEntries(): List<EditHistoryEntry> =
        undoStack.mapIndexed { index, record ->
            EditHistoryEntry(
                index = index,
                label = record.label,
                timestampMs = record.timestampMs,
                snapshot = record.snapshot
            )
        }

    fun jumpToHistoryIndex(index: Int, current: EditorProject): EditorProject? {
        if (index < 0 || index >= undoStack.size) return null
        var active = current
        var steps = undoStack.size - index
        while (steps > 0 && undoStack.isNotEmpty()) {
            val popped = undoStack.removeLast()
            redoStack.addLast(
                HistoryRecord(
                    snapshot = active,
                    label = popped.label,
                    timestampMs = System.currentTimeMillis()
                )
            )
            active = popped.snapshot
            steps--
        }
        return active
    }

    fun undo(current: EditorProject): EditorProject? {
        if (undoStack.isEmpty()) return null
        val previous = undoStack.removeLast()
        redoStack.addLast(
            HistoryRecord(
                snapshot = current,
                label = previous.label,
                timestampMs = System.currentTimeMillis()
            )
        )
        return previous.snapshot
    }

    fun redo(current: EditorProject): EditorProject? {
        if (redoStack.isEmpty()) return null
        val next = redoStack.removeLast()
        undoStack.addLast(
            HistoryRecord(
                snapshot = current,
                label = next.label,
                timestampMs = System.currentTimeMillis()
            )
        )
        return next.snapshot
    }

    fun clear() {
        undoStack.clear()
        redoStack.clear()
    }
}

data class SnapResult(
    val snappedTimeUs: Long,
    val didSnap: Boolean
)

data class CanvasSnapResult(
    val transform: TransformSpec,
    val snappedHorizontalCenter: Boolean,
    val snappedVerticalCenter: Boolean
)

object TimelineEngine {
    const val MIN_CLIP_DURATION_US = 250_000L
    const val SNAP_THRESHOLD_US = 180_000L
    const val CANVAS_CENTER_SNAP_THRESHOLD = 0.035f
    const val AUTO_NEW_LANE_BELOW_TRACK_ID = "__AUTO_NEW_LANE_BELOW__"

    fun clipDurationUs(clip: EditorClip): Long {
        val raw = (clip.sourceEndUs - clip.sourceStartUs).coerceAtLeast(MIN_CLIP_DURATION_US)
        return (raw / clip.speed.coerceAtLeast(0.1f)).toLong()
    }

    fun computeProjectDurationUs(project: EditorProject): Long {
        return project.tracks
            .flatMap { it.clips }
            .maxOfOrNull { it.timelineStartUs + clipDurationUs(it) }
            ?: 0L
    }

    fun snapTimeUs(
        candidateUs: Long,
        project: EditorProject,
        excludeClipId: String?,
        playheadUs: Long,
        snapEnabled: Boolean
    ): SnapResult {
        val clamped = candidateUs.coerceAtLeast(0L)
        if (!snapEnabled) return SnapResult(clamped, false)

        val snapTargets = buildList {
            add(0L)
            add(playheadUs.coerceAtLeast(0L))
            project.tracks.forEach { track ->
                track.clips.forEach { clip ->
                    if (clip.id != excludeClipId) {
                        val startUs = clip.timelineStartUs.coerceAtLeast(0L)
                        val durUs = clipDurationUs(clip)
                        add(startUs)
                        add(startUs + durUs)
                        clip.beatMarkersUs.forEach { beatOffsetUs ->
                            if (beatOffsetUs in 0L..durUs) {
                                add(startUs + beatOffsetUs)
                            }
                        }
                    }
                }
            }
            project.markers.forEach { marker ->
                add(marker.timeUs.coerceAtLeast(0L))
            }
            project.effectiveDepthTypographyItems().forEach { dt ->
                if (dt.enabled) {
                    if (dt.startUs >= 0L) add(dt.startUs)
                    if (dt.endUs > dt.startUs) add(dt.endUs)
                }
            }
            project.visualElements.forEach { el ->
                val startUs = (el.startTimeMs * 1_000L).coerceAtLeast(0L)
                val endUs = startUs + (el.durationMs.coerceAtLeast(100L) * 1_000L)
                add(startUs)
                add(endUs)
            }
        }

        val nearest = snapTargets.minByOrNull { abs(it - clamped) } ?: return SnapResult(clamped, false)
        return if (abs(nearest - clamped) <= SNAP_THRESHOLD_US) {
            SnapResult(nearest.coerceAtLeast(0L), didSnap = true)
        } else {
            SnapResult(clamped, didSnap = false)
        }
    }

    fun moveClip(
        project: EditorProject,
        trackId: String,
        clipId: String,
        newTimelineStartUs: Long,
        playheadUs: Long,
        snapEnabled: Boolean
    ): Pair<EditorProject, Boolean> {
        val track = project.tracks.firstOrNull { it.id == trackId } ?: return project to false
        if (track.locked) return project to false

        val snap = snapTimeUs(
            candidateUs = newTimelineStartUs,
            project = project,
            excludeClipId = clipId,
            playheadUs = playheadUs,
            snapEnabled = snapEnabled
        )

        val movingClip = track.clips.firstOrNull { it.id == clipId }
        val deltaApplied = movingClip?.let { snap.snappedTimeUs - it.timelineStartUs } ?: 0L
        val parentVideoClip = movingClip?.sourceVideoClipId?.let { vidId ->
            project.tracks.flatMap { it.clips }.firstOrNull { it.id == vidId }
        }

        val updatedTracks = project.tracks.map { t ->
            val withMovedTarget = if (t.id == trackId) {
                t.copy(
                    clips = t.clips.map { clip ->
                        if (clip.id == clipId) {
                            val updatedOffset = if (parentVideoClip != null && !clip.audioDetached) {
                                (snap.snappedTimeUs - parentVideoClip.timelineStartUs) / 1000L
                            } else {
                                clip.offsetMs
                            }
                            clip.copy(timelineStartUs = snap.snappedTimeUs, offsetMs = updatedOffset)
                        } else {
                            clip
                        }
                    }.sortedBy { it.timelineStartUs }
                )
            } else {
                t
            }
            if (movingClip != null && !movingClip.audioDetached && movingClip.linkedAudioClipId != null) {
                withMovedTarget.copy(
                    clips = withMovedTarget.clips.map { clip ->
                        if (clip.id == movingClip.linkedAudioClipId && !clip.audioDetached) {
                            clip.copy(timelineStartUs = (clip.timelineStartUs + deltaApplied).coerceAtLeast(0L))
                        } else {
                            clip
                        }
                    }.sortedBy { it.timelineStartUs }
                )
            } else {
                withMovedTarget
            }
        }
        val next = project.copy(tracks = updatedTracks)
        return next.copy(durationUs = computeProjectDurationUs(next)) to snap.didSnap
    }

    /**
     * Unified top-to-bottom visual hierarchy rank shared by Timeline rows, Interactive Canvas,
     * and Media3 Composition. Lower rank = closer to top of Timeline = rendered HIGHER on Canvas.
     */
    fun trackHierarchyPriority(type: TrackType): Int = when (type) {
        TrackType.ADJUSTMENT, TrackType.EFFECT -> 0
        TrackType.TEXT -> 1
        TrackType.STICKER, TrackType.GRAPHIC -> 2
        TrackType.OVERLAY, TrackType.IMAGE -> 3
        TrackType.VIDEO -> 4
        TrackType.SUBTITLE -> 5
        TrackType.VOICEOVER -> 6
        TrackType.AUDIO -> 7
        TrackType.MUSIC -> 8
        TrackType.SFX -> 9
    }

    /**
     * Deterministic top-to-bottom timeline row order (index 0 = topmost visual layer).
     * Within identical track types, preserves [tracks] list order so prepended layers stay on top.
     */
    fun sortTracksForTimelineHierarchy(tracks: List<EditorTrack>): List<EditorTrack> {
        return tracks.withIndex()
            .sortedWith(
                compareByDescending<IndexedValue<EditorTrack>> { it.value.zOrder ?: Int.MIN_VALUE }
                    .thenBy { trackHierarchyPriority(it.value.type) }
                    .thenBy { it.index }
            )
            .map { it.value }
    }

    /**
     * Deterministic bottom-to-top compositing order for Canvas rendering.
     * Exact reverse of timeline visual order: VIDEO (bottom) -> OVERLAY/IMAGE -> STICKER/GRAPHIC -> TEXT (top).
     */
    fun sortVisualTracksBottomToTop(tracks: List<EditorTrack>): List<EditorTrack> {
        return sortTracksForTimelineHierarchy(
            tracks.filter { it.visible && (it.type.isVisualTrack || it.type == TrackType.TEXT) }
        ).reversed()
    }

    /**
     * Checks whether placing a clip of [durationUs] at [startUs] overlaps any existing clip in [track].
     */
    fun hasTimeOverlap(
        track: EditorTrack,
        startUs: Long,
        durationUs: Long,
        excludeClipId: String? = null
    ): Boolean {
        val candidateEnd = startUs + durationUs.coerceAtLeast(MIN_CLIP_DURATION_US)
        return track.clips.any { existing ->
            if (existing.id == excludeClipId) return@any false
            val existEnd = existing.timelineStartUs + clipDurationUs(existing)
            startUs < existEnd - 40_000L && candidateEnd > existing.timelineStartUs + 40_000L
        }
    }

    /**
     * Moves a clip horizontally along its row OR vertically onto another compatible track row,
     * automatically stacking onto an upper layer if dropping onto an occupied visual slot so
     * overlaid assets NEVER hide behind another clip/video.
     */
    fun moveClipAcrossTracks(
        project: EditorProject,
        sourceTrackId: String,
        clipId: String,
        targetTrackId: String,
        newTimelineStartUs: Long,
        createNewStackAbove: Boolean = false,
        playheadUs: Long,
        snapEnabled: Boolean
    ): Triple<EditorProject, String, Boolean> {
        val sourceTrack = project.tracks.firstOrNull { it.id == sourceTrackId }
            ?: return Triple(project, sourceTrackId, false)
        if (sourceTrack.locked) return Triple(project, sourceTrackId, false)
        val clip = sourceTrack.clips.firstOrNull { it.id == clipId }
            ?: return Triple(project, sourceTrackId, false)

        val snap = snapTimeUs(
            candidateUs = newTimelineStartUs,
            project = project,
            excludeClipId = clipId,
            playheadUs = playheadUs,
            snapEnabled = snapEnabled
        )
        val movedDurationUs = clipDurationUs(clip)
        val movedClip = clip.copy(timelineStartUs = snap.snappedTimeUs)

        // Check if dropping onto same track or another track causes an overlap:
        // auto-stack onto a clean new layer so overlaid visuals & overlapping audio NEVER collide!
        val createNewLaneBelow = !createNewStackAbove && targetTrackId == AUTO_NEW_LANE_BELOW_TRACK_ID
        val requestedTarget = if (createNewLaneBelow) null else project.tracks.firstOrNull { it.id == targetTrackId }
        val shouldAutoStackOverlap = !createNewStackAbove &&
            !createNewLaneBelow &&
            requestedTarget != null &&
            !requestedTarget.locked &&
            (requestedTarget.type.isVisualTrack || requestedTarget.type == TrackType.TEXT || requestedTarget.type.isAudioTrack) &&
            targetTrackId != sourceTrackId &&
            hasTimeOverlap(requestedTarget, snap.snappedTimeUs, movedDurationUs, excludeClipId = clipId)

        if (!createNewStackAbove && !createNewLaneBelow && !shouldAutoStackOverlap && targetTrackId == sourceTrackId) {
            val (movedProject, didSnap) = moveClip(
                project = project,
                trackId = sourceTrackId,
                clipId = clipId,
                newTimelineStartUs = newTimelineStartUs,
                playheadUs = playheadUs,
                snapEnabled = snapEnabled
            )
            return Triple(movedProject, sourceTrackId, didSnap)
        }

        if (createNewStackAbove || createNewLaneBelow || shouldAutoStackOverlap) {
            val newType = when {
                requestedTarget?.type == TrackType.TEXT || sourceTrack.type == TrackType.TEXT -> TrackType.TEXT
                sourceTrack.type == TrackType.STICKER || sourceTrack.type == TrackType.GRAPHIC -> sourceTrack.type
                sourceTrack.type == TrackType.VIDEO || sourceTrack.type == TrackType.IMAGE || sourceTrack.type == TrackType.OVERLAY -> TrackType.OVERLAY
                sourceTrack.type.isAudioTrack -> requestedTarget?.type?.takeIf { it.isAudioTrack } ?: sourceTrack.type
                else -> sourceTrack.type
            }
            // If promoting from base VIDEO to an overlay layer above, scale nicely as PiP if still full 1.0x
            val stackedClip = if (
                (createNewStackAbove || shouldAutoStackOverlap) &&
                sourceTrack.type == TrackType.VIDEO &&
                newType == TrackType.OVERLAY &&
                abs(movedClip.transform.scaleX - 1f) < 0.02f &&
                abs(movedClip.transform.scaleY - 1f) < 0.02f
            ) {
                movedClip.copy(transform = movedClip.transform.copy(scaleX = 0.68f, scaleY = 0.68f))
            } else {
                movedClip
            }
            val existingSameFamily = project.tracks.count { it.type == newType }
            val newTrackId = "track_${newType.name.lowercase()}_${UUID.randomUUID().toString().take(6)}"
            val newTrackName = when (newType) {
                TrackType.OVERLAY -> "Overlay ${existingSameFamily + 1}"
                TrackType.TEXT -> "Text ${existingSameFamily + 1}"
                else -> "${newType.displayLabel} ${existingSameFamily + 1}"
            }
            val createdTrack = EditorTrack(
                id = newTrackId,
                name = newTrackName,
                type = newType,
                clips = listOf(stackedClip)
            )
            val stripped = project.tracks.map { t ->
                if (t.id == sourceTrackId) t.copy(clips = t.clips.filterNot { it.id == clipId }) else t
            }
            val ordered = if (createNewLaneBelow) stripped + listOf(createdTrack) else listOf(createdTrack) + stripped
            val nextTracks = pruneEmptyDynamicTracks(ordered)
            val next = project.copy(tracks = nextTracks)
            return Triple(next.copy(durationUs = computeProjectDurationUs(next)), newTrackId, snap.didSnap)
        }

        val targetTrack = requestedTarget ?: return Triple(project, sourceTrackId, false)
        if (targetTrack.locked || !areTrackTypesCompatible(sourceTrack.type, targetTrack.type)) {
            val (movedProject, didSnap) = moveClip(
                project = project,
                trackId = sourceTrackId,
                clipId = clipId,
                newTimelineStartUs = newTimelineStartUs,
                playheadUs = playheadUs,
                snapEnabled = snapEnabled
            )
            return Triple(movedProject, sourceTrackId, didSnap)
        }

        val updatedTracks = project.tracks.map { t ->
            when (t.id) {
                sourceTrackId -> t.copy(clips = t.clips.filterNot { it.id == clipId })
                targetTrackId -> t.copy(clips = (t.clips + movedClip).sortedBy { it.timelineStartUs })
                else -> t
            }
        }
        val pruned = pruneEmptyDynamicTracks(updatedTracks)
        val next = project.copy(tracks = pruned)
        return Triple(next.copy(durationUs = computeProjectDurationUs(next)), targetTrackId, snap.didSnap)
    }

    /**
     * Easy 1-tap layer arranging: moves a clip's track forward (higher in visual hierarchy / above)
     * or backward (lower in visual hierarchy / behind). Promotes a VIDEO clip onto a new OVERLAY layer
     * when bringing forward, or swaps track order among peer visual tracks.
     */
    fun shiftClipLayerOrder(
        project: EditorProject,
        trackId: String,
        clipId: String,
        bringForward: Boolean
    ): Pair<EditorProject, String> {
        val track = project.tracks.firstOrNull { it.id == trackId } ?: return project to trackId
        if (track.locked) return project to trackId
        val clip = track.clips.firstOrNull { it.id == clipId } ?: return project to trackId

        // Promoting a base VIDEO clip forward moves it cleanly onto a top OVERLAY layer
        if (bringForward && track.type == TrackType.VIDEO) {
            val (moved, newTrackId, _) = moveClipAcrossTracks(
                project = project,
                sourceTrackId = trackId,
                clipId = clipId,
                targetTrackId = trackId,
                newTimelineStartUs = clip.timelineStartUs,
                createNewStackAbove = true,
                playheadUs = clip.timelineStartUs,
                snapEnabled = false
            )
            return moved to newTrackId
        }

        // Reorder track within its visual hierarchy group
        val groupPriority = trackHierarchyPriority(track.type)
        val groupIndices = project.tracks.indices.filter { idx ->
            val t = project.tracks[idx]
            t.clips.isNotEmpty() && trackHierarchyPriority(t.type) == groupPriority
        }
        val posInGroup = groupIndices.indexOf(project.tracks.indexOfFirst { it.id == trackId })
        if (posInGroup < 0) return project to trackId

        val targetPosInGroup = if (bringForward) posInGroup - 1 else posInGroup + 1
        if (targetPosInGroup !in groupIndices.indices) return project to trackId

        val fromIdx = groupIndices[posInGroup]
        val toIdx = groupIndices[targetPosInGroup]
        val mutable = project.tracks.toMutableList()
        val movedTrack = mutable.removeAt(fromIdx)
        mutable.add(toIdx, movedTrack)
        return project.copy(tracks = mutable, updatedAt = System.currentTimeMillis()) to trackId
    }

    fun areTrackTypesCompatible(from: TrackType, to: TrackType): Boolean {
        val visual = setOf(TrackType.VIDEO, TrackType.IMAGE, TrackType.OVERLAY, TrackType.STICKER, TrackType.GRAPHIC)
        return when {
            from == to -> true
            from in visual && to in visual -> true
            from.isAudioTrack && to.isAudioTrack -> true
            from.isEffectOrAdjustmentTrack && to.isEffectOrAdjustmentTrack -> true
            else -> false
        }
    }

    fun addDynamicStackLayer(
        project: EditorProject,
        type: TrackType,
        customName: String? = null
    ): Pair<EditorProject, String> {
        val existingCount = project.tracks.count { it.type == type }
        val newTrackId = "track_${type.name.lowercase()}_${UUID.randomUUID().toString().take(6)}"
        val name = customName?.takeIf { it.isNotBlank() } ?: when (type) {
            TrackType.OVERLAY -> "Overlay ${existingCount + 1}"
            else -> "${type.displayLabel} ${existingCount + 1}"
        }
        val newTrack = EditorTrack(id = newTrackId, name = name, type = type, clips = emptyList())
        val updatedTracks = if (type.isOverlayVisualTrack || type == TrackType.TEXT || type.isEffectOrAdjustmentTrack) {
            listOf(newTrack) + project.tracks
        } else {
            project.tracks + newTrack
        }
        return project.copy(tracks = updatedTracks) to newTrackId
    }

    private fun pruneEmptyDynamicTracks(tracks: List<EditorTrack>): List<EditorTrack> {
        val builtInIds = setOf(
            "track_video",
            "track_overlay",
            "track_text",
            "track_subtitle",
            "track_audio",
            "track_voiceover"
        )
        return tracks.filter { it.clips.isNotEmpty() || it.id in builtInIds }
    }

    fun reorderClipInTrack(
        project: EditorProject,
        trackId: String,
        fromIndex: Int,
        toIndex: Int
    ): EditorProject {
        val track = project.tracks.firstOrNull { it.id == trackId } ?: return project
        if (track.locked) return project
        val sortedClips = track.clips.sortedBy { it.timelineStartUs }
        if (fromIndex !in sortedClips.indices || toIndex !in sortedClips.indices || fromIndex == toIndex) {
            return project
        }
        val reordered = sortedClips.toMutableList()
        val moved = reordered.removeAt(fromIndex)
        reordered.add(toIndex, moved)

        // Reflow sequentially preserving each clip's trimmed duration and syncing linked audio
        var cursorUs = 0L
        val linkedAudioStartMap = mutableMapOf<String, Long>()
        val reflowed = reordered.map { clip ->
            val dur = clipDurationUs(clip)
            val updated = clip.copy(timelineStartUs = cursorUs)
            if (!clip.audioDetached && clip.linkedAudioClipId != null) {
                linkedAudioStartMap[clip.linkedAudioClipId] = (cursorUs + clip.offsetMs * 1000L).coerceAtLeast(0L)
            }
            cursorUs += dur
            updated
        }

        val updatedTracks = project.tracks.map { t ->
            when {
                t.id == trackId -> t.copy(clips = reflowed)
                linkedAudioStartMap.isNotEmpty() -> t.copy(
                    clips = t.clips.map { c ->
                        val nextStart = linkedAudioStartMap[c.id]
                        if (nextStart != null && !c.audioDetached) c.copy(timelineStartUs = nextStart) else c
                    }.sortedBy { it.timelineStartUs }
                )
                else -> t
            }
        }
        val next = project.copy(tracks = updatedTracks)
        return next.copy(durationUs = computeProjectDurationUs(next))
    }

    @JvmOverloads
    fun trimClipStart(
        project: EditorProject,
        trackId: String,
        clipId: String,
        deltaUs: Long,
        playheadUs: Long,
        snapEnabled: Boolean,
        rippleGap: Boolean = false
    ): EditorProject {
        val track = project.tracks.firstOrNull { it.id == trackId } ?: return project
        if (track.locked) return project
        val assetMap = project.assets.associateBy { it.id }

        val targetClipBefore = track.clips.firstOrNull { it.id == clipId } ?: return project
        val prevClipEndBoundUs = if (!rippleGap) {
            track.clips
                .filter { it.id != clipId }
                .mapNotNull { c ->
                    val cEnd = c.timelineStartUs + clipDurationUs(c)
                    if (cEnd <= targetClipBefore.timelineStartUs + 1_000L) cEnd else null
                }
                .maxOrNull() ?: 0L
        } else 0L
        var syncedAudioTimelineStart: Long? = null
        var syncedAudioSourceStart: Long? = null
        var appliedTimelineShiftUs = 0L

        val trimmedTrackClips = track.clips.map { clip ->
            if (clip.id != clipId) {
                clip
            } else {
                val speed = clip.speed.coerceAtLeast(0.1f)
                val isImageOrText = assetMap[clip.assetId]?.mediaType == MediaType.IMAGE || clip.assetId.startsWith("text_")
                val endTimeline = clip.timelineStartUs + clipDurationUs(clip)
                val minAllowedStartUs = if (rippleGap) 0L else prevClipEndBoundUs.coerceAtMost(
                    (endTimeline - MIN_CLIP_DURATION_US).coerceAtLeast(0L)
                )
                val desiredTimelineStart = (clip.timelineStartUs + deltaUs).coerceAtLeast(minAllowedStartUs)
                val snappedStart = snapTimeUs(
                    candidateUs = desiredTimelineStart,
                    project = project,
                    excludeClipId = clipId,
                    playheadUs = playheadUs,
                    snapEnabled = snapEnabled
                ).snappedTimeUs.coerceAtLeast(minAllowedStartUs)
                val actualDelta = snappedStart - clip.timelineStartUs

                if (isImageOrText) {
                    val clampedStart = snappedStart.coerceIn(
                        minAllowedStartUs,
                        (endTimeline - MIN_CLIP_DURATION_US).coerceAtLeast(minAllowedStartUs)
                    )
                    val newDur = (endTimeline - clampedStart).coerceAtLeast(MIN_CLIP_DURATION_US)
                    val newSourceEnd = (newDur * speed).toLong().coerceAtLeast(MIN_CLIP_DURATION_US)
                    appliedTimelineShiftUs = clampedStart - clip.timelineStartUs
                    val shiftedKeyframes = if (appliedTimelineShiftUs != 0L && clip.keyframes.isNotEmpty()) {
                        clip.keyframes.mapNotNull { kf ->
                            val nextOffset = kf.timeOffsetUs - appliedTimelineShiftUs
                            if (nextOffset >= 0L) kf.copy(timeOffsetUs = nextOffset) else null
                        }
                    } else clip.keyframes
                    val shiftedBeats = if (appliedTimelineShiftUs != 0L && clip.beatMarkersUs.isNotEmpty()) {
                        clip.beatMarkersUs.mapNotNull { b ->
                            val nextBeat = b - appliedTimelineShiftUs
                            if (nextBeat >= 0L) nextBeat else null
                        }.distinct().sorted()
                    } else clip.beatMarkersUs
                    clip.copy(
                        timelineStartUs = if (rippleGap && appliedTimelineShiftUs > 0L) clip.timelineStartUs else clampedStart,
                        sourceStartUs = 0L,
                        sourceEndUs = newSourceEnd,
                        keyframes = shiftedKeyframes,
                        beatMarkersUs = shiftedBeats
                    )
                } else {
                    val minSourceSpan = (MIN_CLIP_DURATION_US * speed).toLong().coerceAtLeast(1L)
                    val maxSourceStart = (clip.sourceEndUs - minSourceSpan).coerceAtLeast(0L)
                    val minSourceDelta = ((minAllowedStartUs - clip.timelineStartUs) * speed).toLong()
                    val minSourceStart = if (rippleGap) 0L else (clip.sourceStartUs + minSourceDelta).coerceIn(0L, maxSourceStart)
                    val desiredSourceDelta = (actualDelta * speed).toLong()
                    val newSourceStart = (clip.sourceStartUs + desiredSourceDelta).coerceIn(minSourceStart, maxSourceStart)
                    val appliedSourceDelta = newSourceStart - clip.sourceStartUs
                    appliedTimelineShiftUs = (appliedSourceDelta / speed).toLong()
                    val finalTlStart = if (rippleGap && appliedTimelineShiftUs > 0L) {
                        clip.timelineStartUs
                    } else {
                        (clip.timelineStartUs + appliedTimelineShiftUs).coerceAtLeast(minAllowedStartUs)
                    }
                    syncedAudioTimelineStart = (finalTlStart + clip.offsetMs * 1000L).coerceAtLeast(0L)
                    syncedAudioSourceStart = newSourceStart
                    val shiftedKeyframes = if (appliedTimelineShiftUs != 0L && clip.keyframes.isNotEmpty()) {
                        clip.keyframes.mapNotNull { kf ->
                            val nextOffset = kf.timeOffsetUs - appliedTimelineShiftUs
                            if (nextOffset >= 0L) kf.copy(timeOffsetUs = nextOffset) else null
                        }
                    } else clip.keyframes
                    val shiftedBeats = if (appliedTimelineShiftUs != 0L && clip.beatMarkersUs.isNotEmpty()) {
                        clip.beatMarkersUs.mapNotNull { b ->
                            val nextBeat = b - appliedTimelineShiftUs
                            if (nextBeat >= 0L) nextBeat else null
                        }.distinct().sorted()
                    } else clip.beatMarkersUs
                    clip.copy(
                        timelineStartUs = finalTlStart,
                        sourceStartUs = newSourceStart,
                        keyframes = shiftedKeyframes,
                        beatMarkersUs = shiftedBeats
                    )
                }
            }
        }

        val rippleShiftUs = if (rippleGap && appliedTimelineShiftUs > 0L) -appliedTimelineShiftUs else 0L
        val shiftedClipStarts = mutableMapOf<String, Long>()
        val finalPrimaryClips = if (rippleShiftUs != 0L) {
            trimmedTrackClips.map { c ->
                if (c.id != clipId && c.timelineStartUs > targetClipBefore.timelineStartUs) {
                    val nextStart = (c.timelineStartUs + rippleShiftUs).coerceAtLeast(targetClipBefore.timelineStartUs)
                    if (!c.audioDetached && c.linkedAudioClipId != null) {
                        shiftedClipStarts[c.linkedAudioClipId] = (nextStart + c.offsetMs * 1000L).coerceAtLeast(0L)
                    }
                    c.copy(timelineStartUs = nextStart)
                } else {
                    c
                }
            }.sortedBy { it.timelineStartUs }
        } else {
            trimmedTrackClips
        }

        val updatedPrimaryTracks = project.tracks.map { t ->
            if (t.id == trackId) t.copy(clips = finalPrimaryClips) else t
        }
        val needsAudioSync = (targetClipBefore.linkedAudioClipId != null &&
            !targetClipBefore.audioDetached &&
            syncedAudioTimelineStart != null &&
            syncedAudioSourceStart != null) || shiftedClipStarts.isNotEmpty()
        val syncedTracks = if (needsAudioSync) {
            updatedPrimaryTracks.map { t ->
                t.copy(
                    clips = t.clips.map { clip ->
                        when {
                            clip.id == targetClipBefore.linkedAudioClipId &&
                                !targetClipBefore.audioDetached &&
                                !clip.audioDetached &&
                                syncedAudioTimelineStart != null &&
                                syncedAudioSourceStart != null -> {
                                val audioShiftUs = ((syncedAudioSourceStart - clip.sourceStartUs) / clip.speed.coerceAtLeast(0.1f)).toLong()
                                val shiftedAudioKfs = if (audioShiftUs != 0L && clip.keyframes.isNotEmpty()) {
                                    clip.keyframes.mapNotNull { kf ->
                                        val nextOffset = kf.timeOffsetUs - audioShiftUs
                                        if (nextOffset >= 0L) kf.copy(timeOffsetUs = nextOffset) else null
                                    }
                                } else clip.keyframes
                                val shiftedAudioBeats = if (audioShiftUs != 0L && clip.beatMarkersUs.isNotEmpty()) {
                                    clip.beatMarkersUs.mapNotNull { b ->
                                        val nextBeat = b - audioShiftUs
                                        if (nextBeat >= 0L) nextBeat else null
                                    }.distinct().sorted()
                                } else clip.beatMarkersUs
                                clip.copy(
                                    timelineStartUs = syncedAudioTimelineStart,
                                    sourceStartUs = syncedAudioSourceStart,
                                    keyframes = shiftedAudioKfs,
                                    beatMarkersUs = shiftedAudioBeats
                                )
                            }
                            clip.id in shiftedClipStarts && !clip.audioDetached -> {
                                clip.copy(timelineStartUs = shiftedClipStarts.getValue(clip.id))
                            }
                            else -> clip
                        }
                    }.sortedBy { it.timelineStartUs }
                )
            }
        } else {
            updatedPrimaryTracks
        }
        val next = project.copy(tracks = syncedTracks)
        return next.copy(durationUs = computeProjectDurationUs(next))
    }

    @JvmOverloads
    fun trimClipEnd(
        project: EditorProject,
        trackId: String,
        clipId: String,
        deltaUs: Long,
        playheadUs: Long,
        snapEnabled: Boolean,
        rippleGap: Boolean = false
    ): EditorProject {
        val track = project.tracks.firstOrNull { it.id == trackId } ?: return project
        if (track.locked) return project
        val assetMap = project.assets.associateBy { it.id }
        val targetClipBefore = track.clips.firstOrNull { it.id == clipId } ?: return project
        val oldDurUs = clipDurationUs(targetClipBefore)
        val oldEndTimelineUs = targetClipBefore.timelineStartUs + oldDurUs
        val nextClipStartBoundUs = if (!rippleGap) {
            track.clips
                .filter { it.id != clipId }
                .mapNotNull { c ->
                    if (c.timelineStartUs >= oldEndTimelineUs - 1_000L) c.timelineStartUs else null
                }
                .minOrNull() ?: Long.MAX_VALUE
        } else Long.MAX_VALUE
        var syncedAudioSourceEnd: Long? = null
        var rippleEndDeltaUs = 0L

        val trimmedTrackClips = track.clips.map { clip ->
            if (clip.id != clipId) {
                clip
            } else {
                val speed = clip.speed.coerceAtLeast(0.1f)
                val asset = assetMap[clip.assetId]
                val currentEndTimeline = clip.timelineStartUs + clipDurationUs(clip)
                val maxAllowedEndUs = if (rippleGap || nextClipStartBoundUs == Long.MAX_VALUE) {
                    Long.MAX_VALUE
                } else {
                    maxOf(clip.timelineStartUs + MIN_CLIP_DURATION_US, nextClipStartBoundUs)
                }
                val snappedEnd = snapTimeUs(
                    candidateUs = (currentEndTimeline + deltaUs).coerceAtMost(maxAllowedEndUs),
                    project = project,
                    excludeClipId = clipId,
                    playheadUs = playheadUs,
                    snapEnabled = snapEnabled
                ).snappedTimeUs.coerceAtMost(maxAllowedEndUs)
                val newDur = (snappedEnd - clip.timelineStartUs).coerceAtLeast(MIN_CLIP_DURATION_US)
                val compoundSpecDur = clip.compoundSpecId?.let { cmpId ->
                    project.compoundClips.firstOrNull { it.id == cmpId }?.durationUs
                }
                val maxAssetEnd = when {
                    compoundSpecDur != null -> compoundSpecDur.coerceAtLeast(MIN_CLIP_DURATION_US)
                    asset?.mediaType == MediaType.VIDEO || asset?.mediaType == MediaType.AUDIO ->
                        asset.durationUs ?: Long.MAX_VALUE
                    else -> 60_000_000L
                }
                val neighborMaxSourceEnd = if (maxAllowedEndUs == Long.MAX_VALUE) {
                    Long.MAX_VALUE
                } else {
                    val maxSpan = ((maxAllowedEndUs - clip.timelineStartUs) * speed).toLong().coerceAtLeast(1L)
                    (clip.sourceStartUs + maxSpan)
                }
                val maxEnd = minOf(maxAssetEnd, neighborMaxSourceEnd)
                val minSourceSpan = (MIN_CLIP_DURATION_US * speed).toLong().coerceAtLeast(1L)
                val desiredSourceSpan = (newDur * speed).toLong()
                val newSourceEnd = (clip.sourceStartUs + desiredSourceSpan).coerceIn(
                    (clip.sourceStartUs + minSourceSpan).coerceAtMost(maxEnd),
                    maxEnd
                )
                val updatedClip = clip.copy(sourceEndUs = newSourceEnd)
                syncedAudioSourceEnd = newSourceEnd
                rippleEndDeltaUs = clipDurationUs(updatedClip) - oldDurUs
                updatedClip
            }
        }

        val shiftedClipStarts = mutableMapOf<String, Long>()
        val finalPrimaryClips = if (rippleGap && rippleEndDeltaUs != 0L) {
            trimmedTrackClips.map { c ->
                if (c.id != clipId && c.timelineStartUs >= oldEndTimelineUs - 40_000L) {
                    val nextStart = (c.timelineStartUs + rippleEndDeltaUs).coerceAtLeast(0L)
                    if (!c.audioDetached && c.linkedAudioClipId != null) {
                        shiftedClipStarts[c.linkedAudioClipId] = (nextStart + c.offsetMs * 1000L).coerceAtLeast(0L)
                    }
                    c.copy(timelineStartUs = nextStart)
                } else {
                    c
                }
            }.sortedBy { it.timelineStartUs }
        } else {
            trimmedTrackClips
        }

        val updatedPrimaryTracks = project.tracks.map { t ->
            if (t.id == trackId) t.copy(clips = finalPrimaryClips) else t
        }
        val needsAudioSync = (targetClipBefore.linkedAudioClipId != null &&
            !targetClipBefore.audioDetached &&
            syncedAudioSourceEnd != null) || shiftedClipStarts.isNotEmpty()
        val syncedTracks = if (needsAudioSync) {
            updatedPrimaryTracks.map { t ->
                t.copy(
                    clips = t.clips.map { clip ->
                        when {
                            clip.id == targetClipBefore.linkedAudioClipId &&
                                !targetClipBefore.audioDetached &&
                                !clip.audioDetached &&
                                syncedAudioSourceEnd != null -> {
                                clip.copy(sourceEndUs = syncedAudioSourceEnd)
                            }
                            clip.id in shiftedClipStarts && !clip.audioDetached -> {
                                clip.copy(timelineStartUs = shiftedClipStarts.getValue(clip.id))
                            }
                            else -> clip
                        }
                    }.sortedBy { it.timelineStartUs }
                )
            }
        } else {
            updatedPrimaryTracks
        }
        val next = project.copy(tracks = syncedTracks)
        return next.copy(durationUs = computeProjectDurationUs(next))
    }

    fun splitClipAtPlayhead(
        project: EditorProject,
        trackId: String,
        clipId: String,
        playheadUs: Long
    ): EditorProject? {
        val track = project.tracks.firstOrNull { it.id == trackId } ?: return null
        if (track.locked) return null
        val clip = track.clips.firstOrNull { it.id == clipId } ?: return null

        val clipDur = clipDurationUs(clip)
        val clipEnd = clip.timelineStartUs + clipDur
        val offsetUs = playheadUs - clip.timelineStartUs
        if (offsetUs < MIN_CLIP_DURATION_US || (clipEnd - playheadUs) < MIN_CLIP_DURATION_US) {
            return null
        }

        val splitSourceUs = clip.sourceStartUs + (offsetUs * clip.speed).toLong()
        val secondClipId = "clip_${UUID.randomUUID().toString().take(8)}"
        val linkedAudioId = if (!clip.audioDetached) clip.linkedAudioClipId else null
        val linkedAudioTrack = if (linkedAudioId != null) {
            project.tracks.firstOrNull { t -> !t.locked && t.clips.any { it.id == linkedAudioId } }
        } else {
            null
        }
        val linkedAudioClip = linkedAudioTrack?.clips?.firstOrNull { it.id == linkedAudioId }
        val canSplitLinkedAudio = if (linkedAudioClip != null) {
            val audioOffsetUs = playheadUs - linkedAudioClip.timelineStartUs
            val audioSplitSourceUs = linkedAudioClip.sourceStartUs + (audioOffsetUs * linkedAudioClip.speed).toLong()
            audioOffsetUs >= MIN_CLIP_DURATION_US &&
                (linkedAudioClip.sourceEndUs - audioSplitSourceUs) >= MIN_CLIP_DURATION_US
        } else {
            false
        }
        val secondLinkedAudioId = if (canSplitLinkedAudio) {
            "clip_${UUID.randomUUID().toString().take(8)}"
        } else {
            null
        }

        val firstHalf = clip.copy(
            sourceEndUs = splitSourceUs,
            keyframes = clip.keyframes.filter { it.timeOffsetUs in 0L..offsetUs },
            beatMarkersUs = clip.beatMarkersUs.filter { it in 0L..offsetUs }
        )
        val secondHalf = clip.copy(
            id = secondClipId,
            timelineStartUs = playheadUs,
            sourceStartUs = splitSourceUs,
            linkedAudioClipId = secondLinkedAudioId,
            audioDetached = if (linkedAudioId != null && !canSplitLinkedAudio) true else clip.audioDetached,
            keyframes = clip.keyframes.mapNotNull { kf ->
                val shifted = kf.timeOffsetUs - offsetUs
                if (shifted >= 0L) kf.copy(id = "kf_${UUID.randomUUID().toString().take(6)}", timeOffsetUs = shifted)
                else null
            },
            beatMarkersUs = clip.beatMarkersUs.mapNotNull { beatUs ->
                val shifted = beatUs - offsetUs
                if (shifted >= 0L) shifted else null
            }.distinct().sorted()
        )

        val updatedTracks = project.tracks.map { t ->
            if (t.id == trackId) {
                val nextClips = t.clips.flatMap { c ->
                    if (c.id == clipId) listOf(firstHalf, secondHalf) else listOf(c)
                }.sortedBy { it.timelineStartUs }
                t.copy(clips = nextClips)
            } else if (canSplitLinkedAudio && linkedAudioId != null && secondLinkedAudioId != null && t.id == linkedAudioTrack?.id) {
                val nextClips = t.clips.flatMap { audioClip ->
                    if (audioClip.id != linkedAudioId) {
                        listOf(audioClip)
                    } else {
                        val audioOffsetUs = playheadUs - audioClip.timelineStartUs
                        val audioSplitSourceUs = audioClip.sourceStartUs + (audioOffsetUs * audioClip.speed).toLong()
                        listOf(
                            audioClip.copy(
                                sourceEndUs = audioSplitSourceUs,
                                beatMarkersUs = audioClip.beatMarkersUs.filter { it in 0L..audioOffsetUs }
                            ),
                            audioClip.copy(
                                id = secondLinkedAudioId,
                                timelineStartUs = playheadUs,
                                sourceStartUs = audioSplitSourceUs,
                                sourceVideoClipId = secondClipId,
                                keyframes = emptyList(),
                                beatMarkersUs = audioClip.beatMarkersUs.mapNotNull { beatUs ->
                                    val shifted = beatUs - audioOffsetUs
                                    if (shifted >= 0L) shifted else null
                                }.distinct().sorted()
                            )
                        )
                    }
                }.sortedBy { it.timelineStartUs }
                t.copy(clips = nextClips)
            } else {
                t
            }
        }
        val next = project.copy(tracks = updatedTracks)
        return next.copy(durationUs = computeProjectDurationUs(next))
    }

    fun duplicateClip(
        project: EditorProject,
        trackId: String,
        clipId: String
    ): EditorProject? {
        val track = project.tracks.firstOrNull { it.id == trackId } ?: return null
        if (track.locked) return null
        val clip = track.clips.firstOrNull { it.id == clipId } ?: return null

        val dur = clipDurationUs(clip)
        val insertAtUs = clip.timelineStartUs + dur
        val clone = clip.copy(
            id = "clip_${UUID.randomUUID().toString().take(8)}",
            label = if (clip.label.isBlank()) "Copy" else "${clip.label} Copy",
            timelineStartUs = insertAtUs,
            sourceVideoClipId = null,
            linkedAudioClipId = null,
            keyframes = clip.keyframes.map { it.copy(id = "kf_${UUID.randomUUID().toString().take(6)}") },
            effects = clip.effects.map { it.copy(id = "eff_${UUID.randomUUID().toString().take(6)}") }
        )

        val updatedTracks = project.tracks.map { t ->
            if (t.id != trackId) t
            else {
                val shifted = t.clips.map { existing ->
                    if (existing.timelineStartUs >= insertAtUs) {
                        existing.copy(timelineStartUs = existing.timelineStartUs + dur)
                    } else {
                        existing
                    }
                }
                t.copy(clips = (shifted + clone).sortedBy { it.timelineStartUs })
            }
        }
        val next = project.copy(tracks = updatedTracks)
        return next.copy(durationUs = computeProjectDurationUs(next))
    }

    @JvmOverloads
    fun deleteClip(
        project: EditorProject,
        trackId: String,
        clipId: String,
        rippleGap: Boolean = false
    ): EditorProject {
        val track = project.tracks.firstOrNull { it.id == trackId } ?: return project
        if (track.locked) return project
        val deletedClip = track.clips.firstOrNull { it.id == clipId } ?: return project
        val deletedDurUs = clipDurationUs(deletedClip)
        val deletedStartUs = deletedClip.timelineStartUs
        val linkedAudioToDelete = if (!deletedClip.audioDetached) deletedClip.linkedAudioClipId else null
        val parentVideoToDetach = deletedClip.sourceVideoClipId

        val shiftedLinkedAudioStarts = mutableMapOf<String, Long>()
        val updatedPrimaryTracks = project.tracks.map { t ->
            val filtered = t.clips.mapNotNull { c ->
                when {
                    t.id == trackId && c.id == clipId -> null
                    linkedAudioToDelete != null && c.id == linkedAudioToDelete -> null
                    parentVideoToDetach != null && c.id == parentVideoToDetach ->
                        c.copy(linkedAudioClipId = null, audioDetached = true)
                    else -> c
                }
            }
            val finalClips = if (rippleGap && t.id == trackId && deletedDurUs > 0L) {
                filtered.map { c ->
                    if (c.timelineStartUs > deletedStartUs) {
                        val nextStart = (c.timelineStartUs - deletedDurUs).coerceAtLeast(deletedStartUs)
                        if (!c.audioDetached && c.linkedAudioClipId != null) {
                            shiftedLinkedAudioStarts[c.linkedAudioClipId] = (nextStart + c.offsetMs * 1000L).coerceAtLeast(0L)
                        }
                        c.copy(timelineStartUs = nextStart)
                    } else {
                        c
                    }
                }.sortedBy { it.timelineStartUs }
            } else {
                filtered
            }
            t.copy(clips = finalClips)
        }
        val updatedTracks = if (shiftedLinkedAudioStarts.isNotEmpty()) {
            updatedPrimaryTracks.map { t ->
                t.copy(
                    clips = t.clips.map { c ->
                        val nextStart = shiftedLinkedAudioStarts[c.id]
                        if (nextStart != null && !c.audioDetached) {
                            c.copy(timelineStartUs = nextStart)
                        } else {
                            c
                        }
                    }.sortedBy { it.timelineStartUs }
                )
            }
        } else {
            updatedPrimaryTracks
        }
        val next = project.copy(tracks = pruneEmptyDynamicTracks(updatedTracks))
        return next.copy(durationUs = computeProjectDurationUs(next))
    }

    fun updateClipLabel(
        project: EditorProject,
        trackId: String,
        clipId: String,
        newLabel: String
    ): EditorProject {
        val track = project.tracks.firstOrNull { it.id == trackId } ?: return project
        if (track.locked) return project
        val clean = newLabel.trim().ifBlank { return project }
        val updatedTracks = project.tracks.map { t ->
            if (t.id != trackId) t
            else t.copy(clips = t.clips.map { c -> if (c.id == clipId) c.copy(label = clean) else c })
        }
        return project.copy(tracks = updatedTracks)
    }

    fun updateClipSpeed(
        project: EditorProject,
        trackId: String,
        clipId: String,
        newSpeed: Float
    ): EditorProject {
        val track = project.tracks.firstOrNull { it.id == trackId } ?: return project
        if (track.locked) return project
        val targetClip = track.clips.firstOrNull { it.id == clipId }
        val linkedAudioId = if (targetClip != null && !targetClip.audioDetached) targetClip.linkedAudioClipId else null
        val clamped = newSpeed.coerceIn(0.25f, 4.0f)
        val updatedTracks = project.tracks.map { t ->
            t.copy(
                clips = t.clips.map { c ->
                    if ((t.id == trackId && c.id == clipId) || (linkedAudioId != null && c.id == linkedAudioId)) {
                        c.copy(speed = clamped)
                    } else {
                        c
                    }
                }
            )
        }
        val next = project.copy(tracks = updatedTracks)
        return next.copy(durationUs = computeProjectDurationUs(next))
    }

    fun addTextOverlayClip(
        project: EditorProject,
        text: String,
        startUs: Long,
        durationUs: Long = 3_500_000L,
        style: com.kimo.core.model.TextOverlayStyleSpec = com.kimo.core.model.TextOverlayStyleSpec()
    ): Pair<EditorProject, String> {
        val cleanText = text.trim().ifBlank { "Kimo Title" }
        val newClipId = "clip_${UUID.randomUUID().toString().take(8)}"
        val textClip = EditorClip(
            id = newClipId,
            assetId = "text_$newClipId",
            label = cleanText,
            timelineStartUs = startUs.coerceAtLeast(0L),
            sourceStartUs = 0L,
            sourceEndUs = durationUs.coerceAtLeast(MIN_CLIP_DURATION_US),
            transform = TransformSpec(),
            textStyle = style
        )
        val existingTextTrack = project.tracks.firstOrNull { it.type == TrackType.TEXT && !it.locked }
        val updatedTracks = if (existingTextTrack != null) {
            project.tracks.map { t ->
                if (t.id == existingTextTrack.id) {
                    t.copy(
                        visible = true,
                        clips = (t.clips + textClip).sortedBy { it.timelineStartUs }
                    )
                } else {
                    t
                }
            }
        } else {
            val newTextTrack = EditorTrack(
                id = "track_text_${UUID.randomUUID().toString().take(6)}",
                name = "Text",
                type = TrackType.TEXT,
                clips = listOf(textClip),
                visible = true
            )
            // Place text track above base video/overlay tracks so it renders prominently on canvas
            listOf(newTextTrack) + project.tracks
        }
        val next = project.copy(tracks = updatedTracks)
        return next.copy(durationUs = computeProjectDurationUs(next)) to newClipId
    }

    fun updateClipTextStyle(
        project: EditorProject,
        trackId: String,
        clipId: String,
        style: com.kimo.core.model.TextOverlayStyleSpec
    ): EditorProject {
        val track = project.tracks.firstOrNull { it.id == trackId } ?: return project
        if (track.locked) return project
        val updatedTracks = project.tracks.map { t ->
            if (t.id != trackId) t
            else t.copy(
                clips = t.clips.map { c ->
                    if (c.id == clipId) c.copy(textStyle = style) else c
                }
            )
        }
        return project.copy(tracks = updatedTracks)
    }

    fun updateClipTransitions(
        project: EditorProject,
        trackId: String,
        clipId: String,
        inTransition: com.kimo.core.model.ClipTransitionSpec,
        outTransition: com.kimo.core.model.ClipTransitionSpec
    ): EditorProject {
        val track = project.tracks.firstOrNull { it.id == trackId } ?: return project
        if (track.locked) return project
        val updatedTracks = project.tracks.map { t ->
            if (t.id != trackId) t
            else t.copy(
                clips = t.clips.map { c ->
                    if (c.id == clipId) c.copy(inTransition = inTransition, outTransition = outTransition) else c
                }
            )
        }
        return project.copy(tracks = updatedTracks)
    }

    fun extractAudioAsStandaloneClip(
        project: EditorProject,
        videoTrackId: String,
        videoClipId: String,
        extractedAudioAsset: com.kimo.core.model.MediaAsset,
        waveformCacheKey: String
    ): Pair<EditorProject, Pair<String, String>?> {
        val videoTrack = project.tracks.firstOrNull { it.id == videoTrackId } ?: return project to null
        val videoClip = videoTrack.clips.firstOrNull { it.id == videoClipId } ?: return project to null
        if (videoTrack.locked) return project to null

        // If a linked audio clip already exists on an audio track, detach it and mute the source video clip
        val existingLinkedId = videoClip.linkedAudioClipId
        if (existingLinkedId != null) {
            val linkedTrack = project.tracks.firstOrNull { t -> t.clips.any { it.id == existingLinkedId } }
            if (linkedTrack != null) {
                val updatedTracks = project.tracks.map { t ->
                    t.copy(
                        clips = t.clips.map { c ->
                            when (c.id) {
                                videoClipId -> c.copy(
                                    linkedAudioClipId = null,
                                    audioDetached = true,
                                    audioEnhancement = c.audioEnhancement.copy(muted = true)
                                )
                                existingLinkedId -> c.copy(
                                    sourceVideoClipId = null,
                                    audioDetached = true,
                                    waveformCacheKey = c.waveformCacheKey ?: waveformCacheKey
                                )
                                else -> c
                            }
                        }
                    )
                }
                val next = project.copy(tracks = updatedTracks)
                return next.copy(durationUs = computeProjectDurationUs(next)) to (linkedTrack.id to existingLinkedId)
            }
        }

        val mergedAssets = (project.assets + extractedAudioAsset).distinctBy { it.id }
        val newAudioClipId = "clip_ext_${UUID.randomUUID().toString().take(8)}"
        val audioClip = EditorClip(
            id = newAudioClipId,
            assetId = extractedAudioAsset.id,
            label = "${videoClip.label.ifBlank { "Video" }} Audio",
            timelineStartUs = videoClip.timelineStartUs,
            sourceStartUs = videoClip.sourceStartUs,
            sourceEndUs = videoClip.sourceEndUs,
            speed = videoClip.speed,
            audioEnhancement = videoClip.audioEnhancement.copy(muted = false),
            sourceVideoClipId = null,
            audioDetached = true,
            offsetMs = 0L,
            waveformCacheKey = waveformCacheKey
        )

        var targetAudioTrackId: String? = null
        val updatedTracks = project.tracks.map { t ->
            when {
                t.id == videoTrackId -> t.copy(
                    clips = t.clips.map { c ->
                        if (c.id == videoClipId) {
                            c.copy(
                                linkedAudioClipId = null,
                                audioDetached = true,
                                audioEnhancement = c.audioEnhancement.copy(muted = true),
                                waveformCacheKey = waveformCacheKey
                            )
                        } else c
                    }
                )
                targetAudioTrackId == null && t.type == TrackType.AUDIO && !t.locked -> {
                    targetAudioTrackId = t.id
                    t.copy(clips = (t.clips + audioClip).sortedBy { it.timelineStartUs })
                }
                else -> t
            }
        }.let { list ->
            if (targetAudioTrackId != null) {
                list
            } else {
                val createdTrackId = "track_audio_${UUID.randomUUID().toString().take(6)}"
                targetAudioTrackId = createdTrackId
                list + EditorTrack(
                    id = createdTrackId,
                    name = "Extracted Audio",
                    type = TrackType.AUDIO,
                    clips = listOf(audioClip)
                )
            }
        }
        val next = project.copy(assets = mergedAssets, tracks = updatedTracks)
        val resolvedTrackId = targetAudioTrackId ?: return project to null
        return next.copy(durationUs = computeProjectDurationUs(next)) to (resolvedTrackId to newAudioClipId)
    }

    fun toggleTrackLock(project: EditorProject, trackId: String): EditorProject {
        return project.copy(
            tracks = project.tracks.map { t ->
                if (t.id == trackId) t.copy(locked = !t.locked) else t
            }
        )
    }

    /**
     * Moves a track one slot up (toward front/top of timeline stack) or down while preserving
     * valid timeline ordering for any untouched tracks.
     */
    fun reorderTrackLayer(project: EditorProject, trackId: String, moveUp: Boolean): EditorProject {
        val visibleOrdered = sortTracksForTimelineHierarchy(
            project.tracks.filter {
                it.clips.isNotEmpty() || it.type == TrackType.VIDEO || it.type == TrackType.AUDIO
            }
        ).toMutableList()
        val idx = visibleOrdered.indexOfFirst { it.id == trackId }
        if (idx < 0) return project
        val targetIdx = if (moveUp) idx - 1 else idx + 1
        if (targetIdx !in visibleOrdered.indices) return project

        val moving = visibleOrdered.removeAt(idx)
        visibleOrdered.add(targetIdx, moving)

        // Assign descending zOrder values matching the new visual stack order (top = highest zOrder)
        val newZById = visibleOrdered.mapIndexed { i, track ->
            track.id to (visibleOrdered.size - i)
        }.toMap()
        val updatedTracks = project.tracks.map { t ->
            val newZ = newZById[t.id]
            if (newZ != null) t.copy(zOrder = newZ) else t
        }
        return project.copy(tracks = updatedTracks)
    }

    fun updateClipTransform(
        project: EditorProject,
        trackId: String,
        clipId: String,
        transform: TransformSpec
    ): EditorProject {
        val track = project.tracks.firstOrNull { it.id == trackId } ?: return project
        if (track.locked) return project
        val updatedTracks = project.tracks.map { t ->
            if (t.id != trackId) t
            else t.copy(
                clips = t.clips.map { c ->
                    if (c.id != clipId) c
                    else {
                        val dx = transform.translateX - c.transform.translateX
                        val dy = transform.translateY - c.transform.translateY
                        val shiftedKeyframes = if (c.keyframes.isNotEmpty() && (abs(dx) > 0.0001f || abs(dy) > 0.0001f)) {
                            c.keyframes.map { kf ->
                                when (kf.property) {
                                    com.kimo.core.model.KeyframeProperty.TRANSLATE_X ->
                                        kf.copy(value = (kf.value + dx).coerceIn(-0.95f, 0.95f))
                                    com.kimo.core.model.KeyframeProperty.TRANSLATE_Y ->
                                        kf.copy(value = (kf.value + dy).coerceIn(-0.95f, 0.95f))
                                    else -> kf
                                }
                            }
                        } else {
                            c.keyframes
                        }
                        c.copy(transform = transform, keyframes = shiftedKeyframes)
                    }
                }
            )
        }
        return project.copy(tracks = updatedTracks)
    }

    fun snapTransformToCanvasGuides(raw: TransformSpec): CanvasSnapResult {
        val snapX = abs(raw.translateX) <= CANVAS_CENTER_SNAP_THRESHOLD
        val snapY = abs(raw.translateY) <= CANVAS_CENTER_SNAP_THRESHOLD
        val snapped = raw.copy(
            translateX = if (snapX) 0f else raw.translateX.coerceIn(-1.0f, 1.0f),
            translateY = if (snapY) 0f else raw.translateY.coerceIn(-1.0f, 1.0f),
            scaleX = raw.scaleX.coerceIn(0.20f, 3.5f),
            scaleY = raw.scaleY.coerceIn(0.20f, 3.5f)
        )
        return CanvasSnapResult(
            transform = snapped,
            snappedHorizontalCenter = snapX,
            snappedVerticalCenter = snapY
        )
    }

    fun replaceClipAsset(
        project: EditorProject,
        trackId: String,
        clipId: String,
        newAsset: com.kimo.core.model.MediaAsset
    ): EditorProject {
        val track = project.tracks.firstOrNull { it.id == trackId } ?: return project
        if (track.locked) return project
        val clipExists = track.clips.any { it.id == clipId }
        if (!clipExists) return project

        val mergedAssets = (project.assets + newAsset).distinctBy { it.id }
        val updatedTracks = project.tracks.map { t ->
            if (t.id != trackId) {
                t
            } else {
                t.copy(
                    clips = t.clips.map { clip ->
                        if (clip.id != clipId) {
                            clip
                        } else {
                            val currentDurUs = (clip.sourceEndUs - clip.sourceStartUs).coerceAtLeast(MIN_CLIP_DURATION_US)
                            val targetMaxDurUs = when (newAsset.mediaType) {
                                MediaType.VIDEO, MediaType.AUDIO ->
                                    (newAsset.durationUs ?: currentDurUs).coerceAtLeast(MIN_CLIP_DURATION_US)
                                MediaType.IMAGE -> currentDurUs
                            }
                            val nextStartUs = clip.sourceStartUs.coerceIn(0L, (targetMaxDurUs - MIN_CLIP_DURATION_US).coerceAtLeast(0L))
                            val nextEndUs = if (newAsset.mediaType == MediaType.IMAGE) {
                                nextStartUs + currentDurUs
                            } else {
                                (nextStartUs + currentDurUs).coerceIn(
                                    nextStartUs + MIN_CLIP_DURATION_US,
                                    targetMaxDurUs
                                )
                            }
                            clip.copy(
                                assetId = newAsset.id,
                                label = newAsset.displayName.ifBlank { clip.label },
                                sourceStartUs = nextStartUs,
                                sourceEndUs = nextEndUs,
                                linkedAudioClipId = null,
                                sourceVideoClipId = null,
                                audioDetached = false,
                                waveformCacheKey = null
                            )
                        }
                    }
                )
            }
        }
        val next = project.copy(assets = mergedAssets, tracks = updatedTracks)
        return next.copy(durationUs = computeProjectDurationUs(next))
    }

    fun removeAssetsFromLibrary(
        project: EditorProject,
        assetIds: Set<String>,
        alsoRemoveTimelineClips: Boolean = false
    ): EditorProject {
        if (assetIds.isEmpty()) return project
        val updatedTracks = if (alsoRemoveTimelineClips) {
            pruneEmptyDynamicTracks(
                project.tracks.map { track ->
                    if (track.locked) track
                    else track.copy(clips = track.clips.filterNot { it.assetId in assetIds })
                }
            )
        } else {
            project.tracks
        }
        val stillReferencedIds = updatedTracks.flatMap { it.clips }.map { it.assetId }.toSet()
        val updatedAssets = project.assets.filter { asset ->
            asset.id !in assetIds || (!alsoRemoveTimelineClips && asset.id in stillReferencedIds)
        }
        val next = project.copy(assets = updatedAssets, tracks = updatedTracks)
        return next.copy(durationUs = computeProjectDurationUs(next))
    }

    fun linkVideoClipToExtractedAudio(
        project: EditorProject,
        videoTrackId: String,
        videoClipId: String,
        extractedAudioAsset: com.kimo.core.model.MediaAsset,
        waveformCacheKey: String
    ): EditorProject {
        val videoTrack = project.tracks.firstOrNull { it.id == videoTrackId } ?: return project
        val videoClip = videoTrack.clips.firstOrNull { it.id == videoClipId } ?: return project
        if (videoClip.audioDetached || videoClip.linkedAudioClipId != null) return project

        val mergedAssets = (project.assets + extractedAudioAsset).distinctBy { it.id }
        val newAudioClipId = "clip_aud_${videoClipId.takeLast(8)}"
        val linkedAudioClip = EditorClip(
            id = newAudioClipId,
            assetId = extractedAudioAsset.id,
            label = extractedAudioAsset.displayName.ifBlank { "${videoClip.label} Audio" },
            timelineStartUs = videoClip.timelineStartUs,
            sourceStartUs = videoClip.sourceStartUs,
            sourceEndUs = videoClip.sourceEndUs,
            speed = videoClip.speed,
            audioEnhancement = videoClip.audioEnhancement,
            sourceVideoClipId = videoClip.id,
            audioDetached = false,
            offsetMs = 0L,
            waveformCacheKey = waveformCacheKey
        )

        var audioInserted = false
        val updatedTracks = project.tracks.map { t ->
            when {
                t.id == videoTrackId -> t.copy(
                    clips = t.clips.map { c ->
                        if (c.id == videoClipId) {
                            c.copy(linkedAudioClipId = newAudioClipId, waveformCacheKey = waveformCacheKey)
                        } else {
                            c
                        }
                    }
                )
                !audioInserted && t.type == TrackType.AUDIO && !t.locked -> {
                    audioInserted = true
                    t.copy(clips = (t.clips + linkedAudioClip).sortedBy { it.timelineStartUs })
                }
                else -> t
            }
        }.let { list ->
            if (audioInserted) {
                list
            } else {
                list + EditorTrack(
                    id = "track_audio_${UUID.randomUUID().toString().take(6)}",
                    name = "Video Audio",
                    type = TrackType.AUDIO,
                    clips = listOf(linkedAudioClip)
                )
            }
        }
        val next = project.copy(assets = mergedAssets, tracks = updatedTracks)
        return next.copy(durationUs = computeProjectDurationUs(next))
    }

    fun detachLinkedAudio(
        project: EditorProject,
        trackId: String,
        clipId: String
    ): EditorProject {
        val targetClip = project.tracks.firstOrNull { it.id == trackId }?.clips?.firstOrNull { it.id == clipId }
            ?: return project
        val linkedAudioId = targetClip.linkedAudioClipId
        val parentVideoId = targetClip.sourceVideoClipId
        if (linkedAudioId == null && parentVideoId == null) return project

        val updatedTracks = project.tracks.map { t ->
            t.copy(
                clips = t.clips.map { c ->
                    when (c.id) {
                        clipId -> c.copy(
                            linkedAudioClipId = null,
                            sourceVideoClipId = null,
                            audioDetached = true
                        )
                        linkedAudioId, parentVideoId -> c.copy(
                            linkedAudioClipId = null,
                            sourceVideoClipId = null,
                            audioDetached = true
                        )
                        else -> c
                    }
                }
            )
        }
        return project.copy(tracks = updatedTracks)
    }

    fun relinkVideoAndAudio(
        project: EditorProject,
        videoClipId: String,
        audioClipId: String
    ): EditorProject {
        val videoClip = project.tracks.flatMap { it.clips }.firstOrNull { it.id == videoClipId } ?: return project
        val audioClip = project.tracks.flatMap { it.clips }.firstOrNull { it.id == audioClipId } ?: return project
        val offsetMs = (audioClip.timelineStartUs - videoClip.timelineStartUs) / 1000L

        val updatedTracks = project.tracks.map { t ->
            t.copy(
                clips = t.clips.map { c ->
                    when (c.id) {
                        videoClipId -> c.copy(linkedAudioClipId = audioClipId, audioDetached = false)
                        audioClipId -> c.copy(
                            sourceVideoClipId = videoClipId,
                            audioDetached = false,
                            offsetMs = offsetMs
                        )
                        else -> c
                    }
                }
            )
        }
        return project.copy(tracks = updatedTracks)
    }

    /**
     * Slips a clip's [sourceStartUs..sourceEndUs] window inside its underlying asset duration while
     * keeping [timelineStartUs] and rendered clip duration unchanged.
     */
    fun slipClipSourceWindow(
        project: EditorProject,
        trackId: String,
        clipId: String,
        deltaUs: Long
    ): EditorProject {
        if (deltaUs == 0L) return project
        val track = project.tracks.firstOrNull { it.id == trackId } ?: return project
        if (track.locked) return project
        val targetClip = track.clips.firstOrNull { it.id == clipId } ?: return project
        val asset = project.assets.firstOrNull { it.id == targetClip.assetId }
        val compoundDur = targetClip.compoundSpecId?.let { cmpId ->
            project.compoundClips.firstOrNull { it.id == cmpId }?.durationUs
        }
        val maxDurationUs = compoundDur?.coerceAtLeast(targetClip.sourceEndUs)
            ?: asset?.durationUs?.coerceAtLeast(targetClip.sourceEndUs)
            ?: (targetClip.sourceEndUs + 30_000_000L)
        val sourceSpanUs = (targetClip.sourceEndUs - targetClip.sourceStartUs).coerceAtLeast(MIN_CLIP_DURATION_US)
        val clampedStart = (targetClip.sourceStartUs + deltaUs).coerceIn(
            0L,
            (maxDurationUs - sourceSpanUs).coerceAtLeast(0L)
        )
        val clampedEnd = (clampedStart + sourceSpanUs).coerceAtMost(maxDurationUs)
        if (clampedStart == targetClip.sourceStartUs && clampedEnd == targetClip.sourceEndUs) {
            return project
        }
        val linkedAudioId = if (!targetClip.audioDetached) targetClip.linkedAudioClipId else null
        val updatedTracks = project.tracks.map { t ->
            t.copy(
                clips = t.clips.map { c ->
                    when {
                        t.id == trackId && c.id == clipId -> c.copy(
                            sourceStartUs = clampedStart,
                            sourceEndUs = clampedEnd
                        )
                        linkedAudioId != null && c.id == linkedAudioId && !c.audioDetached -> {
                            val aSpan = (c.sourceEndUs - c.sourceStartUs).coerceAtLeast(MIN_CLIP_DURATION_US)
                            val aStart = (c.sourceStartUs + (clampedStart - targetClip.sourceStartUs)).coerceAtLeast(0L)
                            c.copy(sourceStartUs = aStart, sourceEndUs = aStart + aSpan)
                        }
                        else -> c
                    }
                }
            )
        }
        return project.copy(tracks = updatedTracks, updatedAt = System.currentTimeMillis())
    }

    fun toggleClipMirror(
        project: EditorProject,
        trackId: String,
        clipId: String,
        horizontal: Boolean
    ): EditorProject {
        val track = project.tracks.firstOrNull { it.id == trackId } ?: return project
        if (track.locked) return project
        val updatedTracks = project.tracks.map { t ->
            if (t.id != trackId) t
            else t.copy(
                clips = t.clips.map { c ->
                    if (c.id != clipId) c
                    else c.copy(
                        transform = if (horizontal) {
                            c.transform.copy(flipHorizontal = !c.transform.flipHorizontal)
                        } else {
                            c.transform.copy(flipVertical = !c.transform.flipVertical)
                        }
                    )
                }
            )
        }
        return project.copy(tracks = updatedTracks, updatedAt = System.currentTimeMillis())
    }

    fun updateClipCutout(
        project: EditorProject,
        trackId: String,
        clipId: String,
        cutout: com.kimo.core.model.ClipCutoutSpec
    ): EditorProject {
        val track = project.tracks.firstOrNull { it.id == trackId } ?: return project
        if (track.locked) return project
        val updatedTracks = project.tracks.map { t ->
            if (t.id != trackId) t
            else t.copy(
                clips = t.clips.map { c ->
                    if (c.id == clipId) c.copy(cutout = cutout) else c
                }
            )
        }
        return project.copy(tracks = updatedTracks, updatedAt = System.currentTimeMillis())
    }

    fun updateClipRestyle(
        project: EditorProject,
        trackId: String,
        clipId: String,
        presetId: String?,
        intensity: Float
    ): EditorProject {
        val track = project.tracks.firstOrNull { it.id == trackId } ?: return project
        if (track.locked) return project
        val cleanIntensity = intensity.coerceIn(0.05f, 1f)
        val updatedTracks = project.tracks.map { t ->
            if (t.id != trackId) t
            else t.copy(
                clips = t.clips.map { c ->
                    if (c.id == clipId) {
                        c.copy(restylePresetId = presetId, restyleIntensity = cleanIntensity)
                    } else c
                }
            )
        }
        return project.copy(tracks = updatedTracks, updatedAt = System.currentTimeMillis())
    }

    fun updateClipBeatMarkers(
        project: EditorProject,
        trackId: String,
        clipId: String,
        beatMarkersUs: List<Long>
    ): EditorProject {
        val track = project.tracks.firstOrNull { it.id == trackId } ?: return project
        if (track.locked) return project
        val cleaned = beatMarkersUs.filter { it >= 0L }.distinct().sorted()
        val updatedTracks = project.tracks.map { t ->
            if (t.id != trackId) t
            else t.copy(
                clips = t.clips.map { c ->
                    if (c.id == clipId) c.copy(beatMarkersUs = cleaned) else c
                }
            )
        }
        return project.copy(tracks = updatedTracks, updatedAt = System.currentTimeMillis())
    }

    fun updateClipBlendMode(
        project: EditorProject,
        trackId: String,
        clipId: String,
        blendMode: com.kimo.core.model.ClipBlendMode,
        opacity: Float? = null
    ): EditorProject {
        val track = project.tracks.firstOrNull { it.id == trackId } ?: return project
        if (track.locked) return project
        val updatedTracks = project.tracks.map { t ->
            if (t.id != trackId) t
            else t.copy(
                clips = t.clips.map { c ->
                    if (c.id == clipId) {
                        val nextTransform = if (opacity != null) {
                            c.transform.copy(opacity = opacity.coerceIn(0f, 1f))
                        } else {
                            c.transform
                        }
                        c.copy(blendMode = blendMode, transform = nextTransform)
                    } else c
                }
            )
        }
        return project.copy(tracks = updatedTracks, updatedAt = System.currentTimeMillis())
    }

    fun updateClipVideoMask(
        project: EditorProject,
        trackId: String,
        clipId: String,
        mask: com.kimo.core.model.VideoMaskSpec,
        playheadUs: Long? = null
    ): EditorProject {
        val track = project.tracks.firstOrNull { it.id == trackId } ?: return project
        if (track.locked) return project
        val updatedTracks = project.tracks.map { t ->
            if (t.id != trackId) t
            else t.copy(
                clips = t.clips.map { c ->
                    if (c.id != clipId) c
                    else {
                        val hasExistingMaskKfs = c.keyframes.any {
                            it.enabled && it.property in com.kimo.core.motion.MotionCurveEvaluator.maskKeyframeProperties
                        }
                        val nextKfs = if (hasExistingMaskKfs && playheadUs != null && mask.isActive) {
                            val localUs = (playheadUs - c.timelineStartUs).coerceIn(0L, clipDurationUs(c))
                            upsertMaskKeyframes(c.keyframes, localUs, mask)
                        } else {
                            c.keyframes
                        }
                        c.copy(videoMask = mask, keyframes = nextKfs)
                    }
                }
            )
        }
        return project.copy(tracks = updatedTracks, updatedAt = System.currentTimeMillis())
    }

    fun toggleClipMaskKeyframes(
        project: EditorProject,
        trackId: String,
        clipId: String,
        playheadUs: Long
    ): EditorProject {
        val track = project.tracks.firstOrNull { it.id == trackId } ?: return project
        if (track.locked) return project
        val clip = track.clips.firstOrNull { it.id == clipId } ?: return project
        if (!clip.videoMask.isActive) return project
        val localUs = (playheadUs - clip.timelineStartUs).coerceIn(0L, clipDurationUs(clip))
        val hasNear = com.kimo.core.motion.MotionCurveEvaluator.hasMaskKeyframeNear(clip, playheadUs)
        val nextKfs = if (hasNear) {
            clip.keyframes.filterNot { kf ->
                kf.property in com.kimo.core.motion.MotionCurveEvaluator.maskKeyframeProperties &&
                    kotlin.math.abs(kf.timeOffsetUs - localUs) <= 150_000L
            }
        } else {
            val evaluated = com.kimo.core.motion.MotionCurveEvaluator.evaluateMaskAt(clip, localUs)
            upsertMaskKeyframes(clip.keyframes, localUs, evaluated)
        }
        val updatedTracks = project.tracks.map { t ->
            if (t.id != trackId) t
            else t.copy(clips = t.clips.map { c -> if (c.id == clipId) c.copy(keyframes = nextKfs) else c })
        }
        return project.copy(tracks = updatedTracks, updatedAt = System.currentTimeMillis())
    }

    private fun upsertMaskKeyframes(
        existing: List<Keyframe>,
        localUs: Long,
        mask: com.kimo.core.model.VideoMaskSpec
    ): List<Keyframe> {
        val maskProps = listOf(
            KeyframeProperty.MASK_CENTER_X to mask.centerX,
            KeyframeProperty.MASK_CENTER_Y to mask.centerY,
            KeyframeProperty.MASK_WIDTH to mask.width,
            KeyframeProperty.MASK_HEIGHT to mask.height,
            KeyframeProperty.MASK_ROTATION to mask.rotationDegrees,
            KeyframeProperty.MASK_FEATHER to mask.feather
        )
        val filtered = existing.filterNot { kf ->
            kf.property in com.kimo.core.motion.MotionCurveEvaluator.maskKeyframeProperties &&
                kotlin.math.abs(kf.timeOffsetUs - localUs) <= 80_000L
        }.toMutableList()
        maskProps.forEach { (prop, value) ->
            filtered.add(
                Keyframe(
                    id = "kf_${prop.name.lowercase()}_${java.util.UUID.randomUUID().toString().take(8)}",
                    timeOffsetUs = localUs,
                    property = prop,
                    value = value,
                    easing = EasingSpec(EasingType.EASE_IN_OUT),
                    enabled = true
                )
            )
        }
        return filtered.sortedBy { it.timeOffsetUs }
    }

    fun updateClipChromaKey(
        project: EditorProject,
        trackId: String,
        clipId: String,
        chromaKey: com.kimo.core.model.ChromaKeySpec
    ): EditorProject {
        val track = project.tracks.firstOrNull { it.id == trackId } ?: return project
        if (track.locked) return project
        val updatedTracks = project.tracks.map { t ->
            if (t.id != trackId) t
            else t.copy(
                clips = t.clips.map { c ->
                    if (c.id == clipId) c.copy(chromaKey = chromaKey) else c
                }
            )
        }
        return project.copy(tracks = updatedTracks, updatedAt = System.currentTimeMillis())
    }

    /**
     * Inserts a non-destructive Global Adjustment Layer clip on a TrackType.ADJUSTMENT track
     * spanning [durationUs] from [playheadUs] (capped to project duration when appropriate).
     */
    fun addAdjustmentLayerClip(
        project: EditorProject,
        playheadUs: Long,
        durationUs: Long = 5_000_000L
    ): Pair<EditorProject, Pair<String, String>> {
        val existingTrack = project.tracks.firstOrNull { it.type == TrackType.ADJUSTMENT }
        val targetTrackId = existingTrack?.id ?: "track_adjust_${java.util.UUID.randomUUID().toString().take(6)}"
        val startUs = playheadUs.coerceAtLeast(0L)
        val projectEnd = computeProjectDurationUs(project)
        val resolvedDur = if (projectEnd > startUs + 500_000L) {
            minOf(durationUs, (projectEnd - startUs).coerceAtLeast(1_500_000L))
        } else {
            durationUs.coerceAtLeast(2_000_000L)
        }
        val adjClip = EditorClip(
            id = "clip_adj_${java.util.UUID.randomUUID().toString().take(8)}",
            assetId = "",
            label = "Adjustment",
            timelineStartUs = startUs,
            sourceStartUs = 0L,
            sourceEndUs = resolvedDur,
            colorGrade = com.kimo.core.model.ColorGradeSpec(enabled = true)
        )
        val updatedTracks = if (existingTrack != null) {
            project.tracks.map { t ->
                if (t.id == targetTrackId) {
                    t.copy(visible = true, clips = (t.clips + adjClip).sortedBy { it.timelineStartUs })
                } else t
            }
        } else {
            val newTrack = EditorTrack(
                id = targetTrackId,
                name = "Adjust",
                type = TrackType.ADJUSTMENT,
                clips = listOf(adjClip)
            )
            listOf(newTrack) + project.tracks
        }
        val nextProject = project.copy(
            tracks = updatedTracks,
            durationUs = maxOf(project.durationUs, startUs + resolvedDur),
            updatedAt = System.currentTimeMillis()
        )
        return nextProject to (targetTrackId to adjClip.id)
    }

    fun resolveActiveAdjustmentClips(
        project: EditorProject,
        playheadUs: Long
    ): List<EditorClip> {
        return project.tracks
            .filter { it.type == TrackType.ADJUSTMENT && it.visible }
            .flatMap { it.clips }
            .filter { clip ->
                val end = clip.timelineStartUs + clipDurationUs(clip)
                playheadUs in clip.timelineStartUs until end
            }
            .sortedBy { it.timelineStartUs }
    }

    fun resolveOverlappingAdjustmentClips(
        project: EditorProject,
        targetClip: EditorClip
    ): List<EditorClip> {
        val targetStart = targetClip.timelineStartUs
        val targetEnd = targetStart + clipDurationUs(targetClip)
        return project.tracks
            .filter { it.type == TrackType.ADJUSTMENT && it.visible }
            .flatMap { it.clips }
            .filter { adj ->
                val adjEnd = adj.timelineStartUs + clipDurationUs(adj)
                adj.timelineStartUs < targetEnd && adjEnd > targetStart
            }
            .sortedBy { it.timelineStartUs }
    }

    // -------------------------------------------------------------------------
    // Phase 2: Timeline Chapter/Beat Markers, Clip Reverse & Volume Envelopes
    // -------------------------------------------------------------------------

    fun addTimelineMarker(
        project: EditorProject,
        timeUs: Long,
        label: String = "",
        colorHex: Long = 0xFFF5C451L,
        type: com.kimo.core.model.TimelineMarkerType = com.kimo.core.model.TimelineMarkerType.CHAPTER
    ): Pair<EditorProject, com.kimo.core.model.TimelineMarker> {
        val clampedUs = timeUs.coerceAtLeast(0L)
        val existingNear = project.markers.firstOrNull { abs(it.timeUs - clampedUs) <= 90_000L }
        if (existingNear != null) {
            return project to existingNear
        }
        val marker = com.kimo.core.model.TimelineMarker(
            id = "mk_${UUID.randomUUID().toString().take(8)}",
            timeUs = clampedUs,
            label = label.ifBlank { "M${project.markers.size + 1}" },
            colorHex = colorHex,
            type = type
        )
        val updated = project.copy(
            markers = (project.markers + marker).sortedBy { it.timeUs },
            updatedAt = System.currentTimeMillis()
        )
        return updated to marker
    }

    fun updateTimelineMarker(
        project: EditorProject,
        markerId: String,
        label: String? = null,
        colorHex: Long? = null,
        type: com.kimo.core.model.TimelineMarkerType? = null,
        timeUs: Long? = null
    ): EditorProject {
        if (project.markers.none { it.id == markerId }) return project
        val updatedMarkers = project.markers.map { mk ->
            if (mk.id != markerId) mk
            else mk.copy(
                label = label ?: mk.label,
                colorHex = colorHex ?: mk.colorHex,
                type = type ?: mk.type,
                timeUs = (timeUs ?: mk.timeUs).coerceAtLeast(0L)
            )
        }.sortedBy { it.timeUs }
        return project.copy(markers = updatedMarkers, updatedAt = System.currentTimeMillis())
    }

    fun deleteTimelineMarker(
        project: EditorProject,
        markerId: String
    ): EditorProject {
        val next = project.markers.filterNot { it.id == markerId }
        if (next.size == project.markers.size) return project
        return project.copy(markers = next, updatedAt = System.currentTimeMillis())
    }

    fun findAdjacentMarkerUs(
        project: EditorProject,
        playheadUs: Long,
        forward: Boolean
    ): Long? {
        val sorted = project.markers.sortedBy { it.timeUs }
        if (sorted.isEmpty()) return null
        return if (forward) {
            sorted.firstOrNull { it.timeUs > playheadUs + 60_000L }?.timeUs
        } else {
            sorted.lastOrNull { it.timeUs < playheadUs - 60_000L }?.timeUs
        }
    }

    fun updateClipReverseState(
        project: EditorProject,
        trackId: String,
        clipId: String,
        isReversed: Boolean,
        reversedAssetPath: String? = null
    ): EditorProject {
        val track = project.tracks.firstOrNull { it.id == trackId } ?: return project
        if (track.locked) return project
        val updatedTracks = project.tracks.map { t ->
            if (t.id != trackId) t
            else t.copy(
                clips = t.clips.map { c ->
                    if (c.id != clipId) c
                    else c.copy(
                        isReversed = isReversed,
                        reversedAssetPath = reversedAssetPath ?: c.reversedAssetPath
                    )
                }
            )
        }
        return project.copy(tracks = updatedTracks, updatedAt = System.currentTimeMillis())
    }

    fun upsertVolumeEnvelopePoint(
        project: EditorProject,
        trackId: String,
        clipId: String,
        pointId: String?,
        timeOffsetUs: Long,
        gainLinear: Float
    ): EditorProject {
        val track = project.tracks.firstOrNull { it.id == trackId } ?: return project
        if (track.locked) return project
        val clip = track.clips.firstOrNull { it.id == clipId } ?: return project
        val durUs = clipDurationUs(clip).coerceAtLeast(100_000L)
        val clampedTime = timeOffsetUs.coerceIn(0L, durUs)
        val clampedGain = gainLinear.coerceIn(0f, 2.0f)

        val nextKeyframes = clip.keyframes.toMutableList()
        val existingIdx = if (pointId != null) {
            nextKeyframes.indexOfFirst { it.id == pointId && it.property == KeyframeProperty.VOLUME }
        } else {
            nextKeyframes.indexOfFirst {
                it.property == KeyframeProperty.VOLUME && abs(it.timeOffsetUs - clampedTime) <= 75_000L
            }
        }
        if (existingIdx >= 0) {
            val prev = nextKeyframes[existingIdx]
            nextKeyframes[existingIdx] = prev.copy(
                timeOffsetUs = clampedTime,
                value = clampedGain,
                enabled = true
            )
        } else {
            nextKeyframes.add(
                Keyframe(
                    id = pointId ?: "kf_vol_${UUID.randomUUID().toString().take(8)}",
                    timeOffsetUs = clampedTime,
                    property = KeyframeProperty.VOLUME,
                    value = clampedGain,
                    easing = EasingSpec(EasingType.LINEAR),
                    enabled = true
                )
            )
        }
        val sorted = nextKeyframes.sortedBy { it.timeOffsetUs }
        val updatedTracks = project.tracks.map { t ->
            if (t.id != trackId) t
            else t.copy(
                clips = t.clips.map { c ->
                    if (c.id == clipId) c.copy(keyframes = sorted) else c
                }
            )
        }
        return project.copy(tracks = updatedTracks, updatedAt = System.currentTimeMillis())
    }

    fun deleteVolumeEnvelopePoint(
        project: EditorProject,
        trackId: String,
        clipId: String,
        pointId: String
    ): EditorProject {
        val track = project.tracks.firstOrNull { it.id == trackId } ?: return project
        if (track.locked) return project
        val updatedTracks = project.tracks.map { t ->
            if (t.id != trackId) t
            else t.copy(
                clips = t.clips.map { c ->
                    if (c.id != clipId) c
                    else c.copy(keyframes = c.keyframes.filterNot { it.id == pointId && it.property == KeyframeProperty.VOLUME })
                }
            )
        }
        return project.copy(tracks = updatedTracks, updatedAt = System.currentTimeMillis())
    }

    fun replaceVolumeEnvelope(
        project: EditorProject,
        trackId: String,
        clipId: String,
        volumeKeyframes: List<Keyframe>
    ): EditorProject {
        val track = project.tracks.firstOrNull { it.id == trackId } ?: return project
        if (track.locked) return project
        val updatedTracks = project.tracks.map { t ->
            if (t.id != trackId) t
            else t.copy(
                clips = t.clips.map { c ->
                    if (c.id != clipId) c
                    else {
                        val otherKfs = c.keyframes.filterNot { it.property == KeyframeProperty.VOLUME }
                        val merged = (otherKfs + volumeKeyframes.filter { it.property == KeyframeProperty.VOLUME })
                            .sortedBy { it.timeOffsetUs }
                        c.copy(keyframes = merged)
                    }
                }
            )
        }
        return project.copy(tracks = updatedTracks, updatedAt = System.currentTimeMillis())
    }

    // =========================================================================
    // Phase 3: Canvas Background Fill & Selective Copy / Paste Clip Attributes
    // =========================================================================

    fun updateCanvasBackground(
        project: EditorProject,
        background: com.kimo.core.model.CanvasBackgroundSpec
    ): EditorProject {
        if (project.canvasBackground == background) return project
        return project.copy(
            canvasBackground = background,
            updatedAt = System.currentTimeMillis()
        )
    }

    fun copyClipAttributes(clip: EditorClip): com.kimo.core.model.ClipAttributeClipboard {
        return com.kimo.core.model.ClipAttributeClipboard(
            sourceClipId = clip.id,
            sourceClipLabel = clip.label.ifBlank { "Clip" },
            colorGrade = clip.colorGrade,
            audioEnhancement = clip.audioEnhancement,
            transform = clip.transform,
            keyframes = clip.keyframes,
            videoMask = clip.videoMask,
            blendMode = clip.blendMode,
            chromaKey = clip.chromaKey,
            effects = clip.effects,
            restylePresetId = clip.restylePresetId,
            restyleIntensity = clip.restyleIntensity
        )
    }

    fun pasteClipAttributes(
        project: EditorProject,
        clipboard: com.kimo.core.model.ClipAttributeClipboard,
        categories: Set<com.kimo.core.model.ClipAttributeCategory>,
        targetTrackId: String? = null,
        targetClipId: String? = null,
        applyToAllClips: Boolean = false
    ): EditorProject {
        if (categories.isEmpty()) return project
        val applyColor = com.kimo.core.model.ClipAttributeCategory.COLOR in categories
        val applyHsl = com.kimo.core.model.ClipAttributeCategory.HSL in categories
        val applyAudio = com.kimo.core.model.ClipAttributeCategory.AUDIO in categories
        val applyMotion = com.kimo.core.model.ClipAttributeCategory.MOTION in categories
        val applyMask = com.kimo.core.model.ClipAttributeCategory.MASK in categories
        val applyBlend = com.kimo.core.model.ClipAttributeCategory.BLEND in categories
        val applyChroma = com.kimo.core.model.ClipAttributeCategory.CHROMA in categories

        fun applyToClip(clip: EditorClip, trackType: TrackType): EditorClip {
            val isVisual = trackType == TrackType.VIDEO ||
                trackType == TrackType.OVERLAY ||
                trackType == TrackType.ADJUSTMENT ||
                trackType == TrackType.EFFECT
            val isAudioCapable = trackType.isAudioTrack || trackType == TrackType.VIDEO

            var next = clip
            if (isVisual && (applyColor || applyHsl)) {
                val mergedGrade = when {
                    applyColor && applyHsl -> clipboard.colorGrade
                    applyColor -> clipboard.colorGrade.copy(hslBands = next.colorGrade.hslBands)
                    else -> next.colorGrade.copy(
                        enabled = next.colorGrade.enabled || clipboard.colorGrade.hslBands.values.any { !it.isNeutral },
                        hslBands = clipboard.colorGrade.hslBands
                    )
                }
                next = next.copy(
                    colorGrade = mergedGrade,
                    effects = if (applyColor) clipboard.effects else next.effects,
                    restylePresetId = if (applyColor) clipboard.restylePresetId else next.restylePresetId,
                    restyleIntensity = if (applyColor) clipboard.restyleIntensity else next.restyleIntensity
                )
            }
            if (isAudioCapable && applyAudio) {
                next = next.copy(audioEnhancement = clipboard.audioEnhancement)
            }
            if (isVisual && applyMotion) {
                val targetDur = clipDurationUs(next).coerceAtLeast(100_000L)
                val motionProps = setOf(
                    KeyframeProperty.TRANSLATE_X,
                    KeyframeProperty.TRANSLATE_Y,
                    KeyframeProperty.SCALE,
                    KeyframeProperty.ROTATION,
                    KeyframeProperty.OPACITY
                )
                val keptKfs = next.keyframes.filterNot { it.property in motionProps }
                val pastedKfs = clipboard.keyframes
                    .filter { it.property in motionProps }
                    .map { kf ->
                        kf.copy(
                            id = "kf_paste_${UUID.randomUUID().toString().take(8)}",
                            timeOffsetUs = kf.timeOffsetUs.coerceIn(0L, targetDur)
                        )
                    }
                next = next.copy(
                    transform = clipboard.transform,
                    keyframes = (keptKfs + pastedKfs).sortedBy { it.timeOffsetUs }
                )
            }
            if (isVisual && applyMask) {
                next = next.copy(videoMask = clipboard.videoMask)
            }
            if (isVisual && applyBlend) {
                next = next.copy(blendMode = clipboard.blendMode)
            }
            if (isVisual && applyChroma) {
                next = next.copy(chromaKey = clipboard.chromaKey)
            }
            return next
        }

        val updatedTracks = project.tracks.map { track ->
            if (track.locked) return@map track
            track.copy(
                clips = track.clips.map { clip ->
                    val shouldApply = if (applyToAllClips) {
                        clip.id != clipboard.sourceClipId || targetClipId == clip.id
                    } else {
                        track.id == targetTrackId && clip.id == targetClipId
                    }
                    if (shouldApply) applyToClip(clip, track.type) else clip
                }
            )
        }
        return project.copy(tracks = updatedTracks, updatedAt = System.currentTimeMillis())
    }

    // -------------------------------------------------------------------------
    // Phase 4: 2D Motion Tracking, Auto-Reframe Keyframes & Privacy Blur Regions
    // -------------------------------------------------------------------------

    fun applyMotionTrackedKeyframes(
        project: EditorProject,
        trackId: String,
        clipId: String,
        binding: com.kimo.core.model.MotionTrackBinding,
        trackedKeyframes: List<Keyframe>
    ): EditorProject {
        val trackedProps = buildSet {
            if (binding.pinPosition) {
                add(KeyframeProperty.TRANSLATE_X)
                add(KeyframeProperty.TRANSLATE_Y)
            }
            if (binding.pinScale) {
                add(KeyframeProperty.SCALE)
            }
        }
        val updatedTracks = project.tracks.map { track ->
            if (track.id != trackId || track.locked) return@map track
            track.copy(
                clips = track.clips.map { clip ->
                    if (clip.id != clipId) return@map clip
                    val preserved = clip.keyframes.filterNot { it.property in trackedProps }
                    clip.copy(
                        motionTrackBinding = binding,
                        keyframes = (preserved + trackedKeyframes).sortedBy { it.timeOffsetUs }
                    )
                }
            )
        }
        return project.copy(tracks = updatedTracks, updatedAt = System.currentTimeMillis())
    }

    fun clearMotionTrackBinding(
        project: EditorProject,
        trackId: String,
        clipId: String,
        clearTrackedKeyframes: Boolean = true
    ): EditorProject {
        val trackedProps = setOf(
            KeyframeProperty.TRANSLATE_X,
            KeyframeProperty.TRANSLATE_Y,
            KeyframeProperty.SCALE
        )
        val updatedTracks = project.tracks.map { track ->
            if (track.id != trackId || track.locked) return@map track
            track.copy(
                clips = track.clips.map { clip ->
                    if (clip.id != clipId) return@map clip
                    clip.copy(
                        motionTrackBinding = null,
                        keyframes = if (clearTrackedKeyframes) {
                            clip.keyframes.filterNot { it.property in trackedProps }
                        } else {
                            clip.keyframes
                        }
                    )
                }
            )
        }
        return project.copy(tracks = updatedTracks, updatedAt = System.currentTimeMillis())
    }

    fun applyAutoReframeKeyframes(
        project: EditorProject,
        trackId: String,
        clipId: String,
        baseTransform: TransformSpec,
        reframeKeyframes: List<Keyframe>
    ): EditorProject {
        val reframeProps = setOf(
            KeyframeProperty.TRANSLATE_X,
            KeyframeProperty.TRANSLATE_Y,
            KeyframeProperty.SCALE
        )
        val updatedTracks = project.tracks.map { track ->
            if (track.id != trackId || track.locked) return@map track
            track.copy(
                clips = track.clips.map { clip ->
                    if (clip.id != clipId) return@map clip
                    val kept = clip.keyframes.filterNot { it.property in reframeProps }
                    clip.copy(
                        transform = baseTransform,
                        keyframes = (kept + reframeKeyframes).sortedBy { it.timeOffsetUs }
                    )
                }
            )
        }
        return project.copy(tracks = updatedTracks, updatedAt = System.currentTimeMillis())
    }

    fun upsertPrivacyBlurRegion(
        project: EditorProject,
        trackId: String,
        clipId: String,
        region: com.kimo.core.model.PrivacyBlurRegion
    ): EditorProject {
        val updatedTracks = project.tracks.map { track ->
            if (track.id != trackId || track.locked) return@map track
            track.copy(
                clips = track.clips.map { clip ->
                    if (clip.id != clipId) return@map clip
                    val idx = clip.privacyBlurRegions.indexOfFirst { it.id == region.id }
                    val nextList = if (idx >= 0) {
                        clip.privacyBlurRegions.toMutableList().apply { set(idx, region) }
                    } else {
                        (clip.privacyBlurRegions + region).take(6)
                    }
                    clip.copy(privacyBlurRegions = nextList)
                }
            )
        }
        return project.copy(tracks = updatedTracks, updatedAt = System.currentTimeMillis())
    }

    fun replacePrivacyBlurRegions(
        project: EditorProject,
        trackId: String,
        clipId: String,
        regions: List<com.kimo.core.model.PrivacyBlurRegion>
    ): EditorProject {
        val updatedTracks = project.tracks.map { track ->
            if (track.id != trackId || track.locked) return@map track
            track.copy(
                clips = track.clips.map { clip ->
                    if (clip.id != clipId) return@map clip
                    clip.copy(privacyBlurRegions = regions.take(6))
                }
            )
        }
        return project.copy(tracks = updatedTracks, updatedAt = System.currentTimeMillis())
    }

    fun removePrivacyBlurRegion(
        project: EditorProject,
        trackId: String,
        clipId: String,
        regionId: String
    ): EditorProject {
        val updatedTracks = project.tracks.map { track ->
            if (track.id != trackId || track.locked) return@map track
            track.copy(
                clips = track.clips.map { clip ->
                    if (clip.id != clipId) return@map clip
                    val next = clip.privacyBlurRegions.filterNot { it.id == regionId }
                    if (next.size == clip.privacyBlurRegions.size) return@map clip
                    clip.copy(privacyBlurRegions = next)
                }
            )
        }
        return project.copy(tracks = updatedTracks, updatedAt = System.currentTimeMillis())
    }

    // -------------------------------------------------------------------------
    // Phase 5: Compound / Nested Clips & Slip / Slide Precision Trimming
    // -------------------------------------------------------------------------

    data class SlipPreviewState(
        val clipId: String,
        val assetId: String?,
        val clipLabel: String,
        val inSourceUs: Long,
        val outSourceUs: Long,
        val deltaUs: Long
    )

    data class SlidePreviewState(
        val clipId: String,
        val clipLabel: String,
        val deltaUs: Long,
        val leftDeltaUs: Long,
        val rightDeltaUs: Long
    )

    data class CompoundCreationResult(
        val project: EditorProject,
        val compoundTrackId: String,
        val compoundClipId: String,
        val compoundSpecId: String
    )

    fun computeSlipWindowPreview(
        project: EditorProject,
        trackId: String,
        clipId: String,
        rawDeltaUs: Long
    ): SlipPreviewState? {
        val track = project.tracks.firstOrNull { it.id == trackId } ?: return null
        if (track.locked) return null
        val clip = track.clips.firstOrNull { it.id == clipId } ?: return null
        val asset = project.assets.firstOrNull { it.id == clip.assetId }
        val compoundDur = clip.compoundSpecId?.let { cmpId ->
            project.compoundClips.firstOrNull { it.id == cmpId }?.durationUs
        }
        val maxDurationUs = compoundDur?.coerceAtLeast(clip.sourceEndUs)
            ?: asset?.durationUs?.coerceAtLeast(clip.sourceEndUs)
            ?: (clip.sourceEndUs + 30_000_000L)
        val sourceSpanUs = (clip.sourceEndUs - clip.sourceStartUs).coerceAtLeast(MIN_CLIP_DURATION_US)
        val clampedStart = (clip.sourceStartUs + rawDeltaUs).coerceIn(
            0L,
            (maxDurationUs - sourceSpanUs).coerceAtLeast(0L)
        )
        val clampedEnd = (clampedStart + sourceSpanUs).coerceAtMost(maxDurationUs)
        return SlipPreviewState(
            clipId = clip.id,
            assetId = clip.assetId.takeIf { it.isNotBlank() },
            clipLabel = clip.label.ifBlank { asset?.displayName ?: "Clip" },
            inSourceUs = clampedStart,
            outSourceUs = clampedEnd,
            deltaUs = clampedStart - clip.sourceStartUs
        )
    }

    /**
     * Slides [clipId] horizontally between its immediate left and right neighbors on [trackId],
     * dynamically trimming abutting neighbors while preserving total outer track span
     * [left.timelineStartUs .. right.timelineStartUs + duration].
     */
    fun slideClipBetweenNeighbors(
        project: EditorProject,
        trackId: String,
        clipId: String,
        rawDeltaUs: Long
    ): Pair<EditorProject, SlidePreviewState?> {
        val track = project.tracks.firstOrNull { it.id == trackId } ?: return project to null
        if (track.locked) return project to null
        val sortedClips = track.clips.sortedBy { it.timelineStartUs }
        val targetIndex = sortedClips.indexOfFirst { it.id == clipId }
        if (targetIndex < 0) return project to null
        val targetClip = sortedClips[targetIndex]
        val targetDurUs = clipDurationUs(targetClip)
        val targetEndUs = targetClip.timelineStartUs + targetDurUs

        val leftNeighbor = sortedClips.getOrNull(targetIndex - 1)
        val rightNeighbor = sortedClips.getOrNull(targetIndex + 1)
        val assetMap = project.assets.associateBy { it.id }

        val leftEndUs = leftNeighbor?.let { it.timelineStartUs + clipDurationUs(it) }
        val rightEndUs = rightNeighbor?.let { it.timelineStartUs + clipDurationUs(it) }

        val abutsLeft = leftNeighbor != null && abs(targetClip.timelineStartUs - (leftEndUs ?: 0L)) <= 100_000L
        val abutsRight = rightNeighbor != null && abs(rightNeighbor.timelineStartUs - targetEndUs) <= 100_000L

        fun isTimeBoundedAsset(clip: EditorClip): Boolean {
            if (clip.compoundSpecId != null) return true
            val asset = assetMap[clip.assetId] ?: return false
            return asset.mediaType == MediaType.VIDEO || asset.mediaType == MediaType.AUDIO
        }

        fun maxAssetDuration(clip: EditorClip): Long {
            clip.compoundSpecId?.let { cmpId ->
                project.compoundClips.firstOrNull { it.id == cmpId }?.durationUs?.let { return it }
            }
            val asset = assetMap[clip.assetId]
            return if (asset?.mediaType == MediaType.VIDEO || asset?.mediaType == MediaType.AUDIO) {
                asset.durationUs ?: (clip.sourceEndUs + 60_000_000L)
            } else {
                Long.MAX_VALUE / 4L
            }
        }

        var minDeltaUs = -targetClip.timelineStartUs
        if (leftNeighbor != null && leftEndUs != null) {
            minDeltaUs = maxOf(
                minDeltaUs,
                (leftNeighbor.timelineStartUs + MIN_CLIP_DURATION_US) - targetClip.timelineStartUs
            )
        }
        if (rightNeighbor != null && abutsRight && isTimeBoundedAsset(rightNeighbor)) {
            val rightSpeed = rightNeighbor.speed.coerceAtLeast(0.1f)
            val maxEarlierShift = -(rightNeighbor.sourceStartUs / rightSpeed).toLong()
            minDeltaUs = maxOf(minDeltaUs, maxEarlierShift)
        }

        var maxDeltaUs = Long.MAX_VALUE / 4L
        if (rightNeighbor != null && rightEndUs != null) {
            maxDeltaUs = minOf(
                maxDeltaUs,
                (rightEndUs - MIN_CLIP_DURATION_US) - targetEndUs
            )
        }
        if (leftNeighbor != null && abutsLeft && isTimeBoundedAsset(leftNeighbor)) {
            val leftSpeed = leftNeighbor.speed.coerceAtLeast(0.1f)
            val leftRemainingSource = (maxAssetDuration(leftNeighbor) - leftNeighbor.sourceEndUs).coerceAtLeast(0L)
            val maxLaterShift = (leftRemainingSource / leftSpeed).toLong()
            maxDeltaUs = minOf(maxDeltaUs, maxLaterShift)
        }
        if (maxDeltaUs < minDeltaUs) {
            maxDeltaUs = minDeltaUs
        }

        val clampedDeltaUs = rawDeltaUs.coerceIn(minDeltaUs, maxDeltaUs)
        val preview = SlidePreviewState(
            clipId = targetClip.id,
            clipLabel = targetClip.label.ifBlank { assetMap[targetClip.assetId]?.displayName ?: "Clip" },
            deltaUs = clampedDeltaUs,
            leftDeltaUs = if (leftNeighbor != null && (abutsLeft || targetClip.timelineStartUs + clampedDeltaUs < (leftEndUs ?: 0L))) clampedDeltaUs else 0L,
            rightDeltaUs = if (rightNeighbor != null && (abutsRight || targetEndUs + clampedDeltaUs > rightNeighbor.timelineStartUs)) -clampedDeltaUs else 0L
        )
        if (clampedDeltaUs == 0L) return project to preview

        val newTargetStart = (targetClip.timelineStartUs + clampedDeltaUs).coerceAtLeast(0L)
        val newTargetEnd = newTargetStart + targetDurUs

        val touchLeft = leftNeighbor != null && leftEndUs != null && (abutsLeft || newTargetStart < leftEndUs)
        val touchRight = rightNeighbor != null && (abutsRight || newTargetEnd > rightNeighbor.timelineStartUs)

        val linkedAudioAdjustments = mutableMapOf<String, Pair<Long, Pair<Long, Long>>>()
        if (!targetClip.audioDetached && targetClip.linkedAudioClipId != null) {
            val audioClip = project.tracks.flatMap { it.clips }.firstOrNull { it.id == targetClip.linkedAudioClipId }
            if (audioClip != null && !audioClip.audioDetached) {
                linkedAudioAdjustments[audioClip.id] = Triple(
                    (audioClip.timelineStartUs + clampedDeltaUs).coerceAtLeast(0L),
                    audioClip.sourceStartUs,
                    audioClip.sourceEndUs
                ).let { it.first to (it.second to it.third) }
            }
        }

        val updatedClips = sortedClips.mapIndexed { idx, clip ->
            when {
                idx == targetIndex -> clip.copy(timelineStartUs = newTargetStart)
                leftNeighbor != null && clip.id == leftNeighbor.id && touchLeft -> {
                    val newLeftDur = (newTargetStart - clip.timelineStartUs).coerceAtLeast(MIN_CLIP_DURATION_US)
                    val newSourceEnd = clip.sourceStartUs + (newLeftDur * clip.speed.coerceAtLeast(0.1f)).toLong()
                    if (!clip.audioDetached && clip.linkedAudioClipId != null) {
                        val audioClip = project.tracks.flatMap { it.clips }.firstOrNull { it.id == clip.linkedAudioClipId }
                        if (audioClip != null && !audioClip.audioDetached) {
                            linkedAudioAdjustments[audioClip.id] = audioClip.timelineStartUs to (audioClip.sourceStartUs to newSourceEnd)
                        }
                    }
                    clip.copy(sourceEndUs = newSourceEnd)
                }
                rightNeighbor != null && clip.id == rightNeighbor.id && touchRight && rightEndUs != null -> {
                    val newRightStart = newTargetEnd.coerceAtMost(rightEndUs - MIN_CLIP_DURATION_US)
                    val deltaRightStart = newRightStart - clip.timelineStartUs
                    val newRightDur = (rightEndUs - newRightStart).coerceAtLeast(MIN_CLIP_DURATION_US)
                    val isFixedMedia = isTimeBoundedAsset(clip)
                    val newSourceStart = if (isFixedMedia) {
                        (clip.sourceStartUs + (deltaRightStart * clip.speed.coerceAtLeast(0.1f)).toLong())
                            .coerceIn(0L, clip.sourceEndUs - MIN_CLIP_DURATION_US)
                    } else {
                        clip.sourceStartUs
                    }
                    val newSourceEnd = if (isFixedMedia) {
                        clip.sourceEndUs
                    } else {
                        newSourceStart + (newRightDur * clip.speed.coerceAtLeast(0.1f)).toLong()
                    }
                    if (!clip.audioDetached && clip.linkedAudioClipId != null) {
                        val audioClip = project.tracks.flatMap { it.clips }.firstOrNull { it.id == clip.linkedAudioClipId }
                        if (audioClip != null && !audioClip.audioDetached) {
                            linkedAudioAdjustments[audioClip.id] = newRightStart to (newSourceStart to newSourceEnd)
                        }
                    }
                    clip.copy(
                        timelineStartUs = newRightStart,
                        sourceStartUs = newSourceStart,
                        sourceEndUs = newSourceEnd
                    )
                }
                else -> clip
            }
        }.sortedBy { it.timelineStartUs }

        val updatedTracks = project.tracks.map { t ->
            if (t.id == trackId) {
                t.copy(clips = updatedClips)
            } else if (linkedAudioAdjustments.isNotEmpty()) {
                t.copy(
                    clips = t.clips.map { c ->
                        val adj = linkedAudioAdjustments[c.id]
                        if (adj != null && !c.audioDetached) {
                            c.copy(
                                timelineStartUs = adj.first,
                                sourceStartUs = adj.second.first,
                                sourceEndUs = adj.second.second
                            )
                        } else {
                            c
                        }
                    }.sortedBy { it.timelineStartUs }
                )
            } else {
                t
            }
        }
        val next = project.copy(tracks = updatedTracks, updatedAt = System.currentTimeMillis())
        return next.copy(durationUs = computeProjectDurationUs(next)) to preview
    }

    fun createCompoundClip(
        project: EditorProject,
        selectedClipIds: Set<String>,
        name: String? = null
    ): CompoundCreationResult? {
        if (selectedClipIds.isEmpty()) return null
        val selectedPairs = project.tracks.flatMap { track ->
            if (track.locked) emptyList()
            else track.clips.filter { it.id in selectedClipIds }.map { track to it }
        }
        if (selectedPairs.isEmpty()) return null

        val baseStartUs = selectedPairs.minOf { it.second.timelineStartUs }
        val maxEndUs = selectedPairs.maxOf { it.second.timelineStartUs + clipDurationUs(it.second) }
        val compoundDurationUs = (maxEndUs - baseStartUs).coerceAtLeast(MIN_CLIP_DURATION_US)

        val innerTracks = project.tracks.mapNotNull { track ->
            if (track.locked) return@mapNotNull null
            val matching = track.clips
                .filter { it.id in selectedClipIds }
                .map { clip ->
                    clip.copy(
                        timelineStartUs = (clip.timelineStartUs - baseStartUs).coerceAtLeast(0L),
                        linkedAudioClipId = clip.linkedAudioClipId?.takeIf { it in selectedClipIds },
                        sourceVideoClipId = clip.sourceVideoClipId?.takeIf { it in selectedClipIds }
                    )
                }
                .sortedBy { it.timelineStartUs }
            if (matching.isEmpty()) null else track.copy(clips = matching)
        }
        if (innerTracks.isEmpty()) return null

        val anchorTrack = selectedPairs.firstOrNull { it.first.type == TrackType.VIDEO }?.first
            ?: selectedPairs.firstOrNull { it.first.type.isVisualTrack }?.first
            ?: selectedPairs.first().first
        val primaryAssetId = selectedPairs.firstOrNull { it.first.type.isVisualTrack }?.second?.assetId
            ?: selectedPairs.first().second.assetId

        val compoundNumber = project.compoundClips.size + 1
        val compoundSpecId = "cmp_${UUID.randomUUID().toString().take(8)}"
        val resolvedName = name?.trim()?.ifBlank { null } ?: "Compound $compoundNumber"
        val spec = com.kimo.core.model.CompoundClipSpec(
            id = compoundSpecId,
            name = resolvedName,
            innerTracks = innerTracks,
            durationUs = compoundDurationUs
        )
        val outerClipId = "clip_cmp_${UUID.randomUUID().toString().take(8)}"
        val outerClip = EditorClip(
            id = outerClipId,
            assetId = primaryAssetId,
            label = resolvedName,
            timelineStartUs = baseStartUs,
            sourceStartUs = 0L,
            sourceEndUs = compoundDurationUs,
            compoundSpecId = compoundSpecId
        )

        val strippedTracks = project.tracks.map { track ->
            val remaining = if (track.locked) track.clips else track.clips.filterNot { it.id in selectedClipIds }
            if (track.id == anchorTrack.id) {
                track.copy(clips = (remaining + outerClip).sortedBy { it.timelineStartUs })
            } else {
                track.copy(clips = remaining)
            }
        }
        val cleanedTracks = pruneEmptyDynamicTracks(strippedTracks).let { list ->
            if (list.any { it.id == anchorTrack.id }) list else strippedTracks
        }
        val next = project.copy(
            tracks = cleanedTracks,
            compoundClips = project.compoundClips + spec,
            updatedAt = System.currentTimeMillis()
        )
        return CompoundCreationResult(
            project = next.copy(durationUs = computeProjectDurationUs(next)),
            compoundTrackId = anchorTrack.id,
            compoundClipId = outerClipId,
            compoundSpecId = compoundSpecId
        )
    }

    fun ungroupCompoundClip(
        project: EditorProject,
        trackId: String,
        clipId: String
    ): EditorProject {
        val outerTrack = project.tracks.firstOrNull { it.id == trackId } ?: return project
        if (outerTrack.locked) return project
        val outerClip = outerTrack.clips.firstOrNull { it.id == clipId } ?: return project
        val specId = outerClip.compoundSpecId ?: return project
        val spec = project.compoundClips.firstOrNull { it.id == specId } ?: return project

        val outerDurationUs = clipDurationUs(outerClip)
        val outerSpeed = outerClip.speed.coerceAtLeast(0.1f)
        val windowStartUs = outerClip.sourceStartUs.coerceAtLeast(0L)
        val windowEndUs = (outerClip.sourceEndUs).coerceAtLeast(windowStartUs + MIN_CLIP_DURATION_US)

        val existingClipIds = project.tracks.flatMap { it.clips }.map { it.id }.toMutableSet()
        val idRemap = mutableMapOf<String, String>()
        spec.innerTracks.flatMap { it.clips }.forEach { inner ->
            val nextId = if (inner.id in existingClipIds) {
                "clip_${UUID.randomUUID().toString().take(8)}"
            } else {
                inner.id
            }
            existingClipIds.add(nextId)
            idRemap[inner.id] = nextId
        }

        val workingTracks = project.tracks.map { t ->
            if (t.id == trackId) t.copy(clips = t.clips.filterNot { it.id == clipId }) else t
        }.toMutableList()

        spec.innerTracks.forEach { innerTrack ->
            val unpackedClips = innerTrack.clips.mapNotNull { inner ->
                val innerDur = clipDurationUs(inner)
                val innerStart = inner.timelineStartUs
                val innerEnd = innerStart + innerDur
                val overlapStart = maxOf(innerStart, windowStartUs)
                val overlapEnd = minOf(innerEnd, windowEndUs)
                if (overlapEnd - overlapStart < 20_000L) return@mapNotNull null

                val trimHeadUs = (overlapStart - innerStart).coerceAtLeast(0L)
                val trimTailUs = (innerEnd - overlapEnd).coerceAtLeast(0L)
                val innerSpeed = inner.speed.coerceAtLeast(0.1f)
                val nextSourceStart = inner.sourceStartUs + (trimHeadUs * innerSpeed).toLong()
                val nextSourceEnd = (inner.sourceEndUs - (trimTailUs * innerSpeed).toLong())
                    .coerceAtLeast(nextSourceStart + MIN_CLIP_DURATION_US)
                val shiftedStart = outerClip.timelineStartUs + ((overlapStart - windowStartUs) / outerSpeed).toLong()

                val combinedOpacity = (inner.transform.opacity * outerClip.transform.opacity).coerceIn(0f, 1f)
                val composedTransform = if (outerClip.transform != TransformSpec()) {
                    inner.transform.copy(
                        translateX = (inner.transform.translateX + outerClip.transform.translateX).coerceIn(-0.95f, 0.95f),
                        translateY = (inner.transform.translateY + outerClip.transform.translateY).coerceIn(-0.95f, 0.95f),
                        scaleX = (inner.transform.scaleX * outerClip.transform.scaleX).coerceIn(0.15f, 4.0f),
                        scaleY = (inner.transform.scaleY * outerClip.transform.scaleY).coerceIn(0.15f, 4.0f),
                        rotationDegrees = inner.transform.rotationDegrees + outerClip.transform.rotationDegrees,
                        opacity = combinedOpacity
                    )
                } else {
                    inner.transform.copy(opacity = combinedOpacity)
                }

                inner.copy(
                    id = idRemap[inner.id] ?: inner.id,
                    timelineStartUs = shiftedStart.coerceAtLeast(0L),
                    sourceStartUs = nextSourceStart,
                    sourceEndUs = nextSourceEnd,
                    speed = (innerSpeed * outerSpeed).coerceIn(0.1f, 8.0f),
                    transform = composedTransform,
                    linkedAudioClipId = inner.linkedAudioClipId?.let { idRemap[it] ?: it },
                    sourceVideoClipId = inner.sourceVideoClipId?.let { idRemap[it] ?: it },
                    colorGrade = if (!inner.colorGrade.enabled && outerClip.colorGrade.enabled) outerClip.colorGrade else inner.colorGrade
                )
            }
            if (unpackedClips.isEmpty()) return@forEach

            val targetTrackIndex = workingTracks.indexOfFirst { t ->
                !t.locked && (t.id == innerTrack.id || t.type == innerTrack.type) &&
                    unpackedClips.none { cand ->
                        hasTimeOverlap(t, cand.timelineStartUs, clipDurationUs(cand))
                    }
            }.let { idx ->
                if (idx >= 0) idx
                else workingTracks.indexOfFirst { !it.locked && it.type == innerTrack.type && it.id == outerTrack.id }
            }

            if (targetTrackIndex >= 0) {
                val targetTrack = workingTracks[targetTrackIndex]
                workingTracks[targetTrackIndex] = targetTrack.copy(
                    clips = (targetTrack.clips + unpackedClips).sortedBy { it.timelineStartUs }
                )
            } else {
                val newTrackId = "track_${innerTrack.type.name.lowercase()}_${UUID.randomUUID().toString().take(6)}"
                workingTracks.add(
                    EditorTrack(
                        id = newTrackId,
                        name = innerTrack.name,
                        type = innerTrack.type,
                        clips = unpackedClips.sortedBy { it.timelineStartUs },
                        visible = innerTrack.visible,
                        muted = innerTrack.muted
                    )
                )
            }
        }

        val prunedTracks = sortTracksForTimelineHierarchy(pruneEmptyDynamicTracks(workingTracks))
        val referencedCompoundIds = collectReferencedCompoundSpecIds(prunedTracks, project.compoundClips)
        val next = project.copy(
            tracks = prunedTracks,
            compoundClips = project.compoundClips.filter { it.id in referencedCompoundIds },
            updatedAt = System.currentTimeMillis()
        )
        return next.copy(durationUs = computeProjectDurationUs(next))
    }

    private fun collectReferencedCompoundSpecIds(
        rootTracks: List<EditorTrack>,
        allSpecs: List<com.kimo.core.model.CompoundClipSpec>
    ): Set<String> {
        val specMap = allSpecs.associateBy { it.id }
        val collected = mutableSetOf<String>()
        val queue = ArrayDeque<String>()
        rootTracks.flatMap { it.clips }.mapNotNull { it.compoundSpecId }.forEach { id ->
            if (collected.add(id)) queue.addLast(id)
        }
        while (queue.isNotEmpty()) {
            val currentId = queue.removeFirst()
            val spec = specMap[currentId] ?: continue
            spec.innerTracks.flatMap { it.clips }.mapNotNull { it.compoundSpecId }.forEach { nestedId ->
                if (collected.add(nestedId)) queue.addLast(nestedId)
            }
        }
        return collected
    }

    fun resolveScopedProjectForCompound(
        rootProject: EditorProject,
        compoundPath: List<String>
    ): EditorProject {
        if (compoundPath.isEmpty()) return rootProject
        val specId = compoundPath.lastOrNull() ?: return rootProject
        val spec = rootProject.compoundClips.firstOrNull { it.id == specId } ?: return rootProject
        return rootProject.copy(
            id = "${rootProject.id}::${spec.id}",
            name = spec.name,
            tracks = spec.innerTracks,
            markers = emptyList(),
            visualElements = emptyList(),
            depthTypographyItems = emptyList(),
            depthTypography = com.kimo.core.model.DepthTypographySpec(enabled = false),
            durationUs = computeProjectDurationUs(rootProject.copy(tracks = spec.innerTracks))
                .coerceAtLeast(spec.durationUs)
        )
    }

    fun commitScopedTracksToCompound(
        rootProject: EditorProject,
        compoundPath: List<String>,
        editedScoped: EditorProject
    ): EditorProject {
        if (compoundPath.isEmpty()) return editedScoped
        val targetSpecId = compoundPath.last()
        val updatedInnerTracks = editedScoped.tracks
        val updatedInnerDur = computeProjectDurationUs(editedScoped).coerceAtLeast(MIN_CLIP_DURATION_US)

        val specMap = rootProject.compoundClips.associateBy { it.id }.toMutableMap()
        val existingSpec = specMap[targetSpecId] ?: return rootProject
        specMap[targetSpecId] = existingSpec.copy(
            innerTracks = updatedInnerTracks,
            durationUs = updatedInnerDur
        )

        fun syncOuterClips(tracks: List<EditorTrack>, changedSpecId: String, newDurUs: Long): List<EditorTrack> {
            return tracks.map { track ->
                track.copy(
                    clips = track.clips.map { clip ->
                        if (clip.compoundSpecId != changedSpecId) {
                            clip
                        } else {
                            val clampedStart = clip.sourceStartUs.coerceIn(0L, (newDurUs - MIN_CLIP_DURATION_US).coerceAtLeast(0L))
                            val prevDur = clip.sourceEndUs - clip.sourceStartUs
                            val nextEnd = if (clip.sourceEndUs == existingSpec.durationUs || prevDur <= 0L) {
                                newDurUs
                            } else {
                                clip.sourceEndUs.coerceIn(clampedStart + MIN_CLIP_DURATION_US, newDurUs)
                            }
                            clip.copy(sourceStartUs = clampedStart, sourceEndUs = nextEnd)
                        }
                    }
                )
            }
        }

        // Propagate duration changes up the nested compound chain
        var childId = targetSpecId
        var childDur = updatedInnerDur
        for (idx in (compoundPath.size - 2) downTo 0) {
            val parentId = compoundPath[idx]
            val parentSpec = specMap[parentId] ?: continue
            val syncedParentTracks = syncOuterClips(parentSpec.innerTracks, childId, childDur)
            val parentDur = computeProjectDurationUs(rootProject.copy(tracks = syncedParentTracks))
                .coerceAtLeast(MIN_CLIP_DURATION_US)
            specMap[parentId] = parentSpec.copy(innerTracks = syncedParentTracks, durationUs = parentDur)
            childId = parentId
            childDur = parentDur
        }

        val updatedRootTracks = syncOuterClips(rootProject.tracks, childId, childDur)
        val updatedSpecs = rootProject.compoundClips.map { specMap[it.id] ?: it } +
            editedScoped.compoundClips.filter { extra -> rootProject.compoundClips.none { it.id == extra.id } }
        val nextRoot = rootProject.copy(
            tracks = updatedRootTracks,
            assets = (rootProject.assets + editedScoped.assets).distinctBy { it.id },
            compoundClips = updatedSpecs.distinctBy { it.id },
            updatedAt = System.currentTimeMillis()
        )
        return nextRoot.copy(durationUs = computeProjectDurationUs(nextRoot))
    }

    /**
     * Expands all [EditorClip] entries referencing [CompoundClipSpec] into standard multi-track
     * layers so Canvas live preview, ExoPlayer/Media3 playback, and MP4 export render nested
     * compounds identically without any special-casing inside effect builders.
     */
    fun flattenCompoundClipsForPlaybackAndExport(
        project: EditorProject,
        depth: Int = 0
    ): EditorProject {
        if (depth >= 6 || project.compoundClips.isEmpty()) return project
        val hasCompound = project.tracks.any { t -> t.clips.any { it.compoundSpecId != null } }
        if (!hasCompound) return project

        val specMap = project.compoundClips.associateBy { it.id }
        val expandedExtraTracks = mutableListOf<EditorTrack>()
        val baseTracks = project.tracks.map { track ->
            val normalClips = mutableListOf<EditorClip>()
            track.clips.forEach { outerClip ->
                val specId = outerClip.compoundSpecId
                val spec = specId?.let { specMap[it] }
                if (spec == null) {
                    normalClips.add(outerClip)
                } else {
                    val nestedSourceProject = flattenCompoundClipsForPlaybackAndExport(
                        project = project.copy(tracks = spec.innerTracks),
                        depth = depth + 1
                    )
                    val outerSpeed = outerClip.speed.coerceAtLeast(0.1f)
                    val winStart = outerClip.sourceStartUs.coerceAtLeast(0L)
                    val winEnd = outerClip.sourceEndUs.coerceAtLeast(winStart + MIN_CLIP_DURATION_US)

                    nestedSourceProject.tracks.forEach { innerTrack ->
                        if (!innerTrack.visible || innerTrack.muted && innerTrack.type.isAudioTrack) return@forEach
                        val mappedInnerClips = innerTrack.clips.mapNotNull { inner ->
                            val innerDur = clipDurationUs(inner)
                            val innerStart = inner.timelineStartUs
                            val innerEnd = innerStart + innerDur
                            val overlapStart = maxOf(innerStart, winStart)
                            val overlapEnd = minOf(innerEnd, winEnd)
                            if (overlapEnd - overlapStart < 15_000L) return@mapNotNull null

                            val trimHeadUs = (overlapStart - innerStart).coerceAtLeast(0L)
                            val trimTailUs = (innerEnd - overlapEnd).coerceAtLeast(0L)
                            val innerSpeed = inner.speed.coerceAtLeast(0.1f)
                            val mappedSourceStart = inner.sourceStartUs + (trimHeadUs * innerSpeed).toLong()
                            val mappedSourceEnd = (inner.sourceEndUs - (trimTailUs * innerSpeed).toLong())
                                .coerceAtLeast(mappedSourceStart + MIN_CLIP_DURATION_US)
                            val mappedTimelineStart = outerClip.timelineStartUs +
                                ((overlapStart - winStart) / outerSpeed).toLong()

                            val combinedOpacity = (inner.transform.opacity * outerClip.transform.opacity).coerceIn(0f, 1f)
                            val composedTransform = if (outerClip.transform != TransformSpec()) {
                                inner.transform.copy(
                                    translateX = (inner.transform.translateX + outerClip.transform.translateX).coerceIn(-0.95f, 0.95f),
                                    translateY = (inner.transform.translateY + outerClip.transform.translateY).coerceIn(-0.95f, 0.95f),
                                    scaleX = (inner.transform.scaleX * outerClip.transform.scaleX).coerceIn(0.15f, 4.0f),
                                    scaleY = (inner.transform.scaleY * outerClip.transform.scaleY).coerceIn(0.15f, 4.0f),
                                    rotationDegrees = inner.transform.rotationDegrees + outerClip.transform.rotationDegrees,
                                    opacity = combinedOpacity
                                )
                            } else {
                                inner.transform.copy(opacity = combinedOpacity)
                            }
                            val inheritedColorGrade = if (!inner.colorGrade.enabled && outerClip.colorGrade.enabled) {
                                outerClip.colorGrade
                            } else {
                                inner.colorGrade
                            }
                            val inheritedBlendMode = if (inner.blendMode == com.kimo.core.model.ClipBlendMode.NORMAL) {
                                outerClip.blendMode
                            } else {
                                inner.blendMode
                            }
                            val inheritedMask = if (inner.videoMask.shape == com.kimo.core.model.VideoMaskShape.NONE) {
                                outerClip.videoMask
                            } else {
                                inner.videoMask
                            }
                            val inheritedChroma = if (!inner.chromaKey.enabled) {
                                outerClip.chromaKey
                            } else {
                                inner.chromaKey
                            }
                            val mergedBlurRegions = (inner.privacyBlurRegions + outerClip.privacyBlurRegions).take(6)

                            inner.copy(
                                id = "${outerClip.id}::${inner.id}",
                                timelineStartUs = mappedTimelineStart.coerceAtLeast(0L),
                                sourceStartUs = mappedSourceStart,
                                sourceEndUs = mappedSourceEnd,
                                speed = (innerSpeed * outerSpeed).coerceIn(0.1f, 8.0f),
                                transform = composedTransform,
                                colorGrade = inheritedColorGrade,
                                blendMode = inheritedBlendMode,
                                videoMask = inheritedMask,
                                chromaKey = inheritedChroma,
                                privacyBlurRegions = mergedBlurRegions,
                                audioEnhancement = inner.audioEnhancement.copy(
                                    volume = (inner.audioEnhancement.volume * outerClip.audioEnhancement.volume).coerceIn(0f, 2f),
                                    muted = inner.audioEnhancement.muted || outerClip.audioEnhancement.muted
                                ),
                                linkedAudioClipId = inner.linkedAudioClipId?.let { "${outerClip.id}::$it" },
                                sourceVideoClipId = inner.sourceVideoClipId?.let { "${outerClip.id}::$it" }
                            )
                        }
                        if (mappedInnerClips.isNotEmpty()) {
                            expandedExtraTracks.add(
                                innerTrack.copy(
                                    id = "flat_${outerClip.id}_${innerTrack.id}",
                                    clips = mappedInnerClips.sortedBy { it.timelineStartUs },
                                    visible = track.visible && innerTrack.visible,
                                    muted = track.muted || innerTrack.muted
                                )
                            )
                        }
                    }
                }
            }
            track.copy(clips = normalClips)
        }

        val mergedTracks = mergeCompatibleTracksForPlayback(baseTracks + expandedExtraTracks)
        val flattened = project.copy(tracks = sortTracksForTimelineHierarchy(mergedTracks))
        return flattened.copy(durationUs = computeProjectDurationUs(flattened))
    }

    private fun mergeCompatibleTracksForPlayback(tracks: List<EditorTrack>): List<EditorTrack> {
        val merged = mutableListOf<EditorTrack>()
        tracks.forEach { incoming ->
            if (incoming.clips.isEmpty()) {
                merged.add(incoming)
                return@forEach
            }
            val existingIdx = merged.indexOfFirst { target ->
                target.type == incoming.type &&
                    target.visible == incoming.visible &&
                    target.muted == incoming.muted &&
                    incoming.clips.none { cand ->
                        hasTimeOverlap(target, cand.timelineStartUs, clipDurationUs(cand))
                    }
            }
            if (existingIdx >= 0) {
                val target = merged[existingIdx]
                merged[existingIdx] = target.copy(
                    clips = (target.clips + incoming.clips).sortedBy { it.timelineStartUs }
                )
            } else {
                merged.add(incoming)
            }
        }
        return merged
    }
}




