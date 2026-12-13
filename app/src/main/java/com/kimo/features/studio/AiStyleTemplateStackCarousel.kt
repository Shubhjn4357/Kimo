package com.kimo.features.studio

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.kimo.core.ai.AiAutoEditVibe
import com.kimo.core.ui.icons.AppIcons
import com.kimo.design.components.StudioBorderlessButton
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

private data class AiStylePalette(
    val backdropStart: Color,
    val backdropMid: Color,
    val backdropEnd: Color,
    val accent: Color,
    val secondaryAccent: Color,
    val badgeBg: Color
)

private fun paletteForVibe(vibe: AiAutoEditVibe): AiStylePalette = when (vibe) {
    AiAutoEditVibe.VIRAL_REEL -> AiStylePalette(
        backdropStart = Color(0xFF1F0F24),
        backdropMid = Color(0xFF5A1846),
        backdropEnd = Color(0xFFD9483B),
        accent = Color(0xFFFFD60A),
        secondaryAccent = Color(0xFFFF5E7E),
        badgeBg = Color(0xCC1A0C1F)
    )
    AiAutoEditVibe.CINEMATIC_VLOG -> AiStylePalette(
        backdropStart = Color(0xFF0A1B24),
        backdropMid = Color(0xFF1B3A4B),
        backdropEnd = Color(0xFFB56E3D),
        accent = Color(0xFFF3C68F),
        secondaryAccent = Color(0xFF56B4C6),
        badgeBg = Color(0xCC0C1821)
    )
    AiAutoEditVibe.CLEAN_EXPLAINER -> AiStylePalette(
        backdropStart = Color(0xFF0E1726),
        backdropMid = Color(0xFF1B2B44),
        backdropEnd = Color(0xFF284B63),
        accent = Color(0xFF5EEAD4),
        secondaryAccent = Color(0xFF93C5FD),
        badgeBg = Color(0xCC0D1522)
    )
    AiAutoEditVibe.HIGH_ENERGY_MONTAGE -> AiStylePalette(
        backdropStart = Color(0xFF090B1A),
        backdropMid = Color(0xFF231347),
        backdropEnd = Color(0xFF0E7490),
        accent = Color(0xFF22D3EE),
        secondaryAccent = Color(0xFFF43F5E),
        badgeBg = Color(0xCC0A0D1C)
    )
    AiAutoEditVibe.PODCAST_CLIP -> AiStylePalette(
        backdropStart = Color(0xFF1C130E),
        backdropMid = Color(0xFF3E2417),
        backdropEnd = Color(0xFF8C4A27),
        accent = Color(0xFFFBBF24),
        secondaryAccent = Color(0xFFFB923C),
        badgeBg = Color(0xCC18100C)
    )
    AiAutoEditVibe.RETRO_FILM -> AiStylePalette(
        backdropStart = Color(0xFF1B1510),
        backdropMid = Color(0xFF473322),
        backdropEnd = Color(0xFF8A5D3B),
        accent = Color(0xFFFDE68A),
        secondaryAccent = Color(0xFFEA580C),
        badgeBg = Color(0xCC1B140E)
    )
}

/**
 * Tactile gesture-based stacked card carousel for previewing every AI Auto-Edit style template.
 * Supports smooth horizontal swipe/fling gestures with live depth interpolation, peeking card taps,
 * prev/next controls, and synchronized quick-jump pills.
 */
