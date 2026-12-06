package com.kimo.core.motion

import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import android.graphics.RectF
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.kimo.core.model.EditorProject
import com.kimo.core.timeline.TimelineEngine
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

data class MotionRecipeFrameState(
    val recipeId: String? = null,
    val category: MotionRecipeCategory? = null,
    val index: Int = 0,
    val scaleX: Float = 1f,
    val scaleY: Float = 1f,
    val translateXFraction: Float = 0f,
    val translateYFraction: Float = 0f,
    val rotationDegrees: Float = 0f,
    val alpha: Float = 1f,
    val blurDp: Float = 0f,
    val revealFraction: Float = 1f,
    val accentProgress: Float = 0f,
    val primaryHex: Long = 0xFF38BDF8L,
    val secondaryHex: Long = 0xFFA855F7L
) {
    companion object {
        val Identity = MotionRecipeFrameState()
    }
}

object MotionRecipeEngine {

    fun evaluateRecipeFrame(
        recipeId: String?,
        progress: Float,
        intensity: Float = 0.85f,
        speed: Float = 1.0f
    ): MotionRecipeFrameState {
        val spec = MotionRecipeCatalog.findById(recipeId) ?: return MotionRecipeFrameState.Identity
        val amt = intensity.coerceIn(0.05f, 1.5f)
        val spd = speed.coerceIn(0.25f, 3.0f)
        val rawT = progress.coerceIn(0f, 1f)
        val phase = (rawT * spd) % 1f
        val entryT = (rawT * spd * 2.2f).coerceIn(0f, 1f)
        val smoothEntry = 1f - (1f - entryT) * (1f - entryT) * (1f - entryT)
        val wave = sin(phase * 2.0 * PI).toFloat()
        val cosine = cos(phase * 2.0 * PI).toFloat()

        var sx = 1f
        var sy = 1f
        var tx = 0f
        var ty = 0f
        var rot = 0f
        var alpha = 1f
        var blur = 0f
        var reveal = 1f

        when (spec.id) {
            // Kinetic Text & Subtitles (1..14)
            "recipe_01_kinetic_slam" -> {
                sx = 1f + (1f - smoothEntry) * 0.55f * amt
                sy = sx
                alpha = (entryT * 1.4f).coerceIn(0.25f, 1f)
            }
            "recipe_02_typewriter_pulse" -> {
                reveal = (0.15f + 0.85f * entryT).coerceIn(0f, 1f)
                sx = 1f + 0.03f * amt * abs(wave)
                sy = sx
            }
            "recipe_03_karaoke_highlighter" -> {
                reveal = smoothEntry
                ty = -0.015f * amt * sin(entryT * PI).toFloat()
            }
            "recipe_04_elastic_drop" -> {
                val spring = 1f - cos(entryT * 3.5f * PI).toFloat() * (1f - entryT)
                ty = -0.14f * amt * (1f - spring)
                sx = 1f + 0.08f * amt * abs(1f - spring)
                sy = 1f - 0.05f * amt * abs(1f - spring)
            }
            "recipe_05_split_curtain_reveal" -> {
                reveal = smoothEntry
                sx = 0.94f + 0.06f * smoothEntry
                sy = sx
            }
            "recipe_06_glitch_scramble" -> {
                val burst = if (phase < 0.22f || (phase > 0.62f && phase < 0.72f)) 1f else 0f
                tx = burst * 0.028f * amt * sin(phase * 58f)
                ty = burst * 0.014f * amt * cos(phase * 42f)
                rot = burst * 1.8f * amt * wave
            }
            "recipe_07_arch_marquee" -> {
                tx = 0.06f * amt * wave
                ty = -0.025f * amt * abs(cosine)
            }
            "recipe_08_underline_swipe" -> {
                reveal = smoothEntry
                ty = (1f - smoothEntry) * 0.03f * amt
            }
            "recipe_09_staggered_stack" -> {
                ty = (1f - smoothEntry) * 0.08f * amt
                alpha = (0.35f + 0.65f * smoothEntry).coerceIn(0f, 1f)
            }
            "recipe_10_box_wipe_headline" -> {
                reveal = smoothEntry
                tx = (1f - smoothEntry) * -0.05f * amt
            }
            "recipe_11_editorial_spread" -> {
                sx = 0.94f + 0.08f * smoothEntry * amt
                sy = 0.94f + 0.08f * smoothEntry * amt
                alpha = (0.3f + 0.7f * smoothEntry).coerceIn(0f, 1f)
            }
            "recipe_12_neon_flicker" -> {
                val flicker = if (phase < 0.18f) (0.45f + 0.55f * abs(sin(phase * 45f))) else (0.85f + 0.15f * abs(wave))
                alpha = flicker.coerceIn(0.35f, 1f)
                sx = 1f + 0.03f * amt * abs(wave)
                sy = sx
            }
            "recipe_13_pill_badge_pop" -> {
                val overshoot = sin(entryT * PI).toFloat() * 0.16f * amt
                sx = (0.72f + 0.28f * smoothEntry + overshoot).coerceAtLeast(0.4f)
                sy = sx
            }
            "recipe_14_whisper_blur_in" -> {
                blur = (1f - smoothEntry) * 6f * amt
                alpha = (0.3f + 0.7f * smoothEntry).coerceIn(0f, 1f)
            }

            // 2.5D & Camera Motion (15..30)
            "recipe_15_dolly_push_in" -> {
                sx = 1f + 0.22f * rawT * amt
                sy = sx
            }
            "recipe_16_dolly_pull_out" -> {
                sx = (1f + 0.24f * (1f - rawT) * amt).coerceAtLeast(1f)
                sy = sx
            }
            "recipe_17_whip_pan_left" -> {
                sx = 1.14f + 0.06f * amt
                sy = sx
                tx = (0.10f - 0.20f * smoothEntry) * amt
                blur = sin(entryT * PI).toFloat() * 4f * amt
            }
            "recipe_18_whip_pan_right" -> {
                sx = 1.14f + 0.06f * amt
                sy = sx
                tx = (-0.10f + 0.20f * smoothEntry) * amt
                blur = sin(entryT * PI).toFloat() * 4f * amt
            }
            "recipe_19_orbit_tilt_25d" -> {
                sx = 1.10f + 0.06f * amt
                sy = sx
                tx = 0.04f * amt * wave
                ty = 0.025f * amt * cosine
                rot = 3.2f * amt * wave
            }
            "recipe_20_handheld_breathe" -> {
                sx = 1.06f + 0.03f * amt * (1f + wave) * 0.5f
                sy = sx
                tx = 0.016f * amt * sin(phase * 2.0 * PI).toFloat()
                ty = 0.018f * amt * cos(phase * 3.0 * PI).toFloat()
                rot = 1.4f * amt * sin(phase * 2.0 * PI).toFloat()
            }
            "recipe_21_crash_zoom" -> {
                val burst = (entryT * entryT)
                sx = 1f + 0.42f * amt * sin(burst * PI * 0.5).toFloat()
                sy = sx
                rot = -1.5f * amt * sin(entryT * PI).toFloat()
            }
            "recipe_22_dutch_cant" -> {
                sx = 1.14f
                sy = 1.14f
                rot = -6.5f * amt + 13f * amt * smoothEntry
            }
            "recipe_23_vertigo_zolly" -> {
                sx = 1.24f - 0.22f * rawT * amt
                sy = sx
                ty = (0.04f * (0.5f - rawT)) * amt
            }
            "recipe_24_crane_rise" -> {
                sx = 1.14f
                sy = 1.14f
                ty = (0.07f - 0.14f * rawT) * amt
            }
            "recipe_25_crane_drop" -> {
                sx = 1.14f
                sy = 1.14f
                ty = (-0.07f + 0.14f * rawT) * amt
            }
            "recipe_26_parallax_deck" -> {
                sx = 1.12f
                sy = 1.12f
                tx = (-0.05f + 0.10f * rawT) * amt
                rot = 2.2f * amt * wave
            }
            "recipe_27_shutter_snap_shake" -> {
                val decay = (1f - phase).coerceIn(0f, 1f)
                sx = 1.10f + 0.04f * amt * decay
                sy = sx
                tx = 0.03f * amt * decay * sin(phase * 42f)
                ty = 0.03f * amt * decay * cos(phase * 36f)
                rot = 3.2f * amt * decay * sin(phase * 30f)
            }
            "recipe_28_rack_focus_glide" -> {
                blur = (1f - smoothEntry) * 8f * amt
                sx = 1.0f + 0.10f * rawT * amt
                sy = sx
            }
            "recipe_29_cinema_roll_360" -> {
                sx = 1.16f
                sy = 1.16f
                rot = 12f * amt * wave
            }
            "recipe_30_viewfinder_lock" -> {
                sx = 1.03f + 0.04f * amt * smoothEntry
                sy = sx
            }

            // UI & Device Mockups (31..44)
            "recipe_31_phone_bezel_frame" -> {
                sx = 0.90f + 0.02f * amt * wave
                sy = sx
            }
            "recipe_32_browser_window_chrome" -> {
                sx = 0.92f
                sy = 0.92f
                ty = 0.02f * amt * (1f - smoothEntry)
            }
            "recipe_33_notification_banner" -> {
                ty = (1f - smoothEntry) * 0.02f * amt
                sx = 1f + 0.02f * amt * smoothEntry
                sy = sx
            }
            "recipe_34_chat_bubble_reply" -> {
                sx = 1f + 0.03f * amt * sin(entryT * PI).toFloat()
                sy = sx
            }
            "recipe_35_reels_hud_chrome" -> {
                sx = 1f
                sy = 1f
            }
            "recipe_36_spotlight_cursor" -> {
                sx = 1f + 0.05f * amt * smoothEntry
                sy = sx
            }
            "recipe_37_lower_third_glass" -> {
                reveal = smoothEntry
            }
            "recipe_38_search_bar_reveal" -> {
                reveal = smoothEntry
            }
            "recipe_39_split_compare_wiper" -> {
                reveal = 0.2f + 0.6f * (0.5f + 0.5f * wave)
            }
            "recipe_40_live_badge_pulse" -> {
                sx = 1f + 0.02f * amt * abs(wave)
                sy = sx
            }
            "recipe_41_chapter_progress_bar" -> {
                reveal = phase
            }
            "recipe_42_tag_chip_carousel" -> {
                tx = 0.02f * amt * wave
            }
            "recipe_43_pip_floating_card" -> {
                sx = 0.88f + 0.03f * amt * abs(wave)
                sy = sx
                rot = 2.5f * amt * wave
            }
            "recipe_44_app_dock_bounce" -> {
                ty = -abs(sin(phase * 2f * PI).toFloat()) * 0.03f * amt
            }

            // Data, Math & Audio Graphics (45..60)
            "recipe_45_audio_eq_16band",
            "recipe_46_waveform_ribbon",
            "recipe_50_vinyl_beat_disc",
            "recipe_53_bpm_metronome_tick",
            "recipe_56_bass_shock_ring",
            "recipe_58_frequency_VU_meter" -> {
                val beat = abs(sin(phase * 3f * PI).toFloat())
                sx = 1f + 0.035f * amt * beat
                sy = sx
            }
            else -> {
                sx = 1f + 0.04f * amt * smoothEntry
                sy = sx
            }
        }

        return MotionRecipeFrameState(
            recipeId = spec.id,
            category = spec.category,
            index = spec.index,
            scaleX = sx,
            scaleY = sy,
            translateXFraction = tx,
            translateYFraction = ty,
            rotationDegrees = rot,
            alpha = alpha,
            blurDp = blur,
            revealFraction = reveal,
            accentProgress = phase,
            primaryHex = spec.primaryHex,
            secondaryHex = spec.secondaryHex
        )
    }

