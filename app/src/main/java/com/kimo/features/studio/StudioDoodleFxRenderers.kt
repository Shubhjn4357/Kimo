package com.kimo.features.studio

import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import android.graphics.Shader
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import com.kimo.core.model.DoodleAnimationType
import com.kimo.core.model.DoodlePoint
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Dual-parity procedural stroke FX renderers for all extended [DoodleAnimationType] modes.
 * Drives both live Jetpack Compose preview tiles/canvas AND exact Android Canvas MP4 export.
 */
internal object StudioDoodleFxRenderers {

    private fun scalePt(
        pt: DoodlePoint,
        cx: Float,
        cy: Float,
        width: Float,
        height: Float,
        scale: Float
    ): Offset {
        val px = pt.x * width
        val py = pt.y * height
        if (abs(scale - 1f) < 0.001f) return Offset(px, py)
        return Offset(
            x = cx + (px - cx) * scale,
            y = cy + (py - cy) * scale
        )
    }

    private fun buildJitterOffsets(
        points: List<DoodlePoint>,
        cx: Float,
        cy: Float,
        width: Float,
        height: Float,
        scaleFactor: Float,
        strokePx: Float,
        phase: Float,
        strokeIdx: Int,
        ampMult: Float = 1.45f
    ): List<Offset> {
        val tick = (phase * 15f).toInt()
        val jitterAmp = (strokePx * ampMult).coerceIn(3f, width * 0.048f)
        val out = ArrayList<Offset>(points.size)
        for (i in points.indices) {
            val pt = scalePt(points[i], cx, cy, width, height, scaleFactor)
            if (i == 0 || i == points.lastIndex) {
                out.add(pt)
            } else {
                val n = sin((i * 19.31f + tick * 47.13f + strokeIdx * 11.7f).toDouble()).toFloat()
                val m = cos((i * 23.71f + tick * 31.19f + strokeIdx * 5.3f).toDouble()).toFloat()
                out.add(Offset(pt.x + n * jitterAmp, pt.y + m * jitterAmp * 0.85f))
            }
        }
        return out
    }

