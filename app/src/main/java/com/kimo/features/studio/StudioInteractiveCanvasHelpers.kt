package com.kimo.features.studio

import android.graphics.Bitmap
import android.graphics.ColorMatrix as AndroidColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.Shader
import android.net.Uri
import android.os.Build
import androidx.annotation.OptIn
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import com.kimo.design.components.LocalStudioBorderless
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.launch
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.foundation.clickable
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import coil.compose.AsyncImage
import com.kimo.core.model.EditorClip
import com.kimo.core.model.EditorProject
import com.kimo.core.model.MediaAsset
import com.kimo.core.model.MediaType
import com.kimo.core.model.SubtitleCue
import com.kimo.core.model.TrackType
import com.kimo.core.model.TransformSpec
import com.kimo.core.motion.MotionCurveEvaluator
import com.kimo.core.subtitles.SubtitleStyleEngine
import com.kimo.core.subtitles.SubtitleVerticalPlacement
import com.kimo.core.timeline.TimelineEngine
import com.kimo.core.translation.SubtitleDisplayMode
import com.kimo.design.tokens.KimoDesign
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoSpacing
import androidx.compose.ui.zIndex
import java.io.File
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin


// Extracted pure geometry, hit-testing, video decoding & canvas overlay helpers from StudioInteractiveCanvas.kt

internal fun resolveOverlayVisualModel(
    asset: MediaAsset?,
    clip: EditorClip,
    playheadUs: Long,
    thumbnailsByAssetId: Map<String, List<String>>
): Any? {
    val thumbList = thumbnailsByAssetId[clip.assetId].orEmpty()
    val validThumbs = thumbList.map(::File).filter { it.exists() && it.length() > 0L }
    if (asset?.mediaType == MediaType.VIDEO) {
        if (validThumbs.isEmpty()) return null
        val clipDur = TimelineEngine.clipDurationUs(clip).coerceAtLeast(1L)
        val progress = ((playheadUs - clip.timelineStartUs).toFloat() / clipDur.toFloat()).coerceIn(0f, 0.999f)
        val frameIdx = (progress * validThumbs.size).toInt().coerceIn(0, validThumbs.lastIndex)
        return validThumbs[frameIdx]
    }
    return asset?.localPath?.let(::File)?.takeIf { it.exists() && it.length() > 0L }
        ?: validThumbs.firstOrNull()
        ?: asset?.uri?.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
}

internal fun computeFittedVideoBoxModifier(
    maxWidth: androidx.compose.ui.unit.Dp,
    maxHeight: androidx.compose.ui.unit.Dp,
    aspectRatio: Float?
): Modifier {
    if (aspectRatio == null || aspectRatio <= 0.05f || maxWidth <= 0.dp || maxHeight <= 0.dp) {
        return Modifier.fillMaxSize()
    }
    val boxRatio = maxWidth.value / maxHeight.value.coerceAtLeast(1f)
    return if (aspectRatio >= boxRatio) {
        Modifier
            .width(maxWidth)
            .height((maxWidth / aspectRatio).coerceAtMost(maxHeight))
    } else {
        Modifier
            .height(maxHeight)
            .width((maxHeight * aspectRatio).coerceAtMost(maxWidth))
    }
}

internal fun isSameCanvasTarget(
    a: CanvasInteractiveTarget,
    b: CanvasInteractiveTarget
): Boolean = when {
    a is CanvasInteractiveTarget.SubtitleTarget && b is CanvasInteractiveTarget.SubtitleTarget -> true
    a is CanvasInteractiveTarget.DepthTitleTarget && b is CanvasInteractiveTarget.DepthTitleTarget -> true
    a is CanvasInteractiveTarget.VisualElementTarget && b is CanvasInteractiveTarget.VisualElementTarget ->
        a.element.id == b.element.id
    a is CanvasInteractiveTarget.TextTarget && b is CanvasInteractiveTarget.TextTarget ->
        a.layer.clip.id == b.layer.clip.id
    a is CanvasInteractiveTarget.OverlayTarget && b is CanvasInteractiveTarget.OverlayTarget ->
        a.layer.clip.id == b.layer.clip.id
    a is CanvasInteractiveTarget.BaseVideoTarget && b is CanvasInteractiveTarget.BaseVideoTarget ->
        a.layer.clip.id == b.layer.clip.id
    else -> false
}

