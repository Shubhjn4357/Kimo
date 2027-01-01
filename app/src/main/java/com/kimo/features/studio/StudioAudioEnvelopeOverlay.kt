package com.kimo.features.studio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kimo.core.audio.AudioDuckingEnvelopeEngine
import com.kimo.core.model.EditorClip
import com.kimo.core.model.Keyframe
import com.kimo.core.model.KeyframeProperty
import com.kimo.core.model.TimelineMarker
import com.kimo.core.model.TimelineMarkerType
import com.kimo.core.ui.icons.AppIcons
import com.kimo.design.components.StudioExpressiveButtonGroup
import com.kimo.design.tokens.KimoHaptics
import kotlin.math.abs
import kotlin.math.hypot

internal val TIMELINE_MARKER_PALETTE = listOf(
    0xFFF5C451L, // Warm Amber
    0xFF38BDF8L, // Electric Cyan
    0xFF34D399L, // Emerald
    0xFFFB7185L, // Rose
    0xFFA78BFAL, // Violet
    0xFFFFFFFFL  // Pure White
)

/**
 * Interactive on-clip Audio Volume Envelope Rubber-Band overlay rendered right over
 * audio waveforms in the timeline:
 * - Always draws the glowing volume curve (including speech auto-ducking dips!) whenever
 *   a clip has VOLUME keyframes or is in Envelope edit mode.
 * - When [interactive] is true (selected clip + Envelope mode active):
 *   • Tap anywhere on the rubber-band -> drops a new volume dot with haptic tick
 *   • Drag any dot vertically/horizontally -> adjusts gain (`-∞ dB` to `+6 dB`) with magnetic
 *     0 dB (100%) center snap and live floating dB HUD pill
 *   • Drag a dot off the clip vertically -> glows rose and deletes the dot on release
 */
