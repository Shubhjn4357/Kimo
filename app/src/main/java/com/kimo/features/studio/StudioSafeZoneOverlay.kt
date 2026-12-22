package com.kimo.features.studio

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

/**
 * Translucent Reels / YouTube Shorts / TikTok safe-zone overlay drawn right on top of the
 * preview canvas so creators can position Depth Text, stickers, and captions accurately while editing.
 * Non-interactive (passes all touches through to canvas handles).
 */
@Composable
fun StudioSafeZoneOverlay(
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .fillMaxSize()
            .testTag("studio_live_safe_zone_overlay")
    ) {
        val w = size.width
        val h = size.height
        val maskColor = Color(0x52E11D48) // Soft translucent rose tint over risky UI zones
        val safeStrokeColor = Color.White.copy(alpha = 0.72f)
        val dash = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f)

        // Risky zones modeled for 9:16 Reels / Shorts / TikTok UI overlays
        val topUnsafeH = h * 0.12f
        val bottomUnsafeH = h * 0.21f
        val rightRailW = w * 0.15f

        // Top header / camera bar zone
        drawRect(
            color = maskColor,
            topLeft = Offset.Zero,
            size = Size(w, topUnsafeH)
        )
        // Bottom caption / username / audio bar zone
        drawRect(
            color = maskColor,
            topLeft = Offset(0f, h - bottomUnsafeH),
            size = Size(w, bottomUnsafeH)
        )
        // Right action rail (like / comment / share icons)
        drawRect(
            color = maskColor.copy(alpha = 0.24f),
            topLeft = Offset(w - rightRailW, topUnsafeH),
            size = Size(rightRailW, (h - topUnsafeH - bottomUnsafeH).coerceAtLeast(0f))
        )

        // Safe frame dashed border
        val safeLeft = w * 0.04f
        val safeTop = topUnsafeH
        val safeW = (w - rightRailW - safeLeft).coerceAtLeast(1f)
        val safeH = (h - topUnsafeH - bottomUnsafeH).coerceAtLeast(1f)
        drawRoundRect(
            color = safeStrokeColor,
            topLeft = Offset(safeLeft, safeTop),
            size = Size(safeW, safeH),
            cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx()),
            style = Stroke(width = 1.25.dp.toPx(), pathEffect = dash)
        )

        // Placeholder circles along right action rail (Like, Comment, Share, More)
        val iconRadius = (rightRailW * 0.24f).coerceIn(6.dp.toPx(), 16.dp.toPx())
        val railCenterX = w - rightRailW * 0.5f
        for (i in 0 until 4) {
            val cy = h - bottomUnsafeH - (i * iconRadius * 3.1f) - iconRadius * 2f
            if (cy > topUnsafeH + iconRadius * 2f) {
                drawCircle(
                    color = Color.White.copy(alpha = 0.36f),
                    radius = iconRadius,
                    center = Offset(railCenterX, cy),
                    style = Stroke(width = 1.2.dp.toPx())
                )
            }
        }

        // Subtle center vertical crosshair for talking-head eye framing
        drawLine(
            color = Color.White.copy(alpha = 0.22f),
            start = Offset(w * 0.5f, safeTop),
            end = Offset(w * 0.5f, safeTop + safeH),
            strokeWidth = 0.8.dp.toPx(),
            pathEffect = dash
        )
    }
}
