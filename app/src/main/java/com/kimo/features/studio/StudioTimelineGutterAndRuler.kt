package com.kimo.features.studio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import com.kimo.core.model.EditorTrack
import com.kimo.core.model.TrackType
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.visualelements.VisualElement
import com.kimo.design.components.LocalStudioBorderless
import com.kimo.design.tokens.KimoDesign
import com.kimo.design.tokens.KimoHaptics

@Composable
internal fun StudioTimelineTrackGutter(
    dynamicTracks: List<EditorTrack>,
    visualElementLanes: List<List<VisualElement>>,
    depthTextLanes: List<List<com.kimo.core.model.DepthTypographySpec>> = emptyList(),
    showDepthTextLayer: Boolean,
    isDepthTextSelected: Boolean,
    selectedDepthTextId: String? = null,
    selectedTrackId: String?,
    selectedVisualElementId: String?,
    pinnedTrackIds: Set<String>,
    activeDragTargetRowIndex: Int?,
    animatedTrackHeights: List<Dp>,
    verticalCenterPadDp: Dp,
    hapticsEnabled: Boolean,
    onSelectVisualElementLayer: ((VisualElement) -> Unit)?,
    onOpenPropsLayerDrawer: (() -> Unit)?,
    onSelectDepthTextLayer: (() -> Unit)?,
    onSelectDepthTextItem: ((com.kimo.core.model.DepthTypographySpec) -> Unit)? = null,
    onSelectClip: (trackId: String, clipId: String, seekStartUs: Long?) -> Unit,
    onTogglePinTrack: (String) -> Unit,
    onToggleTrackLock: (String) -> Unit,
    onToggleTrackVisibility: (String) -> Unit,
    onToggleTrackMute: (String) -> Unit,
    onMoveTrackLayer: ((trackId: String, moveUp: Boolean) -> Unit)? = null
) {
    Column(
        modifier = Modifier
            .width(TRACK_HEADER_WIDTH)
            .background(Color(0xFF111318))
            .padding(vertical = verticalCenterPadDp),
        verticalArrangement = Arrangement.spacedBy(TRACK_ROW_SPACING)
    ) {
        Spacer(
            modifier = Modifier
                .fillMaxWidth()
                .height(20.dp)
        )

        visualElementLanes.forEachIndexed { laneIdx, laneItems ->
            VisualElementsTimelineLayerHeader(
                laneIndex = laneIdx,
                isSelected = laneItems.any { it.id == selectedVisualElementId },
                hapticsEnabled = hapticsEnabled,
                onClick = {
                    val first = laneItems.firstOrNull()
                    if (first != null && onSelectVisualElementLayer != null) {
                        onSelectVisualElementLayer(first)
                    } else {
                        onOpenPropsLayerDrawer?.invoke()
                    }
                }
            )
        }

        if (depthTextLanes.isNotEmpty()) {
            depthTextLanes.forEachIndexed { laneIdx, laneItems ->
                val laneSelected = isDepthTextSelected && laneItems.any {
                    selectedDepthTextId == null || it.id == selectedDepthTextId
                }
                DepthTextTimelineLayerHeader(
                    laneIndex = laneIdx,
                    isSelected = laneSelected,
                    hapticsEnabled = hapticsEnabled,
                    onClick = {
                        val first = laneItems.firstOrNull()
                        if (first != null && onSelectDepthTextItem != null) {
                            onSelectDepthTextItem(first)
                        } else {
                            onSelectDepthTextLayer?.invoke()
                        }
                    }
                )
            }
        } else if (showDepthTextLayer) {
            DepthTextTimelineLayerHeader(
                isSelected = isDepthTextSelected,
                hapticsEnabled = hapticsEnabled,
                onClick = { onSelectDepthTextLayer?.invoke() }
            )
        }

        dynamicTracks.forEachIndexed { rowIdx, track ->
            key(track.id) {
                val isHoveredTarget = activeDragTargetRowIndex == rowIdx
                val isExpanded = track.id == selectedTrackId ||
                    track.id in pinnedTrackIds ||
                    isHoveredTarget
                CompactTrackHeaderBadge(
                    track = track,
                    rowHeight = animatedTrackHeights[rowIdx],
                    isExpanded = isExpanded,
                    isPinned = track.id in pinnedTrackIds,
                    isHighlighted = isHoveredTarget || track.id == selectedTrackId,
                    hapticsEnabled = hapticsEnabled,
                    onSelectTrack = {
                        val leadClip = track.clips.firstOrNull()
                        if (leadClip != null) {
                            onSelectClip(track.id, leadClip.id, null)
                        }
                    },
                    onTogglePin = { onTogglePinTrack(track.id) },
                    onToggleLock = { onToggleTrackLock(track.id) },
                    onToggleVis = { onToggleTrackVisibility(track.id) },
                    onToggleMute = { onToggleTrackMute(track.id) },
                    canMoveUp = rowIdx > 0 && onMoveTrackLayer != null,
                    canMoveDown = rowIdx < dynamicTracks.lastIndex && onMoveTrackLayer != null,
                    onMoveUp = { onMoveTrackLayer?.invoke(track.id, true) },
                    onMoveDown = { onMoveTrackLayer?.invoke(track.id, false) }
                )
            }
        }
    }
}