internal fun hitTestAllCanvasTargets(
    pointPx: Offset,
    canvasWidthPx: Float,
    canvasHeightPx: Float,
    layersTopToBottom: List<Pair<CanvasLayerClip, TransformSpec>>,
    hasActiveSubtitle: Boolean,
    subtitleStyle: com.kimo.core.model.SubtitleStyleSpec,
    subtitleTrackId: String?,
    subtitleClipId: String?,
    hasActiveDepthTitle: Boolean,
    depthSpec: com.kimo.core.model.DepthTypographySpec,
    visualElementsTopToBottom: List<Pair<com.kimo.core.visualelements.VisualElement, com.kimo.core.visualelements.AnimatedVisualTransform>> = emptyList(),
    measuredSizesPx: Map<String, IntSize> = emptyMap(),
    extraHitPadPx: Float = 0f
): List<CanvasInteractiveTarget> {
    if (canvasWidthPx <= 1f || canvasHeightPx <= 1f) return emptyList()
    val hits = mutableListOf<CanvasInteractiveTarget>()

    // 1. Topmost: Caption / Subtitle overlay (zIndex 160)
    if (hasActiveSubtitle) {
        val subCx = subtitleStyle.horizontalPosition.coerceIn(0.05f, 0.95f) * canvasWidthPx
        val subCy = subtitleStyle.verticalPosition.coerceIn(0.05f, 0.95f) * canvasHeightPx
        val dx = pointPx.x - subCx
        val dy = pointPx.y - subCy
        val rad = Math.toRadians(-subtitleStyle.rotationDegrees.toDouble())
        val cosR = cos(rad).toFloat()
        val sinR = sin(rad).toFloat()
        val localX = dx * cosR - dy * sinR
        val localY = dx * sinR + dy * cosR
        val measured = measuredSizesPx["__SUBTITLE__"]
        val halfW: Float
        val halfH: Float
        if (measured != null && measured.width > 0 && measured.height > 0) {
            halfW = (measured.width * 0.5f).coerceAtLeast(36f) + extraHitPadPx
            halfH = (measured.height * 0.5f).coerceAtLeast(28f) + extraHitPadPx
        } else {
            val fontScale = (subtitleStyle.fontSizeSp / 16f).coerceIn(0.75f, 2.0f)
            halfW = (canvasWidthPx * 0.44f).coerceAtLeast(72f) + extraHitPadPx
            halfH = (canvasHeightPx * 0.085f * fontScale).coerceAtLeast(48f) + extraHitPadPx
        }
        if (abs(localX) <= halfW && abs(localY) <= halfH) {
            hits.add(CanvasInteractiveTarget.SubtitleTarget(subtitleTrackId, subtitleClipId))
        }
    }

    // 2, 3 & 4. Text overlays (z=100+), Doodle layers (z=92+), Stickers/Graphics (z=50+), Overlays/Photos (z=10+)
    val foregroundClips = layersTopToBottom.filter { it.first.trackType != TrackType.VIDEO }
    for (hitClip in hitTestAllVisualLayers(
        pointPx = pointPx,
        canvasWidthPx = canvasWidthPx,
        canvasHeightPx = canvasHeightPx,
        layersTopToBottom = foregroundClips,
        measuredSizesPx = measuredSizesPx,
        extraHitPadPx = extraHitPadPx
    )) {
        hits.add(
            when (hitClip.trackType) {
                TrackType.TEXT -> CanvasInteractiveTarget.TextTarget(hitClip)
                else -> CanvasInteractiveTarget.OverlayTarget(hitClip)
            }
        )
    }

    // 5. Visual Elements: B-Roll, Props, Cards & Stickers (zIndex 5)
    for ((element, anim) in visualElementsTopToBottom) {
        if (element.type == com.kimo.core.visualelements.VisualElementType.PARTICLE ||
            element.type == com.kimo.core.visualelements.VisualElementType.FRAME
        ) {
            continue
        }
        val elCx = (element.x + anim.translationXNorm) * canvasWidthPx
        val elCy = (element.y + anim.translationYNorm) * canvasHeightPx
        val dx = pointPx.x - elCx
        val dy = pointPx.y - elCy
        val rad = Math.toRadians(-anim.rotationDeg.toDouble())
        val cosR = cos(rad).toFloat()
        val sinR = sin(rad).toFloat()
        val localX = dx * cosR - dy * sinR
        val localY = dx * sinR + dy * cosR
        val scale = abs(anim.scale).coerceAtLeast(0.25f)
        val halfW = (element.width.coerceIn(0.08f, 1.0f) * canvasWidthPx * 0.5f * scale).coerceAtLeast(36f) + extraHitPadPx
        val halfH = (element.height.coerceIn(0.04f, 1.0f) * canvasHeightPx * 0.5f * scale).coerceAtLeast(36f) + extraHitPadPx
        if (abs(localX) <= halfW && abs(localY) <= halfH) {
            hits.add(CanvasInteractiveTarget.VisualElementTarget(element))
        }
    }

    // 6. Behind-Subject Depth Title (zIndex 2, sits above background video, below foreground layers)
    if (hasActiveDepthTitle && depthSpec.enabled && depthSpec.headline.isNotBlank()) {
        val depthCx = depthSpec.horizontalBias.coerceIn(0.05f, 0.95f) * canvasWidthPx
        val depthCy = depthSpec.verticalBias.coerceIn(0.05f, 0.95f) * canvasHeightPx
        val dx = pointPx.x - depthCx
        val dy = pointPx.y - depthCy
        val rad = Math.toRadians(-depthSpec.rotationDegrees.toDouble())
        val cosR = cos(rad).toFloat()
        val sinR = sin(rad).toFloat()
        val localX = dx * cosR - dy * sinR
        val localY = dx * sinR + dy * cosR
        val measured = measuredSizesPx["__DEPTH_TITLE__"]
        val halfW: Float
        val halfH: Float
        if (measured != null && measured.width > 0 && measured.height > 0) {
            halfW = (measured.width * 0.5f).coerceAtLeast(48f) + extraHitPadPx
            halfH = (measured.height * 0.5f).coerceAtLeast(36f) + extraHitPadPx
        } else {
            val scale = depthSpec.scaleFactor.coerceIn(0.55f, 1.85f)
            halfW = (canvasWidthPx * 0.44f * scale).coerceIn(72f, (canvasWidthPx * 0.48f).coerceAtLeast(72f)) + extraHitPadPx
            halfH = (canvasHeightPx * 0.13f * scale).coerceAtLeast(52f) + extraHitPadPx
        }
        if (abs(localX) <= halfW && abs(localY) <= halfH) {
            hits.add(CanvasInteractiveTarget.DepthTitleTarget)
        }
    }

    // 7. Bottommost: Background Video layer (zIndex 1)
    val baseVideo = layersTopToBottom.firstOrNull { it.first.trackType == TrackType.VIDEO }?.first
    baseVideo?.let { hits.add(CanvasInteractiveTarget.BaseVideoTarget(it)) }
    return hits
}

