package com.kimo.feature.camera.presentation.components

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.design.components.StudioLiveLedDot
import com.kimo.design.components.kimoPressScale
import com.kimo.design.tokens.JetBrainsMonoFontFamily
import com.kimo.design.tokens.KimoHaptics
import com.kimo.feature.camera.domain.model.RetouchConfig
import kotlin.math.abs
import kotlin.math.roundToInt

private val RETOUCH_CRIMSON_ACTIVE = Color(0xFFEF232C)
private val RETOUCH_CARD_FROSTED = Color.Black.copy(alpha = 0.22f)

/**
 * Parameter definitions for the container-free Camera Retouch HUD.
 */
enum class CameraRetouchParam(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val min: Float,
    val max: Float,
    val bipolar: Boolean
) {
    GLOW("smooth", "Glow", AppIcons.Sparkle, 0f, 1f, false),
    EXPOSURE("exposure", "Exposure", EditorIcons.AdjustExposure, -0.35f, 0.35f, true),
    CONTRAST("contrast", "Contrast", EditorIcons.AdjustContrast, -0.30f, 0.30f, true),
    WARMTH("warmth", "Warmth", EditorIcons.AdjustTemperature, -0.40f, 0.40f, true),
    BRIGHT("brightness", "Bright", EditorIcons.AdjustSaturation, -0.35f, 0.35f, true);

    fun readValue(config: RetouchConfig): Float = when (this) {
        GLOW -> if (config.enabled) config.skinSmoothing else 0f
        EXPOSURE -> config.exposure
        CONTRAST -> config.contrast
        WARMTH -> config.colorBalance
        BRIGHT -> config.brightness
    }

    fun writeValue(config: RetouchConfig, value: Float): RetouchConfig {
        val clamped = value.coerceIn(min, max)
        return when (this) {
            GLOW -> config.copy(enabled = true, skinSmoothing = clamped)
            EXPOSURE -> config.copy(enabled = true, exposure = clamped)
            CONTRAST -> config.copy(enabled = true, contrast = clamped)
            WARMTH -> config.copy(enabled = true, colorBalance = clamped)
            BRIGHT -> config.copy(enabled = true, brightness = clamped)
        }
    }

    fun displayInt(config: RetouchConfig): Int {
        val v = readValue(config)
        return if (bipolar) {
            (v / max * 100f).roundToInt().coerceIn(-100, 100)
        } else {
            (v * 100f).roundToInt().coerceIn(0, 100)
        }
    }

    fun formattedValue(config: RetouchConfig): String {
        val iv = displayInt(config)
        return if (bipolar && iv > 0) "+$iv" else "$iv"
    }

    fun isModified(config: RetouchConfig): Boolean = abs(displayInt(config)) > 0

    fun toNormalized(value: Float): Float =
        ((value - min) / (max - min).coerceAtLeast(0.0001f)).coerceIn(0f, 1f)

    fun fromNormalized(norm: Float): Float =
        (min + norm.coerceIn(0f, 1f) * (max - min)).coerceIn(min, max)
}

/**
 * Integrated, pill-free top optical scrim telemetry header for Retouch HUD.
 */
@Composable
fun CameraRetouchTelemetryHeader(
    retouch: RetouchConfig,
    activeParam: CameraRetouchParam,
    hapticsEnabled: Boolean = true,
    onReset: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val hasAdjustments = !retouch.isDefault

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to Color.Black.copy(alpha = 0.64f),
                        0.72f to Color.Black.copy(alpha = 0.22f),
                        1.0f to Color.Transparent
                    )
                )
            )
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 14.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .align(Alignment.Center)
                .testTag("camera_retouch_telemetry_pill")
        ) {
            Text(
                text = "RETOUCH",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 1.0.sp
                ),
                color = Color.White.copy(alpha = 0.56f),
                maxLines = 1,
                softWrap = false
            )
            Text(
                text = "·",
                color = Color.White.copy(alpha = 0.35f),
                fontSize = 11.sp
            )
            Text(
                text = activeParam.label.uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.9.sp
                ),
                color = Color.White,
                maxLines = 1,
                softWrap = false
            )
            Text(
                text = activeParam.formattedValue(retouch),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFeatureSettings = "tnum"
                ),
                color = if (activeParam.isModified(retouch)) RETOUCH_CRIMSON_ACTIVE else Color.White.copy(alpha = 0.85f),
                maxLines = 1,
                softWrap = false
            )
        }

        if (hasAdjustments) {
            Text(
                text = "↺",
                color = RETOUCH_CRIMSON_ACTIVE,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .clip(CircleShape)
                    .clickable {
                        if (hapticsEnabled) {
                            runCatching { view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
                        }
                        onReset()
                    }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .testTag("camera_retouch_telemetry_reset")
            )
        }
    }
}

