package com.kimo.features.studio

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.design.tokens.KimoHaptics
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Clean, borderless on-canvas selection frame with 48.dp touch-target corner handles for
 * **Delete** (top-left), **Rotate** (top-right), and **Resize** (bottom-right).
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

    val latestCenterX by rememberUpdatedState(centerXPx)
    val latestCenterY by rememberUpdatedState(centerYPx)
    val latestOnRotateDelta by rememberUpdatedState(onRotateDelta)
    val latestOnRotateStart by rememberUpdatedState(onRotateStart)
    val latestOnRotateEnd by rememberUpdatedState(onRotateEnd)
    val latestOnScaleRatio by rememberUpdatedState(onScaleRatio)
    val latestOnScaleStart by rememberUpdatedState(onScaleStart)
    val latestOnScaleEnd by rememberUpdatedState(onScaleEnd)

    Box(modifier = modifier.fillMaxSize()) {
        // Subtle dashed selection frame rotated around the layer center
        Canvas(modifier = Modifier.fillMaxSize()) {
            val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
            rotate(degrees = rotationDegrees, pivot = Offset(centerXPx, centerYPx)) {
                drawRect(
                    color = accentColor.copy(alpha = 0.72f),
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
                            val startScreenX = topRight.x - halfHandleTouchPx + down.position.x
                            val startScreenY = topRight.y - halfHandleTouchPx + down.position.y
                            val startAngle = Math.toDegrees(
                                atan2((startScreenY - cy).toDouble(), (startScreenX - cx).toDouble())
                            ).toFloat()
                            var prevAngle = startAngle
                            var totalDelta = 0f
                            var lastWasSnapped = false
                            latestOnRotateStart?.invoke()
                            while (true) {
                                val event = awaitPointerEvent()
                                val ch = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull() ?: break
                                if (!ch.pressed) {
                                    ch.consume()
                                    break
                                }
                                ch.consume()
                                val curX = topRight.x - halfHandleTouchPx + ch.position.x
                                val curY = topRight.y - halfHandleTouchPx + ch.position.y
                                val curAngle = Math.toDegrees(
                                    atan2((curY - cy).toDouble(), (curX - cx).toDouble())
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
                            latestOnRotateEnd?.invoke()
                        }
                    }
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(Color(0xEB111827))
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
                            val startScreenX = bottomRight.x - halfHandleTouchPx + down.position.x
                            val startScreenY = bottomRight.y - halfHandleTouchPx + down.position.y
                            val startDist = hypot(
                                (startScreenX - cx).toDouble(),
                                (startScreenY - cy).toDouble()
                            ).toFloat().coerceAtLeast(24f)
                            latestOnScaleStart?.invoke()
                            while (true) {
                                val event = awaitPointerEvent()
                                val ch = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull() ?: break
                                if (!ch.pressed) {
                                    ch.consume()
                                    break
                                }
                                ch.consume()
                                val curX = bottomRight.x - halfHandleTouchPx + ch.position.x
                                val curY = bottomRight.y - halfHandleTouchPx + ch.position.y
                                val curDist = hypot(
                                    (curX - cx).toDouble(),
                                    (curY - cy).toDouble()
                                ).toFloat().coerceAtLeast(12f)
                                latestOnScaleRatio?.invoke((curDist / startDist).coerceIn(0.25f, 4.0f))
                            }
                            latestOnScaleEnd?.invoke()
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
                        tint = Color.Black,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}
