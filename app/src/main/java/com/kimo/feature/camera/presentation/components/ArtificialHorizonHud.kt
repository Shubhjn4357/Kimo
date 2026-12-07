package com.kimo.feature.camera.presentation.components

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.roundToInt

private val LevelEmerald = Color(0xFF4ADE80)
private val HorizonLockAmber = Color(0xFFFACC15)

/**
 * Zero-recomposition Live Artificial Horizon HUD overlay engineered for Gyroscopic Horizon Lock:
 * - Reads [rollDegreesState] directly inside the Canvas draw phase so tilting at 60–120Hz causes
 *   ZERO parent or Canvas recompositions.
 * - Fixed outer phone-chassis reference wings + center dot frame a live rotating artificial horizon
 *   with zenith ticks that stays visually parallel to the real-world horizon.
 * - Turns emerald green (`#4ADE80`) when dead-level (`|roll| <= 1.2°`) with a subtle `CLOCK_TICK`
 *   haptic pulse, warm gold (`#FACC15`) while Horizon Lock is actively compensating, and white otherwise.
 * - Compact tabular monospace degree pill (`0°`, `+12°`, `-8°`) recomposes ONLY when the rounded
 *   integer degree actually changes.
 */
@Composable
fun ArtificialHorizonHud(
    rollDegreesState: State<Float>,
    cardinalRotationProvider: () -> Float = { 0f },
    isHorizonLocked: Boolean,
    hapticsEnabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current

    // Recompose the numeric readout badge ONLY when rounded integer degree changes
    val roundedDeg by remember(rollDegreesState) {
        derivedStateOf { rollDegreesState.value.roundToInt().coerceIn(-180, 180) }
    }
    val isDeadLevel by remember(rollDegreesState) {
        derivedStateOf { abs(rollDegreesState.value) <= LEVEL_TOLERANCE_DEG }
    }

    // Tactile CLOCK_TICK pulse when crossing into dead-level
    LaunchedEffect(isDeadLevel, hapticsEnabled) {
        if (isDeadLevel && hapticsEnabled) {
            runCatching { view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
        }
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.testTag("artificial_horizon_hud")
    ) {
        Canvas(
            modifier = Modifier
                .size(172.dp)
                .testTag("camera_horizon_level_overlay")
        ) {
            val rollDeg = rollDegreesState.value
            val cardinalDeg = cardinalRotationProvider()
            val levelNow = abs(rollDeg) <= LEVEL_TOLERANCE_DEG

            val activeColor = when {
                levelNow -> LevelEmerald
                isHorizonLocked -> HorizonLockAmber
                else -> Color.White.copy(alpha = 0.92f)
            }
            val chassisColor = when {
                levelNow -> LevelEmerald.copy(alpha = 0.85f)
                else -> Color.White.copy(alpha = 0.48f)
            }
            val shadowColor = Color.Black.copy(alpha = 0.48f)

            val cx = size.width * 0.5f
            val cy = size.height * 0.5f
            val innerGap = 11.dp.toPx()
            val wingOuter = size.minDimension * 0.27f
            val tickInner = wingOuter + 8.dp.toPx()
            val tickOuter = wingOuter + 20.dp.toPx()
            val strokePx = if (levelNow) 2.2.dp.toPx() else 1.75.dp.toPx()
            val shadowStroke = strokePx + 1.8.dp.toPx()

            rotate(degrees = cardinalDeg, pivot = Offset(cx, cy)) {
                // 1. Fixed outer phone-chassis reference ticks (left & right)
                drawLine(shadowColor, Offset(cx - tickOuter, cy), Offset(cx - tickInner, cy), shadowStroke, StrokeCap.Round)
                drawLine(shadowColor, Offset(cx + tickInner, cy), Offset(cx + tickOuter, cy), shadowStroke, StrokeCap.Round)
                drawLine(chassisColor, Offset(cx - tickOuter, cy), Offset(cx - tickInner, cy), 1.6.dp.toPx(), StrokeCap.Round)
                drawLine(chassisColor, Offset(cx + tickInner, cy), Offset(cx + tickOuter, cy), 1.6.dp.toPx(), StrokeCap.Round)

                // 2. Rotating artificial horizon wings + zenith notch (counter-rotated by -rollDeg)
                val visualAngle = if (levelNow) 0f else -rollDeg
                rotate(degrees = visualAngle, pivot = Offset(cx, cy)) {
                    // Left & right segmented horizon wings
                    drawLine(shadowColor, Offset(cx - wingOuter, cy), Offset(cx - innerGap, cy), shadowStroke, StrokeCap.Round)
                    drawLine(shadowColor, Offset(cx + innerGap, cy), Offset(cx + wingOuter, cy), shadowStroke, StrokeCap.Round)
                    drawLine(activeColor, Offset(cx - wingOuter, cy), Offset(cx - innerGap, cy), strokePx, StrokeCap.Round)
                    drawLine(activeColor, Offset(cx + innerGap, cy), Offset(cx + wingOuter, cy), strokePx, StrokeCap.Round)

                    // Crisp zenith orientation notch pointing toward world-up
                    val zenithInner = innerGap + 4.dp.toPx()
                    val zenithOuter = innerGap + 10.dp.toPx()
                    drawLine(shadowColor, Offset(cx, cy - zenithOuter), Offset(cx, cy - zenithInner), shadowStroke, StrokeCap.Round)
                    drawLine(activeColor.copy(alpha = 0.85f), Offset(cx, cy - zenithOuter), Offset(cx, cy - zenithInner), 1.5.dp.toPx(), StrokeCap.Round)
                }

                // 3. Fixed center pivot dot
                drawCircle(color = shadowColor, radius = 3.2.dp.toPx(), center = Offset(cx, cy))
                drawCircle(color = activeColor, radius = 2.1.dp.toPx(), center = Offset(cx, cy))
            }
        }

        Spacer(modifier = Modifier.height(2.dp))

        // Compact tabular monospace degree readout pill (recomposes ONLY on integer degree change)
        val badgeAccent = when {
            isDeadLevel -> LevelEmerald
            isHorizonLocked -> HorizonLockAmber
            else -> Color.White
        }
        val formattedAngle = formatHorizonDegreeLabel(roundedDeg)
        Surface(
            shape = CircleShape,
            color = Color.Black.copy(alpha = 0.54f),
            border = BorderStroke(0.75.dp, badgeAccent.copy(alpha = 0.32f)),
            modifier = Modifier.testTag("artificial_horizon_angle_badge")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
            ) {
                if (isHorizonLocked) {
                    Box(
                        modifier = Modifier.size(5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.size(5.dp)) {
                            drawCircle(color = badgeAccent)
                        }
                    }
                    Text(
                        text = "LOCK",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.6.sp
                        ),
                        color = badgeAccent,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                Text(
                    text = formattedAngle,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        fontFeatureSettings = "tnum"
                    ),
                    color = badgeAccent,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

internal fun formatHorizonDegreeLabel(roundedDegrees: Int): String = when {
    roundedDegrees == 0 -> "0°"
    roundedDegrees > 0 -> "+${roundedDegrees}°"
    else -> "${roundedDegrees}°"
}

private const val LEVEL_TOLERANCE_DEG = 1.2f
