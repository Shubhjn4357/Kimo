package com.kimo.feature.camera.presentation.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kimo.core.ui.icons.AppIconSize
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.CameraIcons
import com.kimo.core.ui.icons.MediaIcons
import com.kimo.design.components.StudioOdometerText
import com.kimo.design.components.StudioTallyDot
import com.kimo.design.tokens.JetBrainsMonoFontFamily
import com.kimo.design.tokens.KimoPalette
import com.kimo.feature.camera.domain.model.CameraColorMode
import com.kimo.feature.camera.domain.model.CameraFlashMode
import com.kimo.feature.camera.domain.model.CameraUiState
import com.kimo.feature.camera.domain.model.RecordingPhase

/**
 * Integrated, pill-free flagship Camera Top Header (inspired by Leica Lux, Halide, & Nothing OS):
 * - Uses a subtle edge-to-edge optical top scrim instead of disconnected floating bordered pills.
 * - Crisp borderless iconographic actions separated by fine hairlines and tabular monospace telemetry.
 * - Subtle text/icon shadow ensures effortless legibility over bright or dark live scenes.
 */
@Composable
fun CameraTopBar(
    state: CameraUiState,
    sensorUiRotationDeg: Float = 0f,
    onOpenToolsWindow: () -> Unit,
    onOpenStoryboard: () -> Unit,
    onImportToEditor: () -> Unit,
    onOpenClipReview: () -> Unit,
    onSetProSubModeVideo: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val isRecording = state.recordingPhase == RecordingPhase.RECORDING || state.recordingPhase == RecordingPhase.PAUSED
    val uiRot by animateFloatAsState(
        targetValue = sensorUiRotationDeg,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 360f),
        label = "topbar_sensor_rot"
    )
    val legibleShadow = Shadow(
        color = Color.Black.copy(alpha = 0.55f),
        offset = Offset(0f, 1.5f),
        blurRadius = 4f
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to Color.Black.copy(alpha = 0.60f),
                        0.68f to Color.Black.copy(alpha = 0.22f),
                        1.0f to Color.Transparent
                    )
                )
            )
            .padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 14.dp)
            .testTag("camera_top_bar")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left: Integrated borderless Import + hairline + Storyboard OR live Recording Telemetry
            if (isRecording) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .padding(horizontal = 4.dp, vertical = 6.dp)
                        .testTag("camera_recording_timer_badge")
                ) {
                    StudioTallyDot(
                        active = state.recordingPhase == RecordingPhase.RECORDING,
                        color = if (state.recordingPhase == RecordingPhase.PAUSED) KimoPalette.WarningAmber else KimoPalette.HardwareRed,
                        dotSize = 8.dp
                    )
                    StudioOdometerText(
                        text = formatDurationMs(state.recordingDurationMs),
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            letterSpacing = 0.8.sp,
                            shadow = legibleShadow
                        ),
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    if (state.quality.maxDurationSeconds > 0) {
                        Text(
                            text = "/ ${formatDurationMs(state.quality.maxDurationSeconds * 1000L)}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                shadow = legibleShadow
                            ),
                            color = Color.White.copy(alpha = 0.68f),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            } else {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onImportToEditor)
                            .padding(horizontal = 6.dp, vertical = 8.dp)
                            .testTag("camera_import_media_button")
                    ) {
                        Icon(
                            imageVector = MediaIcons.Gallery,
                            contentDescription = "Import media into editor",
                            tint = Color.White,
                            modifier = Modifier
                                .size(AppIconSize.Sm)
                                .graphicsLayer { rotationZ = uiRot }
                        )
                        Text(
                            text = "IMPORT",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.9.sp,
                                shadow = legibleShadow
                            ),
                            color = Color.White.copy(alpha = 0.95f),
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    // Delicate Leica-style vertical hairline separator
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(14.dp)
                            .background(Color.White.copy(alpha = 0.24f))
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onOpenStoryboard)
                            .padding(horizontal = 8.dp, vertical = 8.dp)
                            .testTag("camera_storyboard_button")
                    ) {
                        Icon(
                            imageVector = CameraIcons.Storyboard,
                            contentDescription = "Storyboard scenes",
                            tint = Color.White.copy(alpha = 0.92f),
                            modifier = Modifier
                                .size(AppIconSize.Sm)
                                .graphicsLayer { rotationZ = uiRot }
                        )
                        if (state.storyboardScenes.isNotEmpty()) {
                            Text(
                                text = "${state.storyboardScenes.count { it.isCompleted }}/${state.storyboardScenes.size}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    shadow = legibleShadow
                                ),
                                color = Color.White.copy(alpha = 0.90f)
                            )
                        }
                    }
                }
            }

            // Center: Clean pill-free top PHOTO · VIDEO option selector in PRO and DUAL modes
            if (!isRecording && (state.captureMode == com.kimo.feature.camera.domain.model.CameraCaptureMode.PRO ||
                    state.captureMode == com.kimo.feature.camera.domain.model.CameraCaptureMode.DUAL)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.testTag("pro_submode_toggle")
                ) {
                    val photoSelected = !state.manualPro.proSubModeVideo
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { onSetProSubModeVideo(false) }
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                            .testTag("pro_submode_photo")
                    ) {
                        Text(
                            text = "PHOTO",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                fontWeight = if (photoSelected) FontWeight.ExtraBold else FontWeight.Medium,
                                letterSpacing = 0.9.sp,
                                shadow = legibleShadow
                            ),
                            color = if (photoSelected) Color.White else Color.White.copy(alpha = 0.56f),
                            maxLines = 1,
                            softWrap = false
                        )
                        Box(
                            modifier = Modifier
                                .width(22.dp)
                                .height(2.dp)
                                .background(if (photoSelected) KimoPalette.FocusGold else Color.Transparent)
                        )
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { onSetProSubModeVideo(true) }
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                            .testTag("pro_submode_video")
                    ) {
                        Text(
                            text = "VIDEO",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                fontWeight = if (!photoSelected) FontWeight.ExtraBold else FontWeight.Medium,
                                letterSpacing = 0.9.sp,
                                shadow = legibleShadow
                            ),
                            color = if (!photoSelected) KimoPalette.RecordingCrimson else Color.White.copy(alpha = 0.56f),
                            maxLines = 1,
                            softWrap = false
                        )
                        Box(
                            modifier = Modifier
                                .width(22.dp)
                                .height(2.dp)
                                .background(if (!photoSelected) KimoPalette.RecordingCrimson else Color.Transparent)
                        )
                    }
                }
            }

            // Right: Borderless micro-telemetry status (Flash / HDR / Low storage) + sleek inline Review CTA
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!isRecording && state.flashMode != CameraFlashMode.OFF) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .clickable(onClick = onOpenToolsWindow)
                            .padding(6.dp)
                            .testTag("camera_header_flash_status")
                    ) {
                        Icon(
                            imageVector = if (state.flashMode == CameraFlashMode.AUTO) CameraIcons.FlashAuto else CameraIcons.FlashOn,
                            contentDescription = "Flash ${state.flashMode.label}",
                            tint = KimoPalette.FocusGold,
                            modifier = Modifier
                                .size(18.dp)
                                .graphicsLayer { rotationZ = uiRot }
                        )
                    }
                }

                if (!isRecording && state.quality.colorMode == CameraColorMode.HDR) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onOpenToolsWindow)
                            .padding(horizontal = 6.dp, vertical = 6.dp)
                            .testTag("camera_header_hdr_status")
                    ) {
                        Text(
                            text = "HDR",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp,
                                shadow = legibleShadow
                            ),
                            color = KimoPalette.FocusGold
                        )
                        Box(
                            modifier = Modifier
                                .width(16.dp)
                                .height(1.5.dp)
                                .background(KimoPalette.FocusGold.copy(alpha = 0.85f))
                        )
                    }
                }

                if (state.isLowStorage) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier
                            .padding(horizontal = 4.dp, vertical = 4.dp)
                            .testTag("camera_low_storage_badge")
                    ) {
                        Icon(
                            imageVector = AppIcons.WarningFilled,
                            contentDescription = "Low storage warning",
                            tint = KimoPalette.HardwareRed,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "${state.availableStorageMb}MB",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                shadow = legibleShadow
                            ),
                            color = KimoPalette.HardwareRed
                        )
                    }
                }

                if (state.sessionTakes.isNotEmpty() && !isRecording) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.20f))
                            .border(1.dp, Color.White.copy(alpha = 0.80f), CircleShape)
                            .clickable(onClick = onOpenClipReview)
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                            .testTag("camera_review_clips_button")
                    ) {
                        Text(
                            text = "REVIEW ${state.sessionTakes.size}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.7.sp,
                                shadow = legibleShadow
                            ),
                            color = Color.White
                        )
                        Icon(
                            imageVector = AppIcons.ChevronRight,
                            contentDescription = "Review recorded clips",
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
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
