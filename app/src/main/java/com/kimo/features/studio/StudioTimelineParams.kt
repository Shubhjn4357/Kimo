package com.kimo.features.studio

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kimo.core.model.DepthTypographySpec
import com.kimo.core.model.EasingSpec
import com.kimo.core.model.EditorProject
import com.kimo.core.model.EditorTrack
import com.kimo.core.model.KeyframeProperty
import com.kimo.core.model.TimelineMarker
import com.kimo.core.model.TimelineMarkerType
import com.kimo.core.model.TimelineTrimMode
import com.kimo.core.visualelements.VisualElement

internal val COMPACT_TRACK_HEIGHT = 48.dp
internal val EXPANDED_TRACK_HEIGHT = 56.dp
internal val TRACK_ROW_SPACING = 3.dp
internal val TRACK_HEADER_WIDTH = 48.dp

internal data class ActiveClipDragState(
    val sourceTrackId: String,
    val sourceRowIndex: Int,
    val clipId: String,
    val clipLabel: String,
    val previewModel: Any?,
    val targetRowIndex: Int,
    val previewStartUs: Long,
    val willAutoStackOverlap: Boolean = false
)

internal enum class TimelineGestureOwner {
    NONE,
    POSITION_BAR,
    RULER_DRAG
}

@Immutable
data class StudioTimelineCoreState(
    val project: EditorProject,
    val playheadUs: Long = 0L,
    val totalDurationUs: Long,
    val selectedTrackId: String?,
    val selectedClipId: String?,
    val timelineZoom: Float,
    val thumbnailsByAssetId: Map<String, List<String>>,
    val hapticsEnabled: Boolean,
    val isPlaying: Boolean = false,
    val waveformsByKey: Map<String, List<Float>> = emptyMap(),
    val coverPreviewModel: Any? = null,
    val splitPulseNonce: Int = 0,
    val splitCutUs: Long = -1L,
    val playheadUsProvider: () -> Long = { playheadUs },
    val snapEnabled: Boolean = true,
    val rippleEnabled: Boolean = false,
    val isAudioEnvelopeEditMode: Boolean = false,
    val reversingProgressByClipId: Map<String, Float> = emptyMap(),
    val trimMode: TimelineTrimMode = TimelineTrimMode.NORMAL,
    val isCompoundMultiSelectMode: Boolean = false,
    val selectedMultiClipIds: Set<String> = emptySet(),
    val compoundBreadcrumbLabels: List<Pair<String, String>> = emptyList(),
    val beatSnapEnabled: Boolean = true,
    val simpleStudioMode: Boolean = false,
    val isStoryboardMode: Boolean = false,
    val externalLockedFramePrecision: Boolean? = null,
    val showInlineModesButton: Boolean = false,
    val isDepthTextSelected: Boolean = false,
    val selectedDepthTextId: String? = null,
    val selectedVisualElementId: String? = null
)

@Immutable
class StudioTimelineClipCallbacks(
    val onSelectClip: (trackId: String, clipId: String, seekStartUs: Long?) -> Unit,
    val onMoveClipAcrossTracks: (
        sourceTrackId: String,
        clipId: String,
        targetTrackId: String,
        newStartUs: Long,
        createNewStackAbove: Boolean
    ) -> Boolean,
    val onReorderClipInTrack: (trackId: String, fromIndex: Int, toIndex: Int) -> Unit,
    val onTrimClipStart: (trackId: String, clipId: String, deltaUs: Long) -> Unit,
    val onTrimClipEnd: (trackId: String, clipId: String, deltaUs: Long) -> Unit,
    val onAddKeyframeAtPlayhead: (KeyframeProperty, Float, EasingSpec) -> Unit,
    val onRemoveKeyframesNearPlayhead: () -> Unit,
    val onToggleKeyframeAtPlayhead: () -> Unit = {},
    val onOpenTransitionForClip: ((trackId: String, clipId: String) -> Unit)? = null,
    val onClearSelection: () -> Unit = {},
    val selectionActionBar: (@Composable () -> Unit)? = null,
    val onDuplicateSelectedClip: (() -> Unit)? = null,
    val onReplaceSelectedClip: (() -> Unit)? = null,
    val onShiftClipLayerOrder: ((Boolean) -> Unit)? = null,
    val onDeleteSelectedClip: (() -> Unit)? = null,
    val onSlipDragPreview: ((trackId: String, clipId: String, deltaUs: Long) -> Unit)? = null,
    val onSlipDragCommit: ((trackId: String, clipId: String, deltaUs: Long) -> Unit)? = null,
    val onSlipDragCancel: (() -> Unit)? = null,
    val onSlideDragPreview: ((trackId: String, clipId: String, deltaUs: Long) -> Unit)? = null,
    val onSlideDragCommit: ((trackId: String, clipId: String, deltaUs: Long) -> Unit)? = null,
    val onSlideDragCancel: (() -> Unit)? = null,
    val onUpsertVolumeEnvelopePoint: ((trackId: String, clipId: String, pointId: String?, timeOffsetUs: Long, gainLinear: Float, recordUndo: Boolean) -> Unit)? = null,
    val onDeleteVolumeEnvelopePoint: ((trackId: String, clipId: String, pointId: String) -> Unit)? = null,
    val onToggleCompoundMultiSelectMode: ((Boolean) -> Unit)? = null,
    val onToggleMultiSelectClipId: ((String) -> Unit)? = null,
    val onCreateCompoundFromMultiSelect: (() -> Unit)? = null,
    val onEnterCompoundClip: ((trackId: String, clipId: String) -> Unit)? = null,
    val onUngroupCompoundClip: ((trackId: String, clipId: String) -> Unit)? = null,
    val onJumpToCompoundBreadcrumb: ((Int) -> Unit)? = null,
    val onExitCompoundScope: (() -> Unit)? = null,
    val onUngroupActiveCompound: (() -> Unit)? = null
)