/**
 * Transparent horizontal swipe layer over the viewfinder so creators can effortlessly flick
 * between Glow / Exposure / Contrast / Warmth / Bright without blocking tap-to-focus or pinch.
 */
@Composable
fun CameraRetouchViewfinderSwipeLayer(
    activeParam: CameraRetouchParam,
    hapticsEnabled: Boolean,
    onSelectParam: (CameraRetouchParam) -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val haptic = LocalHapticFeedback.current
    val params = CameraRetouchParam.entries
    val latestParam by rememberUpdatedState(activeParam)
    val latestOnSelect by rememberUpdatedState(onSelectParam)
    val latestHaptics by rememberUpdatedState(hapticsEnabled)

    Box(
        modifier = modifier.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                var totalDragX = 0f
                var stepped = false
                val dragStart = awaitHorizontalTouchSlopOrCancellation(down.id) { change, overSlop ->
                    totalDragX += overSlop
                    change.consume()
                }
                if (dragStart != null) {
                    horizontalDrag(dragStart.id) { change ->
                        val dx = change.positionChange().x
                        totalDragX += dx
                        change.consume()
                        val stepThresholdPx = 110f
                        if (!stepped && abs(totalDragX) >= stepThresholdPx) {
                            val idx = params.indexOf(latestParam).coerceAtLeast(0)
                            val delta = if (totalDragX < 0f) 1 else -1
                            val nextIdx = (idx + delta).coerceIn(0, params.lastIndex)
                            if (nextIdx != idx) {
                                stepped = true
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                KimoHaptics.performSnapTick(view, latestHaptics)
                                latestOnSelect(params[nextIdx])
                            }
                        }
                    }
                }
            }
        }
    )
}

/**
 * Containerless Retouch Parameter Card Strip sitting directly over the live viewfinder:
 * - Zero background sheet container so the live camera remains completely unobstructed.
 * - Restores the signature frosted rounded cards with bottom-to-top spring-animated
 *   crimson (`#EF232C`) overlay curtain, `kimoPressScale`, live JetBrains Mono integer
 *   readout, and glowing modified LED indicator.
 */
