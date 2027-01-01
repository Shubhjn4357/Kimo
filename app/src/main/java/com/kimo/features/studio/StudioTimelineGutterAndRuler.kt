package com.kimo.features.studio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.minimumInteractiveComponentSize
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
import android.graphics.Paint as AndroidPaint
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

@Composable
internal fun StudioTimelineTrackGutter(
    dynamicTracks: List<EditorTrack>,
    visualElementLanes: List<List<VisualElement>>,
    depthTextLanes: List<List<com.kimo.core.model.DepthTypographySpec>> = emptyList(),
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
    onMoveTrackLayer: ((trackId: String, moveUp: Boolean) -> Unit)? = null,
    allVisualElements: List<VisualElement> = emptyList(),
    onUpdateVisualElements: ((List<VisualElement>, String) -> Unit)? = null,
    onUpdateDepthTypography: ((com.kimo.core.model.DepthTypographySpec) -> Unit)? = null,
    onDisableDepthTypographyItems: ((Set<String>) -> Unit)? = null,
    hasActiveDrag: Boolean = false
) {
    Column(
        modifier = Modifier
            .width(TRACK_HEADER_WIDTH)
            .background(Color(0xFF111318))
            .padding(vertical = verticalCenterPadDp),
        verticalArrangement = Arrangement.spacedBy(TRACK_ROW_SPACING)
    ) {
        if (hasActiveDrag) {
            Spacer(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(30.dp)
            )
        }

        visualElementLanes.forEachIndexed { laneIdx, laneItems ->
            val laneHidden = laneItems.any { !it.visible }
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
                },
                isAnyHidden = laneHidden,
                onToggleLaneVisibility = onUpdateVisualElements?.let { updateFn ->
                    {
                        val laneIds = laneItems.mapTo(mutableSetOf()) { it.id }
                        val nextVisible = laneHidden
                        val updated = allVisualElements.map { el ->
                            if (el.id in laneIds) el.copy(visible = nextVisible) else el
                        }
                        updateFn(updated, if (nextVisible) "Show Props Layer" else "Hide Props Layer")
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
                    },
                    onToggleDisableLane = (onDisableDepthTypographyItems?.let { disableFn ->
                        {
                            val ids = laneItems.mapTo(mutableSetOf()) { it.id }
                            disableFn(ids)
                        }
                    }) ?: onUpdateDepthTypography?.let { updateDepth ->
                        {
                            laneItems.forEach { item -> updateDepth(item.copy(enabled = false)) }
                        }
                    }
                )
            }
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
                        val leadClip = track.clips.minByOrNull { it.timelineStartUs }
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

        if (hasActiveDrag) {
            Spacer(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(30.dp)
            )
        }
    }
}