    /**
     * Live Compose Canvas overlay for Motion Recipe HUD, UI mockups, highlight bars,
     * data gauges, and waveform/EQ graphics — shared identically between live Studio canvas
     * and the 2-column vertical live preview grid cards!
     */
    fun DrawScope.drawMotionRecipeOverlay(
        state: MotionRecipeFrameState,
        intensity: Float = 0.85f,
        label: String = ""
    ) {
        val spec = MotionRecipeCatalog.findById(state.recipeId) ?: return
        val w = size.width
        val h = size.height
        val minDim = size.minDimension.coerceAtLeast(1f)
        val pColor = Color(state.primaryHex)
        val sColor = Color(state.secondaryHex)
        val t = state.accentProgress
        val amt = intensity.coerceIn(0.1f, 1.5f)
        val strokeW = (minDim * 0.016f).coerceIn(1.5f, 6f)

        when (spec.category) {
            MotionRecipeCategory.KINETIC_TEXT -> {
                when (spec.id) {
                    "recipe_03_karaoke_highlighter", "recipe_08_underline_swipe", "recipe_10_box_wipe_headline" -> {
                        val barW = w * 0.58f * state.revealFraction.coerceIn(0.15f, 1f)
                        val barH = (minDim * 0.045f).coerceAtLeast(3f)
                        drawRoundRect(
                            color = pColor.copy(alpha = 0.65f),
                            topLeft = Offset((w - barW) * 0.5f, h * 0.72f),
                            size = Size(barW, barH),
                            cornerRadius = CornerRadius(barH * 0.5f)
                        )
                    }
                    "recipe_05_split_curtain_reveal" -> {
                        val inset = w * 0.14f * (1f - state.revealFraction)
                        drawLine(
                            color = pColor.copy(alpha = 0.85f),
                            start = Offset(w * 0.14f + inset, h * 0.25f),
                            end = Offset(w * 0.14f + inset, h * 0.75f),
                            strokeWidth = strokeW,
                            cap = StrokeCap.Round
                        )
                        drawLine(
                            color = sColor.copy(alpha = 0.85f),
                            start = Offset(w * 0.86f - inset, h * 0.25f),
                            end = Offset(w * 0.86f - inset, h * 0.75f),
                            strokeWidth = strokeW,
                            cap = StrokeCap.Round
                        )
                    }
                    else -> {
                        val pad = minDim * 0.12f
                        val cornerLen = minDim * 0.08f
                        drawLine(pColor.copy(alpha = 0.75f), Offset(pad, pad), Offset(pad + cornerLen, pad), strokeW, StrokeCap.Round)
                        drawLine(pColor.copy(alpha = 0.75f), Offset(pad, pad), Offset(pad, pad + cornerLen), strokeW, StrokeCap.Round)
                        drawLine(sColor.copy(alpha = 0.75f), Offset(w - pad - cornerLen, h - pad), Offset(w - pad, h - pad), strokeW, StrokeCap.Round)
                        drawLine(sColor.copy(alpha = 0.75f), Offset(w - pad, h - pad - cornerLen), Offset(w - pad, h - pad), strokeW, StrokeCap.Round)
                    }
                }
            }

            MotionRecipeCategory.CAMERA_25D -> {
                val margin = minDim * 0.08f
                val bLen = minDim * 0.10f
                val bracketColor = pColor.copy(alpha = 0.82f)
                // Viewfinder brackets
                drawLine(bracketColor, Offset(margin, margin), Offset(margin + bLen, margin), strokeW, StrokeCap.Round)
                drawLine(bracketColor, Offset(margin, margin), Offset(margin, margin + bLen), strokeW, StrokeCap.Round)
                drawLine(bracketColor, Offset(w - margin - bLen, margin), Offset(w - margin, margin), strokeW, StrokeCap.Round)
                drawLine(bracketColor, Offset(w - margin, margin), Offset(w - margin, margin + bLen), strokeW, StrokeCap.Round)
                drawLine(bracketColor, Offset(margin, h - margin), Offset(margin + bLen, h - margin), strokeW, StrokeCap.Round)
                drawLine(bracketColor, Offset(margin, h - margin - bLen), Offset(margin, h - margin), strokeW, StrokeCap.Round)
                drawLine(bracketColor, Offset(w - margin - bLen, h - margin), Offset(w - margin, h - margin), strokeW, StrokeCap.Round)
                drawLine(bracketColor, Offset(w - margin, h - margin - bLen), Offset(w - margin, h - margin), strokeW, StrokeCap.Round)

                if (spec.id == "recipe_30_viewfinder_lock") {
                    drawCircle(
                        color = Color(0xFFEF4444).copy(alpha = 0.55f + 0.45f * abs(sin(t * PI * 2f).toFloat())),
                        radius = (minDim * 0.03f).coerceAtLeast(3f),
                        center = Offset(margin + bLen * 0.4f, margin + bLen * 0.45f)
                    )
                } else {
                    // Subtle center horizon reticle
                    val cx = w * 0.5f
                    val cy = h * 0.5f
                    val r = minDim * 0.055f
                    drawCircle(
                        color = sColor.copy(alpha = 0.45f),
                        radius = r,
                        center = Offset(cx, cy),
                        style = Stroke(width = strokeW * 0.7f)
                    )
                }
            }

            MotionRecipeCategory.UI_MOCKUPS -> {
                when (spec.id) {
                    "recipe_31_phone_bezel_frame" -> {
                        val inset = minDim * 0.06f
                        drawRoundRect(
                            color = pColor.copy(alpha = 0.85f),
                            topLeft = Offset(inset, inset),
                            size = Size(w - inset * 2f, h - inset * 2f),
                            cornerRadius = CornerRadius(minDim * 0.12f),
                            style = Stroke(width = strokeW * 1.15f)
                        )
                        drawRoundRect(
                            color = Color.Black.copy(alpha = 0.7f),
                            topLeft = Offset(w * 0.36f, inset + minDim * 0.03f),
                            size = Size(w * 0.28f, minDim * 0.045f),
                            cornerRadius = CornerRadius(minDim * 0.03f)
                        )
                    }
                    "recipe_33_notification_banner", "recipe_34_chat_bubble_reply", "recipe_38_search_bar_reveal" -> {
                        val drop = (1f - sin((t * 1.5f).coerceIn(0f, 1f) * PI * 0.5f).toFloat()) * minDim * 0.12f
                        val pillW = w * 0.74f
                        val pillH = (h * 0.16f).coerceAtLeast(18f)
                        val topY = h * 0.11f - drop
                        drawRoundRect(
                            color = Color(0xCC0F172A),
                            topLeft = Offset((w - pillW) * 0.5f, topY),
                            size = Size(pillW, pillH),
                            cornerRadius = CornerRadius(pillH * 0.45f)
                        )
                        drawCircle(
                            color = pColor,
                            radius = pillH * 0.24f,
                            center = Offset((w - pillW) * 0.5f + pillH * 0.45f, topY + pillH * 0.5f)
                        )
                    }
                    "recipe_39_split_compare_wiper" -> {
                        val x = w * state.revealFraction.coerceIn(0.15f, 0.85f)
                        drawLine(
                            color = Color.White.copy(alpha = 0.92f),
                            start = Offset(x, 0f),
                            end = Offset(x, h),
                            strokeWidth = strokeW
                        )
                        drawCircle(
                            color = pColor,
                            radius = minDim * 0.055f,
                            center = Offset(x, h * 0.5f)
                        )
                    }
                    "recipe_40_live_badge_pulse" -> {
                        val pulse = 0.6f + 0.4f * abs(sin(t * PI * 2f).toFloat())
                        val bw = minDim * 0.28f
                        val bh = minDim * 0.11f
                        drawRoundRect(
                            color = Color(0xFFEF4444).copy(alpha = 0.92f),
                            topLeft = Offset(minDim * 0.08f, minDim * 0.08f),
                            size = Size(bw, bh),
                            cornerRadius = CornerRadius(bh * 0.5f)
                        )
                        drawCircle(
                            color = Color.White.copy(alpha = pulse),
                            radius = bh * 0.22f,
                            center = Offset(minDim * 0.08f + bh * 0.45f, minDim * 0.08f + bh * 0.5f)
                        )
                    }
                    else -> {
                        // Sleek frosted lower-third accent bar
                        val cardW = w * 0.72f * state.revealFraction.coerceIn(0.2f, 1f)
                        val cardH = (h * 0.14f).coerceAtLeast(14f)
                        val left = w * 0.14f
                        val top = h * 0.75f
                        drawRoundRect(
                            color = Color(0xB8090B10),
                            topLeft = Offset(left, top),
                            size = Size(cardW, cardH),
                            cornerRadius = CornerRadius(cardH * 0.35f)
                        )
                        drawRect(
                            color = pColor,
                            topLeft = Offset(left, top + cardH * 0.18f),
                            size = Size((strokeW * 1.4f).coerceAtLeast(3f), cardH * 0.64f)
                        )
                    }
                }
            }

            MotionRecipeCategory.DATA_MATH_AUDIO -> {
                when (spec.id) {
                    "recipe_45_audio_eq_16band", "recipe_48_kpi_bar_chart", "recipe_58_frequency_VU_meter" -> {
                        val barCount = 14
                        val totalW = w * 0.78f
                        val startX = (w - totalW) * 0.5f
                        val barSlot = totalW / barCount
                        val barW = barSlot * 0.58f
                        val baseY = h * 0.84f
                        val maxBarH = h * 0.28f * amt.coerceIn(0.5f, 1.3f)
                        for (i in 0 until barCount) {
                            val norm = 0.25f + 0.75f * abs(sin(t * PI * 2.0 + i * 0.65).toFloat())
                            val bh = (maxBarH * norm).coerceAtLeast(4f)
                            drawRoundRect(
                                color = if (i % 2 == 0) pColor.copy(alpha = 0.88f) else sColor.copy(alpha = 0.88f),
                                topLeft = Offset(startX + i * barSlot, baseY - bh),
                                size = Size(barW, bh),
                                cornerRadius = CornerRadius(barW * 0.5f)
                            )
                        }
                    }
                    "recipe_46_waveform_ribbon", "recipe_49_spline_trend_line", "recipe_51_sine_oscilloscope" -> {
                        val path = Path()
                        val steps = 36
                        val startX = w * 0.08f
                        val spanW = w * 0.84f
                        val midY = h * 0.76f
                        val amp = h * 0.09f * amt
                        for (i in 0..steps) {
                            val fx = i / steps.toFloat()
                            val px = startX + fx * spanW
                            val py = midY + sin(fx * PI * 4.0 + t * PI * 4.0).toFloat() * amp
                            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                        }
                        drawPath(
                            path = path,
                            color = pColor.copy(alpha = 0.92f),
                            style = Stroke(width = strokeW * 1.15f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }
                    "recipe_55_golden_grid_guides" -> {
                        val gx1 = w / 3f
                        val gx2 = w * 2f / 3f
                        val gy1 = h / 3f
                        val gy2 = h * 2f / 3f
                        val c = pColor.copy(alpha = 0.55f)
                        drawLine(c, Offset(gx1, 0f), Offset(gx1, h), strokeW * 0.65f)
                        drawLine(c, Offset(gx2, 0f), Offset(gx2, h), strokeW * 0.65f)
                        drawLine(c, Offset(0f, gy1), Offset(w, gy1), strokeW * 0.65f)
                        drawLine(c, Offset(0f, gy2), Offset(w, gy2), strokeW * 0.65f)
                    }
                    else -> {
                        val radius = minDim * 0.22f
                        val cx = w * 0.5f
                        val cy = h * 0.5f
                        drawCircle(
                            color = sColor.copy(alpha = 0.28f),
                            radius = radius,
                            center = Offset(cx, cy),
                            style = Stroke(width = strokeW)
                        )
                        drawArc(
                            color = pColor.copy(alpha = 0.9f),
                            startAngle = -90f + t * 180f,
                            sweepAngle = 220f * (0.4f + 0.6f * abs(sin(t * PI).toFloat())),
                            useCenter = false,
                            topLeft = Offset(cx - radius, cy - radius),
                            size = Size(radius * 2f, radius * 2f),
                            style = Stroke(width = strokeW * 1.2f, cap = StrokeCap.Round)
                        )
                    }
                }
            }
        }
    }

    /**
     * Hardware export parity: draws active Motion Recipe graphics directly onto Android Canvas
     * for Media3 Transformer BitmapOverlay burn-in.
     */
    fun drawMotionRecipeToAndroidCanvas(
        canvas: AndroidCanvas,
        width: Float,
        height: Float,
        recipeId: String?,
        localUs: Long,
        clipDurationUs: Long,
        intensity: Float = 0.85f,
        speed: Float = 1.0f
    ) {
        val spec = MotionRecipeCatalog.findById(recipeId) ?: return
        val progress = (localUs.toFloat() / clipDurationUs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
        val state = evaluateRecipeFrame(recipeId, progress, intensity, speed)
        val minDim = minOf(width, height).coerceAtLeast(1f)
        val strokeW = (minDim * 0.012f).coerceIn(2f, 12f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = state.primaryHex.toInt()
            strokeWidth = strokeW
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val secColor = state.secondaryHex.toInt()
        val t = state.accentProgress

        when (spec.category) {
            MotionRecipeCategory.KINETIC_TEXT -> {
                paint.style = Paint.Style.FILL
                paint.alpha = 180
                val barW = width * 0.56f * state.revealFraction.coerceIn(0.15f, 1f)
                val barH = (minDim * 0.032f).coerceAtLeast(6f)
                val rect = RectF((width - barW) * 0.5f, height * 0.72f, (width + barW) * 0.5f, height * 0.72f + barH)
                canvas.drawRoundRect(rect, barH * 0.5f, barH * 0.5f, paint)
            }
            MotionRecipeCategory.CAMERA_25D -> {
                paint.style = Paint.Style.STROKE
                paint.alpha = 210
                val m = minDim * 0.07f
                val b = minDim * 0.09f
                canvas.drawLine(m, m, m + b, m, paint)
                canvas.drawLine(m, m, m, m + b, paint)
                canvas.drawLine(width - m - b, m, width - m, m, paint)
                canvas.drawLine(width - m, m, width - m, m + b, paint)
                canvas.drawLine(m, height - m, m + b, height - m, paint)
                canvas.drawLine(m, height - m - b, m, height - m, paint)
                canvas.drawLine(width - m - b, height - m, width - m, height - m, paint)
                canvas.drawLine(width - m, height - m - b, width - m, height - m, paint)
            }
            MotionRecipeCategory.UI_MOCKUPS -> {
                paint.style = Paint.Style.STROKE
                paint.alpha = 215
                val inset = minDim * 0.055f
                val r = minDim * 0.08f
                canvas.drawRoundRect(RectF(inset, inset, width - inset, height - inset), r, r, paint)
            }
            MotionRecipeCategory.DATA_MATH_AUDIO -> {
                if (spec.id.contains("eq") || spec.id.contains("kpi") || spec.id.contains("VU")) {
                    paint.style = Paint.Style.FILL
                    val count = 14
                    val totalW = width * 0.76f
                    val startX = (width - totalW) * 0.5f
                    val slot = totalW / count
                    val bw = slot * 0.56f
                    val baseY = height * 0.85f
                    val maxH = height * 0.24f * intensity.coerceIn(0.4f, 1.3f)
                    for (i in 0 until count) {
                        paint.color = if (i % 2 == 0) state.primaryHex.toInt() else secColor
                        paint.alpha = 225
                        val norm = 0.25f + 0.75f * abs(sin(t * PI * 2.0 + i * 0.65).toFloat())
                        val bh = (maxH * norm).coerceAtLeast(8f)
                        val rect = RectF(startX + i * slot, baseY - bh, startX + i * slot + bw, baseY)
                        canvas.drawRoundRect(rect, bw * 0.5f, bw * 0.5f, paint)
                    }
                } else {
                    paint.style = Paint.Style.STROKE
                    paint.alpha = 230
                    val path = AndroidPath()
                    val steps = 36
                    val startX = width * 0.08f
                    val spanW = width * 0.84f
                    val midY = height * 0.78f
                    val amp = height * 0.08f * intensity.coerceIn(0.4f, 1.4f)
                    for (i in 0..steps) {
                        val fx = i / steps.toFloat()
                        val px = startX + fx * spanW
                        val py = midY + sin(fx * PI * 4.0 + t * PI * 4.0).toFloat() * amp
                        if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                    }
                    canvas.drawPath(path, paint)
                }
            }
        }
        // Subtle safety clamp check to keep AndroidColor referenced cleanly
        if (paint.alpha < 0) paint.color = AndroidColor.WHITE
    }

    fun applyMotionRecipeToClip(
        project: EditorProject,
        trackId: String,
        clipId: String,
        recipeId: String?
    ): EditorProject {
        val spec = MotionRecipeCatalog.findById(recipeId)
        val updatedTracks = project.tracks.map { track ->
            if (track.id != trackId || track.locked) track
            else track.copy(
                clips = track.clips.map { clip ->
                    if (clip.id != clipId) clip
                    else clip.copy(
                        motionRecipeId = spec?.id,
                        motionRecipeIntensity = spec?.defaultIntensity ?: clip.motionRecipeIntensity,
                        motionRecipeSpeed = spec?.defaultSpeed ?: clip.motionRecipeSpeed
                    )
                }
            )
        }
        return project.copy(tracks = updatedTracks)
    }

    fun updateMotionRecipeParams(
        project: EditorProject,
        trackId: String,
        clipId: String,
        intensity: Float,
        speed: Float
    ): EditorProject {
        val updatedTracks = project.tracks.map { track ->
            if (track.id != trackId || track.locked) track
            else track.copy(
                clips = track.clips.map { clip ->
                    if (clip.id != clipId) clip
                    else clip.copy(
                        motionRecipeIntensity = intensity.coerceIn(0.1f, 1.5f),
                        motionRecipeSpeed = speed.coerceIn(0.25f, 3.0f)
                    )
                }
            )
        }
        return project.copy(tracks = updatedTracks)
    }
}
