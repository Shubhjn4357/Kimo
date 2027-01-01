package com.kimo.features.studio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.kimo.core.model.EditorProject
import com.kimo.core.timeline.TimelineEngine
import com.kimo.core.ui.icons.AudioIcons
import com.kimo.design.tokens.KimoHaptics
import kotlin.math.abs
import kotlin.math.roundToInt

private val BeatGoldColor = Color(0xFFFACC15)
private val BeatCyanSnapColor = Color(0xFF38BDF8)

@Immutable
data class TimelineBeatMarkerEntry(
    val trackId: String,
    val clipId: String,
    val beatIndex: Int,
    val offsetUs: Long,
    val globalTimeUs: Long,
    val clipDurationUs: Long
)

fun collectProjectBeatMarkers(project: EditorProject): List<TimelineBeatMarkerEntry> {
    val entries = mutableListOf<TimelineBeatMarkerEntry>()
    project.tracks.forEach { track ->
        track.clips.forEach { clip ->
            if (clip.beatMarkersUs.isNotEmpty()) {
                val clipDur = TimelineEngine.clipDurationUs(clip).coerceAtLeast(100_000L)
                clip.beatMarkersUs.forEachIndexed { idx, offsetUs ->
                    entries += TimelineBeatMarkerEntry(
                        trackId = track.id,
                        clipId = clip.id,
                        beatIndex = idx,
                        offsetUs = offsetUs,
                        globalTimeUs = clip.timelineStartUs + offsetUs,
                        clipDurationUs = clipDur
                    )
                }
            }
        }
    }
    return entries.sortedBy { it.globalTimeUs }
}

fun findNearestBeatUs(
    beats: List<TimelineBeatMarkerEntry>,
    targetUs: Long,
    toleranceUs: Long = 140_000L
): Long? {
    if (beats.isEmpty()) return null
    var bestUs: Long? = null
    var bestDist = Long.MAX_VALUE
    for (entry in beats) {
        val dist = abs(entry.globalTimeUs - targetUs)
        if (dist <= toleranceUs && dist < bestDist) {
            bestDist = dist
            bestUs = entry.globalTimeUs
        }
    }
    return bestUs
}

/**
 * Compact interactive Beat-Snap bar inside the Studio timeline strip.
 * Lets creators toggle magnetic Beat Snap, drop/remove beat pins at playhead,
 * or hop directly to the previous/next beat drop.
 */
