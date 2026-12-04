package com.kimo.feature.camera.presentation.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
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
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoPalette
import com.kimo.feature.camera.domain.model.CameraCaptureMode
import com.kimo.feature.camera.domain.model.CameraFlashMode
import com.kimo.feature.camera.domain.model.CameraQualityConfig
import com.kimo.feature.camera.domain.model.CameraResolution
import com.kimo.feature.camera.domain.model.TimerCountdownMode

/**
 * iPhone-style centered scrollable/draggable Camera Mode Capsule (Video | Photo | Slow-Mo)
 * with haptic detents and hold-to-open unified CameraToolsOptionWindow.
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
    onCycleResolution: () -> Unit = {},
    onCycleFps: () -> Unit = {},
    onToggleHorizontalLock: () -> Unit = {},
    onCycleTimer: () -> Unit = {},
    flashMode: CameraFlashMode = CameraFlashMode.OFF,
    supportsHdr: Boolean = false,
    onCycleFlash: () -> Unit = {},
    onToggleGrid: () -> Unit = {},
    onToggleLevel: () -> Unit = {},
    onToggleHdr: () -> Unit = {},
    onToggleAudio: () -> Unit = {},
    onOpenFullSettings: () -> Unit = {},
    onLongPressOpenToolsWindow: (() -> Unit)? = null,
    showInlineToolsWindow: Boolean = true,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val modes = CameraCaptureMode.entries
    val activeIdx = modes.indexOf(currentMode).coerceAtLeast(0)
    val latestIdx by rememberUpdatedState(activeIdx)
    var accumulatedDragPx by remember { mutableFloatStateOf(0f) }
    var inlineToolsVisible by remember { mutableStateOf(false) }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
    ) {
        if (showInlineToolsWindow) {
            CameraToolsOptionWindow(
                visible = inlineToolsVisible,
                captureMode = currentMode,
                flashMode = flashMode,
                quality = quality,
                timerMode = timerMode,
                supportedResolutions = supportedResolutions,
                supportedFps = supportedFps,
                supportsHdr = supportsHdr,
                hapticsEnabled = hapticsEnabled,
                onCycleFlash = onCycleFlash,
                onToggleHorizontalLock = onToggleHorizontalLock,
                onCycleTimer = onCycleTimer,
                onCycleResolution = onCycleResolution,
                onCycleFps = onCycleFps,
                onToggleGrid = onToggleGrid,
                onToggleLevel = onToggleLevel,
                onToggleHdr = onToggleHdr,
                onToggleAudio = onToggleAudio,
                onOpenFullSettings = {
                    inlineToolsVisible = false
                    onOpenFullSettings()
                },
                onDismiss = { inlineToolsVisible = false }
            )
        }

        // Centered Draggable Translucent Mode Capsule Strip
        Surface(
            shape = CircleShape,
            color = Color.Black.copy(alpha = 0.44f),
            border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.16f)),
            modifier = Modifier
                .pointerInput(modes) {
                    detectHorizontalDragGestures(
                        onDragStart = { accumulatedDragPx = 0f },
                        onDragCancel = { accumulatedDragPx = 0f },
                        onDragEnd = { accumulatedDragPx = 0f },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            accumulatedDragPx += dragAmount
                            val stepThresholdPx = 52f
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
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 4.dp)
            ) {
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
                        targetValue = if (selected) 1f else 0.74f,
                        animationSpec = spring(stiffness = 420f),
                        label = "mode_pill_alpha"
                    )
                    val label = if (mode == CameraCaptureMode.SLOW_MO && selected) {
                        "${mode.label.uppercase()} ${maxSlowMoFps}"
                    } else {
                        mode.label.uppercase()
                    }
                    Surface(
                        shape = CircleShape,
                        color = if (selected) Color.White.copy(alpha = 0.16f) else Color.Transparent,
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
                                    if (onLongPressOpenToolsWindow != null) {
                                        onLongPressOpenToolsWindow()
                                    } else {
                                        inlineToolsVisible = !inlineToolsVisible
                                    }
                                }
                            )
                            .testTag("camera_mode_${mode.name.lowercase()}")
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                            color = if (selected) KimoPalette.FocusGold else Color.White,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }
    }
}
