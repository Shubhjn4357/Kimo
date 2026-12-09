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
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.layout.width
import androidx.compose.ui.graphics.Shadow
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
import com.kimo.design.components.StudioOdometerText
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoPalette
import com.kimo.feature.camera.domain.model.StudioPortraitMode
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Pure photographic f-stop vernier scale math (`f/1.4` .. `f/16`, 9 full stops, 24 third-stop detents).
 * Exposed internally so unit tests can verify exact round-trip precision and monotonic tick mapping.
 */
internal object StudioApertureMath {
    val MAJOR_FSTOPS = floatArrayOf(1.4f, 1.8f, 2.0f, 2.8f, 4.0f, 5.6f, 8.0f, 11f, 16f)
    const val SUBDIVISIONS_PER_STOP = 3
    val MAX_TICK_INDEX: Int = (MAJOR_FSTOPS.size - 1) * SUBDIVISIONS_PER_STOP // 24 ticks

    /**
     * Converts normalized blur intensity (`1.0` = shallowest DOF `f/1.4`, `0.0` = sharpest `f/16`)
     * into continuous tick coordinates (`0f .. 24f`).
     */
    fun blurToTickCoord(blurIntensity: Float): Float {
        val clamped = blurIntensity.coerceIn(0f, 1f)
        return (1f - clamped) * MAX_TICK_INDEX.toFloat()
    }

    /**
     * Converts continuous tick coordinates (`0f .. 24f`) back into normalized blur intensity (`0f .. 1f`).
     */
    fun tickCoordToBlur(tickCoord: Float): Float {
        val clamped = tickCoord.coerceIn(0f, MAX_TICK_INDEX.toFloat())
        return (1f - (clamped / MAX_TICK_INDEX.toFloat())).coerceIn(0f, 1f)
    }

    /**
     * Interpolates exact photographic f-stop value smoothly across major stops using logarithmic spacing.
     */
    fun tickCoordToFStop(tickCoord: Float): Float {
        val clamped = tickCoord.coerceIn(0f, MAX_TICK_INDEX.toFloat())
        val stopPos = clamped / SUBDIVISIONS_PER_STOP.toFloat()
        val lowerIdx = stopPos.toInt().coerceIn(0, MAJOR_FSTOPS.lastIndex - 1)
        val frac = (stopPos - lowerIdx).coerceIn(0f, 1f)
        val a = MAJOR_FSTOPS[lowerIdx]
        val b = MAJOR_FSTOPS[lowerIdx + 1]
        // Geometric interpolation matches authentic lens iris area steps
        return (a * (b / a).pow(frac)).coerceIn(1.4f, 16f)
    }

    fun formatFStop(fStop: Float): String = if (fStop >= 10f) {
        String.format(Locale.US, "ƒ %.0f", fStop)
    } else {
        String.format(Locale.US, "ƒ %.1f", fStop)
    }
}

private data class StudioBackdropSwatch(
    val name: String,
    val colorHex: Long
)

private val STUDIO_CUTOUT_BACKDROPS = listOf(
    StudioBackdropSwatch("Slate", 0xFF1A2436L),
    StudioBackdropSwatch("Obsidian", 0xFF0E1014L),
    StudioBackdropSwatch("Paper", 0xFFF2F0EAL),
    StudioBackdropSwatch("Sage", 0xFF284338L),
    StudioBackdropSwatch("Cobalt", 0xFF1E3E78L),
    StudioBackdropSwatch("Clay", 0xFF6B3A2CL),
    StudioBackdropSwatch("Chroma", 0xFF00B140L)
)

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
        StudioPortraitMode.STAGE_LIGHT -> "STAGE LIGHT"
        StudioPortraitMode.STAGE_MONO -> "STAGE LIGHT MONO"
        StudioPortraitMode.HIGH_KEY_MONO -> "HIGH-KEY MONO"
        StudioPortraitMode.STUDIO_CUTOUT -> "STUDIO CUTOUT"
        StudioPortraitMode.COLOR_POP -> "COLOR POP"
        StudioPortraitMode.CINEMATIC_BOKEH -> "CINEMATIC BOKEH"
        StudioPortraitMode.DARKROOM_FOCUS -> "RIM GLOW FOCUS"
    }
}