internal fun hitTestCanvasTarget(
    pointPx: Offset,
    canvasWidthPx: Float,
    canvasHeightPx: Float,
    layersTopToBottom: List<Pair<CanvasLayerClip, TransformSpec>>,
    hasActiveSubtitle: Boolean,
    subtitleStyle: com.kimo.core.model.SubtitleStyleSpec,
    subtitleTrackId: String?,
    subtitleClipId: String?,
    hasActiveDepthTitle: Boolean,
    depthSpec: com.kimo.core.model.DepthTypographySpec,
    visualElementsTopToBottom: List<Pair<com.kimo.core.visualelements.VisualElement, com.kimo.core.visualelements.AnimatedVisualTransform>> = emptyList(),
    measuredSizesPx: Map<String, IntSize> = emptyMap(),
    extraHitPadPx: Float = 0f
): CanvasInteractiveTarget? = hitTestAllCanvasTargets(
    pointPx = pointPx,
    canvasWidthPx = canvasWidthPx,
    canvasHeightPx = canvasHeightPx,
    layersTopToBottom = layersTopToBottom,
    hasActiveSubtitle = hasActiveSubtitle,
    subtitleStyle = subtitleStyle,
    subtitleTrackId = subtitleTrackId,
    subtitleClipId = subtitleClipId,
    hasActiveDepthTitle = hasActiveDepthTitle,
    depthSpec = depthSpec,
    visualElementsTopToBottom = visualElementsTopToBottom,
    measuredSizesPx = measuredSizesPx,
    extraHitPadPx = extraHitPadPx
).firstOrNull()

internal fun hitTestAllVisualLayers(
    pointPx: Offset,
    canvasWidthPx: Float,
    canvasHeightPx: Float,
    layersTopToBottom: List<Pair<CanvasLayerClip, TransformSpec>>,
    measuredSizesPx: Map<String, IntSize> = emptyMap(),
    extraHitPadPx: Float = 0f
): List<CanvasLayerClip> {
    if (canvasWidthPx <= 1f || canvasHeightPx <= 1f) return emptyList()
    val cx = canvasWidthPx * 0.5f
    val cy = canvasHeightPx * 0.5f
    val hits = mutableListOf<CanvasLayerClip>()

    for ((layer, transform) in layersTopToBottom) {
        if (layer.trackType == TrackType.VIDEO) {
            hits.add(layer)
            continue
        }
        val doodleSpec = layer.clip.doodleSpec
        if (doodleSpec != null && doodleSpec.strokes.isNotEmpty()) {
            var minX = Float.POSITIVE_INFINITY
            var maxX = Float.NEGATIVE_INFINITY
            var minY = Float.POSITIVE_INFINITY
            var maxY = Float.NEGATIVE_INFINITY
            for (stroke in doodleSpec.strokes) {
                for (pt in stroke.points) {
                    if (pt.x < minX) minX = pt.x
                    if (pt.x > maxX) maxX = pt.x
                    if (pt.y < minY) minY = pt.y
                    if (pt.y > maxY) maxY = pt.y
                }
            }
            if (minX.isFinite() && maxX.isFinite() && minY.isFinite() && maxY.isFinite()) {
                // Invert Doodle graphicsLayer transform around canvas anchor (matches Compose rendering 1:1)
                val anchorPxX = canvasWidthPx * transform.anchorX
                val anchorPxY = canvasHeightPx * transform.anchorY
                val unshiftedX = pointPx.x - transform.translateX * canvasWidthPx - anchorPxX
                val unshiftedY = pointPx.y - transform.translateY * canvasHeightPx - anchorPxY
                val rad = Math.toRadians(-transform.rotationDegrees.toDouble())
                val cosR = cos(rad).toFloat()
                val sinR = sin(rad).toFloat()
                val unrotX = unshiftedX * cosR - unshiftedY * sinR
                val unrotY = unshiftedX * sinR + unshiftedY * cosR
                val sx = (transform.scaleX * if (transform.flipHorizontal) -1f else 1f)
                    .let { if (abs(it) < 0.1f) if (it < 0f) -0.1f else 0.1f else it }
                val sy = (transform.scaleY * if (transform.flipVertical) -1f else 1f)
                    .let { if (abs(it) < 0.1f) if (it < 0f) -0.1f else 0.1f else it }
                val localNormX = (unrotX / sx + anchorPxX) / canvasWidthPx
                val localNormY = (unrotY / sy + anchorPxY) / canvasHeightPx
                val padX = (0.045f + extraHitPadPx / canvasWidthPx)
                val padY = (0.045f + extraHitPadPx / canvasHeightPx)
                if (localNormX in (minX - padX)..(maxX + padX) &&
                    localNormY in (minY - padY)..(maxY + padY)
                ) {
                    hits.add(layer)
                }
                continue
            }
        }
        val layerCenterX = cx + transform.translateX * canvasWidthPx
        val layerCenterY = cy + transform.translateY * canvasHeightPx
        val dx = pointPx.x - layerCenterX
        val dy = pointPx.y - layerCenterY

        // Invert rotation into layer's local unrotated coordinates
        val rad = Math.toRadians(-transform.rotationDegrees.toDouble())
        val cosR = cos(rad).toFloat()
        val sinR = sin(rad).toFloat()
        val localX = dx * cosR - dy * sinR
        val localY = dx * sinR + dy * cosR

        val measured = measuredSizesPx[layer.clip.id]
        val halfW: Float
        val halfH: Float
        val minHalfW = if (layer.trackType == TrackType.TEXT) 48f else 36f
        val minHalfH = if (layer.trackType == TrackType.TEXT) 36f else 32f
        if (measured != null && measured.width > 0 && measured.height > 0) {
            halfW = (measured.width * 0.5f * abs(transform.scaleX).coerceAtLeast(0.20f))
                .coerceAtLeast(minHalfW) + extraHitPadPx
            halfH = (measured.height * 0.5f * abs(transform.scaleY).coerceAtLeast(0.20f))
                .coerceAtLeast(minHalfH) + extraHitPadPx
        } else {
            val (baseFracW, baseFracH) = when (layer.trackType) {
                TrackType.TEXT -> 0.80f to 0.20f
                TrackType.STICKER -> 0.48f to 0.36f
                TrackType.GRAPHIC, TrackType.OVERLAY, TrackType.IMAGE -> 0.74f to 0.54f
                else -> 0.68f to 0.48f
            }
            halfW = (canvasWidthPx * baseFracW * 0.5f * abs(transform.scaleX).coerceAtLeast(0.25f))
                .coerceAtLeast(minHalfW) + extraHitPadPx
            halfH = (canvasHeightPx * baseFracH * 0.5f * abs(transform.scaleY).coerceAtLeast(0.25f))
                .coerceAtLeast(minHalfH) + extraHitPadPx
        }

        if (abs(localX) <= halfW && abs(localY) <= halfH) {
            hits.add(layer)
        }
    }
    return hits
}