@Composable
internal fun StudioTimelineSecondsRuler(
    rulerEndSec: Int,
    majorStepSec: Int,
    showHalfTicks: Boolean,
    totalSec: Float,
    leadOffsetDp: Dp,
    pxPerSecDp: Dp,
    gestureOwner: TimelineGestureOwner,
    precisionExpandFraction: Float,
    isRulerZooming: Boolean
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(20.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Spacer(modifier = Modifier.width(leadOffsetDp))

        Row(
            modifier = Modifier
                .weight(1f)
                .height(20.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(
                    when (gestureOwner) {
                        TimelineGestureOwner.RULER_DRAG ->
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                        TimelineGestureOwner.POSITION_BAR ->
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
                        TimelineGestureOwner.NONE -> Color.Transparent
                    }
                )
                .graphicsLayer {
                    val baseAlpha = if (gestureOwner == TimelineGestureOwner.POSITION_BAR) 0.45f else 1f
                    alpha = baseAlpha * (1f - precisionExpandFraction * 1.15f).coerceIn(0f, 1f)
                },
            verticalAlignment = Alignment.CenterVertically
        ) {
            for (sec in 0..rulerEndSec) {
                val isLastTick = sec == rulerEndSec
                val slotWidthDp = if (isLastTick) 28.dp else pxPerSecDp
                Box(
                    modifier = Modifier.width(slotWidthDp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (sec % majorStepSec == 0 || isLastTick) {
                        Text(
                            text = "${sec}s",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isRulerZooming) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                            softWrap = false
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .width(1.5.dp)
                                .height(7.dp)
                                .clip(RoundedCornerShape(1.dp))
                                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.50f))
                        )
                    }
                    if (!isLastTick && showHalfTicks && sec + 0.5f <= totalSec + 0.15f) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .width(1.dp)
                                .height(4.dp)
                                .clip(RoundedCornerShape(1.dp))
                                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.34f))
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun StudioTimelineDropLane(
    isActive: Boolean,
    leadOffsetDp: Dp,
    trailOffsetDp: Dp,
    contentDescription: String,
    activeLabel: String,
    idleLabel: String,
    testTag: String
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(30.dp)
            .padding(start = leadOffsetDp, end = trailOffsetDp)
            .clip(RoundedCornerShape(7.dp))
            .background(
                if (isActive) KimoDesign.colors.info.copy(alpha = 0.28f)
                else Color.White.copy(alpha = 0.05f)
            )
            .testTag(testTag),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp)
        ) {
            Icon(
                imageVector = AppIcons.Add,
                contentDescription = contentDescription,
                tint = if (isActive) KimoDesign.colors.info else Color.White.copy(alpha = 0.56f),
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = if (isActive) activeLabel else idleLabel,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                color = if (isActive) Color.White else Color.White.copy(alpha = 0.52f),
                maxLines = 1
            )
        }
    }
}

