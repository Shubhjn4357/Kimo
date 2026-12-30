package com.kimo.features.studio

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kimo.core.model.PrivacyBlurRegion
import com.kimo.core.model.PrivacyBlurShape
import com.kimo.core.model.PrivacyBlurStyle
import com.kimo.core.model.TrackingMode
import com.kimo.core.model.TrackingSelectionMode
import com.kimo.core.model.TrackingTargetType
import com.kimo.core.ui.icons.AppIcons
import com.kimo.design.tokens.KimoHaptics
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

data class TrackingReticleDraft(
    val left: Float = 0.36f,
    val top: Float = 0.32f,
    val right: Float = 0.64f,
    val bottom: Float = 0.60f,
    val mode: TrackingMode = TrackingMode.FACE_LOCK,
    val pinPosition: Boolean = true,
    val pinScale: Boolean = true,
    val smoothness: Float = 0.55f,
    val targetType: TrackingTargetType = TrackingTargetType.FACE,
    val selectionMode: TrackingSelectionMode = TrackingSelectionMode.AUTO
) {
    val centerX: Float get() = (left + right) * 0.5f
    val centerY: Float get() = (top + bottom) * 0.5f
    val width: Float get() = (right - left).coerceIn(0.08f, 0.85f)
    val height: Float get() = (bottom - top).coerceIn(0.08f, 0.85f)
}

/**
 * Glowing emerald interactive Target Reticle rendered directly over the video canvas
 * for 2D Object / Face Motion Tracking.
 * Supports 1-finger drag, corner handle resize, 2-finger pinch zoom, mode toggle, and Start Track.
 */
