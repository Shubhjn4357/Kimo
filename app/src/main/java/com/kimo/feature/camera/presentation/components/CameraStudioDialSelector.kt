package com.kimo.feature.camera.presentation.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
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
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoPalette
import com.kimo.feature.camera.domain.model.StudioPortraitMode
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Pure 3D projection math for the Studio Portrait isometric lighting cube.
 * Exposed as internal helpers for deterministic unit testing.
 */
internal data class Vec3(val x: Float, val y: Float, val z: Float)

internal object StudioCube3dMath {
    const val BASE_YAW_DEG = 45f
    const val BASE_PITCH_DEG = 35.264f // Exact isometric elevation atan(1 / sqrt(2))
    const val DEGREES_PER_MODE_STEP = 90f

    val CUBE_VERTICES = arrayOf(
        Vec3(-1f, -1f, -1f),
        Vec3(1f, -1f, -1f),
        Vec3(1f, 1f, -1f),
        Vec3(-1f, 1f, -1f),
        Vec3(-1f, -1f, 1f),
        Vec3(1f, -1f, 1f),
        Vec3(1f, 1f, 1f),
        Vec3(-1f, 1f, 1f)
    )

    val CUBE_FACES = arrayOf(
        intArrayOf(4, 5, 6, 7), // +Z front
        intArrayOf(1, 0, 3, 2), // -Z back
        intArrayOf(0, 4, 7, 3), // -X left
        intArrayOf(5, 1, 2, 6), // +X right
        intArrayOf(3, 7, 6, 2), // +Y top
        intArrayOf(0, 1, 5, 4)  // -Y bottom
    )

    val CUBE_EDGES = arrayOf(
        0 to 1, 1 to 2, 2 to 3, 3 to 0,
        4 to 5, 5 to 6, 6 to 7, 7 to 4,
        0 to 4, 1 to 5, 2 to 6, 3 to 7
    )

    fun computeYawDegrees(continuousModePosition: Float): Float =
        BASE_YAW_DEG + continuousModePosition * DEGREES_PER_MODE_STEP

    fun rotatePoint(v: Vec3, yawDeg: Float, pitchDeg: Float): Vec3 {
        val yawRad = yawDeg * (PI / 180.0)
        val pitchRad = pitchDeg * (PI / 180.0)
        val cy = cos(yawRad).toFloat()
        val sy = sin(yawRad).toFloat()
        val cp = cos(pitchRad).toFloat()
        val sp = sin(pitchRad).toFloat()

        // Rotate around Y axis (horizontal drag spin)
        val x1 = v.x * cy + v.z * sy
        val z1 = -v.x * sy + v.z * cy
        val y1 = v.y

        // Tilt around X axis (isometric elevation)
        val y2 = y1 * cp - z1 * sp
        val z2 = y1 * sp + z1 * cp
        return Vec3(x1, y2, z2)
    }

    fun badgeTitle(mode: StudioPortraitMode): String = when (mode) {
        StudioPortraitMode.NATURAL -> "NATURAL LIGHT"
        StudioPortraitMode.STUDIO_LIGHT -> "STUDIO LIGHT"
        StudioPortraitMode.CONTOUR_LIGHT -> "CONTOUR LIGHT"
        StudioPortraitMode.STAGE_MONO -> "STAGE LIGHT MONO"
        StudioPortraitMode.HIGH_KEY_MONO -> "HIGH-KEY MONO"
        StudioPortraitMode.DARKROOM_FOCUS -> "DARKROOM FOCUS"
    }
}

