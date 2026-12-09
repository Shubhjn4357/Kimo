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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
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
import com.kimo.feature.camera.domain.model.CameraCaptureMode
import com.kimo.feature.camera.domain.model.CameraColorMode
import com.kimo.feature.camera.domain.model.CameraFlashMode
import com.kimo.feature.camera.domain.model.CameraResolution
import com.kimo.feature.camera.domain.model.CameraUiState
import com.kimo.feature.camera.domain.model.RecordingPhase
import kotlin.math.roundToInt

enum class TopRightGhostSlot {
    REVIEW,
    LOW_STORAGE,
    FLASH,
    HDR,
    QUALITY
}

/**
 * Computes strictly at most 3 dynamic interactive ghost buttons for the top-right slot
 * based on recording state, active capture mode, Flash/HDR states, and pending review takes.
 */
fun resolveTopRightGhostSlots(state: CameraUiState, maxCount: Int = 3): List<TopRightGhostSlot> {
    val isRecording = state.recordingPhase == RecordingPhase.RECORDING || state.recordingPhase == RecordingPhase.PAUSED
    if (isRecording) {
        return if (state.isLowStorage) listOf(TopRightGhostSlot.LOW_STORAGE) else emptyList()
    }
    val candidates = mutableListOf<TopRightGhostSlot>()
    if (state.sessionTakes.isNotEmpty()) {
        candidates += TopRightGhostSlot.REVIEW
    }
    if (state.isLowStorage) {
        candidates += TopRightGhostSlot.LOW_STORAGE
    }
    candidates += TopRightGhostSlot.FLASH
    if (state.quality.colorMode == CameraColorMode.HDR ||
        state.captureMode == CameraCaptureMode.PHOTO ||
        state.captureMode == CameraCaptureMode.PORTRAIT ||
        state.captureMode == CameraCaptureMode.STUDIO
    ) {
        candidates += TopRightGhostSlot.HDR
    }
    if (!state.isEffectiveStillCaptureMode) {
        candidates += TopRightGhostSlot.QUALITY
    }
    return candidates.take(maxCount.coerceIn(1, 3))
}

