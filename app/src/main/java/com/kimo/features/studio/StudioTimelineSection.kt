package com.kimo.features.studio
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.AudioIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.core.ui.icons.MediaIcons

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.runtime.key
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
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
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import com.kimo.core.model.EasingSpec
import com.kimo.core.model.EasingType
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.EditorTrack
import com.kimo.core.model.KeyframeButtonState
import com.kimo.core.model.KeyframeProperty
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import com.kimo.core.model.TrackType
import com.kimo.core.motion.MotionCurveEvaluator
import com.kimo.core.timeline.TimelineEngine
import com.kimo.design.components.StudioBorderlessButton
import com.kimo.design.components.StudioExpressiveButtonGroup
import com.kimo.design.components.StudioIconButton
import com.kimo.design.components.StudioSurfaceCard
import com.kimo.design.tokens.KimoDesign
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoSpacing
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

private val TIMELINE_QUICK_PROPERTIES = listOf(
    KeyframeProperty.OPACITY to "Opacity",
    KeyframeProperty.SCALE to "Scale",
    KeyframeProperty.ROTATION to "Rotate",
    KeyframeProperty.TRANSLATE_X to "Pos X",
    KeyframeProperty.TRANSLATE_Y to "Pos Y"
)

private val COMPACT_TRACK_HEIGHT = 44.dp
private val EXPANDED_TRACK_HEIGHT = 68.dp
private val TRACK_ROW_SPACING = 5.dp
private val TRACK_HEADER_WIDTH = 64.dp
private val TIMELINE_COVER_SLOT_WIDTH = 52.dp
private val TIMELINE_COVER_GAP = 6.dp
private val TIMELINE_COVER_LEAD_OFFSET = TIMELINE_COVER_SLOT_WIDTH + TIMELINE_COVER_GAP

@Composable
private fun trackAccentColor(type: TrackType): Color = when (type) {
    TrackType.VIDEO -> KimoDesign.colors.trackVideo
    TrackType.IMAGE, TrackType.OVERLAY, TrackType.STICKER, TrackType.GRAPHIC -> KimoDesign.colors.trackOverlay
    TrackType.EFFECT, TrackType.ADJUSTMENT -> KimoDesign.colors.trackEffect
    TrackType.TEXT -> KimoDesign.colors.trackText
    TrackType.SUBTITLE -> KimoDesign.colors.trackSubtitle
    TrackType.AUDIO, TrackType.MUSIC, TrackType.SFX -> KimoDesign.colors.trackAudio
    TrackType.VOICEOVER -> KimoDesign.colors.trackVoiceover
}

private data class ActiveClipDragState(
    val sourceTrackId: String,
    val sourceRowIndex: Int,
    val clipId: String,
    val clipLabel: String,
    val previewModel: Any?,
    val targetRowIndex: Int, // -1 means drop to create a new stacked layer on top
    val previewStartUs: Long
)

private enum class TimelineGestureOwner {
    NONE,
    POSITION_BAR,
    RULER_DRAG
}