@Composable
internal fun StudioTimelineFloatingQuickAddButton(
    primaryVideoTrackId: String,
    primaryVideoRowIndex: Int,
    animatedTrackHeights: List<Dp>,
    verticalCenterPadDp: Dp,
    extraOverlayLayersHeightDp: Dp,
    viewportHeightDp: Dp,
    verticalScrollPx: Int,
    hapticsEnabled: Boolean,
    onAddInlineMediaToTrack: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val floatingAddBtnSize = 36.dp
    val scrollOffsetDp = with(density) { verticalScrollPx.toDp() }
    val videoRowCenterDp = if (primaryVideoRowIndex in animatedTrackHeights.indices) {
        var rowTopDp = verticalCenterPadDp + 20.dp + TRACK_ROW_SPACING + extraOverlayLayersHeightDp
        for (idx in 0 until primaryVideoRowIndex) {
            rowTopDp += animatedTrackHeights[idx] + TRACK_ROW_SPACING
        }
        rowTopDp + (animatedTrackHeights[primaryVideoRowIndex] / 2f) - scrollOffsetDp
    } else {
        viewportHeightDp / 2f
    }
    val maxTopDp = (viewportHeightDp - floatingAddBtnSize - 4.dp).coerceAtLeast(4.dp)
    val floatingAddTopDp = (videoRowCenterDp - floatingAddBtnSize / 2f).coerceIn(4.dp, maxTopDp)
    val floatingAddOffsetYPx = with(density) { floatingAddTopDp.roundToPx() }

    Surface(
        onClick = {
            KimoHaptics.performSnapTick(view, hapticsEnabled)
            onAddInlineMediaToTrack(primaryVideoTrackId)
        },
        shape = RoundedCornerShape(11.dp),
        color = Color.White,
        shadowElevation = 4.dp,
        modifier = modifier
            .offset { IntOffset(0, floatingAddOffsetYPx) }
            .padding(end = 10.dp)
            .size(floatingAddBtnSize)
            .zIndex(45f)
            .testTag("timeline_floating_quick_add_btn")
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = AppIcons.Add,
                contentDescription = "Add media clip",
                tint = Color(0xFF0A0B0E),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
internal fun StudioTimelineDragFeedbackPill(
    drag: ActiveClipDragState,
    dynamicTracks: List<EditorTrack>,
    modifier: Modifier = Modifier
) {
    val targetTrack = dynamicTracks.getOrNull(drag.targetRowIndex)
    val targetLabel = when {
        drag.targetRowIndex == DRAG_TARGET_NEW_LAYER_ABOVE ->
            "Release ↑ New overlay layer • ${formatTimelineClock(drag.previewStartUs)}"
        drag.targetRowIndex == DRAG_TARGET_NEW_LANE_BELOW ->
            "Release ↓ New separate lane • ${formatTimelineClock(drag.previewStartUs)}"
        targetTrack != null && drag.willAutoStackOverlap ->
            "Overlap on ${targetTrack.name} → Auto new layer • ${formatTimelineClock(drag.previewStartUs)}"
        targetTrack != null && targetTrack.id != drag.sourceTrackId ->
            "Move to ${targetTrack.name} • ${formatTimelineClock(drag.previewStartUs)}"
        targetTrack != null ->
            "↑↓ Change lane • ←→ ${formatTimelineClock(drag.previewStartUs)}"
        else -> "Move ↑↓ lane • ←→ ${formatTimelineClock(drag.previewStartUs)}"
    }
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        shadowElevation = 0.dp,
        border = if (LocalStudioBorderless.current) null else BorderStroke(1.dp, KimoDesign.colors.info.copy(alpha = 0.72f)),
        modifier = modifier
            .zIndex(98f)
            .fillMaxWidth()
            .testTag("timeline_drag_feedback_pill")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            if (drag.previewModel != null) {
                AsyncImage(
                    model = drag.previewModel,
                    contentDescription = drag.clipLabel,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(22.dp)
                        .clip(RoundedCornerShape(4.dp))
                )
            }
            Text(
                text = targetLabel,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = KimoDesign.colors.info,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