internal fun hitTestVisualLayer(
    pointPx: Offset,
    canvasWidthPx: Float,
    canvasHeightPx: Float,
    layersTopToBottom: List<Pair<CanvasLayerClip, TransformSpec>>,
    measuredSizesPx: Map<String, IntSize> = emptyMap(),
    extraHitPadPx: Float = 0f
): CanvasLayerClip? = hitTestAllVisualLayers(
    pointPx = pointPx,
    canvasWidthPx = canvasWidthPx,
    canvasHeightPx = canvasHeightPx,
    layersTopToBottom = layersTopToBottom,
    measuredSizesPx = measuredSizesPx,
    extraHitPadPx = extraHitPadPx
).firstOrNull()

internal fun normalizeAngleDegrees(degrees: Float): Float {
    var d = degrees % 360f
    if (d > 180f) d -= 360f
    if (d < -180f) d += 360f
    return d
}

internal fun snapAngleToCardinal(degrees: Float, thresholdDeg: Float = 3.5f): Pair<Float, Int?> {
    val norm = normalizeAngleDegrees(degrees)
    val cardinals = intArrayOf(0, 90, -90, 180, -180)
    for (c in cardinals) {
        if (abs(norm - c.toFloat()) <= thresholdDeg) {
            val snapped = if (c == -180) 180 else c
            return snapped.toFloat() to snapped
        }
    }
    return norm to null
}

internal data class SmartSnapResult(
    val offsetX: Float,
    val offsetY: Float,
    val guideX: Float?,
    val guideY: Float?
)

/**
 * Resolves crisp magnetic snap targets in canvas-centered normalized offset space (`-0.5..+0.5`):
 * center (`0f`), rule-of-thirds (`±1/6`), optional safe-zone margins, and other visible layer centers.
 */
internal fun computeSmartSnap(
    rawOffsetX: Float,
    rawOffsetY: Float,
    includeSafeZone: Boolean = false,
    otherLayerCentersX: List<Float> = emptyList(),
    otherLayerCentersY: List<Float> = emptyList(),
    centerThreshold: Float = 0.015f,
    secondaryThreshold: Float = 0.011f
): SmartSnapResult {
    fun snapAxis(
        raw: Float,
        safeTargets: FloatArray,
        otherTargets: List<Float>
    ): Pair<Float, Float?> {
        if (abs(raw) <= centerThreshold) return 0f to 0f

        var bestTarget: Float? = null
        var bestDist = secondaryThreshold

        val thirds = floatArrayOf(-1f / 6f, 1f / 6f)
        for (t in thirds) {
            val d = abs(raw - t)
            if (d <= bestDist) {
                bestDist = d
                bestTarget = t
            }
        }
        if (includeSafeZone) {
            for (t in safeTargets) {
                val d = abs(raw - t)
                if (d <= bestDist) {
                    bestDist = d
                    bestTarget = t
                }
            }
        }
        for (t in otherTargets) {
            val d = abs(raw - t)
            if (d <= bestDist) {
                bestDist = d
                bestTarget = t
            }
        }
        return if (bestTarget != null) bestTarget to bestTarget else raw to null
    }

    val (sx, gx) = snapAxis(
        raw = rawOffsetX,
        safeTargets = floatArrayOf(-0.40f, 0.40f),
        otherTargets = otherLayerCentersX
    )
    val (sy, gy) = snapAxis(
        raw = rawOffsetY,
        safeTargets = floatArrayOf(-0.35f, 0.30f),
        otherTargets = otherLayerCentersY
    )
    return SmartSnapResult(offsetX = sx, offsetY = sy, guideX = gx, guideY = gy)
}

