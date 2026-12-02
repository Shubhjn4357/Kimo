package com.kimo.feature.camera.presentation.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kimo.core.ui.icons.AppIconSize
import com.kimo.core.ui.icons.CameraIcons
import com.kimo.design.tokens.KimoHaptics
import com.kimo.feature.camera.domain.model.CameraCaptureMode
import com.kimo.feature.camera.domain.model.CameraEffectKind
import com.kimo.feature.camera.domain.model.CameraFlashMode
import com.kimo.feature.camera.domain.model.CameraUiState
import com.kimo.feature.camera.domain.model.RecordingPhase

/**
 * Bottom camera control bar:
 * LEFT: Flash + Effects shortcut
 * CENTER: Large Record / Shutter Button (+ Pause/Resume during active video recording)
 * RIGHT: Switch Camera + Quality Settings
 */
@Composable
fun RecordButtonBar(
    state: CameraUiState,
    hapticsEnabled: Boolean,
    onCycleFlash: () -> Unit,
    onOpenEffects: () -> Unit,
    onRecordTap: () -> Unit,
    onTogglePauseResume: () -> Unit,
    onFlipCamera: () -> Unit,
    onOpenQualitySettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val isRecording = state.recordingPhase == RecordingPhase.RECORDING
    val isPaused = state.recordingPhase == RecordingPhase.PAUSED
    val isActiveCapture = isRecording || isPaused
    val isPhotoMode = state.captureMode == CameraCaptureMode.PHOTO

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // LEFT: Flash + Effects (or Pause/Resume while recording)
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isActiveCapture) {
                CameraControlCircleButton(
                    icon = if (isPaused) CameraIcons.ResumeRecording else CameraIcons.PauseRecording,
                    contentDescription = if (isPaused) "Resume recording" else "Pause recording",
                    active = isPaused,
                    testTag = "camera_pause_resume_button",
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onTogglePauseResume()
                    }
                )
            } else {
                CameraControlCircleButton(
                    icon = when (state.flashMode) {
                        CameraFlashMode.OFF -> CameraIcons.FlashOff
                        CameraFlashMode.ON, CameraFlashMode.TORCH -> CameraIcons.FlashOn
                        CameraFlashMode.AUTO -> CameraIcons.FlashAuto
                    },
                    contentDescription = "Flash ${state.flashMode.label}",
                    active = state.flashMode != CameraFlashMode.OFF,
                    testTag = "camera_flash_button",
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onCycleFlash()
                    }
                )
                CameraControlCircleButton(
                    icon = if (state.activeEffect.enabled && state.activeEffect.kind != CameraEffectKind.NONE) {
                        CameraIcons.EffectsActive
                    } else {
                        CameraIcons.Effects
                    },
                    contentDescription = "Camera effects",
                    active = state.activeEffect.enabled && state.activeEffect.kind != CameraEffectKind.NONE,
                    testTag = "camera_effects_shortcut_button",
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onOpenEffects()
                    }
                )
            }
        }

        // CENTER: Large Record / Shutter Button
        val innerSize by animateDpAsState(
            targetValue = if (isActiveCapture) 30.dp else 60.dp,
            animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
            label = "record_inner_size"
        )
        val innerCorner by animateDpAsState(
            targetValue = if (isActiveCapture) 8.dp else 30.dp,
            animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
            label = "record_inner_corner"
        )
        val innerColor by animateColorAsState(
            targetValue = when (state.recordingPhase) {
                RecordingPhase.RECORDING -> Color(0xFFEF4444)
                RecordingPhase.PAUSED -> Color(0xFFF59E0B)
                RecordingPhase.COUNTDOWN -> Color(0xFFF97316)
                RecordingPhase.PROCESSING -> Color(0xFF64748B)
                RecordingPhase.IDLE -> if (isPhotoMode) Color.White else Color(0xFFEF4444)
            },
            label = "record_inner_color"
        )

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(76.dp)
                .clip(CircleShape)
                .border(4.dp, Color.White, CircleShape)
                .clickable(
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
                            .size(58.dp)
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

        // RIGHT: Switch Camera + Quality Settings
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CameraControlCircleButton(
                icon = CameraIcons.FlipCamera,
                contentDescription = "Switch front and rear camera",
                enabled = !isActiveCapture && state.capabilities.hasFrontCamera && state.capabilities.hasBackCamera,
                testTag = "camera_flip_button",
                onClick = {
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                    onFlipCamera()
                }
            )
            CameraControlCircleButton(
                icon = CameraIcons.QualitySettings,
                contentDescription = "Camera quality settings",
                enabled = !isActiveCapture,
                active = state.showSettingsSheet,
                testTag = "camera_quality_settings_button",
                onClick = {
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                    onOpenQualitySettings()
                }
            )
        }
    }
}

@Composable
private fun CameraControlCircleButton(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean = false,
    enabled: Boolean = true,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = CircleShape,
        color = if (active) Color.White.copy(alpha = 0.28f) else Color.Black.copy(alpha = 0.48f),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(44.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (enabled) Color.White else Color.White.copy(alpha = 0.35f),
                modifier = Modifier.size(AppIconSize.Md)
            )
        }
    }
}
