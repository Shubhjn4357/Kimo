package com.kimo.features.studio

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kimo.core.audio.SoundCategory
import com.kimo.core.audio.SoundLibraryItem
import com.kimo.core.audio.StudioMusicTrack
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Custom illustrated, unique-per-item Sound FX icon inspired by pro short-form editors.
 * Every built-in SFX renders its own distinct multi-layered 3D/neon vector illustration,
 * plus live animated equalizer bars while audio preview is active.
 */
@Composable
fun SfxUniqueArtworkBadge(
    item: SoundLibraryItem,
    isPlaying: Boolean,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(2.dp)) {
            val w = size.width
            val h = size.height
            val cx = w / 2f
            val cy = h / 2f
            val r = minOf(w, h) * 0.44f

            when (item.id) {
                // Neon gradient timer clock face with clock hands & ticks
                "snd_cine_timer", "snd_cine_tension" -> {
                    drawCircle(
                        brush = Brush.sweepGradient(
                            listOf(Color(0xFFFFB703), Color(0xFFFF5E7E), Color(0xFF9B5DE5), Color(0xFFFFB703))
                        ),
                        radius = r * 1.04f,
                        center = Offset(cx, cy)
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            listOf(Color(0xFFFF9F1C), Color(0xFFFB5607), Color(0xFFD90429)),
                            center = Offset(cx - r * 0.2f, cy - r * 0.2f),
                            radius = r * 1.15f
                        ),
                        radius = r * 0.86f,
                        center = Offset(cx, cy)
                    )
                    // 12 tick marks
                    for (i in 0 until 12) {
                        val a = Math.toRadians(i * 30.0 - 90.0)
                        val inner = r * 0.60f
                        val outer = r * 0.76f
                        drawLine(
                            color = Color(0xFF5A189A),
                            start = Offset(cx + (cos(a) * inner).toFloat(), cy + (sin(a) * inner).toFloat()),
                            end = Offset(cx + (cos(a) * outer).toFloat(), cy + (sin(a) * outer).toFloat()),
                            strokeWidth = if (i % 3 == 0) 2.4f else 1.5f,
                            cap = StrokeCap.Round
                        )
                    }
                    // Clock hands
                    drawLine(
                        color = Color(0xFF240046),
                        start = Offset(cx, cy),
                        end = Offset(cx + r * 0.40f, cy - r * 0.34f),
                        strokeWidth = 3.2f,
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = Color(0xFF240046),
                        start = Offset(cx, cy),
                        end = Offset(cx, cy - r * 0.50f),
                        strokeWidth = 2.6f,
                        cap = StrokeCap.Round
                    )
                    drawCircle(Color(0xFFFFD166), radius = 3.2f, center = Offset(cx, cy))
                }

                // Cartoon dizzy spiral-eyes orb
                "snd_com_dizzy" -> {
                    drawCircle(
                        brush = Brush.radialGradient(
                            listOf(Color(0xFFFFE066), Color(0xFFFF9F1C), Color(0xFFD62828)),
                            center = Offset(cx - r * 0.22f, cy - r * 0.25f),
                            radius = r * 1.35f
                        ),
                        radius = r,
                        center = Offset(cx, cy)
                    )
                    // Spiral eyes
                    val eyeY = cy - r * 0.08f
                    val eyeOffset = r * 0.34f
                    listOf(cx - eyeOffset, cx + eyeOffset).forEach { ex ->
                        drawCircle(Color.White, radius = r * 0.27f, center = Offset(ex, eyeY))
                        drawCircle(Color(0xFF7B2CBF), radius = r * 0.19f, center = Offset(ex, eyeY), style = Stroke(2.2f))
                        drawCircle(Color(0xFF3C096C), radius = r * 0.09f, center = Offset(ex, eyeY), style = Stroke(2f))
                    }
                    // Surprised O-mouth
                    drawOval(
                        color = Color(0xFF2B0D12),
                        topLeft = Offset(cx - r * 0.16f, cy + r * 0.24f),
                        size = Size(r * 0.32f, r * 0.26f)
                    )
                }

                // 3D Glowing Flipping Book
                "snd_act_pageflip", "snd_trans_reverse" -> {
                    val leftPage = Path().apply {
                        moveTo(cx, cy + r * 0.62f)
                        lineTo(cx - r * 0.88f, cy + r * 0.18f)
                        lineTo(cx - r * 0.26f, cy - r * 0.28f)
                        lineTo(cx + r * 0.10f, cy + r * 0.24f)
                        close()
                    }
                    drawPath(
                        leftPage,
                        brush = Brush.linearGradient(listOf(Color(0xFFFF6B35), Color(0xFFFFBE0B)))
                    )
                    val rightPage = Path().apply {
                        moveTo(cx, cy + r * 0.62f)
                        lineTo(cx + r * 0.92f, cy + r * 0.12f)
                        lineTo(cx + r * 0.34f, cy - r * 0.24f)
                        lineTo(cx, cy + r * 0.24f)
                        close()
                    }
                    drawPath(
                        rightPage,
                        brush = Brush.linearGradient(listOf(Color(0xFFFFD166), Color(0xFFFFF3B0)))
                    )
                    // Flipping upright vibrant magenta-violet center page
                    val midPage = Path().apply {
                        moveTo(cx, cy + r * 0.50f)
                        lineTo(cx - r * 0.36f, cy - r * 0.84f)
                        lineTo(cx + r * 0.18f, cy - r * 0.32f)
                        lineTo(cx + r * 0.04f, cy + r * 0.32f)
                        close()
                    }
                    drawPath(
                        midPage,
                        brush = Brush.linearGradient(listOf(Color(0xFFE040FB), Color(0xFF7B2CBF)))
                    )
                }

                // Glowing stylized Night Cricket / Nature Bug
                "snd_nat_crickets" -> {
                    // Warm legs
                    val legColor = Color(0xFFFF9F1C)
                    listOf(-0.55f, -0.15f, 0.28f).forEach { lx ->
                        drawLine(legColor, Offset(cx + r * lx, cy + r * 0.12f), Offset(cx + r * (lx - 0.28f), cy + r * 0.72f), 2.5f, StrokeCap.Round)
                        drawLine(legColor, Offset(cx + r * lx, cy + r * 0.12f), Offset(cx + r * (lx + 0.32f), cy + r * 0.66f), 2.5f, StrokeCap.Round)
                    }
                    // Shell body
                    rotate(-18f, Offset(cx, cy)) {
                        drawOval(
                            brush = Brush.linearGradient(listOf(Color(0xFFFF006E), Color(0xFFFB5607), Color(0xFFFFBE0B))),
                            topLeft = Offset(cx - r * 0.74f, cy - r * 0.42f),
                            size = Size(r * 1.15f, r * 0.72f)
                        )
                    }
                    // Head + antenna
                    drawCircle(
                        brush = Brush.radialGradient(listOf(Color(0xFFFFD166), Color(0xFFFF6B35))),
                        radius = r * 0.32f,
                        center = Offset(cx + r * 0.42f, cy + r * 0.04f)
                    )
                    drawCircle(Color(0xFF1A1423), radius = r * 0.07f, center = Offset(cx + r * 0.54f, cy - r * 0.02f))
                    drawLine(Color(0xFFFFBE0B), Offset(cx + r * 0.58f, cy - r * 0.18f), Offset(cx + r * 0.92f, cy - r * 0.55f), 2f, StrokeCap.Round)
                }

                // 8-Bit Retro Pixel Jumper Block Character
                "snd_game_jump" -> {
                    val u = r * 0.32f
                    // Head
                    drawRect(Color(0xFFFF9F1C), Offset(cx - u * 0.85f, cy - u * 2.5f), Size(u * 1.7f, u * 1.45f))
                    drawRect(Color(0xFFFFBE0B), Offset(cx - u * 0.85f, cy - u * 2.5f), Size(u * 1.7f, u * 0.42f))
                    // Arms raised
                    drawRect(Color(0xFFFF5E7E), Offset(cx - u * 1.55f, cy - u * 1.0f), Size(u * 0.7f, u * 0.85f))
                    drawRect(Color(0xFFFFD166), Offset(cx + u * 0.85f, cy - u * 1.4f), Size(u * 0.7f, u * 0.85f))
                    // Torso
                    drawRect(Color(0xFFFFD166), Offset(cx - u * 0.85f, cy - u * 1.05f), Size(u * 1.7f, u * 1.55f))
                    // Pixel legs mid-jump
                    drawRect(Color(0xFF9B5DE5), Offset(cx - u * 0.85f, cy + u * 0.5f), Size(u * 0.8f, u * 1.45f))
                    drawRect(Color(0xFFE040FB), Offset(cx + u * 0.05f, cy + u * 0.5f), Size(u * 0.85f, u * 1.05f))
                }

                // Cinematic Sub Braam: crimson shockwave rings + anamorphic flare
                "snd_cine_sub" -> {
                    drawCircle(
                        brush = Brush.radialGradient(listOf(Color(0xFFFF006E), Color(0xFF8338EC), Color.Transparent)),
                        radius = r * 1.05f,
                        center = Offset(cx, cy)
                    )
                    drawCircle(Color(0xFFFFB703).copy(alpha = 0.85f), radius = r * 0.76f, center = Offset(cx, cy), style = Stroke(3f))
                    drawCircle(Color.White.copy(alpha = 0.92f), radius = r * 0.42f, center = Offset(cx, cy), style = Stroke(3.5f))
                    drawLine(Color(0xFF38BDF8), Offset(cx - r * 0.95f, cy), Offset(cx + r * 0.95f, cy), 3.2f, StrokeCap.Round)
                    drawCircle(Color.White, radius = r * 0.18f, center = Offset(cx, cy))
                }

                // Warm Lofi Cassette / Groove Disc
                "snd_music_lofi" -> {
                    drawRoundRect(
                        brush = Brush.linearGradient(listOf(Color(0xFFFF9F1C), Color(0xFFE63946))),
                        topLeft = Offset(cx - r * 0.92f, cy - r * 0.64f),
                        size = Size(r * 1.84f, r * 1.28f),
                        cornerRadius = CornerRadius(10f, 10f)
                    )
                    drawRoundRect(
                        color = Color(0xFF1F172A),
                        topLeft = Offset(cx - r * 0.72f, cy - r * 0.36f),
                        size = Size(r * 1.44f, r * 0.64f),
                        cornerRadius = CornerRadius(6f, 6f)
                    )
                    drawCircle(Color(0xFFFFD166), radius = r * 0.18f, center = Offset(cx - r * 0.36f, cy - r * 0.04f))
                    drawCircle(Color(0xFFFFD166), radius = r * 0.18f, center = Offset(cx + r * 0.36f, cy - r * 0.04f))
                }

                // Creator Tech Pulse Bars
                "snd_music_pulse" -> {
                    val heights = listOf(0.45f, 0.86f, 0.62f, 0.96f, 0.52f)
                    val barW = r * 0.24f
                    val gap = r * 0.14f
                    val startX = cx - (heights.size * barW + (heights.size - 1) * gap) / 2f
                    heights.forEachIndexed { idx, frac ->
                        val bh = r * 1.68f * frac
                        val x = startX + idx * (barW + gap)
                        drawRoundRect(
                            brush = Brush.verticalGradient(listOf(Color(0xFF38BDF8), Color(0xFFA855F7))),
                            topLeft = Offset(x, cy - bh / 2f),
                            size = Size(barW, bh),
                            cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                        )
                    }
                }

                // Ambient Pad & Glass Shimmer Crystal
                "snd_amb_pad", "snd_amb_glass" -> {
                    val diamond = Path().apply {
                        moveTo(cx, cy - r * 0.92f)
                        lineTo(cx + r * 0.78f, cy)
                        lineTo(cx, cy + r * 0.92f)
                        lineTo(cx - r * 0.78f, cy)
                        close()
                    }
                    val colors = if (item.id == "snd_amb_pad") {
                        listOf(Color(0xFF38BDF8), Color(0xFF6366F1), Color(0xFFEC4899))
                    } else {
                        listOf(Color(0xFFE0F2FE), Color(0xFF38BDF8), Color(0xFF0EA5E9))
                    }
                    drawPath(diamond, brush = Brush.linearGradient(colors))
                    drawLine(Color.White.copy(alpha = 0.75f), Offset(cx, cy - r * 0.88f), Offset(cx, cy + r * 0.88f), 1.8f)
                    drawLine(Color.White.copy(alpha = 0.55f), Offset(cx - r * 0.72f, cy), Offset(cx + r * 0.72f, cy), 1.8f)
                }

                // Tension Riser Rocket / Upward Energy Beam
                "snd_trans_riser" -> {
                    val beam = Path().apply {
                        moveTo(cx, cy - r * 0.96f)
                        lineTo(cx + r * 0.64f, cy + r * 0.25f)
                        lineTo(cx + r * 0.24f, cy + r * 0.25f)
                        lineTo(cx + r * 0.24f, cy + r * 0.92f)
                        lineTo(cx - r * 0.24f, cy + r * 0.92f)
                        lineTo(cx - r * 0.24f, cy + r * 0.25f)
                        lineTo(cx - r * 0.64f, cy + r * 0.25f)
                        close()
                    }
                    drawPath(beam, brush = Brush.verticalGradient(listOf(Color(0xFF38BDF8), Color(0xFF8B5CF6), Color(0xFFEC4899))))
                }

                // Impacts: Starburst explosion & Metallic Anvil sparks
                "snd_imp_boom", "snd_imp_metal" -> {
                    val burst = Path()
                    val pts = 14
                    for (i in 0 until pts) {
                        val rad = if (i % 2 == 0) r * 0.98f else r * 0.44f
                        val a = Math.toRadians(i * 360.0 / pts - 90.0)
                        val px = cx + (cos(a) * rad).toFloat()
                        val py = cy + (sin(a) * rad).toFloat()
                        if (i == 0) burst.moveTo(px, py) else burst.lineTo(px, py)
                    }
                    burst.close()
                    val grad = if (item.id == "snd_imp_boom") {
                        listOf(Color(0xFFFFE066), Color(0xFFFF5E5B), Color(0xFFB91C1C))
                    } else {
                        listOf(Color(0xFFF8FAFC), Color(0xFF94A3B8), Color(0xFF38BDF8))
                    }
                    drawPath(burst, brush = Brush.radialGradient(grad, center = Offset(cx, cy), radius = r))
                    drawCircle(Color.White.copy(alpha = 0.85f), radius = r * 0.22f, center = Offset(cx, cy))
                }

                // Whooshes: Neon curved wind ribbons
                "snd_whoosh_air", "snd_whoosh_swipe" -> {
                    val brush = Brush.linearGradient(
                        if (item.id == "snd_whoosh_air") {
                            listOf(Color(0xFF22D3EE), Color(0xFF6366F1))
                        } else {
                            listOf(Color(0xFFF43F5E), Color(0xFFFFB703))
                        }
                    )
                    listOf(-0.34f, 0f, 0.34f).forEachIndexed { idx, dy ->
                        val p = Path().apply {
                            moveTo(cx - r * 0.88f, cy + r * dy)
                            quadraticTo(cx, cy + r * (dy - 0.34f), cx + r * (0.86f - idx * 0.1f), cy + r * dy)
                        }
                        drawPath(p, brush = brush, style = Stroke(width = 5.5f - idx * 0.9f, cap = StrokeCap.Round))
                    }
                }

                // UI Pop: 3D iridescent bubble
                "snd_ui_pop" -> {
                    drawCircle(
                        brush = Brush.radialGradient(
                            listOf(Color(0xFFE0F2FE), Color(0xFF38BDF8), Color(0xFF818CF8)),
                            center = Offset(cx - r * 0.26f, cy - r * 0.28f),
                            radius = r * 1.15f
                        ),
                        radius = r * 0.86f,
                        center = Offset(cx, cy)
                    )
                    drawOval(
                        color = Color.White.copy(alpha = 0.78f),
                        topLeft = Offset(cx - r * 0.46f, cy - r * 0.56f),
                        size = Size(r * 0.36f, r * 0.22f)
                    )
                    drawCircle(Color(0xFFF472B6).copy(alpha = 0.7f), radius = r * 0.16f, center = Offset(cx + r * 0.62f, cy - r * 0.58f))
                }

                // UI Chime: Golden 3D Bell
                "snd_ui_chime" -> {
                    val bell = Path().apply {
                        moveTo(cx, cy - r * 0.82f)
                        cubicTo(cx + r * 0.62f, cy - r * 0.76f, cx + r * 0.56f, cy + r * 0.18f, cx + r * 0.82f, cy + r * 0.48f)
                        lineTo(cx - r * 0.82f, cy + r * 0.48f)
                        cubicTo(cx - r * 0.56f, cy + r * 0.18f, cx - r * 0.62f, cy - r * 0.76f, cx, cy - r * 0.82f)
                        close()
                    }
                    drawPath(bell, brush = Brush.linearGradient(listOf(Color(0xFFFFF3B0), Color(0xFFFFB703), Color(0xFFE85D04))))
                    drawCircle(Color(0xFFFB8500), radius = r * 0.22f, center = Offset(cx, cy + r * 0.58f))
                }

                // UI Shutter: Glossy Camera Aperture
                "snd_ui_shutter" -> {
                    drawCircle(
                        brush = Brush.linearGradient(listOf(Color(0xFF334155), Color(0xFF0F172A))),
                        radius = r * 0.94f,
                        center = Offset(cx, cy)
                    )
                    drawCircle(Color(0xFF38BDF8), radius = r * 0.82f, center = Offset(cx, cy), style = Stroke(3f))
                    drawCircle(
                        brush = Brush.radialGradient(listOf(Color(0xFF38BDF8), Color(0xFF1D4ED8), Color(0xFF0F172A))),
                        radius = r * 0.54f,
                        center = Offset(cx, cy)
                    )
                    drawCircle(Color.White.copy(alpha = 0.8f), radius = r * 0.14f, center = Offset(cx - r * 0.18f, cy - r * 0.20f))
                }

                // Nature Rain & Wind
                "snd_nat_rain" -> {
                    val drop = Path().apply {
                        moveTo(cx, cy - r * 0.90f)
                        cubicTo(cx + r * 0.78f, cy + r * 0.08f, cx + r * 0.66f, cy + r * 0.88f, cx, cy + r * 0.88f)
                        cubicTo(cx - r * 0.66f, cy + r * 0.88f, cx - r * 0.78f, cy + r * 0.08f, cx, cy - r * 0.90f)
                        close()
                    }
                    drawPath(drop, brush = Brush.linearGradient(listOf(Color(0xFF7DD3FC), Color(0xFF0284C7))))
                    drawCircle(Color.White.copy(alpha = 0.75f), radius = r * 0.14f, center = Offset(cx - r * 0.18f, cy + r * 0.18f))
                }

                "snd_nat_wind" -> {
                    val leaf = Path().apply {
                        moveTo(cx - r * 0.76f, cy + r * 0.68f)
                        cubicTo(cx - r * 0.72f, cy - r * 0.56f, cx + r * 0.36f, cy - r * 0.88f, cx + r * 0.86f, cy - r * 0.72f)
                        cubicTo(cx + r * 0.78f, cy + r * 0.42f, cx + r * 0.08f, cy + r * 0.86f, cx - r * 0.76f, cy + r * 0.68f)
                        close()
                    }
                    drawPath(leaf, brush = Brush.linearGradient(listOf(Color(0xFF34D399), Color(0xFF059669))))
                    drawLine(Color(0xFFA7F3D0), Offset(cx - r * 0.68f, cy + r * 0.60f), Offset(cx + r * 0.58f, cy - r * 0.48f), 2.5f, StrokeCap.Round)
                }

                // Human Heartbeat & Clap
                "snd_hum_heartbeat" -> {
                    val heart = Path().apply {
                        moveTo(cx, cy + r * 0.78f)
                        cubicTo(cx - r * 1.1f, cy + r * 0.10f, cx - r * 0.92f, cy - r * 0.88f, cx, cy - r * 0.30f)
                        cubicTo(cx + r * 0.92f, cy - r * 0.88f, cx + r * 1.1f, cy + r * 0.10f, cx, cy + r * 0.78f)
                        close()
                    }
                    drawPath(heart, brush = Brush.linearGradient(listOf(Color(0xFFFF4D6D), Color(0xFFC9184A))))
                    val ecg = Path().apply {
                        moveTo(cx - r * 0.72f, cy)
                        lineTo(cx - r * 0.28f, cy)
                        lineTo(cx - r * 0.10f, cy - r * 0.36f)
                        lineTo(cx + r * 0.12f, cy + r * 0.34f)
                        lineTo(cx + r * 0.30f, cy)
                        lineTo(cx + r * 0.72f, cy)
                    }
                    drawPath(ecg, color = Color.White, style = Stroke(2.6f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }

                "snd_hum_clap" -> {
                    drawCircle(
                        brush = Brush.radialGradient(listOf(Color(0xFFFFD166), Color(0xFFF77F00))),
                        radius = r * 0.68f,
                        center = Offset(cx, cy + r * 0.1f)
                    )
                    for (i in 0 until 5) {
                        val a = Math.toRadians(-150.0 + i * 30.0)
                        drawLine(
                            color = Color(0xFFFFE066),
                            start = Offset(cx + (cos(a) * r * 0.72f).toFloat(), cy + (sin(a) * r * 0.72f).toFloat()),
                            end = Offset(cx + (cos(a) * r * 1.02f).toFloat(), cy + (sin(a) * r * 1.02f).toFloat()),
                            strokeWidth = 3f,
                            cap = StrokeCap.Round
                        )
                    }
                }

                // Vinyl Crackle & Night City Neon
                "snd_atm_vinyl" -> {
                    drawCircle(Color(0xFF18181B), radius = r * 0.94f, center = Offset(cx, cy))
                    drawCircle(Color.White.copy(alpha = 0.22f), radius = r * 0.76f, center = Offset(cx, cy), style = Stroke(1.6f))
                    drawCircle(Color.White.copy(alpha = 0.18f), radius = r * 0.56f, center = Offset(cx, cy), style = Stroke(1.6f))
                    drawCircle(
                        brush = Brush.linearGradient(listOf(Color(0xFFFF6B35), Color(0xFFEC4899))),
                        radius = r * 0.34f,
                        center = Offset(cx, cy)
                    )
                    drawCircle(Color(0xFF0E1014), radius = r * 0.10f, center = Offset(cx, cy))
                }

                "snd_atm_neon" -> {
                    // Neon city skyline blocks
                    drawRect(Color(0xFF312E81), Offset(cx - r * 0.86f, cy - r * 0.20f), Size(r * 0.48f, r * 1.05f))
                    drawRect(Color(0xFF4C1D95), Offset(cx - r * 0.32f, cy - r * 0.78f), Size(r * 0.58f, r * 1.63f))
                    drawRect(Color(0xFF1E3A8A), Offset(cx + r * 0.32f, cy - r * 0.42f), Size(r * 0.52f, r * 1.27f))
                    // Glowing neon windows
                    listOf(
                        Offset(cx - r * 0.18f, cy - r * 0.56f),
                        Offset(cx + r * 0.04f, cy - r * 0.56f),
                        Offset(cx - r * 0.18f, cy - r * 0.22f),
                        Offset(cx + r * 0.44f, cy - r * 0.16f),
                        Offset(cx - r * 0.72f, cy + r * 0.06f)
                    ).forEachIndexed { i, pos ->
                        drawRect(
                            color = if (i % 2 == 0) Color(0xFF38BDF8) else Color(0xFFF472B6),
                            topLeft = pos,
                            size = Size(r * 0.14f, r * 0.16f)
                        )
                    }
                }

                // Fallback unique seeded vibrant orb for user-imported sounds
                else -> {
                    val palette = when (item.category) {
                        SoundCategory.CINEMATIC -> listOf(Color(0xFFFF6B35), Color(0xFFD90429))
                        SoundCategory.TRANSITIONS -> listOf(Color(0xFF22D3EE), Color(0xFF8B5CF6))
                        SoundCategory.IMPACTS -> listOf(Color(0xFFFB7185), Color(0xFFEF4444))
                        SoundCategory.WHOOSHES -> listOf(Color(0xFF38BDF8), Color(0xFF3B82F6))
                        SoundCategory.NATURE -> listOf(Color(0xFF34D399), Color(0xFF059669))
                        SoundCategory.UI_SOUNDS -> listOf(Color(0xFFFBBF24), Color(0xFFF97316))
                        else -> listOf(Color(0xFFA855F7), Color(0xFFEC4899))
                    }
                    drawCircle(brush = Brush.linearGradient(palette), radius = r * 0.90f, center = Offset(cx, cy))
                    for (i in -1..1) {
                        val bh = if (i == 0) r * 0.85f else r * 0.50f
                        drawLine(
                            Color.White,
                            Offset(cx + i * r * 0.34f, cy - bh / 2f),
                            Offset(cx + i * r * 0.34f, cy + bh / 2f),
                            4f,
                            StrokeCap.Round
                        )
                    }
                }
            }
        }

        if (isPlaying) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.52f)),
                contentAlignment = Alignment.Center
            ) {
                AnimatedEqualizerBars(barColor = Color.White)
            }
        }
    }
}