/**
 * iPhone Portrait Lighting-inspired Studio Mode Selector featuring:
 * - Clean yellow active lighting badge (`STUDIO LIGHT`, `CONTOUR LIGHT`, etc.) + compact `ƒ/x.x` depth pill (zero overlapping text!).
 * - Live 3D rotating wireframe isometric cube preview dead-center with an interior shaded lighting sphere that rotates in real 3D as the user drags horizontally.
 * - Curved arc of clean circular lighting orbs flanking the 3D cube with generous non-overlapping spacing & smooth edge fade.
 * - Expandable precision tick-mark depth ruler (`ƒ/1.4` .. `ƒ/8.0`) when tapping the `ƒ` aperture pill.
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

    var isDragging by remember { mutableStateOf(false) }
    var dragVelocityLean by remember { mutableFloatStateOf(0f) }
    var continuousPos by remember { mutableFloatStateOf(selectedIdx.toFloat()) }
    var containerWidthPx by remember { mutableFloatStateOf(360f) }
    var showDepthRuler by remember { mutableStateOf(false) }

    val latestSelectedIdx by rememberUpdatedState(selectedIdx)
    val latestOnSelectMode by rememberUpdatedState(onSelectMode)
    val latestOnChangeBlur by rememberUpdatedState(onChangeBlur)
    val latestBlur by rememberUpdatedState(blurIntensity)
    val latestHaptics by rememberUpdatedState(hapticsEnabled)

    LaunchedEffect(selectedIdx, isDragging) {
        if (!isDragging) {
            continuousPos = selectedIdx.toFloat()
            dragVelocityLean = 0f
        }
    }

    val animatedPos by animateFloatAsState(
        targetValue = continuousPos,
        animationSpec = if (isDragging) {
            spring(dampingRatio = 1f, stiffness = 2400f)
        } else {
            spring(dampingRatio = 0.78f, stiffness = 420f)
        },
        label = "studio_cube_carousel_pos"
    )
    val animatedPitchTilt by animateFloatAsState(
        targetValue = if (isDragging) dragVelocityLean else 0f,
        animationSpec = spring(dampingRatio = 0.75f, stiffness = 380f),
        label = "studio_cube_pitch_tilt"
    )

    val apertureFStop = (8.0f - blurIntensity.coerceIn(0f, 1f) * 6.6f).coerceIn(1.4f, 8.0f)
    val displayIdx = animatedPos.roundToInt().coerceIn(0, modes.lastIndex)
    val displayMode = modes[displayIdx]

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        // Row 1: Crisp Yellow Active Lighting Pill + Compact f/Stop Depth Toggle (zero overlap)
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = KimoPalette.FocusGold,
                modifier = Modifier.testTag("camera_studio_active_badge")
            ) {
                Text(
                    text = StudioCube3dMath.badgeTitle(displayMode),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        letterSpacing = 0.65.sp,
                        fontWeight = FontWeight.ExtraBold
                    ),
                    color = Color(0xFF141414),
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }

            Surface(
                shape = CircleShape,
                color = if (showDepthRuler) KimoPalette.FocusGold.copy(alpha = 0.22f) else Color.Black.copy(alpha = 0.56f),
                border = BorderStroke(
                    width = 1.dp,
                    color = if (showDepthRuler) KimoPalette.FocusGold else Color.White.copy(alpha = 0.36f)
                ),
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        showDepthRuler = !showDepthRuler
                    }
                    .testTag("camera_studio_blur_toggle")
            ) {
                Text(
                    text = String.format(Locale.US, "ƒ %.1f", apertureFStop),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = if (showDepthRuler) KimoPalette.FocusGold else Color.White,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }

        // Row 2: Curved Lighting Orb Arc + Live Rotating 3D Wireframe Cube Modal Dead-Center
        BoxWithConstraints(
            contentAlignment = Alignment.TopCenter,
            modifier = Modifier
                .fillMaxWidth()
                .height(82.dp)
                .clipToBounds()
                .onSizeChanged { if (it.width > 0) containerWidthPx = it.width.toFloat() }
                .pointerInput(modes.size) {
                    detectHorizontalDragGestures(
                        onDragStart = {
                            isDragging = true
                            KimoHaptics.performSnapTick(view, latestHaptics)
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            val pxPerStep = (containerWidthPx * 0.19f).coerceIn(58f, 92f)
                            val deltaMode = -(dragAmount / pxPerStep)
                            val nextPos = (continuousPos + deltaMode).coerceIn(0f, modes.lastIndex.toFloat())
                            val prevSnap = continuousPos.roundToInt()
                            val nextSnap = nextPos.roundToInt().coerceIn(0, modes.lastIndex)
                            continuousPos = nextPos
                            dragVelocityLean = (dragAmount * 0.28f).coerceIn(-7.5f, 7.5f)
                            if (nextSnap != prevSnap) {
                                KimoHaptics.performSegmentSelect(view, latestHaptics)
                                latestOnSelectMode(modes[nextSnap])
                            }
                        },
                        onDragEnd = {
                            val targetIdx = continuousPos.roundToInt().coerceIn(0, modes.lastIndex)
                            continuousPos = targetIdx.toFloat()
                            dragVelocityLean = 0f
                            if (targetIdx != latestSelectedIdx) {
                                latestOnSelectMode(modes[targetIdx])
                            }
                            isDragging = false
                        },
                        onDragCancel = {
                            continuousPos = latestSelectedIdx.toFloat()
                            dragVelocityLean = 0f
                            isDragging = false
                        }
                    )
                }
                .testTag("camera_studio_dial")
        ) {
            val density = LocalDensity.current
            val widthPx = with(density) { maxWidth.toPx() }
            val arcRadiusPx = (widthPx * 0.72f).coerceIn(
                with(density) { 210.dp.toPx() },
                with(density) { 360.dp.toPx() }
            )
            val centerX = widthPx / 2f
            val crestY = with(density) { 28.dp.toPx() }
            val arcCenterY = crestY + arcRadiusPx
            val stepAngleDeg = 13.5f

            // Subtle dark curved wheel haze behind the orbs (matches reference image depth curve)
            Canvas(modifier = Modifier.fillMaxSize()) {
                val bandWidth = 52.dp.toPx()
                drawArc(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.50f),
                            Color.Black.copy(alpha = 0.24f),
                            Color.Transparent
                        ),
                        startY = crestY - 24.dp.toPx(),
                        endY = size.height
                    ),
                    startAngle = 225f,
                    sweepAngle = 90f,
                    useCenter = false,
                    topLeft = Offset(centerX - arcRadiusPx, arcCenterY - arcRadiusPx),
                    size = Size(arcRadiusPx * 2f, arcRadiusPx * 2f),
                    style = Stroke(width = bandWidth, cap = StrokeCap.Round)
                )
            }

            // Neighboring lighting orbs along the downward-curving arc (zero text labels -> zero overlap!)
            val orbTouchSizeDp = 48.dp
            val orbHalfPx = with(density) { (orbTouchSizeDp / 2).toPx() }
            modes.forEachIndexed { idx, mode ->
                val rel = idx - animatedPos
                if (abs(rel) <= 3.3f) {
                    val angleDeg = rel * stepAngleDeg
                    val rad = angleDeg * (PI / 180.0)
                    val ox = centerX + (sin(rad) * arcRadiusPx).toFloat()
                    val oy = arcCenterY - (cos(rad) * arcRadiusPx).toFloat()

                    val edgeFade = (1f - (abs(rel) / 3.25f)).coerceIn(0f, 1f)
                    // Center orb smoothly fades out inside the 3D cube slot so the rotating 3D cube takes center stage
                    val centerHide = ((abs(rel) - 0.18f) / 0.42f).coerceIn(0f, 1f)
                    val orbAlpha = edgeFade * centerHide

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .offset { IntOffset((ox - orbHalfPx).roundToInt(), (oy - orbHalfPx).roundToInt()) }
                            .size(orbTouchSizeDp)
                            .clip(CircleShape)
                            .clickable {
                                KimoHaptics.performSegmentSelect(view, latestHaptics)
                                continuousPos = idx.toFloat()
                                latestOnSelectMode(mode)
                            }
                            .testTag("camera_studio_mode_${mode.name.lowercase()}")
                    ) {
                        if (orbAlpha > 0.02f) {
                            Canvas(
                                modifier = Modifier
                                    .size(34.dp)
                                    .graphicsLayer {
                                        alpha = orbAlpha
                                        val s = 0.82f + 0.18f * edgeFade
                                        scaleX = s
                                        scaleY = s
                                    }
                            ) {
                                drawPortraitLightingOrb(mode = mode)
                            }
                        }
                    }
                }
            }

            // Dead-center Rotating 3D Isometric Cube Lighting Modal (spins smoothly in 3D on drag!)
            val cubeSizeDp = 54.dp
            val cubeHalfPx = with(density) { (cubeSizeDp / 2).toPx() }
            val yawDeg = StudioCube3dMath.computeYawDegrees(animatedPos)
            val pitchDeg = StudioCube3dMath.BASE_PITCH_DEG + animatedPitchTilt

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset { IntOffset((centerX - cubeHalfPx).roundToInt(), (crestY - cubeHalfPx).roundToInt()) }
                    .size(cubeSizeDp)
                    .testTag("camera_studio_cube_preview")
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawRotating3dLightingCube(
                        mode = displayMode,
                        yawDeg = yawDeg,
                        pitchDeg = pitchDeg
                    )
                }
            }
        }

        // Row 3: Optional Precision Vertical Tick-Mark Depth Ruler (like iPhone Portrait f/stop slider in reference)
        AnimatedVisibility(
            visible = showDepthRuler,
            enter = fadeIn(tween(160)) + expandVertically(tween(200)),
            exit = fadeOut(tween(130)) + shrinkVertically(tween(170))
        ) {
            StudioApertureTickRuler(
                blurIntensity = blurIntensity,
                onBlurChange = { next ->
                    latestOnChangeBlur(next)
                },
                hapticsEnabled = hapticsEnabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .testTag("camera_studio_depth_ruler")
            )
        }
    }
}

/**
 * Draws the translucent 3D wireframe isometric cube with a dynamically lit interior sphere
 * that rotates continuously in 3D as the user drags across Studio lighting modes.
 */
