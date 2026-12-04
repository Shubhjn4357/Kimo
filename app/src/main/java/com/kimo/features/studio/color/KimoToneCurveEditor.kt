package com.kimo.features.studio.color

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kimo.core.color.SplineLutGenerator
import com.kimo.core.model.ColorGradeSpec
import com.kimo.core.model.CurveControlPoint
import com.kimo.core.ui.icons.AppIcons
import com.kimo.design.components.StudioBorderlessButton
import com.kimo.design.components.StudioSelectableChip
import com.kimo.design.components.StudioSlider
import com.kimo.design.components.StudioSurfaceCard
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoPalette
import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.roundToInt

private enum class CurveChannel(val label: String, val accent: Color) {
    MASTER("RGB", Color(0xFFF8FAFC)),
    RED("Red", Color(0xFFFF5A5F)),
    GREEN("Green", Color(0xFF34D399)),
    BLUE("Blue", Color(0xFF60A5FA))
}

private data class ToneCurvePreset(
    val id: String,
    val label: String,
    val points: List<CurveControlPoint>
)

private val BUILT_IN_CURVE_PRESETS = listOf(
    ToneCurvePreset(
        id = "linear",
        label = "Linear",
        points = listOf(CurveControlPoint(0f, 0f), CurveControlPoint(1f, 1f))
    ),
    ToneCurvePreset(
        id = "s_curve",
        label = "Film S",
        points = listOf(
            CurveControlPoint(0f, 0f),
            CurveControlPoint(0.25f, 0.18f),
            CurveControlPoint(0.50f, 0.50f),
            CurveControlPoint(0.75f, 0.83f),
            CurveControlPoint(1f, 1f)
        )
    ),
    ToneCurvePreset(
        id = "matte",
        label = "Matte Lift",
        points = listOf(
            CurveControlPoint(0f, 0.10f),
            CurveControlPoint(0.28f, 0.25f),
            CurveControlPoint(0.74f, 0.78f),
            CurveControlPoint(1f, 0.94f)
        )
    ),
    ToneCurvePreset(
        id = "punch",
        label = "Punch",
        points = listOf(
            CurveControlPoint(0f, 0f),
            CurveControlPoint(0.22f, 0.12f),
            CurveControlPoint(0.78f, 0.89f),
            CurveControlPoint(1f, 1f)
        )
    ),
    ToneCurvePreset(
        id = "high_key",
        label = "High Key",
        points = listOf(
            CurveControlPoint(0f, 0.04f),
            CurveControlPoint(0.45f, 0.58f),
            CurveControlPoint(1f, 1f)
        )
    )
)

private const val MAX_CURVE_POINTS = 9

/**
 * Phase 8 Interactive Multi-Point Tone Curve Editor (Master / Red / Green / Blue).
 * Powered by Fritsch-Carlson monotonic cubic Hermite splines ([SplineLutGenerator]).
 * - Tap anywhere along the scope to add a new spline anchor (up to 9 per channel).
 * - Drag anchors smoothly in X and Y (endpoints stay pinned to X=0 / X=1).
 * - Double-tap an interior anchor (or press Remove Pt) to delete it.
 */
