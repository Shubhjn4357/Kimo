package com.kimo.features.studio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kimo.core.audio.MulticamSwitchEvent
import com.kimo.core.audio.MulticamSyncEngine
import com.kimo.core.audio.MulticamSyncResult
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.TrackType
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.AudioIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.design.components.EditsCustomActionPill
import com.kimo.design.components.EditsCustomChip
import com.kimo.design.components.StudioAlertDialog
import com.kimo.design.tokens.KimoHaptics
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Clean dedicated Multicam Audio Sync & Live Angle Switcher dialog.
 * Lets creators pair 2 video clips, auto-align them by real cached audio waveforms,
 * nudge timing by 100ms, mark live Cam A / Cam B cuts at the playhead, and commit cuts.
 */
@Composable
fun StudioMulticamDialog(
    project: EditorProject,
    playheadUs: Long,
    waveformsByKey: Map<String, List<Float>>,
    hapticsEnabled: Boolean,
    onDismiss: () -> Unit,
    onApplyOffsetToClip: (trackId: String, clipId: String, newStartUs: Long) -> Unit,
    onSplitAtAngleSwitchUs: (Long) -> Unit
) {
    val view = LocalView.current
    val videoEntries = remember(project.tracks) {
        project.tracks
            .filter { it.type == TrackType.VIDEO || it.type == TrackType.OVERLAY }
            .flatMap { track -> track.clips.map { track.id to it } }
    }
    var angleAIndex by remember { mutableIntStateOf(0) }
    var angleBIndex by remember { mutableIntStateOf(if (videoEntries.size > 1) 1 else 0) }
    var syncResult by remember { mutableStateOf<MulticamSyncResult?>(null) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var manualOffsetMs by remember { mutableLongStateOf(0L) }
    val recordedSwitches = remember { mutableStateListOf<MulticamSwitchEvent>() }
    var activeAngle by remember { mutableIntStateOf(0) }

    val angleA: Pair<String, EditorClip>? = videoEntries.getOrNull(angleAIndex)
    val angleB: Pair<String, EditorClip>? = videoEntries.getOrNull(angleBIndex)

    StudioAlertDialog(
        title = "Multicam Sync & Switch",
        body = "Align two camera angles by audio waveform and mark live angle cuts at the playhead.",
        confirmLabel = "Apply",
        dismissLabel = "Close",
        onConfirm = {
            if (angleA != null && angleB != null && angleA.second.id != angleB.second.id) {
                val targetStartUs = (angleA.second.timelineStartUs + manualOffsetMs * 1_000L).coerceAtLeast(0L)
                onApplyOffsetToClip(angleB.first, angleB.second.id, targetStartUs)
            }
            recordedSwitches.sortedBy { it.timeUs }.forEach { evt ->
                onSplitAtAngleSwitchUs(evt.timeUs)
            }
            onDismiss()
        },
        onDismiss = onDismiss,
        hapticsEnabled = hapticsEnabled
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("studio_multicam_dialog"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (videoEntries.size < 2) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Add at least 2 video clips to your timeline to sync angles and live-cut between Cam A and Cam B.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            } else {
                Text(
                    text = "Cam A (Reference)",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    videoEntries.forEachIndexed { idx, (_, clip) ->
                        EditsCustomChip(
                            label = clip.label.ifBlank { "Clip ${idx + 1}" }.take(14),
                            selected = idx == angleAIndex,
                            onClick = { angleAIndex = idx },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "multicam_cam_a_$idx"
                        )
                    }
                }

                Text(
                    text = "Cam B (Match to Cam A)",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    videoEntries.forEachIndexed { idx, (_, clip) ->
                        EditsCustomChip(
                            label = clip.label.ifBlank { "Clip ${idx + 1}" }.take(14),
                            selected = idx == angleBIndex,
                            onClick = { angleBIndex = idx },
                            hapticsEnabled = hapticsEnabled,
                            testTag = "multicam_cam_b_$idx"
                        )
                    }
                }

                Button(
                    onClick = {
                        KimoHaptics.performConfirm(view, hapticsEnabled)
                        val clipA = angleA?.second
                        val clipB = angleB?.second
                        val envA = clipA?.waveformCacheKey?.let { waveformsByKey[it] }
                            ?: clipA?.assetId?.let { waveformsByKey[it] }
                        val envB = clipB?.waveformCacheKey?.let { waveformsByKey[it] }
                            ?: clipB?.assetId?.let { waveformsByKey[it] }
                        if (envA != null && envB != null && envA.size >= 4 && envB.size >= 4) {
                            val result = MulticamSyncEngine.computeSyncOffsetMs(
                                envA.toFloatArray(),
                                envB.toFloatArray()
                            )
                            syncResult = result
                            manualOffsetMs = result.offsetMs
                            statusMessage = "Synced: ${formatOffsetMs(result.offsetMs)} (${(result.confidence * 100f).roundToInt()}% match)"
                        } else {
                            syncResult = null
                            statusMessage = "Audio waveform unavailable for one clip — use ±100ms nudge below."
                        }
                    },
                    enabled = angleA != null && angleB != null && angleA.second.id != angleB.second.id,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("multicam_auto_sync_btn")
                ) {
                    Icon(
                        imageVector = AudioIcons.Waveform,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Auto-Sync by Audio")
                }

                statusMessage?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = if (syncResult != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    EditsCustomActionPill(
                        text = "-100ms",
                        onClick = { manualOffsetMs -= 100L },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "multicam_nudge_back"
                    )
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            .padding(vertical = 8.dp)
                    ) {
                        Text(
                            text = formatOffsetMs(manualOffsetMs),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    EditsCustomActionPill(
                        text = "+100ms",
                        onClick = { manualOffsetMs += 100L },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "multicam_nudge_fwd"
                    )
                }

                Text(
                    text = "Live Angle Switch at Playhead (${String.format(Locale.US, "%.1fs", playheadUs / 1_000_000f)})",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                            activeAngle = 0
                            recordedSwitches += MulticamSwitchEvent(timeUs = playheadUs, angleIndex = 0)
                        },
                        border = BorderStroke(
                            if (activeAngle == 0) 1.5.dp else 1.dp,
                            if (activeAngle == 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("multicam_switch_a")
                    ) {
                        Text("Cut Cam A")
                    }
                    OutlinedButton(
                        onClick = {
                            KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                            activeAngle = 1
                            recordedSwitches += MulticamSwitchEvent(timeUs = playheadUs, angleIndex = 1)
                        },
                        border = BorderStroke(
                            if (activeAngle == 1) 1.5.dp else 1.dp,
                            if (activeAngle == 1) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("multicam_switch_b")
                    ) {
                        Text("Cut Cam B")
                    }
                }
                if (recordedSwitches.isNotEmpty()) {
                    Text(
                        text = "${recordedSwitches.size} angle cut${if (recordedSwitches.size == 1) "" else "s"} queued — tap Apply to split timeline.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

private fun formatOffsetMs(offsetMs: Long): String {
    val sec = offsetMs / 1000.0
    return if (offsetMs >= 0L) String.format(Locale.US, "+%.2fs", sec)
    else String.format(Locale.US, "%.2fs", sec)
}