/**
 * Prevents accidental black bars when panning unrotated base video by locking offset at 0
 * when at Fit (<= 1.01x) and clamping pan strictly to the zoomed overflow region when > 1.01x.
 */
internal fun clampBaseVideoPan(
    translateX: Float,
    translateY: Float,
    scaleX: Float,
    scaleY: Float,
    rotationDegrees: Float
): Pair<Float, Float> {
    if (abs(normalizeAngleDegrees(rotationDegrees)) >= 0.5f) {
        return translateX.coerceIn(-1.0f, 1.0f) to translateY.coerceIn(-1.0f, 1.0f)
    }
    val maxPanX = if (scaleX <= 1.01f) 0f else ((scaleX - 1f) * 0.5f).coerceAtLeast(0f)
    val maxPanY = if (scaleY <= 1.01f) 0f else ((scaleY - 1f) * 0.5f).coerceAtLeast(0f)
    return translateX.coerceIn(-maxPanX, maxPanX) to translateY.coerceIn(-maxPanY, maxPanY)
}

internal fun decodeScaledVideoFrame(
    context: android.content.Context,
    asset: MediaAsset,
    frameUs: Long,
    maxEdgePx: Int
): android.graphics.Bitmap? = runCatching {
    val retriever = android.media.MediaMetadataRetriever()
    try {
        val localFile = asset.localPath?.let(::File)?.takeIf { it.exists() && it.length() > 0L }
        if (localFile != null) {
            retriever.setDataSource(localFile.absolutePath)
        } else {
            val uri = asset.uri.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
                ?: return@runCatching null
            retriever.setDataSource(context, uri)
        }
        val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            retriever.getScaledFrameAtTime(
                frameUs,
                android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                maxEdgePx,
                maxEdgePx
            ) ?: retriever.getScaledFrameAtTime(
                0L,
                android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                maxEdgePx,
                maxEdgePx
            )
        } else {
            retriever.getFrameAtTime(frameUs, android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.getFrameAtTime(0L)
        }
        if (raw != null && (raw.width > maxEdgePx || raw.height > maxEdgePx)) {
            val scale = maxEdgePx.toFloat() / maxOf(raw.width, raw.height).toFloat()
            val scaledW = (raw.width * scale).roundToInt().coerceAtLeast(1)
            val scaledH = (raw.height * scale).roundToInt().coerceAtLeast(1)
            val resized = android.graphics.Bitmap.createScaledBitmap(raw, scaledW, scaledH, true)
            if (resized != raw) raw.recycle()
            resized
        } else {
            raw
        }
    } finally {
        runCatching { retriever.release() }
    }
}.getOrNull()

internal data class CanvasVisualLook(
    val composeColorFilter: ColorFilter? = null,
    val renderEffect: RenderEffect? = null,
    val blurDp: Float = 0f,
    val vignetteAlpha: Float = 0f,
    val fallbackOverlayColor: Color? = null
)

/**
 * Combines ALL enabled visual effects and ColorGradeSpec on a clip into a single stacked
 * ColorMatrix + Blur and constructs an API 31+ RenderEffect so live TextureView video playback,
 * images, and stacked overlays render real-time color grading and blur identically to export.
 */
internal fun buildCanvasVisualLook(
    effects: List<com.kimo.core.model.EffectSpec>,
    colorGrade: com.kimo.core.model.ColorGradeSpec? = null,
    extraBlurRadius: Float,
    restylePresetId: String? = null,
    restyleIntensity: Float = 0.85f,
    cutout: com.kimo.core.model.ClipCutoutSpec? = null
): CanvasVisualLook = runCatching {
    val cached = com.kimo.core.rendering.HardwarePreviewBuffer.getOrBuildVisualLook(
        effects = effects,
        colorGrade = colorGrade,
        extraBlurRadius = extraBlurRadius,
        restylePresetId = restylePresetId,
        restyleIntensity = restyleIntensity,
        cutout = cutout
    )
    CanvasVisualLook(
        composeColorFilter = cached.composeColorFilter,
        renderEffect = cached.renderEffect,
        blurDp = cached.blurDp,
        vignetteAlpha = cached.vignetteAlpha,
        fallbackOverlayColor = cached.fallbackOverlayColor
    )
}.getOrElse { CanvasVisualLook() }

/**
 * Chains Android 13+ AGSL 8-Band Selective HSL + Chroma Key + Parametric Video Masking on top
 * of any existing color/blur RenderEffect so live TextureView & image playback mirrors export 1:1.
 */