@Composable
fun StudioAudioEnvelopeOverlay(
    clip: EditorClip,
    clipDurationUs: Long,
    interactive: Boolean,
    hapticsEnabled: Boolean,
    onUpsertPoint: (pointId: String?, timeOffsetUs: Long, gainLinear: Float, recordUndo: Boolean) -> Unit,
    onDeletePoint: (pointId: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val volumeKeyframes = remember(clip.keyframes) {
        clip.keyframes
            .filter { it.enabled && it.property == KeyframeProperty.VOLUME }
            .sortedBy { it.timeOffsetUs }
    }
    if (!interactive && volumeKeyframes.isEmpty()) return

    val view = LocalView.current
    val density = LocalDensity.current
    val baseGain = clip.audioEnhancement.volume.coerceIn(0.0f, 2.0f)
    val safeDurUs = clipDurationUs.coerceAtLeast(100_000L)
    val hitRadiusPx = with(density) { 18.dp.toPx() }
    val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f) }

    val latestKeyframes by rememberUpdatedState(volumeKeyframes)
    val latestOnUpsert by rememberUpdatedState(onUpsertPoint)
    val latestOnDelete by rememberUpdatedState(onDeletePoint)
    val latestBaseGain by rememberUpdatedState(baseGain)
    val latestHapticsEnabled by rememberUpdatedState(hapticsEnabled)

    var activeDotId by remember(clip.id) { mutableStateOf<String?>(null) }
    var activeHudText by remember(clip.id) { mutableStateOf<String?>(null) }
    var isDraggingOffToDelete by remember(clip.id) { mutableStateOf(false) }
    var liveDragFracX by remember(clip.id) { mutableFloatStateOf(0f) }
    var liveDragGain by remember(clip.id) { mutableFloatStateOf(baseGain) }

    fun gainToY(gain: Float, height: Float): Float {
        val pad = 6f
        val usableH = (height - pad * 2f).coerceAtLeast(8f)
        // Map linear 0.0..2.0 (where 1.0 = 0 dB sits dead-center) onto usableH
        val norm = (gain.coerceIn(0f, 2.0f) / 2.0f)
        return pad + (1f - norm) * usableH
    }

    fun yToGain(y: Float, height: Float): Float {
        val pad = 6f
        val usableH = (height - pad * 2f).coerceAtLeast(8f)
        val norm = (1f - ((y - pad) / usableH)).coerceIn(0f, 1f)
        val raw = norm * 2.0f
        // Magnetic 0.0 dB (1.0f) center snap detent
        return if (abs(raw - 1.0f) < 0.06f) 1.0f else raw
    }

    val gestureMod = if (interactive) {
        Modifier.pointerInput(clip.id, safeDurUs) {
            val touchSlop = viewConfiguration.touchSlop
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val w = size.width.toFloat().coerceAtLeast(1f)
                val h = size.height.toFloat().coerceAtLeast(1f)
                val kfs = latestKeyframes
                val hitKf = kfs.minByOrNull { kf ->
                    val kx = (kf.timeOffsetUs.toFloat() / safeDurUs.toFloat()).coerceIn(0f, 1f) * w
                    val ky = gainToY(kf.value, h)
                    hypot((down.position.x - kx).toDouble(), (down.position.y - ky).toDouble()).toFloat()
                }?.takeIf { kf ->
                    val kx = (kf.timeOffsetUs.toFloat() / safeDurUs.toFloat()).coerceIn(0f, 1f) * w
                    val ky = gainToY(kf.value, h)
                    hypot((down.position.x - kx).toDouble(), (down.position.y - ky).toDouble()).toFloat() <= hitRadiusPx
                }

                var draggingId: String? = hitKf?.id
                var moved = false
                var yieldedToScroll = false
                var snappedUnity = false
                var latestTimeUs = hitKf?.timeOffsetUs
                    ?: ((down.position.x / w).coerceIn(0f, 1f) * safeDurUs).toLong()
                var latestGain = hitKf?.value ?: yToGain(down.position.y, h)

                if (hitKf != null) {
                    activeDotId = hitKf.id
                    liveDragFracX = (hitKf.timeOffsetUs.toFloat() / safeDurUs.toFloat()).coerceIn(0f, 1f)
                    liveDragGain = hitKf.value
                    activeHudText = AudioDuckingEnvelopeEngine.formatGainDbLabel(hitKf.value)
                    KimoHaptics.performSnapTick(view, latestHapticsEnabled)
                    down.consume()
                }

                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) break
                    if (hitKf == null && !moved && change.isConsumed) {
                        yieldedToScroll = true
                        break
                    }
                    val pos = change.position
                    val dx = abs(pos.x - down.position.x)
                    val dy = abs(pos.y - down.position.y)
                    val distFromDown = hypot(dx.toDouble(), dy.toDouble()).toFloat()
                    if (!moved && distFromDown > touchSlop) {
                        if (hitKf == null && dx > dy * 1.15f) {
                            yieldedToScroll = true
                            break
                        }
                        moved = true
                        if (draggingId == null) {
                            // Create a dot when dragging vertically on the curve
                            draggingId = "kf_vol_${System.nanoTime()}"
                            activeDotId = draggingId
                        }
                    }
                    if (moved && draggingId != null) {
                        val offClip = pos.y < -26f || pos.y > h + 26f
                        if (offClip != isDraggingOffToDelete) {
                            isDraggingOffToDelete = offClip
                            KimoHaptics.performSnapTick(view, latestHapticsEnabled)
                        }
                        val nextFracX = (pos.x / w).coerceIn(0f, 1f)
                        val nextGain = yToGain(pos.y, h)
                        if (nextGain == 1.0f && !snappedUnity) {
                            snappedUnity = true
                            KimoHaptics.performSnapTick(view, latestHapticsEnabled)
                        } else if (nextGain != 1.0f) {
                            snappedUnity = false
                        }
                        latestTimeUs = (nextFracX * safeDurUs).toLong()
                        latestGain = nextGain
                        liveDragFracX = nextFracX
                        liveDragGain = nextGain
                        activeHudText = if (offClip) "Release to delete" else AudioDuckingEnvelopeEngine.formatGainDbLabel(nextGain)
                        if (!offClip) {
                            latestOnUpsert(draggingId, latestTimeUs, latestGain, false)
                        }
                        change.consume()
                    }
                }

                if (yieldedToScroll) {
                    activeDotId = null
                    activeHudText = null
                    isDraggingOffToDelete = false
                    return@awaitEachGesture
                }

                if (isDraggingOffToDelete && draggingId != null) {
                    latestOnDelete(draggingId)
                    KimoHaptics.performConfirm(view, latestHapticsEnabled)
                } else if (!moved && hitKf == null) {
                    // Single tap on rubber-band inserts a new envelope point cleanly
                    val tapTimeUs = ((down.position.x / w).coerceIn(0f, 1f) * safeDurUs).toLong()
                    val tapGain = yToGain(down.position.y, h)
                    latestOnUpsert(null, tapTimeUs, tapGain, true)
                    KimoHaptics.performConfirm(view, latestHapticsEnabled)
                } else if (moved && draggingId != null) {
                    latestOnUpsert(draggingId, latestTimeUs, latestGain, true)
                }
                activeDotId = null
                activeHudText = null
                isDraggingOffToDelete = false
            }
        }
    } else Modifier

    Box(
        modifier = modifier
            .fillMaxSize()
            .then(gestureMod)
            .testTag("audio_envelope_overlay_${clip.id}")
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val unityY = gainToY(1.0f, h)

            // Subtle 0 dB center reference line in interactive mode
            if (interactive) {
                drawLine(
                    color = Color.White.copy(alpha = 0.22f),
                    start = Offset(0f, unityY),
                    end = Offset(w, unityY),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = dashEffect
                )
            }

            // Build ordered points for rendering the luminous rubber-band curve
            val pts: List<Pair<Keyframe?, Offset>> = if (volumeKeyframes.isEmpty()) {
                val y = gainToY(baseGain, h)
                listOf(null to Offset(0f, y), null to Offset(w, y))
            } else {
                buildList {
                    val first = volumeKeyframes.first()
                    val firstX = (first.timeOffsetUs.toFloat() / safeDurUs.toFloat()).coerceIn(0f, 1f) * w
                    val firstY = gainToY(first.value, h)
                    if (firstX > 2f) add(null to Offset(0f, firstY))
                    volumeKeyframes.forEach { kf ->
                        val isDragged = kf.id == activeDotId
                        val x = if (isDragged) liveDragFracX * w else (kf.timeOffsetUs.toFloat() / safeDurUs.toFloat()).coerceIn(0f, 1f) * w
                        val y = if (isDragged) gainToY(liveDragGain, h) else gainToY(kf.value, h)
                        add(kf to Offset(x, y))
                    }
                    val last = volumeKeyframes.last()
                    val lastX = (last.timeOffsetUs.toFloat() / safeDurUs.toFloat()).coerceIn(0f, 1f) * w
                    val lastY = gainToY(last.value, h)
                    if (lastX < w - 2f) add(null to Offset(w, lastY))
                }
            }

            if (pts.size >= 2) {
                val linePath = Path().apply {
                    moveTo(pts.first().second.x, pts.first().second.y)
                    for (i in 1 until pts.size) {
                        lineTo(pts[i].second.x, pts[i].second.y)
                    }
                }
                val fillPath = Path().apply {
                    addPath(linePath)
                    lineTo(pts.last().second.x, h)
                    lineTo(pts.first().second.x, h)
                    close()
                }
                val accent = if (isDraggingOffToDelete) Color(0xFFFB7185) else Color(0xFF34D399)
                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(accent.copy(alpha = 0.24f), accent.copy(alpha = 0.02f))
                    )
                )
                drawPath(
                    path = linePath,
                    color = accent,
                    style = Stroke(width = if (interactive) 2.2.dp.toPx() else 1.5.dp.toPx(), cap = StrokeCap.Round)
                )

                // Draw draggable rubber-band control dots
                pts.forEach { (kf, pt) ->
                    if (kf != null) {
                        val isActive = kf.id == activeDotId
                        val dotColor = if (isActive && isDraggingOffToDelete) Color(0xFFFB7185) else accent
                        val radius = if (isActive) 6.dp.toPx() else if (interactive) 4.5.dp.toPx() else 2.8.dp.toPx()
                        drawCircle(color = Color(0xFF0A0B0E), radius = radius + 1.5.dp.toPx(), center = pt)
                        drawCircle(color = dotColor, radius = radius, center = pt)
                    }
                }
            }
        }

        // Live dB readout micro-pill while dragging an envelope dot
        val hud = activeHudText
        if (hud != null) {
            Surface(
                shape = CircleShape,
                color = if (isDraggingOffToDelete) Color(0xFF9F1239) else Color(0xEE0A0B0E),
                border = BorderStroke(
                    1.dp,
                    if (isDraggingOffToDelete) Color(0xFFFB7185) else Color(0xFF34D399)
                ),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 2.dp)
            ) {
                Text(
                    text = hud,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }
    }
}