@Composable
fun StudioTimelineSection(
    project: EditorProject,
    playheadUs: Long,
    totalDurationUs: Long,
    selectedTrackId: String?,
    selectedClipId: String?,
    timelineZoom: Float,
    thumbnailsByAssetId: Map<String, List<String>>,
    hapticsEnabled: Boolean,
    onZoomChange: (Float) -> Unit,
    onSeekToUs: (Long) -> Unit,
    onSelectClip: (trackId: String, clipId: String, seekStartUs: Long?) -> Unit,
    onMoveClipAcrossTracks: (
        sourceTrackId: String,
        clipId: String,
        targetTrackId: String,
        newStartUs: Long,
        createNewStackAbove: Boolean
    ) -> Boolean,
    onReorderClipInTrack: (trackId: String, fromIndex: Int, toIndex: Int) -> Unit,
    onTrimClipStart: (trackId: String, clipId: String, deltaUs: Long) -> Unit,
    onTrimClipEnd: (trackId: String, clipId: String, deltaUs: Long) -> Unit,
    onAddKeyframeAtPlayhead: (KeyframeProperty, Float, EasingSpec) -> Unit,
    onRemoveKeyframesNearPlayhead: () -> Unit,
    onToggleKeyframeAtPlayhead: () -> Unit = {},
    onToggleTrackVisibility: (String) -> Unit,
    onToggleTrackMute: (String) -> Unit,
    onToggleTrackLock: (String) -> Unit,
    onAddInlineMediaToTrack: (trackId: String) -> Unit,
    onStackMediaOnNewLayer: () -> Unit,
    onAddTextClick: () -> Unit,
    onOpenAudioDrawer: () -> Unit,
    waveformsByKey: Map<String, List<Float>> = emptyMap(),
    coverPreviewModel: Any? = null,
    onOpenCoverOptions: () -> Unit = {},
    onOpenTransitionForClip: ((trackId: String, clipId: String) -> Unit)? = null,
    onClearSelection: () -> Unit = {},
    selectionActionBar: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val pxPerSecDp = (48f * timelineZoom).dp
    val pxPerSecPx = with(density) { pxPerSecDp.toPx() }
    val leadOffsetDp = TIMELINE_COVER_LEAD_OFFSET
    val leadOffsetPx = with(density) { leadOffsetDp.toPx() }
    val rowStepPx = with(density) { (COMPACT_TRACK_HEIGHT + TRACK_ROW_SPACING).toPx() }
    val timelineScrollState = rememberScrollState()
    val verticalRowsScroll = rememberScrollState()
    val latestZoom by rememberUpdatedState(timelineZoom)
    val latestOnZoomChange by rememberUpdatedState(onZoomChange)
    val latestPlayheadUs by rememberUpdatedState(playheadUs)
    val latestTotalDurationUs by rememberUpdatedState(totalDurationUs)
    val latestPxPerSecPx by rememberUpdatedState(pxPerSecPx)
    val latestOnSeekToUs by rememberUpdatedState(onSeekToUs)

    var showStackMenu by remember { mutableStateOf(false) }
    var activeDrag by remember { mutableStateOf<ActiveClipDragState?>(null) }
    var pinnedTrackIds by remember(project.id) { mutableStateOf<Set<String>>(emptySet()) }
    var isRulerZooming by remember { mutableStateOf(false) }
    var gestureOwner by remember { mutableStateOf(TimelineGestureOwner.NONE) }
    var isPlayheadScrubbing by remember { mutableStateOf(false) }
    var scrubbingPlayheadUs by remember { mutableLongStateOf(playheadUs) }

    val assetMap = remember(project.assets) { project.assets.associateBy { it.id } }

    // Dynamic layer-by-layer rows: ONLY populated tracks across all 13 track types
    val dynamicTracks = remember(project.tracks) {
        val populated = project.tracks.filter { it.clips.isNotEmpty() }
        val sorted = populated.sortedBy { track ->
            when (track.type) {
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
        }
        if (sorted.isNotEmpty()) {
            sorted
        } else {
            listOfNotNull(project.tracks.firstOrNull { it.type == TrackType.VIDEO } ?: project.tracks.firstOrNull())
        }
    }

    val minCanvasSec = 10f
    val totalSec = (totalDurationUs / 1_000_000f).coerceAtLeast(minCanvasSec)
    val trackCanvasWidthDp: Dp = leadOffsetDp + (pxPerSecDp * (totalSec + 3.5f)).coerceAtLeast(300.dp)

    val selectedClip = remember(project.tracks, selectedTrackId, selectedClipId) {
        project.tracks.firstOrNull { it.id == selectedTrackId }
            ?.clips?.firstOrNull { it.id == selectedClipId }
    }
    var quickKfProperty by remember(selectedClipId) { mutableStateOf(TIMELINE_QUICK_PROPERTIES.first()) }
    var showKeyframeStrip by remember(project.id) { mutableStateOf(false) }

    StudioSurfaceCard(modifier = modifier.fillMaxWidth()) {
        // Compact header: Timecode | Layer count | + Stack Layer | Zoom cycle
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = formatTimelineClock(playheadUs),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    softWrap = false
                )
                Text(
                    text = "/ ${formatTimelineClock(totalDurationUs)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false
                )
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                ) {
                    Text(
                        text = "${dynamicTracks.size} ${if (dynamicTracks.size == 1) "Layer" else "Layers"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box {
                    StudioBorderlessButton(
                        text = "Stack",
                        leadingIcon = EditorIcons.Layers,
                        selected = true,
                        onClick = { showStackMenu = true },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "timeline_add_stack_layer"
                    )
                    DropdownMenu(
                        expanded = showStackMenu,
                        onDismissRequest = { showStackMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Stack Media Layer on Top") },
                            leadingIcon = { Icon(MediaIcons.Gallery, contentDescription = null) },
                            onClick = {
                                showStackMenu = false
                                onStackMediaOnNewLayer()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Stack Text Overlay") },
                            leadingIcon = { Icon(EditorIcons.Text, contentDescription = null) },
                            onClick = {
                                showStackMenu = false
                                onAddTextClick()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Add Audio / Voiceover") },
                            leadingIcon = { Icon(AudioIcons.Waveform, contentDescription = null) },
                            onClick = {
                                showStackMenu = false
                                onOpenAudioDrawer()
                            }
                        )
                    }
                }

                val zoomOptions = listOf(0.5f, 1.0f, 1.5f, 2.5f)
                val nextZoom = zoomOptions[(zoomOptions.indexOfFirst { abs(it - timelineZoom) < 0.2f } + 1) % zoomOptions.size]
                StudioBorderlessButton(
                    text = "${timelineZoom}x",
                    onClick = { onZoomChange(nextZoom) },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "timeline_zoom_cycle"
                )
            }
        }

        // Floating Context Bar anchored specifically above selected clips (replaces static top-bar clutter)
        androidx.compose.animation.AnimatedVisibility(
            visible = selectedClip != null && selectionActionBar != null,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("timeline_selected_clip_floating_bar")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Spacer(modifier = Modifier.height(4.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    tonalElevation = 4.dp,
                    shadowElevation = 4.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)) {
                        selectionActionBar?.invoke()
                    }
                }
            }
        }

        // Live floating drag feedback banner when user touches & holds a clip
        activeDrag?.let { drag ->
            val targetLabel = when {
                drag.targetRowIndex < 0 -> "Release to Stack on New Layer ↑"
                drag.targetRowIndex in dynamicTracks.indices -> "Drop on ${dynamicTracks[drag.targetRowIndex].name} • ${formatTimelineClock(drag.previewStartUs)}"
                else -> "Moving ${drag.clipLabel} • ${formatTimelineClock(drag.previewStartUs)}"
            }
            Spacer(modifier = Modifier.height(4.dp))
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (drag.targetRowIndex < 0) {
                    KimoDesign.colors.info.copy(alpha = 0.22f)
                } else {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                },
                border = BorderStroke(1.dp, KimoDesign.colors.info.copy(alpha = 0.65f)),
                modifier = Modifier.fillMaxWidth()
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
                                .size(24.dp)
                                .clip(RoundedCornerShape(5.dp))
                        )
                    }
                    Text(
                        text = targetLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = KimoDesign.colors.info,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Dynamic Layer-by-Layer Multi-Track Grid (Sticky Left Layer Column + Horizontally Scrollable Time Canvas)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.88f))
                .padding(horizontal = 6.dp, vertical = 6.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(verticalRowsScroll),
                verticalArrangement = Arrangement.spacedBy(TRACK_ROW_SPACING)
            ) {
                // Smooth per-track animated heights: ONLY active (selected) track expands unless pinned
                val animatedTrackHeights: List<Dp> = dynamicTracks.mapIndexed { rowIdx, track ->
                    val shouldExpand = track.id == selectedTrackId ||
                        track.id in pinnedTrackIds ||
                        activeDrag?.targetRowIndex == rowIdx
                    val targetHeight = if (shouldExpand) EXPANDED_TRACK_HEIGHT else COMPACT_TRACK_HEIGHT
                    animateDpAsState(
                        targetValue = targetHeight,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        ),
                        label = "track_height_${track.id}"
                    ).value
                }

                Row(modifier = Modifier.fillMaxWidth()) {
                    // Left Sticky Layer Header Column
                    Column(
                        modifier = Modifier.width(TRACK_HEADER_WIDTH),
                        verticalArrangement = Arrangement.spacedBy(TRACK_ROW_SPACING)
                    ) {
                        // Top spacer aligning with timecode ruler
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(20.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Text(
                                text = "Layers",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                maxLines = 1,
                                softWrap = false
                            )
                        }

                        dynamicTracks.forEachIndexed { rowIdx, track ->
                            key(track.id) {
                                val isHoveredTarget = activeDrag?.targetRowIndex == rowIdx
                                val isExpanded = track.id == selectedTrackId ||
                                    track.id in pinnedTrackIds ||
                                    isHoveredTarget
                                val isPinned = track.id in pinnedTrackIds
                                CompactTrackHeaderBadge(
                                track = track,
                                rowHeight = animatedTrackHeights[rowIdx],
                                isExpanded = isExpanded,
                                isPinned = isPinned,
                                isHighlighted = isHoveredTarget || track.id == selectedTrackId,
                                hapticsEnabled = hapticsEnabled,
                                onSelectTrack = {
                                    val leadClip = track.clips.firstOrNull()
                                    if (leadClip != null) {
                                        onSelectClip(track.id, leadClip.id, null)
                                    }
                                },
                                onTogglePin = {
                                    pinnedTrackIds = if (track.id in pinnedTrackIds) {
                                        pinnedTrackIds - track.id
                                    } else {
                                        pinnedTrackIds + track.id
                                    }
                                },
                                onToggleLock = { onToggleTrackLock(track.id) },
                                onToggleVis = { onToggleTrackVisibility(track.id) },
                                onToggleMute = { onToggleTrackMute(track.id) }
                            )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(4.dp))

                    // Horizontally Scrollable Multi-Track Canvas with Ruler + Dynamic Rows + Playhead
                    val latestDynamicTracks by rememberUpdatedState(dynamicTracks)
                    val latestGestureOwner by rememberUpdatedState(gestureOwner)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(
                                state = timelineScrollState,
                                enabled = gestureOwner == TimelineGestureOwner.NONE && activeDrag == null
                            )
                            // Two-finger pinch-only zoom so single-finger horizontal drags flow straight to horizontalScroll
                            .pointerInput(Unit) {
                                awaitEachGesture {
                                    awaitFirstDown(requireUnconsumed = false)
                                    do {
                                        val event = awaitPointerEvent()
                                        val pressedCount = event.changes.count { it.pressed }
                                        if (pressedCount >= 2 && latestGestureOwner == TimelineGestureOwner.NONE) {
                                            val zoomChange = event.calculateZoom()
                                            if (abs(zoomChange - 1f) > 0.008f) {
                                                val nextZoom = (latestZoom * zoomChange).coerceIn(0.35f, 4.0f)
                                                latestOnZoomChange(nextZoom)
                                            }
                                            event.changes.forEach { it.consume() }
                                        }
                                    } while (event.changes.any { it.pressed })
                                }
                            }
                    ) {
                        Box(modifier = Modifier.width(trackCanvasWidthDp)) {
                            Column(verticalArrangement = Arrangement.spacedBy(TRACK_ROW_SPACING)) {
                                // Draggable Seconds Ruler: mutually exclusive with Playhead Position Bar
                                val stepCount = (totalSec + 2).toInt().coerceAtLeast(12)
                                val majorStepSec = when {
                                    timelineZoom >= 2.0f -> 1
                                    timelineZoom >= 0.95f -> 2
                                    else -> 5
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(26.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    // Cover column label aligned above the leading Cover preview tile
                                    Box(
                                        modifier = Modifier.width(leadOffsetDp),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        Text(
                                            text = "Cover",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }

                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(26.dp)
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
                                                alpha = if (gestureOwner == TimelineGestureOwner.POSITION_BAR) 0.45f else 1f
                                            }
                                            .pointerInput(pxPerSecPx, totalDurationUs) {
                                                detectTapGestures { offset ->
                                                    if (latestGestureOwner != TimelineGestureOwner.NONE) return@detectTapGestures
                                                    val targetUs = ((offset.x / pxPerSecPx) * 1_000_000f)
                                                        .toLong()
                                                        .coerceIn(0L, totalDurationUs.coerceAtLeast(0L))
                                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                                    onSeekToUs(targetUs)
                                                }
                                            }
                                            .pointerInput(Unit) {
                                                var lastTickQuarter = (latestZoom * 4f).roundToInt()
                                                detectHorizontalDragGestures(
                                                    onDragStart = {
                                                        if (latestGestureOwner == TimelineGestureOwner.POSITION_BAR) return@detectHorizontalDragGestures
                                                        gestureOwner = TimelineGestureOwner.RULER_DRAG
                                                        isRulerZooming = true
                                                        lastTickQuarter = (latestZoom * 4f).roundToInt()
                                                    },
                                                    onDragEnd = {
                                                        isRulerZooming = false
                                                        if (latestGestureOwner == TimelineGestureOwner.RULER_DRAG) {
                                                            gestureOwner = TimelineGestureOwner.NONE
                                                        }
                                                    },
                                                    onDragCancel = {
                                                        isRulerZooming = false
                                                        if (latestGestureOwner == TimelineGestureOwner.RULER_DRAG) {
                                                            gestureOwner = TimelineGestureOwner.NONE
                                                        }
                                                    },
                                                    onHorizontalDrag = { change, dragAmount ->
                                                        if (latestGestureOwner != TimelineGestureOwner.RULER_DRAG) return@detectHorizontalDragGestures
                                                        change.consume()
                                                        val factor = (1f + dragAmount / 200f).coerceIn(0.85f, 1.15f)
                                                        val nextZoom = (latestZoom * factor).coerceIn(0.35f, 4.0f)
                                                        val quarter = (nextZoom * 4f).roundToInt()
                                                        if (quarter != lastTickQuarter) {
                                                            lastTickQuarter = quarter
                                                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                                                        }
                                                        latestOnZoomChange(nextZoom)
                                                    }
                                                )
                                            }
                                            .testTag("timeline_ruler_scrub"),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        for (sec in 0..stepCount) {
                                            Box(
                                                modifier = Modifier.width(pxPerSecDp),
                                                contentAlignment = Alignment.CenterStart
                                            ) {
                                                if (sec % majorStepSec == 0) {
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
                                                            .size(2.5.dp)
                                                            .clip(CircleShape)
                                                            .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f))
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                // Dynamic Track Rows (collapsible/expandable with stable time-to-pixel mapping)
                                dynamicTracks.forEachIndexed { rowIndex, track ->
                                    key(track.id) {
                                        val isDropHighlighted = activeDrag?.targetRowIndex == rowIndex &&
                                            activeDrag?.sourceTrackId != track.id
                                        val rowExpanded = track.id == selectedTrackId ||
                                            track.id in pinnedTrackIds ||
                                            activeDrag?.targetRowIndex == rowIndex
                                        TimelineTrackRow(
                                        track = track,
                                        rowHeight = animatedTrackHeights[rowIndex],
                                        isExpanded = rowExpanded,
                                        assetMap = assetMap,
                                        rowIndex = rowIndex,
                                        totalRows = dynamicTracks.size,
                                        rowStepPx = rowStepPx,
                                        canvasWidth = trackCanvasWidthDp,
                                        leadOffsetDp = leadOffsetDp,
                                        coverPreviewModel = if (track.type == TrackType.VIDEO) coverPreviewModel else null,
                                        showCoverSlot = track.type == TrackType.VIDEO,
                                        onOpenCoverOptions = onOpenCoverOptions,
                                        onOpenTransitionForClip = onOpenTransitionForClip,
                                        pxPerSecDp = pxPerSecDp,
                                        pxPerSecPx = pxPerSecPx,
                                        playheadUs = playheadUs,
                                        selectedClipId = selectedClipId,
                                        isDropHighlighted = isDropHighlighted,
                                        thumbnailsByAssetId = thumbnailsByAssetId,
                                        waveformsByKey = waveformsByKey,
                                        hapticsEnabled = hapticsEnabled,
                                        onSelectClip = { clip ->
                                            if (clip.id == selectedClipId) {
                                                onClearSelection()
                                            } else {
                                                onSelectClip(track.id, clip.id, clip.timelineStartUs)
                                            }
                                        },
                                        onClearSelection = onClearSelection,
                                        onEnsureSelected = { clip ->
                                            if (clip.id != selectedClipId) {
                                                onSelectClip(track.id, clip.id, null)
                                            }
                                        },
                                        onJumpToKeyframe = { clip, kfOffsetUs ->
                                            onSelectClip(track.id, clip.id, clip.timelineStartUs + kfOffsetUs)
                                        },
                                        onDragUpdate = { clip, previewStartUs, targetRowIdx ->
                                            val clipAsset = assetMap[clip.assetId]
                                            val thumbModel: Any? = thumbnailsByAssetId[clip.assetId]
                                                ?.firstOrNull()?.let { File(it) }?.takeIf { it.exists() }
                                                ?: clipAsset?.localPath?.let { File(it) }?.takeIf { it.exists() }
                                                ?: clipAsset?.takeIf { it.mediaType != MediaType.AUDIO }?.uri?.let { Uri.parse(it) }
                                            activeDrag = ActiveClipDragState(
                                                sourceTrackId = track.id,
                                                sourceRowIndex = rowIndex,
                                                clipId = clip.id,
                                                clipLabel = clip.label.ifBlank { "Clip" },
                                                previewModel = thumbModel,
                                                targetRowIndex = targetRowIdx,
                                                previewStartUs = previewStartUs
                                            )
                                        },
                                        onDragCommit = { clip, finalStartUs, targetRowIdx ->
                                            activeDrag = null
                                            val createStack = targetRowIdx < 0
                                            val resolvedTargetId = if (createStack) {
                                                track.id
                                            } else {
                                                dynamicTracks
                                                    .getOrNull(targetRowIdx.coerceIn(0, dynamicTracks.lastIndex))
                                                    ?.id ?: track.id
                                            }
                                            val snapped = onMoveClipAcrossTracks(
                                                track.id,
                                                clip.id,
                                                resolvedTargetId,
                                                finalStartUs,
                                                createStack
                                            )
                                            if (snapped) {
                                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                            }
                                            snapped
                                        },
                                        onDragCancel = {
                                            activeDrag = null
                                        },
                                        onReorderClip = { fromIdx, toIdx ->
                                            onReorderClipInTrack(track.id, fromIdx, toIdx)
                                        },
                                        onTrimStart = { clip, deltaUs ->
                                            onTrimClipStart(track.id, clip.id, deltaUs)
                                        },
                                        onTrimEnd = { clip, deltaUs ->
                                            onTrimClipEnd(track.id, clip.id, deltaUs)
                                        },
                                        onAddInlineClick = {
                                            when (track.type) {
                                                TrackType.TEXT -> onAddTextClick()
                                                TrackType.VOICEOVER -> onOpenAudioDrawer()
                                                else -> onAddInlineMediaToTrack(track.id)
                                            }
                                        }
                                    )
                                }
                            }
                        }

                            // Draggable Playhead Position Bar with magnetic clip-edge snap & mutual exclusion vs Ruler
                            val displayedPlayheadUs = if (isPlayheadScrubbing) scrubbingPlayheadUs else playheadUs
                            val playheadX = with(density) {
                                (leadOffsetPx + (displayedPlayheadUs / 1_000_000f) * pxPerSecPx).roundToInt()
                            }
                            val rowsSumDp = animatedTrackHeights.fold(0.dp) { acc, h -> acc + h } +
                                (TRACK_ROW_SPACING * (dynamicTracks.size - 1).coerceAtLeast(0)) + 16.dp
                            val handleHalfWidthPx = with(density) { 18.dp.toPx().roundToInt() }
                            val handleScale by animateFloatAsState(
                                targetValue = if (isPlayheadScrubbing) 1.22f else 1f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessMedium
                                ),
                                label = "playhead_handle_scale"
                            )
                            val playheadAccent = if (isPlayheadScrubbing) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }

                            Column(
                                modifier = Modifier
                                    .offset { IntOffset((playheadX - handleHalfWidthPx).coerceAtLeast(0), 0) }
                                    .width(36.dp)
                                    .zIndex(35f)
                                    .graphicsLayer {
                                        alpha = if (gestureOwner == TimelineGestureOwner.RULER_DRAG) 0.42f else 1f
                                    },
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                // Generous 36dp x 24dp grab target for Position Bar (disables Ruler drag while active)
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(width = 36.dp, height = 24.dp)
                                        .pointerInput(Unit) {
                                            var lastSnappedBoundaryUs = Long.MIN_VALUE
                                            detectHorizontalDragGestures(
                                                onDragStart = {
                                                    if (latestGestureOwner == TimelineGestureOwner.RULER_DRAG) return@detectHorizontalDragGestures
                                                    gestureOwner = TimelineGestureOwner.POSITION_BAR
                                                    isPlayheadScrubbing = true
                                                    scrubbingPlayheadUs = latestPlayheadUs
                                                    lastSnappedBoundaryUs = Long.MIN_VALUE
                                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                                },
                                                onDragEnd = {
                                                    isPlayheadScrubbing = false
                                                    if (latestGestureOwner == TimelineGestureOwner.POSITION_BAR) {
                                                        gestureOwner = TimelineGestureOwner.NONE
                                                    }
                                                },
                                                onDragCancel = {
                                                    isPlayheadScrubbing = false
                                                    if (latestGestureOwner == TimelineGestureOwner.POSITION_BAR) {
                                                        gestureOwner = TimelineGestureOwner.NONE
                                                    }
                                                },
                                                onHorizontalDrag = { change, dragAmount ->
                                                    if (latestGestureOwner != TimelineGestureOwner.POSITION_BAR) return@detectHorizontalDragGestures
                                                    change.consume()
                                                    val maxUs = latestTotalDurationUs.coerceAtLeast(0L)
                                                    val deltaUs = ((dragAmount / latestPxPerSecPx.coerceAtLeast(1f)) * 1_000_000f).toLong()
                                                    val rawUs = (scrubbingPlayheadUs + deltaUs).coerceIn(0L, maxUs)

                                                    // Magnetic snap to clip start/end edges within 110ms (CapCut / VN style)
                                                    val snapThresholdUs = 110_000L
                                                    var bestSnapUs: Long? = null
                                                    var bestDist = snapThresholdUs + 1L
                                                    latestDynamicTracks.forEach { t ->
                                                        t.clips.forEach { c ->
                                                            val sDist = abs(rawUs - c.timelineStartUs)
                                                            if (sDist < bestDist) {
                                                                bestDist = sDist
                                                                bestSnapUs = c.timelineStartUs
                                                            }
                                                            val clipEndUs = c.timelineStartUs +
                                                                ((c.sourceEndUs - c.sourceStartUs).coerceAtLeast(0L) / c.speed.coerceAtLeast(0.1f)).toLong()
                                                            val eDist = abs(rawUs - clipEndUs)
                                                            if (eDist < bestDist) {
                                                                bestDist = eDist
                                                                bestSnapUs = clipEndUs
                                                            }
                                                        }
                                                    }
                                                    val resolvedUs = bestSnapUs ?: rawUs
                                                    if (bestSnapUs != null && bestSnapUs != lastSnappedBoundaryUs) {
                                                        lastSnappedBoundaryUs = bestSnapUs!!
                                                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                                                    } else if (bestSnapUs == null) {
                                                        lastSnappedBoundaryUs = Long.MIN_VALUE
                                                    }
                                                    scrubbingPlayheadUs = rawUs
                                                    latestOnSeekToUs(resolvedUs.coerceIn(0L, maxUs))
                                                }
                                            )
                                        }
                                        .testTag("timeline_playhead_handle")
                                ) {
                                    // Tactile horizontal-pill playhead head that scales up on touch
                                    Box(
                                        modifier = Modifier
                                            .graphicsLayer {
                                                scaleX = handleScale
                                                scaleY = handleScale
                                            }
                                            .size(width = 18.dp, height = 10.dp)
                                            .clip(CircleShape)
                                            .background(playheadAccent)
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .width(if (isPlayheadScrubbing) 2.5.dp else 2.dp)
                                        .height(rowsSumDp)
                                        .background(playheadAccent)
                                )
                            }

                            // Floating live timecode pill while scrubbing playhead position bar
                            if (isPlayheadScrubbing) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primary,
                                    shadowElevation = 4.dp,
                                    modifier = Modifier
                                        .offset { IntOffset((playheadX - 34).coerceAtLeast(4), 26) }
                                        .zIndex(40f)
                                        .testTag("timeline_playhead_scrub_badge")
                                ) {
                                    Text(
                                        text = formatTimelineClock(displayedPlayheadUs),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Collapsible Keyframe Quick-Bar (keeps timeline clutter-free until user wants keyframe controls)
        if (selectedClip != null) {
            val localTimeUs = (playheadUs - selectedClip.timelineStartUs).coerceAtLeast(0L)
            val prevKfUs = MotionCurveEvaluator.findPrevKeyframeTimelineUs(selectedClip, playheadUs)
            val nextKfUs = MotionCurveEvaluator.findNextKeyframeTimelineUs(selectedClip, playheadUs)
            val kfButtonState = MotionCurveEvaluator.evaluateKeyframeButtonState(selectedClip, playheadUs)
            val evaluatedTransform = MotionCurveEvaluator.evaluateTransformAt(selectedClip, localTimeUs)
            val totalKfTimes = MotionCurveEvaluator.distinctKeyframeTimesUs(selectedClip).size

            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                StudioBorderlessButton(
                    text = if (showKeyframeStrip) "Hide Keys" else "Keys ($totalKfTimes)",
                    leadingIcon = EditorIcons.Tune,
                    selected = showKeyframeStrip || totalKfTimes > 0,
                    onClick = { showKeyframeStrip = !showKeyframeStrip },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "timeline_kf_collapse_toggle"
                )
                Text(
                    text = "${String.format(java.util.Locale.US, "%.1f", timelineZoom)}x",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false
                )
            }

            androidx.compose.animation.AnimatedVisibility(visible = showKeyframeStrip) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StudioIconButton(
                        icon = AppIcons.ChevronLeft,
                        contentDescription = "Previous keyframe",
                        enabled = prevKfUs != null,
                        onClick = { prevKfUs?.let(onSeekToUs) },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "timeline_kf_prev"
                    )
                    StudioBorderlessButton(
                        text = when (kfButtonState) {
                            KeyframeButtonState.NO_KEYFRAME -> "+ Keyframe"
                            KeyframeButtonState.KEYFRAME_AT_CURRENT_TIME -> "Remove ◆"
                            KeyframeButtonState.KEYFRAME_EXISTS_ELSEWHERE -> "+ ◆ ($totalKfTimes)"
                        },
                        leadingIcon = if (kfButtonState == KeyframeButtonState.KEYFRAME_AT_CURRENT_TIME) {
                            AppIcons.Sweep
                        } else {
                            AppIcons.Add
                        },
                        selected = kfButtonState != KeyframeButtonState.NO_KEYFRAME,
                        tint = if (kfButtonState == KeyframeButtonState.KEYFRAME_AT_CURRENT_TIME) {
                            KimoDesign.colors.destructive
                        } else null,
                        onClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            if (kfButtonState == KeyframeButtonState.KEYFRAME_AT_CURRENT_TIME) {
                                onRemoveKeyframesNearPlayhead()
                            } else {
                                onToggleKeyframeAtPlayhead()
                            }
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "timeline_kf_toggle"
                    )
                    StudioIconButton(
                        icon = AppIcons.ChevronRight,
                        contentDescription = "Next keyframe",
                        enabled = nextKfUs != null,
                        onClick = { nextKfUs?.let(onSeekToUs) },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "timeline_kf_next"
                    )
                    StudioExpressiveButtonGroup(
                        items = TIMELINE_QUICK_PROPERTIES,
                        selectedItem = quickKfProperty,
                        labelFor = { it.second },
                        onSelect = { quickKfProperty = it },
                        scrollable = false,
                        hapticsEnabled = hapticsEnabled,
                        testTagPrefix = "timeline_kf_prop"
                    )
                    val targetValue = when (quickKfProperty.first) {
                        KeyframeProperty.OPACITY -> evaluatedTransform.opacity
                        KeyframeProperty.SCALE -> evaluatedTransform.scaleX
                        KeyframeProperty.ROTATION -> evaluatedTransform.rotationDegrees
                        KeyframeProperty.TRANSLATE_X -> evaluatedTransform.translateX
                        KeyframeProperty.TRANSLATE_Y -> evaluatedTransform.translateY
                        else -> 1f
                    }
                    StudioBorderlessButton(
                        text = "Pin ${quickKfProperty.second}",
                        leadingIcon = AppIcons.Add,
                        onClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onAddKeyframeAtPlayhead(
                                quickKfProperty.first,
                                targetValue,
                                EasingSpec(EasingType.EASE_IN_OUT, 0.25f, 0.1f, 0.25f, 1f)
                            )
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "timeline_kf_add"
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactTrackHeaderBadge(
    track: EditorTrack,
    rowHeight: Dp,
    isExpanded: Boolean,
    isPinned: Boolean,
    isHighlighted: Boolean,
    hapticsEnabled: Boolean,
    onSelectTrack: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleLock: () -> Unit,
    onToggleVis: () -> Unit,
    onToggleMute: () -> Unit
) {
    val view = LocalView.current
    val accent = trackAccentColor(track.type)
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (isHighlighted || isExpanded) accent.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(
            width = if (isHighlighted || isExpanded) 1.2.dp else 0.6.dp,
            color = if (isHighlighted || isExpanded) accent else MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .height(rowHeight)
            .clickable {
                KimoHaptics.performSnapTick(view, hapticsEnabled)
                onSelectTrack()
            }
            .testTag("track_header_${track.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 5.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(if (isHighlighted || isExpanded) accent else accent.copy(alpha = 0.45f))
                )
                Text(
                    text = track.name,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (isExpanded) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (track.locked) KimoDesign.colors.warning else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (track.locked) EditorIcons.Lock else EditorIcons.LockOpen,
                    contentDescription = "Toggle ${track.name} lock",
                    tint = if (track.locked) KimoDesign.colors.warning else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(16.dp)
                        .clickable {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onToggleLock()
                        }
                        .testTag("track_lock_${track.id}")
                )
                if (track.type.isAudioTrack || track.type == TrackType.VIDEO) {
                    Icon(
                        imageVector = if (track.muted) AudioIcons.VolumeMute else AudioIcons.VolumeOn,
                        contentDescription = "Toggle ${track.name} mute",
                        tint = if (track.muted) KimoDesign.colors.destructive else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .size(16.dp)
                            .clickable {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                onToggleMute()
                            }
                            .testTag("track_mute_${track.id}")
                    )
                }
                if (!track.type.isAudioTrack) {
                    Icon(
                        imageVector = if (track.visible) EditorIcons.Visible else EditorIcons.Hidden,
                        contentDescription = "Toggle ${track.name} visibility",
                        tint = if (!track.visible) KimoDesign.colors.warning else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .size(16.dp)
                            .clickable {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                onToggleVis()
                            }
                            .testTag("track_vis_${track.id}")
                    )
                }
                if (isExpanded || isPinned) {
                    Icon(
                        imageVector = AppIcons.PinFilled,
                        contentDescription = if (isPinned) "Unpin ${track.name}" else "Pin ${track.name} expanded",
                        tint = if (isPinned) accent else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                        modifier = Modifier
                            .size(15.dp)
                            .clickable {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                onTogglePin()
                            }
                            .testTag("track_pin_${track.id}")
                    )
                }
            }
        }
    }
}

@Composable
private fun TimelineTrackRow(
    track: EditorTrack,
    rowHeight: Dp,
    isExpanded: Boolean,
    assetMap: Map<String, MediaAsset>,
    rowIndex: Int,
    totalRows: Int,
    rowStepPx: Float,
    canvasWidth: Dp,
    pxPerSecDp: Dp,
    pxPerSecPx: Float,
    leadOffsetDp: Dp,
    coverPreviewModel: Any?,
    showCoverSlot: Boolean,
    onOpenCoverOptions: () -> Unit,
    onOpenTransitionForClip: ((trackId: String, clipId: String) -> Unit)?,
    playheadUs: Long,
    selectedClipId: String?,
    isDropHighlighted: Boolean,
    thumbnailsByAssetId: Map<String, List<String>>,
    waveformsByKey: Map<String, List<Float>>,
    hapticsEnabled: Boolean,
    onSelectClip: (EditorClip) -> Unit,
    onClearSelection: () -> Unit,
    onEnsureSelected: (EditorClip) -> Unit,
    onJumpToKeyframe: (EditorClip, Long) -> Unit,
    onDragUpdate: (clip: EditorClip, previewStartUs: Long, targetRowIdx: Int) -> Unit,
    onDragCommit: (clip: EditorClip, finalStartUs: Long, targetRowIdx: Int) -> Boolean,
    onDragCancel: () -> Unit,
    onReorderClip: (fromIndex: Int, toIndex: Int) -> Unit,
    onTrimStart: (EditorClip, Long) -> Unit,
    onTrimEnd: (EditorClip, Long) -> Unit,
    onAddInlineClick: () -> Unit
) {
    val view = LocalView.current
    val laneAccent = trackAccentColor(track.type)

    val rowEndUs = track.clips.maxOfOrNull { it.timelineStartUs + TimelineEngine.clipDurationUs(it) } ?: 0L
    val inlineAddOffsetDp = leadOffsetDp + pxPerSecDp * (rowEndUs / 1_000_000f) + 6.dp

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = when {
            isDropHighlighted -> laneAccent.copy(alpha = 0.22f)
            track.locked -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.22f)
            isExpanded -> laneAccent.copy(alpha = 0.11f)
            else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.34f)
        },
        border = when {
            isDropHighlighted -> BorderStroke(1.5.dp, KimoDesign.colors.info)
            isExpanded -> BorderStroke(1.dp, laneAccent.copy(alpha = 0.42f))
            else -> null
        },
        modifier = Modifier
            .width(canvasWidth)
            .height(rowHeight)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(track.id) {
                    detectTapGestures(onTap = { onClearSelection() })
                }
                .padding(vertical = 3.dp)
        ) {
            // Leading Cover Preview Tile at the start of the VIDEO timeline (like CapCut / Edits)
            if (showCoverSlot) {
                Surface(
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onOpenCoverOptions()
                    },
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .offset(x = 2.dp)
                        .size(width = TIMELINE_COVER_SLOT_WIDTH - 2.dp, height = (rowHeight - 6.dp).coerceAtLeast(38.dp))
                        .testTag("timeline_cover_tile")
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        if (coverPreviewModel != null) {
                            AsyncImage(
                                model = coverPreviewModel,
                                contentDescription = "Video cover",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = 0.34f))
                            )
                        }
                        Column(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(horizontal = 2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(1.dp)
                        ) {
                            Icon(
                                imageVector = MediaIcons.Image,
                                contentDescription = "Edit cover",
                                tint = if (coverPreviewModel != null) Color.White else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "Cover",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (coverPreviewModel != null) Color.White else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            track.clips.forEachIndexed { index, clip ->
                key(clip.id) {
                    val isSelected = clip.id == selectedClipId
                    val clipDurUs = TimelineEngine.clipDurationUs(clip)
                    val startDp = leadOffsetDp + pxPerSecDp * (clip.timelineStartUs / 1_000_000f)
                    val widthDp = (pxPerSecDp * (clipDurUs / 1_000_000f)).coerceAtLeast(66.dp)
                    val thumbs = thumbnailsByAssetId[clip.assetId].orEmpty()

                    TimelineDraggableClipItem(
                        clip = clip,
                        trackType = track.type,
                        clipHeight = (rowHeight - 6.dp).coerceAtLeast(40.dp),
                        isTrackExpanded = isExpanded,
                        asset = assetMap[clip.assetId],
                        trackLocked = track.locked,
                        rowIndex = rowIndex,
                        totalRows = totalRows,
                        rowStepPx = rowStepPx,
                        clipIndex = index,
                        clipCount = track.clips.size,
                        offsetX = startDp,
                        widthDp = widthDp,
                        pxPerSecPx = pxPerSecPx,
                        playheadUs = playheadUs,
                        laneAccent = laneAccent,
                        thumbnailPaths = thumbs,
                        waveformPeaks = waveformsByKey[clip.waveformCacheKey]
                            ?: waveformsByKey["wf_${clip.assetId}"]
                            ?: emptyList(),
                        isSelected = isSelected,
                        hapticsEnabled = hapticsEnabled,
                        onClick = { onSelectClip(clip) },
                        onEnsureSelected = { onEnsureSelected(clip) },
                        onJumpToKeyframe = { kfOffsetUs -> onJumpToKeyframe(clip, kfOffsetUs) },
                        onDragUpdate = { previewStartUs, targetRowIdx ->
                            onDragUpdate(clip, previewStartUs, targetRowIdx)
                        },
                        onDragCommit = { finalStartUs, targetRowIdx ->
                            onDragCommit(clip, finalStartUs, targetRowIdx)
                        },
                        onDragCancel = onDragCancel,
                        onReorderClip = { targetIdx -> onReorderClip(index, targetIdx) },
                        onTrimStart = { deltaUs -> onTrimStart(clip, deltaUs) },
                        onTrimEnd = { deltaUs -> onTrimEnd(clip, deltaUs) }
                    )
                }
            }

            // Crisp Edits-style transition junction pills ([|]) between adjacent video clips
            if (track.type == TrackType.VIDEO && !track.locked && onOpenTransitionForClip != null && track.clips.size > 1) {
                track.clips.forEachIndexed { index, clip ->
                    if (index > 0) {
                        val junctionDp = leadOffsetDp + pxPerSecDp * (clip.timelineStartUs / 1_000_000f)
                        val hasTransition = clip.inTransition.type != "none"
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .offset(x = (junctionDp - 22.dp).coerceAtLeast(0.dp))
                                .size(44.dp)
                                .clickable {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    onOpenTransitionForClip(track.id, clip.id)
                                }
                                .testTag("timeline_transition_pill_${clip.id}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                shape = RoundedCornerShape(7.dp),
                                color = if (hasTransition) MaterialTheme.colorScheme.primary else Color.White,
                                modifier = Modifier.size(22.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (hasTransition) AppIcons.Sparkle else AppIcons.Swap,
                                        contentDescription = "Edit transition before ${clip.label}",
                                        tint = if (hasTransition) MaterialTheme.colorScheme.onPrimary else Color(0xFF101318),
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Inline (+) Button at the end of the row so user can append media/clips inline on this exact row!
            if (!track.locked && track.type != TrackType.SUBTITLE) {
                val isPrimaryVideo = track.type == TrackType.VIDEO
                Surface(
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onAddInlineClick()
                    },
                    shape = RoundedCornerShape(10.dp),
                    color = if (isPrimaryVideo) Color.White else laneAccent.copy(alpha = 0.16f),
                    border = if (isPrimaryVideo) null else BorderStroke(1.dp, laneAccent.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .offset(x = inlineAddOffsetDp)
                        .size(width = if (isPrimaryVideo) 36.dp else 40.dp, height = if (isPrimaryVideo) 36.dp else if (isExpanded) 52.dp else 40.dp)
                        .testTag("timeline_add_inline_${track.id}")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = AppIcons.Add,
                            contentDescription = "Add inline to ${track.name}",
                            tint = if (isPrimaryVideo) Color(0xFF101318) else laneAccent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TimelineDraggableClipItem(
    clip: EditorClip,
    trackType: TrackType,
    clipHeight: Dp,
    isTrackExpanded: Boolean,
    asset: MediaAsset?,
    trackLocked: Boolean,
    rowIndex: Int,
    totalRows: Int,
    rowStepPx: Float,
    clipIndex: Int,
    clipCount: Int,
    offsetX: Dp,
    widthDp: Dp,
    pxPerSecPx: Float,
    playheadUs: Long,
    laneAccent: Color,
    thumbnailPaths: List<String>,
    waveformPeaks: List<Float>,
    isSelected: Boolean,
    hapticsEnabled: Boolean,
    onClick: () -> Unit,
    onEnsureSelected: () -> Unit,
    onJumpToKeyframe: (Long) -> Unit,
    onDragUpdate: (previewStartUs: Long, targetRowIdx: Int) -> Unit,
    onDragCommit: (finalStartUs: Long, targetRowIdx: Int) -> Boolean,
    onDragCancel: () -> Unit,
    onReorderClip: (Int) -> Unit,
    onTrimStart: (Long) -> Unit,
    onTrimEnd: (Long) -> Unit
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val baseOffsetPx = with(density) { offsetX.toPx() }
    val latestClipStartUs by rememberUpdatedState(clip.timelineStartUs)
    val latestRowIndex by rememberUpdatedState(rowIndex)
    val latestTotalRows by rememberUpdatedState(totalRows)
    val latestPxPerSec by rememberUpdatedState(pxPerSecPx)

    var isDragging by remember(clip.id) { mutableStateOf(false) }
    var dragDeltaX by remember(clip.id) { mutableFloatStateOf(0f) }
    var dragDeltaY by remember(clip.id) { mutableFloatStateOf(0f) }
    var dragStartAnchorUs by remember(clip.id) { mutableLongStateOf(clip.timelineStartUs) }
    var lastNotifiedTargetRow by remember(clip.id) { mutableIntStateOf(rowIndex) }

    val renderOffsetX = (baseOffsetPx + if (isDragging) dragDeltaX else 0f).coerceAtLeast(0f).roundToInt()
    val renderOffsetY = if (isDragging) dragDeltaY.roundToInt() else 0
    val clipDurUs = TimelineEngine.clipDurationUs(clip).coerceAtLeast(1L)
    val keyframeOffsets = remember(clip.keyframes) { MotionCurveEvaluator.distinctKeyframeTimesUs(clip) }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = when {
                isDragging -> 2.4.dp
                isSelected -> 2.dp
                else -> 1.dp
            },
            color = when {
                isDragging -> KimoDesign.colors.info
                isSelected -> laneAccent
                else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.42f)
            }
        ),
        shadowElevation = if (isDragging) 10.dp else 0.dp,
        modifier = Modifier
            .zIndex(if (isDragging) 30f else if (isSelected) 10f else 1f)
            .offset { IntOffset(renderOffsetX, renderOffsetY) }
            .width(widthDp)
            .height(clipHeight)
            .graphicsLayer {
                if (isDragging) {
                    scaleX = 1.04f
                    scaleY = 1.06f
                    alpha = 0.94f
                }
            }
            .clip(RoundedCornerShape(10.dp))
            .pointerInput(clip.id, trackLocked) {
                detectTapGestures(onTap = {
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                    onClick()
                })
            }
            .pointerInput(clip.id, trackLocked) {
                if (trackLocked) return@pointerInput
                detectDragGesturesAfterLongPress(
                    onDragStart = {
                        KimoHaptics.performDragStart(view, hapticsEnabled)
                        isDragging = true
                        dragStartAnchorUs = latestClipStartUs
                        dragDeltaX = 0f
                        dragDeltaY = 0f
                        lastNotifiedTargetRow = latestRowIndex
                        onEnsureSelected()
                        onDragUpdate(dragStartAnchorUs, latestRowIndex)
                    },
                    onDragEnd = {
                        val deltaUs = ((dragDeltaX / latestPxPerSec) * 1_000_000f).toLong()
                        val targetStartUs = (dragStartAnchorUs + deltaUs).coerceAtLeast(0L)
                        val rowOffset = (dragDeltaY / rowStepPx).roundToInt()
                        val targetRow = (latestRowIndex + rowOffset).coerceIn(-1, latestTotalRows - 1)
                        isDragging = false
                        dragDeltaX = 0f
                        dragDeltaY = 0f
                        onDragCommit(targetStartUs, targetRow)
                    },
                    onDragCancel = {
                        isDragging = false
                        dragDeltaX = 0f
                        dragDeltaY = 0f
                        onDragCancel()
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        dragDeltaX += dragAmount.x
                        dragDeltaY += dragAmount.y
                        val deltaUs = ((dragDeltaX / latestPxPerSec) * 1_000_000f).toLong()
                        val previewStartUs = (dragStartAnchorUs + deltaUs).coerceAtLeast(0L)
                        val rowOffset = (dragDeltaY / rowStepPx).roundToInt()
                        val targetRow = (latestRowIndex + rowOffset).coerceIn(-1, latestTotalRows - 1)
                        if (targetRow != lastNotifiedTargetRow) {
                            lastNotifiedTargetRow = targetRow
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                        }
                        onDragUpdate(previewStartUs, targetRow)
                    }
                )
            }
            .testTag("timeline_clip_${clip.id}")
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Instant Live Asset Preview per media/track type
            val validThumbs = remember(thumbnailPaths) {
                thumbnailPaths.map { File(it) }.filter { it.exists() && it.length() > 0L }
            }
            val directVisualModel: Any? = remember(asset?.localPath, asset?.uri, asset?.mediaType) {
                if (asset == null || asset.mediaType == MediaType.AUDIO) null
                else asset.localPath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
                    ?: Uri.parse(asset.uri)
            }

            when {
                validThumbs.isNotEmpty() -> {
                    val frameCount = (widthDp.value / 36f).toInt().coerceIn(1, 14)
                    Row(modifier = Modifier.fillMaxSize()) {
                        for (slotIdx in 0 until frameCount) {
                            val thumbIdx = ((slotIdx.toFloat() / frameCount.coerceAtLeast(1)) * validThumbs.size)
                                .toInt()
                                .coerceIn(0, validThumbs.lastIndex)
                            AsyncImage(
                                model = validThumbs[thumbIdx],
                                contentDescription = clip.label,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                            )
                        }
                    }
                }
                directVisualModel != null -> {
                    AsyncImage(
                        model = directVisualModel,
                        contentDescription = clip.label,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                trackType.isAudioTrack -> {
                    val audioTrackTint = if (trackType == TrackType.VOICEOVER) {
                        KimoDesign.colors.trackVoiceover
                    } else {
                        KimoDesign.colors.trackAudio
                    }
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(audioTrackTint.copy(alpha = if (isTrackExpanded) 0.16f else 0.11f))
                            .padding(horizontal = 6.dp, vertical = if (isTrackExpanded) 12.dp else 8.dp)
                    ) {
                        if (waveformPeaks.isNotEmpty()) {
                            val barCount = (size.width / (if (isTrackExpanded) 3.5.dp.toPx() else 5.dp.toPx())).toInt().coerceIn(8, 84)
                            val step = size.width / barCount
                            for (i in 0 until barCount) {
                                val peakIdx = ((i.toFloat() / barCount.coerceAtLeast(1)) * waveformPeaks.size)
                                    .toInt()
                                    .coerceIn(0, waveformPeaks.lastIndex)
                                val amp = waveformPeaks[peakIdx].coerceIn(0.08f, 1.0f)
                                val h = size.height * amp
                                val x = i * step + step * 0.5f
                                val top = (size.height - h) / 2f
                                drawLine(
                                    color = audioTrackTint.copy(alpha = if (isTrackExpanded) 0.88f else 0.68f),
                                    start = Offset(x, top),
                                    end = Offset(x, top + h),
                                    strokeWidth = (if (isTrackExpanded) 2.2.dp else 1.7.dp).toPx(),
                                    cap = StrokeCap.Round
                                )
                            }
                        } else {
                            // Subtle neutral baseline while real PCM waveform analysis completes
                            val midY = size.height * 0.5f
                            drawLine(
                                color = audioTrackTint.copy(alpha = 0.35f),
                                start = Offset(0f, midY),
                                end = Offset(size.width, midY),
                                strokeWidth = 1.5.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        }
                    }
                }
                trackType == TrackType.TEXT || trackType == TrackType.SUBTITLE || trackType.isEffectOrAdjustmentTrack -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(laneAccent.copy(alpha = if (isTrackExpanded) 0.22f else 0.14f))
                    )
                }
            }

            val hasVisualFilmstrip = validThumbs.isNotEmpty() || directVisualModel != null
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = if (hasVisualFilmstrip) 0.42f else 0.22f))
                    .padding(horizontal = if (isSelected && isTrackExpanded) 16.dp else 8.dp, vertical = 4.dp)
            ) {
                Row(
                    modifier = Modifier.align(Alignment.TopStart),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = AppIcons.DragHandle,
                        contentDescription = null,
                        tint = if (isDragging) KimoDesign.colors.info else laneAccent,
                        modifier = Modifier.size(11.dp)
                    )
                    Icon(
                        imageVector = when {
                            trackType == TrackType.TEXT -> EditorIcons.Text
                            trackType == TrackType.SUBTITLE -> EditorIcons.Subtitles
                            trackType == TrackType.MUSIC -> AudioIcons.MusicNote
                            trackType == TrackType.STICKER -> MediaIcons.Sticker
                            trackType == TrackType.ADJUSTMENT -> EditorIcons.Tune
                            trackType == TrackType.EFFECT -> EditorIcons.Effects
                            trackType.isAudioTrack -> AudioIcons.Waveform
                            asset?.mediaType == MediaType.IMAGE -> MediaIcons.Image
                            else -> MediaIcons.VideoCamera
                        },
                        contentDescription = null,
                        tint = laneAccent,
                        modifier = Modifier.size(11.dp)
                    )
                    if ((!clip.audioDetached && clip.linkedAudioClipId != null) || clip.sourceVideoClipId != null) {
                        Icon(
                            imageVector = AppIcons.Link,
                            contentDescription = "Audio linked to video",
                            tint = laneAccent,
                            modifier = Modifier.size(10.dp)
                        )
                    }
                    Text(
                        text = clip.label.ifBlank { "Clip" },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = if (hasVisualFilmstrip) KimoDesign.colors.mediaStageOnSurface else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (isTrackExpanded) {
                    val durSec = clipDurUs / 1_000_000.0
                    val detailParts = buildList {
                        add(String.format("%.1fs", durSec))
                        if (clip.keyframes.isNotEmpty()) add("◆${clip.keyframes.size}")
                        val fxCount = clip.effects.count { it.enabled }
                        if (fxCount > 0) add("${fxCount} FX")
                    }
                    Text(
                        text = detailParts.joinToString(" • "),
                        style = MaterialTheme.typography.labelSmall,
                        color = laneAccent,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.align(Alignment.BottomStart)
                    )
                }

                // Quick inline swap arrows when expanded, selected, and track has multiple clips
                if (isTrackExpanded && isSelected && clipCount > 1 && !trackLocked && !isDragging) {
                    Row(
                        modifier = Modifier.align(Alignment.BottomEnd),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (clipIndex > 0) {
                            Surface(
                                onClick = {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    onReorderClip(clipIndex - 1)
                                },
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.90f),
                                modifier = Modifier.testTag("clip_swap_left_${clip.id}")
                            ) {
                                Text(
                                    text = "◀",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = KimoDesign.colors.info,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        }
                        if (clipIndex < clipCount - 1) {
                            Surface(
                                onClick = {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    onReorderClip(clipIndex + 1)
                                },
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.90f),
                                modifier = Modifier.testTag("clip_swap_right_${clip.id}")
                            ) {
                                Text(
                                    text = "▶",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = KimoDesign.colors.info,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                }
            }

            // OpenMotion Keyframe Diamond Markers (full interactive hit targets on expanded track; compact dots on collapsed)
            if (keyframeOffsets.isNotEmpty()) {
                val clipWidthPx = with(density) { widthDp.toPx() }
                val usableWidthPx = (clipWidthPx - 28f).coerceAtLeast(16f)
                keyframeOffsets.forEachIndexed { kfIndex, offsetUs ->
                    val fraction = (offsetUs.toFloat() / clipDurUs.toFloat()).coerceIn(0f, 1f)
                    val xPx = (14f + fraction * usableWidthPx - 5f).roundToInt()
                    val isNearPlayhead = abs((clip.timelineStartUs + offsetUs) - playheadUs) <= 120_000L
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .offset { IntOffset(xPx, -4) }
                            .size(if (isTrackExpanded) 11.dp else 7.dp)
                            .rotate(45f)
                            .clip(RoundedCornerShape(2.dp))
                            .background(if (isNearPlayhead) KimoDesign.colors.keyframeActive else KimoDesign.colors.keyframeIdle)
                            .clickable(enabled = isTrackExpanded) {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                onJumpToKeyframe(offsetUs)
                            }
                            .testTag("clip_kf_diamond_${clip.id}_$kfIndex")
                    )
                }
            }

            // Left & Right Trim Handles when Expanded & Selected
            if (isTrackExpanded && isSelected && !trackLocked && !isDragging) {
                var leftAccumPx by remember(clip.id) { mutableFloatStateOf(0f) }
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .width(14.dp)
                        .fillMaxHeight()
                        .background(laneAccent)
                        .pointerInput(clip.id, pxPerSecPx) {
                            detectHorizontalDragGestures(
                                onDragStart = {
                                    leftAccumPx = 0f
                                    KimoHaptics.performDragStart(view, hapticsEnabled)
                                },
                                onDragEnd = {
                                    val deltaUs = ((leftAccumPx / pxPerSecPx) * 1_000_000f).toLong()
                                    if (deltaUs != 0L) onTrimStart(deltaUs)
                                    leftAccumPx = 0f
                                },
                                onHorizontalDrag = { change, dragAmount ->
                                    change.consume()
                                    leftAccumPx += dragAmount
                                }
                            )
                        }
                        .testTag("trim_handle_left_${clip.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(2.5.dp)
                            .height(20.dp)
                            .background(MaterialTheme.colorScheme.surface)
                    )
                }

                var rightAccumPx by remember(clip.id) { mutableFloatStateOf(0f) }
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .width(14.dp)
                        .fillMaxHeight()
                        .background(laneAccent)
                        .pointerInput(clip.id, pxPerSecPx) {
                            detectHorizontalDragGestures(
                                onDragStart = {
                                    rightAccumPx = 0f
                                    KimoHaptics.performDragStart(view, hapticsEnabled)
                                },
                                onDragEnd = {
                                    val deltaUs = ((rightAccumPx / pxPerSecPx) * 1_000_000f).toLong()
                                    if (deltaUs != 0L) onTrimEnd(deltaUs)
                                    rightAccumPx = 0f
                                },
                                onHorizontalDrag = { change, dragAmount ->
                                    change.consume()
                                    rightAccumPx += dragAmount
                                }
                            )
                        }
                        .testTag("trim_handle_right_${clip.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(2.5.dp)
                            .height(20.dp)
                            .background(MaterialTheme.colorScheme.surface)
                    )
                }
            }
        }
    }
}

private fun formatTimelineClock(timeUs: Long): String {
    val totalMs = (timeUs / 1000L).coerceAtLeast(0L)
    val mins = totalMs / 60_000L
    val secs = (totalMs % 60_000L) / 1000L
    val tenths = (totalMs % 1000L) / 100L
    return String.format("%02d:%02d.%01d", mins, secs, tenths)
}
