package com.kimo.features.studio

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.kimo.core.visualelements.AnimatedVisualTransform
import com.kimo.core.visualelements.VisualElement
import com.kimo.core.visualelements.VisualElementAnimationEngine
import com.kimo.core.visualelements.VisualElementType
import com.kimo.core.visualelements.VisualTemplate
import com.kimo.core.visualelements.VisualTemplateLibrary
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Live interactive overlay rendering all active [VisualElement] props, B-Roll cards, callouts,
 * charts, and cinematic overlays over the Studio preview canvas using normalized coordinates.
 */
@Composable
fun VisualElementsCanvasOverlay(
    elements: List<VisualElement>,
    playheadMs: Long,
    selectedElementId: String?,
    interactiveEditEnabled: Boolean,
    onSelectElement: (String?) -> Unit = {},
    onUpdateElement: (VisualElement) -> Unit = {},
    modifier: Modifier = Modifier,
    enableInternalGestures: Boolean = true,
    elementOverride: VisualElement? = null
) {
    val active = remember(elements, playheadMs, elementOverride) {
        val baseActive = VisualElementAnimationEngine.activeElementsAt(elements, playheadMs)
        if (elementOverride == null) {
            baseActive
        } else {
            baseActive.map { if (it.id == elementOverride.id) elementOverride else it }
        }
    }
    if (active.isEmpty()) return

    val density = LocalDensity.current
    val latestOnUpdate by rememberUpdatedState(onUpdateElement)
    val latestOnSelect by rememberUpdatedState(onSelectElement)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .testTag("visual_elements_canvas_overlay")
    ) {
        val canvasW = with(density) { maxWidth.toPx().coerceAtLeast(1f) }
        val canvasH = with(density) { maxHeight.toPx().coerceAtLeast(1f) }

        active.forEach { element ->
            val anim = remember(element, playheadMs) {
                VisualElementAnimationEngine.evaluateAt(element, playheadMs)
            }
            val latestEl by rememberUpdatedState(element)
            val isSelected = selectedElementId == element.id && interactiveEditEnabled

            val boxW = maxWidth * element.width.coerceIn(0.08f, 1.0f)
            val boxH = maxHeight * element.height.coerceIn(0.04f, 1.0f)
            val centerX = (element.x + anim.translationXNorm) * canvasW
            val centerY = (element.y + anim.translationYNorm) * canvasH
            val boxWPx = with(density) { boxW.toPx() }
            val boxHPx = with(density) { boxH.toPx() }

            val isFullFrame = element.type == VisualElementType.PARTICLE || element.type == VisualElementType.FRAME

            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            x = (centerX - boxWPx / 2f).roundToInt(),
                            y = (centerY - boxHPx / 2f).roundToInt()
                        )
                    }
                    .size(width = boxW, height = boxH)
                    .graphicsLayer {
                        alpha = anim.alpha
                        scaleX = anim.scale
                        scaleY = anim.scale
                        rotationZ = anim.rotationDeg
                    }
                    .then(
                        if (isSelected && !isFullFrame) {
                            Modifier.border(
                                width = 1.5.dp,
                                color = Color(0xFF38BDF8),
                                shape = RoundedCornerShape(element.cornerRadius.coerceIn(2f, 28f).dp)
                            )
                        } else {
                            Modifier
                        }
                    )
                    .then(
                        if (interactiveEditEnabled && enableInternalGestures && !isFullFrame) {
                            Modifier
                                .pointerInput(element.id) {
                                    detectTapGestures { latestOnSelect(latestEl.id) }
                                }
                                .pointerInput(element.id, canvasW, canvasH) {
                                    detectTransformGestures { _, pan, zoom, rot ->
                                        val cur = latestEl
                                        latestOnSelect(cur.id)
                                        latestOnUpdate(
                                            cur.copy(
                                                x = (cur.x + pan.x / canvasW).coerceIn(0.06f, 0.94f),
                                                y = (cur.y + pan.y / canvasH).coerceIn(0.06f, 0.94f),
                                                scale = (cur.scale * zoom).coerceIn(0.35f, 2.8f),
                                                rotation = (cur.rotation + rot).coerceIn(-180f, 180f)
                                            )
                                        )
                                    }
                                }
                        } else {
                            Modifier
                        }
                    )
                    .testTag("visual_element_node_${element.id}")
            ) {
                VisualElementNode(
                    element = element,
                    anim = anim,
                    isThumbnail = false,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

/**
 * Shared parameterized Compose renderer for all 30 B-Roll, Prop & Motion Graphics templates.
 * Used at full fidelity on the live canvas and at miniature scale inside the library picker.
 */
@Composable
fun VisualElementNode(
    element: VisualElement,
    anim: AnimatedVisualTransform,
    isThumbnail: Boolean = false,
    modifier: Modifier = Modifier
) {
    val bg = Color(element.backgroundColor)
    val fg = Color(element.foregroundColor)
    val accent = Color(element.accentColor)
    val cornerDp = (if (isThumbnail) element.cornerRadius * 0.45f else element.cornerRadius).coerceIn(0f, 99f).dp
    val shape = RoundedCornerShape(cornerDp)
    val titleSize = if (isThumbnail) 8.5f else 13.5f
    val subSize = if (isThumbnail) 6.5f else 10.5f

    when (element.type) {
        VisualElementType.CARD -> {
            val isHolo = element.templateId == "04_holographic_panel"
            val isEditorial = element.templateId == "03_editorial_panel"
            val isCompare = element.templateId == "22_comparison_panel"
            val isComment = element.templateId == "24_comment_card"

            Box(
                modifier = modifier
                    .then(
                        if (!isThumbnail && element.shadowStrength > 0.1f) {
                            Modifier.shadow((element.shadowStrength * 14f).dp, shape)
                        } else Modifier
                    )
                    .clip(shape)
                    .background(
                        if (isHolo) {
                            Brush.linearGradient(listOf(bg, accent.copy(alpha = 0.22f), bg))
                        } else {
                            Brush.verticalGradient(listOf(bg, bg.copy(alpha = (bg.alpha * 0.92f))))
                        }
                    )
                    .border(
                        width = (if (isThumbnail) 0.9f else element.borderWidth.coerceAtLeast(0.5f)).dp,
                        brush = if (isHolo) {
                            Brush.linearGradient(listOf(accent, Color(0xFFA855F7), Color(0xFF38BDF8)))
                        } else {
                            Brush.linearGradient(listOf(Color.White.copy(alpha = 0.30f), accent.copy(alpha = 0.45f)))
                        },
                        shape = shape
                    )
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = if (isThumbnail) 6.dp else 12.dp, vertical = if (isThumbnail) 4.dp else 8.dp)
                ) {
                    if (isEditorial) {
                        Box(
                            modifier = Modifier
                                .width(if (isThumbnail) 2.dp else 3.5.dp)
                                .fillMaxHeight(0.76f)
                                .clip(CircleShape)
                                .background(accent)
                        )
                        Spacer(modifier = Modifier.width(if (isThumbnail) 4.dp else 9.dp))
                    } else if (isComment) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(if (isThumbnail) 14.dp else 28.dp)
                                .clip(CircleShape)
                                .background(accent)
                        ) {
                            Text(
                                text = element.text.removePrefix("@").take(1).uppercase().ifBlank { "A" },
                                color = Color.White,
                                fontSize = (if (isThumbnail) 7f else 12f).sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.width(if (isThumbnail) 4.dp else 8.dp))
                    }

                    Column(
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.weight(1f)
                    ) {
                        if (element.metaText.isNotBlank() && !isComment) {
                            Text(
                                text = element.metaText.uppercase(),
                                color = accent,
                                fontSize = (if (isThumbnail) 5.5f else 9f).sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp,
                                maxLines = 1
                            )
                        }
                        Text(
                            text = element.text.ifBlank { "Info Card" },
                            color = fg,
                            fontSize = titleSize.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (element.subtext.isNotBlank()) {
                            Text(
                                text = element.subtext,
                                color = fg.copy(alpha = 0.78f),
                                fontSize = subSize.sp,
                                maxLines = if (isThumbnail) 1 else 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (isCompare && !isThumbnail) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(0.38f)
                                        .height(4.dp)
                                        .clip(CircleShape)
                                        .background(fg.copy(alpha = 0.25f))
                                )
                                Box(
                                    modifier = Modifier
                                        .weight(0.62f)
                                        .height(4.dp)
                                        .clip(CircleShape)
                                        .background(accent)
                                )
                            }
                        }
                    }
                }
            }
        }

        VisualElementType.LABEL -> {
            val isBreaking = element.templateId == "07_breaking_news"
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (isBreaking) Arrangement.Start else Arrangement.Center,
                modifier = modifier
                    .clip(shape)
                    .background(bg)
                    .border(
                        width = (if (isThumbnail) 0.7f else element.borderWidth).dp,
                        color = accent.copy(alpha = 0.72f),
                        shape = shape
                    )
                    .padding(horizontal = if (isThumbnail) 6.dp else 12.dp, vertical = if (isThumbnail) 2.dp else 4.dp)
            ) {
                if (isBreaking) {
                    Box(
                        modifier = Modifier
                            .size(if (isThumbnail) 5.dp else 8.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFFEF08A))
                    )
                    Spacer(modifier = Modifier.width(if (isThumbnail) 4.dp else 6.dp))
                    Text(
                        text = element.metaText.ifBlank { "LIVE" },
                        color = accent,
                        fontSize = (if (isThumbnail) 5.5f else 9.5f).sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1
                    )
                    Spacer(modifier = Modifier.width(if (isThumbnail) 4.dp else 8.dp))
                } else {
                    Box(
                        modifier = Modifier
                            .size(if (isThumbnail) 4.dp else 6.dp)
                            .clip(CircleShape)
                            .background(accent)
                    )
                    Spacer(modifier = Modifier.width(if (isThumbnail) 4.dp else 6.dp))
                }
                Text(
                    text = element.text.ifBlank { "LABEL" },
                    color = fg,
                    fontSize = (if (isThumbnail) 7f else 11.5f).sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        VisualElementType.BADGE -> {
            val isPrice = element.templateId == "06_price_tag"
            val isLocation = element.templateId == "08_location_tag"
            val isMention = element.templateId == "10_mention_tag"
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = modifier
                    .clip(shape)
                    .background(bg)
                    .border(
                        width = (if (isThumbnail) 0.7f else element.borderWidth).dp,
                        color = accent.copy(alpha = 0.65f),
                        shape = shape
                    )
                    .padding(horizontal = if (isThumbnail) 6.dp else 10.dp, vertical = if (isThumbnail) 2.dp else 4.dp)
            ) {
                if (isLocation) {
                    Text(text = "📍", fontSize = (if (isThumbnail) 8f else 14f).sp)
                    Spacer(modifier = Modifier.width(4.dp))
                } else if (isMention) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(if (isThumbnail) 12.dp else 22.dp)
                            .clip(CircleShape)
                            .background(accent)
                    ) {
                        Text(
                            text = "@",
                            color = Color.White,
                            fontSize = (if (isThumbnail) 7f else 11f).sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                    Spacer(modifier = Modifier.width(5.dp))
                }
                Column(verticalArrangement = Arrangement.Center) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = element.text.ifBlank { "BADGE" },
                            color = fg,
                            fontSize = (if (isThumbnail) 8f else 12.5f).sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (isPrice && element.metaText.isNotBlank()) {
                            Text(
                                text = element.metaText,
                                color = fg.copy(alpha = 0.68f),
                                fontSize = (if (isThumbnail) 6f else 10f).sp,
                                textDecoration = TextDecoration.LineThrough,
                                maxLines = 1
                            )
                        }
                    }
                    if (element.subtext.isNotBlank()) {
                        Text(
                            text = element.subtext,
                            color = if (isPrice) accent else fg.copy(alpha = 0.78f),
                            fontSize = (if (isThumbnail) 5.5f else 9f).sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        VisualElementType.CALLOUT -> {
            val isRing = element.templateId == "13_focus_ring"
            val isBox = element.templateId == "14_highlight_box"
            if (isRing) {
                Box(contentAlignment = Alignment.Center, modifier = modifier) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val pulse = 0.92f + 0.08f * sin(anim.loopPhase * PI.toFloat() * 2f)
                        val r = (minOf(size.width, size.height) * 0.44f) * pulse
                        drawCircle(
                            color = accent,
                            radius = r,
                            style = Stroke(width = if (isThumbnail) 3f else (element.borderWidth * 2.2f))
                        )
                        drawCircle(
                            color = accent.copy(alpha = 0.25f),
                            radius = r + (if (isThumbnail) 3f else 10f),
                            style = Stroke(width = if (isThumbnail) 1.5f else 3f)
                        )
                    }
                    if (!isThumbnail && element.text.isNotBlank()) {
                        Text(
                            text = element.text,
                            color = fg,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black,
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .clip(CircleShape)
                                .background(accent)
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
            } else if (isBox) {
                Box(modifier = modifier) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawRoundRect(
                            color = bg,
                            cornerRadius = CornerRadius(14f, 14f)
                        )
                        val strokeW = if (isThumbnail) 2.5f else element.borderWidth * 1.8f
                        val len = minOf(size.width, size.height) * 0.26f
                        // Four pro viewfinder corner brackets
                        drawLine(accent, Offset(0f, 0f), Offset(len, 0f), strokeW, StrokeCap.Round)
                        drawLine(accent, Offset(0f, 0f), Offset(0f, len), strokeW, StrokeCap.Round)
                        drawLine(accent, Offset(size.width, 0f), Offset(size.width - len, 0f), strokeW, StrokeCap.Round)
                        drawLine(accent, Offset(size.width, 0f), Offset(size.width, len), strokeW, StrokeCap.Round)
                        drawLine(accent, Offset(0f, size.height), Offset(len, size.height), strokeW, StrokeCap.Round)
                        drawLine(accent, Offset(0f, size.height), Offset(0f, size.height - len), strokeW, StrokeCap.Round)
                        drawLine(accent, Offset(size.width, size.height), Offset(size.width - len, size.height), strokeW, StrokeCap.Round)
                        drawLine(accent, Offset(size.width, size.height), Offset(size.width, size.height - len), strokeW, StrokeCap.Round)
                    }
                    if (element.text.isNotBlank()) {
                        Text(
                            text = element.text,
                            color = fg,
                            fontSize = (if (isThumbnail) 7f else 10.5f).sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 4.dp)
                        )
                    }
                }
            } else {
                // Speech Bubble
                Box(contentAlignment = Alignment.Center, modifier = modifier) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val bubbleH = size.height * 0.80f
                        drawRoundRect(
                            color = bg,
                            topLeft = Offset.Zero,
                            size = Size(size.width, bubbleH),
                            cornerRadius = CornerRadius(24f, 24f)
                        )
                        val tail = Path().apply {
                            moveTo(size.width * 0.24f, bubbleH - 1f)
                            lineTo(size.width * 0.16f, size.height)
                            lineTo(size.width * 0.36f, bubbleH - 1f)
                            close()
                        }
                        drawPath(tail, color = bg)
                    }
                    Text(
                        text = element.text.ifBlank { "Note" },
                        color = fg,
                        fontSize = (if (isThumbnail) 7f else 12f).sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
        }

        VisualElementType.ARROW -> {
            Box(contentAlignment = Alignment.Center, modifier = modifier) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    rotate(degrees = element.pointerAngleDeg - 180f) {
                        val cy = size.height * 0.5f
                        val startX = size.width * 0.88f
                        val tipX = size.width * 0.14f
                        val stroke = if (isThumbnail) 4f else element.borderWidth * 2.2f
                        drawLine(accent, Offset(startX, cy), Offset(tipX + 10f, cy), stroke, StrokeCap.Round)
                        val head = Path().apply {
                            moveTo(tipX, cy)
                            lineTo(tipX + size.height * 0.32f, cy - size.height * 0.26f)
                            lineTo(tipX + size.height * 0.32f, cy + size.height * 0.26f)
                            close()
                        }
                        drawPath(head, color = accent)
                    }
                }
                if (element.text.isNotBlank()) {
                    Text(
                        text = element.text,
                        color = fg,
                        fontSize = (if (isThumbnail) 6f else 10.5f).sp,
                        fontWeight = FontWeight.Black,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.65f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }

        VisualElementType.PRODUCT, VisualElementType.MOCKUP, VisualElementType.IMAGE -> {
            val isPhone = element.type == VisualElementType.MOCKUP
            val isPedestal = element.templateId == "16_product_pedestal"
            val isPolaroid = element.type == VisualElementType.IMAGE
            Box(
                modifier = modifier
                    .then(
                        if (!isThumbnail) Modifier.shadow((element.shadowStrength * 16f).dp, shape) else Modifier
                    )
                    .clip(shape)
                    .background(bg)
                    .border(
                        width = (if (isPhone) 2.5f else 1.2f).dp,
                        color = if (isPhone) Color(0xFF334155) else accent.copy(alpha = 0.6f),
                        shape = shape
                    )
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(if (isPolaroid) 6.dp else 8.dp)
                ) {
                    if (isPhone) {
                        Box(
                            modifier = Modifier
                                .width(if (isThumbnail) 16.dp else 38.dp)
                                .height(if (isThumbnail) 3.dp else 6.dp)
                                .clip(CircleShape)
                                .background(Color.Black)
                        )
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clip(RoundedCornerShape(if (isThumbnail) 6.dp else 12.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(accent.copy(alpha = 0.25f), Color.Black.copy(alpha = 0.35f))
                                )
                            )
                    ) {
                        if (!element.assetUri.isNullOrBlank()) {
                            AsyncImage(
                                model = element.assetUri,
                                contentDescription = element.text,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Text(
                                text = when {
                                    isPhone -> "📱"
                                    isPedestal -> "🏆"
                                    isPolaroid -> "🖼"
                                    else -> "✨"
                                },
                                fontSize = (if (isThumbnail) 16f else 32f).sp
                            )
                        }
                        if (isPedestal) {
                            Canvas(
                                modifier = Modifier
                                    .fillMaxWidth(0.76f)
                                    .height(if (isThumbnail) 8.dp else 20.dp)
                                    .align(Alignment.BottomCenter)
                            ) {
                                drawOval(
                                    brush = Brush.verticalGradient(
                                        listOf(accent.copy(alpha = 0.75f), accent.copy(alpha = 0.18f))
                                    )
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(if (isThumbnail) 2.dp else 5.dp))
                    Text(
                        text = element.text.ifBlank { "Showcase" },
                        color = fg,
                        fontSize = (if (isThumbnail) 6.5f else 10.5f).sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        VisualElementType.COUNTER -> {
            val shown = (element.counterTarget * anim.counterProgress).roundToInt()
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = modifier
                    .clip(shape)
                    .background(bg)
                    .border(1.2.dp, accent.copy(alpha = 0.72f), shape)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "${element.counterPrefix}$shown${element.counterSuffix}",
                    color = accent,
                    fontSize = (if (isThumbnail) 13f else 28f).sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1
                )
                Text(
                    text = element.text.ifBlank { "Metric" },
                    color = fg.copy(alpha = 0.85f),
                    fontSize = (if (isThumbnail) 6f else 10.5f).sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        VisualElementType.CHART -> {
            val isRing = element.templateId == "20_progress_ring"
            Box(
                modifier = modifier
                    .clip(shape)
                    .background(bg)
                    .border(1.dp, accent.copy(alpha = 0.55f), shape)
                    .padding(if (isThumbnail) 5.dp else 10.dp)
            ) {
                if (isRing) {
                    val pct = (element.counterTarget.coerceIn(0f, 100f) * anim.counterProgress)
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Canvas(modifier = Modifier.fillMaxSize().padding(4.dp)) {
                            val strokeW = if (isThumbnail) 4f else 12f
                            drawArc(
                                color = fg.copy(alpha = 0.16f),
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                style = Stroke(width = strokeW)
                            )
                            drawArc(
                                color = accent,
                                startAngle = -90f,
                                sweepAngle = (pct / 100f) * 360f,
                                useCenter = false,
                                style = Stroke(width = strokeW, cap = StrokeCap.Round)
                            )
                        }
                        Text(
                            text = "${pct.roundToInt()}${element.counterSuffix}",
                            color = fg,
                            fontSize = (if (isThumbnail) 8f else 15f).sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                } else {
                    val bars = if (element.chartBars.isNotEmpty()) element.chartBars else listOf(
                        com.kimo.core.visualelements.VisualChartBar("Q1", 0.35f),
                        com.kimo.core.visualelements.VisualChartBar("Q2", 0.62f),
                        com.kimo.core.visualelements.VisualChartBar("Q3", 0.80f),
                        com.kimo.core.visualelements.VisualChartBar("Q4", 0.96f)
                    )
                    Column(modifier = Modifier.fillMaxSize()) {
                        Text(
                            text = element.text.ifBlank { "Chart" },
                            color = fg,
                            fontSize = (if (isThumbnail) 6f else 10.5f).sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                        Spacer(modifier = Modifier.height(if (isThumbnail) 3.dp else 6.dp))
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(if (isThumbnail) 3.dp else 8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        ) {
                            bars.forEach { bar ->
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Bottom,
                                    modifier = Modifier.weight(1f).fillMaxHeight()
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .fillMaxHeight((bar.value.coerceIn(0.08f, 1f) * anim.counterProgress).coerceAtLeast(0.06f))
                                            .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                            .background(Brush.verticalGradient(listOf(accent, accent.copy(alpha = 0.55f))))
                                    )
                                    if (!isThumbnail) {
                                        Text(
                                            text = bar.label,
                                            color = fg.copy(alpha = 0.72f),
                                            fontSize = 8.sp,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        VisualElementType.STICKER -> {
            val isSub = element.templateId == "23_subscribe_cta"
            if (isSub) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = modifier
                        .clip(CircleShape)
                        .background(bg)
                        .padding(horizontal = if (isThumbnail) 5.dp else 10.dp, vertical = 4.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(accent)
                            .padding(horizontal = if (isThumbnail) 5.dp else 12.dp, vertical = if (isThumbnail) 2.dp else 5.dp)
                    ) {
                        Text(
                            text = element.text.ifBlank { "SUBSCRIBE" },
                            color = Color.White,
                            fontSize = (if (isThumbnail) 6f else 11f).sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1
                        )
                    }
                    Text(
                        text = "🔔",
                        fontSize = (if (isThumbnail) 9f else 16f).sp,
                        modifier = Modifier.padding(end = 2.dp)
                    )
                }
            } else {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = modifier
                        .clip(CircleShape)
                        .background(bg)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = element.text.ifBlank { "🔥 ❤️ 👏" },
                        fontSize = (if (isThumbnail) 11f else 22f).sp,
                        maxLines = 1
                    )
                }
            }
        }

        VisualElementType.PARTICLE -> {
            val isLeak = element.templateId == "27_light_leaks"
            Canvas(modifier = modifier.fillMaxSize()) {
                if (isLeak) {
                    val xShift = sin(anim.loopPhase * PI.toFloat() * 2f) * size.width * 0.14f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(element.foregroundColor).copy(alpha = 0.45f), Color.Transparent),
                            center = Offset(size.width * 0.15f + xShift, size.height * 0.25f),
                            radius = size.maxDimension * 0.6f
                        ),
                        radius = size.maxDimension * 0.6f,
                        center = Offset(size.width * 0.15f + xShift, size.height * 0.25f)
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(accent.copy(alpha = 0.34f), Color.Transparent),
                            center = Offset(size.width * 0.85f - xShift, size.height * 0.72f),
                            radius = size.maxDimension * 0.5f
                        ),
                        radius = size.maxDimension * 0.5f,
                        center = Offset(size.width * 0.85f - xShift, size.height * 0.72f)
                    )
                } else {
                    val count = (12 + element.density * 28f).roundToInt().coerceIn(8, 42)
                    for (i in 0 until count) {
                        val seedX = ((i * 73) % 100) / 100f
                        val seedY = (((i * 41) % 100) / 100f + anim.loopPhase * 0.22f) % 1f
                        val r = (1.5f + (i % 5) * 1.1f) * (if (isThumbnail) 0.55f else 1.4f)
                        drawCircle(
                            color = if (i % 3 == 0) accent.copy(alpha = 0.55f) else fg.copy(alpha = 0.42f),
                            radius = r,
                            center = Offset(seedX * size.width, seedY * size.height)
                        )
                    }
                }
            }
        }

        VisualElementType.SHAPE -> {
            val isBlob = element.templateId == "28_gradient_shapes"
            if (isBlob) {
                Box(
                    modifier = modifier
                        .then(if (!isThumbnail) Modifier.blur(18.dp) else Modifier.blur(3.dp))
                        .clip(CircleShape)
                        .background(Brush.radialGradient(listOf(bg, accent, Color.Transparent)))
                )
            } else {
                Canvas(modifier = modifier.fillMaxSize()) {
                    val path = Path().apply {
                        moveTo(size.width * 0.5f, 0f)
                        lineTo(size.width, size.height * 0.42f)
                        lineTo(size.width * 0.72f, size.height)
                        lineTo(size.width * 0.18f, size.height * 0.88f)
                        lineTo(0f, size.height * 0.35f)
                        close()
                    }
                    drawPath(path, brush = Brush.linearGradient(listOf(bg, accent)))
                    drawPath(path, color = Color.White.copy(alpha = 0.45f), style = Stroke(width = 2f))
                }
            }
        }

        VisualElementType.FRAME -> {
            Box(modifier = modifier.fillMaxSize()) {
                val barFraction = 0.10f
                Box(modifier = Modifier.fillMaxWidth().fillMaxHeight(barFraction).align(Alignment.TopCenter).background(bg))
                Box(modifier = Modifier.fillMaxWidth().fillMaxHeight(barFraction).align(Alignment.BottomCenter).background(bg))
                Canvas(modifier = Modifier.fillMaxSize().padding(if (isThumbnail) 4.dp else 14.dp)) {
                    val len = minOf(size.width, size.height) * 0.11f
                    val s = if (isThumbnail) 1.5f else 3f
                    drawLine(fg.copy(alpha = 0.75f), Offset(0f, 0f), Offset(len, 0f), s)
                    drawLine(fg.copy(alpha = 0.75f), Offset(0f, 0f), Offset(0f, len), s)
                    drawLine(fg.copy(alpha = 0.75f), Offset(size.width, 0f), Offset(size.width - len, 0f), s)
                    drawLine(fg.copy(alpha = 0.75f), Offset(size.width, 0f), Offset(size.width, len), s)
                    drawLine(fg.copy(alpha = 0.75f), Offset(0f, size.height), Offset(len, size.height), s)
                    drawLine(fg.copy(alpha = 0.75f), Offset(0f, size.height), Offset(0f, size.height - len), s)
                    drawLine(fg.copy(alpha = 0.75f), Offset(size.width, size.height), Offset(size.width - len, size.height), s)
                    drawLine(fg.copy(alpha = 0.75f), Offset(size.width, size.height), Offset(size.width, size.height - len), s)
                }
                if (element.text.isNotBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(if (isThumbnail) 4.dp else 10.dp)
                    ) {
                        Box(modifier = Modifier.size(if (isThumbnail) 4.dp else 6.dp).clip(CircleShape).background(Color(0xFFEF4444)))
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = element.text,
                            color = fg.copy(alpha = 0.9f),
                            fontSize = (if (isThumbnail) 5.5f else 9f).sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        VisualElementType.CUSTOM -> {
            Box(
                contentAlignment = Alignment.Center,
                modifier = modifier
                    .clip(shape)
                    .background(bg)
                    .border(1.dp, accent, shape)
                    .padding(8.dp)
            ) {
                Text(
                    text = element.text.ifBlank { "Custom" },
                    color = fg,
                    fontSize = titleSize.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2
                )
            }
        }
    }
}

/**
 * Genuine live miniature preview card for the 30-template B-Roll & Props library picker.
 */
@Composable
fun VisualTemplateThumbnailPreview(
    template: VisualTemplate,
    modifier: Modifier = Modifier
) {
    val sample = remember(template) {
        VisualTemplateLibrary.instantiateTemplate(
            template = template,
            startTimeMs = 0L,
            useSmartPlacement = false
        )
    }
    val anim = remember {
        AnimatedVisualTransform(
            alpha = 1f,
            translationXNorm = 0f,
            translationYNorm = 0f,
            scale = 1f,
            rotationDeg = 0f,
            counterProgress = 0.9f,
            loopPhase = 0.25f
        )
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF10151F), Color(0xFF1D2536))
                )
            )
            .padding(if (sample.type == VisualElementType.FRAME || sample.type == VisualElementType.PARTICLE) 0.dp else 7.dp)
    ) {
        VisualElementNode(
            element = sample,
            anim = anim,
            isThumbnail = true,
            modifier = if (sample.type == VisualElementType.FRAME || sample.type == VisualElementType.PARTICLE) {
                Modifier.fillMaxSize()
            } else {
                Modifier.fillMaxWidth(0.92f).fillMaxHeight(0.80f)
            }
        )
    }
}
