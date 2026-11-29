package com.kimo.core.timeline

import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.EditorTrack
import com.kimo.core.model.MediaType
import com.kimo.core.model.TrackType
import com.kimo.core.model.TransformSpec
import java.util.UUID
import kotlin.math.abs

class TimelineCommandStack(private val maxDepth: Int = 60) {
    private val undoStack = ArrayDeque<EditorProject>()
    private val redoStack = ArrayDeque<EditorProject>()

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    fun pushBeforeEdit(snapshot: EditorProject) {
        if (undoStack.lastOrNull() == snapshot) return
        undoStack.addLast(snapshot)
        while (undoStack.size > maxDepth) {
            undoStack.removeFirst()
        }
        redoStack.clear()
    }

    fun undo(current: EditorProject): EditorProject? {
        if (undoStack.isEmpty()) return null
        val previous = undoStack.removeLast()
        redoStack.addLast(current)
        return previous
    }

    fun redo(current: EditorProject): EditorProject? {
        if (redoStack.isEmpty()) return null
        val next = redoStack.removeLast()
        undoStack.addLast(current)
        return next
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

        val updatedTracks = project.tracks.map { t ->
            if (t.id != trackId) t
            else t.copy(
                clips = t.clips.map { clip ->
                    if (clip.id == clipId) clip.copy(timelineStartUs = snap.snappedTimeUs) else clip
                }.sortedBy { it.timelineStartUs }
            )
        }
        val next = project.copy(tracks = updatedTracks)
        return next.copy(durationUs = computeProjectDurationUs(next)) to snap.didSnap
    }

