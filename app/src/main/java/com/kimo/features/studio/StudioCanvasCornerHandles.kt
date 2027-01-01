package com.kimo.features.studio

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.design.components.LocalStudioBorderless
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoPalette
import com.kimo.design.tokens.LocalKimoMotion
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

internal data class CanvasQuickAction(
    val id: String,
    val icon: ImageVector,
    val contentDescription: String,
    val onClick: () -> Unit,
    val tint: Color? = null,
    val isDestructive: Boolean = false
)

/**
 * Reusable monochrome floating quick-action bar anchored near the selected canvas layer.
 * Uses 48.dp minimum touch targets for every action and matches the calm dark Studio chrome.
 */
@Composable
internal fun CanvasQuickActionPill(
    actions: List<CanvasQuickAction>,
    hapticsEnabled: Boolean,
    modifier: Modifier = Modifier,
    testTag: String = "canvas_quick_action_pill"
) {
    if (actions.isEmpty()) return
    val view = LocalView.current
    Surface(
        shape = CircleShape,
        color = KimoPalette.StudioSurfaceElevated.copy(alpha = 0.94f),
        border = if (!LocalStudioBorderless.current) {
            BorderStroke(0.8.dp, Color.White.copy(alpha = 0.14f))
        } else {
            null
        },
        shadowElevation = 6.dp,
        modifier = modifier
            .height(48.dp)
            .testTag(testTag)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 4.dp)
        ) {
            actions.forEach { action ->
                val resolvedTint = when {
                    action.tint != null -> action.tint
                    action.isDestructive -> Color(0xFFFF6B6B)
                    else -> Color.White.copy(alpha = 0.92f)
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            action.onClick()
                        }
                        .semantics { contentDescription = action.contentDescription }
                        .testTag("canvas_quick_action_${action.id}")
                ) {
                    Icon(
                        imageVector = action.icon,
                        contentDescription = null,
                        tint = resolvedTint,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

/**
 * Clean, reusable on-canvas selection frame with 48.dp touch-target corner handles for
 * **Delete** (top-left), **Rotate** (top-right), and **Resize** (bottom-right),
 * plus an optional auto-positioned **CanvasQuickActionPill** that stays inside canvas bounds.
 */
@Composable
internal fun SelectedLayerCornerHandles(
    centerXPx: Float,
    centerYPx: Float,
    boxWidthPx: Float,
    boxHeightPx: Float,
    rotationDegrees: Float,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    hapticsEnabled: Boolean = true,
    canvasWidthPx: Float = 0f,
    canvasHeightPx: Float = 0f,
    showQuickActions: Boolean = true,
    quickActions: List<CanvasQuickAction> = emptyList(),
    onDelete: (() -> Unit)? = null,
    onRotateDelta: ((newDeltaDegrees: Float, snapped: Boolean) -> Unit)? = null,
    onRotateStart: (() -> Unit)? = null,
    onRotateEnd: (() -> Unit)? = null,
    onScaleRatio: ((ratio: Float) -> Unit)? = null,
    onScaleStart: (() -> Unit)? = null,
    onScaleEnd: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val reducedMotion = LocalKimoMotion.current.reducedMotion
    val halfHandleTouchPx = with(density) { 24.dp.toPx() }
    val halfW = (boxWidthPx * 0.5f).coerceAtLeast(with(density) { 36.dp.toPx() })
    val halfH = (boxHeightPx * 0.5f).coerceAtLeast(with(density) { 24.dp.toPx() })

    val rad = rotationDegrees * (PI.toFloat() / 180f)
    val cosR = cos(rad)
    val sinR = sin(rad)
    fun cornerWorld(lx: Float, ly: Float): Offset = Offset(
        x = centerXPx + lx * cosR - ly * sinR,
        y = centerYPx + lx * sinR + ly * cosR
    )

    val topLeft = cornerWorld(-halfW, -halfH)
    val topRight = cornerWorld(halfW, -halfH)
    val bottomRight = cornerWorld(halfW, halfH)
    val bottomLeft = cornerWorld(-halfW, halfH)

    var isCornerDragging by remember { mutableStateOf(false) }
    var pillWidthPx by remember { mutableIntStateOf(0) }

    val frameAlpha by animateFloatAsState(
        targetValue = if (isCornerDragging) 0.28f else 0.78f,
        animationSpec = if (reducedMotion) snap() else spring(stiffness = 450f),
        label = "selection_frame_alpha"
    )

    // Always read the latest corner and layer center inside pointerInput(Unit) so dragging
    // Rotate or Resize never computes angles/distances from a stale first-composition snapshot.
    val latestCenterX by rememberUpdatedState(centerXPx)
    val latestCenterY by rememberUpdatedState(centerYPx)
    val latestTopRight by rememberUpdatedState(topRight)
    val latestBottomRight by rememberUpdatedState(bottomRight)
    val latestOnRotateDelta by rememberUpdatedState(onRotateDelta)
    val latestOnRotateStart by rememberUpdatedState(onRotateStart)
    val latestOnRotateEnd by rememberUpdatedState(onRotateEnd)
    val latestOnScaleRatio by rememberUpdatedState(onScaleRatio)
    val latestOnScaleStart by rememberUpdatedState(onScaleStart)
    val latestOnScaleEnd by rememberUpdatedState(onScaleEnd)

    Box(modifier = modifier.fillMaxSize()) {
        // Dashed selection frame rotated around the layer center (softens while grabbing a corner)
        Canvas(modifier = Modifier.fillMaxSize()) {
            val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
            rotate(degrees = rotationDegrees, pivot = Offset(centerXPx, centerYPx)) {
                drawRect(
                    color = accentColor.copy(alpha = frameAlpha),
                    topLeft = Offset(centerXPx - halfW, centerYPx - halfH),
                    size = androidx.compose.ui.geometry.Size(halfW * 2f, halfH * 2f),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(
                        width = 1.4.dp.toPx(),
                        pathEffect = dash
                    )
                )
            }
        }

        // Top-Left: Delete handle (48.dp touch target)
        if (onDelete != null) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (topLeft.x - halfHandleTouchPx).roundToInt(),
                            (topLeft.y - halfHandleTouchPx).roundToInt()
                        )
                    }
                    .size(48.dp)
                    .clickable {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onDelete()
                    }
                    .semantics { contentDescription = "Delete selected layer" }
                    .testTag("canvas_handle_delete")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(Color(0xE6DC2626))
                ) {
                    Icon(
                        imageVector = AppIcons.Delete,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }

        // Top-Right: Rotate handle (48.dp touch target)
        if (onRotateDelta != null) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (topRight.x - halfHandleTouchPx).roundToInt(),
                            (topRight.y - halfHandleTouchPx).roundToInt()
                        )
                    }
                    .size(48.dp)
                    .semantics { contentDescription = "Rotate selected layer" }
                    .testTag("canvas_handle_rotate")
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = true)
                            down.consume()
                            val cx = latestCenterX
                            val cy = latestCenterY
                            val startCorner = latestTopRight
                            val startScreenX = startCorner.x - halfHandleTouchPx + down.position.x
                            val startScreenY = startCorner.y - halfHandleTouchPx + down.position.y
                            var prevAngle = Math.toDegrees(
                                atan2((startScreenY - cy).toDouble(), (startScreenX - cx).toDouble())
                            ).toFloat()
                            var totalDelta = 0f
                            var lastWasSnapped = false
                            isCornerDragging = true
                            latestOnRotateStart?.invoke()
                            try {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val ch = event.changes.firstOrNull { it.id == down.id }
                                        ?: event.changes.firstOrNull()
                                        ?: break
                                    if (!ch.pressed) {
                                        ch.consume()
                                        break
                                    }
                                    ch.consume()
                                    val curCorner = latestTopRight
                                    val curX = curCorner.x - halfHandleTouchPx + ch.position.x
                                    val curY = curCorner.y - halfHandleTouchPx + ch.position.y
                                    val curAngle = Math.toDegrees(
                                        atan2((curY - latestCenterY).toDouble(), (curX - latestCenterX).toDouble())
                                    ).toFloat()
                                    var step = curAngle - prevAngle
                                    if (step > 180f) step -= 360f
                                    if (step < -180f) step += 360f
                                    prevAngle = curAngle
                                    totalDelta += step
                                    val nearCardinal = abs(totalDelta % 90f) < 2.5f || abs((totalDelta % 90f) - 90f) < 2.5f
                                    if (nearCardinal && !lastWasSnapped) {
                                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    }
                                    lastWasSnapped = nearCardinal
                                    latestOnRotateDelta?.invoke(totalDelta, nearCardinal)
                                }
                            } finally {
                                isCornerDragging = false
                                latestOnRotateEnd?.invoke()
                            }
                        }
                    }
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(KimoPalette.StudioSurfaceElevated)
                ) {
                    Icon(
                        imageVector = AppIcons.RotateCw,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }

        // Bottom-Right: Resize handle (48.dp touch target)
        if (onScaleRatio != null) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (bottomRight.x - halfHandleTouchPx).roundToInt(),
                            (bottomRight.y - halfHandleTouchPx).roundToInt()
                        )
                    }
                    .size(48.dp)
                    .semantics { contentDescription = "Resize selected layer" }
                    .testTag("canvas_handle_resize")
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = true)
                            down.consume()
                            val cx = latestCenterX
                            val cy = latestCenterY
                            val startCorner = latestBottomRight
                            val startScreenX = startCorner.x - halfHandleTouchPx + down.position.x
                            val startScreenY = startCorner.y - halfHandleTouchPx + down.position.y
                            val startDist = hypot(
                                (startScreenX - cx).toDouble(),
                                (startScreenY - cy).toDouble()
                            ).toFloat().coerceAtLeast(24f)
                            isCornerDragging = true
                            latestOnScaleStart?.invoke()
                            try {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val ch = event.changes.firstOrNull { it.id == down.id }
                                        ?: event.changes.firstOrNull()
                                        ?: break
                                    if (!ch.pressed) {
                                        ch.consume()
                                        break
                                    }
                                    ch.consume()
                                    val curCorner = latestBottomRight
                                    val curX = curCorner.x - halfHandleTouchPx + ch.position.x
                                    val curY = curCorner.y - halfHandleTouchPx + ch.position.y
                                    val curDist = hypot(
                                        (curX - latestCenterX).toDouble(),
                                        (curY - latestCenterY).toDouble()
                                    ).toFloat().coerceAtLeast(12f)
                                    latestOnScaleRatio?.invoke((curDist / startDist).coerceIn(0.25f, 4.0f))
                                }
                            } finally {
                                isCornerDragging = false
                                latestOnScaleEnd?.invoke()
                            }
                        }
                    }
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(accentColor)
                ) {
                    Icon(
                        imageVector = EditorIcons.Fullscreen,
                        contentDescription = null,
                        tint = KimoPalette.OnAccentDark,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }

        // Auto-positioned floating quick-action bar above (or below near top edge) the selection box
        if (showQuickActions && !isCornerDragging && quickActions.isNotEmpty() && canvasWidthPx > 0f && canvasHeightPx > 0f) {
            val pillHeightPx = with(density) { 48.dp.toPx() }
            val gapPx = with(density) { 26.dp.toPx() }
            val edgePadPx = with(density) { 6.dp.toPx() }
            val topMostY = minOf(topLeft.y, topRight.y, bottomLeft.y, bottomRight.y)
            val bottomMostY = maxOf(topLeft.y, topRight.y, bottomLeft.y, bottomRight.y)
            val placeAbove = topMostY - gapPx - pillHeightPx >= -with(density) { 24.dp.toPx() }
            val rawY = if (placeAbove) topMostY - gapPx - pillHeightPx else bottomMostY + gapPx
            val minY = -with(density) { 28.dp.toPx() }
            val maxY = (canvasHeightPx - pillHeightPx + with(density) { 28.dp.toPx() }).coerceAtLeast(minY)
            val clampedY = rawY.coerceIn(minY, maxY)
            val estPillW = pillWidthPx.toFloat().takeIf { it > 0f } ?: with(density) { (quickActions.size * 50).dp.toPx() }
            val clampedX = (centerXPx - estPillW * 0.5f)
                .coerceIn(edgePadPx, (canvasWidthPx - estPillW - edgePadPx).coerceAtLeast(edgePadPx))

            CanvasQuickActionPill(
                actions = quickActions,
                hapticsEnabled = hapticsEnabled,
                modifier = Modifier
                    .onSizeChanged { pillWidthPx = it.width }
                    .offset { IntOffset(clampedX.roundToInt(), clampedY.roundToInt()) }
                    .widthIn(max = with(density) { (canvasWidthPx - edgePadPx * 2f).coerceAtLeast(48f).toDp() })
            )
        }
    }
}
