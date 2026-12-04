package com.kimo.feature.camera.presentation.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kimo.core.ui.icons.CameraIcons
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoPalette
import com.kimo.feature.camera.domain.model.CameraCaptureMode
import com.kimo.feature.camera.domain.model.CameraEffectKind
import com.kimo.feature.camera.domain.model.CameraResolution
import com.kimo.feature.camera.domain.model.CameraUiState
import com.kimo.feature.camera.domain.model.RecordingPhase

/**
 * Bottom camera shutter row overlaid cleanly inside the rounded camera frame:
 * LEFT: Flash icon + White rounded-square Effects wand button
 * CENTER: Large vibrant magenta-pink Video shutter (or crisp White Photo shutter) inside white ring
 * RIGHT: Clean non-inverted Flip icon + direct Resolution & FPS toggle pills
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RecordButtonBar(
    state: CameraUiState,
    hapticsEnabled: Boolean,
    sensorUiRotationDeg: Float = 0f,
    onCycleFlash: () -> Unit,
    onOpenEffects: () -> Unit,
    onRecordTap: () -> Unit,
    onTogglePauseResume: () -> Unit,
    onFlipCamera: () -> Unit,
    onCycleResolution: () -> Unit = {},
    onCycleFps: () -> Unit = {},
    onOpenQualitySettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val isRecording = state.recordingPhase == RecordingPhase.RECORDING
    val isPaused = state.recordingPhase == RecordingPhase.PAUSED
    val isActiveCapture = isRecording || isPaused
    val isPhotoMode = state.captureMode == CameraCaptureMode.PHOTO

    val uiRot by animateFloatAsState(
        targetValue = sensorUiRotationDeg,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 360f),
        label = "record_bar_sensor_rot"
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 1. Flash (or Pause/Resume while recording)
        if (isActiveCapture) {
            MinimalCameraControlIcon(
                icon = if (isPaused) CameraIcons.ResumeRecording else CameraIcons.PauseRecording,
                contentDescription = if (isPaused) "Resume recording" else "Pause recording",
                active = isPaused,
                iconRotation = uiRot,
                testTag = "camera_pause_resume_button",
                onClick = {
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                    onTogglePauseResume()
                }
            )
        } else {
            MinimalCameraControlIcon(
                icon = when (state.flashMode) {
                    com.kimo.feature.camera.domain.model.CameraFlashMode.OFF -> CameraIcons.FlashOff
                    com.kimo.feature.camera.domain.model.CameraFlashMode.ON,
                    com.kimo.feature.camera.domain.model.CameraFlashMode.TORCH -> CameraIcons.FlashOn
                    com.kimo.feature.camera.domain.model.CameraFlashMode.AUTO -> CameraIcons.FlashAuto
                },
                contentDescription = "Flash ${state.flashMode.label}",
                active = state.flashMode != com.kimo.feature.camera.domain.model.CameraFlashMode.OFF,
                iconRotation = uiRot,
                testTag = "camera_flash_button",
                onClick = {
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                    onCycleFlash()
                }
            )
        }

        // 2. White rounded-square Effects / Wand button
        val hasActiveLook = (state.activeEffect.enabled && state.activeEffect.kind != CameraEffectKind.NONE) ||
            state.activeTool == com.kimo.feature.camera.domain.model.CameraTool.EFFECTS ||
            state.activeTool == com.kimo.feature.camera.domain.model.CameraTool.FILTERS
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(38.dp)
                .graphicsLayer { rotationZ = uiRot }
                .clip(RoundedCornerShape(10.dp))
                .background(if (isActiveCapture) Color.White.copy(alpha = 0.2f) else Color.White)
                .clickable(enabled = !isActiveCapture) {
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                    onOpenEffects()
                }
                .testTag("camera_effects_shortcut_button")
        ) {
            Icon(
                imageVector = if (hasActiveLook) CameraIcons.EffectsActive else CameraIcons.Effects,
                contentDescription = "Camera effects",
                tint = if (isActiveCapture) Color.White.copy(alpha = 0.5f) else KimoPalette.CameraHudChip,
                modifier = Modifier.size(21.dp)
            )
        }

        // 3. Center Record / Photo Shutter Button
        val innerSize by animateDpAsState(
            targetValue = if (isActiveCapture) 30.dp else 62.dp,
            animationSpec = spring(dampingRatio = 0.74f, stiffness = 420f),
            label = "record_inner_size"
        )
        val innerCorner by animateDpAsState(
            targetValue = if (isActiveCapture) 9.dp else 31.dp,
            animationSpec = spring(dampingRatio = 0.74f, stiffness = 420f),
            label = "record_inner_corner"
        )
        val innerColor by animateColorAsState(
            targetValue = when (state.recordingPhase) {
                RecordingPhase.RECORDING -> KimoPalette.RecordingCrimson
                RecordingPhase.PAUSED -> KimoPalette.WarningAmber
                RecordingPhase.COUNTDOWN -> KimoPalette.RecordingCrimson
                RecordingPhase.PROCESSING -> KimoPalette.TextMuted
                RecordingPhase.IDLE -> if (isPhotoMode) Color.White else KimoPalette.RecordingCrimson
            },
            label = "record_inner_color"
        )

        val shutterInteraction = remember { MutableInteractionSource() }
        val shutterPressed by shutterInteraction.collectIsPressedAsState()
        val shutterScale by animateFloatAsState(
            targetValue = if (shutterPressed) 0.91f else 1.0f,
            animationSpec = spring(dampingRatio = 0.65f, stiffness = 580f),
            label = "record_shutter_press_scale"
        )

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(78.dp)
                .graphicsLayer {
                    scaleX = shutterScale
                    scaleY = shutterScale
                }
                .clip(CircleShape)
                .border(4.5.dp, Color.White, CircleShape)
                .clickable(
                    interactionSource = shutterInteraction,
                    indication = null,
                    enabled = state.recordingPhase != RecordingPhase.PROCESSING,
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onRecordTap()
                    }
                )
                .testTag("camera_record_button")
        ) {
            when (state.recordingPhase) {
                RecordingPhase.PROCESSING -> {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(34.dp)
                    )
                }
                RecordingPhase.COUNTDOWN -> {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(60.dp)
                            .clip(CircleShape)
                            .background(innerColor)
                    ) {
                        Text(
                            text = "${state.countdownRemainingSec}",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
                else -> {
                    Box(
                        modifier = Modifier
                            .size(innerSize)
                            .clip(RoundedCornerShape(innerCorner))
                            .background(innerColor)
                    )
                }
            }
        }

        // 4. Flip Camera with full 360-degree spin so icon NEVER stops upside-down!
        var flipSpinDeg by remember { mutableFloatStateOf(0f) }
        val flipRotation by animateFloatAsState(
            targetValue = flipSpinDeg + uiRot,
            animationSpec = spring(dampingRatio = 0.74f, stiffness = 340f),
            label = "camera_flip_spin"
        )
        MinimalCameraControlIcon(
            icon = CameraIcons.FlipCamera,
            contentDescription = "Switch front and rear camera",
            enabled = !isActiveCapture && state.capabilities.hasFrontCamera && state.capabilities.hasBackCamera,
            iconRotation = flipRotation,
            testTag = "camera_flip_button",
            onClick = {
                KimoHaptics.performSnapTick(view, hapticsEnabled)
                flipSpinDeg += 360f
                onFlipCamera()
            }
        )

        // 5. Direct Resolution + FPS Toggle Buttons (long-press still opens quick quality drawer)
        val resShort = when (state.quality.resolution) {
            CameraResolution.UHD_8K -> "8K"
            CameraResolution.UHD_4K -> "4K"
            CameraResolution.QHD_1440P -> "2K"
            CameraResolution.FHD_1080P -> "1080"
            CameraResolution.HD_720P -> "720"
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .graphicsLayer { rotationZ = uiRot }
                .testTag("camera_quality_settings_button")
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color.White.copy(alpha = 0.14f),
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .combinedClickable(
                        enabled = !isActiveCapture,
                        onClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onCycleResolution()
                        },
                        onLongClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onOpenQualitySettings()
                        }
                    )
                    .padding(horizontal = 6.dp, vertical = 5.dp)
                    .testTag("camera_resolution_toggle")
            ) {
                Text(
                    text = resShort,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        shadow = Shadow(Color.Black.copy(alpha = 0.65f), Offset(0f, 1f), 4f)
                    ),
                    color = if (isActiveCapture) Color.White.copy(alpha = 0.4f) else Color.White,
                    maxLines = 1,
                    softWrap = false
                )
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color.White.copy(alpha = 0.14f),
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .combinedClickable(
                        enabled = !isActiveCapture,
                        onClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onCycleFps()
                        },
                        onLongClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onOpenQualitySettings()
                        }
                    )
                    .padding(horizontal = 6.dp, vertical = 5.dp)
                    .testTag("camera_fps_toggle")
            ) {
                Text(
                    text = "${state.quality.fps}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        shadow = Shadow(Color.Black.copy(alpha = 0.65f), Offset(0f, 1f), 4f)
                    ),
                    color = if (isActiveCapture) Color.White.copy(alpha = 0.4f) else Color.White,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
private fun MinimalCameraControlIcon(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean = false,
    enabled: Boolean = true,
    iconRotation: Float = 0f,
    testTag: String,
    onClick: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(44.dp)
            .clip(CircleShape)
            .background(if (active) Color.White.copy(alpha = 0.22f) else Color.Transparent)
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = when {
                !enabled -> Color.White.copy(alpha = 0.32f)
                active -> KimoPalette.FocusGold
                else -> Color.White
            },
            modifier = Modifier
                .size(25.dp)
                .graphicsLayer { rotationZ = iconRotation }
        )
    }
}