@Composable
fun CameraRetouchParamSelector(
    retouch: RetouchConfig,
    activeParam: CameraRetouchParam,
    sensorUiRotationDeg: Float,
    hapticsEnabled: Boolean,
    onSelectParam: (CameraRetouchParam) -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val haptic = LocalHapticFeedback.current
    val uiRot by animateFloatAsState(
        targetValue = sensorUiRotationDeg,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 360f),
        label = "camera_retouch_param_rot"
    )

    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
        contentPadding = PaddingValues(horizontal = 16.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("camera_retouch_param_carousel")
    ) {
        items(items = CameraRetouchParam.entries, key = { it.id }) { param ->
            val isSelected = param == activeParam
            val isModified = param.isModified(retouch)
            val interactionSource = remember { MutableInteractionSource() }

            // Signature spring-animated bottom-to-top crimson selection curtain overlay
            val slideUpFraction by animateFloatAsState(
                targetValue = if (isSelected) 1f else 0f,
                animationSpec = spring(
                    dampingRatio = 0.78f,
                    stiffness = Spring.StiffnessMediumLow
                ),
                label = "retouch_card_curtain_${param.id}"
            )

            Surface(
                onClick = {
                    if (!isSelected) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onSelectParam(param)
                    }
                },
                interactionSource = interactionSource,
                shape = RoundedCornerShape(14.dp),
                color = RETOUCH_CARD_FROSTED,
                border = when {
                    isSelected -> null
                    isModified -> BorderStroke(1.dp, Color.White.copy(alpha = 0.65f))
                    else -> BorderStroke(0.9.dp, Color.White.copy(alpha = 0.28f))
                },
                modifier = Modifier
                    .size(width = 62.dp, height = 78.dp)
                    .kimoPressScale(interactionSource = interactionSource, pressedScale = 0.94f)
                    .testTag("camera_retouch_param_${param.id}")
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    // Animated crimson overlay sliding smoothly upward from bottom edge
                    if (slideUpFraction > 0.005f) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(slideUpFraction)
                                .align(Alignment.BottomCenter)
                                .background(RETOUCH_CRIMSON_ACTIVE)
                        )
                    }

                    // Glowing crimson indicator dot on modified unselected cards
                    if (isModified && !isSelected) {
                        StudioLiveLedDot(
                            active = true,
                            color = RETOUCH_CRIMSON_ACTIVE,
                            dotSize = 4.5.dp,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 5.dp, end = 5.dp)
                        )
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(vertical = 8.dp, horizontal = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Icon(
                            imageVector = param.icon,
                            contentDescription = param.label,
                            tint = Color.White,
                            modifier = Modifier
                                .size(22.dp)
                                .graphicsLayer { rotationZ = uiRot }
                        )
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(1.dp)
                        ) {
                            Text(
                                text = param.formattedValue(retouch),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.5.sp,
                                fontWeight = if (isSelected || isModified) FontWeight.Bold else FontWeight.Medium,
                                color = Color.White,
                                maxLines = 1,
                                softWrap = false
                            )
                            Text(
                                text = param.label.uppercase(),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 8.5.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    letterSpacing = 0.4.sp
                                ),
                                color = Color.White.copy(alpha = if (isSelected) 0.95f else 0.68f),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Containerless minimal bottom dock below the Shutter when Retouch HUD is active:
 * `[ × | precision crimson tick-scrubber with magnetic zero detent | ↺ ]`
 */
@Composable
fun CameraRetouchBottomDock(
    retouch: RetouchConfig,
    activeParam: CameraRetouchParam,
    sensorUiRotationDeg: Float,
    hapticsEnabled: Boolean,
    onUpdateValue: (CameraRetouchParam, Float) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val haptic = LocalHapticFeedback.current
    val uiRot by animateFloatAsState(
        targetValue = sensorUiRotationDeg,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 360f),
        label = "camera_retouch_dock_rot"
    )

    val currentVal = activeParam.readValue(retouch)
    var localNorm by remember(activeParam) { mutableFloatStateOf(activeParam.toNormalized(currentVal)) }
    var isDragging by remember { mutableStateOf(false) }

    LaunchedEffect(currentVal, activeParam) {
        if (!isDragging) {
            localNorm = activeParam.toNormalized(currentVal)
        }
    }

    val latestParam by rememberUpdatedState(activeParam)
    val latestOnUpdate by rememberUpdatedState(onUpdateValue)
    val latestHaptics by rememberUpdatedState(hapticsEnabled)

    val liveMapped = latestParam.fromNormalized(localNorm)
    val liveDisplayInt = if (latestParam.bipolar) {
        (liveMapped / latestParam.max * 100f).roundToInt().coerceIn(-100, 100)
    } else {
        (liveMapped * 100f).roundToInt().coerceIn(0, 100)
    }
    val liveDisplayText = if (latestParam.bipolar && liveDisplayInt > 0) "+$liveDisplayInt" else "$liveDisplayInt"

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 6.dp)
            .testTag("camera_retouch_bottom_dock"),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left: Circular Dismiss (×) button
        Surface(
            onClick = {
                KimoHaptics.performSnapTick(view, hapticsEnabled)
                onDismiss()
            },
            shape = CircleShape,
            color = Color.Black.copy(alpha = 0.20f),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.30f)),
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(48.dp)
                .testTag("camera_retouch_dismiss")
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                Icon(
                    imageVector = AppIcons.Close,
                    contentDescription = "Close retouch controls",
                    tint = Color.White,
                    modifier = Modifier
                        .size(21.dp)
                        .graphicsLayer { rotationZ = uiRot }
                )
            }
        }

        // Center: Sleek crimson-accented tactile tick-scrubber with magnetic center snap
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(
                text = "${latestParam.label.uppercase()} $liveDisplayText",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.7.sp,
                    fontFeatureSettings = "tnum"
                ),
                color = Color.White.copy(alpha = 0.90f),
                maxLines = 1,
                softWrap = false
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .width(172.dp)
                    .height(30.dp)
                    .pointerInput(activeParam) {
                        detectTapGestures { offset ->
                            val pad = 11.dp.toPx()
                            val usable = (size.width - pad * 2f).coerceAtLeast(1f)
                            val raw = ((offset.x - pad) / usable).coerceIn(0f, 1f)
                            val snapped = if (latestParam.bipolar && abs(raw - 0.5f) < 0.04f) 0.5f else raw
                            localNorm = snapped
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            KimoHaptics.performSnapTick(view, latestHaptics)
                            latestOnUpdate(latestParam, latestParam.fromNormalized(snapped))
                        }
                    }
                    .pointerInput(activeParam) {
                        var hitCenter = false
                        detectHorizontalDragGestures(
                            onDragStart = {
                                isDragging = true
                                hitCenter = latestParam.bipolar && abs(localNorm - 0.5f) < 0.02f
                            },
                            onHorizontalDrag = { change, _ ->
                                change.consume()
                                val pad = 11.dp.toPx()
                                val usable = (size.width - pad * 2f).coerceAtLeast(1f)
                                val raw = ((change.position.x - pad) / usable).coerceIn(0f, 1f)
                                val nearZero = latestParam.bipolar && abs(raw - 0.5f) < 0.035f
                                val snapped = if (nearZero) 0.5f else raw
                                if (nearZero && !hitCenter) {
                                    hitCenter = true
                                    if (latestHaptics) {
                                        runCatching { view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
                                    }
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                } else if (!nearZero) {
                                    hitCenter = false
                                }
                                localNorm = snapped
                                latestOnUpdate(latestParam, latestParam.fromNormalized(snapped))
                            },
                            onDragEnd = { isDragging = false },
                            onDragCancel = { isDragging = false }
                        )
                    }
                    .testTag("camera_retouch_pill_slider")
            ) {
                Canvas(
                    modifier = Modifier
                        .width(172.dp)
                        .height(22.dp)
                ) {
                    val h = size.height
                    val r = h / 2f
                    val corner = CornerRadius(r, r)

                    // Ghost capsule track with fine ruler ticks
                    drawRoundRect(
                        color = Color.Black.copy(alpha = 0.26f),
                        topLeft = Offset.Zero,
                        size = size,
                        cornerRadius = corner
                    )
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.24f),
                        topLeft = Offset.Zero,
                        size = size,
                        cornerRadius = corner,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 0.8.dp.toPx())
                    )

                    val tickCount = 17
                    val tickStart = r
                    val tickSpan = (size.width - h).coerceAtLeast(1f)
                    for (i in 0 until tickCount) {
                        val tx = tickStart + (i.toFloat() / (tickCount - 1)) * tickSpan
                        val isCenterTick = latestParam.bipolar && i == tickCount / 2
                        val tickHalf = if (isCenterTick) 5.dp.toPx() else 2.5.dp.toPx()
                        drawLine(
                            color = Color.White.copy(alpha = if (isCenterTick) 0.55f else 0.18f),
                            start = Offset(tx, r - tickHalf),
                            end = Offset(tx, r + tickHalf),
                            strokeWidth = if (isCenterTick) 1.5.dp.toPx() else 1.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }

                    val frac = localNorm.coerceIn(0f, 1f)
                    val thumbCenterX = r + frac * tickSpan

                    if (latestParam.bipolar) {
                        val midX = size.width * 0.5f
                        val startX = minOf(midX, thumbCenterX)
                        val fillW = abs(thumbCenterX - midX).coerceAtLeast(2f)
                        drawRoundRect(
                            color = RETOUCH_CRIMSON_ACTIVE.copy(alpha = 0.88f),
                            topLeft = Offset(startX, 3.dp.toPx()),
                            size = Size(fillW, h - 6.dp.toPx()),
                            cornerRadius = CornerRadius(r, r)
                        )
                    } else {
                        val fillWidth = (thumbCenterX + r).coerceIn(h, size.width)
                        drawRoundRect(
                            color = RETOUCH_CRIMSON_ACTIVE.copy(alpha = 0.90f),
                            topLeft = Offset.Zero,
                            size = Size(fillWidth, h),
                            cornerRadius = corner
                        )
                    }

                    // Crisp floating white thumb knob
                    drawCircle(
                        color = Color.White,
                        radius = r - 2.dp.toPx(),
                        center = Offset(thumbCenterX, r)
                    )
                }
            }
        }

        // Right: Circular Reset (↺) button
        Surface(
            onClick = {
                localNorm = if (activeParam.bipolar) 0.5f else 0f
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                KimoHaptics.performConfirm(view, hapticsEnabled)
                onReset()
            },
            shape = CircleShape,
            color = Color.Black.copy(alpha = 0.20f),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.30f)),
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(48.dp)
                .testTag("camera_retouch_reset")
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                Icon(
                    imageVector = AppIcons.Reset,
                    contentDescription = "Reset retouch adjustments",
                    tint = Color.White,
                    modifier = Modifier
                        .size(21.dp)
                        .graphicsLayer { rotationZ = uiRot }
                )
            }
        }
    }
}