internal fun chainLiveCompositingRenderEffect(
    baseEffect: RenderEffect?,
    chromaKey: com.kimo.core.model.ChromaKeySpec,
    mask: com.kimo.core.model.VideoMaskSpec,
    widthPx: Float,
    heightPx: Float,
    colorGrade: com.kimo.core.model.ColorGradeSpec? = null,
    privacyBlurRegions: List<com.kimo.core.model.PrivacyBlurRegion> = emptyList()
): RenderEffect? = runCatching {
    val hasHsl = colorGrade != null && com.kimo.core.color.HslSecondaryShaderEngine.hasActiveHslBands(colorGrade)
    val hasOptical = colorGrade != null && com.kimo.core.color.LensAndDeflickerShaderEngine.hasActiveOpticalCleanup(colorGrade)
    val hasFilm = colorGrade != null && com.kimo.core.color.FilmFinishShaderEngine.hasActiveFilmFinish(colorGrade)
    val hasPrivacyBlur = privacyBlurRegions.any { it.enabled }
    if (!hasHsl && !hasOptical && !hasFilm && !chromaKey.enabled && !mask.isActive && !hasPrivacyBlur) return@runCatching baseEffect
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return@runCatching baseEffect

    var currentAndroid: AndroidRenderEffect? = baseEffect?.asAndroidRenderEffect()
    if (hasPrivacyBlur) {
        val privAgsl = com.kimo.core.rendering.PrivacyBlurShaderEngine.buildLivePrivacyBlurRenderEffect(
            regions = privacyBlurRegions,
            surfaceWidthPx = widthPx,
            surfaceHeightPx = heightPx
        )
        if (privAgsl != null) {
            currentAndroid = if (currentAndroid != null) {
                runCatching { AndroidRenderEffect.createChainEffect(privAgsl, currentAndroid) }.getOrDefault(privAgsl)
            } else {
                privAgsl
            }
        }
    }
    if (hasHsl) {
        val hslAgsl = com.kimo.core.color.HslSecondaryShaderEngine.buildLiveHslRenderEffect(colorGrade)
        if (hslAgsl != null) {
            currentAndroid = if (currentAndroid != null) {
                runCatching { AndroidRenderEffect.createChainEffect(hslAgsl, currentAndroid) }.getOrDefault(hslAgsl)
            } else {
                hslAgsl
            }
        }
    }
    if (hasOptical) {
        val opticalAgsl = com.kimo.core.color.LensAndDeflickerShaderEngine.buildLiveLensAndDeflickerRenderEffect(
            grade = colorGrade,
            surfaceWidthPx = widthPx,
            surfaceHeightPx = heightPx
        )
        if (opticalAgsl != null) {
            currentAndroid = if (currentAndroid != null) {
                runCatching { AndroidRenderEffect.createChainEffect(opticalAgsl, currentAndroid) }.getOrDefault(opticalAgsl)
            } else {
                opticalAgsl
            }
        }
    }
    if (hasFilm) {
        val filmAgsl = com.kimo.core.color.FilmFinishShaderEngine.buildLiveFilmFinishRenderEffect(
            grade = colorGrade,
            surfaceWidthPx = widthPx,
            surfaceHeightPx = heightPx
        )
        if (filmAgsl != null) {
            currentAndroid = if (currentAndroid != null) {
                runCatching { AndroidRenderEffect.createChainEffect(filmAgsl, currentAndroid) }.getOrDefault(filmAgsl)
            } else {
                filmAgsl
            }
        }
    }
    if (chromaKey.enabled || mask.isActive) {
        val agsl = com.kimo.core.rendering.StudioCompositingEngine.buildLiveCompositingRenderEffect(
            chromaKey = chromaKey,
            mask = mask,
            surfaceWidthPx = widthPx,
            surfaceHeightPx = heightPx
        )
        if (agsl != null) {
            currentAndroid = if (currentAndroid != null) {
                runCatching { AndroidRenderEffect.createChainEffect(agsl, currentAndroid) }.getOrDefault(agsl)
            } else {
                agsl
            }
        }
    }
    currentAndroid?.asComposeRenderEffect() ?: baseEffect
}.getOrElse { baseEffect }

@Composable
internal fun StudioCanvasBackgroundBackdropLayer(
    background: com.kimo.core.model.CanvasBackgroundSpec,
    frameModel: Any?,
    modifier: Modifier = Modifier
) {
    when (background.mode) {
        com.kimo.core.model.CanvasBackgroundMode.BLACK -> Unit
        com.kimo.core.model.CanvasBackgroundMode.SOLID -> {
            Box(modifier = modifier.background(Color(background.primaryColorHex)))
        }
        com.kimo.core.model.CanvasBackgroundMode.GRADIENT -> {
            androidx.compose.foundation.Canvas(modifier = modifier) {
                val rad = Math.toRadians(background.gradientAngleDeg.toDouble())
                val dx = cos(rad).toFloat() * size.width * 0.5f
                val dy = sin(rad).toFloat() * size.height * 0.5f
                val cx = size.width * 0.5f
                val cy = size.height * 0.5f
                drawRect(
                    brush = androidx.compose.ui.graphics.Brush.linearGradient(
                        colors = listOf(Color(background.primaryColorHex), Color(background.secondaryColorHex)),
                        start = Offset(cx - dx, cy - dy),
                        end = Offset(cx + dx, cy + dy)
                    )
                )
            }
        }
        com.kimo.core.model.CanvasBackgroundMode.BLUR_LIGHT,
        com.kimo.core.model.CanvasBackgroundMode.BLUR_MEDIUM,
        com.kimo.core.model.CanvasBackgroundMode.BLUR_STRONG -> {
            val blurRadiusDp = when (background.mode) {
                com.kimo.core.model.CanvasBackgroundMode.BLUR_LIGHT -> 10.dp
                com.kimo.core.model.CanvasBackgroundMode.BLUR_MEDIUM -> 18.dp
                else -> 28.dp
            }
            Box(modifier = modifier.background(Color(0xFF0A0C12))) {
                if (frameModel != null) {
                    StudioPreviewModelImage(
                        model = frameModel,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = 1.24f
                                scaleY = 1.24f
                            }
                            .blur(blurRadiusDp)
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0x38000000))
                )
            }
        }
    }
}

