package com.kimo.features.studio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.kimo.core.model.DepthTypographySpec
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.core.visualelements.VisualElement
import com.kimo.design.components.LocalStudioBorderless
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoPalette
import kotlin.math.roundToInt

internal val OVERLAY_LAYER_TRACK_HEIGHT: Dp = 48.dp
private const val MIN_DEPTH_DURATION_US: Long = 300_000L
private const val MIN_PROP_DURATION_MS: Long = 300L

/**
 * Packs non-overlapping [DepthTypographySpec] items into compact horizontal timeline lanes so
 * multiple Depth Text titles can coexist cleanly without visual collision.
 */
internal fun packDepthTextLanes(items: List<DepthTypographySpec>): List<List<DepthTypographySpec>> {
    val enabled = items.filter { it.enabled && it.headline.isNotBlank() }
    if (enabled.isEmpty()) return emptyList()
    val sorted = enabled.sortedBy { it.startUs }
    val lanes = mutableListOf<MutableList<DepthTypographySpec>>()
    for (item in sorted) {
        val start = item.startUs.coerceAtLeast(0L)
        val targetLane = lanes.firstOrNull { lane ->
            val lastEnd = lane.maxOf { maxOf(it.endUs, it.startUs + MIN_DEPTH_DURATION_US) }
            start >= lastEnd
        }
        if (targetLane != null) {
            targetLane.add(item)
        } else {
            lanes.add(mutableListOf(item))
        }
    }
    return lanes
}

/**
 * Packs non-overlapping [VisualElement] items into compact horizontal timeline lanes.
 * Higher `zIndex` layers appear on top so visual stacking mirrors the preview canvas.
 */