    /**
     * Dispatches any procedural FX mode to Compose [DrawScope]. Returns `true` if handled.
     */
    fun DrawScope.renderFxCompose(
        animation: DoodleAnimationType,
        path: Path,
        sliced: List<DoodlePoint>,
        centerX: Float,
        centerY: Float,
        scaleFactor: Float,
        strokePx: Float,
        glowPulse: Float,
        phase: Float,
        strokeIdx: Int,
        baseColor: Color,
        effectiveAlpha: Float
    ): Boolean {
        return when (animation) {
            DoodleAnimationType.LIGHTNING,
            DoodleAnimationType.ELECTRIC_ARC -> {
                val isArc = animation == DoodleAnimationType.ELECTRIC_ARC
                val outerCol = if (isArc) Color(0xFF8B5CF6) else Color(0xFF38BDF8)
                val midCol = if (isArc) Color(0xFF67E8F9) else Color(0xFFBAE6FD)
                val boltPts = buildJitterOffsets(sliced, centerX, centerY, size.width, size.height, scaleFactor, strokePx, phase, strokeIdx, if (isArc) 1.7f else 1.45f)
                if (boltPts.size >= 2) {
                    val boltPath = Path().apply {
                        moveTo(boltPts.first().x, boltPts.first().y)
                        for (i in 1 until boltPts.size) lineTo(boltPts[i].x, boltPts[i].y)
                    }
                    val tick = (phase * 15f).toInt()
                    drawPath(boltPath, outerCol.copy(alpha = (0.34f * glowPulse).coerceIn(0.14f, 0.6f)), style = Stroke(width = strokePx * 3.1f, cap = StrokeCap.Round, join = StrokeJoin.Miter))
                    drawPath(boltPath, midCol.copy(alpha = 0.82f), style = Stroke(width = strokePx * 1.45f, cap = StrokeCap.Round, join = StrokeJoin.Miter))
                    drawPath(boltPath, Color.White, style = Stroke(width = (strokePx * 0.58f).coerceAtLeast(1.8f), cap = StrokeCap.Round, join = StrokeJoin.Miter))
                    val forkStep = max(1, boltPts.size / 3)
                    for (i in forkStep until boltPts.lastIndex step forkStep) {
                        val anchor = boltPts[i]
                        val dirX = cos((i * 37f + tick * 19f).toDouble()).toFloat() * strokePx * 2.6f
                        val dirY = sin((i * 53f + tick * 23f).toDouble()).toFloat() * strokePx * 2.6f
                        val mid = Offset(anchor.x + dirX * 0.55f + strokePx * 0.5f, anchor.y + dirY * 0.55f - strokePx * 0.4f)
                        val tip = Offset(anchor.x + dirX, anchor.y + dirY)
                        drawLine(outerCol.copy(alpha = 0.65f), anchor, mid, strokeWidth = strokePx * 0.72f, cap = StrokeCap.Round)
                        drawLine(Color.White.copy(alpha = 0.9f), anchor, mid, strokeWidth = (strokePx * 0.34f).coerceAtLeast(1.2f), cap = StrokeCap.Round)
                        drawLine(midCol.copy(alpha = 0.72f), mid, tip, strokeWidth = (strokePx * 0.28f).coerceAtLeast(1f), cap = StrokeCap.Round)
                    }
                }
                true
            }

            DoodleAnimationType.XFIRE,
            DoodleAnimationType.MAGMA_CORE,
            DoodleAnimationType.SOLAR_FLARE,
            DoodleAnimationType.BLUE_FLAME,
            DoodleAnimationType.SPARK_SHOWER -> {
                val (outerCol, midCol, coreCol, riseSign) = when (animation) {
                    DoodleAnimationType.BLUE_FLAME -> QuadColor(Color(0xFF1D4ED8), Color(0xFF38BDF8), Color(0xFFE0F2FE), -1f)
                    DoodleAnimationType.MAGMA_CORE -> QuadColor(Color(0xFF991B1B), Color(0xFFEA580C), Color(0xFFFDE047), -0.6f)
                    DoodleAnimationType.SOLAR_FLARE -> QuadColor(Color(0xFFD97706), Color(0xFFFACC15), Color(0xFFFFFFFF), -1f)
                    DoodleAnimationType.SPARK_SHOWER -> QuadColor(Color(0xFFEA580C), Color(0xFFF59E0B), Color(0xFFFEF3C7), 1f)
                    else -> QuadColor(Color(0xFFEF4444), Color(0xFFF97316), Color(0xFFFEF08A), -1f)
                }
                drawPath(path, outerCol.copy(alpha = (0.38f * glowPulse).coerceIn(0.16f, 0.62f)), style = Stroke(width = strokePx * 2.8f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawPath(path, midCol.copy(alpha = 0.9f), style = Stroke(width = strokePx * 1.48f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawPath(path, coreCol, style = Stroke(width = (strokePx * 0.6f).coerceAtLeast(1.6f), cap = StrokeCap.Round, join = StrokeJoin.Round))
                val sampleStep = max(1, sliced.size / 9)
                for (i in sliced.indices step sampleStep) {
                    val basePt = scalePt(sliced[i], centerX, centerY, size.width, size.height, scaleFactor)
                    val cycle = ((phase * 2.1f + i * 0.23f + strokeIdx * 0.37f) % 1f)
                    val wobbleX = sin((phase * 9f + i * 2.1f).toDouble()).toFloat() * strokePx * 0.6f
                    val deltaY = cycle * strokePx * 2.9f * riseSign
                    val rFlame = strokePx * (0.95f - cycle * 0.65f).coerceAtLeast(0.22f)
                    val pos = Offset(basePt.x + wobbleX, basePt.y + deltaY)
                    drawCircle(color = outerCol.copy(alpha = (1f - cycle) * 0.65f), radius = rFlame * 1.32f, center = pos)
                    drawCircle(color = coreCol.copy(alpha = (1f - cycle) * 0.88f), radius = rFlame * 0.68f, center = Offset(pos.x, pos.y - riseSign * rFlame * 0.18f))
                }
                true
            }

            DoodleAnimationType.PLASMA_WAVE,
            DoodleAnimationType.LASER_SCAN,
            DoodleAnimationType.SHOCKWAVE -> {
                when (animation) {
                    DoodleAnimationType.PLASMA_WAVE -> {
                        val plasmaBrush = Brush.linearGradient(
                            colors = listOf(Color(0xFFC026D3), Color(0xFF06B6D4), Color(0xFFEC4899), Color(0xFFC026D3)),
                            start = Offset(((phase * 0.6f) % 1f) * size.width * -0.5f, 0f),
                            end = Offset(size.width * 1.3f, size.height)
                        )
                        drawPath(path, brush = plasmaBrush, alpha = (0.42f * glowPulse).coerceIn(0.18f, 0.68f), style = Stroke(width = strokePx * 3.0f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                        drawPath(path, brush = plasmaBrush, alpha = effectiveAlpha, style = Stroke(width = strokePx * 1.25f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                        drawPath(path, Color.White.copy(alpha = 0.72f), style = Stroke(width = (strokePx * 0.42f).coerceAtLeast(1.4f), cap = StrokeCap.Round))
                    }
                    DoodleAnimationType.LASER_SCAN -> {
                        val laserColor = Color(0xFFFF1744)
                        drawPath(path, laserColor.copy(alpha = 0.34f), style = Stroke(width = strokePx * 2.5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                        drawPath(path, Color(0xFFFF8A80).copy(alpha = 0.92f), style = Stroke(width = strokePx * 0.95f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                        val idx = ((phase * 0.9f % 1f) * (sliced.size - 1)).roundToInt().coerceIn(0, sliced.lastIndex)
                        val tip = scalePt(sliced[idx], centerX, centerY, size.width, size.height, scaleFactor)
                        drawCircle(laserColor.copy(alpha = 0.45f), radius = strokePx * 2.4f, center = tip)
                        drawCircle(Color.White, radius = strokePx * 0.85f, center = tip)
                        drawLine(Color(0xFFFF5252).copy(alpha = 0.55f), Offset(0f, tip.y), Offset(size.width, tip.y), strokeWidth = 1.5f)
                    }
                    else -> {
                        // SHOCKWAVE
                        drawPath(path, Color(0xFF38BDF8).copy(alpha = effectiveAlpha), style = Stroke(width = strokePx * 1.05f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                        val ringCycle = (phase * 1.2f) % 1f
                        val ringRadius = strokePx * (1.5f + ringCycle * 6.5f)
                        val mid = scalePt(sliced[sliced.size / 2], centerX, centerY, size.width, size.height, scaleFactor)
                        drawCircle(
                            color = Color(0xFF38BDF8).copy(alpha = (1f - ringCycle) * 0.75f),
                            radius = ringRadius,
                            center = mid,
                            style = Stroke(width = (strokePx * 0.65f).coerceAtLeast(1.8f))
                        )
                        val secondCycle = ((phase * 1.2f + 0.5f) % 1f)
                        drawCircle(
                            color = Color(0xFFBAE6FD).copy(alpha = (1f - secondCycle) * 0.6f),
                            radius = strokePx * (1.5f + secondCycle * 6.5f),
                            center = mid,
                            style = Stroke(width = (strokePx * 0.45f).coerceAtLeast(1.4f))
                        )
                    }
                }
                true
            }

            DoodleAnimationType.MATRIX,
            DoodleAnimationType.BINARY_STREAM -> {
                val isBinary = animation == DoodleAnimationType.BINARY_STREAM
                val glowCol = if (isBinary) Color(0xFF06B6D4) else Color(0xFF16A34A)
                val coreCol = if (isBinary) Color(0xFF67E8F9) else Color(0xFF4ADE80)
                val headCol = if (isBinary) Color(0xFFE0F2FE) else Color(0xFFBBF7D0)
                drawPath(path, glowCol.copy(alpha = 0.36f), style = Stroke(width = strokePx * 2.2f, cap = StrokeCap.Square, join = StrokeJoin.Miter))
                drawPath(
                    path,
                    coreCol,
                    style = Stroke(
                        width = strokePx * 0.92f,
                        cap = StrokeCap.Butt,
                        join = StrokeJoin.Miter,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(strokePx * 1.1f, strokePx * 0.55f), -phase * strokePx * 14f)
                    )
                )
                val sampleStep = max(1, sliced.size / 10)
                val cell = (strokePx * 0.62f).coerceAtLeast(2.5f)
                for (i in sliced.indices step sampleStep) {
                    val pt = scalePt(sliced[i], centerX, centerY, size.width, size.height, scaleFactor)
                    val streamDrop = ((phase * 1.55f + i * 0.17f + strokeIdx * 0.29f) % 1f) * strokePx * 4.2f
                    for (step in 0..3) {
                        val a = when (step) { 0 -> 0.95f; 1 -> 0.65f; 2 -> 0.38f; else -> 0.18f }
                        val c = if (step == 0) headCol else coreCol
                        val yOff = pt.y + streamDrop - step * cell * 1.45f
                        if (isBinary && (i + step) % 2 == 0) {
                            drawCircle(c.copy(alpha = a), radius = cell * 0.45f, center = Offset(pt.x, yOff + cell * 0.5f))
                        } else {
                            drawRect(c.copy(alpha = a), topLeft = Offset(pt.x - cell * 0.5f, yOff), size = Size(cell, cell))
                        }
                    }
                }
                true
            }

            DoodleAnimationType.CYBER_GLITCH,
            DoodleAnimationType.CRT_SCANLINES,
            DoodleAnimationType.VHS_TRACKING,
            DoodleAnimationType.VAPORWAVE_GRID -> {
                when (animation) {
                    DoodleAnimationType.CRT_SCANLINES -> {
                        val crtColor = Color(0xFF67E8F9)
                        drawPath(path, crtColor.copy(alpha = 0.32f), style = Stroke(width = strokePx * 2.4f, cap = StrokeCap.Square))
                        drawPath(path, crtColor.copy(alpha = 0.95f), style = Stroke(width = strokePx * 0.95f, cap = StrokeCap.Square))
                        val barCount = 4
                        for (b in 0 until barCount) {
                            val y = (((phase * 0.65f + b / barCount.toFloat()) % 1f) * size.height)
                            drawLine(Color.White.copy(alpha = 0.35f), Offset(0f, y), Offset(size.width, y), strokeWidth = 2f)
                        }
                    }
                    DoodleAnimationType.VAPORWAVE_GRID -> {
                        val vapor = Brush.linearGradient(listOf(Color(0xFFFF71CE), Color(0xFF01CDFE), Color(0xFFB967FF)))
                        drawPath(path, brush = vapor, alpha = 0.38f, style = Stroke(width = strokePx * 2.6f, cap = StrokeCap.Round))
                        drawPath(path, brush = vapor, alpha = effectiveAlpha, style = Stroke(width = strokePx * 1.05f, cap = StrokeCap.Round))
                    }
                    else -> {
                        // CYBER_GLITCH & VHS_TRACKING
                        val isVhs = animation == DoodleAnimationType.VHS_TRACKING
                        val gate = abs(sin((phase * if (isVhs) 5.5f else 7.5f).toDouble())).toFloat()
                        val splitDx = strokePx * (0.45f + (if (isVhs) 1.35f else 0.95f) * gate)
                        val dyOffset = if (isVhs && gate > 0.72f) strokePx * 0.8f else 0f
                        val cLeft = if (isVhs) Color(0xFFEF4444) else Color(0xFF22D3EE)
                        val cRight = if (isVhs) Color(0xFF3B82F6) else Color(0xFFFB7185)
                        val pA = Path().apply {
                            val f = scalePt(sliced.first(), centerX, centerY, size.width, size.height, scaleFactor)
                            moveTo(f.x - splitDx, f.y - strokePx * 0.16f + dyOffset)
                            for (i in 1 until sliced.size) {
                                val p = scalePt(sliced[i], centerX, centerY, size.width, size.height, scaleFactor)
                                lineTo(p.x - splitDx, p.y - strokePx * 0.16f + dyOffset)
                            }
                        }
                        val pB = Path().apply {
                            val f = scalePt(sliced.first(), centerX, centerY, size.width, size.height, scaleFactor)
                            moveTo(f.x + splitDx, f.y + strokePx * 0.16f)
                            for (i in 1 until sliced.size) {
                                val p = scalePt(sliced[i], centerX, centerY, size.width, size.height, scaleFactor)
                                lineTo(p.x + splitDx, p.y + strokePx * 0.16f)
                            }
                        }
                        drawPath(pA, cLeft.copy(alpha = effectiveAlpha * 0.85f), style = Stroke(width = strokePx * 1.02f, cap = StrokeCap.Square))
                        drawPath(pB, cRight.copy(alpha = effectiveAlpha * 0.85f), style = Stroke(width = strokePx * 1.02f, cap = StrokeCap.Square))
                        drawPath(path, (if (baseColor == Color.Black) Color.White else baseColor).copy(alpha = effectiveAlpha), style = Stroke(width = strokePx * 0.88f, cap = StrokeCap.Round))
                    }
                }
                true
            }

            DoodleAnimationType.PIXEL_DISINTEGRATE,
            DoodleAnimationType.RADAR_SWEEP,
            DoodleAnimationType.HEX_PULSE,
            DoodleAnimationType.SONAR_PING -> {
                when (animation) {
                    DoodleAnimationType.PIXEL_DISINTEGRATE -> {
                        val pxSize = (strokePx * 0.82f).coerceAtLeast(3f)
                        val sampleStep = max(1, sliced.size / 14)
                        val tint = if (baseColor == Color.Black) Color.White else baseColor
                        for (i in sliced.indices step sampleStep) {
                            val pt = scalePt(sliced[i], centerX, centerY, size.width, size.height, scaleFactor)
                            val drift = ((phase * 1.3f + i * 0.15f) % 1f)
                            val dx = sin((i * 13f).toDouble()).toFloat() * drift * strokePx * 3.2f
                            val dy = -drift * strokePx * 2.8f
                            drawRect(tint.copy(alpha = (1f - drift * 0.85f) * effectiveAlpha), topLeft = Offset(pt.x + dx - pxSize * 0.5f, pt.y + dy - pxSize * 0.5f), size = Size(pxSize, pxSize))
                        }
                    }
                    DoodleAnimationType.RADAR_SWEEP -> {
                        drawPath(path, Color(0xFF10B981).copy(alpha = 0.85f), style = Stroke(width = strokePx * 0.95f, cap = StrokeCap.Round))
                        val mid = scalePt(sliced[sliced.size / 2], centerX, centerY, size.width, size.height, scaleFactor)
                        val angle = phase * 2f * PI.toFloat()
                        val r = strokePx * 3.6f
                        drawCircle(Color(0xFF34D399).copy(alpha = 0.35f), radius = r, center = mid, style = Stroke(width = 1.6f))
                        drawLine(Color(0xFF6EE7B7), mid, Offset(mid.x + cos(angle) * r, mid.y + sin(angle) * r), strokeWidth = 2f, cap = StrokeCap.Round)
                    }
                    DoodleAnimationType.HEX_PULSE -> {
                        val hexColor = Color(0xFF818CF8)
                        drawPath(path, hexColor.copy(alpha = 0.32f), style = Stroke(width = strokePx * 2.2f, cap = StrokeCap.Square))
                        drawPath(path, Color(0xFFC7D2FE), style = Stroke(width = strokePx * 0.9f, cap = StrokeCap.Square))
                        val step = max(1, sliced.size / 6)
                        val sz = strokePx * (0.75f + 0.35f * glowPulse)
                        for (i in sliced.indices step step) {
                            val pt = scalePt(sliced[i], centerX, centerY, size.width, size.height, scaleFactor)
                            drawRect(Color(0xFF6366F1).copy(alpha = 0.72f), topLeft = Offset(pt.x - sz * 0.5f, pt.y - sz * 0.5f), size = Size(sz, sz), style = Stroke(width = 1.6f))
                        }
                    }
                    else -> {
                        // SONAR_PING
                        drawPath(path, Color(0xFF2DD4BF).copy(alpha = effectiveAlpha), style = Stroke(width = strokePx * 0.95f, cap = StrokeCap.Round))
                        val pIdx = ((phase * 0.85f % 1f) * (sliced.size - 1)).roundToInt().coerceIn(0, sliced.lastIndex)
                        val pt = scalePt(sliced[pIdx], centerX, centerY, size.width, size.height, scaleFactor)
                        val rCycle = (phase * 1.8f) % 1f
                        drawCircle(Color(0xFF5EEAD4).copy(alpha = (1f - rCycle) * 0.85f), radius = strokePx * (0.9f + rCycle * 3.6f), center = pt, style = Stroke(width = 1.8f))
                    }
                }
                true
            }

            DoodleAnimationType.HOLO_PLASMA,
            DoodleAnimationType.CHROME_LIQUID,
            DoodleAnimationType.UV_BLACKLIGHT,
            DoodleAnimationType.AURORA_BOREALIS -> {
                val colors = when (animation) {
                    DoodleAnimationType.CHROME_LIQUID -> listOf(Color(0xFFF8FAFC), Color(0xFF64748B), Color(0xFFE2E8F0), Color(0xFF334155), Color(0xFFF8FAFC))
                    DoodleAnimationType.UV_BLACKLIGHT -> listOf(Color(0xFF7C3AED), Color(0xFFE879F9), Color(0xFF38BDF8), Color(0xFFC026D3))
                    DoodleAnimationType.AURORA_BOREALIS -> listOf(Color(0xFF34D399), Color(0xFF06B6D4), Color(0xFFA855F7), Color(0xFF22C55E))
                    else -> listOf(Color(0xFF38BDF8), Color(0xFFA855F7), Color(0xFFEC4899), Color(0xFFFACC15), Color(0xFF22C55E), Color(0xFF38BDF8))
                }
                val shift = ((phase * 0.45f) % 1f) * size.width
                val brush = Brush.linearGradient(
                    colors = colors,
                    start = Offset(-shift, 0f),
                    end = Offset(size.width * 1.4f - shift, size.height)
                )
                drawPath(path, brush = brush, alpha = (effectiveAlpha * 0.34f * glowPulse).coerceIn(0.12f, 0.58f), style = Stroke(width = strokePx * 2.6f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawPath(path, brush = brush, alpha = effectiveAlpha, style = Stroke(width = strokePx * 1.15f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawPath(path, Color.White.copy(alpha = 0.52f), style = Stroke(width = (strokePx * 0.34f).coerceAtLeast(1.4f), cap = StrokeCap.Round))
                true
            }

            DoodleAnimationType.PRISM_SHATTER,
            DoodleAnimationType.FROST_SHATTER,
            DoodleAnimationType.STARBURST_TWINKLE,
            DoodleAnimationType.GLITTER_DUST -> {
                when (animation) {
                    DoodleAnimationType.PRISM_SHATTER -> {
                        val delta = strokePx * (0.4f + 0.45f * sin((phase * 4f).toDouble()).toFloat())
                        val rPath = Path().apply {
                            val f = scalePt(sliced.first(), centerX, centerY, size.width, size.height, scaleFactor)
                            moveTo(f.x - delta, f.y - delta * 0.4f)
                            for (i in 1 until sliced.size) {
                                val p = scalePt(sliced[i], centerX, centerY, size.width, size.height, scaleFactor)
                                lineTo(p.x - delta, p.y - delta * 0.4f)
                            }
                        }
                        val bPath = Path().apply {
                            val f = scalePt(sliced.first(), centerX, centerY, size.width, size.height, scaleFactor)
                            moveTo(f.x + delta, f.y + delta * 0.4f)
                            for (i in 1 until sliced.size) {
                                val p = scalePt(sliced[i], centerX, centerY, size.width, size.height, scaleFactor)
                                lineTo(p.x + delta, p.y + delta * 0.4f)
                            }
                        }
                        drawPath(rPath, Color(0xFFFF3B30).copy(alpha = 0.65f), style = Stroke(width = strokePx, cap = StrokeCap.Round))
                        drawPath(bPath, Color(0xFF007AFF).copy(alpha = 0.65f), style = Stroke(width = strokePx, cap = StrokeCap.Round))
                        drawPath(path, Color(0xFF34C759).copy(alpha = 0.72f), style = Stroke(width = strokePx * 0.75f, cap = StrokeCap.Round))
                    }
                    DoodleAnimationType.FROST_SHATTER -> {
                        drawPath(path, Color(0xFF38BDF8).copy(alpha = 0.35f), style = Stroke(width = strokePx * 2.2f, cap = StrokeCap.Round))
                        drawPath(path, Color(0xFFE0F2FE), style = Stroke(width = strokePx * 0.9f, cap = StrokeCap.Round))
                        val step = max(1, sliced.size / 6)
                        val r = strokePx * 1.1f
                        for (i in sliced.indices step step) {
                            val pt = scalePt(sliced[i], centerX, centerY, size.width, size.height, scaleFactor)
                            drawLine(Color.White.copy(alpha = 0.85f), Offset(pt.x - r, pt.y), Offset(pt.x + r, pt.y), strokeWidth = 1.4f)
                            drawLine(Color.White.copy(alpha = 0.85f), Offset(pt.x, pt.y - r), Offset(pt.x, pt.y + r), strokeWidth = 1.4f)
                        }
                    }
                    else -> {
                        // STARBURST_TWINKLE & GLITTER_DUST
                        val isGlitter = animation == DoodleAnimationType.GLITTER_DUST
                        val mainCol = if (isGlitter) Color(0xFFF472B6) else Color(0xFFFACC15)
                        drawPath(path, mainCol.copy(alpha = effectiveAlpha * 0.92f), style = Stroke(width = strokePx, cap = StrokeCap.Round))
                        val step = max(1, sliced.size / 7)
                        for (i in sliced.indices step step) {
                            val pt = scalePt(sliced[i], centerX, centerY, size.width, size.height, scaleFactor)
                            val twinkle = abs(sin((phase * 5.2f + i * 1.3f).toDouble())).toFloat()
                            val r = strokePx * (0.6f + 1.15f * twinkle)
                            drawLine(Color.White.copy(alpha = twinkle), Offset(pt.x - r, pt.y), Offset(pt.x + r, pt.y), strokeWidth = 1.6f)
                            drawLine(Color.White.copy(alpha = twinkle), Offset(pt.x, pt.y - r), Offset(pt.x, pt.y + r), strokeWidth = 1.6f)
                        }
                    }
                }
                true
            }

            DoodleAnimationType.DOUBLE_ECHO,
            DoodleAnimationType.ORBIT_HALO,
            DoodleAnimationType.COMET_TRAIL,
            DoodleAnimationType.SMOKE_DISSIPATE -> {
                when (animation) {
                    DoodleAnimationType.DOUBLE_ECHO -> {
                        val dx = strokePx * 1.8f * sin((phase * 3.1f).toDouble()).toFloat()
                        val dy = strokePx * 1.2f * cos((phase * 3.1f).toDouble()).toFloat()
                        val ghost = Path().apply {
                            val f = scalePt(sliced.first(), centerX, centerY, size.width, size.height, scaleFactor)
                            moveTo(f.x - dx, f.y - dy)
                            for (i in 1 until sliced.size) {
                                val p = scalePt(sliced[i], centerX, centerY, size.width, size.height, scaleFactor)
                                lineTo(p.x - dx, p.y - dy)
                            }
                        }
                        drawPath(ghost, baseColor.copy(alpha = effectiveAlpha * 0.38f), style = Stroke(width = strokePx * 0.92f, cap = StrokeCap.Round))
                        drawPath(path, baseColor.copy(alpha = effectiveAlpha), style = Stroke(width = strokePx, cap = StrokeCap.Round))
                    }
                    DoodleAnimationType.ORBIT_HALO -> {
                        drawPath(path, baseColor.copy(alpha = effectiveAlpha), style = Stroke(width = strokePx, cap = StrokeCap.Round))
                        val step = max(1, sliced.size / 4)
                        val orbitR = strokePx * 1.9f
                        for (i in sliced.indices step step) {
                            val pt = scalePt(sliced[i], centerX, centerY, size.width, size.height, scaleFactor)
                            val ang = phase * 4.5f + i * 1.6f
                            drawCircle(Color(0xFF38BDF8), radius = (strokePx * 0.48f).coerceAtLeast(2f), center = Offset(pt.x + cos(ang) * orbitR, pt.y + sin(ang) * orbitR))
                        }
                    }
                    DoodleAnimationType.COMET_TRAIL -> {
                        drawPath(path, Color(0xFF38BDF8).copy(alpha = effectiveAlpha * 0.45f), style = Stroke(width = strokePx * 2.1f, cap = StrokeCap.Round))
                        drawPath(path, Color.White.copy(alpha = effectiveAlpha), style = Stroke(width = strokePx * 0.85f, cap = StrokeCap.Round))
                        val tip = scalePt(sliced.last(), centerX, centerY, size.width, size.height, scaleFactor)
                        drawCircle(Color(0xFFBAE6FD).copy(alpha = 0.85f), radius = strokePx * 1.4f, center = tip)
                        drawCircle(Color.White, radius = strokePx * 0.7f, center = tip)
                    }
                    else -> {
                        // SMOKE_DISSIPATE
                        drawPath(path, baseColor.copy(alpha = effectiveAlpha * 0.75f), style = Stroke(width = strokePx * 1.25f, cap = StrokeCap.Round))
                        val step = max(1, sliced.size / 7)
                        for (i in sliced.indices step step) {
                            val pt = scalePt(sliced[i], centerX, centerY, size.width, size.height, scaleFactor)
                            val cycle = ((phase * 1.1f + i * 0.2f) % 1f)
                            val r = strokePx * (0.9f + cycle * 2.1f)
                            drawCircle(Color(0xFFD1D5DB).copy(alpha = (1f - cycle) * 0.36f), radius = r, center = Offset(pt.x + sin((phase * 3f + i).toDouble()).toFloat() * strokePx, pt.y - cycle * strokePx * 2.5f))
                        }
                    }
                }
                true
            }

            else -> false
        }
    }

    /**
     * Exact parity MP4 export renderer for [android.graphics.Canvas]. Returns `true` if handled.
     */
    fun renderFxAndroid(
        animation: DoodleAnimationType,
        canvas: android.graphics.Canvas,
        width: Float,
        height: Float,
        aPath: AndroidPath,
        sliced: List<DoodlePoint>,
        cx: Float,
        cy: Float,
        scaleFactor: Float,
        strokePx: Float,
        glowPulse: Float,
        phase: Float,
        strokeIdx: Int,
        baseColor: Color,
        effectiveAlpha: Float
    ): Boolean {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

        return when (animation) {
            DoodleAnimationType.LIGHTNING,
            DoodleAnimationType.ELECTRIC_ARC -> {
                val isArc = animation == DoodleAnimationType.ELECTRIC_ARC
                val outerCol = if (isArc) Color(0xFF8B5CF6) else Color(0xFF38BDF8)
                val midCol = if (isArc) Color(0xFF67E8F9) else Color(0xFFBAE6FD)
                val boltPts = buildJitterOffsets(sliced, cx, cy, width, height, scaleFactor, strokePx, phase, strokeIdx, if (isArc) 1.7f else 1.45f)
                if (boltPts.size >= 2) {
                    val bPath = AndroidPath().apply {
                        moveTo(boltPts.first().x, boltPts.first().y)
                        for (i in 1 until boltPts.size) lineTo(boltPts[i].x, boltPts[i].y)
                    }
                    paint.color = outerCol.copy(alpha = (0.34f * glowPulse).coerceIn(0.14f, 0.6f)).toArgb()
                    paint.strokeWidth = strokePx * 3.1f
                    canvas.drawPath(bPath, paint)
                    paint.color = midCol.copy(alpha = 0.82f).toArgb()
                    paint.strokeWidth = strokePx * 1.45f
                    canvas.drawPath(bPath, paint)
                    paint.color = android.graphics.Color.WHITE
                    paint.strokeWidth = (strokePx * 0.58f).coerceAtLeast(1.8f)
                    canvas.drawPath(bPath, paint)
                }
                true
            }

            DoodleAnimationType.XFIRE,
            DoodleAnimationType.MAGMA_CORE,
            DoodleAnimationType.SOLAR_FLARE,
            DoodleAnimationType.BLUE_FLAME,
            DoodleAnimationType.SPARK_SHOWER -> {
                val (outerCol, midCol, coreCol, riseSign) = when (animation) {
                    DoodleAnimationType.BLUE_FLAME -> QuadColor(Color(0xFF1D4ED8), Color(0xFF38BDF8), Color(0xFFE0F2FE), -1f)
                    DoodleAnimationType.MAGMA_CORE -> QuadColor(Color(0xFF991B1B), Color(0xFFEA580C), Color(0xFFFDE047), -0.6f)
                    DoodleAnimationType.SOLAR_FLARE -> QuadColor(Color(0xFFD97706), Color(0xFFFACC15), Color(0xFFFFFFFF), -1f)
                    DoodleAnimationType.SPARK_SHOWER -> QuadColor(Color(0xFFEA580C), Color(0xFFF59E0B), Color(0xFFFEF3C7), 1f)
                    else -> QuadColor(Color(0xFFEF4444), Color(0xFFF97316), Color(0xFFFEF08A), -1f)
                }
                paint.color = outerCol.copy(alpha = (0.38f * glowPulse).coerceIn(0.16f, 0.62f)).toArgb()
                paint.strokeWidth = strokePx * 2.8f
                canvas.drawPath(aPath, paint)
                paint.color = midCol.copy(alpha = 0.9f).toArgb()
                paint.strokeWidth = strokePx * 1.48f
                canvas.drawPath(aPath, paint)
                paint.color = coreCol.toArgb()
                paint.strokeWidth = (strokePx * 0.6f).coerceAtLeast(1.6f)
                canvas.drawPath(aPath, paint)
                val sampleStep = max(1, sliced.size / 9)
                for (i in sliced.indices step sampleStep) {
                    val basePt = scalePt(sliced[i], cx, cy, width, height, scaleFactor)
                    val cycle = ((phase * 2.1f + i * 0.23f + strokeIdx * 0.37f) % 1f)
                    val wobbleX = sin((phase * 9f + i * 2.1f).toDouble()).toFloat() * strokePx * 0.6f
                    val deltaY = cycle * strokePx * 2.9f * riseSign
                    val rFlame = strokePx * (0.95f - cycle * 0.65f).coerceAtLeast(0.22f)
                    fillPaint.color = outerCol.copy(alpha = (1f - cycle) * 0.65f).toArgb()
                    canvas.drawCircle(basePt.x + wobbleX, basePt.y + deltaY, rFlame * 1.32f, fillPaint)
                    fillPaint.color = coreCol.copy(alpha = (1f - cycle) * 0.88f).toArgb()
                    canvas.drawCircle(basePt.x + wobbleX, basePt.y + deltaY - riseSign * rFlame * 0.18f, rFlame * 0.68f, fillPaint)
                }
                true
            }

            DoodleAnimationType.PLASMA_WAVE,
            DoodleAnimationType.LASER_SCAN,
            DoodleAnimationType.SHOCKWAVE -> {
                when (animation) {
                    DoodleAnimationType.LASER_SCAN -> {
                        paint.color = Color(0xFFFF1744).copy(alpha = 0.34f).toArgb()
                        paint.strokeWidth = strokePx * 2.5f
                        canvas.drawPath(aPath, paint)
                        paint.color = Color(0xFFFF8A80).toArgb()
                        paint.strokeWidth = strokePx * 0.95f
                        canvas.drawPath(aPath, paint)
                        val idx = ((phase * 0.9f % 1f) * (sliced.size - 1)).roundToInt().coerceIn(0, sliced.lastIndex)
                        val tip = scalePt(sliced[idx], cx, cy, width, height, scaleFactor)
                        fillPaint.color = Color(0xFFFF1744).copy(alpha = 0.45f).toArgb()
                        canvas.drawCircle(tip.x, tip.y, strokePx * 2.4f, fillPaint)
                        fillPaint.color = android.graphics.Color.WHITE
                        canvas.drawCircle(tip.x, tip.y, strokePx * 0.85f, fillPaint)
                    }
                    DoodleAnimationType.SHOCKWAVE -> {
                        paint.color = Color(0xFF38BDF8).copy(alpha = effectiveAlpha).toArgb()
                        paint.strokeWidth = strokePx * 1.05f
                        canvas.drawPath(aPath, paint)
                        val ringCycle = (phase * 1.2f) % 1f
                        val mid = scalePt(sliced[sliced.size / 2], cx, cy, width, height, scaleFactor)
                        paint.color = Color(0xFF38BDF8).copy(alpha = (1f - ringCycle) * 0.75f).toArgb()
                        paint.strokeWidth = (strokePx * 0.65f).coerceAtLeast(1.8f)
                        canvas.drawCircle(mid.x, mid.y, strokePx * (1.5f + ringCycle * 6.5f), paint)
                    }
                    else -> {
                        val shader = LinearGradient(0f, 0f, width, height, intArrayOf(0xFFC026D3.toInt(), 0xFF06B6D4.toInt(), 0xFFEC4899.toInt()), null, Shader.TileMode.MIRROR)
                        paint.shader = shader
                        paint.strokeWidth = strokePx * 1.25f
                        canvas.drawPath(aPath, paint)
                        paint.shader = null
                    }
                }
                true
            }

            DoodleAnimationType.MATRIX,
            DoodleAnimationType.BINARY_STREAM -> {
                val isBinary = animation == DoodleAnimationType.BINARY_STREAM
                val glowCol = if (isBinary) Color(0xFF06B6D4) else Color(0xFF16A34A)
                val coreCol = if (isBinary) Color(0xFF67E8F9) else Color(0xFF4ADE80)
                val headCol = if (isBinary) Color(0xFFE0F2FE) else Color(0xFFBBF7D0)
                paint.color = glowCol.copy(alpha = 0.36f).toArgb()
                paint.strokeWidth = strokePx * 2.2f
                canvas.drawPath(aPath, paint)
                paint.color = coreCol.toArgb()
                paint.strokeWidth = strokePx * 0.92f
                paint.pathEffect = DashPathEffect(floatArrayOf(strokePx * 1.1f, strokePx * 0.55f), -phase * strokePx * 14f)
                canvas.drawPath(aPath, paint)
                val sampleStep = max(1, sliced.size / 10)
                val cell = (strokePx * 0.62f).coerceAtLeast(2.5f)
                for (i in sliced.indices step sampleStep) {
                    val pt = scalePt(sliced[i], cx, cy, width, height, scaleFactor)
                    val streamDrop = ((phase * 1.55f + i * 0.17f + strokeIdx * 0.29f) % 1f) * strokePx * 4.2f
                    for (step in 0..3) {
                        val a = when (step) { 0 -> 0.95f; 1 -> 0.65f; 2 -> 0.38f; else -> 0.18f }
                        val c = if (step == 0) headCol else coreCol
                        fillPaint.color = c.copy(alpha = a).toArgb()
                        val yOff = pt.y + streamDrop - step * cell * 1.45f
                        canvas.drawRect(pt.x - cell * 0.5f, yOff, pt.x + cell * 0.5f, yOff + cell, fillPaint)
                    }
                }
                true
            }

            DoodleAnimationType.CYBER_GLITCH,
            DoodleAnimationType.CRT_SCANLINES,
            DoodleAnimationType.VHS_TRACKING,
            DoodleAnimationType.VAPORWAVE_GRID -> {
                val gate = abs(sin((phase * 7.5f).toDouble())).toFloat()
                val splitDx = strokePx * (0.42f + 0.95f * gate)
                val pLeft = AndroidPath().apply {
                    val f = scalePt(sliced.first(), cx, cy, width, height, scaleFactor)
                    moveTo(f.x - splitDx, f.y - strokePx * 0.16f)
                    for (i in 1 until sliced.size) {
                        val p = scalePt(sliced[i], cx, cy, width, height, scaleFactor)
                        lineTo(p.x - splitDx, p.y - strokePx * 0.16f)
                    }
                }
                val pRight = AndroidPath().apply {
                    val f = scalePt(sliced.first(), cx, cy, width, height, scaleFactor)
                    moveTo(f.x + splitDx, f.y + strokePx * 0.16f)
                    for (i in 1 until sliced.size) {
                        val p = scalePt(sliced[i], cx, cy, width, height, scaleFactor)
                        lineTo(p.x + splitDx, p.y + strokePx * 0.16f)
                    }
                }
                paint.color = (if (animation == DoodleAnimationType.VAPORWAVE_GRID) Color(0xFFFF71CE) else Color(0xFF22D3EE)).copy(alpha = effectiveAlpha * 0.85f).toArgb()
                paint.strokeWidth = strokePx * 1.02f
                canvas.drawPath(pLeft, paint)
                paint.color = (if (animation == DoodleAnimationType.VAPORWAVE_GRID) Color(0xFF01CDFE) else Color(0xFFFB7185)).copy(alpha = effectiveAlpha * 0.85f).toArgb()
                canvas.drawPath(pRight, paint)
                paint.color = baseColor.copy(alpha = effectiveAlpha).toArgb()
                paint.strokeWidth = strokePx * 0.9f
                canvas.drawPath(aPath, paint)
                true
            }

            DoodleAnimationType.PIXEL_DISINTEGRATE,
            DoodleAnimationType.RADAR_SWEEP,
            DoodleAnimationType.HEX_PULSE,
            DoodleAnimationType.SONAR_PING -> {
                paint.color = when (animation) {
                    DoodleAnimationType.RADAR_SWEEP -> Color(0xFF10B981)
                    DoodleAnimationType.HEX_PULSE -> Color(0xFFC7D2FE)
                    DoodleAnimationType.SONAR_PING -> Color(0xFF2DD4BF)
                    else -> baseColor
                }.copy(alpha = effectiveAlpha).toArgb()
                paint.strokeWidth = strokePx
                canvas.drawPath(aPath, paint)
                true
            }

            DoodleAnimationType.HOLO_PLASMA,
            DoodleAnimationType.CHROME_LIQUID,
            DoodleAnimationType.UV_BLACKLIGHT,
            DoodleAnimationType.AURORA_BOREALIS -> {
                val gradColors = when (animation) {
                    DoodleAnimationType.CHROME_LIQUID -> intArrayOf(0xFFF8FAFC.toInt(), 0xFF64748B.toInt(), 0xFFE2E8F0.toInt())
                    DoodleAnimationType.UV_BLACKLIGHT -> intArrayOf(0xFF7C3AED.toInt(), 0xFFE879F9.toInt(), 0xFF38BDF8.toInt())
                    DoodleAnimationType.AURORA_BOREALIS -> intArrayOf(0xFF34D399.toInt(), 0xFF06B6D4.toInt(), 0xFFA855F7.toInt())
                    else -> intArrayOf(0xFF38BDF8.toInt(), 0xFFA855F7.toInt(), 0xFFEC4899.toInt(), 0xFFFACC15.toInt(), 0xFF22C55E.toInt())
                }
                val shift = ((phase * 0.45f) % 1f) * width
                paint.shader = LinearGradient(-shift, 0f, width * 1.4f - shift, height, gradColors, null, Shader.TileMode.MIRROR)
                paint.alpha = (effectiveAlpha * 0.35f * glowPulse * 255f).roundToInt().coerceIn(25, 160)
                paint.strokeWidth = strokePx * 2.6f
                canvas.drawPath(aPath, paint)
                paint.alpha = (effectiveAlpha * 255f).roundToInt().coerceIn(30, 255)
                paint.strokeWidth = strokePx * 1.15f
                canvas.drawPath(aPath, paint)
                paint.shader = null
                paint.color = Color.White.copy(alpha = 0.5f).toArgb()
                paint.strokeWidth = (strokePx * 0.34f).coerceAtLeast(1.4f)
                canvas.drawPath(aPath, paint)
                true
            }

            DoodleAnimationType.PRISM_SHATTER,
            DoodleAnimationType.FROST_SHATTER,
            DoodleAnimationType.STARBURST_TWINKLE,
            DoodleAnimationType.GLITTER_DUST -> {
                paint.color = when (animation) {
                    DoodleAnimationType.FROST_SHATTER -> Color(0xFFE0F2FE)
                    DoodleAnimationType.STARBURST_TWINKLE -> Color(0xFFFACC15)
                    DoodleAnimationType.GLITTER_DUST -> Color(0xFFF472B6)
                    else -> Color(0xFF38BDF8)
                }.copy(alpha = effectiveAlpha).toArgb()
                paint.strokeWidth = strokePx
                canvas.drawPath(aPath, paint)
                true
            }

            DoodleAnimationType.DOUBLE_ECHO,
            DoodleAnimationType.ORBIT_HALO,
            DoodleAnimationType.COMET_TRAIL,
            DoodleAnimationType.SMOKE_DISSIPATE -> {
                paint.color = (if (animation == DoodleAnimationType.COMET_TRAIL) Color.White else baseColor)
                    .copy(alpha = effectiveAlpha).toArgb()
                paint.strokeWidth = strokePx
                canvas.drawPath(aPath, paint)
                true
            }

            else -> false
        }
    }

    private data class QuadColor(
        val outer: Color,
        val mid: Color,
        val core: Color,
        val riseSign: Float
    )
}
