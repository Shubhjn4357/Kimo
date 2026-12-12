package com.kimo.features.studio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.kimo.core.model.ChromaKeySpec
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import com.kimo.core.model.VideoMaskShape
import com.kimo.core.model.VideoMaskSpec
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.design.tokens.KimoHaptics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private enum class MaskHandleTarget {
    BODY,
    FEATHER,
    RIGHT_EDGE,
    BOTTOM_EDGE
}

/**
 * Direct-manipulation on-canvas vector overlay for Parametric Video Masking.
 * Supports:
 * - 1-finger drag inside mask -> move center with magnetic 0.5f center snap
 * - 2-finger pinch + twist -> scale & rotate with cardinal haptic detents (0/45/90/180 deg)
 * - Outer feather chevron handle -> drag outward/inward to adjust soft feather live
 * - Right/bottom edge pills -> independent width/height resizing
 * - Compact top micro-pill -> instant Invert & Keyframe Diamond toggle
 */
@Composable
fun StudioVideoMaskCanvasOverlay(
    mask: VideoMaskSpec,
    hasMaskKeyframeAtPlayhead: Boolean,
    hapticsEnabled: Boolean,
    onMaskChange: (VideoMaskSpec, Boolean) -> Unit,
    onToggleMaskKeyframe: () -> Unit,
    showTopHud: Boolean = true,
    modifier: Modifier = Modifier
) {
    if (!mask.isActive) return
    val view = LocalView.current
    val density = LocalDensity.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val latestMask by rememberUpdatedState(mask)
    val latestOnMaskChange by rememberUpdatedState(onMaskChange)

    var activeHintText by remember { mutableStateOf<String?>(null) }
    var snappedCenterX by remember { mutableStateOf(false) }
    var snappedCenterY by remember { mutableStateOf(false) }

    val handleHitRadiusPx = with(density) { 28.dp.toPx() }
    val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(mask.shape) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val wPx = size.width.toFloat().coerceAtLeast(1f)
                    val hPx = size.height.toFloat().coerceAtLeast(1f)
                    val m0 = latestMask
                    val cx = m0.centerX * wPx
                    val cy = m0.centerY * hPx
                    val rad = (m0.rotationDegrees * PI / 180.0)
                    val cosR = cos(rad).toFloat()
                    val sinR = sin(rad).toFloat()

                    val halfWPx = (m0.width * 0.5f * wPx).coerceAtLeast(24f)
                    val halfHPx = (m0.height * 0.5f * hPx).coerceAtLeast(24f)
                    val featherBaseOffset = when (m0.shape) {
                        VideoMaskShape.LINEAR -> 28f + m0.feather * 84f
                        else -> halfHPx + 24f + m0.feather * 72f
                    }
                    val featherHandlePos = Offset(
                        x = cx - sinR * featherBaseOffset,
                        y = cy + cosR * featherBaseOffset
                    )
                    val rightHandlePos = Offset(
                        x = cx + cosR * halfWPx,
                        y = cy + sinR * halfWPx
                    )
                    val bottomHandlePos = Offset(
                        x = cx + sinR * halfHPx,
                        y = cy - cosR * halfHPx
                    )

                    val target = when {
                        hypot((down.position.x - featherHandlePos.x).toDouble(), (down.position.y - featherHandlePos.y).toDouble()) <= handleHitRadiusPx ->
                            MaskHandleTarget.FEATHER
                        m0.shape != VideoMaskShape.LINEAR &&
                            m0.shape != VideoMaskShape.MIRROR &&
                            hypot((down.position.x - rightHandlePos.x).toDouble(), (down.position.y - rightHandlePos.y).toDouble()) <= handleHitRadiusPx ->
                            MaskHandleTarget.RIGHT_EDGE
                        m0.shape != VideoMaskShape.LINEAR &&
                            hypot((down.position.x - bottomHandlePos.x).toDouble(), (down.position.y - bottomHandlePos.y).toDouble()) <= handleHitRadiusPx ->
                            MaskHandleTarget.BOTTOM_EDGE
                        else -> MaskHandleTarget.BODY
                    }

                    var working = m0
                    var lastSnapAngle: Int? = null
                    var mutated = false
                    var lastPos = down.position

                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) break

                        if (pressed.size >= 2) {
                            val pan = event.calculatePan()
                            val zoom = event.calculateZoom()
                            val rot = event.calculateRotation()
                            val rawAngle = normalizeMaskAngle(working.rotationDegrees + rot)
                            val (snappedAngle, hitCardinal) = snapMaskCardinal(rawAngle)
                            if (hitCardinal != null && hitCardinal != lastSnapAngle) {
                                lastSnapAngle = hitCardinal
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                            } else if (hitCardinal == null) {
                                lastSnapAngle = null
                            }
                            working = working.copy(
                                centerX = (working.centerX + pan.x / wPx).coerceIn(0f, 1f),
                                centerY = (working.centerY + pan.y / hPx).coerceIn(0f, 1f),
                                width = (working.width * zoom).coerceIn(0.08f, 1.85f),
                                height = (working.height * zoom).coerceIn(0.08f, 1.85f),
                                rotationDegrees = snappedAngle
                            )
                            activeHintText = "${snappedAngle.roundToInt()}° · ${(working.width * 100f).roundToInt()}%"
                            mutated = true
                            latestOnMaskChange(working, false)
                            event.changes.forEach { it.consume() }
                        } else {
                            val change = pressed.first()
                            val delta = change.position - lastPos
                            lastPos = change.position
                            if (abs(delta.x) > 0.2f || abs(delta.y) > 0.2f) {
                                change.consume()
                                mutated = true
                                val wRad = (working.rotationDegrees * PI / 180.0)
                                val wCos = cos(wRad).toFloat()
                                val wSin = sin(wRad).toFloat()
                                when (target) {
                                    MaskHandleTarget.FEATHER -> {
                                        // Project drag onto mask local +Y normal
                                        val proj = -delta.x * wSin + delta.y * wCos
                                        val nextFeather = (working.feather + proj / 140f).coerceIn(0f, 1f)
                                        working = working.copy(feather = nextFeather)
                                        activeHintText = "Feather ${(nextFeather * 100f).roundToInt()}%"
                                    }
                                    MaskHandleTarget.RIGHT_EDGE -> {
                                        val proj = delta.x * wCos + delta.y * wSin
                                        val nextW = (working.width + (proj * 2f) / wPx).coerceIn(0.08f, 1.85f)
                                        working = working.copy(width = nextW)
                                        activeHintText = "W ${(nextW * 100f).roundToInt()}%"
                                    }
                                    MaskHandleTarget.BOTTOM_EDGE -> {
                                        val proj = delta.x * wSin - delta.y * wCos
                                        val nextH = (working.height + (proj * 2f) / hPx).coerceIn(0.08f, 1.85f)
                                        working = working.copy(height = nextH)
                                        activeHintText = "H ${(nextH * 100f).roundToInt()}%"
                                    }
                                    MaskHandleTarget.BODY -> {
                                        var nextCx = (working.centerX + delta.x / wPx).coerceIn(0f, 1f)
                                        var nextCy = (working.centerY + delta.y / hPx).coerceIn(0f, 1f)
                                        val snapX = abs(nextCx - 0.5f) < 0.018f
                                        val snapY = abs(nextCy - 0.5f) < 0.018f
                                        if (snapX) nextCx = 0.5f
                                        if (snapY) nextCy = 0.5f
                                        if ((snapX && !snappedCenterX) || (snapY && !snappedCenterY)) {
                                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                                        }
                                        snappedCenterX = snapX
                                        snappedCenterY = snapY
                                        working = working.copy(centerX = nextCx, centerY = nextCy)
                                        activeHintText = "Mask ${(nextCx * 100f).roundToInt()}%, ${(nextCy * 100f).roundToInt()}%"
                                    }
                                }
                                latestOnMaskChange(working, false)
                            }
                        }
                    }

                    snappedCenterX = false
                    snappedCenterY = false
                    activeHintText = null
                    if (mutated) {
                        latestOnMaskChange(working, true)
                    }
                }
            }
            .testTag("studio_video_mask_canvas_overlay")
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val cx = mask.centerX * w
            val cy = mask.centerY * h
            val halfW = (mask.width * 0.5f * w).coerceAtLeast(24f)
            val halfH = (mask.height * 0.5f * h).coerceAtLeast(24f)

            // Center magnetic snap hairlines when snapped
            if (snappedCenterX) {
                drawLine(
                    color = primaryColor.copy(alpha = 0.65f),
                    start = Offset(w * 0.5f, 0f),
                    end = Offset(w * 0.5f, h),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = dashEffect
                )
            }
            if (snappedCenterY) {
                drawLine(
                    color = primaryColor.copy(alpha = 0.65f),
                    start = Offset(0f, h * 0.5f),
                    end = Offset(w, h * 0.5f),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = dashEffect
                )
            }

            rotate(degrees = mask.rotationDegrees, pivot = Offset(cx, cy)) {
                val guideStroke = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round)
                val featherStroke = Stroke(width = 1.dp.toPx(), pathEffect = dashEffect)
                val guideColor = Color(0xFFF5C451)

                when (mask.shape) {
                    VideoMaskShape.LINEAR -> {
                        drawLine(
                            color = guideColor,
                            start = Offset(cx - w, cy),
                            end = Offset(cx + w, cy),
                            strokeWidth = 2.dp.toPx()
                        )
                        if (mask.feather > 0.02f) {
                            val fy = mask.feather * 72f
                            drawLine(
                                color = guideColor.copy(alpha = 0.45f),
                                start = Offset(cx - w, cy + fy),
                                end = Offset(cx + w, cy + fy),
                                strokeWidth = 1.dp.toPx(),
                                pathEffect = dashEffect
                            )
                        }
                    }
                    VideoMaskShape.MIRROR -> {
                        drawLine(
                            color = guideColor,
                            start = Offset(cx - w, cy - halfH),
                            end = Offset(cx + w, cy - halfH),
                            strokeWidth = 2.dp.toPx()
                        )
                        drawLine(
                            color = guideColor,
                            start = Offset(cx - w, cy + halfH),
                            end = Offset(cx + w, cy + halfH),
                            strokeWidth = 2.dp.toPx()
                        )
                    }
                    VideoMaskShape.CIRCLE -> {
                        drawOval(
                            color = guideColor,
                            topLeft = Offset(cx - halfW, cy - halfH),
                            size = Size(halfW * 2f, halfH * 2f),
                            style = guideStroke
                        )
                        if (mask.feather > 0.02f) {
                            val pad = mask.feather * 26f
                            drawOval(
                                color = guideColor.copy(alpha = 0.4f),
                                topLeft = Offset(cx - halfW - pad, cy - halfH - pad),
                                size = Size((halfW + pad) * 2f, (halfH + pad) * 2f),
                                style = featherStroke
                            )
                        }
                    }
                    VideoMaskShape.RECTANGLE -> {
                        val cr = (mask.cornerRadius.coerceIn(0f, 0.5f) * min(halfW, halfH) * 2f)
                        drawRoundRect(
                            color = guideColor,
                            topLeft = Offset(cx - halfW, cy - halfH),
                            size = Size(halfW * 2f, halfH * 2f),
                            cornerRadius = CornerRadius(cr, cr),
                            style = guideStroke
                        )
                    }
                    VideoMaskShape.HEART -> {
                        val path = buildHeartGuidePath(cx, cy, halfW, halfH)
                        drawPath(path = path, color = guideColor, style = guideStroke)
                    }
                    VideoMaskShape.STAR -> {
                        val path = buildStarGuidePath(cx, cy, halfW, halfH)
                        drawPath(path = path, color = guideColor, style = guideStroke)
                    }
                    VideoMaskShape.NONE -> Unit
                }

                // Center anchor dot
                drawCircle(color = Color.White, radius = 4.dp.toPx(), center = Offset(cx, cy))
                drawCircle(color = guideColor, radius = 2.2.dp.toPx(), center = Offset(cx, cy))

                // Independent width & height edge resize pills
                if (mask.shape != VideoMaskShape.LINEAR) {
                    if (mask.shape != VideoMaskShape.MIRROR) {
                        drawRoundRect(
                            color = Color.White,
                            topLeft = Offset(cx + halfW - 3.dp.toPx(), cy - 11.dp.toPx()),
                            size = Size(6.dp.toPx(), 22.dp.toPx()),
                            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                        )
                    }
                    drawRoundRect(
                        color = Color.White,
                        topLeft = Offset(cx - 11.dp.toPx(), cy - halfH - 3.dp.toPx()),
                        size = Size(22.dp.toPx(), 6.dp.toPx()),
                        cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                    )
                }

                // Luminous Feather Chevron Handle (drag outward/inward to adjust edge feather softness)
                val featherY = when (mask.shape) {
                    VideoMaskShape.LINEAR -> cy + 28f + mask.feather * 84f
                    else -> cy + halfH + 24f + mask.feather * 72f
                }
                val featherStemStart = if (mask.shape == VideoMaskShape.LINEAR) cy + 6f else cy + halfH + 6f
                drawLine(
                    color = guideColor.copy(alpha = 0.72f),
                    start = Offset(cx, featherStemStart),
                    end = Offset(cx, featherY - 8.dp.toPx()),
                    strokeWidth = 1.4.dp.toPx()
                )
                drawCircle(color = guideColor, radius = 9.dp.toPx(), center = Offset(cx, featherY))
                // Small downward chevron inside feather puck
                val chev = Path().apply {
                    moveTo(cx - 4.dp.toPx(), featherY - 1.5.dp.toPx())
                    lineTo(cx, featherY + 2.5.dp.toPx())
                    lineTo(cx + 4.dp.toPx(), featherY - 1.5.dp.toPx())
                }
                drawPath(path = chev, color = Color(0xFF0A0B0E), style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round))
            }
        }

        // Compact floating micro-pill: Invert + Mask Keyframe Diamond + live hint (bottom when unified top banner is shown)
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .align(if (showTopHud) Alignment.TopCenter else Alignment.BottomCenter)
                .padding(
                    top = if (showTopHud) 8.dp else 0.dp,
                    bottom = if (showTopHud) 0.dp else 10.dp
                )
        ) {
            Surface(
                onClick = {
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                    onMaskChange(mask.copy(inverted = !mask.inverted), true)
                },
                shape = CircleShape,
                color = if (mask.inverted) MaterialTheme.colorScheme.primary else Color(0xDD141821),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                modifier = Modifier
                    .defaultMinSize(minHeight = 30.dp)
                    .testTag("canvas_mask_invert_pill")
            ) {
                Text(
                    text = if (mask.inverted) "Inverted" else "Invert",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (mask.inverted) MaterialTheme.colorScheme.onPrimary else Color.White,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }

            Surface(
                onClick = {
                    KimoHaptics.performConfirm(view, hapticsEnabled)
                    onToggleMaskKeyframe()
                },
                shape = CircleShape,
                color = if (hasMaskKeyframeAtPlayhead) Color(0xFFF5C451) else Color(0xDD141821),
                border = BorderStroke(
                    1.dp,
                    if (hasMaskKeyframeAtPlayhead) Color(0xFFF5C451) else Color.White.copy(alpha = 0.16f)
                ),
                modifier = Modifier
                    .defaultMinSize(minHeight = 30.dp)
                    .testTag("canvas_mask_keyframe_pill")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Icon(
                        imageVector = AppIcons.Sparkle,
                        contentDescription = "Keyframe mask",
                        tint = if (hasMaskKeyframeAtPlayhead) Color(0xFF0A0B0E) else Color(0xFFF5C451),
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = if (hasMaskKeyframeAtPlayhead) "Keyed" else "Key",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (hasMaskKeyframeAtPlayhead) Color(0xFF0A0B0E) else Color.White
                    )
                }
            }

            AnimatedVisibility(visible = activeHintText != null, enter = fadeIn(), exit = fadeOut()) {
                Surface(
                    shape = CircleShape,
                    color = Color(0xEE0A0B0E),
                    border = BorderStroke(1.dp, Color(0xFFF5C451).copy(alpha = 0.55f))
                ) {
                    Text(
                        text = activeHintText.orEmpty(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFF5C451),
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

/**
 * Interactive 4x Chroma Key Crosshair Magnifier Loupe overlay rendered directly on the video canvas.
 * Samples the real pixel color from the active playhead frame as the user glides across the canvas.
 */
@Composable
fun StudioChromaEyedropperLoupeOverlay(
    chromaKey: ChromaKeySpec,
    activeAsset: MediaAsset?,
    sampleFrameUs: Long,
    hapticsEnabled: Boolean,
    onColorSampled: (Long, Boolean) -> Unit,
    onDismissPicker: () -> Unit,
    showTopInstructionPill: Boolean = true,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    val latestOnColorSampled by rememberUpdatedState(onColorSampled)
    val latestOnDismiss by rememberUpdatedState(onDismissPicker)

    var sampledBitmap by remember(activeAsset?.id, sampleFrameUs / 100_000L) {
        mutableStateOf<Bitmap?>(null)
    }
    LaunchedEffect(activeAsset?.id, activeAsset?.localPath, activeAsset?.uri, sampleFrameUs / 100_000L) {
        if (activeAsset != null) {
            sampledBitmap = withContext(Dispatchers.IO) {
                decodeChromaSampleBitmap(context, activeAsset, sampleFrameUs)
            }
        }
    }

    var loupeU by remember { mutableFloatStateOf(0.5f) }
    var loupeV by remember { mutableFloatStateOf(0.5f) }
    var liveColorHex by remember(chromaKey.keyColorHex) { mutableLongStateOf(chromaKey.keyColorHex) }
    var isDraggingLoupe by remember { mutableStateOf(false) }

    fun sampleAt(u: Float, v: Float): Long {
        val bmp = sampledBitmap ?: return liveColorHex
        val px = (u.coerceIn(0f, 1f) * (bmp.width - 1)).roundToInt().coerceIn(0, bmp.width - 1)
        val py = (v.coerceIn(0f, 1f) * (bmp.height - 1)).roundToInt().coerceIn(0, bmp.height - 1)
        // Average a 3x3 pixel patch for clean, noise-free chroma sampling
        var rSum = 0
        var gSum = 0
        var bSum = 0
        var count = 0
        for (dy in -1..1) {
            for (dx in -1..1) {
                val sx = (px + dx).coerceIn(0, bmp.width - 1)
                val sy = (py + dy).coerceIn(0, bmp.height - 1)
                val argb = bmp.getPixel(sx, sy)
                rSum += (argb ushr 16) and 0xFF
                gSum += (argb ushr 8) and 0xFF
                bSum += argb and 0xFF
                count++
            }
        }
        val r = (rSum / count.coerceAtLeast(1)).coerceIn(0, 255)
        val g = (gSum / count.coerceAtLeast(1)).coerceIn(0, 255)
        val b = (bSum / count.coerceAtLeast(1)).coerceIn(0, 255)
        return (0xFFL shl 24) or (r.toLong() shl 16) or (g.toLong() shl 8) or b.toLong()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(sampledBitmap) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val wPx = size.width.toFloat().coerceAtLeast(1f)
                    val hPx = size.height.toFloat().coerceAtLeast(1f)
                    isDraggingLoupe = true
                    loupeU = (down.position.x / wPx).coerceIn(0.02f, 0.98f)
                    loupeV = (down.position.y / hPx).coerceIn(0.02f, 0.98f)
                    liveColorHex = sampleAt(loupeU, loupeV)
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                    latestOnColorSampled(liveColorHex, false)
                    down.consume()

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull() ?: break
                        if (!change.pressed) break
                        change.consume()
                        loupeU = (change.position.x / wPx).coerceIn(0.02f, 0.98f)
                        loupeV = (change.position.y / hPx).coerceIn(0.02f, 0.98f)
                        val sampled = sampleAt(loupeU, loupeV)
                        if (sampled != liveColorHex) {
                            liveColorHex = sampled
                            latestOnColorSampled(sampled, false)
                        }
                    }

                    isDraggingLoupe = false
                    KimoHaptics.performConfirm(view, hapticsEnabled)
                    latestOnColorSampled(liveColorHex, true)
                    latestOnDismiss()
                }
            }
            .testTag("studio_chroma_eyedropper_overlay")
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val x = loupeU * size.width
            val y = loupeV * size.height
            val sampledColor = Color(liveColorHex)
            val loupeRadius = 32.dp.toPx()
            val loupeCenter = Offset(
                x = x.coerceIn(loupeRadius + 8f, (size.width - loupeRadius - 8f).coerceAtLeast(loupeRadius + 8f)),
                y = (y - if (isDraggingLoupe) 58.dp.toPx() else 0f).coerceIn(loupeRadius + 8f, size.height - loupeRadius - 8f)
            )

            // Crosshair at exact sample point
            val crossSize = 10.dp.toPx()
            drawLine(Color.White, Offset(x - crossSize, y), Offset(x + crossSize, y), strokeWidth = 1.6.dp.toPx())
            drawLine(Color.White, Offset(x, y - crossSize), Offset(x, y + crossSize), strokeWidth = 1.6.dp.toPx())

            // Magnified circular loupe ring
            drawCircle(color = Color(0xFF0A0B0E), radius = loupeRadius + 4.dp.toPx(), center = loupeCenter)
            val bmp = sampledBitmap
            if (bmp != null) {
                val imgBmp = bmp.asImageBitmap()
                val patchHalf = (min(bmp.width, bmp.height) / 10).coerceIn(12, 64)
                val srcCx = (loupeU * bmp.width).roundToInt().coerceIn(0, bmp.width - 1)
                val srcCy = (loupeV * bmp.height).roundToInt().coerceIn(0, bmp.height - 1)
                val srcLeft = (srcCx - patchHalf).coerceIn(0, (bmp.width - 2).coerceAtLeast(0))
                val srcTop = (srcCy - patchHalf).coerceIn(0, (bmp.height - 2).coerceAtLeast(0))
                val srcW = (patchHalf * 2).coerceAtMost(bmp.width - srcLeft).coerceAtLeast(1)
                val srcH = (patchHalf * 2).coerceAtMost(bmp.height - srcTop).coerceAtLeast(1)
                val dstSize = (loupeRadius * 1.65f).roundToInt().coerceAtLeast(16)
                drawImage(
                    image = imgBmp,
                    srcOffset = IntOffset(srcLeft, srcTop),
                    srcSize = IntSize(srcW, srcH),
                    dstOffset = IntOffset((loupeCenter.x - dstSize / 2f).roundToInt(), (loupeCenter.y - dstSize / 2f).roundToInt()),
                    dstSize = IntSize(dstSize, dstSize)
                )
            } else {
                drawCircle(color = sampledColor, radius = loupeRadius - 4.dp.toPx(), center = loupeCenter)
            }
            // Live sampled color rim
            drawCircle(
                color = sampledColor,
                radius = loupeRadius,
                center = loupeCenter,
                style = Stroke(width = 6.dp.toPx())
            )
            drawCircle(
                color = Color.White,
                radius = loupeRadius + 3.dp.toPx(),
                center = loupeCenter,
                style = Stroke(width = 1.4.dp.toPx())
            )
            // Center reticle inside loupe
            drawCircle(color = Color.White, radius = 3.dp.toPx(), center = loupeCenter, style = Stroke(width = 1.2.dp.toPx()))
        }

        if (showTopInstructionPill) {
            Surface(
                shape = CircleShape,
                color = Color(0xEE141821),
                border = BorderStroke(1.dp, Color(liveColorHex)),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .background(Color(liveColorHex), CircleShape)
                    )
                    Text(
                        text = String.format("Drag to pick · #%06X", liveColorHex and 0xFFFFFFL),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                }
            }
        } else {
            Surface(
                shape = CircleShape,
                color = Color(0xEE141821),
                border = BorderStroke(1.dp, Color(liveColorHex)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .background(Color(liveColorHex), CircleShape)
                    )
                    Text(
                        text = String.format("#%06X", liveColorHex and 0xFFFFFFL),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                }
            }
        }
    }
}