private fun DrawScope.drawRotating3dLightingCube(
    mode: StudioPortraitMode,
    yawDeg: Float,
    pitchDeg: Float
) {
    val cx = size.width / 2f
    val cy = size.height / 2f
    val scale = size.minDimension * 0.275f

    val rotated = Array(8) { idx ->
        StudioCube3dMath.rotatePoint(StudioCube3dMath.CUBE_VERTICES[idx], yawDeg, pitchDeg)
    }
    val projected = Array(8) { idx ->
        val p = rotated[idx]
        // Subtle perspective foreshortening for authentic 3D feel during drag rotation
        val persp = 5.4f / (5.4f - p.z * 0.45f)
        Offset(cx + p.x * scale * persp, cy - p.y * scale * persp)
    }

    // Sort faces back-to-front by average Z
    val sortedFaces = StudioCube3dMath.CUBE_FACES
        .map { indices ->
            val avgZ = indices.sumOf { rotated[it].z.toDouble() }.toFloat() / 4f
            // Compute face normal for shading
            val v0 = rotated[indices[0]]
            val v1 = rotated[indices[1]]
            val v2 = rotated[indices[2]]
            val ax = v1.x - v0.x; val ay = v1.y - v0.y; val az = v1.z - v0.z
            val bx = v2.x - v0.x; val by = v2.y - v0.y; val bz = v2.z - v0.z
            val nz = ax * by - ay * bx
            val ny = az * bx - ax * bz
            Triple(indices, avgZ, Pair(ny, nz))
        }
        .sortedBy { it.second }

    // 1. Draw back faces first (behind the interior lighting sphere)
    for ((indices, avgZ, normalYZ) in sortedFaces) {
        if (avgZ > 0f) continue
        val path = Path().apply {
            moveTo(projected[indices[0]].x, projected[indices[0]].y)
            lineTo(projected[indices[1]].x, projected[indices[1]].y)
            lineTo(projected[indices[2]].x, projected[indices[2]].y)
            lineTo(projected[indices[3]].x, projected[indices[3]].y)
            close()
        }
        val baseShade = when (mode) {
            StudioPortraitMode.STAGE_MONO -> Color(0xCC121418)
            StudioPortraitMode.DARKROOM_FOCUS -> Color(0xCC1F1D1A)
            StudioPortraitMode.HIGH_KEY_MONO -> Color(0xD8F2F4F8)
            else -> {
                val topFactor = ((normalYZ.first + 1f) * 0.5f).coerceIn(0f, 1f)
                Color.White.copy(alpha = 0.24f + topFactor * 0.24f)
            }
        }
        drawPath(path = path, color = baseShade, style = Fill)
    }

    // 2. Draw interior 3D shaded lighting sphere right at the cube's center (reflecting active Studio lighting!)
    val sphereRadius = size.minDimension * 0.165f
    drawModeInteriorSphere(mode = mode, center = Offset(cx, cy), radius = sphereRadius)

    // 3. Draw subtle translucent front glass sheen over the cube faces
    for ((indices, avgZ, normalYZ) in sortedFaces) {
        if (avgZ <= 0f) continue
        val path = Path().apply {
            moveTo(projected[indices[0]].x, projected[indices[0]].y)
            lineTo(projected[indices[1]].x, projected[indices[1]].y)
            lineTo(projected[indices[2]].x, projected[indices[2]].y)
            lineTo(projected[indices[3]].x, projected[indices[3]].y)
            close()
        }
        val sheenAlpha = if (mode == StudioPortraitMode.HIGH_KEY_MONO) {
            0.22f
        } else {
            (0.08f + ((normalYZ.first + 1f) * 0.5f).coerceIn(0f, 1f) * 0.14f)
        }
        drawPath(path = path, color = Color.White.copy(alpha = sheenAlpha), style = Fill)
    }

    // 4. Draw 3D cube wireframe edges: subtle inner back edges first, then crisp golden front/silhouette edges
    val gold = KimoPalette.FocusGold
    for ((a, b) in StudioCube3dMath.CUBE_EDGES) {
        val midZ = (rotated[a].z + rotated[b].z) * 0.5f
        val isBackEdge = midZ < -0.25f
        drawLine(
            color = if (isBackEdge) gold.copy(alpha = 0.34f) else gold.copy(alpha = 0.96f),
            start = projected[a],
            end = projected[b],
            strokeWidth = if (isBackEdge) 1.dp.toPx() else 1.75.dp.toPx(),
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawModeInteriorSphere(
    mode: StudioPortraitMode,
    center: Offset,
    radius: Float
) {
    when (mode) {
        StudioPortraitMode.NATURAL -> {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White, Color(0xFFE5E8EE), Color(0xFFA9B0BC)),
                    center = Offset(center.x, center.y - radius * 0.25f),
                    radius = radius * 1.35f
                ),
                radius = radius,
                center = center
            )
        }
        StudioPortraitMode.STUDIO_LIGHT -> {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFFFFFDF7), Color(0xFFEAECEF), Color(0xFF9EA5B0)),
                    center = Offset(center.x, center.y - radius * 0.35f),
                    radius = radius * 1.45f
                ),
                radius = radius,
                center = center
            )
        }
        StudioPortraitMode.CONTOUR_LIGHT -> {
            // Dramatic split directional studio lighting across sphere (key on right/top, deep contour shadow on bottom-left)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White, Color(0xFF8B909A), Color(0xFF1A1D22)),
                    center = Offset(center.x + radius * 0.35f, center.y - radius * 0.32f),
                    radius = radius * 1.42f
                ),
                radius = radius,
                center = center
            )
        }
        StudioPortraitMode.STAGE_MONO -> {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White, Color(0xFF70747C), Color(0xFF0E1014)),
                    center = Offset(center.x, center.y - radius * 0.30f),
                    radius = radius * 1.25f
                ),
                radius = radius,
                center = center
            )
        }
        StudioPortraitMode.HIGH_KEY_MONO -> {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White, Color(0xFFF3F4F6), Color(0xFFC8CDD6)),
                    center = center,
                    radius = radius * 1.25f
                ),
                radius = radius,
                center = center
            )
        }
        StudioPortraitMode.DARKROOM_FOCUS -> {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFFF3E2C7), Color(0xFF6B5D4D), Color(0xFF171411)),
                    center = Offset(center.x - radius * 0.28f, center.y - radius * 0.28f),
                    radius = radius * 1.35f
                ),
                radius = radius,
                center = center
            )
        }
    }
}