/**
 * Flagship Portrait & Studio Lighting Dial Selector featuring:
 * - All 10 pro lighting & depth styles (Natural, Studio, Contour, Stage, Stage Mono, High-Key Mono,
 *   Studio Cutout with color backdrop swatches, Color Pop, Cinematic Bokeh, Rim Glow Focus).
 * - Live 3D rotating wireframe isometric cube dead-center with curved flanking lighting orbs.
 * - Rebuilt Precision Mechanical Vernier Aperture Ring (`ƒ/1.4` .. `ƒ/16`) with 1:1 local drag tracking,
 *   stationary center needle, scrolling 1/3-stop vernier scale, major f-stop haptic detents, and odometer readout.
 */
@Composable
fun CameraStudioDialSelector(
    selectedMode: StudioPortraitMode,
    blurIntensity: Float,
    hapticsEnabled: Boolean,
    onSelectMode: (StudioPortraitMode) -> Unit,
    onChangeBlur: (Float) -> Unit,
    onLiveDragBlur: (Float) -> Unit = onChangeBlur,
    cutoutBackdropHex: Long = 0xFF1A2436L,
    onSelectCutoutBackdropHex: (Long) -> Unit = {},
    stageWhiteBackdrop: Boolean = false,
    onSelectStageWhiteBackdrop: (Boolean) -> Unit = {},
    showDepthMapOverlay: Boolean = false,
    onToggleDepthMap: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val modes = StudioPortraitMode.entries
    val selectedIdx = modes.indexOf(selectedMode).coerceAtLeast(0)

    var isDragging by remember { mutableStateOf(false) }
    var dragVelocityLean by remember { mutableFloatStateOf(0f) }
    var continuousPos by remember { mutableFloatStateOf(selectedIdx.toFloat()) }
    var containerWidthPx by remember { mutableFloatStateOf(360f) }

    val latestSelectedIdx by rememberUpdatedState(selectedIdx)
    val latestOnSelectMode by rememberUpdatedState(onSelectMode)
    val latestOnChangeBlur by rememberUpdatedState(onChangeBlur)
    val latestOnLiveDragBlur by rememberUpdatedState(onLiveDragBlur)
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

    val apertureTickCoord = StudioApertureMath.blurToTickCoord(blurIntensity)
    val apertureFStop = StudioApertureMath.tickCoordToFStop(apertureTickCoord)
    val displayIdx = animatedPos.roundToInt().coerceIn(0, modes.lastIndex)
    val displayMode = modes[displayIdx]

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        val opticalShadow = Shadow(
            color = Color.Black.copy(alpha = 0.78f),
            offset = Offset(0f, 1.5f),
            blurRadius = 5f
        )

        // Row 1: Integrated borderless Studio Lighting Label + Tactile Odometer f/Stop Depth Stepper
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.testTag("camera_studio_active_badge")
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(KimoPalette.FocusGold)
                )
                Text(
                    text = StudioCube3dMath.badgeTitle(displayMode),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.5.sp,
                        letterSpacing = 0.9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        shadow = opticalShadow
                    ),
                    color = KimoPalette.FocusGold,
                    maxLines = 1,
                    softWrap = false
                )
            }

            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(12.dp)
                    .background(Color.White.copy(alpha = 0.30f))
            )

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.20f))
                    .border(0.75.dp, Color.White.copy(alpha = 0.30f), CircleShape)
                    .clickable {
                        // Step across classic DSLR aperture stops (f/1.4 -> f/2.0 -> f/2.8 -> f/4.0 -> f/8.0 -> f/16)
                        val quickBlurSteps = floatArrayOf(1.0f, 0.75f, 0.625f, 0.50f, 0.25f, 0.0f)
                        val nearestIdx = quickBlurSteps.indices.minByOrNull { abs(quickBlurSteps[it] - blurIntensity) } ?: 0
                        val nextBlur = quickBlurSteps[(nearestIdx + 1) % quickBlurSteps.size]
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        latestOnLiveDragBlur(nextBlur)
                        latestOnChangeBlur(nextBlur)
                    }
                    .padding(horizontal = 8.dp, vertical = 3.dp)
                    .testTag("camera_studio_blur_toggle")
            ) {
                StudioOdometerText(
                    text = StudioApertureMath.formatFStop(apertureFStop),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.5.sp,
                        shadow = opticalShadow
                    ),
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(
                        if (showDepthMapOverlay) Color(0xFF00E5FF).copy(alpha = 0.28f)
                        else Color.Black.copy(alpha = 0.20f)
                    )
                    .border(
                        width = 0.85.dp,
                        color = if (showDepthMapOverlay) Color(0xFF00E5FF) else Color.White.copy(alpha = 0.30f),
                        shape = CircleShape
                    )
                    .clickable {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onToggleDepthMap()
                    }
                    .padding(horizontal = 8.dp, vertical = 3.dp)
                    .testTag("camera_studio_depth_map_toggle")
            ) {
                Text(
                    text = if (showDepthMapOverlay) "DEPTH ON" else "DEPTH",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        letterSpacing = 0.6.sp,
                        fontWeight = FontWeight.Bold,
                        shadow = opticalShadow
                    ),
                    color = if (showDepthMapOverlay) Color(0xFF00E5FF) else Color.White.copy(alpha = 0.88f),
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        // Optional inline containerless Studio Cutout Backdrop Swatches (only when STUDIO_CUTOUT is active)
        AnimatedVisibility(
            visible = displayMode == StudioPortraitMode.STUDIO_CUTOUT,
            enter = fadeIn(tween(150)) + expandVertically(spring(dampingRatio = 0.82f, stiffness = 480f)),
            exit = fadeOut(tween(120)) + shrinkVertically(tween(150))
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .padding(horizontal = 6.dp, vertical = 2.dp)
                    .testTag("camera_studio_cutout_swatches")
            ) {
                STUDIO_CUTOUT_BACKDROPS.forEach { swatch ->
                    val selected = (swatch.colorHex and 0x00FFFFFFL) == (cutoutBackdropHex and 0x00FFFFFFL)
                    Box(
                        modifier = Modifier
                            .size(if (selected) 22.dp else 18.dp)
                            .clip(CircleShape)
                            .background(Color(swatch.colorHex))
                            .border(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) KimoPalette.FocusGold else Color.White.copy(alpha = 0.58f),
                                shape = CircleShape
                            )
                            .clickable {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                onSelectCutoutBackdropHex(swatch.colorHex)
                            }
                            .testTag("camera_studio_backdrop_${swatch.name.lowercase()}")
                    )
                }
            }
        }

        // Integrated borderless Stage Light / Stage Light Mono Black | White background cutout switch
        AnimatedVisibility(
            visible = displayMode == StudioPortraitMode.STAGE_LIGHT || displayMode == StudioPortraitMode.STAGE_MONO,
            enter = fadeIn(tween(150)) + expandVertically(spring(dampingRatio = 0.82f, stiffness = 480f)),
            exit = fadeOut(tween(120)) + shrinkVertically(tween(150))
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .padding(vertical = 2.dp)
                    .testTag("camera_studio_stage_backdrop_toggle")
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onSelectStageWhiteBackdrop(false)
                        }
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                        .testTag("camera_studio_stage_black")
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(Color.Black)
                                .border(0.9.dp, Color.White.copy(alpha = 0.80f), CircleShape)
                        )
                        Text(
                            text = "BLACK",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.5.sp,
                                letterSpacing = 0.7.sp,
                                shadow = opticalShadow
                            ),
                            fontWeight = if (!stageWhiteBackdrop) FontWeight.ExtraBold else FontWeight.Medium,
                            color = if (!stageWhiteBackdrop) KimoPalette.FocusGold else Color.White.copy(alpha = 0.72f),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Box(
                        modifier = Modifier
                            .width(24.dp)
                            .height(2.dp)
                            .background(if (!stageWhiteBackdrop) KimoPalette.FocusGold else Color.Transparent)
                    )
                }

                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(11.dp)
                        .background(Color.White.copy(alpha = 0.24f))
                )

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onSelectStageWhiteBackdrop(true)
                        }
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                        .testTag("camera_studio_stage_white")
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(Color.White)
                                .border(0.9.dp, Color.Black.copy(alpha = 0.35f), CircleShape)
                        )
                        Text(
                            text = "WHITE",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.5.sp,
                                letterSpacing = 0.7.sp,
                                shadow = opticalShadow
                            ),
                            fontWeight = if (stageWhiteBackdrop) FontWeight.ExtraBold else FontWeight.Medium,
                            color = if (stageWhiteBackdrop) KimoPalette.FocusGold else Color.White.copy(alpha = 0.72f),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Box(
                        modifier = Modifier
                            .width(24.dp)
                            .height(2.dp)
                            .background(if (stageWhiteBackdrop) KimoPalette.FocusGold else Color.Transparent)
                    )
                }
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
                            val pxPerStep = (containerWidthPx * 0.17f).coerceIn(54f, 86f)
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
            val stepAngleDeg = 12.8f

            // Subtle Ghost curved wheel haze behind the orbs
            Canvas(modifier = Modifier.fillMaxSize()) {
                val bandWidth = 52.dp.toPx()
                drawArc(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.26f),
                            Color.Black.copy(alpha = 0.12f),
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

            // Neighboring lighting orbs along the downward-curving arc
            val orbTouchSizeDp = 48.dp
            val orbHalfPx = with(density) { (orbTouchSizeDp / 2).toPx() }
            modes.forEachIndexed { idx, mode ->
                val rel = idx - animatedPos
                if (abs(rel) <= 3.4f) {
                    val angleDeg = rel * stepAngleDeg
                    val rad = angleDeg * (PI / 180.0)
                    val ox = centerX + (sin(rad) * arcRadiusPx).toFloat()
                    val oy = arcCenterY - (cos(rad) * arcRadiusPx).toFloat()

                    val edgeFade = (1f - (abs(rel) / 3.35f)).coerceIn(0f, 1f)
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

            // Dead-center Rotating 3D Isometric Cube Lighting Modal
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

        // Row 3: Directly integrated borderless Precision Vernier Aperture Ring (`ƒ/1.4` .. `ƒ/16`)
        StudioApertureTickRuler(
            blurIntensity = blurIntensity,
            onLiveDragBlur = { next -> latestOnLiveDragBlur(next) },
            onBlurChange = { next -> latestOnChangeBlur(next) },
            hapticsEnabled = hapticsEnabled,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .testTag("camera_studio_depth_ruler")
        )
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
        val persp = 5.4f / (5.4f - p.z * 0.45f)
        Offset(cx + p.x * scale * persp, cy - p.y * scale * persp)
    }

    val sortedFaces = StudioCube3dMath.CUBE_FACES
        .map { indices ->
            val avgZ = indices.sumOf { rotated[it].z.toDouble() }.toFloat() / 4f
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
            StudioPortraitMode.STAGE_LIGHT -> Color(0xCC0D0E12)
            StudioPortraitMode.STAGE_MONO -> Color(0xCC121418)
            StudioPortraitMode.DARKROOM_FOCUS -> Color(0xCC1F1814)
            StudioPortraitMode.HIGH_KEY_MONO -> Color(0xD8F2F4F8)
            StudioPortraitMode.STUDIO_CUTOUT -> Color(0xCC1A2D42)
            else -> {
                val topFactor = ((normalYZ.first + 1f) * 0.5f).coerceIn(0f, 1f)
                Color.White.copy(alpha = 0.24f + topFactor * 0.24f)
            }
        }
        drawPath(path = path, color = baseShade, style = Fill)
    }

    val sphereRadius = size.minDimension * 0.165f
    drawModeInteriorSphere(mode = mode, center = Offset(cx, cy), radius = sphereRadius)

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
        StudioPortraitMode.STAGE_LIGHT -> {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFFFFE0A6), Color(0xFFCF8A48), Color(0xFF0D0E12)),
                    center = Offset(center.x, center.y - radius * 0.28f),
                    radius = radius * 1.30f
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
        StudioPortraitMode.STUDIO_CUTOUT -> {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFFBCE3FA), Color(0xFF4285F4), Color(0xFF152540)),
                    center = Offset(center.x, center.y - radius * 0.2f),
                    radius = radius * 1.35f
                ),
                radius = radius,
                center = center
            )
        }
        StudioPortraitMode.COLOR_POP -> {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFFFF7A85), Color(0xFFE59A34), Color(0xFF282B33)),
                    center = Offset(center.x - radius * 0.15f, center.y - radius * 0.2f),
                    radius = radius * 1.35f
                ),
                radius = radius,
                center = center
            )
        }
        StudioPortraitMode.CINEMATIC_BOKEH -> {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFFFFF1CC), Color(0xFFE0B46C), Color(0xFF3E3122)),
                    center = Offset(center.x + radius * 0.18f, center.y - radius * 0.22f),
                    radius = radius * 1.4f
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

