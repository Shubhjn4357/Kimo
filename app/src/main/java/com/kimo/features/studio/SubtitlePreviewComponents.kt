package com.kimo.features.studio
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.EditorIcons

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kimo.core.model.BrandKitSpec
import com.kimo.core.model.SubtitleCue
import com.kimo.core.model.SubtitleStyleSpec
import com.kimo.core.subtitles.CaptionStyleCategory
import com.kimo.core.subtitles.SubtitleRenderFrame
import com.kimo.core.subtitles.SubtitleStyleEngine
import com.kimo.design.components.StudioStaggeredReveal
import com.kimo.core.subtitles.SubtitleTemplatePreset
import com.kimo.core.translation.SubtitleDisplayMode

/**
 * Shared studio-grade animated subtitle overlay supporting real outline strokes, Hormozi active-word
 * green pill highlights (#00BF49), Neon soft radial glow, clean Minimal/Podcast backdrops, and
 * spring-animated word emphasis with MP4 burn-in parity.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun KimoAnimatedSubtitleOverlay(
    frame: SubtitleRenderFrame,
    style: SubtitleStyleSpec,
    modifier: Modifier = Modifier,
    fontScaleFactor: Float = 1f,
    frameWidthPx: Float? = null,
    frameHeightPx: Float? = null,
    onClick: (() -> Unit)? = null
) {
    val density = LocalDensity.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val fontFamily = remember(style.fontKey, context) {
        SubtitleStyleEngine.resolveComposeFontFamily(style.fontKey, context)
    }
    val primarySizePx = if (frameWidthPx != null && frameHeightPx != null && frameWidthPx > 1f && frameHeightPx > 1f) {
        val minEdgePx = minOf(frameWidthPx, frameHeightPx)
        (minEdgePx * (style.fontSizeSp.coerceIn(10f, 36f) / 360f)).coerceAtLeast(6f)
    } else {
        null
    }
    val fontSize = if (primarySizePx != null) {
        with(density) { primarySizePx.toSp() }
    } else {
        (style.fontSizeSp * fontScaleFactor).coerceIn(10f, 34f).sp
    }
    val secondarySize = if (primarySizePx != null) {
        with(density) { (primarySizePx * 0.80f).coerceAtLeast(5f).toSp() }
    } else {
        (style.fontSizeSp * fontScaleFactor * 0.80f).coerceIn(9f, 24f).sp
    }
    val strokeWidthPx = if (primarySizePx != null) {
        (primarySizePx * 0.14f).coerceAtLeast(1.2f)
    } else {
        (fontSize.value * 0.22f).coerceIn(2.2f, 5.8f)
    }
    val glowBlurPx = if (primarySizePx != null) {
        (primarySizePx * 0.36f).coerceAtLeast(3f)
    } else {
        16f
    }
    val textColor = Color(style.textColorHex.toInt())
    val accentColor = Color(style.accentColorHex.toInt())
    val strokeColor = Color(style.strokeColorHex.toInt())
    val glowColor = Color(style.glowColorHex.toInt())
    val bgAlpha = style.backgroundAlpha.coerceIn(0f, 1f)
    val containerColor = if (bgAlpha > 0.02f) {
        Color(style.backgroundColorHex.toInt()).copy(alpha = bgAlpha)
    } else {
        Color.Transparent
    }

    val containerCorner = if (primarySizePx != null) {
        with(density) { (primarySizePx * 0.45f).toDp() }
    } else {
        12.dp
    }
    val containerPadH = if (primarySizePx != null) {
        with(density) { (if (bgAlpha > 0.02f) primarySizePx * 0.65f else primarySizePx * 0.28f).toDp() }
    } else {
        if (bgAlpha > 0.02f) 14.dp else 8.dp
    }
    val containerPadV = if (primarySizePx != null) {
        with(density) { (if (bgAlpha > 0.02f) primarySizePx * 0.40f else primarySizePx * 0.16f).toDp() }
    } else {
        if (bgAlpha > 0.02f) 7.dp else 4.dp
    }
    val wordSpacing = if (primarySizePx != null) {
        with(density) { (primarySizePx * if (style.wordHighlightBoxColorHex != null) 0.28f else 0.22f).toDp() }
    } else {
        if (style.wordHighlightBoxColorHex != null) 5.dp else 4.dp
    }
    val lineSpacing = if (primarySizePx != null) {
        with(density) { (primarySizePx * 0.14f).toDp() }
    } else {
        2.dp
    }
    val wordPillCorner = if (primarySizePx != null) {
        with(density) { (primarySizePx * 0.28f).toDp() }
    } else {
        7.dp
    }
    val wordPillPadH = if (primarySizePx != null) {
        with(density) { (primarySizePx * 0.24f).toDp() }
    } else {
        6.dp
    }
    val wordPillPadV = if (primarySizePx != null) {
        with(density) { (primarySizePx * 0.08f).toDp() }
    } else {
        2.dp
    }
    val maxWidthModifier = if (frameWidthPx != null && frameHeightPx != null && frameWidthPx > 1f && frameHeightPx > 1f) {
        Modifier.widthIn(max = with(density) { (frameWidthPx * 0.84f).toDp() })
    } else {
        Modifier
    }

    val containerModifier = modifier
        .then(maxWidthModifier)
        .graphicsLayer {
            alpha = frame.alpha.coerceIn(0f, 1f)
            scaleX = frame.scale
            scaleY = frame.scale
        }
        .clip(RoundedCornerShape(containerCorner))
        .background(containerColor)
        .then(
            when (style.templateId) {
                "brand_kit" -> Modifier.border(
                    width = 1.dp,
                    color = accentColor.copy(alpha = 0.75f),
                    shape = RoundedCornerShape(containerCorner)
                )
                "glass_pill", "lavender_soft" -> Modifier.border(
                    width = 0.9.dp,
                    color = Color.White.copy(alpha = 0.24f),
                    shape = RoundedCornerShape(containerCorner)
                )
                "comic_burst", "newspaper_cutout" -> Modifier.border(
                    width = 1.8.dp,
                    color = Color(0xFF0A0B0E),
                    shape = RoundedCornerShape(containerCorner)
                )
                "gold_luxe" -> Modifier.border(
                    width = 1.dp,
                    color = Color(0xFFFFD166).copy(alpha = 0.65f),
                    shape = RoundedCornerShape(containerCorner)
                )
                else -> Modifier
            }
        )
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
        .padding(
            horizontal = containerPadH,
            vertical = containerPadV
        )

    Column(
        modifier = containerModifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(lineSpacing)
    ) {
        if (frame.primaryWords.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(
                    space = wordSpacing,
                    alignment = Alignment.CenterHorizontally
                ),
                verticalArrangement = Arrangement.spacedBy(lineSpacing)
            ) {
                frame.primaryWords.forEachIndexed { idx, word ->
                    val isActive = idx == frame.activeWordIndex
                    val wordScale by animateFloatAsState(
                        targetValue = if (isActive) 1.07f else 1.0f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        ),
                        label = "sub_word_scale_$idx"
                    )
                    val wordBoxColorHex = style.wordHighlightBoxColorHex
                    val pillColor by animateColorAsState(
                        targetValue = if (isActive && wordBoxColorHex != null) {
                            Color(wordBoxColorHex.toInt())
                        } else {
                            Color.Transparent
                        },
                        animationSpec = tween(durationMillis = 120),
                        label = "sub_word_pill_$idx"
                    )
                    val resolvedWordColor by animateColorAsState(
                        targetValue = when {
                            isActive && wordBoxColorHex != null && (style.templateId == "newspaper_cutout" || style.templateId == "comic_burst") ->
                                Color.White
                            isActive && wordBoxColorHex == null -> accentColor
                            else -> textColor
                        },
                        animationSpec = tween(durationMillis = 120),
                        label = "sub_word_color_$idx"
                    )

                    Box(
                        modifier = Modifier
                            .graphicsLayer {
                                scaleX = wordScale
                                scaleY = wordScale
                            }
                            .clip(RoundedCornerShape(wordPillCorner))
                            .background(pillColor)
                            .padding(
                                horizontal = if (isActive && wordBoxColorHex != null) wordPillPadH else 0.dp,
                                vertical = if (isActive && wordBoxColorHex != null) wordPillPadV else 0.dp
                            )
                    ) {
                        StrokedGlowWordText(
                            text = word,
                            fontFamily = fontFamily,
                            fontSize = fontSize,
                            fillColor = resolvedWordColor,
                            strokeEnabled = style.strokeEnabled,
                            strokeColor = strokeColor,
                            strokeWidthPx = strokeWidthPx,
                            glowEnabled = style.glowEnabled,
                            glowColor = glowColor,
                            glowBlurPx = glowBlurPx
                        )
                    }
                }
            }
        } else {
            StrokedGlowWordText(
                text = frame.primaryLine,
                fontFamily = fontFamily,
                fontSize = fontSize,
                fillColor = textColor,
                strokeEnabled = style.strokeEnabled,
                strokeColor = strokeColor,
                strokeWidthPx = strokeWidthPx,
                glowEnabled = style.glowEnabled,
                glowColor = glowColor,
                glowBlurPx = glowBlurPx
            )
        }

        frame.secondaryLine?.takeIf { it.isNotBlank() }?.let { sec ->
            StrokedGlowWordText(
                text = sec,
                fontFamily = fontFamily,
                fontSize = secondarySize,
                fillColor = accentColor,
                strokeEnabled = style.strokeEnabled,
                strokeColor = strokeColor,
                strokeWidthPx = strokeWidthPx * 0.8f,
                glowEnabled = style.glowEnabled,
                glowColor = glowColor,
                glowBlurPx = glowBlurPx * 0.8f
            )
        }
    }
}

@Composable
private fun StrokedGlowWordText(
    text: String,
    fontFamily: FontFamily,
    fontSize: TextUnit,
    fillColor: Color,
    strokeEnabled: Boolean,
    strokeColor: Color,
    strokeWidthPx: Float,
    glowEnabled: Boolean,
    glowColor: Color,
    glowBlurPx: Float
) {
    val shadow = when {
        glowEnabled -> Shadow(
            color = glowColor.copy(alpha = 0.92f),
            offset = Offset.Zero,
            blurRadius = glowBlurPx
        )
        strokeEnabled -> Shadow(
            color = strokeColor.copy(alpha = 0.72f),
            offset = Offset(0f, 1.2f),
            blurRadius = 2.4f
        )
        else -> null
    }

    Box(contentAlignment = Alignment.Center) {
        if (strokeEnabled) {
            Text(
                text = text,
                textAlign = TextAlign.Center,
                style = TextStyle(
                    fontFamily = fontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = fontSize,
                    color = strokeColor,
                    drawStyle = Stroke(
                        width = strokeWidthPx,
                        join = StrokeJoin.Round
                    )
                )
            )
        }
        Text(
            text = text,
            textAlign = TextAlign.Center,
            style = TextStyle(
                fontFamily = fontFamily,
                fontWeight = FontWeight.ExtraBold,
                fontSize = fontSize,
                color = fillColor,
                shadow = shadow
            )
        )
    }
}

/**
 * Vertical 2-column scrollable live-animated subtitle template gallery (40+ creator styles)
 * with quantized animation frames that pause while scrolling for silky 60fps performance.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AnimatedSubtitleTemplateCarousel(
    selectedTemplateId: String,
    brandKit: BrandKitSpec,
    sampleText: String = "Clean cuts flow fast",
    onSelectPreset: (SubtitleTemplatePreset) -> Unit,
    onEditPresetClick: ((SubtitleTemplatePreset) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val gridState = rememberLazyGridState()
    val infinite = rememberInfiniteTransition(label = "subtitle_template_ticker")
    val tickerProgress by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "subtitle_template_progress"
    )
    // Quantize to ~14fps and freeze during active scrolling so 40 live cards stay 60fps smooth
    val quantizedTick = if (gridState.isScrollInProgress) 14 else (tickerProgress * 28f).toInt()
    val playheadUs = remember(quantizedTick) {
        ((quantizedTick / 28f) * 2_200_000f).toLong().coerceIn(0L, 2_199_999L)
    }
    val demoCue = remember(sampleText) {
        SubtitleCue(
            id = "demo_tpl_cue",
            startUs = 0L,
            endUs = 2_200_000L,
            originalText = sampleText.ifBlank { "Clean cuts flow fast" },
            sourceLanguage = "en"
        )
    }

    var selectedCategory by rememberSaveable { mutableStateOf(CaptionStyleCategory.ALL) }
    val filteredPresets = remember(selectedCategory) {
        SubtitleStyleEngine.presetsForCategory(selectedCategory)
    }
    val scheme = MaterialTheme.colorScheme

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Wrapping category filter chips (zero horizontal scroll)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            CaptionStyleCategory.entries.forEach { cat ->
                val active = cat == selectedCategory
                val count = if (cat == CaptionStyleCategory.ALL) {
                    SubtitleTemplatePreset.entries.size
                } else {
                    SubtitleStyleEngine.presetsForCategory(cat).size
                }
                Surface(
                    onClick = { selectedCategory = cat },
                    shape = RoundedCornerShape(10.dp),
                    color = if (active) scheme.primary else scheme.surfaceContainerHigh,
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (active) scheme.primary else scheme.outlineVariant.copy(alpha = 0.45f)
                    ),
                    modifier = Modifier.testTag("subtitle_cat_${cat.name.lowercase()}")
                ) {
                    Text(
                        text = "${cat.label} ($count)",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        color = if (active) scheme.onPrimary else scheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                    )
                }
            }
        }

        // Pure vertical 2-column scrollable caption style gallery
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            state = gridState,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 260.dp, max = 380.dp)
                .testTag("subtitle_templates_vertical_grid"),
            contentPadding = PaddingValues(vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            gridItemsIndexed(filteredPresets, key = { _, it -> it.id }) { index, preset ->
                val selected = preset.id == selectedTemplateId
                val spec = remember(preset, brandKit) {
                    SubtitleStyleEngine.presetSpec(
                        preset = preset,
                        brandKit = brandKit,
                        preserveBurnIn = true
                    )
                }
                val frame = SubtitleStyleEngine.evaluateRenderFrame(
                    cue = demoCue,
                    playheadUs = playheadUs,
                    style = spec,
                    displayMode = SubtitleDisplayMode.ORIGINAL
                )
                val cardBorder = if (selected) {
                    BorderStroke(1.8.dp, scheme.primary)
                } else {
                    BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.45f))
                }

                StudioStaggeredReveal(index = index) {
                    Surface(
                        onClick = { onSelectPreset(preset) },
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) scheme.primaryContainer.copy(alpha = 0.35f) else scheme.surfaceContainerLow,
                        border = cardBorder,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("subtitle_template_card_${preset.id}")
                    ) {
                        Column(
                            modifier = Modifier.padding(7.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(58.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(preset.stageTintHex))
                                    .border(
                                        width = 0.75.dp,
                                        color = Color.White.copy(alpha = 0.08f),
                                        shape = RoundedCornerShape(10.dp)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                KimoAnimatedSubtitleOverlay(
                                    frame = frame,
                                    style = spec,
                                    fontScaleFactor = 0.56f,
                                    modifier = Modifier.padding(horizontal = 4.dp)
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (selected) {
                                        Icon(
                                            imageVector = AppIcons.CheckCircleFilled,
                                            contentDescription = "Selected template",
                                            tint = scheme.primary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                    Text(
                                        text = preset.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) scheme.primary else scheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (onEditPresetClick != null) {
                                    Surface(
                                        onClick = {
                                            onSelectPreset(preset)
                                            onEditPresetClick(preset)
                                        },
                                        shape = RoundedCornerShape(8.dp),
                                        color = scheme.surfaceContainerHighest,
                                        modifier = Modifier.testTag("subtitle_template_edit_${preset.id}")
                                    ) {
                                        Icon(
                                            imageVector = EditorIcons.Tune,
                                            contentDescription = "Customize ${preset.label}",
                                            tint = scheme.onSurfaceVariant,
                                            modifier = Modifier
                                                .padding(4.dp)
                                                .size(13.dp)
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