/**
 * Draws each non-selected circular Portrait Lighting icon orb along the curved arc,
 * closely matching the iPhone Portrait Lighting visual symbols with zero text clutter.
 */
private fun DrawScope.drawPortraitLightingOrb(mode: StudioPortraitMode) {
    val cx = size.width / 2f
    val cy = size.height / 2f
    val outerR = size.minDimension * 0.44f
    val innerR = size.minDimension * 0.24f

    when (mode) {
        StudioPortraitMode.NATURAL -> {
            // Dotted sun halo + bright luminous core (matches left-most orb in reference)
            val dots = 12
            for (i in 0 until dots) {
                val a = (i * (360.0 / dots)) * (PI / 180.0)
                drawCircle(
                    color = Color.White.copy(alpha = 0.78f),
                    radius = 1.05.dp.toPx(),
                    center = Offset(cx + (cos(a) * outerR).toFloat(), cy + (sin(a) * outerR).toFloat())
                )
            }
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White, Color(0xFFD5D9E0)),
                    center = Offset(cx, cy - innerR * 0.2f),
                    radius = innerR * 1.4f
                ),
                radius = innerR,
                center = Offset(cx, cy)
            )
        }
        StudioPortraitMode.STUDIO_LIGHT -> {
            drawCircle(
                color = Color.Black.copy(alpha = 0.44f),
                radius = outerR,
                center = Offset(cx, cy)
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.62f),
                radius = outerR,
                center = Offset(cx, cy),
                style = Stroke(width = 1.dp.toPx())
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White, Color(0xFFBAC0CA), Color(0xFF4B515C)),
                    center = Offset(cx, cy - innerR * 0.3f),
                    radius = innerR * 1.4f
                ),
                radius = innerR,
                center = Offset(cx, cy)
            )
        }
        StudioPortraitMode.CONTOUR_LIGHT -> {
            drawCircle(
                color = Color.Black.copy(alpha = 0.50f),
                radius = outerR,
                center = Offset(cx, cy)
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.52f),
                radius = outerR,
                center = Offset(cx, cy),
                style = Stroke(width = 1.dp.toPx())
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White, Color(0xFF7D828C), Color(0xFF181B20)),
                    center = Offset(cx + innerR * 0.35f, cy - innerR * 0.3f),
                    radius = innerR * 1.45f
                ),
                radius = innerR,
                center = Offset(cx, cy)
            )
        }
        StudioPortraitMode.STAGE_MONO -> {
            drawCircle(
                color = Color.Black.copy(alpha = 0.72f),
                radius = outerR,
                center = Offset(cx, cy)
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.42f),
                radius = outerR,
                center = Offset(cx, cy),
                style = Stroke(width = 1.dp.toPx())
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.34f),
                radius = innerR * 1.1f,
                center = Offset(cx, cy),
                style = Stroke(width = 1.2.dp.toPx())
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.85f),
                radius = innerR * 0.52f,
                center = Offset(cx, cy)
            )
        }
        StudioPortraitMode.HIGH_KEY_MONO -> {
            drawCircle(
                color = Color.White.copy(alpha = 0.24f),
                radius = outerR,
                center = Offset(cx, cy)
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.65f),
                radius = outerR,
                center = Offset(cx, cy),
                style = Stroke(width = 1.dp.toPx())
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White, Color(0xFFE2E6EE)),
                    center = Offset(cx, cy),
                    radius = innerR * 1.25f
                ),
                radius = innerR * 0.95f,
                center = Offset(cx, cy)
            )
        }
        StudioPortraitMode.DARKROOM_FOCUS -> {
            drawCircle(
                color = Color(0xB8181410),
                radius = outerR,
                center = Offset(cx, cy)
            )
            drawCircle(
                color = Color(0x88E5CFA8),
                radius = outerR,
                center = Offset(cx, cy),
                style = Stroke(width = 1.dp.toPx())
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFFF0DEC2), Color(0xFF4D4236), Color(0xFF161310)),
                    center = Offset(cx - innerR * 0.25f, cy - innerR * 0.25f),
                    radius = innerR * 1.35f
                ),
                radius = innerR,
                center = Offset(cx, cy)
            )
        }
    }
}