@Composable
fun AiStyleTemplateStackCarousel(
    selectedVibe: AiAutoEditVibe,
    onSelectVibe: (AiAutoEditVibe) -> Unit,
    hapticsEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    val templates = remember { AiAutoEditVibe.entries }
    val activeIndex = templates.indexOf(selectedVibe).coerceAtLeast(0)
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val dragOffsetX = remember { Animatable(0f) }

    // Ensure offset resets smoothly whenever selectedVibe changes externally (e.g., via pills or arrows)
    LaunchedEffect(activeIndex) {
        if (dragOffsetX.value != 0f) {
            dragOffsetX.snapTo(0f)
        }
    }

    fun stepToIndex(targetIndex: Int) {
        val wrapped = ((targetIndex % templates.size) + templates.size) % templates.size
        if (wrapped != activeIndex) {
            if (hapticsEnabled) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            onSelectVibe(templates[wrapped])
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("ai_style_stack_carousel"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Header row: template counter + swipe hint + prev/next quick buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "AI Style Templates",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Swipe cards left or right • ${activeIndex + 1} / ${templates.size}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("ai_style_stack_counter")
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { stepToIndex(activeIndex - 1) },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("ai_style_stack_prev_button")
                ) {
                    Icon(
                        imageVector = AppIcons.ChevronLeft,
                        contentDescription = "Previous AI edit style",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                IconButton(
                    onClick = { stepToIndex(activeIndex + 1) },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("ai_style_stack_next_button")
                ) {
                    Icon(
                        imageVector = AppIcons.ChevronRight,
                        contentDescription = "Next AI edit style",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        // Stacked 3D-fanned gesture deck
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(236.dp)
                .testTag("ai_style_stack_deck")
        ) {
            val containerWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(300f)
            val swipeThresholdPx = with(density) { 68.dp.toPx() }
            val peekShiftX = with(density) { 14.dp.toPx() }
            val peekShiftY = with(density) { 8.dp.toPx() }
            val dragProgress = (abs(dragOffsetX.value) / swipeThresholdPx).coerceIn(0f, 1f)

            // Render back-to-front (stackDepth 3 -> 2 -> 1 -> 0) so front card sits on top
            val visibleDepthCount = minOf(4, templates.size)
            for (depth in (visibleDepthCount - 1) downTo 0) {
                val itemIndex = (activeIndex + depth) % templates.size
                val vibe = templates[itemIndex]
                val isFront = depth == 0

                // Interpolate depth upward smoothly while the user drags the front card
                val effectiveDepth = if (isFront) 0f else (depth - dragProgress).coerceAtLeast(0f)
                val scale = (1f - effectiveDepth * 0.055f).coerceIn(0.80f, 1f)
                val cardOffsetX = if (isFront) {
                    dragOffsetX.value
                } else {
                    effectiveDepth * peekShiftX
                }
                val cardOffsetY = if (isFront) {
                    -abs(dragOffsetX.value) * 0.04f
                } else {
                    effectiveDepth * peekShiftY
                }
                val rotationDeg = if (isFront) {
                    (dragOffsetX.value / (containerWidthPx * 0.42f) * 9.5f).coerceIn(-12f, 12f)
                } else {
                    effectiveDepth * 1.9f
                }
                val cardAlpha = if (isFront) {
                    (1f - (abs(dragOffsetX.value) / (containerWidthPx * 1.15f))).coerceIn(0.35f, 1f)
                } else {
                    (1f - effectiveDepth * 0.22f).coerceIn(0.28f, 0.96f)
                }

                val gestureModifier = if (isFront) {
                    Modifier.pointerInput(activeIndex, templates.size) {
                        val velocityTracker = VelocityTracker()
                        detectHorizontalDragGestures(
                            onDragStart = { velocityTracker.resetTracking() },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                velocityTracker.addPosition(change.uptimeMillis, change.position)
                                scope.launch {
                                    dragOffsetX.snapTo(dragOffsetX.value + dragAmount)
                                }
                            },
                            onDragCancel = {
                                scope.launch {
                                    dragOffsetX.animateTo(
                                        targetValue = 0f,
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioMediumBouncy,
                                            stiffness = Spring.StiffnessMedium
                                        )
                                    )
                                }
                            },
                            onDragEnd = {
                                val velocityX = velocityTracker.calculateVelocity().x
                                val currentX = dragOffsetX.value
                                val swipedNext = currentX < -swipeThresholdPx || velocityX < -460f
                                val swipedPrev = currentX > swipeThresholdPx || velocityX > 460f
                                scope.launch {
                                    when {
                                        swipedNext -> {
                                            dragOffsetX.animateTo(
                                                targetValue = -containerWidthPx * 1.05f,
                                                animationSpec = tween(durationMillis = 175, easing = FastOutSlowInEasing)
                                            )
                                            stepToIndex(activeIndex + 1)
                                            dragOffsetX.snapTo(0f)
                                        }
                                        swipedPrev -> {
                                            dragOffsetX.animateTo(
                                                targetValue = containerWidthPx * 1.05f,
                                                animationSpec = tween(durationMillis = 175, easing = FastOutSlowInEasing)
                                            )
                                            stepToIndex(activeIndex - 1)
                                            dragOffsetX.snapTo(0f)
                                        }
                                        else -> {
                                            dragOffsetX.animateTo(
                                                targetValue = 0f,
                                                animationSpec = spring(
                                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                                    stiffness = Spring.StiffnessMedium
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                        )
                    }
                } else {
                    Modifier.clickable { stepToIndex(itemIndex) }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.92f)
                        .height(214.dp)
                        .align(Alignment.TopStart)
                        .zIndex((visibleDepthCount - depth).toFloat())
                        .graphicsLayer {
                            translationX = cardOffsetX
                            translationY = cardOffsetY
                            scaleX = scale
                            scaleY = scale
                            rotationZ = rotationDeg
                            alpha = cardAlpha
                        }
                        .then(gestureModifier)
                        .testTag(
                            if (isFront) "ai_style_active_card_${vibe.name.lowercase()}"
                            else "ai_style_stack_card_${vibe.name.lowercase()}"
                        )
                ) {
                    AiStyleTemplatePreviewCard(
                        vibe = vibe,
                        isFront = isFront,
                        stackPositionLabel = "${itemIndex + 1}/${templates.size}"
                    )
                }
            }
        }

        // Synchronized quick-jump style pills (keeps 1-tap accessibility & test tags)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("ai_style_vibe_pills_row")
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            templates.forEach { vibe ->
                StudioBorderlessButton(
                    text = vibe.label,
                    selected = selectedVibe == vibe,
                    onClick = {
                        if (selectedVibe != vibe) {
                            if (hapticsEnabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            onSelectVibe(vibe)
                        }
                    },
                    hapticsEnabled = hapticsEnabled,
                    testTag = "ai_auto_vibe_${vibe.name.lowercase()}"
                )
            }
        }
    }
}

@Composable
private fun AiStyleTemplatePreviewCard(
    vibe: AiAutoEditVibe,
    isFront: Boolean,
    stackPositionLabel: String
) {
    val palette = remember(vibe) { paletteForVibe(vibe) }
    val borderColor = if (isFront) {
        palette.accent.copy(alpha = 0.72f)
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .semantics {
                contentDescription = "${vibe.label} AI edit template preview: ${vibe.description}"
            },
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = if (isFront) 6.dp else 2.dp,
        shadowElevation = if (isFront) 10.dp else 3.dp,
        border = BorderStroke(if (isFront) 1.4.dp else 1.dp, borderColor)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Live animated visual preview stage
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(122.dp)
                    .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
            ) {
                AiStyleAnimatedPreviewStage(
                    vibe = vibe,
                    palette = palette,
                    animate = isFront,
                    modifier = Modifier.fillMaxSize()
                )

                // Top-left style tag + top-right active badge
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(palette.badgeBg)
                            .border(
                                width = 0.8.dp,
                                color = palette.accent.copy(alpha = 0.45f),
                                shape = RoundedCornerShape(999.dp)
                            )
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = vibe.sampleHookText,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.7.sp
                            ),
                            color = palette.accent
                        )
                    }

                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color(0xB8080A10))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (isFront) {
                            Icon(
                                imageVector = AppIcons.CheckCircleFilled,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                        Text(
                            text = if (isFront) "ACTIVE" else stackPositionLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.6.sp
                            ),
                            color = Color.White
                        )
                    }
                }

                // Bottom caption style live preview inside the video frame
                AiStyleCaptionOverlayPreview(
                    vibe = vibe,
                    palette = palette,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                )
            }

            // Editorial spec footer
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = vibe.label,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = vibe.defaultMusicMood,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = palette.accent
                    )
                }
                Text(
                    text = vibe.description,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp, lineHeight = 14.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TemplateSpecChip(text = vibe.colorLookLabel, accent = palette.accent)
                    TemplateSpecChip(text = vibe.fxLabel, accent = palette.secondaryAccent)
                    TemplateSpecChip(text = vibe.pacingLabel, accent = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun TemplateSpecChip(
    text: String,
    accent: Color
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(accent.copy(alpha = 0.14f))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun AiStyleCaptionOverlayPreview(
    vibe: AiAutoEditVibe,
    palette: AiStylePalette,
    modifier: Modifier = Modifier
) {
    when (vibe) {
        AiAutoEditVibe.VIRAL_REEL -> {
            Row(
                modifier = modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xCC0D0A12))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "THIS",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = Color.White
                )
                Text(
                    text = "CHANGED",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Black),
                    color = palette.accent
                )
                Text(
                    text = "EVERYTHING",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = Color.White
                )
            }
        }
        AiAutoEditVibe.CINEMATIC_VLOG -> {
            Text(
                text = vibe.sampleCaptionLine,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = FontFamily.Serif,
                    fontStyle = FontStyle.Italic,
                    letterSpacing = 1.1.sp
                ),
                color = Color(0xFFF9EFE2),
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = modifier
            )
        }
        AiAutoEditVibe.CLEAN_EXPLAINER -> {
            Box(
                modifier = modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xD9101A29))
                    .border(0.8.dp, palette.accent.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = vibe.sampleCaptionLine,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        AiAutoEditVibe.HIGH_ENERGY_MONTAGE -> {
            Box(
                modifier = modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(palette.accent.copy(alpha = 0.22f))
                    .border(1.dp, palette.accent, RoundedCornerShape(6.dp))
                    .padding(horizontal = 10.dp, vertical = 3.dp)
            ) {
                Text(
                    text = vibe.sampleCaptionLine,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.4.sp
                    ),
                    color = Color.White
                )
            }
        }
        AiAutoEditVibe.PODCAST_CLIP -> {
            Row(
                modifier = modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xD916100C))
                    .padding(horizontal = 9.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Nobody",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = Color.White
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(palette.accent)
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = "talks",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Black),
                        color = Color(0xFF1A120B)
                    )
                }
                Text(
                    text = "about this",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = Color.White
                )
            }
        }
        AiAutoEditVibe.RETRO_FILM -> {
            Text(
                text = vibe.sampleCaptionLine,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = FontFamily.Serif,
                    color = palette.accent,
                    letterSpacing = 0.6.sp
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0x8816100A))
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
private fun AiStyleAnimatedPreviewStage(
    vibe: AiAutoEditVibe,
    palette: AiStylePalette,
    animate: Boolean,
    modifier: Modifier = Modifier
) {
    val phase = if (animate) {
        val transition = rememberInfiniteTransition(label = "ai_style_preview_${vibe.name}")
        val animated by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2800, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "phase"
        )
        animated
    } else {
        0.35f
    }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val wave = sin(phase * 2.0 * PI).toFloat()

        // Base atmospheric gradient matching the template's color grade
        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(palette.backdropStart, palette.backdropMid, palette.backdropEnd),
                start = Offset(0f, 0f),
                end = Offset(w, h)
            )
        )

        when (vibe) {
            AiAutoEditVibe.VIRAL_REEL -> {
                // Pulsing zoom-punch focus frame + energetic beat equalizer bars
                val zoomInset = (14f - wave * 5f).coerceAtLeast(6f)
                val bracketLen = 22f
                val stroke = Stroke(width = 2.6f, cap = StrokeCap.Round)
                // Top-left & bottom-right zoom punch corners
                drawLine(palette.accent, Offset(zoomInset, zoomInset + 22f), Offset(zoomInset, zoomInset + 22f + bracketLen), 2.6f)
                drawLine(palette.accent, Offset(zoomInset, zoomInset + 22f), Offset(zoomInset + bracketLen, zoomInset + 22f), 2.6f)
                drawLine(palette.secondaryAccent, Offset(w - zoomInset, h - zoomInset - 12f), Offset(w - zoomInset - bracketLen, h - zoomInset - 12f), 2.6f)
                drawLine(palette.secondaryAccent, Offset(w - zoomInset, h - zoomInset - 12f), Offset(w - zoomInset, h - zoomInset - 12f - bracketLen), 2.6f)

                // Stylized B-roll PiP floating window on right
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.14f),
                    topLeft = Offset(w * 0.66f, h * 0.30f),
                    size = Size(w * 0.24f, h * 0.36f),
                    cornerRadius = CornerRadius(10f, 10f)
                )
                drawRoundRect(
                    color = palette.accent.copy(alpha = 0.65f),
                    topLeft = Offset(w * 0.66f, h * 0.30f),
                    size = Size(w * 0.24f, h * 0.36f),
                    cornerRadius = CornerRadius(10f, 10f),
                    style = stroke
                )
                // Beat energy bars on left
                for (i in 0 until 7) {
                    val barH = (12f + abs(sin((phase * 6.28f) + i * 0.75f)) * 26f)
                    drawRoundRect(
                        color = palette.accent.copy(alpha = 0.55f),
                        topLeft = Offset(w * 0.12f + i * 11f, h * 0.64f - barH),
                        size = Size(6f, barH),
                        cornerRadius = CornerRadius(4f, 4f)
                    )
                }
            }

            AiAutoEditVibe.CINEMATIC_VLOG -> {
                // Soft halation / mist light bloom drifting smoothly
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(palette.accent.copy(alpha = 0.42f), Color.Transparent),
                        center = Offset(w * (0.35f + wave * 0.08f), h * 0.46f),
                        radius = h * 0.68f
                    ),
                    radius = h * 0.68f,
                    center = Offset(w * (0.35f + wave * 0.08f), h * 0.46f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(palette.secondaryAccent.copy(alpha = 0.30f), Color.Transparent),
                        center = Offset(w * (0.72f - wave * 0.06f), h * 0.54f),
                        radius = h * 0.55f
                    ),
                    radius = h * 0.55f,
                    center = Offset(w * (0.72f - wave * 0.06f), h * 0.54f)
                )
                // Subtle horizon silhouette wave
                val horizon = Path().apply {
                    moveTo(0f, h * 0.72f)
                    cubicTo(w * 0.3f, h * 0.56f, w * 0.65f, h * 0.78f, w, h * 0.60f)
                    lineTo(w, h)
                    lineTo(0f, h)
                    close()
                }
                drawPath(horizon, color = Color(0x66060C12))
                // 2.39:1 cinema letterbox bars
                drawRect(Color(0xD905070A), topLeft = Offset.Zero, size = Size(w, h * 0.13f))
                drawRect(Color(0xD905070A), topLeft = Offset(0f, h * 0.87f), size = Size(w, h * 0.13f))
            }

            AiAutoEditVibe.CLEAN_EXPLAINER -> {
                // Precision rule-of-thirds grid + clean voice waveform with silence-cut markers
                val gridColor = Color.White.copy(alpha = 0.08f)
                drawLine(gridColor, Offset(w / 3f, 0f), Offset(w / 3f, h), 1f)
                drawLine(gridColor, Offset(2f * w / 3f, 0f), Offset(2f * w / 3f, h), 1f)
                drawLine(gridColor, Offset(0f, h / 2f), Offset(w, h / 2f), 1f)

                val midY = h * 0.52f
                val bars = 26
                val step = (w * 0.78f) / bars
                val startX = w * 0.11f
                for (i in 0 until bars) {
                    val isTrimmedSilence = i in 9..11 || i in 19..20
                    val amp = if (isTrimmedSilence) 3f else (10f + abs(sin(phase * 6.28f + i * 0.5f)) * 22f)
                    drawLine(
                        color = if (isTrimmedSilence) Color.White.copy(alpha = 0.18f) else palette.accent.copy(alpha = 0.78f),
                        start = Offset(startX + i * step, midY - amp * 0.5f),
                        end = Offset(startX + i * step, midY + amp * 0.5f),
                        strokeWidth = 4f,
                        cap = StrokeCap.Round
                    )
                }
            }

            AiAutoEditVibe.HIGH_ENERGY_MONTAGE -> {
                // Speed-ramp light streaks + pulsing beat-sync concentric ring
                val streakShift = phase * w * 0.4f
                for (i in 0 until 5) {
                    val xStart = ((i * w * 0.24f + streakShift) % (w + 60f)) - 40f
                    drawLine(
                        color = if (i % 2 == 0) palette.accent.copy(alpha = 0.45f) else palette.secondaryAccent.copy(alpha = 0.45f),
                        start = Offset(xStart, h * 0.15f),
                        end = Offset(xStart - 46f, h * 0.85f),
                        strokeWidth = 3.5f,
                        cap = StrokeCap.Round
                    )
                }
                val pulseRadius = h * (0.18f + (phase % 0.5f) * 0.55f)
                drawCircle(
                    color = palette.accent.copy(alpha = (1f - (phase % 0.5f) * 2f).coerceIn(0.05f, 0.7f)),
                    radius = pulseRadius,
                    center = Offset(w * 0.5f, h * 0.5f),
                    style = Stroke(width = 2.5f)
                )
            }

            AiAutoEditVibe.PODCAST_CLIP -> {
                // Warm spotlight + dual-speaker live studio equalizer
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(palette.accent.copy(alpha = 0.28f), Color.Transparent),
                        center = Offset(w * 0.5f, h * 0.42f),
                        radius = h * 0.65f
                    ),
                    radius = h * 0.65f,
                    center = Offset(w * 0.5f, h * 0.42f)
                )
                val barCount = 18
                val totalW = w * 0.66f
                val left = (w - totalW) * 0.5f
                val gap = totalW / barCount
                for (i in 0 until barCount) {
                    val centerWeight = 1f - abs((i - barCount / 2f) / (barCount / 2f))
                    val barH = (8f + centerWeight * 34f * (0.45f + 0.55f * abs(sin(phase * 6.28f + i * 0.6f))))
                    drawRoundRect(
                        color = if (i % 2 == 0) palette.accent.copy(alpha = 0.85f) else palette.secondaryAccent.copy(alpha = 0.68f),
                        topLeft = Offset(left + i * gap, h * 0.54f - barH * 0.5f),
                        size = Size(gap * 0.56f, barH),
                        cornerRadius = CornerRadius(6f, 6f)
                    )
                }
            }

            AiAutoEditVibe.RETRO_FILM -> {
                // Warm 16mm sprocket edge rails + analog halation glow + subtle grain dots
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(palette.secondaryAccent.copy(alpha = 0.36f), Color.Transparent),
                        center = Offset(w * 0.78f, h * 0.34f),
                        radius = h * 0.62f
                    ),
                    radius = h * 0.62f,
                    center = Offset(w * 0.78f, h * 0.34f)
                )
                // Film sprocket ticks along left & right edges
                val sprocketCount = 6
                for (i in 0 until sprocketCount) {
                    val y = (i + 0.3f) * (h / sprocketCount)
                    drawRoundRect(
                        color = Color(0x55FFF5DC),
                        topLeft = Offset(8f, y),
                        size = Size(8f, 11f),
                        cornerRadius = CornerRadius(2f, 2f)
                    )
                    drawRoundRect(
                        color = Color(0x55FFF5DC),
                        topLeft = Offset(w - 16f, y),
                        size = Size(8f, 11f),
                        cornerRadius = CornerRadius(2f, 2f)
                    )
                }
                // Subtle animated grain dust particles
                for (i in 0 until 14) {
                    val gx = ((i * 73f + phase * 190f) % (w - 40f)) + 20f
                    val gy = ((i * 41f + phase * 95f) % (h - 24f)) + 12f
                    drawCircle(
                        color = palette.accent.copy(alpha = 0.22f),
                        radius = 1.6f,
                        center = Offset(gx, gy)
                    )
                }
            }
        }
    }
}
