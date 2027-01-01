package com.kimo.features.studio

import androidx.lifecycle.ViewModel
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.MediaType
import com.kimo.core.model.NoiseCleanPreset
import com.kimo.core.model.TrackType
import com.kimo.core.subtitles.SubtitleStyleEngine
import com.kimo.core.timeline.TimelineEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Immutable UI metadata projection for an individual clip placed on a timeline track layer.
 */
data class ClipMetadataUi(
    val clipId: String,
    val trackId: String,
    val trackType: TrackType,
    val assetId: String,
    val displayLabel: String,
    val mediaType: MediaType,
    val timelineStartUs: Long,
    val timelineEndUs: Long,
    val durationUs: Long,
    val sourceStartUs: Long,
    val sourceEndUs: Long,
    val speed: Float,
    val keyframeCount: Int,
    val activeEffectsCount: Int,
    val noiseCleanEnabled: Boolean,
    val noiseCleanPreset: NoiseCleanPreset,
    val volume: Float,
    val muted: Boolean,
    val isMissingAsset: Boolean,
    val thumbnailPaths: List<String>
) {
    fun containsPlayhead(positionUs: Long): Boolean =
        positionUs in timelineStartUs until timelineEndUs.coerceAtLeast(timelineStartUs + 1L)
}

/**
 * Immutable UI state for a single track layer (Video, Overlay, Text, Subtitle, Audio, Voiceover).
 */
data class TrackLayerUiState(
    val trackId: String,
    val name: String,
    val type: TrackType,
    val orderIndex: Int,
    val visible: Boolean,
    val locked: Boolean,
    val muted: Boolean,
    val averageVolume: Float,
    val noiseCleanActive: Boolean,
    val clips: List<ClipMetadataUi>
)

/**
 * Unidirectional reactive state for Kimo Editor's multi-track timeline.
 */
data class MultiTrackTimelineUiState(
    val projectId: String = "",
    val projectName: String = "",
    val frameRateNumerator: Int = 30,
    val trackLayers: List<TrackLayerUiState> = emptyList(),
    val playbackPositionUs: Long = 0L,
    val totalDurationUs: Long = 0L,
    val isPlaying: Boolean = false,
    val zoomLevel: Float = 1.0f,
    val snapEnabled: Boolean = true,
    val selectedTrackId: String? = null,
    val selectedClipId: String? = null,
    val activeSubtitleCueId: String? = null,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val audioCompareBypass: Boolean = false
) {
    val selectedClipMetadata: ClipMetadataUi?
        get() = trackLayers
            .firstOrNull { it.trackId == selectedTrackId }
            ?.clips
            ?.firstOrNull { it.clipId == selectedClipId }

    val activeClipsAtPlayhead: List<ClipMetadataUi>
        get() = trackLayers
            .filter { it.visible }
            .flatMap { it.clips }
            .filter { it.containsPlayhead(playbackPositionUs) }

    val hasVoiceoverTrackClips: Boolean
        get() = trackLayers.any { it.type == TrackType.VOICEOVER && it.clips.isNotEmpty() }
}

/**
 * Dedicated multi-track timeline ViewModel maintaining track layer projections, playback position,
 * per-clip metadata, selection, zoom/snap preferences, and live A/B noise-clean bypass state.
 */
class MultiTrackTimelineViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(MultiTrackTimelineUiState())
    val uiState: StateFlow<MultiTrackTimelineUiState> = _uiState.asStateFlow()

    fun syncProjectState(
        project: EditorProject,
        thumbnailsByAssetId: Map<String, List<String>>,
        missingAssetIds: Set<String>,
        selectedTrackId: String?,
        selectedClipId: String?,
        zoomLevel: Float,
        snapEnabled: Boolean,
        canUndo: Boolean,
        canRedo: Boolean
    ) {
        val assetMap = project.assets.associateBy { it.id }
        val totalDurationUs = TimelineEngine.computeProjectDurationUs(project)

        val layers = project.tracks.mapIndexed { index, track ->
            val clipMetaList = track.clips
                .sortedBy { it.timelineStartUs }
                .map { clip ->
                    val asset = assetMap[clip.assetId]
                    val duration = TimelineEngine.clipDurationUs(clip)
                    val resolvedType = asset?.mediaType ?: when {
                        track.type.isAudioTrack -> MediaType.AUDIO
                        track.type == TrackType.IMAGE || track.type == TrackType.STICKER || track.type == TrackType.GRAPHIC -> MediaType.IMAGE
                        else -> MediaType.VIDEO
                    }
                    ClipMetadataUi(
                        clipId = clip.id,
                        trackId = track.id,
                        trackType = track.type,
                        assetId = clip.assetId,
                        displayLabel = clip.label.ifBlank { asset?.displayName ?: track.name },
                        mediaType = resolvedType,
                        timelineStartUs = clip.timelineStartUs,
                        timelineEndUs = clip.timelineStartUs + duration,
                        durationUs = duration,
                        sourceStartUs = clip.sourceStartUs,
                        sourceEndUs = clip.sourceEndUs,
                        speed = clip.speed,
                        keyframeCount = clip.keyframes.size,
                        activeEffectsCount = clip.effects.count { it.enabled },
                        noiseCleanEnabled = clip.audioEnhancement.noiseCleanEnabled,
                        noiseCleanPreset = clip.audioEnhancement.preset,
                        volume = clip.audioEnhancement.volume,
                        muted = clip.audioEnhancement.muted || track.muted,
                        isMissingAsset = clip.assetId.isNotBlank() &&
                            !clip.assetId.startsWith("text_") &&
                            !clip.assetId.startsWith("subtitle_") &&
                            clip.assetId in missingAssetIds,
                        thumbnailPaths = thumbnailsByAssetId[clip.assetId].orEmpty()
                    )
                }

            val avgVol = if (clipMetaList.isEmpty()) {
                1.0f
            } else {
                clipMetaList.map { it.volume }.average().toFloat()
            }

            TrackLayerUiState(
                trackId = track.id,
                name = track.name,
                type = track.type,
                orderIndex = index,
                visible = track.visible,
                locked = track.locked,
                muted = track.muted,
                averageVolume = avgVol,
                noiseCleanActive = clipMetaList.any { it.noiseCleanEnabled },
                clips = clipMetaList
            )
        }

        _uiState.update { current ->
            val clampedPosition = if (current.projectId != project.id) {
                0L
            } else {
                current.playbackPositionUs.coerceIn(0L, totalDurationUs.coerceAtLeast(0L))
            }
            val activeSubtitle = SubtitleStyleEngine.resolveActiveCue(project.subtitles, clampedPosition)
            current.copy(
                projectId = project.id,
                projectName = project.name,
                frameRateNumerator = project.frameRateNumerator.coerceIn(24, 60),
                trackLayers = layers,
                playbackPositionUs = clampedPosition,
                totalDurationUs = totalDurationUs,
                zoomLevel = zoomLevel.coerceIn(0.35f, 4.0f),
                snapEnabled = snapEnabled,
                selectedTrackId = selectedTrackId,
                selectedClipId = selectedClipId,
                activeSubtitleCueId = activeSubtitle?.id,
                canUndo = canUndo,
                canRedo = canRedo
            )
        }
    }

    fun updatePlaybackPosition(positionUs: Long, subtitles: List<com.kimo.core.model.SubtitleCue> = emptyList()) {
        _uiState.update { current ->
            val clamped = positionUs.coerceIn(0L, current.totalDurationUs.coerceAtLeast(0L))
            val activeSub = if (subtitles.isNotEmpty()) {
                SubtitleStyleEngine.resolveActiveCue(subtitles, clamped)?.id
            } else {
                current.activeSubtitleCueId
            }
            current.copy(
                playbackPositionUs = clamped,
                activeSubtitleCueId = activeSub
            )
        }
    }

    fun setPlaying(playing: Boolean) {
        _uiState.update { it.copy(isPlaying = playing) }
    }

    fun stepFrames(deltaFrames: Int): Long {
        val current = _uiState.value
        val fps = current.frameRateNumerator.coerceAtLeast(24).toLong()
        val deltaUs = (deltaFrames.toLong() * 1_000_000L) / fps
        val next = (current.playbackPositionUs + deltaUs)
            .coerceIn(0L, current.totalDurationUs.coerceAtLeast(0L))
        _uiState.update { it.copy(playbackPositionUs = next, isPlaying = false) }
        return next
    }

    fun selectClip(trackId: String?, clipId: String?) {
        _uiState.update { it.copy(selectedTrackId = trackId, selectedClipId = clipId) }
    }

    fun toggleAudioCompareBypass(): Boolean {
        var next = false
        _uiState.update {
            next = !it.audioCompareBypass
            it.copy(audioCompareBypass = next)
        }
        return next
    }

    fun setAudioCompareBypass(bypass: Boolean) {
        _uiState.update { it.copy(audioCompareBypass = bypass) }
    }

    fun findClipMetadata(clipId: String): ClipMetadataUi? {
        return _uiState.value.trackLayers
            .asSequence()
            .flatMap { it.clips.asSequence() }
            .firstOrNull { it.clipId == clipId }
    }

    companion object {
        fun projectClipSnapshot(
            clip: EditorClip,
            trackId: String,
            trackType: TrackType,
            mediaType: MediaType = MediaType.VIDEO
        ): ClipMetadataUi {
            val dur = TimelineEngine.clipDurationUs(clip)
            return ClipMetadataUi(
                clipId = clip.id,
                trackId = trackId,
                trackType = trackType,
                assetId = clip.assetId,
                displayLabel = clip.label,
                mediaType = mediaType,
                timelineStartUs = clip.timelineStartUs,
                timelineEndUs = clip.timelineStartUs + dur,
                durationUs = dur,
                sourceStartUs = clip.sourceStartUs,
                sourceEndUs = clip.sourceEndUs,
                speed = clip.speed,
                keyframeCount = clip.keyframes.size,
                activeEffectsCount = clip.effects.count { it.enabled },
                noiseCleanEnabled = clip.audioEnhancement.noiseCleanEnabled,
                noiseCleanPreset = clip.audioEnhancement.preset,
                volume = clip.audioEnhancement.volume,
                muted = clip.audioEnhancement.muted,
                isMissingAsset = false,
                thumbnailPaths = emptyList()
            )
        }
    }
}