/**
 * Precision vertical tick-mark depth blur ruler matching the bottom tick scale in the reference image.
 */
@Composable
private fun StudioApertureTickRuler(
    blurIntensity: Float,
    onBlurChange: (Float) -> Unit,
    hapticsEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val latestBlur by rememberUpdatedState(blurIntensity)
    val latestOnBlur by rememberUpdatedState(onBlurChange)
    val latestHaptics by rememberUpdatedState(hapticsEnabled)
    var widthPx by remember { mutableFloatStateOf(260f) }
    var lastTickStep by remember { mutableStateOf((blurIntensity * 20f).roundToInt()) }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .height(34.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color.Black.copy(alpha = 0.42f))
            .onSizeChanged { if (it.width > 0) widthPx = it.width.toFloat() }
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, dragAmount ->
                    change.consume()
                    val next = (latestBlur + dragAmount / widthPx.coerceAtLeast(160f)).coerceIn(0f, 1f)
                    val step = (next * 20f).roundToInt()
                    if (step != lastTickStep) {
                        lastTickStep = step
                        KimoHaptics.performSnapTick(view, latestHaptics)
                    }
                    latestOnBlur(next)
                }
            }
            .padding(horizontal = 12.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val totalTicks = 28
            val spacing = size.width / totalTicks.toFloat()
            val midY = size.height * 0.56f
            val needleX = size.width * blurIntensity.coerceIn(0f, 1f)

            for (i in 0..totalTicks) {
                val x = i * spacing
                val isMajor = i % 7 == 0
                val halfH = if (isMajor) 7.dp.toPx() else 4.dp.toPx()
                val distFromNeedle = abs(x - needleX) / size.width
                val alpha = (0.85f - distFromNeedle * 0.55f).coerceIn(0.24f, 0.85f)
                drawLine(
                    color = Color.White.copy(alpha = alpha),
                    start = Offset(x, midY - halfH),
                    end = Offset(x, midY + halfH),
                    strokeWidth = if (isMajor) 1.5.dp.toPx() else 1.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Crisp tall white indicator needle at active depth position
            drawLine(
                color = KimoPalette.FocusGold,
                start = Offset(needleX, 4.dp.toPx()),
                end = Offset(needleX, size.height - 4.dp.toPx()),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
    }
}
