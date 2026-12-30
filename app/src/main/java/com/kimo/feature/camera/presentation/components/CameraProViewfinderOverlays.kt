package com.kimo.feature.camera.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.camera.view.PreviewView
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.AudioIcons
import com.kimo.core.ui.icons.CameraIcons
import com.kimo.feature.camera.domain.model.CinemaFrameGuide
import com.kimo.feature.camera.domain.model.DualCameraMode
import kotlin.math.roundToInt

/**
 * Computes normalized 32-bin Rec.709 luminance histogram [0f..1f] from ARGB_8888 pixel array.
 * Used as a seamless CPU fallback when GL SurfaceProcessor readback is inactive (e.g. OEM HDR extensions or emulators).
 */
fun computeBitmapLuminanceHistogramBins(
    pixels: IntArray,
    binCount: Int = 32
): List<Float> {
    if (pixels.isEmpty() || binCount <= 1) return List(binCount.coerceAtLeast(1)) { 0f }
    val counts = IntArray(binCount)
    val lastBin = binCount - 1
    for (pixel in pixels) {
        val r = (pixel ushr 16) and 0xFF
        val g = (pixel ushr 8) and 0xFF
        val b = pixel and 0xFF
        val luma = (0.2126f * r + 0.7152f * g + 0.0722f * b) / 255f
        val bin = (luma * lastBin).roundToInt().coerceIn(0, lastBin)
        counts[bin]++
    }
    val maxCount = counts.maxOrNull()?.coerceAtLeast(1) ?: 1
    return counts.map { (it.toFloat() / maxCount.toFloat()).coerceIn(0f, 1f) }
}

/**
 * Frosted-glass real-time 32-bin Rec.709 Luminance Exposure Histogram for Pro Mode.
 * Displays shadows -> midtones -> highlights curve immediately when enabled plus highlight-clipping indicator.
 */
@Composable
fun LiveExposureHistogramOverlay(
    bins: List<Float>,
    modifier: Modifier = Modifier
) {
    val isHighlightClipping = (bins.lastOrNull() ?: 0f) > 0.82f
    val frostedSheen = Brush.verticalGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.22f),
            Color.White.copy(alpha = 0.09f),
            Color.White.copy(alpha = 0.14f)
        )
    )
    val borderBrush = if (isHighlightClipping) {
        Brush.verticalGradient(
            colors = listOf(Color(0xFFFF5252).copy(alpha = 0.88f), Color(0xFFFF5252).copy(alpha = 0.36f))
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(Color.White.copy(alpha = 0.52f), Color.White.copy(alpha = 0.14f))
        )
    }
    Box(
        modifier = modifier
            .width(124.dp)
            .height(50.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color.Black.copy(alpha = 0.26f))
            .background(frostedSheen)
            .border(
                width = 0.9.dp,
                brush = borderBrush,
                shape = RoundedCornerShape(12.dp)
            )
            .padding(horizontal = 7.dp, vertical = 5.dp)
            .testTag("live_exposure_histogram")
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            // Subtle quarter-stop vertical guide ticks
            for (q in 1..3) {
                val x = w * (q / 4f)
                drawLine(
                    color = Color.White.copy(alpha = 0.16f),
                    start = Offset(x, 0f),
                    end = Offset(x, h),
                    strokeWidth = 1f
                )
            }
            if (bins.size >= 2) {
                val path = Path().apply {
                    moveTo(0f, h)
                    val stepX = w / (bins.size - 1).toFloat()
                    bins.forEachIndexed { idx, v ->
                        val x = idx * stepX
                        val y = h - (v.coerceIn(0f, 1f) * h * 0.90f)
                        lineTo(x, y)
                    }
                    lineTo(w, h)
                    close()
                }
                drawPath(
                    path = path,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.72f),
                            Color.White.copy(alpha = 0.16f)
                        )
                    )
                )
                val strokePath = Path().apply {
                    val stepX = w / (bins.size - 1).toFloat()
                    bins.forEachIndexed { idx, v ->
                        val x = idx * stepX
                        val y = h - (v.coerceIn(0f, 1f) * h * 0.90f)
                        if (idx == 0) moveTo(x, y) else lineTo(x, y)
                    }
                }
                drawPath(
                    path = strokePath,
                    color = Color.White.copy(alpha = 0.94f),
                    style = Stroke(width = 1.4f)
                )
            } else {
                drawLine(
                    color = Color.White.copy(alpha = 0.36f),
                    start = Offset(0f, h * 0.86f),
                    end = Offset(w, h * 0.86f),
                    strokeWidth = 1.2f
                )
            }
        }
        Text(
            text = "LUMA",
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 7.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.6.sp
            ),
            color = Color.White.copy(alpha = 0.66f),
            modifier = Modifier.align(Alignment.TopStart)
        )
        if (isHighlightClipping) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFFF5252))
            )
        }
    }
}

