package com.kimo.feature.camera.presentation.components

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kimo.core.ui.icons.CameraIcons
import com.kimo.core.ui.icons.MediaIcons
import com.kimo.design.components.StudioOdometerText
import com.kimo.design.tokens.JetBrainsMonoFontFamily
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoPalette
import com.kimo.feature.camera.domain.model.CameraEffectKind
import com.kimo.feature.camera.domain.model.CameraTool
import com.kimo.feature.camera.domain.model.CameraUiState
import com.kimo.feature.camera.domain.model.RecordingPhase
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Clean Translucent Ghost-Style Bottom Shutter Row:
 * - LEFT: Effects wand button (or Pause/Resume while actively capturing)
 * - CENTER: Ghost Shutter / Hold-to-Record Ring (supports tap, hold-to-record + drag-up zoom + drag-left hands-free lock)
 * - RIGHT: AR Face Lenses toggle + Camera Tools Option Window toggle (`camera_tools_window_toggle`)
 */
@Composable
fun RecordButtonBar(
    state: CameraUiState,
    toolsWindowVisible: Boolean,
    hapticsEnabled: Boolean,
    sensorUiRotationDeg: Float = 0f,
    compactShutterOnly: Boolean = false,
    arCarouselOpen: Boolean = false,
    arLensActive: Boolean = false,
    onToggleArCarousel: (() -> Unit)? = null,
    onOpenEffects: () -> Unit,
    onRecordTap: () -> Unit,
    onHoldRecordStarted: () -> Unit = {},
    onHoldRecordZoomDelta: (Float) -> Unit = {},
    onHoldRecordEnded: (lockHandsFree: Boolean) -> Unit = {},
    onTogglePauseResume: () -> Unit,
    onToggleToolsWindow: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val isRecording = state.recordingPhase == RecordingPhase.RECORDING
    val isPaused = state.recordingPhase == RecordingPhase.PAUSED
    val isActiveCapture = isRecording || isPaused
    val isPhotoMode = state.captureMode.isStillCaptureMode
    val shutterEnabled = state.recordingPhase != RecordingPhase.PROCESSING

    val uiRot by animateFloatAsState(
        targetValue = sensorUiRotationDeg,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 360f),
        label = "record_bar_sensor_rot"
    )

    var shutterPressed by remember { mutableStateOf(false) }
    var isHoldingRecord by remember { mutableStateOf(false) }
    var dragLockPreview by remember { mutableStateOf(false) }

    val latestOnRecordTap by rememberUpdatedState(onRecordTap)
    val latestOnHoldStarted by rememberUpdatedState(onHoldRecordStarted)
    val latestOnHoldZoomDelta by rememberUpdatedState(onHoldRecordZoomDelta)
    val latestOnHoldEnded by rememberUpdatedState(onHoldRecordEnded)
    val latestHaptics by rememberUpdatedState(hapticsEnabled)
    val latestPhase by rememberUpdatedState(state.recordingPhase)
    val latestIsActiveCapture by rememberUpdatedState(isActiveCapture)

    val holdDragZoomSpanPx = with(density) { 210.dp.toPx() }
    val holdLockThresholdPx = with(density) { 54.dp.toPx() }
    val holdMoveSlopPx = with(density) { 12.dp.toPx() }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 22.dp, vertical = 2.dp)
    ) {
        // 1. Left: Pause/Resume during capture OR Ghost Effects icon when idle
        if (!compactShutterOnly) {
            Box(modifier = Modifier.align(Alignment.CenterStart)) {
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
        }

        // Slide-left hands-free lock affordance during hold-to-record
        AnimatedVisibility(
            visible = isHoldingRecord && !state.isHandsFreeLocked,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(120)),
            modifier = Modifier
                .align(Alignment.Center)
                .offset(x = (-78).dp)
        ) {
            Surface(
                shape = CircleShape,
                color = if (dragLockPreview) Color.White.copy(alpha = 0.24f) else Color.Black.copy(alpha = 0.24f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = if (dragLockPreview) 0.9f else 0.42f))
            ) {
                Text(
                    text = if (dragLockPreview) "LOCKED" else "‹ LOCK",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                )
            }
        }

        // 2. Center: Ghost Video/Photo Shutter Button with Hold-to-Record + Drag-Up Zoom + Drag-Left Lock
        val innerSize by animateDpAsState(
            targetValue = if (isActiveCapture) 30.dp else 60.dp,
            animationSpec = spring(dampingRatio = 0.74f, stiffness = 420f),
            label = "record_inner_size"
        )
        val innerCorner by animateDpAsState(
            targetValue = if (isActiveCapture) 9.dp else 30.dp,
            animationSpec = spring(dampingRatio = 0.74f, stiffness = 420f),
            label = "record_inner_corner"
        )
        val innerColor by animateColorAsState(
            targetValue = when (state.recordingPhase) {
                RecordingPhase.RECORDING -> KimoPalette.RecordingCrimson
                RecordingPhase.PAUSED -> KimoPalette.WarningAmber
                RecordingPhase.COUNTDOWN -> KimoPalette.RecordingCrimson
                RecordingPhase.PROCESSING -> KimoPalette.TextMuted
                RecordingPhase.IDLE -> if (isPhotoMode) Color.White.copy(alpha = 0.92f) else KimoPalette.RecordingCrimson
            },
            label = "record_inner_color"
        )

        val shutterScale by animateFloatAsState(
            targetValue = when {
                isHoldingRecord -> 1.07f
                shutterPressed -> 0.91f
                else -> 1.0f
            },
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

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.align(Alignment.Center)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(78.dp)
                    .graphicsLayer {
                        scaleX = shutterScale
                        scaleY = shutterScale
                    }
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.16f))
                    .border(
                        width = 3.5.dp,
                        color = Color.White.copy(alpha = if (isRecording) 0.45f else 0.88f),
                        shape = CircleShape
                    )
                    .semantics(mergeDescendants = true) {
                        onClick {
                            if (shutterEnabled) {
                                KimoHaptics.performSnapTick(view, latestHaptics)
                                latestOnRecordTap()
                            }
                            true
                        }
                    }
                    .pointerInput(shutterEnabled) {
                        if (!shutterEnabled) return@pointerInput
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            down.consume()
                            shutterPressed = true
                            val downUptime = SystemClock.uptimeMillis()
                            val downPos = down.position
                            val canStartHold = !latestIsActiveCapture && latestPhase == RecordingPhase.IDLE

                            var holdStarted = false
                            var lockedHandsFree = false
                            var releasedEarly = false
                            var lastZoomFrac = 0f

                            if (canStartHold) {
                                while (!holdStarted) {
                                    val elapsed = SystemClock.uptimeMillis() - downUptime
                                    val remaining = 260L - elapsed
                                    if (remaining <= 0L) {
                                        holdStarted = true
                                        isHoldingRecord = true
                                        KimoHaptics.performConfirm(view, latestHaptics)
                                        latestOnHoldStarted()
                                        break
                                    }
                                    val event = withTimeoutOrNull(remaining) { awaitPointerEvent() }
                                    if (event == null) {
                                        holdStarted = true
                                        isHoldingRecord = true
                                        KimoHaptics.performConfirm(view, latestHaptics)
                                        latestOnHoldStarted()
                                        break
                                    }
                                    val ch = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                                    if (ch == null || !ch.pressed) {
                                        ch?.consume()
                                        releasedEarly = true
                                        break
                                    }
                                    val dx = ch.position.x - downPos.x
                                    val dy = ch.position.y - downPos.y
                                    if (hypot(dx, dy) > holdMoveSlopPx && (dy < -holdMoveSlopPx || dx < -holdMoveSlopPx)) {
                                        holdStarted = true
                                        isHoldingRecord = true
                                        KimoHaptics.performConfirm(view, latestHaptics)
                                        latestOnHoldStarted()
                                        break
                                    }
                                }
                            } else {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val ch = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                                    if (ch == null || !ch.pressed) {
                                        ch?.consume()
                                        releasedEarly = true
                                        break
                                    }
                                }
                            }

                            if (holdStarted) {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val ch = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                                    if (ch == null || !ch.pressed) {
                                        ch?.consume()
                                        break
                                    }
                                    ch.consume()
                                    val dx = ch.position.x - downPos.x
                                    val dy = ch.position.y - downPos.y

                                    val upZoomFrac = ((-dy) / holdDragZoomSpanPx).coerceIn(0f, 1f)
                                    if (abs(upZoomFrac - lastZoomFrac) > 0.005f) {
                                        lastZoomFrac = upZoomFrac
                                        latestOnHoldZoomDelta(upZoomFrac)
                                    }

                                    if (dx <= -holdLockThresholdPx && !lockedHandsFree) {
                                        lockedHandsFree = true
                                        dragLockPreview = true
                                        KimoHaptics.performConfirm(view, latestHaptics)
                                    }
                                }
                                shutterPressed = false
                                isHoldingRecord = false
                                dragLockPreview = false
                                latestOnHoldEnded(lockedHandsFree)
                            } else {
                                shutterPressed = false
                                dragLockPreview = false
                                if (releasedEarly) {
                                    KimoHaptics.performSnapTick(view, latestHaptics)
                                    latestOnRecordTap()
                                }
                            }
                        }
                    }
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
        }

        // 3. Right: AR Lens Ghost icon + Camera Tools Window toggle (or Hands-Free badge during locked recording)
        if (!compactShutterOnly) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.align(Alignment.CenterEnd)
            ) {
                if (isActiveCapture && state.isHandsFreeLocked) {
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.20f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.85f)),
                        modifier = Modifier.testTag("camera_hands_free_lock_badge")
                    ) {
                        Text(
                            text = "LOCKED",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                } else if (!isActiveCapture && onToggleArCarousel != null) {
                    FrostedCameraCircleIcon(
                        icon = MediaIcons.Sticker,
                        contentDescription = "AR Face Lenses",
                        active = arCarouselOpen || arLensActive,
                        enabled = true,
                        iconRotation = uiRot,
                        testTag = "camera_ar_lens_toggle_button",
                        onClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onToggleArCarousel()
                        }
                    )
                }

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
        targetValue = if (isPressed && enabled) 11.dp else 22.dp,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessHigh),
        label = "frosted_camera_icon_corner"
    )

    val bgColor = when {
        !enabled -> Color.Black.copy(alpha = 0.08f)
        active -> Color.White.copy(alpha = 0.20f)
        else -> Color.Black.copy(alpha = 0.18f)
    }
    val borderColor = when {
        !enabled -> Color.White.copy(alpha = 0.14f)
        active -> Color.White.copy(alpha = 0.85f)
        else -> Color.White.copy(alpha = 0.30f)
    }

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
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(cornerDp))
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
                else -> Color.White
            },
            modifier = Modifier
                .size(22.dp)
                .graphicsLayer {
                    // Always rotate on Z axis so screen orientation never warps icons edge-on around Y
                    rotationZ = iconRotation
                }
        )
    }
}
