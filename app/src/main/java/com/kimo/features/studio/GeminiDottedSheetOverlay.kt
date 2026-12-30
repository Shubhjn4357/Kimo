package com.kimo.features.studio

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import com.kimo.core.ui.icons.AppIcons
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin

@Immutable
data class CanvasAiOverlayState(
    val isWorking: Boolean = false,
    val title: String = "Gemini AI",
    val statusHint: String = "Working on your edit…",
    val canCancel: Boolean = true
)

private val GeminiBlue = Color(0xFF4C8DF6)
private val GeminiCyan = Color(0xFF38BDF8)
private val GeminiViolet = Color(0xFF9B72CB)
private val GeminiRose = Color(0xFFD96570)

/**
 * Luminous Gemini-style multi-color dotted-sheet wave shimmer layered directly over the video canvas
 * whenever Gemini AI is analyzing, styling typography, polishing captions, or planning edits.
 *
 * Uses a single allocation-free Compose [Canvas] draw pass for smooth 60–120fps rendering.
 */
@Composable
fun GeminiDottedSheetOverlay(
    state: CanvasAiOverlayState,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = state.isWorking,
        enter = fadeIn(animationSpec = tween(220)),
        exit = fadeOut(animationSpec = tween(320)) + scaleOut(targetScale = 1.03f, animationSpec = tween(320)),
        modifier = modifier
    ) {
        val infinite = rememberInfiniteTransition(label = "gemini_dotted_sheet")
        val wavePhase by infinite.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "wave_phase"
        )
        val huePhase by infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "hue_phase"
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF060811).copy(alpha = 0.34f))
                .testTag("gemini_dotted_sheet_overlay")
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                if (w <= 0f || h <= 0f) return@Canvas

                val spacingPx = 11.dp.toPx().coerceAtLeast(16f)
                val baseRadius = 1.25.dp.toPx()
                val maxRadiusBoost = 2.05.dp.toPx()
                val cols = (w / spacingPx).toInt().coerceAtLeast(1)
                val rows = (h / spacingPx).toInt().coerceAtLeast(1)
                val offsetX = (w - (cols - 1) * spacingPx) * 0.5f
                val offsetY = (h - (rows - 1) * spacingPx) * 0.5f
                val centerX = w * 0.5f
                val centerY = h * 0.48f
                val maxDist = hypot(centerX, centerY).coerceAtLeast(1f)

                for (r in 0 until rows) {
                    val y = offsetY + r * spacingPx
                    val ny = y / h
                    for (c in 0 until cols) {
                        val x = offsetX + c * spacingPx
                        val nx = x / w

                        // Diagonal traveling crest + subtle radial breathing ripple
                        val diag = (nx * 1.15f + ny * 0.95f) * (2.0 * PI).toFloat()
                        val distNorm = hypot(x - centerX, y - centerY) / maxDist
                        val primaryWave = (sin(diag - wavePhase) + 1f) * 0.5f
                        val radialRipple = (sin(distNorm * 7.2f - wavePhase * 1.35f) + 1f) * 0.5f
                        val energy = (primaryWave * 0.68f + radialRipple * 0.32f).pow(1.65f)

                        // Smoothly cycle across Gemini multi-hue spectrum
                        val colorPos = ((nx * 0.55f + ny * 0.45f + huePhase) % 1f + 1f) % 1f
                        val dotColor = sampleGeminiSpectrum(colorPos)

                        val dotAlpha = (0.14f + energy * 0.80f).coerceIn(0.12f, 0.95f)
                        val dotRadius = baseRadius + energy * maxRadiusBoost

                        // Soft luminous halo on wave crest dots
                        if (energy > 0.52f) {
                            drawCircle(
                                color = dotColor.copy(alpha = (energy - 0.52f) * 0.42f),
                                radius = dotRadius * 2.25f,
                                center = Offset(x, y)
                            )
                        }
                        drawCircle(
                            color = dotColor.copy(alpha = dotAlpha),
                            radius = dotRadius,
                            center = Offset(x, y)
                        )
                    }
                }
            }

            // Minimalist floating Gemini status pill with single Cancel action
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color(0xFF0C101B).copy(alpha = 0.88f),
                border = BorderStroke(
                    width = 1.dp,
                    brush = Brush.horizontalGradient(
                        listOf(GeminiBlue, GeminiViolet, GeminiRose, GeminiCyan)
                    )
                ),
                shadowElevation = 10.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    listOf(GeminiBlue, GeminiViolet, GeminiRose)
                                )
                            )
                    ) {
                        Icon(
                            imageVector = AppIcons.Sparkle,
                            contentDescription = "Gemini AI active",
                            tint = Color.White,
                            modifier = Modifier.size(15.dp)
                        )
                    }

                    Text(
                        text = state.statusHint.ifBlank { state.title },
                        color = Color(0xFFF4F6FA),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )

                    if (state.canCancel) {
                        Spacer(Modifier.width(2.dp))
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable(onClick = onCancel)
                                .testTag("ai_canvas_cancel_btn")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .heightIn(min = 36.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(Color.White.copy(alpha = 0.10f))
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = AppIcons.Close,
                                    contentDescription = "Cancel AI action",
                                    tint = Color.White.copy(alpha = 0.88f),
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "Stop",
                                    color = Color.White.copy(alpha = 0.92f),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun sampleGeminiSpectrum(t: Float): Color {
    return when {
        t < 0.25f -> lerp(GeminiBlue, GeminiCyan, t / 0.25f)
        t < 0.50f -> lerp(GeminiCyan, GeminiViolet, (t - 0.25f) / 0.25f)
        t < 0.75f -> lerp(GeminiViolet, GeminiRose, (t - 0.50f) / 0.25f)
        else -> lerp(GeminiRose, GeminiBlue, (t - 0.75f) / 0.25f)
    }
}
