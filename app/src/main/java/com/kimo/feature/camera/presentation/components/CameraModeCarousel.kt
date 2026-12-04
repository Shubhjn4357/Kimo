package com.kimo.feature.camera.presentation.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kimo.core.ui.icons.AppIcons
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoPalette
import com.kimo.feature.camera.domain.model.CameraCaptureMode
import com.kimo.feature.camera.domain.model.CameraQualityConfig
import com.kimo.feature.camera.domain.model.CameraResolution
import com.kimo.feature.camera.domain.model.TimerCountdownMode

/**
 * iPhone-style centered scrollable/draggable Camera Mode Carousel (Video | Photo | Slow-Mo)
 * with haptic detents and hold-to-open quick capture options drawer (FPS, Resolution, H-Lock, Timer).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CameraModeCarousel(
    currentMode: CameraCaptureMode,
    maxSlowMoFps: Int,
    quality: CameraQualityConfig,
    supportedResolutions: List<CameraResolution>,
    supportedFps: List<Int>,
    timerMode: TimerCountdownMode,
    hapticsEnabled: Boolean,
    onSelectMode: (CameraCaptureMode) -> Unit,
    onCycleResolution: () -> Unit,
    onCycleFps: () -> Unit,
    onToggleHorizontalLock: () -> Unit,
    onCycleTimer: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val modes = CameraCaptureMode.entries
    val activeIdx = modes.indexOf(currentMode).coerceAtLeast(0)
    val latestIdx by rememberUpdatedState(activeIdx)
    var accumulatedDragPx by remember { mutableFloatStateOf(0f) }
    var showHoldOptions by remember { mutableStateOf(false) }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
    ) {
        AnimatedVisibility(
            visible = showHoldOptions,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = KimoPalette.CameraHudSurface.copy(alpha = 0.94f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .testTag("camera_mode_hold_options")
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    if (supportedResolutions.size > 1) {
                        ModeOptionPill(
                            label = quality.resolution.label,
                            active = quality.resolution >= CameraResolution.UHD_4K,
                            onClick = {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                onCycleResolution()
                            },
                            testTag = "camera_hold_opt_resolution"
                        )
                    }
                    if (supportedFps.size > 1) {
                        ModeOptionPill(
                            label = "${quality.fps}fps",
                            active = quality.fps >= 60,
                            onClick = {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                onCycleFps()
                            },
                            testTag = "camera_hold_opt_fps"
                        )
                    }
                    ModeOptionPill(
                        label = "H-Lock",
                        active = quality.horizontalLockEnabled,
                        onClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onToggleHorizontalLock()
                        },
                        testTag = "camera_hold_opt_hlock"
                    )
                    ModeOptionPill(
                        label = "Timer: ${timerMode.label}",
                        active = timerMode != TimerCountdownMode.OFF,
                        onClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onCycleTimer()
                        },
                        testTag = "camera_hold_opt_timer"
                    )
                    Surface(
                        onClick = { showHoldOptions = false },
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.14f),
                        modifier = Modifier.size(28.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = AppIcons.Close,
                                contentDescription = "Close quick mode options",
                                tint = Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }
        }

        // Centered Draggable Mode Strip
        Surface(
            shape = CircleShape,
            color = Color.Black.copy(alpha = 0.42f),
            border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.14f)),
            modifier = Modifier
                .pointerInput(modes) {
                    detectHorizontalDragGestures(
                        onDragStart = { accumulatedDragPx = 0f },
                        onDragCancel = { accumulatedDragPx = 0f },
                        onDragEnd = { accumulatedDragPx = 0f },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            accumulatedDragPx += dragAmount
                            val stepThresholdPx = 56f
                            if (accumulatedDragPx <= -stepThresholdPx && latestIdx < modes.lastIndex) {
                                accumulatedDragPx = 0f
                                KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                                onSelectMode(modes[latestIdx + 1])
                            } else if (accumulatedDragPx >= stepThresholdPx && latestIdx > 0) {
                                accumulatedDragPx = 0f
                                KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                                onSelectMode(modes[latestIdx - 1])
                            }
                        }
                    )
                }
                .testTag("camera_capture_mode_strip")
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
            ) {
                // Keep active mode visually emphasized & centered using smooth spring scaling
                val orderedModes = remember(currentMode) {
                    val cIdx = modes.indexOf(currentMode).coerceAtLeast(0)
                    when (cIdx) {
                        0 -> listOf(modes[2], modes[0], modes[1]) // Slow-Mo | VIDEO | Photo
                        1 -> listOf(modes[0], modes[1], modes[2]) // Video | PHOTO | Slow-Mo
                        else -> listOf(modes[1], modes[2], modes[0]) // Photo | SLOW-MO | Video
                    }
                }
                orderedModes.forEach { mode ->
                    val selected = mode == currentMode
                    val scale by animateFloatAsState(
                        targetValue = if (selected) 1.0f else 0.90f,
                        animationSpec = spring(dampingRatio = 0.78f, stiffness = 420f),
                        label = "mode_pill_scale"
                    )
                    val alpha by animateFloatAsState(
                        targetValue = if (selected) 1f else 0.72f,
                        animationSpec = spring(stiffness = 420f),
                        label = "mode_pill_alpha"
                    )
                    val label = if (mode == CameraCaptureMode.SLOW_MO && selected) {
                        "${mode.label} • ${maxSlowMoFps}fps"
                    } else {
                        mode.label
                    }
                    Surface(
                        shape = CircleShape,
                        color = if (selected) KimoPalette.FocusGold else Color.Transparent,
                        modifier = Modifier
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                            }
                            .alpha(alpha)
                            .combinedClickable(
                                onClick = {
                                    KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                                    onSelectMode(mode)
                                },
                                onLongClick = {
                                    KimoHaptics.performConfirm(view, hapticsEnabled)
                                    showHoldOptions = !showHoldOptions
                                }
                            )
                            .testTag("camera_mode_${mode.name.lowercase()}")
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                            color = if (selected) KimoPalette.CameraTrayBackground else Color.White,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ModeOptionPill(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (active) KimoPalette.FocusGold else Color.White.copy(alpha = 0.14f),
        modifier = Modifier.testTag(testTag)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            color = if (active) KimoPalette.CameraTrayBackground else Color.White,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
        )
    }
}
