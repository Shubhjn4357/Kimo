package com.kimo.features.thumbnail

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.kimo.core.fonts.FontCatalogRepository
import com.kimo.core.model.BrandKitSpec
import com.kimo.core.model.BrandWatermarkPosition
import com.kimo.core.thumbnail.ThumbnailFilterKind
import com.kimo.core.thumbnail.ThumbnailLayer
import com.kimo.core.thumbnail.ThumbnailLayerType
import com.kimo.core.thumbnail.ThumbnailSafeZoneGuide
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Interactive multi-layer Thumbnail & Cover Canvas with pinch-to-scale, rotate, drag,
 * live Brand Font typography, real ML Kit cutout transparency, background grading,
 * Brand Kit watermark overlay, and platform Safe-Zone guides.
 */
@Composable
internal fun ThumbnailStudioCanvasStage(
    aspect: Float,
    bgStartHex: Long,
    bgEndHex: Long,
    backgroundImagePath: String?,
    backgroundFilter: ThumbnailFilterKind,
    bgBrightness: Float,
    bgContrast: Float,
    bgVignette: Float,
    layers: List<ThumbnailLayer>,
    selectedLayerId: String?,
    safeZoneGuide: ThumbnailSafeZoneGuide,
    brandKit: BrandKitSpec,
    includeBrandWatermark: Boolean,
    onSelectLayer: (String) -> Unit,
    onTransformLayer: (layerId: String, nextX: Float, nextY: Float, nextScale: Float, nextRotation: Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val stageHeight = if (aspect >= 1.25f) 216.dp else 248.dp

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(stageHeight),
        contentAlignment = Alignment.Center
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .aspectRatio(aspect)
                .clip(RoundedCornerShape(16.dp))
                .background(
                    Brush.linearGradient(
                        colors = listOf(Color(bgStartHex), Color(bgEndHex))
                    )
                )
                .border(1.5.dp, Color(bgEndHex).copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                .testTag("thumb_studio_canvas")
        ) {
            val boxW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
            val boxH = constraints.maxHeight.toFloat().coerceAtLeast(1f)

            // 1. Background image with live filter + brightness/contrast grading
            backgroundImagePath?.takeIf { it.isNotBlank() }?.let { bgPath ->
                AsyncImage(
                    model = File(bgPath),
                    contentDescription = "Background frame",
                    contentScale = ContentScale.Crop,
                    colorFilter = remember(backgroundFilter, bgBrightness, bgContrast) {
                        composeCombinedFilterFor(backgroundFilter, bgBrightness, bgContrast)
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }

            // 2. Live vignette overlay
            if (bgVignette > 0.02f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                0.48f to Color.Transparent,
                                1.0f to Color.Black.copy(alpha = bgVignette.coerceIn(0f, 0.85f))
                            )
                        )
                )
            }

            // 3. Visible layers in back-to-front Z-order (enables bold text behind real cutouts)
            layers.forEach { layer ->
                if (!layer.visible) return@forEach
                val isSelected = layer.id == selectedLayerId
                val xPx = (layer.normX * boxW).roundToInt()
                val yPx = (layer.normY * boxH).roundToInt()
                val layerFontFamily = remember(context, layer.fontKey) {
                    FontCatalogRepository.resolveComposeFontFamily(context, layer.fontKey)
                }

                Box(
                    modifier = Modifier
                        .offset { IntOffset(xPx - 52, yPx - 26) }
                        .graphicsLayer {
                            scaleX = layer.scale
                            scaleY = layer.scale
                            rotationZ = layer.rotationDeg
                            alpha = layer.opacity
                        }
                        .pointerInput(layer.id, layer.locked, boxW, boxH, layer.normX, layer.normY, layer.scale, layer.rotationDeg) {
                            if (!layer.locked) {
                                var curX = layer.normX
                                var curY = layer.normY
                                var curScale = layer.scale
                                var curRot = layer.rotationDeg
                                detectTransformGestures { _, pan, zoom, rotation ->
                                    onSelectLayer(layer.id)
                                    curX = (curX + pan.x / boxW).coerceIn(0.05f, 0.95f)
                                    curY = (curY + pan.y / boxH).coerceIn(0.05f, 0.95f)
                                    curScale = (curScale * zoom).coerceIn(0.35f, 2.8f)
                                    curRot = (curRot + rotation).coerceIn(-180f, 180f)
                                    onTransformLayer(layer.id, curX, curY, curScale, curRot)
                                }
                            }
                        }
                        .clickable { onSelectLayer(layer.id) }
                        .then(
                            if (isSelected) {
                                Modifier.border(
                                    width = 1.5.dp,
                                    color = if (layer.locked) Color(0xFFF59E0B) else MaterialTheme.colorScheme.primary,
                                    shape = RoundedCornerShape(8.dp)
                                )
                            } else Modifier
                        )
                        .padding(4.dp)
                        .testTag("thumb_canvas_layer_${layer.id}")
                ) {
                    when (layer.type) {
                        ThumbnailLayerType.TEXT -> {
                            Text(
                                text = layer.text.ifBlank { "TITLE" },
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = layerFontFamily,
                                    fontWeight = if (layer.fontBold) FontWeight.ExtraBold else FontWeight.Medium
                                ),
                                color = Color(layer.textColorHex)
                            )
                        }
                        ThumbnailLayerType.STICKER -> {
                            Surface(
                                shape = CircleShape,
                                color = Color(layer.accentColorHex)
                            ) {
                                Text(
                                    text = layer.text.ifBlank { "HOT" },
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = layerFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = Color(layer.textColorHex),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                        ThumbnailLayerType.SHAPE -> {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color(layer.accentColorHex),
                                modifier = Modifier.size(34.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = layer.shapeKind.label.take(1),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                }
                            }
                        }
                        ThumbnailLayerType.IMAGE, ThumbnailLayerType.CUTOUT_SUBJECT -> {
                            val useRealCutout = layer.type == ThumbnailLayerType.CUTOUT_SUBJECT && layer.hasRealCutoutAlpha
                            val shape = when {
                                useRealCutout -> RoundedCornerShape(4.dp)
                                layer.type == ThumbnailLayerType.CUTOUT_SUBJECT -> CircleShape
                                else -> RoundedCornerShape(8.dp)
                            }
                            AsyncImage(
                                model = layer.imagePath?.let { File(it) },
                                contentDescription = layer.label,
                                contentScale = if (useRealCutout) ContentScale.Fit else ContentScale.Crop,
                                colorFilter = composeCombinedFilterFor(layer.filterKind, 0f, 1f),
                                modifier = Modifier
                                    .size(if (useRealCutout) 104.dp else 82.dp)
                                    .clip(shape)
                                    .then(
                                        if (layer.strokeEnabled && !useRealCutout) {
                                            Modifier.border(2.dp, Color(layer.accentColorHex), shape)
                                        } else Modifier
                                    )
                            )
                        }
                    }
                }
            }

            // 4. Optional Brand Kit Watermark overlay
            if (includeBrandWatermark && brandKit.watermarkEnabled) {
                val logoFile = brandKit.logoAssetId?.let { File(it) }?.takeIf { it.exists() }
                if (logoFile != null) {
                    val align = when (brandKit.watermarkPosition) {
                        BrandWatermarkPosition.TOP_LEFT -> Alignment.TopStart
                        BrandWatermarkPosition.TOP_RIGHT -> Alignment.TopEnd
                        BrandWatermarkPosition.BOTTOM_LEFT -> Alignment.BottomStart
                        BrandWatermarkPosition.BOTTOM_RIGHT -> Alignment.BottomEnd
                    }
                    AsyncImage(
                        model = logoFile,
                        contentDescription = "Brand logo watermark",
                        contentScale = ContentScale.Crop,
                        alpha = brandKit.watermarkOpacity.coerceIn(0.15f, 1f),
                        modifier = Modifier
                            .align(align)
                            .padding(8.dp)
                            .size((26f * brandKit.watermarkScale.coerceIn(0.6f, 1.8f)).dp)
                            .clip(RoundedCornerShape(6.dp))
                    )
                }
            }

            // 5. Platform Safe-Zone Guides
            if (safeZoneGuide != ThumbnailSafeZoneGuide.NONE) {
                ThumbnailSafeZoneOverlay(
                    guide = safeZoneGuide,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

@Composable
private fun ThumbnailSafeZoneOverlay(
    guide: ThumbnailSafeZoneGuide,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.testTag("thumb_safe_zone_${guide.name.lowercase()}")) {
        when (guide) {
            ThumbnailSafeZoneGuide.YOUTUBE -> {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawRect(
                        color = Color(0x8038BDF8),
                        topLeft = Offset(size.width * 0.05f, size.height * 0.06f),
                        size = Size(size.width * 0.90f, size.height * 0.88f),
                        style = Stroke(width = 2f)
                    )
                }
                // YouTube duration timestamp danger zone in bottom-right
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = Color(0xCC0A0B0E),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                ) {
                    Text(
                        text = "12:34",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFFF6B6B),
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            ThumbnailSafeZoneGuide.REELS_SHORTS -> {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    // Right action rail + bottom caption danger zone
                    drawRect(
                        color = Color(0x55FF4D6D),
                        topLeft = Offset(size.width * 0.82f, size.height * 0.45f),
                        size = Size(size.width * 0.18f, size.height * 0.55f)
                    )
                    drawRect(
                        color = Color(0x55FF4D6D),
                        topLeft = Offset(0f, size.height * 0.78f),
                        size = Size(size.width * 0.82f, size.height * 0.22f)
                    )
                    drawRect(
                        color = Color(0xB338BDF8),
                        topLeft = Offset(size.width * 0.06f, size.height * 0.12f),
                        size = Size(size.width * 0.76f, size.height * 0.66f),
                        style = Stroke(width = 2f)
                    )
                }
            }
            ThumbnailSafeZoneGuide.GRID_4_5 -> {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .fillMaxHeight(0.14f)
                        .background(Color.Black.copy(alpha = 0.52f))
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .fillMaxHeight(0.14f)
                        .background(Color.Black.copy(alpha = 0.52f))
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .fillMaxWidth()
                        .fillMaxHeight(0.72f)
                        .border(1.2.dp, Color.White.copy(alpha = 0.85f), RoundedCornerShape(4.dp))
                )
            }
            ThumbnailSafeZoneGuide.NONE -> Unit
        }
    }
}

internal fun composeCombinedFilterFor(
    kind: ThumbnailFilterKind,
    brightness: Float,
    contrast: Float
): ColorFilter? {
    val hasGrade = abs(brightness) > 0.01f || abs(contrast - 1f) > 0.01f
    if (kind == ThumbnailFilterKind.NONE && !hasGrade) return null
    val matrix = ColorMatrix()
    when (kind) {
        ThumbnailFilterKind.NONE -> Unit
        ThumbnailFilterKind.VIVID -> matrix.setToSaturation(1.45f)
        ThumbnailFilterKind.WARM -> matrix.set(
            ColorMatrix(
                floatArrayOf(
                    1.15f, 0f, 0f, 0f, 12f,
                    0f, 1.03f, 0f, 0f, 4f,
                    0f, 0f, 0.88f, 0f, -8f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )
        ThumbnailFilterKind.COOL -> matrix.set(
            ColorMatrix(
                floatArrayOf(
                    0.90f, 0f, 0f, 0f, -6f,
                    0f, 1.04f, 0f, 0f, 4f,
                    0f, 0f, 1.18f, 0f, 14f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )
        ThumbnailFilterKind.BW_DRAMA -> matrix.setToSaturation(0f)
    }
    if (hasGrade) {
        val c = contrast.coerceIn(0.6f, 1.55f)
        val t = (-0.5f * c + 0.5f) * 255f + (brightness.coerceIn(-0.4f, 0.4f) * 180f)
        matrix.timesAssign(
            ColorMatrix(
                floatArrayOf(
                    c, 0f, 0f, 0f, t,
                    0f, c, 0f, 0f, t,
                    0f, 0f, c, 0f, t,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )
    }
    return ColorFilter.colorMatrix(matrix)
}
