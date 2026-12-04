package com.kimo.feature.camera.presentation.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kimo.core.ui.icons.CameraIcons
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoPalette
import com.kimo.feature.camera.domain.model.CameraCaptureMode
import com.kimo.feature.camera.domain.model.CameraEffectKind
import com.kimo.feature.camera.domain.model.CameraTool
import com.kimo.feature.camera.domain.model.CameraUiState
import com.kimo.feature.camera.domain.model.RecordingPhase

/**
 * Clean iPhone-style Bottom Shutter Row (zero duplicate resolution/FPS pills!):
 * - LEFT: Effects wand button (or Pause/Resume while actively capturing)
 * - CENTER: Crisp Shutter / Video Record Ring
 * - RIGHT: Camera Tools Option Window toggle (`camera_tools_window_toggle`)
 */
@Composable
fun RecordButtonBar(
    state: CameraUiState,
    toolsWindowVisible: Boolean,
    hapticsEnabled: Boolean,
    sensorUiRotationDeg: Float = 0f,
    onOpenEffects: () -> Unit,
    onRecordTap: () -> Unit,
    onTogglePauseResume: () -> Unit,
    onToggleToolsWindow: () -> Unit,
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
            .padding(horizontal = 30.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 1. Left: Pause/Resume during capture OR frosted Effects button when idle
        if (isActiveCapture) {
            FrostedCameraCircleIcon(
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
            val hasActiveLook = (state.activeEffect.enabled && state.activeEffect.kind != CameraEffectKind.NONE) ||
                state.activeTool == CameraTool.EFFECTS ||
                state.activeTool == CameraTool.FILTERS
            FrostedCameraCircleIcon(
                icon = if (hasActiveLook) CameraIcons.EffectsActive else CameraIcons.Effects,
                contentDescription = "Camera effects",
                active = hasActiveLook,
                iconRotation = uiRot,
                testTag = "camera_effects_shortcut_button",
                onClick = {
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                    onOpenEffects()
                }
            )
        }

        // 2. Center: Large Video/Photo Shutter Button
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

        // 3. Right: Single Frosted Camera Tools Window button (single entry for Flash/H-Lock/Timer/Res/FPS/Grid/Level/HDR)
        FrostedCameraCircleIcon(
            icon = CameraIcons.Sliders,
            contentDescription = "Open camera tools",
            active = toolsWindowVisible,
            enabled = !isActiveCapture,
            iconRotation = uiRot,
            testTag = "camera_tools_window_toggle",
            onClick = {
                KimoHaptics.performSnapTick(view, hapticsEnabled)
                onToggleToolsWindow()
            }
        )
    }
}

@Composable
fun FrostedCameraCircleIcon(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean = false,
    enabled: Boolean = true,
    iconRotation: Float = 0f,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(46.dp)
            .clip(CircleShape)
            .background(
                when {
                    !enabled -> Color.Black.copy(alpha = 0.25f)
                    active -> KimoPalette.FocusGold
                    else -> Color.Black.copy(alpha = 0.44f)
                }
            )
            .border(
                width = 0.75.dp,
                color = if (active) KimoPalette.FocusGold else Color.White.copy(alpha = 0.16f),
                shape = CircleShape
            )
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = when {
                !enabled -> Color.White.copy(alpha = 0.34f)
                active -> KimoPalette.CameraTrayBackground
                else -> Color.White
            },
            modifier = Modifier
                .size(22.dp)
                .graphicsLayer { rotationZ = iconRotation }
        )
    }
}
