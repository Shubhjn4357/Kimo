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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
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
 * Tap a pin to snap the playhead onto the beat; drag horizontally to fine-tune the beat timestamp.
 */
@Composable
fun InteractiveTimelineBeatPinsOverlay(
    beatEntries: List<TimelineBeatMarkerEntry>,
    playheadUs: Long,
    beatSnapEnabled: Boolean,
    halfViewportPx: Float,
    viewportWidthPx: Float,
    pxPerSecPx: Float,
    scrollXPx: Int,
    topPaddingDp: Dp,
    hapticsEnabled: Boolean,
    onSeekToUs: (Long) -> Unit,
    onMoveBeatMarker: (trackId: String, clipId: String, beatIndex: Int, newOffsetUs: Long) -> Unit,
    modifier: Modifier = Modifier
) {
    if (beatEntries.isEmpty()) return
    val view = LocalView.current
    val latestPxPerSec by rememberUpdatedState(pxPerSecPx.coerceAtLeast(1f))
    val latestOnMove by rememberUpdatedState(onMoveBeatMarker)
    val latestOnSeek by rememberUpdatedState(onSeekToUs)

    // Magnetic beat-snap center pulse when playhead locks onto a beat
    val isLockedOnBeat = beatSnapEnabled && findNearestBeatUs(beatEntries, playheadUs, 140_000L) != null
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

    Box(
        modifier = Modifier
            .padding(top = topPaddingDp)
            .fillMaxWidth()
            .height(22.dp)
            .zIndex(34.5f)
    ) {
        beatEntries.forEachIndexed { idx, entry ->
            key("${entry.clipId}_${entry.beatIndex}_${entry.offsetUs}") {
                var dragDeltaPx by remember { mutableFloatStateOf(0f) }
                var isDraggingPin by remember { mutableStateOf(false) }
                val baseXPx = halfViewportPx + (entry.globalTimeUs / 1_000_000f) * pxPerSecPx - scrollXPx
                val renderedXPx = baseXPx + dragDeltaPx
                if (renderedXPx in -40f..(viewportWidthPx + 40f)) {
                    val isNearPlayhead = abs(entry.globalTimeUs - playheadUs) <= 140_000L
                    val pinColor = when {
                        isDraggingPin -> BeatCyanSnapColor
                        isNearPlayhead && beatSnapEnabled -> BeatCyanSnapColor
                        else -> BeatGoldColor
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .offset { IntOffset((renderedXPx - 14f).roundToInt(), 0) }
                            .size(28.dp, 22.dp)
                            .clickable {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                latestOnSeek(entry.globalTimeUs)
                            }
                            .pointerInput(entry.clipId, entry.beatIndex, entry.offsetUs) {
                                detectHorizontalDragGestures(
                                    onDragStart = {
                                        isDraggingPin = true
                                        dragDeltaPx = 0f
                                        KimoHaptics.performDragStart(view, hapticsEnabled)
                                    },
                                    onDragCancel = {
                                        isDraggingPin = false
                                        dragDeltaPx = 0f
                                    },
                                    onDragEnd = {
                                        val deltaUs = ((dragDeltaPx / latestPxPerSec) * 1_000_000f).toLong()
                                        val nextOffsetUs = (entry.offsetUs + deltaUs)
                                            .coerceIn(0L, entry.clipDurationUs)
                                        isDraggingPin = false
                                        dragDeltaPx = 0f
                                        if (abs(deltaUs) >= 15_000L) {
                                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                                            latestOnMove(entry.trackId, entry.clipId, entry.beatIndex, nextOffsetUs)
                                        }
                                    },
                                    onHorizontalDrag = { change, dragAmount ->
                                        change.consume()
                                        dragDeltaPx += dragAmount
                                    }
                                )
                            }
                            .testTag("timeline_beat_pin_$idx")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(if (isDraggingPin || isNearPlayhead) 10.dp else 8.dp)
                                .rotate(45f)
                                .clip(RoundedCornerShape(2.dp))
                                .background(pinColor)
                        )
                    }
                }
            }
        }
    }
}