internal fun packVisualElementLanes(elements: List<VisualElement>): List<List<VisualElement>> {
    if (elements.isEmpty()) return emptyList()
    val sorted = elements.sortedWith(
        compareByDescending<VisualElement> { it.zIndex }
            .thenBy { it.startTimeMs }
    )
    val lanes = mutableListOf<MutableList<VisualElement>>()
    for (el in sorted) {
        val elStart = el.startTimeMs.coerceAtLeast(0L)
        val targetLane = lanes.firstOrNull { lane ->
            val lastEnd = lane.maxOf { (it.startTimeMs + it.durationMs.coerceAtLeast(MIN_PROP_DURATION_MS)) }
            elStart >= lastEnd
        }
        if (targetLane != null) {
            targetLane.add(el)
        } else {
            lanes.add(mutableListOf(el))
        }
    }
    return lanes
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun DepthTextTimelineLayerHeader(
    isSelected: Boolean,
    hapticsEnabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    laneIndex: Int = 0,
    onToggleDisableLane: (() -> Unit)? = null
) {
    val view = LocalView.current
    var showMenu by remember { mutableStateOf(false) }
    val tag = if (laneIndex == 0) "timeline_header_depth_text" else "timeline_header_depth_text_$laneIndex"
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(OVERLAY_LAYER_TRACK_HEIGHT)
            .padding(horizontal = 4.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (isSelected) Color(0xFF312E81) else Color(0xFF1A1C24))
            .combinedClickable(
                onClick = {
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                    onClick()
                },
                onLongClick = if (onToggleDisableLane != null) {
                    {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        showMenu = true
                    }
                } else null
            )
            .semantics { contentDescription = "Depth text layer ${laneIndex + 1}" }
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = EditorIcons.Text,
            contentDescription = "Depth text layer ${laneIndex + 1}",
            tint = if (isSelected) Color(0xFFA5B4FC) else Color(0xFF818CF8),
            modifier = Modifier.size(16.dp)
        )
        if (onToggleDisableLane != null) {
            DropdownMenu(
                expanded = showMenu,
                onDismissRequest = { showMenu = false },
                modifier = Modifier.background(KimoPalette.CameraTraySurface)
            ) {
                DropdownMenuItem(
                    text = { Text("Hide depth text", color = Color.White) },
                    leadingIcon = { Icon(EditorIcons.Hidden, contentDescription = null, tint = Color.White.copy(alpha = 0.85f)) },
                    onClick = {
                        showMenu = false
                        onToggleDisableLane()
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun VisualElementsTimelineLayerHeader(
    laneIndex: Int,
    isSelected: Boolean,
    hapticsEnabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isAnyHidden: Boolean = false,
    onToggleLaneVisibility: (() -> Unit)? = null
) {
    val view = LocalView.current
    var showMenu by remember { mutableStateOf(false) }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(OVERLAY_LAYER_TRACK_HEIGHT)
            .padding(horizontal = 4.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (isSelected) Color(0xFF0C4A6E) else Color(0xFF1A1C24))
            .combinedClickable(
                onClick = {
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                    onClick()
                },
                onLongClick = if (onToggleLaneVisibility != null) {
                    {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        showMenu = true
                    }
                } else null
            )
            .semantics { contentDescription = "Props layer ${laneIndex + 1}" }
            .testTag("timeline_header_props_$laneIndex"),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = if (isAnyHidden) EditorIcons.Hidden else EditorIcons.Layers,
            contentDescription = "Props layer ${laneIndex + 1}",
            tint = if (isAnyHidden) Color.White.copy(alpha = 0.38f) else if (isSelected) Color(0xFF7DD3FC) else Color(0xFF38BDF8),
            modifier = Modifier.size(16.dp)
        )
        if (onToggleLaneVisibility != null) {
            DropdownMenu(
                expanded = showMenu,
                onDismissRequest = { showMenu = false },
                modifier = Modifier.background(KimoPalette.CameraTraySurface)
            ) {
                DropdownMenuItem(
                    text = { Text(if (isAnyHidden) "Show props layer" else "Hide props layer", color = Color.White) },
                    leadingIcon = {
                        Icon(
                            if (isAnyHidden) EditorIcons.Visible else EditorIcons.Hidden,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.85f)
                        )
                    },
                    onClick = {
                        showMenu = false
                        onToggleLaneVisibility()
                    }
                )
            }
        }
    }
}

@Composable
internal fun DepthTextTimelineLayerRow(
    laneItems: List<DepthTypographySpec>,
    selectedDepthTextId: String?,
    totalDurationUs: Long,
    canvasWidth: Dp,
    leadOffsetDp: Dp,
    pxPerSecDp: Dp,
    pxPerSecPx: Float,
    isSelected: Boolean,
    hapticsEnabled: Boolean,
    snapEnabled: Boolean = true,
    snapTargetsProvider: () -> List<Long> = { emptyList() },
    onMagneticSnapChanged: (Long?) -> Unit = {},
    onDragActiveChanged: (Boolean) -> Unit = {},
    onSelect: (DepthTypographySpec) -> Unit,
    onUpdateDepthTypography: (DepthTypographySpec) -> Unit,
    modifier: Modifier = Modifier
) {
    val borderless = LocalStudioBorderless.current
    val view = LocalView.current
    val density = LocalDensity.current
    val safeMaxUs = totalDurationUs.coerceAtLeast(MIN_DEPTH_DURATION_US)
    val latestOnUpdate by rememberUpdatedState(onUpdateDepthTypography)
    val latestPxPerSecPx by rememberUpdatedState(pxPerSecPx)
    val latestSnapTargetsProvider by rememberUpdatedState(snapTargetsProvider)
    val latestSnapEnabled by rememberUpdatedState(snapEnabled)
    val latestOnSnapChanged by rememberUpdatedState(onMagneticSnapChanged)
    val latestOnDragActiveChanged by rememberUpdatedState(onDragActiveChanged)
    val latestHapticsEnabled by rememberUpdatedState(hapticsEnabled)
    val snapThresholdUs = computeMagneticSnapThresholdUs(pxPerSecPx, density.density)

    Box(
        modifier = modifier
            .width(canvasWidth)
            .height(OVERLAY_LAYER_TRACK_HEIGHT)
            .background(Color.White.copy(alpha = 0.02f))
    ) {
        laneItems.forEachIndexed { idx, depthTypography ->
            key(depthTypography.id) {
                val itemSelected = isSelected && (selectedDepthTextId == null || selectedDepthTextId == depthTypography.id)
                val startUs = depthTypography.startUs.coerceIn(0L, safeMaxUs - MIN_DEPTH_DURATION_US)
                val endUs = depthTypography.endUs.coerceIn(startUs + MIN_DEPTH_DURATION_US, maxOf(safeMaxUs, startUs + MIN_DEPTH_DURATION_US))
                val durationUs = (endUs - startUs).coerceAtLeast(MIN_DEPTH_DURATION_US)

                var moveDragPx by remember(depthTypography.id, startUs, endUs) { mutableFloatStateOf(0f) }
                var trimStartDragPx by remember(depthTypography.id, startUs, endUs) { mutableFloatStateOf(0f) }
                var trimEndDragPx by remember(depthTypography.id, startUs, endUs) { mutableFloatStateOf(0f) }
                var lastSnappedLineUs by remember(depthTypography.id) { mutableStateOf<Long?>(null) }
                var activeSnapTargets by remember(depthTypography.id) { mutableStateOf<List<Long>>(emptyList()) }

                val latestSpec by rememberUpdatedState(depthTypography)

                val rawMoveStartUs = (startUs + (moveDragPx / pxPerSecPx.coerceAtLeast(1f) * 1_000_000f).toLong())
                    .coerceIn(0L, maxOf(0L, safeMaxUs - durationUs))
                val snappedMoveStartUs = if (moveDragPx != 0f && snapEnabled && activeSnapTargets.isNotEmpty()) {
                    snapSpanMoveMagneticallyUs(rawMoveStartUs, durationUs, activeSnapTargets, snapThresholdUs).snappedUs
                } else rawMoveStartUs
                val effectiveStartUs = when {
                    trimStartDragPx != 0f -> {
                        val raw = (startUs + (trimStartDragPx / pxPerSecPx.coerceAtLeast(1f) * 1_000_000f).toLong())
                            .coerceIn(0L, (endUs - MIN_DEPTH_DURATION_US).coerceAtLeast(0L))
                        if (snapEnabled && activeSnapTargets.isNotEmpty()) snapEdgeMagneticallyUs(raw, activeSnapTargets, snapThresholdUs).snappedUs
                            .coerceIn(0L, (endUs - MIN_DEPTH_DURATION_US).coerceAtLeast(0L)) else raw
                    }
                    moveDragPx != 0f -> snappedMoveStartUs
                    else -> startUs
                }
                val effectiveEndUs = when {
                    trimEndDragPx != 0f -> {
                        val raw = (endUs + (trimEndDragPx / pxPerSecPx.coerceAtLeast(1f) * 1_000_000f).toLong())
                            .coerceIn(startUs + MIN_DEPTH_DURATION_US, maxOf(safeMaxUs, startUs + durationUs))
                        if (snapEnabled && activeSnapTargets.isNotEmpty()) snapEdgeMagneticallyUs(raw, activeSnapTargets, snapThresholdUs).snappedUs
                            .coerceIn(startUs + MIN_DEPTH_DURATION_US, maxOf(safeMaxUs, startUs + durationUs)) else raw
                    }
                    moveDragPx != 0f -> snappedMoveStartUs + durationUs
                    else -> endUs
                }
                val effectiveDurUs = (effectiveEndUs - effectiveStartUs).coerceAtLeast(MIN_DEPTH_DURATION_US)

                val baseLeftDp = leadOffsetDp + pxPerSecDp * (startUs / 1_000_000f)
                val baseWidthDp = (pxPerSecDp * (durationUs / 1_000_000f)).coerceAtLeast(56.dp)
                val baseLeftPx = with(density) { baseLeftDp.roundToPx() }
                val trimHitWidth = if (baseWidthDp >= 96.dp) 48.dp else (baseWidthDp * 0.42f).coerceIn(22.dp, 48.dp)

                val leftDp = leadOffsetDp + pxPerSecDp * (effectiveStartUs / 1_000_000f)
                val rawWidthDp = pxPerSecDp * (effectiveDurUs / 1_000_000f)
                val widthDp = rawWidthDp.coerceAtLeast(56.dp)
                val leftPx = with(density) { leftDp.roundToPx() }
                val visualShiftX = leftPx - baseLeftPx
                val isInteracting = moveDragPx != 0f || trimStartDragPx != 0f || trimEndDragPx != 0f
                val clipTag = if (idx == 0) "timeline_depth_text_clip" else "timeline_depth_text_clip_${depthTypography.id}"
                val trimStartTag = if (idx == 0) "timeline_depth_text_trim_start" else "timeline_depth_text_trim_start_${depthTypography.id}"
                val trimEndTag = if (idx == 0) "timeline_depth_text_trim_end" else "timeline_depth_text_trim_end_${depthTypography.id}"

                Box(
                    modifier = Modifier
                        .offset { IntOffset(baseLeftPx, 0) }
                        .width(baseWidthDp)
                        .fillMaxHeight()
                        .zIndex(if (isInteracting) 20f else if (itemSelected) 10f else 1f)
                        .clickable {
                            KimoHaptics.performSnapTick(view, latestHapticsEnabled)
                            onSelect(latestSpec)
                        }
                        .pointerInput(depthTypography.id, safeMaxUs) {
                            var cachedTargets = emptyList<Long>()
                            detectHorizontalDragGestures(
                                onDragStart = {
                                    cachedTargets = latestSnapTargetsProvider()
                                    activeSnapTargets = cachedTargets
                                    latestOnDragActiveChanged(true)
                                },
                                onDragEnd = {
                                    val deltaUs = ((moveDragPx / latestPxPerSecPx.coerceAtLeast(1f)) * 1_000_000f).toLong()
                                    val cur = latestSpec
                                    val dur = (cur.endUs - cur.startUs).coerceAtLeast(MIN_DEPTH_DURATION_US)
                                    val maxStart = (safeMaxUs - dur).coerceAtLeast(0L)
                                    val rawStart = (cur.startUs + deltaUs).coerceIn(0L, maxStart)
                                    val finalStart = if (latestSnapEnabled) {
                                        val thr = computeMagneticSnapThresholdUs(latestPxPerSecPx, density.density)
                                        snapSpanMoveMagneticallyUs(rawStart, dur, cachedTargets, thr).snappedUs.coerceIn(0L, maxStart)
                                    } else rawStart
                                    lastSnappedLineUs = null
                                    activeSnapTargets = emptyList()
                                    latestOnSnapChanged(null)
                                    latestOnDragActiveChanged(false)
                                    if (finalStart != cur.startUs) {
                                        latestOnUpdate(cur.copy(startUs = finalStart, endUs = finalStart + dur))
                                    } else {
                                        moveDragPx = 0f
                                    }
                                },
                                onDragCancel = {
                                    moveDragPx = 0f
                                    lastSnappedLineUs = null
                                    activeSnapTargets = emptyList()
                                    latestOnSnapChanged(null)
                                    latestOnDragActiveChanged(false)
                                },
                                onHorizontalDrag = { change, dragAmount ->
                                    change.consume()
                                    moveDragPx += dragAmount
                                    if (latestSnapEnabled) {
                                        val cur = latestSpec
                                        val dur = (cur.endUs - cur.startUs).coerceAtLeast(MIN_DEPTH_DURATION_US)
                                        val deltaUs = ((moveDragPx / latestPxPerSecPx.coerceAtLeast(1f)) * 1_000_000f).toLong()
                                        val rawStart = (cur.startUs + deltaUs).coerceIn(0L, maxOf(0L, safeMaxUs - dur))
                                        val thr = computeMagneticSnapThresholdUs(latestPxPerSecPx, density.density)
                                        val snap = snapSpanMoveMagneticallyUs(rawStart, dur, cachedTargets, thr)
                                        if (snap.snapLineUs != lastSnappedLineUs) {
                                            lastSnappedLineUs = snap.snapLineUs
                                            latestOnSnapChanged(snap.snapLineUs)
                                            if (snap.didSnap) KimoHaptics.performSnapTick(view, latestHapticsEnabled)
                                        }
                                    }
                                }
                            )
                        }
                        .testTag(clipTag)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .wrapContentWidth(align = Alignment.Start, unbounded = true)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(9.dp),
                            color = if (itemSelected) Color(0xFF4338CA) else Color(0xFF312E81),
                            border = when {
                                itemSelected -> BorderStroke(1.8.dp, Color(0xFFC7D2FE))
                                !borderless -> BorderStroke(0.9.dp, Color(0xFF818CF8).copy(alpha = 0.55f))
                                else -> null
                            },
                            modifier = Modifier
                                .offset { IntOffset(visualShiftX, 0) }
                                .width(widthDp)
                                .fillMaxHeight()
                                .padding(vertical = 4.dp)
                        ) {
                            Box(modifier = Modifier.fillMaxSize()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 12.dp)
                                ) {
                                    Icon(
                                        imageVector = AppIcons.Sparkle,
                                        contentDescription = null,
                                        tint = Color(0xFFE0E7FF),
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = depthTypography.headline.ifBlank { "Depth Text" },
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .align(Alignment.CenterStart)
                                        .padding(start = 4.dp)
                                        .width(2.5.dp)
                                        .height(14.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = if (itemSelected) 0.92f else 0.45f))
                                )

                                Box(
                                    modifier = Modifier
                                        .align(Alignment.CenterEnd)
                                        .padding(end = 4.dp)
                                        .width(2.5.dp)
                                        .height(14.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = if (itemSelected) 0.92f else 0.45f))
                                )
                            }
                        }
                    }

                    if (itemSelected) {
                        // Stationary Left trim edge hit handle
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .width(trimHitWidth)
                                .fillMaxHeight()
                                .zIndex(25f)
                                .pointerInput("${depthTypography.id}_trim_start", safeMaxUs) {
                                    var cachedTargets = emptyList<Long>()
                                    detectHorizontalDragGestures(
                                        onDragStart = {
                                            cachedTargets = latestSnapTargetsProvider()
                                            activeSnapTargets = cachedTargets
                                            latestOnDragActiveChanged(true)
                                        },
                                        onDragEnd = {
                                            val deltaUs = ((trimStartDragPx / latestPxPerSecPx.coerceAtLeast(1f)) * 1_000_000f).toLong()
                                            val cur = latestSpec
                                            val rawStart = (cur.startUs + deltaUs)
                                                .coerceIn(0L, (cur.endUs - MIN_DEPTH_DURATION_US).coerceAtLeast(0L))
                                            val finalStart = if (latestSnapEnabled) {
                                                val thr = computeMagneticSnapThresholdUs(latestPxPerSecPx, density.density)
                                                snapEdgeMagneticallyUs(rawStart, cachedTargets, thr).snappedUs
                                                    .coerceIn(0L, (cur.endUs - MIN_DEPTH_DURATION_US).coerceAtLeast(0L))
                                            } else rawStart
                                            lastSnappedLineUs = null
                                            activeSnapTargets = emptyList()
                                            latestOnSnapChanged(null)
                                            latestOnDragActiveChanged(false)
                                            if (finalStart != cur.startUs) {
                                                latestOnUpdate(cur.copy(startUs = finalStart))
                                            } else {
                                                trimStartDragPx = 0f
                                            }
                                        },
                                        onDragCancel = {
                                            trimStartDragPx = 0f
                                            lastSnappedLineUs = null
                                            activeSnapTargets = emptyList()
                                            latestOnSnapChanged(null)
                                            latestOnDragActiveChanged(false)
                                        },
                                        onHorizontalDrag = { change, dragAmount ->
                                            change.consume()
                                            trimStartDragPx += dragAmount
                                            if (latestSnapEnabled) {
                                                val cur = latestSpec
                                                val deltaUs = ((trimStartDragPx / latestPxPerSecPx.coerceAtLeast(1f)) * 1_000_000f).toLong()
                                                val rawStart = (cur.startUs + deltaUs).coerceIn(0L, (cur.endUs - MIN_DEPTH_DURATION_US).coerceAtLeast(0L))
                                                val thr = computeMagneticSnapThresholdUs(latestPxPerSecPx, density.density)
                                                val snap = snapEdgeMagneticallyUs(rawStart, cachedTargets, thr)
                                                if (snap.snapLineUs != lastSnappedLineUs) {
                                                    lastSnappedLineUs = snap.snapLineUs
                                                    latestOnSnapChanged(snap.snapLineUs)
                                                    if (snap.didSnap) KimoHaptics.performSnapTick(view, latestHapticsEnabled)
                                                }
                                            }
                                        }
                                    )
                                }
                                .testTag(trimStartTag)
                        )

                        // Stationary Right trim edge hit handle
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .width(trimHitWidth)
                                .fillMaxHeight()
                                .zIndex(25f)
                                .pointerInput("${depthTypography.id}_trim_end", safeMaxUs) {
                                    var cachedTargets = emptyList<Long>()
                                    detectHorizontalDragGestures(
                                        onDragStart = {
                                            cachedTargets = latestSnapTargetsProvider()
                                            activeSnapTargets = cachedTargets
                                            latestOnDragActiveChanged(true)
                                        },
                                        onDragEnd = {
                                            val deltaUs = ((trimEndDragPx / latestPxPerSecPx.coerceAtLeast(1f)) * 1_000_000f).toLong()
                                            val cur = latestSpec
                                            val rawEnd = (cur.endUs + deltaUs)
                                                .coerceIn(cur.startUs + MIN_DEPTH_DURATION_US, maxOf(safeMaxUs, cur.endUs))
                                            val finalEnd = if (latestSnapEnabled) {
                                                val thr = computeMagneticSnapThresholdUs(latestPxPerSecPx, density.density)
                                                snapEdgeMagneticallyUs(rawEnd, cachedTargets, thr).snappedUs
                                                    .coerceIn(cur.startUs + MIN_DEPTH_DURATION_US, maxOf(safeMaxUs, cur.endUs))
                                            } else rawEnd
                                            lastSnappedLineUs = null
                                            activeSnapTargets = emptyList()
                                            latestOnSnapChanged(null)
                                            latestOnDragActiveChanged(false)
                                            if (finalEnd != cur.endUs) {
                                                latestOnUpdate(cur.copy(endUs = finalEnd))
                                            } else {
                                                trimEndDragPx = 0f
                                            }
                                        },
                                        onDragCancel = {
                                            trimEndDragPx = 0f
                                            lastSnappedLineUs = null
                                            activeSnapTargets = emptyList()
                                            latestOnSnapChanged(null)
                                            latestOnDragActiveChanged(false)
                                        },
                                        onHorizontalDrag = { change, dragAmount ->
                                            change.consume()
                                            trimEndDragPx += dragAmount
                                            if (latestSnapEnabled) {
                                                val cur = latestSpec
                                                val deltaUs = ((trimEndDragPx / latestPxPerSecPx.coerceAtLeast(1f)) * 1_000_000f).toLong()
                                                val rawEnd = (cur.endUs + deltaUs).coerceIn(cur.startUs + MIN_DEPTH_DURATION_US, maxOf(safeMaxUs, cur.endUs))
                                                val thr = computeMagneticSnapThresholdUs(latestPxPerSecPx, density.density)
                                                val snap = snapEdgeMagneticallyUs(rawEnd, cachedTargets, thr)
                                                if (snap.snapLineUs != lastSnappedLineUs) {
                                                    lastSnappedLineUs = snap.snapLineUs
                                                    latestOnSnapChanged(snap.snapLineUs)
                                                    if (snap.didSnap) KimoHaptics.performSnapTick(view, latestHapticsEnabled)
                                                }
                                            }
                                        }
                                    )
                                }
                                .testTag(trimEndTag)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun VisualElementTimelineLayerRow(
    laneElements: List<VisualElement>,
    allElements: List<VisualElement>,
    selectedElementId: String?,
    totalDurationUs: Long,
    canvasWidth: Dp,
    leadOffsetDp: Dp,
    pxPerSecDp: Dp,
    pxPerSecPx: Float,
    hapticsEnabled: Boolean,
    snapEnabled: Boolean = true,
    snapTargetsProvider: (excludeElementId: String) -> List<Long> = { emptyList() },
    onMagneticSnapChanged: (Long?) -> Unit = {},
    onDragActiveChanged: (Boolean) -> Unit = {},
    onSelectElement: (VisualElement) -> Unit,
    onUpdateElements: (List<VisualElement>, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val borderless = LocalStudioBorderless.current
    val view = LocalView.current
    val density = LocalDensity.current
    val safeMaxMs = (totalDurationUs / 1_000L).coerceAtLeast(MIN_PROP_DURATION_MS)
    val latestAll by rememberUpdatedState(allElements)
    val latestOnUpdate by rememberUpdatedState(onUpdateElements)
    val latestPxPerSecPx by rememberUpdatedState(pxPerSecPx)
    val latestSnapTargetsProvider by rememberUpdatedState(snapTargetsProvider)
    val latestSnapEnabled by rememberUpdatedState(snapEnabled)
    val latestOnSnapChanged by rememberUpdatedState(onMagneticSnapChanged)
    val latestOnDragActiveChanged by rememberUpdatedState(onDragActiveChanged)
    val latestHapticsEnabled by rememberUpdatedState(hapticsEnabled)
    val snapThresholdUs = computeMagneticSnapThresholdUs(pxPerSecPx, density.density)

    Box(
        modifier = modifier
            .width(canvasWidth)
            .height(OVERLAY_LAYER_TRACK_HEIGHT)
            .background(Color.White.copy(alpha = 0.02f))
    ) {
        laneElements.forEach { el ->
            key(el.id) {
                val isSelected = el.id == selectedElementId
                val startMs = el.startTimeMs.coerceIn(0L, maxOf(0L, safeMaxMs - MIN_PROP_DURATION_MS))
                val durMs = el.durationMs.coerceAtLeast(MIN_PROP_DURATION_MS)
                val endMs = startMs + durMs
                var moveDragPx by remember(el.id, startMs, durMs) { mutableFloatStateOf(0f) }
                var trimStartDragPx by remember(el.id, startMs, durMs) { mutableFloatStateOf(0f) }
                var trimEndDragPx by remember(el.id, startMs, durMs) { mutableFloatStateOf(0f) }
                var lastSnappedLineUs by remember(el.id) { mutableStateOf<Long?>(null) }
                var activeSnapTargets by remember(el.id) { mutableStateOf<List<Long>>(emptyList()) }

                val rawMoveStartMs = (startMs + (moveDragPx / pxPerSecPx.coerceAtLeast(1f) * 1000f).toLong())
                    .coerceIn(0L, maxOf(0L, safeMaxMs - durMs))
                val snappedMoveStartMs = if (moveDragPx != 0f && snapEnabled && activeSnapTargets.isNotEmpty()) {
                    (snapSpanMoveMagneticallyUs(rawMoveStartMs * 1_000L, durMs * 1_000L, activeSnapTargets, snapThresholdUs).snappedUs / 1_000L)
                        .coerceIn(0L, maxOf(0L, safeMaxMs - durMs))
                } else rawMoveStartMs
                val effStartMs = when {
                    trimStartDragPx != 0f -> {
                        val raw = (startMs + (trimStartDragPx / pxPerSecPx.coerceAtLeast(1f) * 1000f).toLong())
                            .coerceIn(0L, (endMs - MIN_PROP_DURATION_MS).coerceAtLeast(0L))
                        if (snapEnabled && activeSnapTargets.isNotEmpty()) (snapEdgeMagneticallyUs(raw * 1_000L, activeSnapTargets, snapThresholdUs).snappedUs / 1_000L)
                            .coerceIn(0L, (endMs - MIN_PROP_DURATION_MS).coerceAtLeast(0L)) else raw
                    }
                    moveDragPx != 0f -> snappedMoveStartMs
                    else -> startMs
                }
                val effEndMs = when {
                    trimEndDragPx != 0f -> {
                        val raw = (endMs + (trimEndDragPx / pxPerSecPx.coerceAtLeast(1f) * 1000f).toLong())
                            .coerceIn(startMs + MIN_PROP_DURATION_MS, maxOf(safeMaxMs, endMs))
                        if (snapEnabled && activeSnapTargets.isNotEmpty()) (snapEdgeMagneticallyUs(raw * 1_000L, activeSnapTargets, snapThresholdUs).snappedUs / 1_000L)
                            .coerceIn(startMs + MIN_PROP_DURATION_MS, maxOf(safeMaxMs, endMs)) else raw
                    }
                    moveDragPx != 0f -> snappedMoveStartMs + durMs
                    else -> endMs
                }
                val effDurMs = (effEndMs - effStartMs).coerceAtLeast(MIN_PROP_DURATION_MS)

                val latestEl by rememberUpdatedState(el)
                val baseLeftDp = leadOffsetDp + pxPerSecDp * (startMs / 1000f)
                val baseWidthDp = (pxPerSecDp * (durMs / 1000f)).coerceAtLeast(56.dp)
                val baseLeftPx = with(density) { baseLeftDp.roundToPx() }
                val trimHitWidth = if (baseWidthDp >= 96.dp) 48.dp else (baseWidthDp * 0.42f).coerceIn(22.dp, 48.dp)

                val leftDp = leadOffsetDp + pxPerSecDp * (effStartMs / 1000f)
                val widthDp = (pxPerSecDp * (effDurMs / 1000f)).coerceAtLeast(56.dp)
                val leftPx = with(density) { leftDp.roundToPx() }
                val visualShiftX = leftPx - baseLeftPx
                val isInteracting = moveDragPx != 0f || trimStartDragPx != 0f || trimEndDragPx != 0f
                val accentColor = Color(el.accentColor)
                val bgColor = if (isSelected) Color(0xFF0369A1) else Color(0xFF1E293B)

                Box(
                    modifier = Modifier
                        .offset { IntOffset(baseLeftPx, 0) }
                        .width(baseWidthDp)
                        .fillMaxHeight()
                        .zIndex(if (isInteracting) 20f else if (isSelected) 10f else 1f)
                        .clickable {
                            KimoHaptics.performSnapTick(view, latestHapticsEnabled)
                            onSelectElement(latestEl)
                        }
                        .pointerInput(el.id, safeMaxMs) {
                            var cachedTargets = emptyList<Long>()
                            detectHorizontalDragGestures(
                                onDragStart = {
                                    cachedTargets = latestSnapTargetsProvider(el.id)
                                    activeSnapTargets = cachedTargets
                                    latestOnDragActiveChanged(true)
                                },
                                onDragEnd = {
                                    val deltaMs = ((moveDragPx / latestPxPerSecPx.coerceAtLeast(1f)) * 1000f).toLong()
                                    val cur = latestAll.firstOrNull { it.id == el.id }
                                    lastSnappedLineUs = null
                                    activeSnapTargets = emptyList()
                                    latestOnSnapChanged(null)
                                    latestOnDragActiveChanged(false)
                                    if (cur != null) {
                                        val curDurMs = cur.durationMs.coerceAtLeast(MIN_PROP_DURATION_MS)
                                        val maxStart = (safeMaxMs - curDurMs).coerceAtLeast(0L)
                                        val rawStart = (cur.startTimeMs + deltaMs).coerceIn(0L, maxStart)
                                        val nextStart = if (latestSnapEnabled) {
                                            val thr = computeMagneticSnapThresholdUs(latestPxPerSecPx, density.density)
                                            (snapSpanMoveMagneticallyUs(rawStart * 1_000L, curDurMs * 1_000L, cachedTargets, thr).snappedUs / 1_000L)
                                                .coerceIn(0L, maxStart)
                                        } else rawStart
                                        if (nextStart != cur.startTimeMs) {
                                            val updated = latestAll.map { item ->
                                                if (item.id == el.id) item.copy(startTimeMs = nextStart) else item
                                            }
                                            latestOnUpdate(updated, "Move Prop")
                                        } else {
                                            moveDragPx = 0f
                                        }
                                    } else {
                                        moveDragPx = 0f
                                    }
                                },
                                onDragCancel = {
                                    moveDragPx = 0f
                                    lastSnappedLineUs = null
                                    activeSnapTargets = emptyList()
                                    latestOnSnapChanged(null)
                                    latestOnDragActiveChanged(false)
                                },
                                onHorizontalDrag = { change, dragAmount ->
                                    change.consume()
                                    moveDragPx += dragAmount
                                    if (latestSnapEnabled) {
                                        val cur = latestAll.firstOrNull { it.id == el.id } ?: return@detectHorizontalDragGestures
                                        val curDurMs = cur.durationMs.coerceAtLeast(MIN_PROP_DURATION_MS)
                                        val deltaMs = ((moveDragPx / latestPxPerSecPx.coerceAtLeast(1f)) * 1000f).toLong()
                                        val rawStart = (cur.startTimeMs + deltaMs).coerceIn(0L, maxOf(0L, safeMaxMs - curDurMs))
                                        val thr = computeMagneticSnapThresholdUs(latestPxPerSecPx, density.density)
                                        val snap = snapSpanMoveMagneticallyUs(rawStart * 1_000L, curDurMs * 1_000L, cachedTargets, thr)
                                        if (snap.snapLineUs != lastSnappedLineUs) {
                                            lastSnappedLineUs = snap.snapLineUs
                                            latestOnSnapChanged(snap.snapLineUs)
                                            if (snap.didSnap) KimoHaptics.performSnapTick(view, latestHapticsEnabled)
                                        }
                                    }
                                }
                            )
                        }
                        .testTag("timeline_prop_clip_${el.id}")
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .wrapContentWidth(align = Alignment.Start, unbounded = true)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(9.dp),
                            color = if (el.visible) bgColor else bgColor.copy(alpha = 0.50f),
                            border = when {
                                isSelected -> BorderStroke(1.8.dp, Color(0xFFBAE6FD))
                                !borderless -> BorderStroke(0.9.dp, accentColor.copy(alpha = 0.65f))
                                else -> null
                            },
                            modifier = Modifier
                                .offset { IntOffset(visualShiftX, 0) }
                                .width(widthDp)
                                .fillMaxHeight()
                                .padding(vertical = 4.dp)
                        ) {
                            Box(modifier = Modifier.fillMaxSize()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(accentColor)
                                    )
                                    Text(
                                        text = el.text.ifBlank { el.type.label },
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (el.visible) Color.White else Color.White.copy(alpha = 0.6f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .align(Alignment.CenterStart)
                                        .padding(start = 4.dp)
                                        .width(2.5.dp)
                                        .height(14.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = if (isSelected) 0.92f else 0.45f))
                                )

                                Box(
                                    modifier = Modifier
                                        .align(Alignment.CenterEnd)
                                        .padding(end = 4.dp)
                                        .width(2.5.dp)
                                        .height(14.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = if (isSelected) 0.92f else 0.45f))
                                )
                            }
                        }
                    }

                    if (isSelected) {
                        // Stationary Left trim edge hit handle
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .width(trimHitWidth)
                                .fillMaxHeight()
                                .zIndex(25f)
                                .pointerInput("${el.id}_trim_start", safeMaxMs) {
                                    var cachedTargets = emptyList<Long>()
                                    detectHorizontalDragGestures(
                                        onDragStart = {
                                            cachedTargets = latestSnapTargetsProvider(el.id)
                                            activeSnapTargets = cachedTargets
                                            latestOnDragActiveChanged(true)
                                        },
                                        onDragEnd = {
                                            val deltaMs = ((trimStartDragPx / latestPxPerSecPx.coerceAtLeast(1f)) * 1000f).toLong()
                                            val cur = latestAll.firstOrNull { it.id == el.id }
                                            lastSnappedLineUs = null
                                            activeSnapTargets = emptyList()
                                            latestOnSnapChanged(null)
                                            latestOnDragActiveChanged(false)
                                            if (cur != null) {
                                                val curEnd = cur.startTimeMs + cur.durationMs.coerceAtLeast(MIN_PROP_DURATION_MS)
                                                val rawStart = (cur.startTimeMs + deltaMs)
                                                    .coerceIn(0L, (curEnd - MIN_PROP_DURATION_MS).coerceAtLeast(0L))
                                                val nextStart = if (latestSnapEnabled) {
                                                    val thr = computeMagneticSnapThresholdUs(latestPxPerSecPx, density.density)
                                                    (snapEdgeMagneticallyUs(rawStart * 1_000L, cachedTargets, thr).snappedUs / 1_000L)
                                                        .coerceIn(0L, (curEnd - MIN_PROP_DURATION_MS).coerceAtLeast(0L))
                                                } else rawStart
                                                val nextDur = (curEnd - nextStart).coerceAtLeast(MIN_PROP_DURATION_MS)
                                                if (nextStart != cur.startTimeMs) {
                                                    val updated = latestAll.map { item ->
                                                        if (item.id == el.id) {
                                                            item.copy(startTimeMs = nextStart, durationMs = nextDur)
                                                        } else item
                                                    }
                                                    latestOnUpdate(updated, "Trim Prop")
                                                } else {
                                                    trimStartDragPx = 0f
                                                }
                                            } else {
                                                trimStartDragPx = 0f
                                            }
                                        },
                                        onDragCancel = {
                                            trimStartDragPx = 0f
                                            lastSnappedLineUs = null
                                            activeSnapTargets = emptyList()
                                            latestOnSnapChanged(null)
                                            latestOnDragActiveChanged(false)
                                        },
                                        onHorizontalDrag = { change, dragAmount ->
                                            change.consume()
                                            trimStartDragPx += dragAmount
                                            if (latestSnapEnabled) {
                                                val cur = latestAll.firstOrNull { it.id == el.id } ?: return@detectHorizontalDragGestures
                                                val curEnd = cur.startTimeMs + cur.durationMs.coerceAtLeast(MIN_PROP_DURATION_MS)
                                                val deltaMs = ((trimStartDragPx / latestPxPerSecPx.coerceAtLeast(1f)) * 1000f).toLong()
                                                val rawStart = (cur.startTimeMs + deltaMs).coerceIn(0L, (curEnd - MIN_PROP_DURATION_MS).coerceAtLeast(0L))
                                                val thr = computeMagneticSnapThresholdUs(latestPxPerSecPx, density.density)
                                                val snap = snapEdgeMagneticallyUs(rawStart * 1_000L, cachedTargets, thr)
                                                if (snap.snapLineUs != lastSnappedLineUs) {
                                                    lastSnappedLineUs = snap.snapLineUs
                                                    latestOnSnapChanged(snap.snapLineUs)
                                                    if (snap.didSnap) KimoHaptics.performSnapTick(view, latestHapticsEnabled)
                                                }
                                            }
                                        }
                                    )
                                }
                                .testTag("timeline_prop_trim_start_${el.id}")
                        )

                        // Stationary Right trim edge hit handle
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .width(trimHitWidth)
                                .fillMaxHeight()
                                .zIndex(25f)
                                .pointerInput("${el.id}_trim_end", safeMaxMs) {
                                    var cachedTargets = emptyList<Long>()
                                    detectHorizontalDragGestures(
                                        onDragStart = {
                                            cachedTargets = latestSnapTargetsProvider(el.id)
                                            activeSnapTargets = cachedTargets
                                            latestOnDragActiveChanged(true)
                                        },
                                        onDragEnd = {
                                            val deltaMs = ((trimEndDragPx / latestPxPerSecPx.coerceAtLeast(1f)) * 1000f).toLong()
                                            val cur = latestAll.firstOrNull { it.id == el.id }
                                            lastSnappedLineUs = null
                                            activeSnapTargets = emptyList()
                                            latestOnSnapChanged(null)
                                            latestOnDragActiveChanged(false)
                                            if (cur != null) {
                                                val curEnd = cur.startTimeMs + cur.durationMs.coerceAtLeast(MIN_PROP_DURATION_MS)
                                                val rawEnd = (curEnd + deltaMs)
                                                    .coerceIn(cur.startTimeMs + MIN_PROP_DURATION_MS, maxOf(safeMaxMs, curEnd))
                                                val nextEnd = if (latestSnapEnabled) {
                                                    val thr = computeMagneticSnapThresholdUs(latestPxPerSecPx, density.density)
                                                    (snapEdgeMagneticallyUs(rawEnd * 1_000L, cachedTargets, thr).snappedUs / 1_000L)
                                                        .coerceIn(cur.startTimeMs + MIN_PROP_DURATION_MS, maxOf(safeMaxMs, curEnd))
                                                } else rawEnd
                                                val nextDur = (nextEnd - cur.startTimeMs).coerceAtLeast(MIN_PROP_DURATION_MS)
                                                if (nextDur != cur.durationMs) {
                                                    val updated = latestAll.map { item ->
                                                        if (item.id == el.id) item.copy(durationMs = nextDur) else item
                                                    }
                                                    latestOnUpdate(updated, "Trim Prop")
                                                } else {
                                                    trimEndDragPx = 0f
                                                }
                                            } else {
                                                trimEndDragPx = 0f
                                            }
                                        },
                                        onDragCancel = {
                                            trimEndDragPx = 0f
                                            lastSnappedLineUs = null
                                            activeSnapTargets = emptyList()
                                            latestOnSnapChanged(null)
                                            latestOnDragActiveChanged(false)
                                        },
                                        onHorizontalDrag = { change, dragAmount ->
                                            change.consume()
                                            trimEndDragPx += dragAmount
                                            if (latestSnapEnabled) {
                                                val cur = latestAll.firstOrNull { it.id == el.id } ?: return@detectHorizontalDragGestures
                                                val curEnd = cur.startTimeMs + cur.durationMs.coerceAtLeast(MIN_PROP_DURATION_MS)
                                                val deltaMs = ((trimEndDragPx / latestPxPerSecPx.coerceAtLeast(1f)) * 1000f).toLong()
                                                val rawEnd = (curEnd + deltaMs).coerceIn(cur.startTimeMs + MIN_PROP_DURATION_MS, maxOf(safeMaxMs, curEnd))
                                                val thr = computeMagneticSnapThresholdUs(latestPxPerSecPx, density.density)
                                                val snap = snapEdgeMagneticallyUs(rawEnd * 1_000L, cachedTargets, thr)
                                                if (snap.snapLineUs != lastSnappedLineUs) {
                                                    lastSnappedLineUs = snap.snapLineUs
                                                    latestOnSnapChanged(snap.snapLineUs)
                                                    if (snap.didSnap) KimoHaptics.performSnapTick(view, latestHapticsEnabled)
                                                }
                                            }
                                        }
                                    )
                                }
                                .testTag("timeline_prop_trim_end_${el.id}")
                        )
                    }
                }
            }
        }
    }
}

