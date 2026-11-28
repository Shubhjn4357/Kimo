package com.kimo.features.templates

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.AutoAwesomeMotion
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kimo.R
import com.kimo.core.model.MotionTemplatePreset
import com.kimo.design.components.StudioBottomDrawer
import com.kimo.design.components.StudioBorderlessButton
import com.kimo.design.components.StudioExpressiveButtonGroup
import com.kimo.design.components.StudioPrimaryPillButton
import com.kimo.design.components.StudioSurfaceCard
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoPalette
import com.kimo.design.tokens.KimoSpacing
import com.kimo.design.tokens.NotoDevanagariFontFamily
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

@Composable
fun TemplatesScreen(
    presets: List<MotionTemplatePreset>,
    hapticsEnabled: Boolean,
    onUsePreset: (MotionTemplatePreset) -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val categories = remember(presets) {
        listOf("All") + presets.map { it.category }.distinct()
    }
    var selectedCategory by rememberSaveable { mutableStateOf("All") }
    var inspectedPreset by remember { mutableStateOf<MotionTemplatePreset?>(null) }

    val visiblePresets = remember(presets, selectedCategory) {
        if (selectedCategory == "All") presets else presets.filter { it.category == selectedCategory }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = KimoSpacing.md),
        contentAlignment = Alignment.TopCenter
    ) {
        val columns = if (maxWidth >= 680.dp) 2 else 1

        Column(
            modifier = Modifier
                .widthIn(max = 880.dp)
                .fillMaxSize()
        ) {
            Spacer(modifier = Modifier.height(KimoSpacing.md))
            Text(
                text = stringResource(R.string.templates_title),
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(KimoSpacing.xxs))
            Text(
                text = stringResource(R.string.templates_subtitle),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(KimoSpacing.md))

            // Material 3 Expressive connected scrollable button group (zero text wrap)
            StudioExpressiveButtonGroup(
                items = categories,
                selectedItem = selectedCategory,
                labelFor = { it },
                onSelect = { selectedCategory = it },
                scrollable = true,
                hapticsEnabled = hapticsEnabled,
                testTagPrefix = "template_category"
            )

            Spacer(modifier = Modifier.height(KimoSpacing.md))

            LazyVerticalGrid(
                columns = GridCells.Fixed(columns),
                verticalArrangement = Arrangement.spacedBy(KimoSpacing.sm),
                horizontalArrangement = Arrangement.spacedBy(KimoSpacing.sm),
                contentPadding = PaddingValues(bottom = KimoSpacing.lg),
                modifier = Modifier.fillMaxSize()
            ) {
                items(visiblePresets, key = { it.id }) { preset ->
                    StudioSurfaceCard(
                        onClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            inspectedPreset = preset
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("template_card_${preset.id}")
                    ) {
                        // Animated Live Motion Preview Stage (replaces plain text-only cards)
                        AnimatedTemplatePreview(
                            preset = preset,
                            isLarge = false,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(148.dp)
                        )

                        Spacer(modifier = Modifier.height(KimoSpacing.sm))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = preset.name,
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(KimoSpacing.xs))
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Text(
                                    text = "${preset.defaultAspect.label} • ${preset.defaultDurationSec}s",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = preset.description,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )

                        Spacer(modifier = Modifier.height(KimoSpacing.sm))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            preset.tags.forEach { tag ->
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                                ) {
                                    Text(
                                        text = tag,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(KimoSpacing.sm))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StudioBorderlessButton(
                                text = stringResource(R.string.templates_preview_label),
                                leadingIcon = Icons.Default.PlayCircleOutline,
                                onClick = { inspectedPreset = preset },
                                hapticsEnabled = hapticsEnabled,
                                testTag = "preview_preset_${preset.id}"
                            )
                            StudioBorderlessButton(
                                text = stringResource(R.string.templates_use_preset),
                                leadingIcon = Icons.Default.AutoAwesomeMotion,
                                selected = true,
                                onClick = { onUsePreset(preset) },
                                hapticsEnabled = hapticsEnabled,
                                testTag = "use_preset_${preset.id}"
                            )
                        }
                    }
                }
            }
        }
    }

    // Bottom Drawer with Selected Template Animated Preview, Details & Sticky "Use Preset" at Bottom
    val activePreset = inspectedPreset
    if (activePreset != null) {
        StudioBottomDrawer(onDismiss = { inspectedPreset = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 640.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = activePreset.category,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = activePreset.name,
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(
                        onClick = { inspectedPreset = null },
                        modifier = Modifier.testTag("template_drawer_close")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.action_cancel)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(KimoSpacing.sm))

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(KimoSpacing.sm)
                ) {
                    AnimatedTemplatePreview(
                        preset = activePreset,
                        isLarge = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp)
                    )

                    Text(
                        text = activePreset.description,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = stringResource(R.string.templates_details_heading),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(KimoSpacing.xs))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(KimoSpacing.sm)
                        ) {
                            DetailSpecBadge(
                                icon = Icons.Default.AspectRatio,
                                label = "Aspect ${activePreset.defaultAspect.label}"
                            )
                            DetailSpecBadge(
                                icon = Icons.Default.Schedule,
                                label = "${activePreset.defaultDurationSec}s Timeline"
                            )
                            DetailSpecBadge(
                                icon = Icons.Default.GraphicEq,
                                label = "Auto Noise Clean"
                            )
                        }
                        Spacer(modifier = Modifier.height(KimoSpacing.xs))
                        Text(
                            text = "Includes pre-configured Video, Overlay, Text, Subtitle, and Speech-Clean Audio tracks with OpenMotion easing curves.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(KimoSpacing.xs)
                    ) {
                        activePreset.tags.forEach { tag ->
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Text(
                                    text = tag,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(KimoSpacing.md))

                StudioPrimaryPillButton(
                    text = stringResource(R.string.templates_use_preset),
                    leadingIcon = Icons.Default.AutoAwesomeMotion,
                    onClick = {
                        inspectedPreset = null
                        onUsePreset(activePreset)
                    },
                    hapticsEnabled = hapticsEnabled,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = KimoSpacing.sm),
                    testTag = "template_drawer_use_preset"
                )
            }
        }
    }
}

