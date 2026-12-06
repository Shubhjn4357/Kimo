package com.kimo.feature.camera.presentation.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kimo.core.ui.icons.AppIconSize
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.CameraIcons
import com.kimo.core.ui.icons.MediaIcons
import com.kimo.design.components.GlassMaterialVariant
import com.kimo.design.components.LiquidGlassSpec
import com.kimo.design.components.kimoLiquidGlassSurface
import com.kimo.design.tokens.KimoPalette
import com.kimo.feature.camera.domain.model.CameraColorMode
import com.kimo.feature.camera.domain.model.CameraFlashMode
import com.kimo.feature.camera.domain.model.CameraUiState
import com.kimo.feature.camera.domain.model.RecordingPhase

/**
 * Clean minimal iPhone-style Camera Top Bar:
 * - Zero duplicate Resolution, FPS, or H-Lock text pills (those live inside CameraToolsOptionWindow).
 * - Shows Import + Storyboard on left (or live Recording Timer while capturing).
 * - Right side keeps subtle non-duplicate active status icons + Low Storage alert + Review Clips CTA.
 */
@Composable
fun CameraTopBar(
    state: CameraUiState,
    sensorUiRotationDeg: Float = 0f,
    onOpenToolsWindow: () -> Unit,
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
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag("camera_top_bar"),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left: Import media + Storyboard OR Recording timer badge
        if (isRecording) {
            Box(
                modifier = Modifier
                    .kimoLiquidGlassSurface(
                        spec = LiquidGlassSpec(
                            variant = GlassMaterialVariant.REGULAR,
                            cornerRadius = 999.dp,
                            tintColor = Color(0xFF141820).copy(alpha = 0.66f),
                            darkBackdrop = true,
                            interactive = false
                        ),
                        shape = CircleShape
                    )
                    .testTag("camera_recording_timer_badge")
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
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .kimoLiquidGlassSurface(
                            spec = LiquidGlassSpec(
                                variant = GlassMaterialVariant.CLEAR,
                                cornerRadius = 999.dp,
                                tintColor = Color(0xFF161B24).copy(alpha = 0.46f),
                                darkBackdrop = true
                            ),
                            shape = CircleShape
                        )
                        .clickable(onClick = onImportToEditor)
                        .testTag("camera_import_media_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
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
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .kimoLiquidGlassSurface(
                            spec = LiquidGlassSpec(
                                variant = GlassMaterialVariant.CLEAR,
                                cornerRadius = 999.dp,
                                tintColor = Color(0xFF161B24).copy(alpha = 0.46f),
                                darkBackdrop = true
                            ),
                            shape = CircleShape
                        )
                        .clickable(onClick = onOpenStoryboard)
                        .testTag("camera_storyboard_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp)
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

        // Right: Minimal active micro-indicators (Flash/HDR when active) + Low storage + Review Clips CTA
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!isRecording && state.flashMode != CameraFlashMode.OFF) {
                Box(
                    modifier = Modifier
                        .kimoLiquidGlassSurface(
                            spec = LiquidGlassSpec(
                                variant = GlassMaterialVariant.CLEAR,
                                cornerRadius = 999.dp,
                                tintColor = Color(0xFF161B24).copy(alpha = 0.48f),
                                darkBackdrop = true
                            ),
                            shape = CircleShape
                        )
                        .clickable(onClick = onOpenToolsWindow)
                        .testTag("camera_header_flash_status")
                ) {
                    Icon(
                        imageVector = if (state.flashMode == CameraFlashMode.AUTO) CameraIcons.FlashAuto else CameraIcons.FlashOn,
                        contentDescription = "Flash ${state.flashMode.label}",
                        tint = KimoPalette.FocusGold,
                        modifier = Modifier
                            .padding(8.dp)
                            .size(16.dp)
                            .graphicsLayer { rotationZ = uiRot }
                    )
                }
            }

            if (!isRecording && state.quality.colorMode == CameraColorMode.HDR) {
                Box(
                    modifier = Modifier
                        .kimoLiquidGlassSurface(
                            spec = LiquidGlassSpec(
                                variant = GlassMaterialVariant.CLEAR,
                                cornerRadius = 999.dp,
                                tintColor = Color(0xFF161B24).copy(alpha = 0.48f),
                                darkBackdrop = true
                            ),
                            shape = CircleShape
                        )
                        .clickable(onClick = onOpenToolsWindow)
                        .testTag("camera_header_hdr_status")
                ) {
                    Text(
                        text = "HDR",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = KimoPalette.FocusGold,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                    )
                }
            }

            if (state.isLowStorage) {
                Box(
                    modifier = Modifier
                        .kimoLiquidGlassSurface(
                            spec = LiquidGlassSpec(
                                variant = GlassMaterialVariant.TINTED,
                                cornerRadius = 999.dp,
                                tintColor = KimoPalette.HardwareRed.copy(alpha = 0.85f),
                                darkBackdrop = true,
                                interactive = false
                            ),
                            shape = CircleShape
                        )
                        .testTag("camera_low_storage_badge")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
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

            if (state.sessionTakes.isNotEmpty() && !isRecording) {
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .kimoLiquidGlassSurface(
                            spec = LiquidGlassSpec(
                                variant = GlassMaterialVariant.TINTED,
                                cornerRadius = 999.dp,
                                tintColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.88f),
                                darkBackdrop = true
                            ),
                            shape = CircleShape
                        )
                        .clickable(onClick = onOpenClipReview)
                        .testTag("camera_review_clips_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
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
