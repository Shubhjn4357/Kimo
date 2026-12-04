package com.kimo.feature.camera.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kimo.core.ui.icons.AppIconSize
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.CameraIcons
import com.kimo.core.ui.icons.MediaIcons
import com.kimo.design.tokens.KimoPalette
import com.kimo.feature.camera.domain.model.CameraColorMode
import com.kimo.feature.camera.domain.model.CameraUiState
import com.kimo.feature.camera.domain.model.RecordingPhase

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.ui.graphics.graphicsLayer

@Composable
fun CameraTopBar(
    state: CameraUiState,
    sensorUiRotationDeg: Float = 0f,
    onOpenSettings: () -> Unit,
    onToggleHorizontalLock: () -> Unit = {},
    onOpenStoryboard: () -> Unit,
    onImportToEditor: () -> Unit,
    onOpenClipReview: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isRecording = state.recordingPhase == RecordingPhase.RECORDING || state.recordingPhase == RecordingPhase.PAUSED
    val uiRot by animateFloatAsState(
        targetValue = sensorUiRotationDeg,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 360f),
        label = "topbar_sensor_rot"
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left: Import media shortcut OR Recording status pill (no 3-min limit!)
        if (isRecording) {
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.68f),
                modifier = Modifier.testTag("camera_recording_timer_badge")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(if (state.recordingPhase == RecordingPhase.PAUSED) KimoPalette.WarningAmber else KimoPalette.HardwareRed)
                    )
                    Text(
                        text = formatDurationMs(state.recordingDurationMs),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        softWrap = false
                    )
                    if (state.quality.maxDurationSeconds > 0) {
                        Text(
                            text = "/ ${formatDurationMs(state.quality.maxDurationSeconds * 1000L)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.72f),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        } else {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.52f),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .clickable(onClick = onImportToEditor)
                        .testTag("camera_import_media_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                    ) {
                        Icon(
                            imageVector = MediaIcons.Gallery,
                            contentDescription = "Import media into editor",
                            tint = Color.White,
                            modifier = Modifier.size(AppIconSize.Sm)
                        )
                        Text(
                            text = "Import",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.52f),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .clickable(onClick = onOpenStoryboard)
                        .testTag("camera_storyboard_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                    ) {
                        Icon(
                            imageVector = CameraIcons.Storyboard,
                            contentDescription = "Storyboard scenes",
                            tint = Color.White,
                            modifier = Modifier.size(AppIconSize.Sm)
                        )
                        if (state.storyboardScenes.isNotEmpty()) {
                            Text(
                                text = "${state.storyboardScenes.count { it.isCompleted }}/${state.storyboardScenes.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }

        // Center/Right: Quality pill + Low storage warning + Recorded clips pill
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (state.isLowStorage) {
                Surface(
                    shape = CircleShape,
                    color = KimoPalette.HardwareRed.copy(alpha = 0.85f),
                    modifier = Modifier.testTag("camera_low_storage_badge")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                    ) {
                        Icon(
                            imageVector = AppIcons.WarningFilled,
                            contentDescription = "Low storage warning",
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "${state.availableStorageMb}MB",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // Samsung-style Horizontal Lock (Super Steady) toggle pill
            Surface(
                shape = CircleShape,
                color = if (state.quality.horizontalLockEnabled) KimoPalette.FocusAmber else Color.Black.copy(alpha = 0.56f),
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(enabled = !isRecording, onClick = onToggleHorizontalLock)
                    .testTag("camera_horizon_lock_toggle")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .padding(horizontal = 9.dp, vertical = 6.dp)
                        .graphicsLayer { rotationZ = uiRot }
                ) {
                    Icon(
                        imageVector = CameraIcons.HorizonLock,
                        contentDescription = "Toggle Horizontal Lock stabilization",
                        tint = if (state.quality.horizontalLockEnabled) Color.Black else Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Lock",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (state.quality.horizontalLockEnabled) Color.Black else Color.White,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            // Quality / Settings drawer button
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color.Black.copy(alpha = 0.56f),
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(enabled = !isRecording, onClick = onOpenSettings)
                    .testTag("camera_quality_indicator")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                ) {
                    val hdrTag = if (state.quality.colorMode == CameraColorMode.HDR) " • HDR" else ""
                    Text(
                        text = "${state.quality.resolution.label} ${state.quality.fps}$hdrTag",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            // Multi-clip review & Edit entry button (never auto-opens editor until user taps!)
            if (state.sessionTakes.isNotEmpty() && !isRecording) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .clickable(onClick = onOpenClipReview)
                        .testTag("camera_review_clips_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = "Review (${state.sessionTakes.size})",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Icon(
                            imageVector = AppIcons.ChevronRight,
                            contentDescription = "Review recorded clips",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }
    }
}

private fun formatDurationMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return String.format("%02d:%02d", min, sec)
}
