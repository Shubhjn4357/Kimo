package com.kimo.features.studio

import android.net.Uri
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.kimo.core.model.EditorTrack
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import com.kimo.core.model.TrackType
import com.kimo.core.timeline.TimelineEngine
import com.kimo.core.visualelements.VisualElement
import com.kimo.design.tokens.KimoHaptics
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.abs

@Composable
internal fun StudioTimelineScrollableTracks(
    state: StudioTimelineCoreState,
    clipCallbacks: StudioTimelineClipCallbacks,
    hostCallbacks: StudioTimelineHostCallbacks,
    dynamicTracks: List<EditorTrack>,
    visualElementLanes: List<List<VisualElement>>,
    assetMap: Map<String, MediaAsset>,
    rulerSpec: DynamicTimelineRulerSpec,
    animatedTrackHeights: List<Dp>,
    animatedRowHeightsPx: List<Float>,
    pinnedTrackIds: Set<String>,
    activeDrag: ActiveClipDragState?,
    activeMagneticSnapUs: Long?,
    trackCanvasWidthDp: Dp,
    leadOffsetDp: Dp,
    trailOffsetDp: Dp,
    verticalCenterPadDp: Dp,
    fullViewportTrackHeightDp: Dp,
    pxPerSecDp: Dp,
    pxPerSecPx: Float,
    rowStepPx: Float,
    rowSpacingPx: Float,
    splitRecoilDp: Dp,
    precisionExpandFraction: Float,
    isRulerZooming: Boolean,
    isLockedFramePrecision: Boolean,
    gestureOwner: TimelineGestureOwner,
    timelineScrollState: ScrollState,
    onToggleLockedFramePrecision: () -> Unit,
    onProgrammaticScrollDelta: (Int) -> Unit,
    onActiveMagneticSnapChange: (Long?) -> Unit,
    onActiveDragChange: (ActiveClipDragState?) -> Unit,
    onClipTrimmingChange: (Boolean) -> Unit
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()
    val latestZoom by rememberUpdatedState(state.timelineZoom)
    val latestOnZoomChange by rememberUpdatedState(hostCallbacks.onZoomChange)
    val latestPlayheadUsProvider by rememberUpdatedState(state.playheadUsProvider)
    val latestProject by rememberUpdatedState(state.project)
    val latestGestureOwner by rememberUpdatedState(gestureOwner)
    val latestIsLockedFramePrecision by rememberUpdatedState(isLockedFramePrecision)
    val latestOnPauseForScrub by rememberUpdatedState(hostCallbacks.onPauseForScrub)
    val latestOnScrubStart by rememberUpdatedState(hostCallbacks.onScrubStart)
    val latestOnScrubToUs by rememberUpdatedState(hostCallbacks.onScrubToUs)
    val latestOnScrubEnd by rememberUpdatedState(hostCallbacks.onScrubEnd)

    val depthTextLanes = remember(state.project.depthTypography, state.project.depthTypographyItems) {
        packDepthTextLanes(state.project.effectiveDepthTypographyItems())
    }
    val showDepthTextLayer = depthTextLanes.isNotEmpty()

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(
                state = timelineScrollState,
                enabled = gestureOwner == TimelineGestureOwner.NONE && activeDrag == null
            )
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val pressedCount = event.changes.count { it.pressed }
                        if (pressedCount >= 2 && latestGestureOwner == TimelineGestureOwner.NONE) {
                            val zoomChange = event.calculateZoom()
                            if (abs(zoomChange - 1f) > 0.008f) {
                                if (latestIsLockedFramePrecision) {
                                    onToggleLockedFramePrecision()
                                }
                                val nextZoom = (latestZoom * zoomChange).coerceIn(0.35f, 4.0f)
                                latestOnZoomChange(nextZoom)
                                val nextPxPerSec = with(density) { (48f * nextZoom).dp.toPx() }
                                val anchoredScroll = playheadUsToScrollPx(
                                    latestPlayheadUsProvider(),
                                    nextPxPerSec
                                ).coerceIn(0, timelineScrollState.maxValue.coerceAtLeast(0))
                                coroutineScope.launch {
                                    onProgrammaticScrollDelta(1)
                                    try {
                                        timelineScrollState.scrollTo(anchoredScroll)
                                    } finally {
                                        onProgrammaticScrollDelta(-1)
                                    }
                                }
                            }
                            event.changes.forEach { it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
    ) {
        Box(
            modifier = Modifier
                .width(trackCanvasWidthDp)
                .padding(vertical = verticalCenterPadDp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(TRACK_ROW_SPACING)) {
                StudioTimelineSecondsRuler(
                    rulerEndSec = rulerSpec.rulerEndSec,
                    majorStepSec = rulerSpec.majorStepSec,
                    showHalfTicks = rulerSpec.showHalfSecondTicks,
                    totalSec = rulerSpec.canvasDurationSec,
                    leadOffsetDp = leadOffsetDp,
                    pxPerSecDp = pxPerSecDp,
                    gestureOwner = gestureOwner,
                    precisionExpandFraction = precisionExpandFraction,
                    isRulerZooming = isRulerZooming
                )

                activeDrag?.let { drag ->
                    StudioTimelineDropLane(
                        isActive = drag.targetRowIndex == DRAG_TARGET_NEW_LAYER_ABOVE,
                        leadOffsetDp = leadOffsetDp,
                        trailOffsetDp = trailOffsetDp,
                        contentDescription = "New layer above",
                        activeLabel = "Release to place on new layer above",
                        idleLabel = "Drag up for new overlay layer",
                        testTag = "timeline_drop_lane_above"
                    )
                }

                visualElementLanes.forEachIndexed { laneIdx, laneItems ->
                    key("props_lane_$laneIdx") {
                        val laneSnapTargetsProvider = remember(latestProject, latestPlayheadUsProvider) {
                            { excludeElementId: String ->
                                collectTimelineSnapTargetsUs(
                                    project = latestProject,
                                    playheadUs = latestPlayheadUsProvider(),
                                    includePlayhead = true,
                                    excludeVisualElementId = excludeElementId
                                )
                            }
                        }
                        VisualElementTimelineLayerRow(
                            laneElements = laneItems,
                            allElements = state.project.visualElements,
                            selectedElementId = state.selectedVisualElementId,
                            totalDurationUs = state.totalDurationUs,
                            canvasWidth = trackCanvasWidthDp,
                            leadOffsetDp = leadOffsetDp,
                            pxPerSecDp = pxPerSecDp,
                            pxPerSecPx = pxPerSecPx,
                            hapticsEnabled = state.hapticsEnabled,
                            snapEnabled = state.snapEnabled,
                            snapTargetsProvider = laneSnapTargetsProvider,
                            onMagneticSnapChanged = onActiveMagneticSnapChange,
                            onSelectElement = { el -> hostCallbacks.onSelectVisualElementLayer?.invoke(el) },
                            onUpdateElements = { updated, desc -> hostCallbacks.onUpdateVisualElements?.invoke(updated, desc) }
                        )
                    }
                }

                depthTextLanes.forEachIndexed { laneIdx, laneItems ->
                    key("depth_text_layer_$laneIdx") {
                        val depthSnapTargets = remember(state.project, state.playheadUs) {
                            collectTimelineSnapTargetsUs(
                                project = state.project,
                                playheadUs = state.playheadUs,
                                includePlayhead = true,
                                excludeDepthText = true
                            )
                        }
                        DepthTextTimelineLayerRow(
                            laneItems = laneItems,
                            selectedDepthTextId = state.selectedDepthTextId,
                            totalDurationUs = state.totalDurationUs,
                            canvasWidth = trackCanvasWidthDp,
                            leadOffsetDp = leadOffsetDp,
                            pxPerSecDp = pxPerSecDp,
                            pxPerSecPx = pxPerSecPx,
                            isSelected = state.isDepthTextSelected,
                            hapticsEnabled = state.hapticsEnabled,
                            snapEnabled = state.snapEnabled,
                            snapTargetsUs = depthSnapTargets,
                            onMagneticSnapChanged = onActiveMagneticSnapChange,
                            onSelect = { item ->
                                hostCallbacks.onSelectDepthTextItem?.invoke(item)
                                    ?: hostCallbacks.onSelectDepthTextLayer?.invoke()
                            },
                            onUpdateDepthTypography = { nextSpec -> hostCallbacks.onUpdateDepthTypography?.invoke(nextSpec) }
                        )
                    }
                }

                dynamicTracks.forEachIndexed { rowIndex, track ->
                    key(track.id) {
                        StudioTimelineDynamicTrackRowItem(
                            rowIndex = rowIndex,
                            track = track,
                            dynamicTracks = dynamicTracks,
                            state = state,
                            clipCallbacks = clipCallbacks,
                            hostCallbacks = hostCallbacks,
                            assetMap = assetMap,
                            rowHeight = animatedTrackHeights[rowIndex],
                            animatedRowHeightsPx = animatedRowHeightsPx,
                            pinnedTrackIds = pinnedTrackIds,
                            activeDrag = activeDrag,
                            trackCanvasWidthDp = trackCanvasWidthDp,
                            leadOffsetDp = leadOffsetDp,
                            pxPerSecDp = pxPerSecDp,
                            pxPerSecPx = pxPerSecPx,
                            rowStepPx = rowStepPx,
                            rowSpacingPx = rowSpacingPx,
                            splitRecoilDp = splitRecoilDp,
                            onActiveMagneticSnapChange = onActiveMagneticSnapChange,
                            onActiveDragChange = onActiveDragChange,
                            onClipTrimmingChange = onClipTrimmingChange
                        )
                    }
                }

                activeDrag?.let { drag ->
                    StudioTimelineDropLane(
                        isActive = drag.targetRowIndex == DRAG_TARGET_NEW_LANE_BELOW,
                        leadOffsetDp = leadOffsetDp,
                        trailOffsetDp = trailOffsetDp,
                        contentDescription = "New lane below",
                        activeLabel = "Release to place on new lane below",
                        idleLabel = "Drag down for new lane",
                        testTag = "timeline_drop_lane_below"
                    )
                }
            }

            activeMagneticSnapUs?.let { snapUs ->
                val snapLeftDp = leadOffsetDp + (pxPerSecDp * (snapUs / 1_000_000f))
                val snapLeftPx = with(density) { snapLeftDp.roundToPx() }
                Box(
                    modifier = Modifier
                        .offset { IntOffset(snapLeftPx - 1, 0) }
                        .width(2.dp)
                        .height(fullViewportTrackHeightDp)
                        .background(androidx.compose.ui.graphics.Color(0xFFFACC15))
                        .zIndex(85f)
                        .testTag("timeline_magnetic_snap_guide")
                )
            }
        }
    }
}

@Composable
private fun StudioTimelineDynamicTrackRowItem(
    rowIndex: Int,
    track: EditorTrack,
    dynamicTracks: List<EditorTrack>,
    state: StudioTimelineCoreState,
    clipCallbacks: StudioTimelineClipCallbacks,
    hostCallbacks: StudioTimelineHostCallbacks,
    assetMap: Map<String, MediaAsset>,
    rowHeight: Dp,
    animatedRowHeightsPx: List<Float>,
    pinnedTrackIds: Set<String>,
    activeDrag: ActiveClipDragState?,
    trackCanvasWidthDp: Dp,
    leadOffsetDp: Dp,
    pxPerSecDp: Dp,
    pxPerSecPx: Float,
    rowStepPx: Float,
    rowSpacingPx: Float,
    splitRecoilDp: Dp,
    onActiveMagneticSnapChange: (Long?) -> Unit,
    onActiveDragChange: (ActiveClipDragState?) -> Unit,
    onClipTrimmingChange: (Boolean) -> Unit
) {
    val view = LocalView.current
    val latestProject by rememberUpdatedState(state.project)
    val latestPlayheadUsProvider by rememberUpdatedState(state.playheadUsProvider)
    val latestOnPauseForScrub by rememberUpdatedState(hostCallbacks.onPauseForScrub)
    val latestOnScrubStart by rememberUpdatedState(hostCallbacks.onScrubStart)
    val latestOnScrubToUs by rememberUpdatedState(hostCallbacks.onScrubToUs)
    val latestOnScrubEnd by rememberUpdatedState(hostCallbacks.onScrubEnd)

    val isDraggingFromThisRow = activeDrag?.sourceTrackId == track.id
    val isDropHighlighted = activeDrag?.targetRowIndex == rowIndex &&
        activeDrag.sourceTrackId != track.id
    val rowExpanded = track.id == state.selectedTrackId ||
        track.id in pinnedTrackIds ||
        activeDrag?.targetRowIndex == rowIndex
    TimelineTrackRow(
        track = track,
        rowHeight = rowHeight,
        isExpanded = rowExpanded,
        assetMap = assetMap,
        rowIndex = rowIndex,
        totalRows = dynamicTracks.size,
        rowStepPx = rowStepPx,
        rowHeightsPx = animatedRowHeightsPx,
        rowSpacingPx = rowSpacingPx,
        canvasWidth = trackCanvasWidthDp,
        leadOffsetDp = leadOffsetDp,
        coverPreviewModel = if (track.type == TrackType.VIDEO) state.coverPreviewModel else null,
        showCoverSlot = track.type == TrackType.VIDEO,
        onOpenCoverOptions = hostCallbacks.onOpenCoverOptions,
        onOpenTransitionForClip = clipCallbacks.onOpenTransitionForClip,
        pxPerSecDp = pxPerSecDp,
        pxPerSecPx = pxPerSecPx,
        playheadUsProvider = { latestPlayheadUsProvider() },
        splitCutUs = state.splitCutUs,
        splitRecoilDp = splitRecoilDp,
        selectedClipId = state.selectedClipId,
        isDropHighlighted = isDropHighlighted,
        thumbnailsByAssetId = state.thumbnailsByAssetId,
        waveformsByKey = state.waveformsByKey,
        hapticsEnabled = state.hapticsEnabled,
        snapEnabled = state.snapEnabled,
        snapTargetsProvider = { excludeClipId ->
            collectTimelineSnapTargetsUs(
                project = latestProject,
                playheadUs = latestPlayheadUsProvider(),
                includePlayhead = true,
                excludeClipId = excludeClipId
            )
        },
        onMagneticSnapChanged = onActiveMagneticSnapChange,
        onSelectClip = { clip ->
            if (clip.id == state.selectedClipId) {
                clipCallbacks.onClearSelection()
            } else {
                val clipEndUs = clip.timelineStartUs + TimelineEngine.clipDurationUs(clip)
                val curPlayhead = latestPlayheadUsProvider()
                val seekTarget = if (curPlayhead in clip.timelineStartUs..clipEndUs) null else clip.timelineStartUs
                clipCallbacks.onSelectClip(track.id, clip.id, seekTarget)
            }
        },
        onClearSelection = clipCallbacks.onClearSelection,
        onEnsureSelected = { clip ->
            if (clip.id != state.selectedClipId) {
                clipCallbacks.onSelectClip(track.id, clip.id, null)
            }
        },
        onJumpToKeyframe = { clip, kfOffsetUs ->
            clipCallbacks.onSelectClip(track.id, clip.id, clip.timelineStartUs + kfOffsetUs)
        },
        onDragUpdate = { clip, previewStartUs, targetRowIdx ->
            val clipAsset = assetMap[clip.assetId]
            val thumbModel: Any? = state.thumbnailsByAssetId[clip.assetId]
                ?.firstOrNull()?.let { File(it) }?.takeIf { it.exists() }
                ?: clipAsset?.localPath?.let { File(it) }?.takeIf { it.exists() }
                ?: clipAsset?.takeIf { it.mediaType != MediaType.AUDIO }?.uri?.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
            val candidateTrack = dynamicTracks.getOrNull(targetRowIdx)
            val willStackOverlap = candidateTrack != null &&
                candidateTrack.id != track.id &&
                !candidateTrack.locked &&
                TimelineEngine.areTrackTypesCompatible(track.type, candidateTrack.type) &&
                TimelineEngine.hasTimeOverlap(
                    track = candidateTrack,
                    startUs = previewStartUs,
                    durationUs = TimelineEngine.clipDurationUs(clip),
                    excludeClipId = clip.id
                )
            onActiveDragChange(
                ActiveClipDragState(
                    sourceTrackId = track.id,
                    sourceRowIndex = rowIndex,
                    clipId = clip.id,
                    clipLabel = clip.label.ifBlank { "Clip" },
                    previewModel = thumbModel,
                    targetRowIndex = targetRowIdx,
                    previewStartUs = previewStartUs,
                    willAutoStackOverlap = willStackOverlap
                )
            )
        },
        onDragCommit = { clip, finalStartUs, targetRowIdx ->
            onActiveDragChange(null)
            val createStackAbove = targetRowIdx == DRAG_TARGET_NEW_LAYER_ABOVE
            val createLaneBelow = targetRowIdx == DRAG_TARGET_NEW_LANE_BELOW
            val resolvedTargetId = when {
                createStackAbove -> track.id
                createLaneBelow -> TimelineEngine.AUTO_NEW_LANE_BELOW_TRACK_ID
                else -> dynamicTracks
                    .getOrNull(targetRowIdx.coerceIn(0, dynamicTracks.lastIndex))
                    ?.id ?: track.id
            }
            val snapped = clipCallbacks.onMoveClipAcrossTracks(
                track.id,
                clip.id,
                resolvedTargetId,
                finalStartUs,
                createStackAbove
            )
            if (snapped) {
                KimoHaptics.performSnapTick(view, state.hapticsEnabled)
            }
            snapped
        },
        onDragCancel = { onActiveDragChange(null) },
        modifier = Modifier.zIndex(if (isDraggingFromThisRow) 50f else 1f),
        onReorderClip = { fromIdx, toIdx ->
            clipCallbacks.onReorderClipInTrack(track.id, fromIdx, toIdx)
        },
        onTrimStart = { clip, deltaUs ->
            latestOnPauseForScrub()
            clipCallbacks.onTrimClipStart(track.id, clip.id, deltaUs)
        },
        onTrimEnd = { clip, deltaUs ->
            latestOnPauseForScrub()
            clipCallbacks.onTrimClipEnd(track.id, clip.id, deltaUs)
        },
        onScrubStart = {
            onClipTrimmingChange(true)
            latestOnScrubStart()
        },
        onScrubToUs = { targetUs -> latestOnScrubToUs(targetUs) },
        onScrubEnd = { finalUs ->
            onClipTrimmingChange(false)
            latestOnScrubEnd(finalUs)
        },
        isAudioEnvelopeEditMode = state.isAudioEnvelopeEditMode,
        reversingProgressByClipId = state.reversingProgressByClipId,
        onUpsertVolumeEnvelopePoint = { clip, pointId, timeOffsetUs, gainLinear, recordUndo ->
            clipCallbacks.onUpsertVolumeEnvelopePoint?.invoke(
                track.id,
                clip.id,
                pointId,
                timeOffsetUs,
                gainLinear,
                recordUndo
            )
        },
        onDeleteVolumeEnvelopePoint = { clip, pointId ->
            clipCallbacks.onDeleteVolumeEnvelopePoint?.invoke(track.id, clip.id, pointId)
        },
        trimMode = state.trimMode,
        isCompoundMultiSelectMode = state.isCompoundMultiSelectMode,
        selectedMultiClipIds = state.selectedMultiClipIds,
        onToggleMultiSelectClipId = { clipId -> clipCallbacks.onToggleMultiSelectClipId?.invoke(clipId) },
        onDoubleTapCompoundClip = { clip ->
            if (clip.compoundSpecId != null) {
                clipCallbacks.onEnterCompoundClip?.invoke(track.id, clip.id)
            }
        },
        onSlipDragPreview = { clip, deltaUs -> clipCallbacks.onSlipDragPreview?.invoke(track.id, clip.id, deltaUs) },
        onSlipDragCommit = { clip, deltaUs -> clipCallbacks.onSlipDragCommit?.invoke(track.id, clip.id, deltaUs) },
        onSlipDragCancel = { clipCallbacks.onSlipDragCancel?.invoke() },
        onSlideDragPreview = { clip, deltaUs -> clipCallbacks.onSlideDragPreview?.invoke(track.id, clip.id, deltaUs) },
        onSlideDragCommit = { clip, deltaUs -> clipCallbacks.onSlideDragCommit?.invoke(track.id, clip.id, deltaUs) },
        onSlideDragCancel = { clipCallbacks.onSlideDragCancel?.invoke() },
        onAddInlineClick = {
            when (track.type) {
                TrackType.TEXT -> hostCallbacks.onAddTextClick()
                TrackType.VOICEOVER -> hostCallbacks.onOpenAudioDrawer()
                else -> hostCallbacks.onAddInlineMediaToTrack(track.id)
            }
        }
    )
}