@Composable
fun KimoToneCurveEditor(
    colorGrade: ColorGradeSpec,
    onBeginEdit: () -> Unit,
    onUpdateColorGrade: (ColorGradeSpec) -> Unit,
    hapticsEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val density = LocalDensity.current
    var activeChannel by remember { mutableStateOf(CurveChannel.MASTER) }
    var selectedIdx by remember(activeChannel) { mutableIntStateOf(-1) }
    var draggingIdx by remember(activeChannel) { mutableIntStateOf(-1) }

    val latestGrade by rememberUpdatedState(colorGrade)
    val latestOnUpdate by rememberUpdatedState(onUpdateColorGrade)
    val latestOnBegin by rememberUpdatedState(onBeginEdit)

    fun pointsFor(grade: ColorGradeSpec, channel: CurveChannel): List<CurveControlPoint> {
        val raw = when (channel) {
            CurveChannel.MASTER -> grade.masterCurvePoints
            CurveChannel.RED -> grade.redCurvePoints
            CurveChannel.GREEN -> grade.greenCurvePoints
            CurveChannel.BLUE -> grade.blueCurvePoints
        }
        return SplineLutGenerator.normalizePoints(raw)
    }

    fun updateChannelPoints(channel: CurveChannel, updated: List<CurveControlPoint>) {
        val normalized = SplineLutGenerator.normalizePoints(updated)
        val stored = if (SplineLutGenerator.isIdentityCurve(normalized)) emptyList() else normalized
        val next = when (channel) {
            CurveChannel.MASTER -> latestGrade.copy(enabled = true, masterCurvePoints = stored)
            CurveChannel.RED -> latestGrade.copy(enabled = true, redCurvePoints = stored)
            CurveChannel.GREEN -> latestGrade.copy(enabled = true, greenCurvePoints = stored)
            CurveChannel.BLUE -> latestGrade.copy(enabled = true, blueCurvePoints = stored)
        }
        latestOnUpdate(next)
    }

    val activePoints = remember(colorGrade, activeChannel) {
        pointsFor(colorGrade, activeChannel)
    }
    val latestActivePoints by rememberUpdatedState(activePoints)
    val latestActiveChannel by rememberUpdatedState(activeChannel)

    // Precomputed tonal histogram curve for dark scope background
    val histogramBins = remember {
        FloatArray(36) { i ->
            val x = i / 35f
            val shadowsPeak = 0.58f * exp(-((x - 0.24f) * (x - 0.24f)) / 0.032f)
            val midPeak = 0.86f * exp(-((x - 0.54f) * (x - 0.54f)) / 0.048f)
            val hiPeak = 0.44f * exp(-((x - 0.80f) * (x - 0.80f)) / 0.025f)
            (shadowsPeak + midPeak + hiPeak).coerceIn(0.06f, 0.96f)
        }
    }

    StudioSurfaceCard(modifier = modifier.fillMaxWidth()) {
        // Header + Per-Channel Reset
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Tone Curve",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Tap to add point • Drag to shape • Double-tap to remove",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
            StudioBorderlessButton(
                text = "Reset",
                leadingIcon = AppIcons.Reset,
                onClick = {
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                    onBeginEdit()
                    selectedIdx = -1
                    updateChannelPoints(activeChannel, SplineLutGenerator.DEFAULT_CURVE_POINTS)
                },
                hapticsEnabled = hapticsEnabled,
                testTag = "tone_curve_reset_channel"
            )
        }

        // Master / R / G / B Channel Selector Pills
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CurveChannel.entries.forEach { channel ->
                val isSelected = activeChannel == channel
                val isCustomized = !SplineLutGenerator.isIdentityCurve(pointsFor(colorGrade, channel))
                Surface(
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        activeChannel = channel
                    },
                    shape = CircleShape,
                    color = if (isSelected) {
                        channel.accent.copy(alpha = if (channel == CurveChannel.MASTER) 0.20f else 0.22f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    },
                    border = BorderStroke(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = if (isSelected) {
                            if (channel == CurveChannel.MASTER) MaterialTheme.colorScheme.primary else channel.accent
                        } else {
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                        }
                    ),
                    modifier = Modifier.testTag("tone_curve_channel_${channel.name.lowercase()}")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(
                                    if (channel == CurveChannel.MASTER) MaterialTheme.colorScheme.onSurface
                                    else channel.accent
                                )
                        )
                        Text(
                            text = if (isCustomized) "${channel.label} •" else channel.label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        // Interactive Multi-Point Spline Scope Canvas
        val activeColor = if (activeChannel == CurveChannel.MASTER) Color.White else activeChannel.accent
        val padPx = with(density) { 14.dp.toPx() }
        val hitRadiusPx = with(density) { 26.dp.toPx() }

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = KimoPalette.CameraHudSurface,
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
            modifier = Modifier
                .fillMaxWidth()
                .height(206.dp)
                .testTag("tone_curve_canvas")
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onTap = { tap ->
                                    val w = (size.width - padPx * 2f).coerceAtLeast(1f)
                                    val h = (size.height - padPx * 2f).coerceAtLeast(1f)
                                    val pts = latestActivePoints
                                    val hitIdx = pts.indexOfFirst { pt ->
                                        val px = padPx + pt.x * w
                                        val py = padPx + (1f - pt.y) * h
                                        hypot((tap.x - px).toDouble(), (tap.y - py).toDouble()).toFloat() <= hitRadiusPx
                                    }
                                    if (hitIdx >= 0) {
                                        selectedIdx = hitIdx
                                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    } else if (pts.size < MAX_CURVE_POINTS) {
                                        val nx = ((tap.x - padPx) / w).coerceIn(0.04f, 0.96f)
                                        val ny = (1f - ((tap.y - padPx) / h)).coerceIn(0f, 1f)
                                        val tooClose = pts.any { abs(it.x - nx) < 0.04f }
                                        if (!tooClose) {
                                            latestOnBegin()
                                            val inserted = (pts + CurveControlPoint(nx, ny)).sortedBy { it.x }
                                            selectedIdx = inserted.indexOfFirst { abs(it.x - nx) < 0.002f }
                                            updateChannelPoints(latestActiveChannel, inserted)
                                            KimoHaptics.performConfirm(view, hapticsEnabled)
                                        }
                                    }
                                },
                                onDoubleTap = { tap ->
                                    val w = (size.width - padPx * 2f).coerceAtLeast(1f)
                                    val h = (size.height - padPx * 2f).coerceAtLeast(1f)
                                    val pts = latestActivePoints
                                    val hitIdx = pts.indexOfFirst { pt ->
                                        val px = padPx + pt.x * w
                                        val py = padPx + (1f - pt.y) * h
                                        hypot((tap.x - px).toDouble(), (tap.y - py).toDouble()).toFloat() <= hitRadiusPx
                                    }
                                    // Interior points can be removed via double-tap
                                    if (hitIdx in 1 until pts.lastIndex) {
                                        latestOnBegin()
                                        val remaining = pts.toMutableList().apply { removeAt(hitIdx) }
                                        selectedIdx = -1
                                        updateChannelPoints(latestActiveChannel, remaining)
                                        KimoHaptics.performConfirm(view, hapticsEnabled)
                                    }
                                }
                            )
                        }
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { start ->
                                    val w = (size.width - padPx * 2f).coerceAtLeast(1f)
                                    val h = (size.height - padPx * 2f).coerceAtLeast(1f)
                                    val pts = latestActivePoints
                                    val hitIdx = pts.indexOfFirst { pt ->
                                        val px = padPx + pt.x * w
                                        val py = padPx + (1f - pt.y) * h
                                        hypot((start.x - px).toDouble(), (start.y - py).toDouble()).toFloat() <= hitRadiusPx
                                    }
                                    if (hitIdx >= 0) {
                                        latestOnBegin()
                                        draggingIdx = hitIdx
                                        selectedIdx = hitIdx
                                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    } else if (pts.size < MAX_CURVE_POINTS) {
                                        // Dragging directly on the curve inserts & drags a live point immediately
                                        val nx = ((start.x - padPx) / w).coerceIn(0.04f, 0.96f)
                                        val ny = (1f - ((start.y - padPx) / h)).coerceIn(0f, 1f)
                                        if (pts.none { abs(it.x - nx) < 0.04f }) {
                                            latestOnBegin()
                                            val inserted = (pts + CurveControlPoint(nx, ny)).sortedBy { it.x }
                                            val newIdx = inserted.indexOfFirst { abs(it.x - nx) < 0.002f }
                                            draggingIdx = newIdx
                                            selectedIdx = newIdx
                                            updateChannelPoints(latestActiveChannel, inserted)
                                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                                        }
                                    }
                                },
                                onDragEnd = { draggingIdx = -1 },
                                onDragCancel = { draggingIdx = -1 },
                                onDrag = { change, _ ->
                                    val idx = draggingIdx
                                    val pts = latestActivePoints
                                    if (idx !in pts.indices) return@detectDragGestures
                                    change.consume()
                                    val w = (size.width - padPx * 2f).coerceAtLeast(1f)
                                    val h = (size.height - padPx * 2f).coerceAtLeast(1f)
                                    val rawX = ((change.position.x - padPx) / w).coerceIn(0f, 1f)
                                    val rawY = (1f - ((change.position.y - padPx) / h)).coerceIn(0f, 1f)

                                    val clampedX = when (idx) {
                                        0 -> 0f
                                        pts.lastIndex -> 1f
                                        else -> {
                                            val minX = (pts[idx - 1].x + 0.035f).coerceAtMost(0.95f)
                                            val maxX = (pts[idx + 1].x - 0.035f).coerceAtLeast(minX)
                                            rawX.coerceIn(minX, maxX)
                                        }
                                    }
                                    val updated = pts.toMutableList()
                                    updated[idx] = CurveControlPoint(clampedX, rawY)
                                    updateChannelPoints(latestActiveChannel, updated)
                                }
                            )
                        }
                ) {
                    val plotW = (size.width - padPx * 2f).coerceAtLeast(1f)
                    val plotH = (size.height - padPx * 2f).coerceAtLeast(1f)
                    fun mapX(nx: Float): Float = padPx + nx * plotW
                    fun mapY(ny: Float): Float = padPx + (1f - ny) * plotH

                    // 1. Luminance Histogram Backdrop
                    val histPath = Path().apply {
                        moveTo(mapX(0f), mapY(0f))
                        histogramBins.forEachIndexed { i, bin ->
                            val bx = mapX(i / (histogramBins.size - 1f))
                            val by = mapY(bin * 0.68f)
                            lineTo(bx, by)
                        }
                        lineTo(mapX(1f), mapY(0f))
                        close()
                    }
                    drawPath(
                        path = histPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                activeColor.copy(alpha = 0.14f),
                                activeColor.copy(alpha = 0.02f)
                            ),
                            startY = padPx,
                            endY = padPx + plotH
                        )
                    )

                    // 2. Rule-of-Fourths Scope Grid + Neutral Diagonal
                    val gridColor = Color.White.copy(alpha = 0.11f)
                    for (i in 0..4) {
                        val frac = i / 4f
                        drawLine(gridColor, Offset(mapX(frac), padPx), Offset(mapX(frac), padPx + plotH), 1.dp.toPx())
                        drawLine(gridColor, Offset(padPx, mapY(frac)), Offset(padPx + plotW, mapY(frac)), 1.dp.toPx())
                    }
                    drawLine(
                        color = Color.White.copy(alpha = 0.22f),
                        start = Offset(mapX(0f), mapY(0f)),
                        end = Offset(mapX(1f), mapY(1f)),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                    )

                    // 3. Ghost curves for inactive customized channels
                    CurveChannel.entries.filter { it != activeChannel }.forEach { other ->
                        val otherPts = pointsFor(colorGrade, other)
                        if (!SplineLutGenerator.isIdentityCurve(otherPts)) {
                            val ghostLut = SplineLutGenerator.buildLut256(otherPts)
                            val ghostPath = Path()
                            for (s in 0..64) {
                                val x = s / 64f
                                val y = ghostLut[(x * 255f).roundToInt().coerceIn(0, 255)]
                                if (s == 0) ghostPath.moveTo(mapX(x), mapY(y)) else ghostPath.lineTo(mapX(x), mapY(y))
                            }
                            drawPath(
                                path = ghostPath,
                                color = other.accent.copy(alpha = 0.34f),
                                style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                        }
                    }

                    // 4. Active Fritsch-Carlson Monotonic Spline Curve + Glow Fill
                    val lut = SplineLutGenerator.buildLut256(activePoints)
                    val splinePath = Path()
                    val fillPath = Path()
                    val steps = 80
                    for (s in 0..steps) {
                        val x = s / steps.toFloat()
                        val y = lut[(x * 255f).roundToInt().coerceIn(0, 255)]
                        val cx = mapX(x)
                        val cy = mapY(y)
                        if (s == 0) {
                            splinePath.moveTo(cx, cy)
                            fillPath.moveTo(cx, mapY(0f))
                            fillPath.lineTo(cx, cy)
                        } else {
                            splinePath.lineTo(cx, cy)
                            fillPath.lineTo(cx, cy)
                        }
                    }
                    fillPath.lineTo(mapX(1f), mapY(0f))
                    fillPath.close()

                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(activeColor.copy(alpha = 0.16f), Color.Transparent),
                            startY = padPx,
                            endY = padPx + plotH
                        )
                    )
                    drawPath(
                        path = splinePath,
                        color = activeColor,
                        style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )

                    // 5. Control Point Anchors
                    activePoints.forEachIndexed { idx, pt ->
                        val center = Offset(mapX(pt.x), mapY(pt.y))
                        val isActivePt = idx == selectedIdx || idx == draggingIdx
                        if (isActivePt) {
                            drawCircle(
                                color = activeColor.copy(alpha = 0.26f),
                                radius = 14.dp.toPx(),
                                center = center
                            )
                        }
                        drawCircle(
                            color = KimoPalette.CameraHudSurface,
                            radius = if (isActivePt) 7.5.dp.toPx() else 6.dp.toPx(),
                            center = center
                        )
                        drawCircle(
                            color = activeColor,
                            radius = if (isActivePt) 7.5.dp.toPx() else 6.dp.toPx(),
                            center = center,
                            style = Stroke(width = if (isActivePt) 2.5.dp.toPx() else 2.dp.toPx())
                        )
                    }
                }

                // Live coordinate badge in top-left corner of scope
                val activePoint = activePoints.getOrNull(selectedIdx)
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.56f),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                ) {
                    Text(
                        text = if (activePoint != null) {
                            "In ${(activePoint.x * 255).roundToInt()} → Out ${(activePoint.y * 255).roundToInt()}"
                        } else {
                            "${activeChannel.label} • ${activePoints.size} pts"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = activeColor,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        }

        // Fine-tune Output slider + Remove button for selected anchor
        val activePoint = activePoints.getOrNull(selectedIdx)
        if (activePoint != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    StudioSlider(
                        label = "Point #${selectedIdx + 1} Output",
                        valueText = String.format(Locale.US, "%d", (activePoint.y * 255).roundToInt()),
                        value = activePoint.y,
                        valueRange = 0f..1f,
                        onValueChange = { nextY ->
                            val updated = activePoints.toMutableList()
                            updated[selectedIdx] = activePoint.copy(y = nextY.coerceIn(0f, 1f))
                            updateChannelPoints(activeChannel, updated)
                        },
                        compact = true,
                        hapticsEnabled = hapticsEnabled,
                        testTag = "tone_curve_point_y_slider"
                    )
                }
                if (selectedIdx in 1 until activePoints.lastIndex) {
                    StudioBorderlessButton(
                        text = "Remove",
                        leadingIcon = AppIcons.Delete,
                        onClick = {
                            onBeginEdit()
                            val remaining = activePoints.toMutableList().apply { removeAt(selectedIdx) }
                            selectedIdx = -1
                            updateChannelPoints(activeChannel, remaining)
                        },
                        hapticsEnabled = hapticsEnabled,
                        testTag = "tone_curve_remove_point"
                    )
                }
            }
        }

        // Quick Tone Curve Presets Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            BUILT_IN_CURVE_PRESETS.forEach { preset ->
                StudioSelectableChip(
                    label = preset.label,
                    selected = false,
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onBeginEdit()
                        selectedIdx = -1
                        updateChannelPoints(activeChannel, preset.points)
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "tone_curve_preset_${preset.id}"
                )
            }
        }
    }
}