/**
 * Unique deterministic 48dp procedural album cover artwork for every track in the Music Library.
 * Produces rich dark-studio album sleeve aesthetics (cosmic eclipse, crimson silhouette, solar aura,
 * minimalist typography monogram, synthwave horizon, noir crest, golden landscape, vinyl sleeve)
 * with live animated equalizer overlay when previewing.
 */
@Composable
fun MusicUniqueCoverArt(
    track: StudioMusicTrack,
    isPlaying: Boolean,
    modifier: Modifier = Modifier
) {
    val seed = abs(track.id.hashCode())
    val template = seed % 8
    val primaryAccent = Color(track.accentColorHex)
    val monogram = track.title
        .split(" ", "-", "_")
        .filter { it.isNotBlank() }
        .take(2)
        .joinToString("") { it.first().uppercase() }
        .ifBlank { "KM" }

    Box(
        modifier = modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(10.dp))
            .border(0.75.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val cx = w / 2f
            val cy = h / 2f

            when (template) {
                // 0: Cosmic Eclipse (black hole ring + nebula glow + comet tail)
                0 -> {
                    drawRect(
                        brush = Brush.linearGradient(
                            listOf(Color(0xFF060814), Color(0xFF1A0B2E), Color(0xFF0A192F))
                        )
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            listOf(Color(0xFFA855F7).copy(alpha = 0.85f), Color(0xFF3B82F6).copy(alpha = 0.35f), Color.Transparent),
                            center = Offset(cx, cy - h * 0.06f),
                            radius = w * 0.44f
                        ),
                        radius = w * 0.44f,
                        center = Offset(cx, cy - h * 0.06f)
                    )
                    drawCircle(Color(0xFF04050A), radius = w * 0.21f, center = Offset(cx, cy - h * 0.06f))
                    drawCircle(Color(0xFFE9D5FF), radius = w * 0.22f, center = Offset(cx, cy - h * 0.06f), style = Stroke(2.2f))
                    // Fiery comet streak bottom-left
                    drawLine(
                        brush = Brush.linearGradient(listOf(Color(0xFFFF6B35), Color(0xFFFFD166), Color.Transparent)),
                        start = Offset(w * 0.10f, h * 0.90f),
                        end = Offset(w * 0.56f, h * 0.56f),
                        strokeWidth = 5f,
                        cap = StrokeCap.Round
                    )
                }

                // 1: Dramatic Crimson Skyline + Silhouette
                1 -> {
                    drawRect(
                        brush = Brush.verticalGradient(
                            listOf(Color(0xFF3A0308), Color(0xFFB91C1C), Color(0xFF1A0507))
                        )
                    )
                    drawCircle(Color(0xFFFF4D4F), radius = w * 0.28f, center = Offset(cx, h * 0.36f))
                    // Dark spires
                    val spires = Path().apply {
                        moveTo(0f, h)
                        lineTo(w * 0.14f, h * 0.44f)
                        lineTo(w * 0.28f, h * 0.72f)
                        lineTo(w * 0.50f, h * 0.38f)
                        lineTo(w * 0.72f, h * 0.70f)
                        lineTo(w * 0.88f, h * 0.46f)
                        lineTo(w, h)
                        close()
                    }
                    drawPath(spires, color = Color(0xFF0C090D))
                }

                // 2: Solar Flare Aura Burst
                2 -> {
                    drawRect(Color(0xFF0A0805))
                    drawCircle(
                        brush = Brush.radialGradient(
                            listOf(Color(0xFFFFF3B0), Color(0xFFFF9F1C), Color(0xFF9A3412), Color.Transparent),
                            center = Offset(cx, cy),
                            radius = w * 0.55f
                        ),
                        radius = w * 0.55f,
                        center = Offset(cx, cy)
                    )
                    // Dramatic centered dark silhouette orb + shoulders
                    drawCircle(Color(0xFF0A0805), radius = w * 0.13f, center = Offset(cx, cy - h * 0.08f))
                    drawOval(
                        color = Color(0xFF0A0805),
                        topLeft = Offset(cx - w * 0.20f, cy + h * 0.06f),
                        size = Size(w * 0.40f, h * 0.46f)
                    )
                }

                // 3: Minimalist Obsidian Signature Cover (monogram drawn in Text overlay)
                3 -> {
                    drawRect(Color(0xFF0B0C10))
                    drawLine(
                        color = primaryAccent.copy(alpha = 0.75f),
                        start = Offset(w * 0.22f, h * 0.78f),
                        end = Offset(w * 0.78f, h * 0.78f),
                        strokeWidth = 2f,
                        cap = StrokeCap.Round
                    )
                }

                // 4: Synthwave Sunset Horizon Grid
                4 -> {
                    drawRect(
                        brush = Brush.verticalGradient(
                            listOf(Color(0xFF1E0B36), Color(0xFF7B2CBF), Color(0xFF10002B))
                        )
                    )
                    drawCircle(
                        brush = Brush.verticalGradient(listOf(Color(0xFFFFD166), Color(0xFFFF006E))),
                        radius = w * 0.28f,
                        center = Offset(cx, h * 0.42f)
                    )
                    // Horizontal grid lines below horizon
                    for (i in 0..4) {
                        val y = h * (0.62f + i * 0.09f)
                        drawLine(Color(0xFF22D3EE).copy(alpha = 0.65f), Offset(0f, y), Offset(w, y), 1.4f)
                    }
                    for (i in -2..2) {
                        drawLine(
                            Color(0xFF22D3EE).copy(alpha = 0.45f),
                            Offset(cx + i * w * 0.08f, h * 0.62f),
                            Offset(cx + i * w * 0.28f, h),
                            1.2f
                        )
                    }
                }

                // 5: Noir Steel Spotlight Crest
                5 -> {
                    drawRect(
                        brush = Brush.radialGradient(
                            listOf(Color(0xFF38BDF8).copy(alpha = 0.48f), Color(0xFF0F172A), Color(0xFF020617)),
                            center = Offset(cx, h * 0.28f),
                            radius = w * 0.75f
                        )
                    )
                    val crest = Path().apply {
                        moveTo(cx, h * 0.16f)
                        lineTo(w * 0.76f, h * 0.34f)
                        lineTo(w * 0.68f, h * 0.72f)
                        lineTo(cx, h * 0.86f)
                        lineTo(w * 0.32f, h * 0.72f)
                        lineTo(w * 0.24f, h * 0.34f)
                        close()
                    }
                    drawPath(crest, color = Color(0xFF1E293B))
                    drawPath(crest, color = Color(0xFF94A3B8), style = Stroke(2f))
                    drawLine(Color(0xFFE2E8F0), Offset(cx, h * 0.24f), Offset(cx, h * 0.76f), 2.4f, StrokeCap.Round)
                }

                // 6: Golden Hour Painterly Horizon
                6 -> {
                    drawRect(
                        brush = Brush.verticalGradient(
                            listOf(Color(0xFFFDE68A), Color(0xFFF59E0B), Color(0xFF78350F))
                        )
                    )
                    drawCircle(Color(0xFFFFFBEB), radius = w * 0.18f, center = Offset(w * 0.68f, h * 0.32f))
                    val hills = Path().apply {
                        moveTo(0f, h)
                        lineTo(0f, h * 0.64f)
                        quadraticTo(w * 0.34f, h * 0.44f, w * 0.62f, h * 0.68f)
                        quadraticTo(w * 0.84f, h * 0.56f, w, h * 0.66f)
                        lineTo(w, h)
                        close()
                    }
                    drawPath(hills, color = Color(0xFF451A03).copy(alpha = 0.85f))
                }

                // 7: Vinyl Record Sleeve
                else -> {
                    drawRect(
                        brush = Brush.linearGradient(
                            listOf(primaryAccent.copy(alpha = 0.88f), Color(0xFF111827))
                        )
                    )
                    drawCircle(Color(0xFF09090B), radius = w * 0.38f, center = Offset(w * 0.62f, cy))
                    drawCircle(Color.White.copy(alpha = 0.2f), radius = w * 0.28f, center = Offset(w * 0.62f, cy), style = Stroke(1.4f))
                    drawCircle(primaryAccent, radius = w * 0.14f, center = Offset(w * 0.62f, cy))
                    drawCircle(Color(0xFF09090B), radius = w * 0.05f, center = Offset(w * 0.62f, cy))
                }
            }
        }

        if (template == 3 && !isPlaying) {
            Text(
                text = monogram,
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                fontStyle = FontStyle.Italic,
                letterSpacing = (-0.5).sp
            )
        }

        if (isPlaying) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.52f)),
                contentAlignment = Alignment.Center
            ) {
                AnimatedEqualizerBars(barColor = Color.White)
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(primaryAccent)
                )
            }
        }
    }
}

@Composable
fun AnimatedEqualizerBars(
    barColor: Color,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "audio_eq_preview")
    val bar1 by transition.animateFloat(
        initialValue = 0.28f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 360, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "eq_b1"
    )
    val bar2 by transition.animateFloat(
        initialValue = 0.95f,
        targetValue = 0.24f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 290, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "eq_b2"
    )
    val bar3 by transition.animateFloat(
        initialValue = 0.38f,
        targetValue = 0.92f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 420, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "eq_b3"
    )

    Row(
        modifier = modifier.height(18.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        listOf(bar1, bar2, bar3).forEach { frac ->
            Box(
                modifier = Modifier
                    .width(3.5.dp)
                    .height((18f * frac).dp)
                    .clip(CircleShape)
                    .background(barColor)
            )
        }
    }
}