@Composable
internal fun StudioTimelineSecondsRuler(
    rulerEndSec: Int,
    majorStepSec: Int,
    showHalfTicks: Boolean,
    totalSec: Float,
    leadOffsetPx: Float,
    pxPerSecPx: Float,
    scrollXPxProvider: () -> Int,
    gestureOwner: TimelineGestureOwner,
    precisionExpandFraction: Float,
    isRulerZooming: Boolean,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    val bgTint = when (gestureOwner) {
        TimelineGestureOwner.RULER_DRAG -> primaryColor.copy(alpha = 0.16f)
        TimelineGestureOwner.POSITION_BAR -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
        TimelineGestureOwner.NONE -> Color.Transparent
    }
    val labelColor = if (isRulerZooming) primaryColor else onSurfaceVariant
    val textSizePx = with(density) { MaterialTheme.typography.labelSmall.fontSize.toPx() }
    val textPaint = androidx.compose.runtime.remember(textSizePx) {
        AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            textAlign = AndroidPaint.Align.LEFT
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(32.dp)
            .graphicsLayer {
                val baseAlpha = if (gestureOwner == TimelineGestureOwner.POSITION_BAR) 0.45f else 1f
                alpha = baseAlpha * (1f - precisionExpandFraction * 1.15f).coerceIn(0f, 1f)
            }
    ) {
        val safePxPerSec = pxPerSecPx.coerceAtLeast(1f)
        val scrollX = scrollXPxProvider().toFloat()
        if (bgTint != Color.Transparent) {
            val contentLeft = (leadOffsetPx - scrollX).coerceAtLeast(0f)
            val contentRight = (leadOffsetPx + totalSec * safePxPerSec - scrollX).coerceAtMost(size.width)
            if (contentRight > contentLeft) {
                drawRoundRect(
                    color = bgTint,
                    topLeft = Offset(contentLeft, 0f),
                    size = Size(contentRight - contentLeft, size.height),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                )
            }
        }

        textPaint.color = labelColor.toArgb()
        textPaint.textSize = textSizePx
        val fm = textPaint.fontMetrics
        val baselineY = size.height * 0.5f - (fm.ascent + fm.descent) * 0.5f
        val minorTickColor = onSurfaceVariant.copy(alpha = 0.50f)
        val halfTickColor = onSurfaceVariant.copy(alpha = 0.34f)
        val minorW = 1.5.dp.toPx()
        val minorH = 7.dp.toPx()
        val halfW = 1.dp.toPx()
        val halfH = 4.dp.toPx()
        val centerY = size.height * 0.5f

        val firstVisibleSec = floor(((0f - leadOffsetPx + scrollX) / safePxPerSec) - 1f)
            .toInt()
            .coerceIn(0, rulerEndSec)
        val lastVisibleSec = ceil(((size.width - leadOffsetPx + scrollX) / safePxPerSec) + 1f)
            .toInt()
            .coerceIn(0, rulerEndSec)

        val safeStep = majorStepSec.coerceAtLeast(1)
        for (sec in firstVisibleSec..lastVisibleSec) {
            val isLastTick = sec == rulerEndSec
            val tickX = leadOffsetPx + sec * safePxPerSec - scrollX
            if (tickX >= -48f && tickX <= size.width + 48f) {
                if (sec % safeStep == 0 || isLastTick) {
                    drawContext.canvas.nativeCanvas.drawText("${sec}s", tickX, baselineY, textPaint)
                } else {
                    drawRoundRect(
                        color = minorTickColor,
                        topLeft = Offset(tickX, centerY - minorH * 0.5f),
                        size = Size(minorW, minorH),
                        cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx())
                    )
                }
            }
            if (!isLastTick && showHalfTicks && sec + 0.5f <= totalSec + 0.15f) {
                val halfX = leadOffsetPx + (sec + 0.5f) * safePxPerSec - scrollX
                if (halfX >= -8f && halfX <= size.width + 8f) {
                    drawRoundRect(
                        color = halfTickColor,
                        topLeft = Offset(halfX, centerY - halfH * 0.5f),
                        size = Size(halfW, halfH),
                        cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx())
                    )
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
    verticalScrollPxProvider: () -> Int,
    hapticsEnabled: Boolean,
    onAddInlineMediaToTrack: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val touchBoxSize = 48.dp
    val floatingAddBtnSize = 36.dp
    val videoRowCenterNoScrollDp = if (primaryVideoRowIndex in animatedTrackHeights.indices) {
        var rowTopDp = verticalCenterPadDp + extraOverlayLayersHeightDp
        for (idx in 0 until primaryVideoRowIndex) {
            rowTopDp += animatedTrackHeights[idx] + TRACK_ROW_SPACING
        }
        rowTopDp + (animatedTrackHeights[primaryVideoRowIndex] / 2f)
    } else {
        viewportHeightDp / 2f
    }
    val baseCenterTopPx = with(density) { (videoRowCenterNoScrollDp - touchBoxSize / 2f).toPx() }
    val minTopPx = with(density) { 2.dp.roundToPx() }
    val maxTopPx = with(density) { (viewportHeightDp - touchBoxSize - 2.dp).coerceAtLeast(2.dp).roundToPx() }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .offset {
                val scrollPx = if (primaryVideoRowIndex in animatedTrackHeights.indices) {
                    verticalScrollPxProvider()
                } else 0
                val y = (baseCenterTopPx - scrollPx).roundToInt().coerceIn(minTopPx, maxOf(minTopPx, maxTopPx))
                IntOffset(0, y)
            }
            .padding(end = 4.dp)
            .minimumInteractiveComponentSize()
            .size(touchBoxSize)
            .clip(RoundedCornerShape(14.dp))
            .clickable {
                KimoHaptics.performSnapTick(view, hapticsEnabled)
                onAddInlineMediaToTrack(primaryVideoTrackId)
            }
            .zIndex(45f)
            .testTag("timeline_floating_quick_add_btn")
    ) {
        Surface(
            shape = RoundedCornerShape(11.dp),
            color = Color.White,
            shadowElevation = 4.dp,
            modifier = Modifier.size(floatingAddBtnSize)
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