@Composable
private fun DetailSpecBadge(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun AnimatedTemplatePreview(
    preset: MotionTemplatePreset,
    isLarge: Boolean,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "tpl_anim_${preset.id}")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "tpl_phase_${preset.id}"
    )
    val pulse by transition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "tpl_pulse_${preset.id}"
    )

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        KimoPalette.StudioVoid,
                        KimoPalette.StudioSurfaceElevated,
                        KimoPalette.StudioCharcoal
                    )
                )
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            when (preset.id) {
                "preset_brand_reveal" -> {
                    val scale = 0.85f + 0.25f * abs(sin(phase * PI)).toFloat()
                    val radius = minOf(w, h) * 0.22f * scale
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(KimoPalette.IceCyan.copy(alpha = 0.45f), Color.Transparent),
                            center = Offset(w * 0.5f, h * 0.42f),
                            radius = radius * 2.1f
                        ),
                        center = Offset(w * 0.5f, h * 0.42f),
                        radius = radius * 2.1f
                    )
                    drawRoundRect(
                        color = KimoPalette.IceCyan,
                        topLeft = Offset(w * 0.5f - radius, h * 0.42f - radius),
                        size = Size(radius * 2f, radius * 2f),
                        cornerRadius = CornerRadius(18f, 18f),
                        style = Stroke(width = 3.5f)
                    )
                    val barSlide = (phase * 1.4f).coerceIn(0f, 1f)
                    drawRoundRect(
                        color = KimoPalette.MintGlow.copy(alpha = 0.85f),
                        topLeft = Offset(w * 0.22f, h * 0.78f),
                        size = Size(w * 0.56f * barSlide, 10f),
                        cornerRadius = CornerRadius(5f, 5f)
                    )
                }
                "preset_ken_burns_story" -> {
                    val panX = (phase - 0.5f) * w * 0.14f
                    val panY = (0.5f - phase) * h * 0.08f
                    drawRoundRect(
                        color = KimoPalette.IceCyan.copy(alpha = 0.22f),
                        topLeft = Offset(w * 0.16f + panX, h * 0.14f + panY),
                        size = Size(w * 0.68f, h * 0.66f),
                        cornerRadius = CornerRadius(14f, 14f)
                    )
                    drawRoundRect(
                        color = KimoPalette.IceCyan.copy(alpha = 0.75f),
                        topLeft = Offset(w * 0.16f + panX, h * 0.14f + panY),
                        size = Size(w * 0.68f, h * 0.66f),
                        cornerRadius = CornerRadius(14f, 14f),
                        style = Stroke(width = 2.5f)
                    )
                    // Corner crop marks
                    drawCircle(KimoPalette.MintGlow, radius = 5f, center = Offset(w * 0.18f, h * 0.18f))
                    drawCircle(KimoPalette.MintGlow, radius = 5f, center = Offset(w * 0.82f, h * 0.82f))
                }
                "preset_product_hero" -> {
                    val sweepX = phase * w * 1.2f
                    drawCircle(
                        color = KimoPalette.LavenderAccent.copy(alpha = 0.22f),
                        radius = minOf(w, h) * 0.34f * pulse,
                        center = Offset(w * 0.5f, h * 0.48f)
                    )
                    drawLine(
                        brush = Brush.linearGradient(listOf(Color.Transparent, KimoPalette.IceCyan, Color.Transparent)),
                        start = Offset(sweepX - 40f, 0f),
                        end = Offset(sweepX + 40f, h),
                        strokeWidth = 6f
                    )
                }
                "preset_bilingual_reel", "preset_doc_interview" -> {
                    val bars = 18
                    val step = w / (bars + 2)
                    for (i in 0 until bars) {
                        val amp = 0.25f + 0.65f * abs(sin(phase * 2 * PI + i * 0.55)).toFloat()
                        val barH = h * 0.42f * amp
                        drawRoundRect(
                            color = if (i % 2 == 0) KimoPalette.MintGlow else KimoPalette.IceCyan,
                            topLeft = Offset(step * (i + 1.2f), h * 0.45f - barH / 2f),
                            size = Size(step * 0.48f, barH),
                            cornerRadius = CornerRadius(4f, 4f)
                        )
                    }
                }
                else -> {
                    val bounce = abs(sin(phase * 2 * PI)).toFloat()
                    drawRoundRect(
                        color = KimoPalette.LavenderAccent.copy(alpha = 0.28f),
                        topLeft = Offset(w * 0.18f, h * (0.28f - 0.06f * bounce)),
                        size = Size(w * 0.64f, h * 0.42f),
                        cornerRadius = CornerRadius(16f, 16f)
                    )
                }
            }
        }

        // Dynamic Animated Overlay Text / Motion Badge
        val scaleText = if (preset.id == "preset_kinetic_type" || preset.id == "preset_brand_reveal") pulse else 1f
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .graphicsLayer {
                    scaleX = scaleText
                    scaleY = scaleText
                },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            when (preset.id) {
                "preset_bilingual_reel" -> {
                    Text(
                        text = "कहानी • Story",
                        fontFamily = NotoDevanagariFontFamily,
                        style = if (isLarge) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleMedium,
                        color = KimoPalette.TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }
                "preset_kinetic_type" -> {
                    Text(
                        text = "CREATE • MOTION",
                        style = if (isLarge) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleLarge,
                        color = KimoPalette.IceCyan,
                        fontWeight = FontWeight.Bold
                    )
                }
                "preset_brand_reveal" -> {
                    Text(
                        text = "KIMO STUDIO",
                        style = if (isLarge) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
                        color = KimoPalette.TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }
                "preset_product_hero" -> {
                    Text(
                        text = "SPOTLIGHT 3D",
                        style = if (isLarge) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
                        color = KimoPalette.MintGlow,
                        fontWeight = FontWeight.Bold
                    )
                }
                "preset_doc_interview" -> {
                    Text(
                        text = "VOICE ISOLATED",
                        style = MaterialTheme.typography.labelLarge,
                        color = KimoPalette.MintGlow
                    )
                }
                else -> {
                    Text(
                        text = "KEN BURNS 24FPS",
                        style = MaterialTheme.typography.labelLarge,
                        color = KimoPalette.IceCyan
                    )
                }
            }
        }

        Surface(
            shape = CircleShape,
            color = KimoPalette.StudioVoid.copy(alpha = 0.78f),
            border = BorderStroke(1.dp, KimoPalette.IceCyan.copy(alpha = 0.35f)),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(8.dp)
        ) {
            Text(
                text = preset.category,
                style = MaterialTheme.typography.labelSmall,
                color = KimoPalette.IceCyan,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
            )
        }
    }
}