/**
 * Compact ghost-styled Cinema False Color IRE scale legend shown alongside the live IRE viewfinder pass:
 * Purple (0-3%), Blue (3-10%), Cyan (10-20%), Green (45% mid-grey), Pink (60% skin), Amber (85%), Red (95%+ clip).
 */
@Composable
fun FalseColorIreLegendOverlay(
    modifier: Modifier = Modifier
) {
    val bands = listOf(
        Color(0xFFF52424) to "95",
        Color(0xFFFAC724) to "85",
        Color(0xFFF585AD) to "60",
        Color(0xFF24D157) to "45",
        Color(0xFF10B8DB) to "15",
        Color(0xFF143DDB) to "8",
        Color(0xFF6B14A8) to "0"
    )
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color.Black.copy(alpha = 0.28f))
            .border(0.8.dp, Color.White.copy(alpha = 0.26f), RoundedCornerShape(10.dp))
            .padding(horizontal = 5.dp, vertical = 6.dp)
            .testTag("false_color_ire_legend")
    ) {
        Text(
            text = "IRE",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, fontWeight = FontWeight.Bold),
            color = Color.White.copy(alpha = 0.85f)
        )
        bands.forEach { (swatch, ire) ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 8.dp, height = 6.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(swatch)
                )
                Text(
                    text = ire,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, fontWeight = FontWeight.SemiBold),
                    color = Color.White.copy(alpha = 0.82f)
                )
            }
        }
    }
}

/**
 * Lightweight, non-blocking Cinema Frame Guides (`2.39:1` CinemaScope, `1.85:1` Flat, and `9:16 Safe Zone`).
 */
@Composable
fun CinemaFrameGuidesOverlay(
    guide: CinemaFrameGuide,
    modifier: Modifier = Modifier
) {
    if (guide == CinemaFrameGuide.OFF) return
    Canvas(
        modifier = modifier
            .fillMaxSize()
            .testTag("cinema_frame_guides_overlay")
    ) {
        val w = size.width
        val h = size.height
        if (guide.isSocialSafeZone) {
            // 9:16 Reels / TikTok / Shorts safe-zone boundaries (top 14%, bottom 22%, right 16%)
            val topY = h * 0.14f
            val bottomY = h * 0.78f
            val rightX = w * 0.84f
            val leftX = w * 0.04f
            val dash = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f)
            drawRect(
                color = Color.Black.copy(alpha = 0.22f),
                topLeft = Offset(0f, 0f),
                size = Size(w, topY)
            )
            drawRect(
                color = Color.Black.copy(alpha = 0.26f),
                topLeft = Offset(0f, bottomY),
                size = Size(w, h - bottomY)
            )
            drawRect(
                color = Color.White.copy(alpha = 0.65f),
                topLeft = Offset(leftX, topY),
                size = Size(rightX - leftX, bottomY - topY),
                style = Stroke(width = 1.6f, pathEffect = dash)
            )
        } else {
            val targetAspect = guide.targetAspectRatio ?: return@Canvas
            val viewAspect = w / h.coerceAtLeast(1f)
            if (targetAspect > viewAspect) {
                val frameH = w / targetAspect
                val barH = ((h - frameH) / 2f).coerceAtLeast(0f)
                drawRect(Color.Black.copy(alpha = 0.48f), Offset(0f, 0f), Size(w, barH))
                drawRect(Color.Black.copy(alpha = 0.48f), Offset(0f, h - barH), Size(w, barH))
                drawLine(Color.White.copy(alpha = 0.55f), Offset(0f, barH), Offset(w, barH), strokeWidth = 1.4f)
                drawLine(Color.White.copy(alpha = 0.55f), Offset(0f, h - barH), Offset(w, h - barH), strokeWidth = 1.4f)
            } else {
                val frameW = h * targetAspect
                val barW = ((w - frameW) / 2f).coerceAtLeast(0f)
                drawRect(Color.Black.copy(alpha = 0.48f), Offset(0f, 0f), Size(barW, h))
                drawRect(Color.Black.copy(alpha = 0.48f), Offset(w - barW, 0f), Size(barW, h))
                drawLine(Color.White.copy(alpha = 0.55f), Offset(barW, 0f), Offset(barW, h), strokeWidth = 1.4f)
                drawLine(Color.White.copy(alpha = 0.55f), Offset(w - barW, 0f), Offset(w - barW, h), strokeWidth = 1.4f)
            }
        }
    }
}