@Composable
internal fun StudioHslCanvasTouchDragOverlay(
    colorGrade: com.kimo.core.model.ColorGradeSpec,
    activeAsset: MediaAsset?,
    sampleFrameUs: Long,
    selectedBand: com.kimo.core.model.HslColorBand,
    hapticsEnabled: Boolean,
    onSelectBand: (com.kimo.core.model.HslColorBand) -> Unit,
    onUpdateBand: (com.kimo.core.model.HslColorBand, com.kimo.core.model.HslBandAdjustment, Boolean) -> Unit,
    onDismiss: () -> Unit,
    showTopHud: Boolean = true,
    modifier: Modifier = Modifier
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val view = LocalView.current
    var frameBitmap by remember(activeAsset?.id, sampleFrameUs / 150_000L) {
        mutableStateOf<android.graphics.Bitmap?>(null)
    }
    LaunchedEffect(activeAsset?.id, activeAsset?.localPath, sampleFrameUs / 150_000L) {
        val asset = activeAsset ?: return@LaunchedEffect
        frameBitmap = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            if (asset.mediaType == MediaType.IMAGE) {
                asset.localPath?.let { path ->
                    val opts = android.graphics.BitmapFactory.Options().apply {
                        inSampleSize = 4
                        inPreferredConfig = android.graphics.Bitmap.Config.ARGB_8888
                    }
                    android.graphics.BitmapFactory.decodeFile(path, opts)
                }
            } else {
                decodeScaledVideoFrame(context, asset, sampleFrameUs, maxEdgePx = 240)
            }
        }
    }

    var activeBand by remember { mutableStateOf(selectedBand) }
    var isDragging by remember { mutableStateOf(false) }
    var touchPoint by remember { mutableStateOf<Offset?>(null) }
    var liveAdj by remember(activeBand, colorGrade.hslBands) {
        mutableStateOf(colorGrade.hslBands[activeBand] ?: com.kimo.core.model.HslBandAdjustment())
    }
    val latestGrade by rememberUpdatedState(colorGrade)
    val latestBitmap by rememberUpdatedState(frameBitmap)

    Box(
        modifier = modifier
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val w = size.width.toFloat().coerceAtLeast(1f)
                    val h = size.height.toFloat().coerceAtLeast(1f)
                    val nx = (down.position.x / w).coerceIn(0f, 1f)
                    val ny = (down.position.y / h).coerceIn(0f, 1f)
                    val bmp = latestBitmap
                    val pickedBand = if (bmp != null && !bmp.isRecycled && bmp.width > 0 && bmp.height > 0) {
                        val px = (nx * (bmp.width - 1)).roundToInt().coerceIn(0, bmp.width - 1)
                        val py = (ny * (bmp.height - 1)).roundToInt().coerceIn(0, bmp.height - 1)
                        val argb = bmp.getPixel(px, py)
                        val r = ((argb ushr 16) and 0xFF) / 255f
                        val g = ((argb ushr 8) and 0xFF) / 255f
                        val b = (argb and 0xFF) / 255f
                        com.kimo.core.color.HslSecondaryShaderEngine.nearestBandForRgb(r, g, b)
                    } else {
                        activeBand
                    }
                    activeBand = pickedBand
                    onSelectBand(pickedBand)
                    val startAdj = latestGrade.hslBands[pickedBand] ?: com.kimo.core.model.HslBandAdjustment()
                    liveAdj = startAdj
                    touchPoint = down.position
                    isDragging = true
                    KimoHaptics.performSnapTick(view, hapticsEnabled)

                    var accumDx = 0f
                    var accumDy = 0f
                    var latestOut = startAdj
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            change.consume()
                            break
                        }
                        val delta = change.position - change.previousPosition
                        accumDx += delta.x
                        accumDy += delta.y
                        touchPoint = change.position
                        val nextHue = (startAdj.hueShiftDeg + (accumDx / w) * 120f).coerceIn(-60f, 60f)
                        val nextSat = (startAdj.saturationDelta - (accumDy / h) * 1.8f).coerceIn(-1f, 1f)
                        latestOut = startAdj.copy(hueShiftDeg = nextHue, saturationDelta = nextSat)
                        liveAdj = latestOut
                        onUpdateBand(pickedBand, latestOut, false)
                        change.consume()
                    }
                    isDragging = false
                    touchPoint = null
                    onUpdateBand(pickedBand, latestOut, true)
                }
            }
            .testTag("studio_hsl_canvas_touch_overlay")
    ) {
        // Crosshair ring at finger location while dragging
        val pt = touchPoint
        if (pt != null && isDragging) {
            androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                    color = Color(activeBand.swatchHex),
                    radius = 22.dp.toPx(),
                    center = pt,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.5.dp.toPx())
                )
                drawCircle(
                    color = Color.White,
                    radius = 3.dp.toPx(),
                    center = pt
                )
            }
        }

        if (showTopHud) {
            // Top floating instruction / live telemetry HUD pill + Done button
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color(0xD90E1118),
                    border = if (!LocalStudioBorderless.current) BorderStroke(1.dp, Color(activeBand.swatchHex).copy(alpha = 0.85f)) else null
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(Color(activeBand.swatchHex))
                        )
                        Text(
                            text = if (isDragging) {
                                "${activeBand.label} · H ${liveAdj.hueShiftDeg.roundToInt()}° · S ${(liveAdj.saturationDelta * 100f).roundToInt()}%"
                            } else {
                                "Touch color & drag · ←→ Hue · ↑↓ Sat"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 1
                        )
                    }
                }
                Surface(
                    onClick = onDismiss,
                    shape = CircleShape,
                    color = Color(0xD91E293B),
                    border = if (!LocalStudioBorderless.current) BorderStroke(0.8.dp, Color.White.copy(alpha = 0.25f)) else null,
                    modifier = Modifier.testTag("hsl_canvas_touch_done_btn")
                ) {
                    Text(
                        text = "Done",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        } else if (isDragging) {
            Surface(
                shape = CircleShape,
                color = Color(0xD90E1118),
                border = if (!LocalStudioBorderless.current) BorderStroke(1.dp, Color(activeBand.swatchHex).copy(alpha = 0.85f)) else null,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(Color(activeBand.swatchHex))
                    )
                    Text(
                        text = "${activeBand.label} · H ${liveAdj.hueShiftDeg.roundToInt()}° · S ${(liveAdj.saturationDelta * 100f).roundToInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/**
 * Pre-API-33 fallback geometric clip shape for Parametric Video Masking so masks work cleanly
 * across older Android devices even when AGSL RuntimeShader is unavailable.
 */
internal fun buildFallbackVideoMaskShape(
    mask: com.kimo.core.model.VideoMaskSpec
): androidx.compose.ui.graphics.Shape = androidx.compose.foundation.shape.GenericShape { size, _ ->
    val w = size.width.coerceAtLeast(1f)
    val h = size.height.coerceAtLeast(1f)
    val cx = mask.centerX * w
    val cy = mask.centerY * h
    val halfW = (mask.width * 0.5f * w).coerceAtLeast(4f)
    val halfH = (mask.height * 0.5f * h).coerceAtLeast(4f)
    val path = Path().apply {
        when (mask.shape) {
            com.kimo.core.model.VideoMaskShape.CIRCLE -> {
                addOval(Rect(cx - halfW, cy - halfH, cx + halfW, cy + halfH))
            }
            com.kimo.core.model.VideoMaskShape.RECTANGLE -> {
                val cr = mask.cornerRadius * minOf(halfW, halfH)
                addRoundRect(
                    androidx.compose.ui.geometry.RoundRect(
                        left = cx - halfW,
                        top = cy - halfH,
                        right = cx + halfW,
                        bottom = cy + halfH,
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(cr, cr)
                    )
                )
            }
            com.kimo.core.model.VideoMaskShape.LINEAR -> {
                addRect(Rect(0f, 0f, w, cy.coerceIn(1f, h)))
            }
            com.kimo.core.model.VideoMaskShape.MIRROR -> {
                addRect(Rect(0f, (cy - halfH).coerceAtLeast(0f), w, (cy + halfH).coerceAtMost(h)))
            }
            com.kimo.core.model.VideoMaskShape.HEART -> {
                val steps = 48
                for (i in 0..steps) {
                    val t = (i.toFloat() / steps) * (2.0 * Math.PI)
                    val hx = 16.0 * Math.pow(sin(t), 3.0)
                    val hy = -(13.0 * cos(t) - 5.0 * cos(2.0 * t) - 2.0 * cos(3.0 * t) - cos(4.0 * t))
                    val px = cx + (hx.toFloat() / 17f) * halfW
                    val py = cy + (hy.toFloat() / 16f) * halfH
                    if (i == 0) moveTo(px, py) else lineTo(px, py)
                }
                close()
            }
            com.kimo.core.model.VideoMaskShape.STAR -> {
                val points = 10
                for (i in 0 until points) {
                    val radiusFrac = if (i % 2 == 0) 1.0f else 0.42f
                    val angle = -Math.PI / 2.0 + i * (Math.PI / 5.0)
                    val px = cx + (cos(angle) * halfW * radiusFrac).toFloat()
                    val py = cy + (sin(angle) * halfH * radiusFrac).toFloat()
                    if (i == 0) moveTo(px, py) else lineTo(px, py)
                }
                close()
            }
            com.kimo.core.model.VideoMaskShape.NONE -> {
                addRect(Rect(0f, 0f, w, h))
            }
        }
    }
    if (mask.inverted) {
        val full = Path().apply { addRect(Rect(0f, 0f, w, h)) }
        op(full, path, androidx.compose.ui.graphics.PathOperation.Difference)
    } else {
        addPath(path)
    }
}

/**
 * Safely renders a polymorphic studio preview model (`ImageBitmap`, `Bitmap`, `File`, `Uri`,
 * resource ID, URL, or `ImageRequest`) without ever passing an `ImageBitmap` into Coil's
 * `AsyncImage`, which throws `IllegalArgumentException: Unsupported type: ImageBitmap`.
 */
@Composable
internal fun StudioPreviewModelImage(
    model: Any?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    colorFilter: ColorFilter? = null
) {
    when (model) {
        null -> Unit
        is androidx.compose.ui.graphics.ImageBitmap -> {
            val alive = remember(model) {
                runCatching { !model.asAndroidBitmap().isRecycled }.getOrDefault(false)
            }
            if (alive) {
                androidx.compose.foundation.Image(
                    bitmap = model,
                    contentDescription = contentDescription,
                    contentScale = contentScale,
                    colorFilter = colorFilter,
                    modifier = modifier
                )
            }
        }
        is Bitmap -> {
            if (!model.isRecycled) {
                androidx.compose.foundation.Image(
                    bitmap = model.asImageBitmap(),
                    contentDescription = contentDescription,
                    contentScale = contentScale,
                    colorFilter = colorFilter,
                    modifier = modifier
                )
            }
        }
        else -> {
            AsyncImage(
                model = model,
                contentDescription = contentDescription,
                contentScale = contentScale,
                colorFilter = colorFilter,
                modifier = modifier
            )
        }
    }
}