private fun DrawScope.drawPortraitLightingOrb(mode: StudioPortraitMode) {
    val cx = size.width / 2f
    val cy = size.height / 2f
    val outerR = size.minDimension * 0.44f
    val innerR = size.minDimension * 0.24f

    when (mode) {
        StudioPortraitMode.NATURAL -> {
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
            drawCircle(color = Color.Black.copy(alpha = 0.44f), radius = outerR, center = Offset(cx, cy))
            drawCircle(color = Color.White.copy(alpha = 0.62f), radius = outerR, center = Offset(cx, cy), style = Stroke(width = 1.dp.toPx()))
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
            drawCircle(color = Color.Black.copy(alpha = 0.50f), radius = outerR, center = Offset(cx, cy))
            drawCircle(color = Color.White.copy(alpha = 0.52f), radius = outerR, center = Offset(cx, cy), style = Stroke(width = 1.dp.toPx()))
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
        StudioPortraitMode.STAGE_LIGHT -> {
            drawCircle(color = Color.Black.copy(alpha = 0.78f), radius = outerR, center = Offset(cx, cy))
            drawCircle(color = KimoPalette.FocusGold.copy(alpha = 0.72f), radius = outerR, center = Offset(cx, cy), style = Stroke(width = 1.1.dp.toPx()))
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFFFFDF9B), Color(0xFFB56E32), Color(0xFF14110E)),
                    center = Offset(cx, cy - innerR * 0.2f),
                    radius = innerR * 1.25f
                ),
                radius = innerR * 0.82f,
                center = Offset(cx, cy)
            )
        }
        StudioPortraitMode.STAGE_MONO -> {
            drawCircle(color = Color.Black.copy(alpha = 0.72f), radius = outerR, center = Offset(cx, cy))
            drawCircle(color = Color.White.copy(alpha = 0.42f), radius = outerR, center = Offset(cx, cy), style = Stroke(width = 1.dp.toPx()))
            drawCircle(color = Color.White.copy(alpha = 0.34f), radius = innerR * 1.1f, center = Offset(cx, cy), style = Stroke(width = 1.2.dp.toPx()))
            drawCircle(color = Color.White.copy(alpha = 0.85f), radius = innerR * 0.52f, center = Offset(cx, cy))
        }
        StudioPortraitMode.HIGH_KEY_MONO -> {
            drawCircle(color = Color.White.copy(alpha = 0.24f), radius = outerR, center = Offset(cx, cy))
            drawCircle(color = Color.White.copy(alpha = 0.65f), radius = outerR, center = Offset(cx, cy), style = Stroke(width = 1.dp.toPx()))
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
        StudioPortraitMode.STUDIO_CUTOUT -> {
            drawCircle(color = Color(0xCC182B44), radius = outerR, center = Offset(cx, cy))
            drawCircle(color = Color(0xAA7FC4FF), radius = outerR, center = Offset(cx, cy), style = Stroke(width = 1.1.dp.toPx()))
            drawCircle(color = Color.White.copy(alpha = 0.92f), radius = innerR * 0.58f, center = Offset(cx, cy - innerR * 0.25f))
            drawArc(
                color = Color.White.copy(alpha = 0.86f),
                startAngle = 200f,
                sweepAngle = 140f,
                useCenter = true,
                topLeft = Offset(cx - innerR * 1.05f, cy + innerR * 0.15f),
                size = Size(innerR * 2.1f, innerR * 1.4f)
            )
        }
        StudioPortraitMode.COLOR_POP -> {
            drawCircle(color = Color(0xCC22242A), radius = outerR, center = Offset(cx, cy))
            drawCircle(color = Color.White.copy(alpha = 0.45f), radius = outerR, center = Offset(cx, cy), style = Stroke(width = 1.dp.toPx()))
            drawCircle(
                brush = Brush.sweepGradient(
                    colors = listOf(Color(0xFFFF6B7B), Color(0xFFF6C667), Color(0xFF63D4A8), Color(0xFF6B8CFF), Color(0xFFFF6B7B)),
                    center = Offset(cx, cy)
                ),
                radius = innerR * 0.88f,
                center = Offset(cx, cy)
            )
        }
        StudioPortraitMode.CINEMATIC_BOKEH -> {
            drawCircle(color = Color.Black.copy(alpha = 0.55f), radius = outerR, center = Offset(cx, cy))
            drawCircle(color = KimoPalette.FocusGold.copy(alpha = 0.55f), radius = outerR, center = Offset(cx, cy), style = Stroke(width = 1.dp.toPx()))
            drawCircle(color = Color(0x99FFE7A8), radius = innerR * 0.58f, center = Offset(cx - innerR * 0.35f, cy - innerR * 0.22f))
            drawCircle(color = Color(0xBBFFFFFF), radius = innerR * 0.46f, center = Offset(cx + innerR * 0.34f, cy + innerR * 0.16f))
            drawCircle(color = Color(0x77FFD08A), radius = innerR * 0.32f, center = Offset(cx + innerR * 0.12f, cy - innerR * 0.44f))
        }
        StudioPortraitMode.DARKROOM_FOCUS -> {
            drawCircle(color = Color(0xB8181410), radius = outerR, center = Offset(cx, cy))
            drawCircle(color = Color(0xAAFFB56B), radius = outerR, center = Offset(cx, cy), style = Stroke(width = 1.1.dp.toPx()))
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
 * Rebuilt Precision Mechanical Vernier Aperture Ring (`ƒ/1.4` .. `ƒ/16`):
 * - Uses local immediate `workingTickCoord` while dragging so StateFlow latency NEVER fights or drops ticks.
 * - Stationary dead-center gold/crimson hairline needle with scrolling vernier tick scale underneath.
 * - Crisp haptic click on every 1/3-stop sub-tick, heavier detent click on every full f-stop,
 *   direct tap-to-jump on quick f-stop presets, and critically damped snap-to-notch on release.
 */
@Composable
internal fun StudioApertureTickRuler(
    blurIntensity: Float,
    onLiveDragBlur: (Float) -> Unit,
    onBlurChange: (Float) -> Unit,
    hapticsEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val latestOnLiveDragBlur by rememberUpdatedState(onLiveDragBlur)
    val latestOnBlur by rememberUpdatedState(onBlurChange)
    val latestHaptics by rememberUpdatedState(hapticsEnabled)

    var widthPx by remember { mutableFloatStateOf(300f) }
    var isDragging by remember { mutableStateOf(false) }
    var workingTick by remember { mutableFloatStateOf(StudioApertureMath.blurToTickCoord(blurIntensity)) }
    var lastDetentTick by remember { mutableIntStateOf(StudioApertureMath.blurToTickCoord(blurIntensity).roundToInt()) }

    LaunchedEffect(blurIntensity, isDragging) {
        if (!isDragging) {
            val synced = StudioApertureMath.blurToTickCoord(blurIntensity)
            workingTick = synced
            lastDetentTick = synced.roundToInt()
        }
    }

    val displayedTick by animateFloatAsState(
        targetValue = workingTick,
        animationSpec = if (isDragging) {
            spring(dampingRatio = 1f, stiffness = 2800f)
        } else {
            spring(dampingRatio = 0.86f, stiffness = 560f)
        },
        label = "studio_aperture_vernier_tick"
    )

    val activeFStop = StudioApertureMath.tickCoordToFStop(displayedTick)
    val labelShadow = Shadow(
        color = Color.Black.copy(alpha = 0.78f),
        offset = Offset(0f, 1f),
        blurRadius = 4f
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = modifier.padding(horizontal = 4.dp, vertical = 2.dp)
    ) {
        // Quick-jump photographic f-stop labels (`1.4`, `2.0`, `2.8`, `4.0`, `5.6`, `8.0`, `16`)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val quickStops = intArrayOf(0, 2, 3, 4, 5, 6, 8)
            quickStops.forEach { stopIdx ->
                val stopTick = stopIdx * StudioApertureMath.SUBDIVISIONS_PER_STOP
                val stopF = StudioApertureMath.MAJOR_FSTOPS[stopIdx]
                val isNear = abs(displayedTick - stopTick) < 1.35f
                Text(
                    text = if (stopF >= 10f) "${stopF.toInt()}" else String.format(Locale.US, "%.1f", stopF),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 9.5.sp,
                        fontWeight = if (isNear) FontWeight.ExtraBold else FontWeight.Medium,
                        shadow = labelShadow
                    ),
                    color = if (isNear) KimoPalette.FocusGold else Color.White.copy(alpha = 0.64f),
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable {
                            workingTick = stopTick.toFloat()
                            lastDetentTick = stopTick
                            KimoHaptics.performSegmentSelect(view, latestHaptics)
                            val nextBlur = StudioApertureMath.tickCoordToBlur(stopTick.toFloat())
                            latestOnLiveDragBlur(nextBlur)
                            latestOnBlur(nextBlur)
                        }
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                )
            }
        }

        // Scrolling Mechanical Vernier Tick Tape under Stationary Dead-Center Needle
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .height(30.dp)
                .onSizeChanged { if (it.width > 0) widthPx = it.width.toFloat() }
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        val frac = (offset.x / widthPx.coerceAtLeast(120f)).coerceIn(0f, 1f)
                        val snapped = (frac * StudioApertureMath.MAX_TICK_INDEX).roundToInt()
                            .coerceIn(0, StudioApertureMath.MAX_TICK_INDEX)
                        workingTick = snapped.toFloat()
                        lastDetentTick = snapped
                        if (snapped % StudioApertureMath.SUBDIVISIONS_PER_STOP == 0) {
                            KimoHaptics.performSegmentSelect(view, latestHaptics)
                        } else {
                            KimoHaptics.performSnapTick(view, latestHaptics)
                        }
                        val nextBlur = StudioApertureMath.tickCoordToBlur(snapped.toFloat())
                        latestOnLiveDragBlur(nextBlur)
                        latestOnBlur(nextBlur)
                    }
                }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragStart = {
                            isDragging = true
                            lastDetentTick = workingTick.roundToInt()
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            val pxPerTick = (widthPx / 16f).coerceIn(13f, 24f)
                            val nextTick = (workingTick - dragAmount / pxPerTick)
                                .coerceIn(0f, StudioApertureMath.MAX_TICK_INDEX.toFloat())
                            workingTick = nextTick
                            val detent = nextTick.roundToInt().coerceIn(0, StudioApertureMath.MAX_TICK_INDEX)
                            if (detent != lastDetentTick) {
                                lastDetentTick = detent
                                if (detent % StudioApertureMath.SUBDIVISIONS_PER_STOP == 0) {
                                    KimoHaptics.performSegmentSelect(view, latestHaptics)
                                } else {
                                    KimoHaptics.performSnapTick(view, latestHaptics)
                                }
                            }
                            val liveBlur = StudioApertureMath.tickCoordToBlur(nextTick)
                            latestOnLiveDragBlur(liveBlur)
                            latestOnBlur(liveBlur)
                        },
                        onDragEnd = {
                            val snapped = workingTick.roundToInt().coerceIn(0, StudioApertureMath.MAX_TICK_INDEX)
                            workingTick = snapped.toFloat()
                            lastDetentTick = snapped
                            val nextBlur = StudioApertureMath.tickCoordToBlur(snapped.toFloat())
                            latestOnLiveDragBlur(nextBlur)
                            latestOnBlur(nextBlur)
                            isDragging = false
                        },
                        onDragCancel = {
                            val snapped = workingTick.roundToInt().coerceIn(0, StudioApertureMath.MAX_TICK_INDEX)
                            workingTick = snapped.toFloat()
                            isDragging = false
                        }
                    )
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val centerX = size.width / 2f
                val midY = size.height * 0.56f
                val tickSpacingPx = (size.width / 15.5f).coerceIn(12.dp.toPx(), 20.dp.toPx())

                for (i in 0..StudioApertureMath.MAX_TICK_INDEX) {
                    val deltaTicks = i - displayedTick
                    val x = centerX + deltaTicks * tickSpacingPx
                    if (x < -4f || x > size.width + 4f) continue

                    val normEdge = (abs(x - centerX) / (size.width * 0.5f)).coerceIn(0f, 1f)
                    val edgeAlpha = (1f - normEdge * normEdge * 0.84f).coerceIn(0.14f, 1f)
                    val isMajor = i % StudioApertureMath.SUBDIVISIONS_PER_STOP == 0
                    val isCenterSnap = abs(deltaTicks) < 0.42f

                    val halfH = when {
                        isCenterSnap -> 10.dp.toPx()
                        isMajor -> 8.dp.toPx()
                        else -> 4.5.dp.toPx()
                    }
                    val tickColor = when {
                        isCenterSnap -> KimoPalette.FocusGold
                        isMajor -> Color.White.copy(alpha = edgeAlpha * 0.92f)
                        else -> Color.White.copy(alpha = edgeAlpha * 0.55f)
                    }
                    drawLine(
                        color = tickColor,
                        start = Offset(x, midY - halfH),
                        end = Offset(x, midY + halfH),
                        strokeWidth = if (isCenterSnap || isMajor) 1.75.dp.toPx() else 1.1.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }

                // Stationary precision center indicator needle + top triangle notch
                val needleColor = if (isDragging) KimoPalette.RecordingCrimson else KimoPalette.FocusGold
                drawLine(
                    color = needleColor,
                    start = Offset(centerX, 2.dp.toPx()),
                    end = Offset(centerX, size.height - 2.dp.toPx()),
                    strokeWidth = 2.2.dp.toPx(),
                    cap = StrokeCap.Round
                )
                val tri = Path().apply {
                    moveTo(centerX, 5.dp.toPx())
                    lineTo(centerX - 3.5.dp.toPx(), 0.5.dp.toPx())
                    lineTo(centerX + 3.5.dp.toPx(), 0.5.dp.toPx())
                    close()
                }
                drawPath(tri, color = needleColor)
            }
        }

        // Subtle live depth readout footer
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "BOKEH",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp, letterSpacing = 0.8.sp),
                color = Color.White.copy(alpha = 0.45f)
            )
            StudioOdometerText(
                text = "DEPTH ${StudioApertureMath.formatFStop(activeFStop)}",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, letterSpacing = 0.5.sp),
                fontWeight = FontWeight.Bold,
                color = KimoPalette.FocusGold
            )
            Text(
                text = "SHARP",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp, letterSpacing = 0.8.sp),
                color = Color.White.copy(alpha = 0.45f)
            )
        }
    }
}