@Immutable
class StudioTimelineHostCallbacks(
    val onZoomChange: (Float) -> Unit,
    val onSeekToUs: (Long) -> Unit,
    val onToggleTrackVisibility: (String) -> Unit,
    val onToggleTrackMute: (String) -> Unit,
    val onToggleTrackLock: (String) -> Unit,
    val onAddInlineMediaToTrack: (trackId: String) -> Unit,
    val onStackMediaOnNewLayer: () -> Unit,
    val onAddTextClick: () -> Unit,
    val onOpenAudioDrawer: () -> Unit,
    val onOpenCoverOptions: () -> Unit = {},
    val onPauseForScrub: () -> Unit = {},
    val onScrubStart: () -> Unit = { onPauseForScrub() },
    val onScrubToUs: (Long) -> Unit = onSeekToUs,
    val onScrubEnd: (Long) -> Unit = { finalUs ->
        onPauseForScrub()
        onSeekToUs(finalUs)
    },
    val onClipDragActiveChanged: (Boolean) -> Unit = {},
    val onToggleSnap: ((Boolean) -> Unit)? = null,
    val onToggleRipple: ((Boolean) -> Unit)? = null,
    val onToggleAudioEnvelopeEditMode: ((Boolean) -> Unit)? = null,
    val onAddMarkerAtUs: ((Long) -> Unit)? = null,
    val onUpdateMarker: ((markerId: String, label: String, colorHex: Long, type: TimelineMarkerType) -> Unit)? = null,
    val onDeleteMarker: ((markerId: String) -> Unit)? = null,
    val onTrimModeChange: ((TimelineTrimMode) -> Unit)? = null,
    val onToggleBeatSnap: ((Boolean) -> Unit)? = null,
    val onToggleBeatMarkerAtPlayhead: ((Long) -> Unit)? = null,
    val onMoveBeatMarker: ((String, String, Int, Long) -> Unit)? = null,
    val onToggleStoryboardMode: (() -> Unit)? = null,
    val onToggleExternalLockedFramePrecision: (() -> Unit)? = null,
    val onSelectDepthTextLayer: (() -> Unit)? = null,
    val onSelectDepthTextItem: ((DepthTypographySpec) -> Unit)? = null,
    val onUpdateDepthTypography: ((DepthTypographySpec) -> Unit)? = null,
    val onDisableDepthTypographyItems: ((Set<String>) -> Unit)? = null,
    val onMoveTrackLayer: ((trackId: String, moveUp: Boolean) -> Unit)? = null,
    val onSelectVisualElementLayer: ((VisualElement) -> Unit)? = null,
    val onOpenPropsLayerDrawer: (() -> Unit)? = null,
    val onUpdateVisualElements: ((List<VisualElement>, String) -> Unit)? = null
)

internal class StudioTimelineOverlayMetrics(
    val frameRate: Int,
    val frameDurationUs: Long,
    val displayedPlayheadUsProvider: () -> Long,
    val precisionExpandFraction: Float,
    val isHoldPrecisionExpanded: Boolean,
    val isLockedFramePrecision: Boolean,
    val isFramePrecisionExpanded: Boolean,
    val isPlayheadScrubbing: Boolean,
    val isFilmstripScrolling: Boolean,
    val isRulerZooming: Boolean,
    val gestureOwner: TimelineGestureOwner,
    val pxPerSecPx: Float,
    val halfViewportPx: Float,
    val viewportWidthDp: Dp,
    val verticalCenterPadDp: Dp,
    val fullViewportTrackHeightDp: Dp,
    val timelineScrollState: ScrollState,
    val visibleKeyframeTimestampsUs: List<Long>,
    val snapFlashAlpha: Animatable<Float, AnimationVector1D>,
    val splitFlashAlpha: Animatable<Float, AnimationVector1D>,
    val dynamicTracks: List<EditorTrack>
)

internal class StudioTimelineOverlayActions(
    val setGestureOwner: (TimelineGestureOwner) -> Unit,
    val setRulerZooming: (Boolean) -> Unit,
    val setHoldPrecisionExpanded: (Boolean) -> Unit,
    val setPlayheadScrubbing: (Boolean) -> Unit,
    val setScrubbingPlayheadUs: (Long) -> Unit,
    val getScrubbingPlayheadUs: () -> Long,
    val toggleLockedFramePrecision: () -> Unit,
    val onEditMarker: (TimelineMarker) -> Unit,
    val onResetProgrammaticScroll: (Int) -> Unit,
    val onZoomAnchorRequested: (Long) -> Unit
)

internal fun formatTimelineClock(timeUs: Long): String {
    val totalMs = (timeUs / 1000L).coerceAtLeast(0L)
    val mins = totalMs / 60_000L
    val secs = (totalMs % 60_000L) / 1000L
    val tenths = (totalMs % 1000L) / 100L
    return String.format("%02d:%02d.%01d", mins, secs, tenths)
}
