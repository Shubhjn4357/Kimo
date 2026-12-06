package com.kimo.feature.camera.presentation.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kimo.core.ui.icons.AppIcons
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoPalette
import com.kimo.feature.camera.domain.model.StudioPortraitMode
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * iPhone Portrait-style curved draggable dial for Studio Portrait lighting & blur modes.
 * - Collapsed crescent pill hugs the shutter arc symmetrically with zero clutter and opens into
 *   a radial semicircular wheel on horizontal drag for tactile mode scrubbing.
 * - Includes an inline Depth blur pill (`f/1.4` .. `f/8.0`) so users can fine-tune portrait blur.
 */
@Composable
fun CameraStudioDialSelector(
    selectedMode: StudioPortraitMode,
    blurIntensity: Float,
    hapticsEnabled: Boolean,
    onSelectMode: (StudioPortraitMode) -> Unit,
    onChangeBlur: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val modes = StudioPortraitMode.entries
    val selectedIdx = modes.indexOf(selectedMode).coerceAtLeast(0)

    var dialExpanded by remember { mutableStateOf(false) }
    var isDragging by remember { mutableStateOf(false) }
    var lastInteractionMs by remember { mutableLongStateOf(0L) }
    var continuousPos by remember { mutableFloatStateOf(selectedIdx.toFloat()) }
    var containerWidthPx by remember { mutableFloatStateOf(360f) }

    val latestSelectedIdx by rememberUpdatedState(selectedIdx)
    val latestOnSelectMode by rememberUpdatedState(onSelectMode)
    val latestHaptics by rememberUpdatedState(hapticsEnabled)

    LaunchedEffect(selectedIdx, isDragging) {
        if (!isDragging) {
            continuousPos = selectedIdx.toFloat()
        }
    }

    LaunchedEffect(dialExpanded, isDragging, lastInteractionMs) {
        if (dialExpanded && !isDragging) {
            delay(2200L)
            dialExpanded = false
        }
    }

    val animatedPos by animateFloatAsState(
        targetValue = continuousPos,
        animationSpec = if (isDragging) {
            spring(dampingRatio = 1f, stiffness = 2400f)
        } else {
            spring(dampingRatio = 0.84f, stiffness = 440f)
        },
        label = "studio_dial_pos"
    )
    val expandProgress by animateFloatAsState(
        targetValue = if (dialExpanded) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 460f),
        label = "studio_dial_expand"
    )
    val containerHeight by animateDpAsState(
        targetValue = if (dialExpanded) 136.dp else 56.dp,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 460f),
        label = "studio_dial_height"
    )

    val apertureFStop = (8.0f - blurIntensity.coerceIn(0f, 1f) * 6.6f).coerceIn(1.4f, 8.0f)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
    ) {
        // Depth / Aperture pill + active Studio mode descriptor
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.56f),
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        val nextBlur = when {
                            blurIntensity < 0.35f -> 0.55f
                            blurIntensity < 0.72f -> 0.88f
                            else -> 0.25f
                        }
                        onChangeBlur(nextBlur)
                    }
                    .testTag("camera_studio_blur_toggle")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Icon(
                        imageVector = AppIcons.Sparkle,
                        contentDescription = "Studio blur depth",
                        tint = KimoPalette.FocusGold,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = String.format(java.util.Locale.US, "ƒ/%.1f • %s", apertureFStop, selectedMode.label.uppercase()),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        // Curved draggable portrait dial (crescent + Big "D" radial wheel)
        Box(
            contentAlignment = Alignment.BottomCenter,
            modifier = Modifier
                .fillMaxWidth()
                .height(containerHeight)
                .onSizeChanged { if (it.width > 0) containerWidthPx = it.width.toFloat() }
                .pointerInput(modes.size) {
                    detectHorizontalDragGestures(
                        onDragStart = {
                            isDragging = true
                            dialExpanded = true
                            lastInteractionMs = System.currentTimeMillis()
                            KimoHaptics.performConfirm(view, latestHaptics)
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            lastInteractionMs = System.currentTimeMillis()
                            val spanPx = (containerWidthPx * 0.72f).coerceAtLeast(220f)
                            val deltaIdx = -(dragAmount / spanPx) * (modes.lastIndex.toFloat())
                            val nextPos = (continuousPos + deltaIdx).coerceIn(0f, modes.lastIndex.toFloat())
                            val prevSnap = continuousPos.roundToInt()
                            val nextSnap = nextPos.roundToInt().coerceIn(0, modes.lastIndex)
                            continuousPos = nextPos
                            if (nextSnap != prevSnap) {
                                KimoHaptics.performSegmentSelect(view, latestHaptics)
                                latestOnSelectMode(modes[nextSnap])
                            }
                        },
                        onDragEnd = {
                            val targetIdx = continuousPos.roundToInt().coerceIn(0, modes.lastIndex)
                            continuousPos = targetIdx.toFloat()
                            if (targetIdx != latestSelectedIdx) {
                                latestOnSelectMode(modes[targetIdx])
                            }
                            isDragging = false
                            lastInteractionMs = System.currentTimeMillis()
                        },
                        onDragCancel = {
                            continuousPos = latestSelectedIdx.toFloat()
                            isDragging = false
                            lastInteractionMs = System.currentTimeMillis()
                        }
                    )
                }
                .testTag("camera_studio_dial")
        ) {
            if (expandProgress < 0.98f) {
                val count = modes.size
                val arcRadiusDp = 80.dp
                val halfSpanDeg = 46f
                val startDeg = -halfSpanDeg
                val endDeg = halfSpanDeg
                val capPadDeg = 7f

                BoxWithConstraints(
                    modifier = Modifier
                        .width(268.dp)
                        .height(56.dp)
                        .offset(y = (8f * (1f - expandProgress)).dp)
                        .graphicsLayer {
                            val inv = 1f - expandProgress
                            alpha = inv
                            scaleX = 0.90f + 0.10f * inv
                            scaleY = 0.90f + 0.10f * inv
                        }
                ) {
                    val density = LocalDensity.current
                    val boxWidthPx = with(density) { maxWidth.toPx() }
                    val arcRadiusPx = with(density) { arcRadiusDp.toPx() }
                    val ribbonThicknessPx = with(density) { 32.dp.toPx() }
                    val topInsetPx = with(density) { 3.dp.toPx() }
                    val arcCenterX = boxWidthPx / 2f
                    val arcCenterY = topInsetPx + (ribbonThicknessPx / 2f) + arcRadiusPx

                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawArc(
                            color = Color(0xC21D2127),
                            startAngle = 270f + startDeg - capPadDeg,
                            sweepAngle = (endDeg - startDeg) + capPadDeg * 2f,
                            useCenter = false,
                            topLeft = Offset(arcCenterX - arcRadiusPx, arcCenterY - arcRadiusPx),
                            size = Size(arcRadiusPx * 2f, arcRadiusPx * 2f),
                            style = Stroke(width = ribbonThicknessPx, cap = StrokeCap.Round)
                        )
                    }

                    val pillHalfW = with(density) { 21.dp.toPx() }
                    val pillHalfH = with(density) { 12.dp.toPx() }
                    modes.forEachIndexed { index, mode ->
                        val frac = index.toFloat() / (count - 1).coerceAtLeast(1).toFloat()
                        val angleDeg = startDeg + frac * (endDeg - startDeg)
                        val rad = angleDeg * (PI / 180.0)
                        val cx = arcCenterX + (sin(rad) * arcRadiusPx).toFloat()
                        val cy = arcCenterY - (cos(rad) * arcRadiusPx).toFloat()
                        val isSelected = mode == selectedMode

                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .offset {
                                    IntOffset((cx - pillHalfW).roundToInt(), (cy - pillHalfH).roundToInt())
                                }
                                .width(42.dp)
                                .height(24.dp)
                                .graphicsLayer { rotationZ = angleDeg * 0.80f }
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isSelected) KimoPalette.FocusGold else Color.Transparent)
                                .clickable {
                                    KimoHaptics.performSnapTick(view, latestHaptics)
                                    continuousPos = index.toFloat()
                                    latestOnSelectMode(mode)
                                }
                                .testTag("camera_studio_mode_${mode.name.lowercase()}")
                        ) {
                            Text(
                                text = mode.shortTag,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = if (isSelected) 10.sp else 9.5.sp,
                                    fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold
                                ),
                                color = if (isSelected) KimoPalette.CameraTrayBackground else Color.White.copy(alpha = 0.9f),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            if (expandProgress > 0.02f) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp)
                        .graphicsLayer {
                            alpha = expandProgress
                            scaleX = 0.92f + 0.08f * expandProgress
                            scaleY = 0.92f + 0.08f * expandProgress
                            translationY = (1f - expandProgress) * 16f
                        }
                        .testTag("camera_studio_circular_dial")
                ) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color(0xD91A1E24))
                            .clickable { dialExpanded = false }
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = selectedMode.label.uppercase(),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = KimoPalette.FocusGold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(104.dp)
                            .clipToBounds(),
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        val density = LocalDensity.current
                        val wPx = with(density) { maxWidth.toPx() }
                        val hPx = with(density) { maxHeight.toPx() }
                        val wheelRadiusPx = wPx * 0.56f
                        val centerX = wPx / 2f
                        val centerY = wheelRadiusPx + with(density) { 10.dp.toPx() }
                        val spanDeg = 104f
                        val curNorm = animatedPos / modes.lastIndex.coerceAtLeast(1).toFloat()

                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val center = Offset(centerX, centerY)
                            val bandThickness = 70.dp.toPx()
                            val midRadius = wheelRadiusPx - bandThickness / 2f
                            drawArc(
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        Color(0xC8181C22),
                                        Color(0x9E181C22),
                                        Color(0x00181C22)
                                    ),
                                    startY = center.y - wheelRadiusPx,
                                    endY = hPx
                                ),
                                startAngle = 208f,
                                sweepAngle = 124f,
                                useCenter = false,
                                topLeft = Offset(center.x - midRadius, center.y - midRadius),
                                size = Size(midRadius * 2f, midRadius * 2f),
                                style = Stroke(width = bandThickness, cap = StrokeCap.Round)
                            )
                            drawArc(
                                color = Color.White.copy(alpha = 0.14f),
                                startAngle = 216f,
                                sweepAngle = 108f,
                                useCenter = false,
                                topLeft = Offset(center.x - wheelRadiusPx, center.y - wheelRadiusPx),
                                size = Size(wheelRadiusPx * 2f, wheelRadiusPx * 2f),
                                style = Stroke(width = 1.dp.toPx(), cap = StrokeCap.Round)
                            )

                            val totalTicks = 30
                            for (t in 0..totalTicks) {
                                val tNorm = t.toFloat() / totalTicks.toFloat()
                                val relDeg = (tNorm - curNorm) * spanDeg
                                if (abs(relDeg) > 48f) continue
                                val angleRad = (relDeg - 90f) * (PI / 180.0)
                                val isMajor = t % (totalTicks / modes.lastIndex.coerceAtLeast(1)).coerceAtLeast(1) == 0
                                val outerR = wheelRadiusPx - 6.dp.toPx()
                                val innerR = outerR - if (isMajor) 14.dp.toPx() else 6.5.dp.toPx()
                                drawLine(
                                    color = if (isMajor) Color.White.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.35f),
                                    start = Offset(center.x + (cos(angleRad) * innerR).toFloat(), center.y + (sin(angleRad) * innerR).toFloat()),
                                    end = Offset(center.x + (cos(angleRad) * outerR).toFloat(), center.y + (sin(angleRad) * outerR).toFloat()),
                                    strokeWidth = if (isMajor) 2.dp.toPx() else 1.dp.toPx(),
                                    cap = StrokeCap.Round
                                )
                            }

                            val tipY = center.y - wheelRadiusPx - 1.dp.toPx()
                            val tri = Path().apply {
                                moveTo(center.x, tipY)
                                lineTo(center.x - 4.2.dp.toPx(), tipY - 5.5.dp.toPx())
                                lineTo(center.x + 4.2.dp.toPx(), tipY - 5.5.dp.toPx())
                                close()
                            }
                            drawPath(tri, color = KimoPalette.FocusGold)
                        }

                        modes.forEachIndexed { idx, mode ->
                            val stopNorm = idx.toFloat() / modes.lastIndex.coerceAtLeast(1).toFloat()
                            val relDeg = (stopNorm - curNorm) * spanDeg
                            if (abs(relDeg) <= 44f) {
                                val angleRad = (relDeg - 90f) * (PI / 180.0)
                                val labelRadiusPx = wheelRadiusPx - with(density) { 36.dp.toPx() }
                                val lx = centerX + (cos(angleRad) * labelRadiusPx).toFloat()
                                val ly = centerY + (sin(angleRad) * labelRadiusPx).toFloat()
                                if (ly in 0f..(hPx + 6f)) {
                                    val isNear = mode == selectedMode
                                    val halfW = with(density) { 30.dp.toPx() }
                                    val halfH = with(density) { 12.dp.toPx() }
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .offset { IntOffset((lx - halfW).roundToInt(), (ly - halfH).roundToInt()) }
                                            .width(60.dp)
                                            .graphicsLayer { rotationZ = relDeg * 0.55f }
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable {
                                                KimoHaptics.performSnapTick(view, latestHaptics)
                                                continuousPos = idx.toFloat()
                                                lastInteractionMs = System.currentTimeMillis()
                                                latestOnSelectMode(mode)
                                            }
                                            .padding(vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = mode.shortTag,
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            fontWeight = if (isNear) FontWeight.ExtraBold else FontWeight.SemiBold,
                                            color = if (isNear) KimoPalette.FocusGold else Color.White,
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
        }
    }
}