private fun normalizeMaskAngle(deg: Float): Float {
    var a = deg % 360f
    if (a > 180f) a -= 360f
    if (a < -180f) a += 360f
    return a
}

private fun snapMaskCardinal(deg: Float): Pair<Float, Int?> {
    val cardinals = intArrayOf(0, 45, 90, 135, 180, -180, -135, -90, -45)
    for (c in cardinals) {
        if (abs(deg - c) <= 3.5f) {
            return c.toFloat() to c
        }
    }
    return deg to null
}

private fun buildHeartGuidePath(cx: Float, cy: Float, halfW: Float, halfH: Float): Path {
    return Path().apply {
        val steps = 48
        for (i in 0..steps) {
            val t = (i.toFloat() / steps) * 2.0 * PI
            val hx = (16.0 * sin(t) * sin(t) * sin(t)) / 18.0
            val hy = -(13.0 * cos(t) - 5.0 * cos(2.0 * t) - 2.0 * cos(3.0 * t) - cos(4.0 * t)) / 18.0
            val px = cx + (hx * halfW).toFloat()
            val py = cy + (hy * halfH).toFloat()
            if (i == 0) moveTo(px, py) else lineTo(px, py)
        }
        close()
    }
}

private fun buildStarGuidePath(cx: Float, cy: Float, halfW: Float, halfH: Float): Path {
    return Path().apply {
        val points = 10
        for (i in 0 until points) {
            val angle = -PI / 2.0 + i * (PI / 5.0)
            val r = if (i % 2 == 0) 1.0 else 0.42
            val px = cx + (cos(angle) * r * halfW).toFloat()
            val py = cy + (sin(angle) * r * halfH).toFloat()
            if (i == 0) moveTo(px, py) else lineTo(px, py)
        }
        close()
    }
}

private fun decodeChromaSampleBitmap(
    context: Context,
    asset: MediaAsset,
    frameUs: Long
): Bitmap? = runCatching {
    val localFile = asset.localPath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
    if (asset.mediaType == MediaType.IMAGE) {
        val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
        if (localFile != null) {
            BitmapFactory.decodeFile(localFile.absolutePath, opts)
        } else {
            context.contentResolver.openInputStream(Uri.parse(asset.uri))?.use {
                BitmapFactory.decodeStream(it, null, opts)
            }
        }
    } else {
        val retriever = MediaMetadataRetriever()
        try {
            if (localFile != null) {
                retriever.setDataSource(localFile.absolutePath)
            } else {
                retriever.setDataSource(context, Uri.parse(asset.uri))
            }
            retriever.getFrameAtTime(frameUs.coerceAtLeast(0L), MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.getFrameAtTime(0L)
        } finally {
            runCatching { retriever.release() }
        }
    }
}.getOrNull()
