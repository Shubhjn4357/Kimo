package com.kimo.features.studio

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.kimo.core.subtitles.SubtitleRenderFrame
import com.kimo.core.subtitles.SubtitleStyleEngine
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
    onClick: (() -> Unit)? = null
) {
    val fontFamily = SubtitleStyleEngine.resolveComposeFontFamily(style.fontKey)
    val fontSize = (style.fontSizeSp * fontScaleFactor).coerceIn(10f, 34f).sp
    val secondarySize = (style.fontSizeSp * fontScaleFactor * 0.78f).coerceIn(9f, 24f).sp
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

    val containerModifier = modifier
        .graphicsLayer {
            alpha = frame.alpha.coerceIn(0f, 1f)
            scaleX = frame.scale
            scaleY = frame.scale
        }
        .clip(RoundedCornerShape(12.dp))
        .background(containerColor)
        .then(
            if (style.templateId == "brand_kit") {
                Modifier.border(
                    width = 1.dp,
                    color = accentColor.copy(alpha = 0.75f),
                    shape = RoundedCornerShape(12.dp)
                )
            } else {
                Modifier
            }
        )
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
        .padding(
            horizontal = if (bgAlpha > 0.02f) 14.dp else 8.dp,
            vertical = if (bgAlpha > 0.02f) 7.dp else 4.dp
        )

    Column(
        modifier = containerModifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        if (frame.primaryWords.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(
                    space = if (style.wordHighlightBoxColorHex != null) 5.dp else 4.dp,
                    alignment = Alignment.CenterHorizontally
                ),
                verticalArrangement = Arrangement.spacedBy(2.dp)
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
                        targetValue = if (isActive && wordBoxColorHex == null) accentColor else textColor,
                        animationSpec = tween(durationMillis = 120),
                        label = "sub_word_color_$idx"
                    )

                    Box(
                        modifier = Modifier
                            .graphicsLayer {
                                scaleX = wordScale
                                scaleY = wordScale
                            }
                            .clip(RoundedCornerShape(7.dp))
                            .background(pillColor)
                            .padding(
                                horizontal = if (isActive && wordBoxColorHex != null) 6.dp else 0.dp,
                                vertical = if (isActive && wordBoxColorHex != null) 2.dp else 0.dp
                            )
                    ) {
                        StrokedGlowWordText(
                            text = word,
                            fontFamily = fontFamily,
                            fontSize = fontSize,
                            fillColor = resolvedWordColor,
                            strokeEnabled = style.strokeEnabled,
                            strokeColor = strokeColor,
                            glowEnabled = style.glowEnabled,
                            glowColor = glowColor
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
                glowEnabled = style.glowEnabled,
                glowColor = glowColor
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
                glowEnabled = style.glowEnabled,
                glowColor = glowColor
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
    glowEnabled: Boolean,
    glowColor: Color
) {
    val shadow = when {
        glowEnabled -> Shadow(
            color = glowColor.copy(alpha = 0.92f),
            offset = Offset.Zero,
            blurRadius = 18f
        )
        strokeEnabled -> Shadow(
            color = strokeColor.copy(alpha = 0.72f),
            offset = Offset(0f, 1.5f),
            blurRadius = 3f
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
                        width = (fontSize.value * 0.24f).coerceIn(2.6f, 6.2f),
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
 * Horizontal live-animated subtitle template selector cards used in both Studio quick captions bar
 * and Subtitle Studio drawer, allowing instant one-tap apply + fine-tuned editing.
 */
@Composable
fun AnimatedSubtitleTemplateCarousel(
    selectedTemplateId: String,
    brandKit: BrandKitSpec,
    sampleText: String = "Clean cuts flow fast",
    onSelectPreset: (SubtitleTemplatePreset) -> Unit,
    onEditPresetClick: ((SubtitleTemplatePreset) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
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
    val demoCue = SubtitleCue(
        id = "demo_tpl_cue",
        startUs = 0L,
        endUs = 2_200_000L,
        originalText = sampleText.ifBlank { "Clean cuts flow fast" },
        sourceLanguage = "en"
    )
    val playheadUs = (tickerProgress * 2_200_000f).toLong().coerceIn(0L, 2_199_999L)

    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(SubtitleTemplatePreset.entries, key = { it.id }) { preset ->
            val selected = preset.id == selectedTemplateId
            val spec = SubtitleStyleEngine.presetSpec(
                preset = preset,
                brandKit = brandKit,
                preserveBurnIn = true
            )
            val frame = SubtitleStyleEngine.evaluateRenderFrame(
                cue = demoCue,
                playheadUs = playheadUs,
                style = spec,
                displayMode = SubtitleDisplayMode.ORIGINAL
            )
            val cardBorder = if (selected) {
                BorderStroke(1.8.dp, MaterialTheme.colorScheme.primary)
            } else {
                BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            }

            Surface(
                onClick = { onSelectPreset(preset) },
                shape = RoundedCornerShape(16.dp),
                color = if (selected) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.34f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
                border = cardBorder,
                modifier = Modifier
                    .width(152.dp)
                    .testTag("subtitle_template_card_${preset.id}")
            ) {
                Column(
                    modifier = Modifier.padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    // Clean atmospheric studio mini-stage showing the real animated template style
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(66.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(
                                Brush.linearGradient(
                                    colors = when (preset) {
                                        SubtitleTemplatePreset.NEON -> listOf(
                                            Color(0xFF06122B),
                                            Color(0xFF0A2454)
                                        )
                                        SubtitleTemplatePreset.HORMOZI -> listOf(
                                            Color(0xFF101815),
                                            Color(0xFF14271E)
                                        )
                                        SubtitleTemplatePreset.PODCAST -> listOf(
                                            Color(0xFF141519),
                                            Color(0xFF21242C)
                                        )
                                        else -> listOf(
                                            Color(0xFF11141D),
                                            Color(0xFF1C2232)
                                        )
                                    }
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        KimoAnimatedSubtitleOverlay(
                            frame = frame,
                            style = spec,
                            fontScaleFactor = 0.62f,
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
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "Selected template",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                            Text(
                                text = preset.label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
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
                                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                modifier = Modifier.testTag("subtitle_template_edit_${preset.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Tune,
                                    contentDescription = "Customize ${preset.label}",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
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
