package com.kimo.features.studio

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.kimo.core.color.FloatingScopeMode
import com.kimo.core.color.VideoScopeTelemetry
import com.kimo.core.color.VideoScopesEngine
import com.kimo.core.model.ColorGradeSpec
import com.kimo.core.ui.icons.AppIcons
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

/**
 * Floating, draggable, pinch-resizable Live Video Scopes PiP HUD overlaid on the preview canvas.
 * - Drag anywhere inside the preview container to reposition
 * - Pinch with two fingers to resize smoothly (168dp..290dp)
 * - Tap the scope body to cycle modes: Waveform → RGB Parade → Vectorscope → All-in-One
 * - Evaluates actual preview pixels off-thread through the active ColorGradeSpec + 8-Band HSL
 */
@Composable
fun StudioFloatingScopesOverlay(
    colorGrade: ColorGradeSpec,
    frameSamplePath: String?,
    scopeMode: FloatingScopeMode,
    hapticsEnabled: Boolean,
    containerWidthPx: Float,
    containerHeightPx: Float,
    onCycleScopeMode: (FloatingScopeMode) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val density = LocalDensity.current

    var widthDp by remember { mutableFloatStateOf(196f) }
    val heightDp = (widthDp * 0.62f).coerceIn(106f, 184f)
    val boxWPx = with(density) { widthDp.dp.toPx() }
    val boxHPx = with(density) { heightDp.dp.toPx() }

    var offsetX by remember { mutableFloatStateOf(12f) }
    var offsetY by remember { mutableFloatStateOf(12f) }

    var telemetry by remember {
        mutableStateOf(VideoScopesEngine.analyzeCalibratedColorBars(colorGrade))
    }

    // Off-thread real pixel sampling (<1ms on 64x36 frame) without dropping preview framerate
    LaunchedEffect(frameSamplePath, colorGrade) {
        telemetry = withContext(Dispatchers.Default) {
            val bmp = frameSamplePath
                ?.let { File(it) }
                ?.takeIf { it.exists() && it.length() > 0L }
                ?.let { file ->
                    runCatching {
                        val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                        BitmapFactory.decodeFile(file.absolutePath, opts)
                    }.getOrNull()
                }
            try {
                VideoScopesEngine.analyzeBitmap(bmp, colorGrade)
            } finally {
                bmp?.recycle()
            }
        }
    }

    val clampedX = offsetX.coerceIn(6f, (containerWidthPx - boxWPx - 6f).coerceAtLeast(6f))
    val clampedY = offsetY.coerceIn(6f, (containerHeightPx - boxHPx - 6f).coerceAtLeast(6f))

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = KimoPalette.CameraTrayBackground.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
        shadowElevation = 6.dp,
        modifier = modifier
            .offset { IntOffset(clampedX.roundToInt(), clampedY.roundToInt()) }
            .width(widthDp.dp)
            .height(heightDp.dp)
            .pointerInput(containerWidthPx, containerHeightPx) {
                detectTransformGestures { _, pan, zoom, _ ->
                    if (zoom != 1f) {
                        widthDp = (widthDp * zoom).coerceIn(168f, 290f)
                    }
                    offsetX = (offsetX + pan.x).coerceIn(6f, (containerWidthPx - boxWPx - 6f).coerceAtLeast(6f))
                    offsetY = (offsetY + pan.y).coerceIn(6f, (containerHeightPx - boxHPx - 6f).coerceAtLeast(6f))
                }
            }
            .testTag("studio_floating_scopes_pip")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Compact HUD header: Mode badge + Peak IRE + Clip warning + Close
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(KimoPalette.CameraHudSurface.copy(alpha = 0.40f))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        val entries = FloatingScopeMode.entries
                        onCycleScopeMode(entries[(scopeMode.ordinal + 1) % entries.size])
                    }
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(
                                if (telemetry.clippedHighlightsPct > 3f) KimoPalette.ErrorCoral
                                else KimoPalette.TimelineSlipCyan
                            )
                    )
                    Text(
                        text = scopeMode.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = "${telemetry.peakLumaIre} IRE",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (telemetry.clippedHighlightsPct > 3f) KimoPalette.ErrorCoral else Color.White.copy(alpha = 0.68f)
                    )
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clickable {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onDismiss()
                        }
                        .testTag("floating_scopes_close_btn")
                ) {
                    Icon(
                        imageVector = AppIcons.Close,
                        contentDescription = "Close live scopes",
                        tint = Color.White.copy(alpha = 0.72f),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            // Tap scope canvas to cycle modes seamlessly
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        val entries = FloatingScopeMode.entries
                        onCycleScopeMode(entries[(scopeMode.ordinal + 1) % entries.size])
                    }
                    .padding(5.dp)
                    .testTag("floating_scopes_canvas")
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    when (scopeMode) {
                        FloatingScopeMode.WAVEFORM -> drawLumaWaveform(telemetry, 0f, 0f, size.width, size.height)
                        FloatingScopeMode.RGB_PARADE -> drawRgbParade(telemetry, 0f, 0f, size.width, size.height)
                        FloatingScopeMode.VECTORSCOPE -> drawVectorscope(telemetry, 0f, 0f, size.width, size.height)
                        FloatingScopeMode.ALL_IN_ONE -> {
                            val gap = 4.dp.toPx()
                            val thirdW = ((size.width - gap * 2f) / 3f).coerceAtLeast(16f)
                            drawLumaWaveform(telemetry, 0f, 0f, thirdW, size.height)
                            drawRgbParade(telemetry, thirdW + gap, 0f, thirdW, size.height)
                            drawVectorscope(telemetry, (thirdW + gap) * 2f, 0f, thirdW, size.height)
                        }
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawIreGraticule(left: Float, top: Float, width: Float, height: Float) {
    for (step in 0..4) {
        val y = top + height * (step / 4f)
        drawLine(
            color = Color.White.copy(alpha = if (step == 0 || step == 4) 0.16f else 0.08f),
            start = Offset(left, y),
            end = Offset(left + width, y),
            strokeWidth = 0.8f
        )
    }
}

private fun DrawScope.drawLumaWaveform(
    t: VideoScopeTelemetry,
    left: Float,
    top: Float,
    width: Float,
    height: Float
) {
    drawIreGraticule(left, top, width, height)
    val cellW = (width / t.waveformCols.coerceAtLeast(1)).coerceAtLeast(1f)
    val cellH = (height / t.verticalBins.coerceAtLeast(1)).coerceAtLeast(1f)
    for (c in 0 until t.waveformCols) {
        val x = left + c * cellW
        val base = c * t.verticalBins
        for (b in 0 until t.verticalBins) {
            val intensity = t.lumaGrid[base + b]
            if (intensity > 0.04f) {
                val y = top + height - (b + 1) * cellH
                val tint = if (b == t.verticalBins - 1 && intensity > 0.35f) {
                    KimoPalette.ErrorCoral
                } else {
                    KimoPalette.TimelineSlipCyan
                }
                drawRect(
                    color = tint.copy(alpha = (0.18f + intensity * 0.82f).coerceIn(0f, 1f)),
                    topLeft = Offset(x, y),
                    size = Size(cellW + 0.4f, cellH + 0.4f)
                )
            }
        }
    }
}

private fun DrawScope.drawRgbParade(
    t: VideoScopeTelemetry,
    left: Float,
    top: Float,
    width: Float,
    height: Float
) {
    drawIreGraticule(left, top, width, height)
    val channelW = (width / 3f).coerceAtLeast(4f)
    val grids = arrayOf(t.redGrid, t.greenGrid, t.blueGrid)
    val colors = arrayOf(Color(0xFFFF5252), Color(0xFF4ADE80), Color(0xFF60A5FA))
    val cellW = ((channelW - 2f) / t.paradeCols.coerceAtLeast(1)).coerceAtLeast(1f)
    val cellH = (height / t.verticalBins.coerceAtLeast(1)).coerceAtLeast(1f)

    for (ch in 0..2) {
        val startX = left + ch * channelW + 1f
        val grid = grids[ch]
        val col = colors[ch]
        for (c in 0 until t.paradeCols) {
            val x = startX + c * cellW
            val base = c * t.verticalBins
            for (b in 0 until t.verticalBins) {
                val intensity = grid[base + b]
                if (intensity > 0.05f) {
                    val y = top + height - (b + 1) * cellH
                    drawRect(
                        color = col.copy(alpha = (0.16f + intensity * 0.84f).coerceIn(0f, 1f)),
                        topLeft = Offset(x, y),
                        size = Size(cellW + 0.3f, cellH + 0.3f)
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawVectorscope(
    t: VideoScopeTelemetry,
    left: Float,
    top: Float,
    width: Float,
    height: Float
) {
    val cx = left + width * 0.5f
    val cy = top + height * 0.5f
    val radius = (minOf(width, height) * 0.46f).coerceAtLeast(12f)
    drawCircle(Color.White.copy(alpha = 0.22f), radius, Offset(cx, cy), style = Stroke(1f))
    drawCircle(Color.White.copy(alpha = 0.10f), radius * 0.5f, Offset(cx, cy), style = Stroke(0.8f))
    drawLine(Color.White.copy(alpha = 0.10f), Offset(cx - radius, cy), Offset(cx + radius, cy), 0.7f)
    drawLine(Color.White.copy(alpha = 0.10f), Offset(cx, cy - radius), Offset(cx, cy + radius), 0.7f)
    // Rec.709 Skin-Tone I-line (~123 deg)
    drawLine(
        color = KimoPalette.TimelineMarkerGold.copy(alpha = 0.45f),
        start = Offset(cx, cy),
        end = Offset(cx - radius * 0.54f, cy - radius * 0.84f),
        strokeWidth = 1.1f
    )
    val dotR = (radius * 0.045f).coerceIn(1.3f, 2.6f)
    t.vectorDots.forEach { dot ->
        val px = (cx + dot.cb * radius * 1.9f).coerceIn(cx - radius, cx + radius)
        val py = (cy - dot.cr * radius * 1.9f).coerceIn(cy - radius, cy + radius)
        drawCircle(
            color = Color(dot.argb).copy(alpha = 0.78f),
            radius = dotR,
            center = Offset(px, py)
        )
    }
}