    /**
     * Moves a clip horizontally along its row OR vertically onto another compatible track row,
     * or creates a brand-new stacked layer row on top when [createNewStackAbove] is true.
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

        if (!createNewStackAbove && targetTrackId == sourceTrackId) {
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

        val snap = snapTimeUs(
            candidateUs = newTimelineStartUs,
            project = project,
            excludeClipId = clipId,
            playheadUs = playheadUs,
            snapEnabled = snapEnabled
        )
        val movedClip = clip.copy(timelineStartUs = snap.snappedTimeUs)

        if (createNewStackAbove) {
            val newType = when (sourceTrack.type) {
                TrackType.VIDEO, TrackType.IMAGE, TrackType.OVERLAY -> TrackType.OVERLAY
                TrackType.AUDIO, TrackType.VOICEOVER -> TrackType.AUDIO
                else -> sourceTrack.type
            }
            val existingSameFamily = project.tracks.count { it.type == newType }
            val newTrackId = "track_${newType.name.lowercase()}_${UUID.randomUUID().toString().take(6)}"
            val newTrackName = when (newType) {
                TrackType.OVERLAY -> "Layer ${existingSameFamily + 2}"
                TrackType.TEXT -> "Text ${existingSameFamily + 1}"
                TrackType.AUDIO -> "Audio ${existingSameFamily + 1}"
                else -> "${newType.name.lowercase().replaceFirstChar { it.uppercase() }} ${existingSameFamily + 1}"
            }
            val createdTrack = EditorTrack(
                id = newTrackId,
                name = newTrackName,
                type = newType,
                clips = listOf(movedClip)
            )
            val stripped = project.tracks.map { t ->
                if (t.id == sourceTrackId) t.copy(clips = t.clips.filterNot { it.id == clipId }) else t
            }
            val nextTracks = pruneEmptyDynamicTracks(listOf(createdTrack) + stripped)
            val next = project.copy(tracks = nextTracks)
            return Triple(next.copy(durationUs = computeProjectDurationUs(next)), newTrackId, snap.didSnap)
        }

        val targetTrack = project.tracks.firstOrNull { it.id == targetTrackId }
            ?: return Triple(project, sourceTrackId, false)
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

    fun areTrackTypesCompatible(from: TrackType, to: TrackType): Boolean {
        val visual = setOf(TrackType.VIDEO, TrackType.IMAGE, TrackType.OVERLAY)
        val audio = setOf(TrackType.AUDIO, TrackType.VOICEOVER)
        return when {
            from == to -> true
            from in visual && to in visual -> true
            from in audio && to in audio -> true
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
            TrackType.OVERLAY -> "Layer ${existingCount + 2}"
            TrackType.VIDEO -> "Video ${existingCount + 1}"
            TrackType.TEXT -> "Text ${existingCount + 1}"
            TrackType.AUDIO -> "Audio ${existingCount + 1}"
            TrackType.VOICEOVER -> "Voiceover ${existingCount + 1}"
            else -> "${type.name.lowercase().replaceFirstChar { it.uppercase() }} ${existingCount + 1}"
        }
        val newTrack = EditorTrack(id = newTrackId, name = name, type = type, clips = emptyList())
        val updatedTracks = if (type == TrackType.OVERLAY || type == TrackType.IMAGE || type == TrackType.TEXT) {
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

        val updatedTracks = project.tracks.map { t ->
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
                        clip.copy(
                            timelineStartUs = (clip.timelineStartUs + appliedDelta).coerceAtLeast(0L),
                            sourceStartUs = newSourceStart
                        )
                    }
                }
            )
        }
        val next = project.copy(tracks = updatedTracks)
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

        val updatedTracks = project.tracks.map { t ->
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
                    clip.copy(sourceEndUs = newSourceEnd)
                }
            )
        }
        val next = project.copy(tracks = updatedTracks)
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
        val firstHalf = clip.copy(sourceEndUs = splitSourceUs)
        val secondHalf = clip.copy(
            id = "clip_${UUID.randomUUID().toString().take(8)}",
            timelineStartUs = playheadUs,
            sourceStartUs = splitSourceUs,
            keyframes = clip.keyframes.mapNotNull { kf ->
                val shifted = kf.timeOffsetUs - offsetUs
                if (shifted >= 0L) kf.copy(id = "kf_${UUID.randomUUID().toString().take(6)}", timeOffsetUs = shifted)
                else null
            }
        )

        val updatedTracks = project.tracks.map { t ->
            if (t.id != trackId) t
            else {
                val nextClips = t.clips.flatMap { c ->
                    if (c.id == clipId) listOf(firstHalf, secondHalf) else listOf(c)
                }.sortedBy { it.timelineStartUs }
                t.copy(clips = nextClips)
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

    fun deleteClip(
        project: EditorProject,
        trackId: String,
        clipId: String
    ): EditorProject {
        val track = project.tracks.firstOrNull { it.id == trackId } ?: return project
        if (track.locked) return project
        val updatedTracks = project.tracks.map { t ->
            if (t.id != trackId) t
            else t.copy(clips = t.clips.filterNot { it.id == clipId })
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
        val clamped = newSpeed.coerceIn(0.25f, 4.0f)
        val updatedTracks = project.tracks.map { t ->
            if (t.id != trackId) t
            else t.copy(clips = t.clips.map { c -> if (c.id == clipId) c.copy(speed = clamped) else c })
        }
        val next = project.copy(tracks = updatedTracks)
        return next.copy(durationUs = computeProjectDurationUs(next))
    }

    fun addTextOverlayClip(
        project: EditorProject,
        text: String,
        startUs: Long,
        durationUs: Long = 3_500_000L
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
            transform = TransformSpec()
        )
        val hasTextTrack = project.tracks.any { it.type == TrackType.TEXT }
        val updatedTracks = if (hasTextTrack) {
            project.tracks.map { t ->
                if (t.type == TrackType.TEXT) {
                    t.copy(clips = (t.clips + textClip).sortedBy { it.timelineStartUs })
                } else {
                    t
                }
            }
        } else {
            project.tracks
        }
        val next = project.copy(tracks = updatedTracks)
        return next.copy(durationUs = computeProjectDurationUs(next)) to newClipId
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
}
