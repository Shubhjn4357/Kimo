package com.kimo.core.timeline

import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.EditorTrack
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
            project.tracks.flatMap { it.clips }.forEach { clip ->
                if (clip.id != excludeClipId) {
                    add(clip.timelineStartUs)
                    add(clip.timelineStartUs + clipDurationUs(clip))
                }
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
            .sortedWith(compareBy<IndexedValue<EditorTrack>> { trackHierarchyPriority(it.value.type) }.thenBy { it.index })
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

        // Check if dropping onto same track or another visual track causes an overlap:
        // auto-stack onto a clean upper layer so overlaid assets stay visible on top!
        val requestedTarget = project.tracks.firstOrNull { it.id == targetTrackId }
        val shouldAutoStackOverlap = !createNewStackAbove &&
            requestedTarget != null &&
            !requestedTarget.locked &&
            (requestedTarget.type.isVisualTrack || requestedTarget.type == TrackType.TEXT) &&
            targetTrackId != sourceTrackId &&
            hasTimeOverlap(requestedTarget, snap.snappedTimeUs, movedDurationUs, excludeClipId = clipId)

        if (!createNewStackAbove && !shouldAutoStackOverlap && targetTrackId == sourceTrackId) {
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

        if (createNewStackAbove || shouldAutoStackOverlap) {
            val newType = when {
                requestedTarget?.type == TrackType.TEXT || sourceTrack.type == TrackType.TEXT -> TrackType.TEXT
                sourceTrack.type == TrackType.STICKER || sourceTrack.type == TrackType.GRAPHIC -> sourceTrack.type
                sourceTrack.type == TrackType.VIDEO || sourceTrack.type == TrackType.IMAGE || sourceTrack.type == TrackType.OVERLAY -> TrackType.OVERLAY
                sourceTrack.type.isAudioTrack -> sourceTrack.type
                else -> sourceTrack.type
            }
            // If moving from base VIDEO to an overlay layer, scale nicely as PiP if still full 1.0x
            val stackedClip = if (sourceTrack.type == TrackType.VIDEO && newType == TrackType.OVERLAY &&
                abs(movedClip.transform.scaleX - 1f) < 0.02f && abs(movedClip.transform.scaleY - 1f) < 0.02f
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
            val nextTracks = pruneEmptyDynamicTracks(listOf(createdTrack) + stripped)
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
        if (fromIndex !in track.clips.indices || toIndex !in track.clips.indices || fromIndex == toIndex) {
            return project
        }
        val reordered = track.clips.toMutableList()
        val moved = reordered.removeAt(fromIndex)
        reordered.add(toIndex, moved)

        // Reflow sequentially preserving each clip's trimmed duration
        var cursorUs = 0L
        val reflowed = reordered.map { clip ->
            val dur = clipDurationUs(clip)
            val updated = clip.copy(timelineStartUs = cursorUs)
            cursorUs += dur
            updated
        }

        val updatedTracks = project.tracks.map { t ->
            if (t.id == trackId) t.copy(clips = reflowed) else t
        }
        val next = project.copy(tracks = updatedTracks)
        return next.copy(durationUs = computeProjectDurationUs(next))
    }

    fun trimClipStart(
        project: EditorProject,
        trackId: String,
        clipId: String,
        deltaUs: Long,
        playheadUs: Long,
        snapEnabled: Boolean
    ): EditorProject {
        val track = project.tracks.firstOrNull { it.id == trackId } ?: return project
        if (track.locked) return project
        val assetMap = project.assets.associateBy { it.id }

        val targetClipBefore = track.clips.firstOrNull { it.id == clipId }
        var syncedAudioTimelineStart: Long? = null
        var syncedAudioSourceStart: Long? = null

        val updatedPrimaryTracks = project.tracks.map { t ->
            if (t.id != trackId) t
            else t.copy(
                clips = t.clips.map { clip ->
                    if (clip.id != clipId) return@map clip
                    val isImageOrText = assetMap[clip.assetId]?.mediaType == MediaType.IMAGE || clip.assetId.startsWith("text_")
                    val desiredTimelineStart = (clip.timelineStartUs + deltaUs).coerceAtLeast(0L)
                    val snappedStart = snapTimeUs(
                        candidateUs = desiredTimelineStart,
                        project = project,
                        excludeClipId = clipId,
                        playheadUs = playheadUs,
                        snapEnabled = snapEnabled
                    ).snappedTimeUs
                    val actualDelta = snappedStart - clip.timelineStartUs

                    if (isImageOrText) {
                        val endTimeline = clip.timelineStartUs + clipDurationUs(clip)
                        val clampedStart = snappedStart.coerceAtMost(endTimeline - MIN_CLIP_DURATION_US)
                        val newDur = (endTimeline - clampedStart).coerceAtLeast(MIN_CLIP_DURATION_US)
                        clip.copy(
                            timelineStartUs = clampedStart,
                            sourceStartUs = 0L,
                            sourceEndUs = newDur
                        )
                    } else {
                        val maxSourceStart = clip.sourceEndUs - MIN_CLIP_DURATION_US
                        val newSourceStart = (clip.sourceStartUs + actualDelta).coerceIn(0L, maxSourceStart)
                        val appliedDelta = newSourceStart - clip.sourceStartUs
                        val newTlStart = (clip.timelineStartUs + appliedDelta).coerceAtLeast(0L)
                        syncedAudioTimelineStart = (newTlStart + clip.offsetMs * 1000L).coerceAtLeast(0L)
                        syncedAudioSourceStart = newSourceStart
                        clip.copy(
                            timelineStartUs = newTlStart,
                            sourceStartUs = newSourceStart
                        )
                    }
                }
            )
        }
        val syncedTracks = if (targetClipBefore != null &&
            !targetClipBefore.audioDetached &&
            targetClipBefore.linkedAudioClipId != null &&
            syncedAudioTimelineStart != null &&
            syncedAudioSourceStart != null
        ) {
            updatedPrimaryTracks.map { t ->
                t.copy(
                    clips = t.clips.map { clip ->
                        if (clip.id == targetClipBefore.linkedAudioClipId && !clip.audioDetached) {
                            clip.copy(
                                timelineStartUs = syncedAudioTimelineStart,
                                sourceStartUs = syncedAudioSourceStart
                            )
                        } else {
                            clip
                        }
                    }
                )
            }
        } else {
            updatedPrimaryTracks
        }
        val next = project.copy(tracks = syncedTracks)
        return next.copy(durationUs = computeProjectDurationUs(next))
    }

    fun trimClipEnd(
        project: EditorProject,
        trackId: String,
        clipId: String,
        deltaUs: Long,
        playheadUs: Long,
        snapEnabled: Boolean
    ): EditorProject {
        val track = project.tracks.firstOrNull { it.id == trackId } ?: return project
        if (track.locked) return project
        val assetMap = project.assets.associateBy { it.id }
        val targetClipBefore = track.clips.firstOrNull { it.id == clipId }
        var syncedAudioSourceEnd: Long? = null

        val updatedPrimaryTracks = project.tracks.map { t ->
            if (t.id != trackId) t
            else t.copy(
                clips = t.clips.map { clip ->
                    if (clip.id != clipId) return@map clip
                    val asset = assetMap[clip.assetId]
                    val currentEndTimeline = clip.timelineStartUs + clipDurationUs(clip)
                    val snappedEnd = snapTimeUs(
                        candidateUs = currentEndTimeline + deltaUs,
                        project = project,
                        excludeClipId = clipId,
                        playheadUs = playheadUs,
                        snapEnabled = snapEnabled
                    ).snappedTimeUs
                    val newDur = (snappedEnd - clip.timelineStartUs).coerceAtLeast(MIN_CLIP_DURATION_US)
                    val maxEnd = if (asset?.mediaType == MediaType.VIDEO || asset?.mediaType == MediaType.AUDIO) {
                        asset.durationUs ?: Long.MAX_VALUE
                    } else {
                        60_000_000L
                    }
                    val newSourceEnd = (clip.sourceStartUs + newDur).coerceIn(
                        clip.sourceStartUs + MIN_CLIP_DURATION_US,
                        maxEnd
                    )
                    syncedAudioSourceEnd = newSourceEnd
                    clip.copy(sourceEndUs = newSourceEnd)
                }
            )
        }
        val syncedTracks = if (targetClipBefore != null &&
            !targetClipBefore.audioDetached &&
            targetClipBefore.linkedAudioClipId != null &&
            syncedAudioSourceEnd != null
        ) {
            updatedPrimaryTracks.map { t ->
                t.copy(
                    clips = t.clips.map { clip ->
                        if (clip.id == targetClipBefore.linkedAudioClipId && !clip.audioDetached) {
                            clip.copy(sourceEndUs = syncedAudioSourceEnd)
                        } else {
                            clip
                        }
                    }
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

        val firstHalf = clip.copy(sourceEndUs = splitSourceUs)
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
            }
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
                            audioClip.copy(sourceEndUs = audioSplitSourceUs),
                            audioClip.copy(
                                id = secondLinkedAudioId,
                                timelineStartUs = playheadUs,
                                sourceStartUs = audioSplitSourceUs,
                                sourceVideoClipId = secondClipId,
                                keyframes = emptyList()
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

        val updatedTracks = project.tracks.map { t ->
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
                        c.copy(timelineStartUs = (c.timelineStartUs - deletedDurUs).coerceAtLeast(deletedStartUs))
                    } else {
                        c
                    }
                }
            } else {
                filtered
            }
            t.copy(clips = finalClips)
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
            translateX = if (snapX) 0f else raw.translateX.coerceIn(-0.9f, 0.9f),
            translateY = if (snapY) 0f else raw.translateY.coerceIn(-0.9f, 0.9f),
            scaleX = raw.scaleX.coerceIn(0.25f, 3.0f),
            scaleY = raw.scaleY.coerceIn(0.25f, 3.0f)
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
        val maxDurationUs = asset?.durationUs?.coerceAtLeast(targetClip.sourceEndUs)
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
}