@Composable
fun StudioMotionTrackingReticleOverlay(
    draft: TrackingReticleDraft,
    trackingProgress: Float?,
    hapticsEnabled: Boolean,
    onDraftChange: (TrackingReticleDraft) -> Unit,
    onStartTrack: (TrackingReticleDraft) -> Unit,
    onDismiss: () -> Unit,
    showTopHud: Boolean = true,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val latestDraft by rememberUpdatedState(draft)
    val latestOnDraftChange by rememberUpdatedState(onDraftChange)

    val emerald = Color(0xFF34D399)
    val handleHitPx = with(density) { 30.dp.toPx() }
    val pulseTransition = rememberInfiniteTransition(label = "tracking_reticle_pulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "tracking_reticle_alpha"
    )
    val scanFrac by pulseTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "tracking_scan_line"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(trackingProgress != null) {
                if (trackingProgress != null) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val wPx = size.width.toFloat().coerceAtLeast(1f)
                    val hPx = size.height.toFloat().coerceAtLeast(1f)
                    val d0 = latestDraft
                    val cornerPos = Offset(d0.right * wPx, d0.bottom * hPx)
                    val isCornerResize = hypot(
                        (down.position.x - cornerPos.x).toDouble(),
                        (down.position.y - cornerPos.y).toDouble()
                    ) <= handleHitPx

                    var working = d0
                    var lastPos = down.position
                    KimoHaptics.performSnapTick(view, hapticsEnabled)

                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) break
                        if (pressed.size >= 2) {
                            val pan = event.calculatePan()
                            val zoom = event.calculateZoom()
                            val nextW = (working.width * zoom).coerceIn(0.08f, 0.85f)
                            val nextH = (working.height * zoom).coerceIn(0.08f, 0.85f)
                            val cx = (working.centerX + pan.x / wPx).coerceIn(nextW * 0.5f, 1f - nextW * 0.5f)
                            val cy = (working.centerY + pan.y / hPx).coerceIn(nextH * 0.5f, 1f - nextH * 0.5f)
                            working = working.copy(
                                left = cx - nextW * 0.5f,
                                right = cx + nextW * 0.5f,
                                top = cy - nextH * 0.5f,
                                bottom = cy + nextH * 0.5f
                            )
                            latestOnDraftChange(working)
                            event.changes.forEach { it.consume() }
                        } else {
                            val change = pressed.first()
                            val delta = change.position - lastPos
                            lastPos = change.position
                            if (abs(delta.x) > 0.2f || abs(delta.y) > 0.2f) {
                                change.consume()
                                if (isCornerResize) {
                                    val nextRight = (working.right + delta.x / wPx).coerceIn(working.left + 0.08f, 0.98f)
                                    val nextBottom = (working.bottom + delta.y / hPx).coerceIn(working.top + 0.08f, 0.98f)
                                    working = working.copy(right = nextRight, bottom = nextBottom)
                                } else {
                                    val w = working.width
                                    val h = working.height
                                    val nextLeft = (working.left + delta.x / wPx).coerceIn(0.02f, 0.98f - w)
                                    val nextTop = (working.top + delta.y / hPx).coerceIn(0.02f, 0.98f - h)
                                    working = working.copy(
                                        left = nextLeft,
                                        right = nextLeft + w,
                                        top = nextTop,
                                        bottom = nextTop + h
                                    )
                                }
                                latestOnDraftChange(working)
                            }
                        }
                    }
                }
            }
            .testTag("studio_motion_tracking_reticle_overlay")
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val leftPx = draft.left * size.width
            val topPx = draft.top * size.height
            val rightPx = draft.right * size.width
            val bottomPx = draft.bottom * size.height
            val boxW = (rightPx - leftPx).coerceAtLeast(24f)
            val boxH = (bottomPx - topPx).coerceAtLeast(24f)
            val cx = (leftPx + rightPx) * 0.5f
            val cy = (topPx + bottomPx) * 0.5f

            // Subtle target fill
            drawRoundRect(
                color = emerald.copy(alpha = 0.12f),
                topLeft = Offset(leftPx, topPx),
                size = Size(boxW, boxH),
                cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
            )

            // Outer dashed guide
            drawRoundRect(
                color = emerald.copy(alpha = 0.55f),
                topLeft = Offset(leftPx, topPx),
                size = Size(boxW, boxH),
                cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx()),
                style = Stroke(
                    width = 1.2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                )
            )

            // Glowing emerald corner brackets
            val bracketLen = minOf(boxW, boxH) * 0.28f
            val strokePx = 2.6.dp.toPx()
            val bracketColor = emerald.copy(alpha = if (trackingProgress != null) pulseAlpha else 0.96f)
            // Top-Left
            drawLine(bracketColor, Offset(leftPx, topPx + bracketLen), Offset(leftPx, topPx), strokePx, StrokeCap.Round)
            drawLine(bracketColor, Offset(leftPx, topPx), Offset(leftPx + bracketLen, topPx), strokePx, StrokeCap.Round)
            // Top-Right
            drawLine(bracketColor, Offset(rightPx - bracketLen, topPx), Offset(rightPx, topPx), strokePx, StrokeCap.Round)
            drawLine(bracketColor, Offset(rightPx, topPx), Offset(rightPx, topPx + bracketLen), strokePx, StrokeCap.Round)
            // Bottom-Left
            drawLine(bracketColor, Offset(leftPx, bottomPx - bracketLen), Offset(leftPx, bottomPx), strokePx, StrokeCap.Round)
            drawLine(bracketColor, Offset(leftPx, bottomPx), Offset(leftPx + bracketLen, bottomPx), strokePx, StrokeCap.Round)
            // Bottom-Right
            drawLine(bracketColor, Offset(rightPx - bracketLen, bottomPx), Offset(rightPx, bottomPx), strokePx, StrokeCap.Round)
            drawLine(bracketColor, Offset(rightPx, bottomPx), Offset(rightPx, bottomPx - bracketLen), strokePx, StrokeCap.Round)

            // Crosshair reticle center
            val cross = 7.dp.toPx()
            drawLine(emerald, Offset(cx - cross, cy), Offset(cx + cross, cy), 1.5.dp.toPx())
            drawLine(emerald, Offset(cx, cy - cross), Offset(cx, cy + cross), 1.5.dp.toPx())
            drawCircle(color = emerald, radius = 3.dp.toPx(), center = Offset(cx, cy))

            // Corner resize handle puck at bottom-right
            if (trackingProgress == null) {
                drawCircle(color = Color(0xFF0A0B0E), radius = 8.dp.toPx(), center = Offset(rightPx, bottomPx))
                drawCircle(color = emerald, radius = 6.dp.toPx(), center = Offset(rightPx, bottomPx))
            } else {
                // Live scan line sweeping vertically inside reticle during tracking
                val scanY = topPx + boxH * scanFrac
                drawLine(
                    color = emerald.copy(alpha = 0.85f),
                    start = Offset(leftPx + 4f, scanY),
                    end = Offset(rightPx - 4f, scanY),
                    strokeWidth = 2.dp.toPx()
                )
            }
        }

        // HUD control pills (bottom when unified top banner owns TopCenter)
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .align(if (showTopHud) Alignment.TopCenter else Alignment.BottomCenter)
                .padding(
                    top = if (showTopHud) 8.dp else 0.dp,
                    bottom = if (showTopHud) 0.dp else 10.dp,
                    start = 8.dp,
                    end = 8.dp
                )
        ) {
            if (trackingProgress != null) {
                Surface(
                    shape = CircleShape,
                    color = Color(0xEE0A0B0E),
                    border = BorderStroke(1.dp, emerald)
                ) {
                    Text(
                        text = "Tracking ${(trackingProgress * 100f).roundToInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = emerald,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            } else {
                Surface(
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        val nextTarget = if (draft.targetType == TrackingTargetType.FACE) {
                            TrackingTargetType.SUBJECT
                        } else {
                            TrackingTargetType.FACE
                        }
                        val nextMode = if (nextTarget == TrackingTargetType.FACE) {
                            TrackingMode.FACE_LOCK
                        } else {
                            TrackingMode.PATCH_2D
                        }
                        onDraftChange(draft.copy(targetType = nextTarget, mode = nextMode))
                    },
                    shape = CircleShape,
                    color = Color(0xDD141821),
                    border = BorderStroke(1.dp, emerald.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 32.dp)
                        .testTag("tracking_reticle_mode_pill")
                ) {
                    Text(
                        text = "${draft.targetType.label} · ${draft.selectionMode.label}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }

                Surface(
                    onClick = {
                        KimoHaptics.performConfirm(view, hapticsEnabled)
                        onStartTrack(draft)
                    },
                    shape = CircleShape,
                    color = emerald,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .defaultMinSize(minHeight = 32.dp)
                        .testTag("tracking_reticle_start_pill")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = AppIcons.Sparkle,
                            contentDescription = "Start 2D track",
                            tint = Color(0xFF062018),
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "Track",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF062018)
                        )
                    }
                }

                if (showTopHud) {
                    Surface(
                        onClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onDismiss()
                        },
                        shape = CircleShape,
                        color = Color(0xDD141821),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 32.dp)
                            .testTag("tracking_reticle_close_pill")
                    ) {
                        Text(
                            text = "Done",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Interactive on-canvas dashed target boxes for editing & tracking [PrivacyBlurRegion]s.
 * On pre-API-33 devices where AGSL RuntimeShader isn't available, renders a crisp visual
 * frosted-mosaic / Gaussian fallback card preview directly inside each region!
 */
@Composable
fun StudioPrivacyBlurCanvasOverlay(
    regions: List<PrivacyBlurRegion>,
    selectedRegionId: String?,
    isInteractive: Boolean,
    hapticsEnabled: Boolean,
    onSelectRegion: (String) -> Unit,
    onUpdateRegion: (PrivacyBlurRegion, Boolean) -> Unit,
    onTrackSelectedRegion: (PrivacyBlurRegion) -> Unit,
    onDoneEditing: () -> Unit,
    showTopHud: Boolean = true,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val latestRegions by rememberUpdatedState(regions)
    val latestSelectedId by rememberUpdatedState(selectedRegionId)
    val latestOnSelect by rememberUpdatedState(onSelectRegion)
    val latestOnUpdate by rememberUpdatedState(onUpdateRegion)
    val handleHitPx = with(density) { 28.dp.toPx() }
    val cyan = Color(0xFF38BDF8)
    val dash = remember { PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f) }

    val gestureModifier = if (isInteractive) {
        Modifier.pointerInput(regions.size, selectedRegionId) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val wPx = size.width.toFloat().coerceAtLeast(1f)
                val hPx = size.height.toFloat().coerceAtLeast(1f)
                val currentList = latestRegions
                if (currentList.isEmpty()) return@awaitEachGesture

                val u = (down.position.x / wPx).coerceIn(0f, 1f)
                val v = (down.position.y / hPx).coerceIn(0f, 1f)
                val hit = currentList.firstOrNull { r ->
                    abs(u - r.centerX) <= r.width * 0.6f && abs(v - r.centerY) <= r.height * 0.6f
                } ?: currentList.firstOrNull { it.id == latestSelectedId } ?: currentList.first()

                if (hit.id != latestSelectedId) {
                    latestOnSelect(hit.id)
                }

                val resizeCorner = Offset(
                    x = (hit.centerX + hit.width * 0.5f) * wPx,
                    y = (hit.centerY + hit.height * 0.5f) * hPx
                )
                val isCorner = hypot(
                    (down.position.x - resizeCorner.x).toDouble(),
                    (down.position.y - resizeCorner.y).toDouble()
                ) <= handleHitPx

                var working = hit
                var lastPos = down.position
                var mutated = false
                while (true) {
                    val event = awaitPointerEvent()
                    val pressed = event.changes.filter { it.pressed }
                    if (pressed.isEmpty()) break
                    if (pressed.size >= 2) {
                        val pan = event.calculatePan()
                        val zoom = event.calculateZoom()
                        working = working.copy(
                            centerX = (working.centerX + pan.x / wPx).coerceIn(0.05f, 0.95f),
                            centerY = (working.centerY + pan.y / hPx).coerceIn(0.05f, 0.95f),
                            width = (working.width * zoom).coerceIn(0.06f, 0.92f),
                            height = (working.height * zoom).coerceIn(0.06f, 0.92f)
                        )
                        mutated = true
                        latestOnUpdate(working, false)
                        event.changes.forEach { it.consume() }
                    } else {
                        val change = pressed.first()
                        val delta = change.position - lastPos
                        lastPos = change.position
                        if (abs(delta.x) > 0.2f || abs(delta.y) > 0.2f) {
                            change.consume()
                            mutated = true
                            working = if (isCorner) {
                                working.copy(
                                    width = (working.width + (delta.x * 2f) / wPx).coerceIn(0.06f, 0.92f),
                                    height = (working.height + (delta.y * 2f) / hPx).coerceIn(0.06f, 0.92f)
                                )
                            } else {
                                working.copy(
                                    centerX = (working.centerX + delta.x / wPx).coerceIn(0.04f, 0.96f),
                                    centerY = (working.centerY + delta.y / hPx).coerceIn(0.04f, 0.96f)
                                )
                            }
                            latestOnUpdate(working, false)
                        }
                    }
                }
                if (mutated) {
                    latestOnUpdate(working, true)
                }
            }
        }
    } else Modifier

    Box(
        modifier = modifier
            .fillMaxSize()
            .then(gestureModifier)
            .testTag("studio_privacy_blur_canvas_overlay")
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val useFallbackPreview = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
            regions.filter { it.enabled }.forEach { reg ->
                val cx = reg.centerX * size.width
                val cy = reg.centerY * size.height
                val w = (reg.width * size.width).coerceAtLeast(18f)
                val h = (reg.height * size.height).coerceAtLeast(18f)
                val topLeft = Offset(cx - w * 0.5f, cy - h * 0.5f)
                val boxSize = Size(w, h)
                val isSelected = isInteractive && (reg.id == selectedRegionId || (selectedRegionId == null && reg == regions.firstOrNull()))

                // Pre-API-33 software fallback preview so creators still see frosted/pixelated block
                if (useFallbackPreview) {
                    val tint = if (reg.style == PrivacyBlurStyle.MOSAIC) {
                        Color(0xBB1F2937)
                    } else {
                        Color(0xAA0F172A)
                    }
                    if (reg.shape == PrivacyBlurShape.ELLIPSE) {
                        drawOval(color = tint, topLeft = topLeft, size = boxSize)
                    } else {
                        drawRoundRect(
                            color = tint,
                            topLeft = topLeft,
                            size = boxSize,
                            cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                        )
                    }
                }

                if (isInteractive) {
                    val strokeColor = if (isSelected) cyan else Color.White.copy(alpha = 0.65f)
                    val stroke = Stroke(width = if (isSelected) 2.dp.toPx() else 1.2.dp.toPx(), pathEffect = dash)
                    if (reg.shape == PrivacyBlurShape.ELLIPSE) {
                        drawOval(color = strokeColor, topLeft = topLeft, size = boxSize, style = stroke)
                    } else {
                        drawRoundRect(
                            color = strokeColor,
                            topLeft = topLeft,
                            size = boxSize,
                            cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                            style = stroke
                        )
                    }
                    if (isSelected) {
                        val handlePos = Offset(topLeft.x + w, topLeft.y + h)
                        drawCircle(color = Color(0xFF0A0B0E), radius = 7.dp.toPx(), center = handlePos)
                        drawCircle(color = cyan, radius = 5.dp.toPx(), center = handlePos)
                    }
                }
            }
        }

        if (isInteractive && regions.isNotEmpty()) {
            val activeReg = regions.firstOrNull { it.id == selectedRegionId } ?: regions.first()
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .align(if (showTopHud) Alignment.TopCenter else Alignment.BottomCenter)
                    .padding(
                        top = if (showTopHud) 8.dp else 0.dp,
                        bottom = if (showTopHud) 0.dp else 10.dp
                    )
            ) {
                Surface(
                    onClick = {
                        KimoHaptics.performConfirm(view, hapticsEnabled)
                        onTrackSelectedRegion(activeReg)
                    },
                    shape = CircleShape,
                    color = cyan,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .defaultMinSize(minHeight = 30.dp)
                        .testTag("privacy_canvas_track_btn")
                ) {
                    Text(
                        text = "Track ${activeReg.label}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF05202E),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
                if (showTopHud) {
                    Surface(
                        onClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onDoneEditing()
                        },
                        shape = CircleShape,
                        color = Color(0xDD141821),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 30.dp)
                            .testTag("privacy_canvas_done_btn")
                    ) {
                        Text(
                            text = "Done",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Compact contextual 1-tap Auto-Reframe chip displayed over the video preview whenever a clip's
 * aspect ratio differs significantly from the project canvas aspect ratio and has no pan/reframe keyframes.
 */
@Composable
fun StudioAutoReframeCanvasChip(
    visible: Boolean,
    targetAspectLabel: String,
    progress: Float?,
    hapticsEnabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier
    ) {
        Surface(
            onClick = {
                if (progress == null) {
                    KimoHaptics.performConfirm(view, hapticsEnabled)
                    onClick()
                }
            },
            shape = CircleShape,
            color = Color(0xCC0D121C),
            border = BorderStroke(0.9.dp, Color(0xFF34D399).copy(alpha = 0.72f)),
            modifier = Modifier
                .defaultMinSize(minHeight = 32.dp)
                .testTag("canvas_auto_reframe_chip")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Icon(
                    imageVector = AppIcons.Sparkle,
                    contentDescription = "Auto-reframe clip",
                    tint = Color(0xFF34D399),
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = if (progress != null) {
                        "Reframing ${(progress * 100f).roundToInt()}%"
                    } else {
                        "Auto-Reframe $targetAspectLabel"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )
            }
        }
    }
}