/**
 * Integrated, pill-free flagship Camera Top Header (inspired by Leica Lux, Halide, & Nothing OS):
 * - Left: Borderless Import + Hairline + Storyboard (or Recording Timer while live).
 * - Center: Clean PHOTO · VIDEO selector in PRO / DUAL modes.
 * - Right: Strictly MAX 3 dynamic interactive ghost actions (Flash, mode-aware HDR/Quality, Review / Low Storage).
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
    onCycleFlash: () -> Unit = onOpenToolsWindow,
    onToggleHdr: () -> Unit = onOpenToolsWindow,
    onCycleQuality: () -> Unit = onOpenToolsWindow,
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
    val rightSlots = resolveTopRightGhostSlots(state, maxCount = 3)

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
            if (!isRecording && (state.captureMode == CameraCaptureMode.PRO ||
                    state.captureMode == CameraCaptureMode.DUAL)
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

            // Right: Dynamic ghost interactive buttons capped strictly at 3 items
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.testTag("camera_top_right_ghost_row")
            ) {
                rightSlots.forEach { slot ->
                    when (slot) {
                        TopRightGhostSlot.FLASH -> {
                            val flashActive = state.flashMode != CameraFlashMode.OFF
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = if (flashActive) 0.34f else 0.20f))
                                    .border(
                                        1.dp,
                                        if (flashActive) KimoPalette.FocusGold.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.22f),
                                        CircleShape
                                    )
                                    .clickable(onClick = onCycleFlash)
                                    .padding(8.dp)
                                    .testTag("camera_header_flash_status")
                            ) {
                                Icon(
                                    imageVector = when (state.flashMode) {
                                        CameraFlashMode.AUTO -> CameraIcons.FlashAuto
                                        CameraFlashMode.ON, CameraFlashMode.TORCH -> CameraIcons.FlashOn
                                        CameraFlashMode.OFF -> CameraIcons.FlashOff
                                    },
                                    contentDescription = "Flash ${state.flashMode.label}",
                                    tint = if (flashActive) KimoPalette.FocusGold else Color.White.copy(alpha = 0.84f),
                                    modifier = Modifier
                                        .size(17.dp)
                                        .graphicsLayer { rotationZ = uiRot }
                                )
                            }
                        }

                        TopRightGhostSlot.HDR -> {
                            val hdrOn = state.quality.colorMode == CameraColorMode.HDR
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = if (hdrOn) 0.34f else 0.20f))
                                    .border(
                                        1.dp,
                                        if (hdrOn) KimoPalette.FocusGold.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.22f),
                                        CircleShape
                                    )
                                    .clickable(onClick = onToggleHdr)
                                    .padding(horizontal = 9.dp, vertical = 6.dp)
                                    .testTag("camera_header_hdr_status")
                            ) {
                                Text(
                                    text = "HDR",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.7.sp,
                                        shadow = legibleShadow
                                    ),
                                    color = if (hdrOn) KimoPalette.FocusGold else Color.White.copy(alpha = 0.66f),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }

                        TopRightGhostSlot.QUALITY -> {
                            val resShort = when (state.quality.resolution) {
                                CameraResolution.UHD_8K -> "8K"
                                CameraResolution.UHD_4K -> "4K"
                                CameraResolution.QHD_1440P -> "2K"
                                CameraResolution.FHD_1080P -> "1080"
                                CameraResolution.HD_720P -> "720"
                            }
                            val fpsActive = if (state.captureMode == CameraCaptureMode.SLOW_MO) {
                                state.slowMoTargetFps
                            } else {
                                state.quality.fps
                            }
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.22f))
                                    .border(1.dp, Color.White.copy(alpha = 0.24f), CircleShape)
                                    .clickable(onClick = onCycleQuality)
                                    .padding(horizontal = 9.dp, vertical = 6.dp)
                                    .testTag("camera_header_quality_button")
                            ) {
                                Text(
                                    text = "$resShort·$fpsActive",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.5.sp,
                                        shadow = legibleShadow
                                    ),
                                    color = Color.White.copy(alpha = 0.92f),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }

                        TopRightGhostSlot.LOW_STORAGE -> {
                            val mbPerMin = state.quality.estimateMegabytes(60).coerceAtLeast(1)
                            val estMinLeft = (state.availableStorageMb / mbPerMin).toInt().coerceAtLeast(0)
                            val label = if (!state.isEffectiveStillCaptureMode && estMinLeft in 1..99) {
                                "~${estMinLeft}m left"
                            } else {
                                "${state.availableStorageMb}MB"
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(KimoPalette.HardwareRed.copy(alpha = 0.22f))
                                    .border(1.dp, KimoPalette.HardwareRed.copy(alpha = 0.65f), CircleShape)
                                    .padding(horizontal = 8.dp, vertical = 5.dp)
                                    .testTag("camera_low_storage_badge")
                            ) {
                                Icon(
                                    imageVector = AppIcons.WarningFilled,
                                    contentDescription = "Low storage warning",
                                    tint = KimoPalette.HardwareRed,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        shadow = legibleShadow
                                    ),
                                    color = Color.White
                                )
                            }
                        }

                        TopRightGhostSlot.REVIEW -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.22f))
                                    .border(1.dp, Color.White.copy(alpha = 0.80f), CircleShape)
                                    .clickable(onClick = onOpenClipReview)
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                                    .testTag("camera_review_clips_button")
                            ) {
                                Text(
                                    text = "REVIEW ${state.sessionTakes.size}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = 0.6.sp,
                                        shadow = legibleShadow
                                    ),
                                    color = Color.White
                                )
                                Icon(
                                    imageVector = AppIcons.ChevronRight,
                                    contentDescription = "Review recorded clips",
                                    tint = Color.White,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }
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
