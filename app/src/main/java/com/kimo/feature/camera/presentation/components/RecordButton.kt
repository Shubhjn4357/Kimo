package com.kimo.feature.camera.presentation.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kimo.core.ui.icons.CameraIcons
import com.kimo.design.components.StudioOdometerText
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
    compactShutterOnly: Boolean = false,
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
    val isPhotoMode = state.captureMode.isStillCaptureMode

    val uiRot by animateFloatAsState(
        targetValue = sensorUiRotationDeg,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 360f),
        label = "record_bar_sensor_rot"
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 30.dp, vertical = 2.dp),
        horizontalArrangement = if (compactShutterOnly) Arrangement.Center else Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 1. Left: Pause/Resume during capture OR clean Effects icon when idle
        if (!compactShutterOnly) {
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

        val ringBreath: Float
        val ringSweepRotation: Float
        if (isRecording) {
            val recInfinite = rememberInfiniteTransition(label = "record_shutter_ring")
            ringBreath = recInfinite.animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "record_ring_breath"
            ).value
            ringSweepRotation = recInfinite.animateFloat(
                initialValue = 0f,
                targetValue = 360f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 2600, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart
                ),
                label = "record_ring_orbit"
            ).value
        } else {
            ringBreath = 0f
            ringSweepRotation = 0f
        }
        val maxDurationMs = (state.quality.maxDurationSeconds * 1000L).coerceAtLeast(0L)
        val durationSweepDeg = if (maxDurationMs > 0L) {
            ((state.recordingDurationMs.toFloat() / maxDurationMs.toFloat()).coerceIn(0.04f, 1f)) * 360f
        } else {
            110f + 55f * ringBreath
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(78.dp)
                .graphicsLayer {
                    scaleX = shutterScale
                    scaleY = shutterScale
                }
                .clip(CircleShape)
                .border(4.5.dp, Color.White.copy(alpha = if (isRecording) 0.45f else 1f), CircleShape)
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
            if (isRecording || isPaused) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokePx = 4.5.dp.toPx()
                    val inset = strokePx / 2f
                    val arcSize = androidx.compose.ui.geometry.Size(
                        size.width - strokePx,
                        size.height - strokePx
                    )
                    val topLeft = androidx.compose.ui.geometry.Offset(inset, inset)
                    val ringColor = if (isPaused) KimoPalette.WarningAmber else KimoPalette.RecordingCrimson
                    drawArc(
                        color = ringColor.copy(alpha = if (isRecording) (0.72f + 0.28f * ringBreath) else 0.85f),
                        startAngle = if (maxDurationMs > 0L) -90f else ringSweepRotation - 90f,
                        sweepAngle = durationSweepDeg,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )
                }
            }
            when (state.recordingPhase) {
                RecordingPhase.PROCESSING -> {
                    com.kimo.design.components.StudioLoadingSpinner(
                        color = Color.White,
                        strokeWidth = 3.dp,
                        size = 34.dp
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
                        StudioOdometerText(
                            text = "${state.countdownRemainingSec}",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
                else -> {
                    val stopPulse = if (isRecording) 0.96f + 0.08f * ringBreath else 1f
                    Box(
                        modifier = Modifier
                            .size(innerSize)
                            .graphicsLayer {
                                scaleX = stopPulse
                                scaleY = stopPulse
                            }
                            .clip(RoundedCornerShape(innerCorner))
                            .background(innerColor)
                    )
                }
            }
        }

        // 3. Right: Clean Camera Tools Window toggle
        if (!compactShutterOnly) {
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
}

@Composable
fun FrostedCameraCircleIcon(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean = false,
    enabled: Boolean = true,
    iconRotation: Float = 0f,
    flip3DYAxis: Boolean = false,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed && enabled) 0.92f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessHigh),
        label = "frosted_camera_icon_scale"
    )
    val cornerDp by animateDpAsState(
        targetValue = if (isPressed && enabled) 10.dp else 14.dp,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessHigh),
        label = "frosted_camera_icon_corner"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(44.dp)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clip(RoundedCornerShape(cornerDp))
            .background(
                when {
                    !enabled -> Color.Transparent
                    active -> Color.White
                    else -> Color.Black.copy(alpha = 0.28f)
                }
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                onClick = onClick
            )
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = when {
                !enabled -> Color.White.copy(alpha = 0.34f)
                active -> Color(0xFF14171B)
                else -> Color.White
            },
            modifier = Modifier
                .size(23.dp)
                .graphicsLayer {
                    // Always rotate on Z axis so screen orientation never warps icons edge-on around Y
                    rotationZ = iconRotation
                }
        )
    }
}