/**
 * Real-time vertical studio Audio Level Meter (`-60..0 dBFS`) positioned along the top-right edge
 * with bottom-to-top green/amber/red fill, horizontal peak-hold tick, clipping alert border,
 * and tap-to-toggle Voice Isolation badge.
 */
@Composable
fun LiveAudioLevelMeterOverlay(
    levelDb: Float,
    peakHoldDb: Float,
    isClipping: Boolean,
    voiceIsolationEnabled: Boolean,
    onToggleVoiceIsolation: () -> Unit,
    modifier: Modifier = Modifier
) {
    val normLevel = ((levelDb.coerceIn(-60f, 0f) + 60f) / 60f).coerceIn(0f, 1f)
    val normPeak = ((peakHoldDb.coerceIn(-60f, 0f) + 60f) / 60f).coerceIn(0f, 1f)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
        modifier = modifier
            .width(34.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color.Black.copy(alpha = 0.34f))
            .border(
                width = 0.85.dp,
                color = if (isClipping) Color(0xFFFF5252).copy(alpha = 0.88f) else Color.White.copy(alpha = 0.28f),
                shape = RoundedCornerShape(14.dp)
            )
            .clickable(onClick = onToggleVoiceIsolation)
            .padding(horizontal = 5.dp, vertical = 7.dp)
            .testTag("live_audio_level_meter")
    ) {
        Icon(
            imageVector = AudioIcons.Microphone,
            contentDescription = if (voiceIsolationEnabled) "Voice Isolation Active" else "Live Vertical Microphone Meter",
            tint = if (voiceIsolationEnabled) Color(0xFF00E5FF) else Color.White.copy(alpha = 0.90f),
            modifier = Modifier.size(13.dp)
        )
        Box(
            modifier = Modifier
                .width(8.dp)
                .height(74.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(Color.White.copy(alpha = 0.16f))
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val fillH = size.height * normLevel
                if (fillH > 0.5f) {
                    drawRect(
                        brush = Brush.verticalGradient(
                            0.0f to Color(0xFFEF4444),
                            0.28f to Color(0xFFFACC15),
                            1.0f to Color(0xFF22C55E)
                        ),
                        topLeft = Offset(0f, size.height - fillH),
                        size = Size(size.width, fillH)
                    )
                }
                // Subtle segmented tick marks
                for (seg in 1..5) {
                    val segY = size.height * (seg / 6f)
                    drawLine(
                        color = Color.Black.copy(alpha = 0.35f),
                        start = Offset(0f, segY),
                        end = Offset(size.width, segY),
                        strokeWidth = 1f
                    )
                }
                val peakY = (size.height * (1f - normPeak)).coerceIn(1f, size.height - 1f)
                drawLine(
                    color = if (isClipping) Color(0xFFFF5252) else Color.White,
                    start = Offset(0f, peakY),
                    end = Offset(size.width, peakY),
                    strokeWidth = 2.2f
                )
            }
        }
        Text(
            text = if (voiceIsolationEnabled) "ISO" else "${levelDb.roundToInt()}",
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 8.5.sp,
                fontWeight = FontWeight.Bold
            ),
            color = when {
                isClipping -> Color(0xFFFF5252)
                voiceIsolationEnabled -> Color(0xFF00E5FF)
                else -> Color.White.copy(alpha = 0.88f)
            },
            maxLines = 1
        )
    }
}

/**
 * Dual-Camera Director Mode secondary stream container (PiP floating card or 50/50 Split-Screen)
 * with clean ghost Swap and Close controls.
 */