/**
 * Compact dark studio dialog for editing a Timeline Marker's label, type (Chapter/Beat/Note),
 * color flag, or deleting it. Triggered by long-pressing any marker flag on the ruler.
 */
@Composable
fun StudioMarkerEditDialog(
    marker: TimelineMarker,
    hapticsEnabled: Boolean,
    onSave: (label: String, colorHex: Long, type: TimelineMarkerType) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val view = LocalView.current
    var labelDraft by remember(marker.id) { mutableStateOf(marker.label) }
    var colorDraft by remember(marker.id) { mutableStateOf(marker.colorHex) }
    var typeDraft by remember(marker.id) { mutableStateOf(marker.type) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF141821),
        titleContentColor = Color.White,
        textContentColor = Color.White,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(Color(colorDraft))
                )
                Text(
                    text = "Edit Marker · ${formatMarkerTimestamp(marker.timeUs)}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = labelDraft,
                    onValueChange = { labelDraft = it.take(28) },
                    label = { Text("Marker label") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("marker_edit_label_input")
                )

                StudioExpressiveButtonGroup(
                    items = TimelineMarkerType.entries,
                    selectedItem = typeDraft,
                    labelFor = { it.label },
                    onSelect = { typeDraft = it },
                    scrollable = false,
                    hapticsEnabled = hapticsEnabled,
                    testTagPrefix = "marker_type"
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    TIMELINE_MARKER_PALETTE.forEachIndexed { idx, hex ->
                        val selected = colorDraft == hex
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    colorDraft = hex
                                }
                                .testTag("marker_color_$idx")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(Color(hex))
                                    .border(
                                        width = if (selected) 2.5.dp else 1.dp,
                                        color = if (selected) Color.White else Color.White.copy(alpha = 0.25f),
                                        shape = CircleShape
                                    )
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    KimoHaptics.performConfirm(view, hapticsEnabled)
                    onSave(labelDraft.trim(), colorDraft, typeDraft)
                },
                modifier = Modifier.testTag("marker_edit_save_btn")
            ) {
                Text("Save", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(
                    onClick = {
                        KimoHaptics.performConfirm(view, hapticsEnabled)
                        onDelete()
                    },
                    modifier = Modifier.testTag("marker_edit_delete_btn")
                ) {
                    Icon(
                        imageVector = AppIcons.Delete,
                        contentDescription = "Delete marker",
                        tint = Color(0xFFFB7185),
                        modifier = Modifier.size(16.dp)
                    )
                    Text(" Delete", color = Color(0xFFFB7185))
                }
                TextButton(onClick = onDismiss) {
                    Text("Cancel")
                }
            }
        }
    )
}

private fun formatMarkerTimestamp(timeUs: Long): String {
    val totalMs = (timeUs.coerceAtLeast(0L) / 1000L)
    val mins = totalMs / 60_000L
    val secs = (totalMs % 60_000L) / 1000L
    val tenths = (totalMs % 1000L) / 100L
    return String.format("%02d:%02d.%d", mins, secs, tenths)
}
