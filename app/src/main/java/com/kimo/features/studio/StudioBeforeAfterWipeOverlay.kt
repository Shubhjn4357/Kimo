package com.kimo.features.studio

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.design.tokens.KimoHaptics
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Interactive Before / After vertical split-wipe divider over the live preview canvas.
 * Left side shows the ungraded raw frame (captured from the un-filtered TextureView buffer
 * or still image model); right side exposes the live GPU-graded/lens-fixed composition underneath.
 */
@Composable
fun StudioBeforeAfterWipeOverlay(
    wipeFraction: Float,
    rawBitmap: Bitmap?,
    rawImageModel: Any?,
    contentScale: ContentScale = ContentScale.Fit,
    hapticsEnabled: Boolean,
    onWipeFractionChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val clamped = wipeFraction.coerceIn(0.08f, 0.92f)
    var crossedCenter by remember { mutableStateOf(false) }

    val leftClipShape = remember(clamped) {
        object : Shape {
            override fun createOutline(
                size: Size,
                layoutDirection: LayoutDirection,
                density: Density
            ): Outline = Outline.Rectangle(
                androidx.compose.ui.geometry.Rect(
                    left = 0f,
                    top = 0f,
                    right = (size.width * clamped).coerceIn(0f, size.width),
                    bottom = size.height
                )
            )
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .testTag("studio_before_after_wipe_overlay")
    ) {
        val widthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val dividerXPx = widthPx * clamped
        val handleHalfPx = with(density) { 24.dp.toPx() }

        // Left clipped ORIGINAL ungraded frame
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(leftClipShape)
                .background(Color.Black.copy(alpha = if (rawBitmap == null && rawImageModel == null) 0.12f else 1f)),
            contentAlignment = Alignment.Center
        ) {
            when {
                rawBitmap != null && !rawBitmap.isRecycled -> {
                    Image(
                        bitmap = rawBitmap.asImageBitmap(),
                        contentDescription = "Original ungraded frame",
                        contentScale = contentScale,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                rawImageModel != null -> {
                    StudioPreviewModelImage(
                        model = rawImageModel,
                        contentDescription = "Original ungraded frame",
                        contentScale = contentScale,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        // Top-left & top-right comparison pills
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 12.dp, start = 12.dp, end = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color(0xCC111318),
                border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.28f))
            ) {
                Text(
                    text = "ORIGINAL",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                )
            }
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.90f),
                border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.45f))
            ) {
                Text(
                    text = "GRADED",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                )
            }
        }

        // Crisp vertical divider line
        Box(
            modifier = Modifier
                .offset { IntOffset(x = (dividerXPx - with(density) { 1.dp.toPx() }).roundToInt(), y = 0) }
                .fillMaxHeight()
                .width(2.dp)
                .background(Color.White.copy(alpha = 0.92f))
        )

        // Draggable 48.dp touch target handle centered on the divider
        Box(
            modifier = Modifier
                .offset { IntOffset(x = (dividerXPx - handleHalfPx).roundToInt(), y = 0) }
                .fillMaxHeight()
                .width(48.dp)
                .pointerInput(widthPx, hapticsEnabled) {
                    detectHorizontalDragGestures(
                        onDragStart = { crossedCenter = abs(clamped - 0.5f) < 0.03f },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            val next = (clamped + (dragAmount / widthPx)).coerceIn(0.08f, 0.92f)
                            val nearCenter = abs(next - 0.5f) < 0.025f
                            if (nearCenter && !crossedCenter) {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                            }
                            crossedCenter = nearCenter
                            onWipeFractionChange(next)
                        }
                    )
                }
                .testTag("studio_before_after_wipe_handle"),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                border = BorderStroke(1.5.dp, Color.White),
                shadowElevation = 6.dp,
                modifier = Modifier.size(32.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = EditorIcons.Compare,
                        contentDescription = "Drag to compare original and graded",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}