@Composable
fun DualCameraSecondaryOverlay(
    mode: DualCameraMode,
    swapped: Boolean,
    onSecondaryPreviewReady: (PreviewView) -> Unit,
    onSwapCameras: () -> Unit,
    onCloseDualMode: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (mode == DualCameraMode.OFF) return
    val isSplit = mode == DualCameraMode.SPLIT

    Box(
        modifier = modifier
            .then(
                if (isSplit) {
                    Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(0.5f)
                } else {
                    Modifier
                        .padding(top = 92.dp, end = 14.dp)
                        .width(116.dp)
                        .height(164.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .border(1.dp, Color.White.copy(alpha = 0.42f), RoundedCornerShape(16.dp))
                }
            )
            .background(Color.Black.copy(alpha = 0.45f))
            .testTag("dual_camera_secondary_view")
    ) {
        AndroidView(
            factory = { ctx ->
                PreviewView(ctx).apply {
                    implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                    onSecondaryPreviewReady(this)
                }
            },
            modifier = Modifier.fillMaxSize()
        )
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clickable(onClick = onSwapCameras)
                    .testTag("dual_cam_swap_button")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.36f))
                        .border(0.8.dp, Color.White.copy(alpha = 0.34f), CircleShape)
                ) {
                    Icon(
                        imageVector = CameraIcons.FlipCamera,
                        contentDescription = "Swap dual cameras",
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clickable(onClick = onCloseDualMode)
                    .testTag("dual_cam_close_button")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.36f))
                        .border(0.8.dp, Color.White.copy(alpha = 0.34f), CircleShape)
                ) {
                    Icon(
                        imageVector = AppIcons.Close,
                        contentDescription = "Exit Dual-Camera Mode",
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
        Text(
            text = if (swapped) "REAR" else "FRONT",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
            color = Color.White.copy(alpha = 0.88f),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(6.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color.Black.copy(alpha = 0.35f))
                .padding(horizontal = 5.dp, vertical = 2.dp)
        )
    }
}

/**
 * Interactive Before/After Split-Screen Look Divider (RAW left vs GRADED right).
 * Draggable horizontally across the live viewfinder to inspect color grading, LUTs, and Cine Mist in real time.
 */
@Composable
fun SplitScreenDividerOverlay(
    position: Float,
    onPositionChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val clamped = position.coerceIn(0.08f, 0.92f)
    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(clamped) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    val width = size.width.toFloat().coerceAtLeast(1f)
                    onPositionChange((change.position.x / width).coerceIn(0.08f, 0.92f))
                }
            }
            .testTag("camera_split_screen_overlay")
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val x = size.width * clamped
            drawLine(
                color = Color.White.copy(alpha = 0.92f),
                start = Offset(x, 0f),
                end = Offset(x, size.height),
                strokeWidth = 1.5.dp.toPx()
            )
            // Center drag handle ring
            val cy = size.height * 0.48f
            val r = 13.dp.toPx()
            drawCircle(
                color = Color.Black.copy(alpha = 0.42f),
                radius = r,
                center = Offset(x, cy)
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.92f),
                radius = r,
                center = Offset(x, cy),
                style = Stroke(width = 1.4.dp.toPx())
            )
            // Left / right chevrons inside handle
            val arrowDx = 5.dp.toPx()
            val arrowDy = 3.5.dp.toPx()
            drawLine(Color.White, Offset(x - arrowDx, cy), Offset(x - arrowDx + 2.5.dp.toPx(), cy - arrowDy), 1.4.dp.toPx())
            drawLine(Color.White, Offset(x - arrowDx, cy), Offset(x - arrowDx + 2.5.dp.toPx(), cy + arrowDy), 1.4.dp.toPx())
            drawLine(Color.White, Offset(x + arrowDx, cy), Offset(x + arrowDx - 2.5.dp.toPx(), cy - arrowDy), 1.4.dp.toPx())
            drawLine(Color.White, Offset(x + arrowDx, cy), Offset(x + arrowDx - 2.5.dp.toPx(), cy + arrowDy), 1.4.dp.toPx())
        }

        // Minimal RAW / LOOK corner captions
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(top = 64.dp, start = 18.dp, end = 18.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "RAW",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.2.sp
                ),
                color = Color.White.copy(alpha = 0.85f),
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.36f))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )
            Text(
                text = "LOOK",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.2.sp
                ),
                color = Color(0xFFFFD54F),
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.36f))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
    }
}