@Composable
fun StudioBeatSnapStrip(
    beatEntries: List<TimelineBeatMarkerEntry>,
    playheadUs: Long,
    beatSnapEnabled: Boolean,
    hapticsEnabled: Boolean,
    onToggleBeatSnap: (Boolean) -> Unit,
    onToggleBeatPinAtPlayhead: () -> Unit,
    onJumpToBeatUs: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val nearBeat = remember(beatEntries, playheadUs) {
        findNearestBeatUs(beatEntries, playheadUs, toleranceUs = 120_000L) != null
    }
    val prevBeatUs = remember(beatEntries, playheadUs) {
        beatEntries.lastOrNull { it.globalTimeUs < playheadUs - 60_000L }?.globalTimeUs
    }
    val nextBeatUs = remember(beatEntries, playheadUs) {
        beatEntries.firstOrNull { it.globalTimeUs > playheadUs + 60_000L }?.globalTimeUs
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(Color(0xFF0E1117))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            onClick = {
                KimoHaptics.performSnapTick(view, hapticsEnabled)
                onToggleBeatSnap(!beatSnapEnabled)
            },
            shape = CircleShape,
            color = if (beatSnapEnabled) BeatCyanSnapColor.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.06f),
            border = BorderStroke(
                width = 1.dp,
                color = if (beatSnapEnabled) BeatCyanSnapColor.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.14f)
            ),
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .defaultMinSize(minHeight = 28.dp)
                .testTag("timeline_beat_snap_toggle")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
            ) {
                Icon(
                    imageVector = AudioIcons.Waveform,
                    contentDescription = "Toggle beat snap",
                    tint = if (beatSnapEnabled) BeatCyanSnapColor else Color.White.copy(alpha = 0.72f),
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = if (beatEntries.isNotEmpty()) {
                        "Beat Snap • ${beatEntries.size}"
                    } else {
                        "Beat Snap"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (beatSnapEnabled) BeatCyanSnapColor else Color.White.copy(alpha = 0.75f)
                )
            }
        }

        Surface(
            onClick = {
                KimoHaptics.performSnapTick(view, hapticsEnabled)
                onToggleBeatPinAtPlayhead()
            },
            shape = CircleShape,
            color = if (nearBeat) BeatGoldColor.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.08f),
            border = BorderStroke(
                width = 1.dp,
                color = if (nearBeat) BeatGoldColor.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.16f)
            ),
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .defaultMinSize(minHeight = 28.dp)
                .testTag("timeline_toggle_beat_pin")
        ) {
            Text(
                text = if (nearBeat) "− Beat" else "+ Beat",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = if (nearBeat) BeatGoldColor else Color.White.copy(alpha = 0.9f),
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
            )
        }

        if (beatEntries.isNotEmpty()) {
            Surface(
                onClick = {
                    val target = prevBeatUs ?: return@Surface
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                    onJumpToBeatUs(target)
                },
                enabled = prevBeatUs != null,
                shape = CircleShape,
                color = Color.White.copy(alpha = if (prevBeatUs != null) 0.10f else 0.04f),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .defaultMinSize(minHeight = 28.dp)
                    .testTag("timeline_prev_beat")
            ) {
                Text(
                    text = "‹ Beat",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = if (prevBeatUs != null) 0.92f else 0.34f),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
            Surface(
                onClick = {
                    val target = nextBeatUs ?: return@Surface
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                    onJumpToBeatUs(target)
                },
                enabled = nextBeatUs != null,
                shape = CircleShape,
                color = Color.White.copy(alpha = if (nextBeatUs != null) 0.10f else 0.04f),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .defaultMinSize(minHeight = 28.dp)
                    .testTag("timeline_next_beat")
            ) {
                Text(
                    text = "Beat ›",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = if (nextBeatUs != null) 0.92f else 0.34f),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}

/**
 * Interactive draggable/tappable beat-drop pins aligned to the timeline ruler.
 * Tap a pin to snap the playhead onto the beat; drag horizontally to fine-tune the beat timestamp
 * with magnetic snapping and a live timestamp HUD.
 */
@Composable
fun InteractiveTimelineBeatPinsOverlay(
    beatEntries: List<TimelineBeatMarkerEntry>,
    playheadUs: Long = 0L,
    playheadUsProvider: () -> Long = { playheadUs },
    beatSnapEnabled: Boolean,
    frameRate: Int = 30,
    snapEnabled: Boolean = true,
    snapTargetsProvider: () -> List<Long> = { emptyList() },
    onMagneticSnapChanged: (Long?) -> Unit = {},
    halfViewportPx: Float,
    viewportWidthPx: Float,
    pxPerSecPx: Float,
    scrollXPx: Int = 0,
    scrollXPxProvider: () -> Int = { scrollXPx },
    hapticsEnabled: Boolean,
    onSeekToUs: (Long) -> Unit,
    onMoveBeatMarker: (trackId: String, clipId: String, beatIndex: Int, newOffsetUs: Long) -> Unit,
    onPinDragActiveChanged: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    if (beatEntries.isEmpty()) return
    val view = LocalView.current
    val density = LocalDensity.current
    val latestPxPerSec by rememberUpdatedState(pxPerSecPx.coerceAtLeast(1f))
    val latestPlayheadUsProvider by rememberUpdatedState(playheadUsProvider)
    val latestScrollXPxProvider by rememberUpdatedState(scrollXPxProvider)
    val latestSnapEnabled by rememberUpdatedState(snapEnabled)
    val latestSnapTargetsProvider by rememberUpdatedState(snapTargetsProvider)
    val latestOnMagneticSnapChanged by rememberUpdatedState(onMagneticSnapChanged)
    val latestOnMove by rememberUpdatedState(onMoveBeatMarker)
    val latestOnSeek by rememberUpdatedState(onSeekToUs)
    val latestOnPinDragActiveChanged by rememberUpdatedState(onPinDragActiveChanged)
    val pinHalfPx = with(density) { 24.dp.toPx() }

    val isLockedOnBeat by remember(beatEntries, beatSnapEnabled) {
        derivedStateOf {
            beatSnapEnabled && findNearestBeatUs(beatEntries, latestPlayheadUsProvider(), 140_000L) != null
        }
    }
    if (isLockedOnBeat) {
        Box(
            modifier = modifier
                .fillMaxHeight()
                .width(2.5.dp)
                .background(BeatCyanSnapColor.copy(alpha = 0.65f))
                .zIndex(33f)
                .testTag("timeline_beat_snap_laser")
        )
    }

    val latestHapticsEnabled by rememberUpdatedState(hapticsEnabled)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .zIndex(36f)
    ) {
        beatEntries.forEachIndexed { idx, entry ->
            key("${entry.clipId}_${entry.beatIndex}") {
                val latestEntry by rememberUpdatedState(entry)
                var dragDeltaPx by remember { mutableFloatStateOf(0f) }
                var isDraggingPin by remember { mutableStateOf(false) }
                var dragStartEntry by remember { mutableStateOf(entry) }
                var snappedGlobalUs by remember { mutableLongStateOf(entry.globalTimeUs) }

                val isVisible by remember(halfViewportPx, viewportWidthPx, pxPerSecPx) {
                    derivedStateOf {
                        val renderedGlobalUs = if (isDraggingPin) snappedGlobalUs else latestEntry.globalTimeUs
                        val xPx = halfViewportPx +
                            (renderedGlobalUs / 1_000_000f) * pxPerSecPx -
                            latestScrollXPxProvider()
                        xPx in -64f..(viewportWidthPx + 64f)
                    }
                }
                if (isVisible) {
                    val isNearPlayhead by remember {
                        derivedStateOf {
                            abs(latestEntry.globalTimeUs - latestPlayheadUsProvider()) <= 140_000L
                        }
                    }
                    val pinColor = when {
                        isDraggingPin -> BeatCyanSnapColor
                        isNearPlayhead && beatSnapEnabled -> BeatCyanSnapColor
                        else -> BeatGoldColor
                    }
                    Box(
                        contentAlignment = Alignment.TopCenter,
                        modifier = Modifier
                            .offset {
                                val anchorGlobalUs = if (isDraggingPin) dragStartEntry.globalTimeUs else latestEntry.globalTimeUs
                                val xPx = halfViewportPx +
                                    (anchorGlobalUs / 1_000_000f) * pxPerSecPx -
                                    latestScrollXPxProvider()
                                IntOffset((xPx - pinHalfPx).roundToInt(), 0)
                            }
                            .minimumInteractiveComponentSize()
                            .size(48.dp)
                            .clickable {
                                KimoHaptics.performSnapTick(view, latestHapticsEnabled)
                                latestOnSeek(latestEntry.globalTimeUs)
                            }
                            .pointerInput(entry.clipId, entry.beatIndex, frameRate) {
                                var lastSnapLineUs: Long? = null
                                var cachedTargets: List<Long> = emptyList()
                                detectHorizontalDragGestures(
                                    onDragStart = {
                                        val startEntry = latestEntry
                                        dragStartEntry = startEntry
                                        isDraggingPin = true
                                        dragDeltaPx = 0f
                                        snappedGlobalUs = startEntry.globalTimeUs
                                        lastSnapLineUs = null
                                        cachedTargets = if (latestSnapEnabled) {
                                            latestSnapTargetsProvider().filterNot {
                                                abs(it - startEntry.globalTimeUs) <= 1_000L
                                            }
                                        } else {
                                            emptyList()
                                        }
                                        latestOnPinDragActiveChanged(true)
                                        KimoHaptics.performDragStart(view, latestHapticsEnabled)
                                    },
                                    onDragCancel = {
                                        isDraggingPin = false
                                        dragDeltaPx = 0f
                                        snappedGlobalUs = latestEntry.globalTimeUs
                                        lastSnapLineUs = null
                                        cachedTargets = emptyList()
                                        latestOnMagneticSnapChanged(null)
                                        latestOnPinDragActiveChanged(false)
                                    },
                                    onDragEnd = {
                                        val startEntry = dragStartEntry
                                        val clipStartUs = startEntry.globalTimeUs - startEntry.offsetUs
                                        val finalOffsetUs = (snappedGlobalUs - clipStartUs)
                                            .coerceIn(0L, startEntry.clipDurationUs)
                                        val deltaUs = finalOffsetUs - startEntry.offsetUs
                                        isDraggingPin = false
                                        dragDeltaPx = 0f
                                        lastSnapLineUs = null
                                        cachedTargets = emptyList()
                                        latestOnMagneticSnapChanged(null)
                                        latestOnPinDragActiveChanged(false)
                                        if (abs(deltaUs) >= 15_000L) {
                                            KimoHaptics.performSnapTick(view, latestHapticsEnabled)
                                            latestOnMove(startEntry.trackId, startEntry.clipId, startEntry.beatIndex, finalOffsetUs)
                                        }
                                    },
                                    onHorizontalDrag = { change, dragAmount ->
                                        change.consume()
                                        val startEntry = dragStartEntry
                                        val clipStartUs = startEntry.globalTimeUs - startEntry.offsetUs
                                        dragDeltaPx += dragAmount
                                        val rawDeltaUs = ((dragDeltaPx / latestPxPerSec) * 1_000_000f).toLong()
                                        val nextOffsetUs = (startEntry.offsetUs + rawDeltaUs)
                                            .coerceIn(0L, startEntry.clipDurationUs)
                                        val rawGlobalUs = clipStartUs + nextOffsetUs
                                        snappedGlobalUs = if (latestSnapEnabled) {
                                            val thr = computeMagneticSnapThresholdUs(latestPxPerSec, density.density)
                                            val snap = snapEdgeMagneticallyUs(rawGlobalUs, cachedTargets, thr)
                                            if (snap.snapLineUs != lastSnapLineUs) {
                                                lastSnapLineUs = snap.snapLineUs
                                                latestOnMagneticSnapChanged(snap.snapLineUs)
                                                if (snap.didSnap) {
                                                    KimoHaptics.performSnapTick(view, latestHapticsEnabled)
                                                }
                                            }
                                            snap.snappedUs.coerceIn(clipStartUs, clipStartUs + startEntry.clipDurationUs)
                                        } else {
                                            if (lastSnapLineUs != null) {
                                                lastSnapLineUs = null
                                                latestOnMagneticSnapChanged(null)
                                            }
                                            rawGlobalUs
                                        }
                                    }
                                )
                            }
                            .testTag("timeline_beat_pin_$idx")
                    ) {
                        Box(
                            modifier = Modifier
                                .offset {
                                    val deltaPx = if (isDraggingPin) {
                                        ((snappedGlobalUs - dragStartEntry.globalTimeUs) / 1_000_000f) * latestPxPerSec
                                    } else {
                                        0f
                                    }
                                    IntOffset(deltaPx.roundToInt(), 0)
                                }
                                .padding(top = 11.dp)
                                .size(if (isDraggingPin || isNearPlayhead) 10.dp else 8.dp)
                                .rotate(45f)
                                .clip(RoundedCornerShape(2.dp))
                                .background(pinColor)
                        )
                    }

                    if (isDraggingPin) {
                        val hudHalfWidthPx = with(density) { 36.dp.toPx() }
                        val hudMaxOffsetX = (viewportWidthPx - with(density) { 72.dp.toPx() })
                            .roundToInt()
                            .coerceAtLeast(0)
                        Surface(
                            shape = CircleShape,
                            color = BeatCyanSnapColor,
                            shadowElevation = 4.dp,
                            modifier = Modifier
                                .offset {
                                    val xPx = halfViewportPx +
                                        (snappedGlobalUs / 1_000_000f) * pxPerSecPx -
                                        latestScrollXPxProvider()
                                    IntOffset(
                                        x = (xPx - hudHalfWidthPx).roundToInt().coerceIn(0, hudMaxOffsetX),
                                        y = with(density) { 30.dp.toPx() }.roundToInt()
                                    )
                                }
                                .zIndex(38f)
                                .testTag("beat_pin_drag_hud")
                        ) {
                            Text(
                                text = formatTimelineFrameClock(snappedGlobalUs, frameRate),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF061318),
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
