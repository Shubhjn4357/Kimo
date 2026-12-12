package com.kimo.features.templates

import android.graphics.Bitmap
import android.graphics.BitmapFactory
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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.EditorIcons
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import com.kimo.core.model.DepthRevealAnimation
import com.kimo.core.model.DepthTypographySpec
import com.kimo.core.model.MotionTemplatePreset
import com.kimo.core.rendering.SubjectCutoutMaskEngine
import com.kimo.design.components.resolveOnboardingPreviewDrawable
import com.kimo.design.tokens.KimoHaptics
import com.kimo.features.studio.BehindSubjectTypographyOverlay
import kotlin.math.abs
import kotlin.math.sign
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Curated behind-subject depth typography blueprint mapped to any [MotionTemplatePreset].
 */
fun deriveDepthTypographyForPreset(
    preset: MotionTemplatePreset,
    overrideReveal: DepthRevealAnimation? = null
): DepthTypographySpec {
    val hash = abs(preset.id.hashCode())
    val fonts = listOf("anton", "oswald", "syne", "playfair_display", "bebas_neue")
    val reveals = DepthRevealAnimation.entries
    val palettes = listOf(
        0xFFFFFFFFL to 0xFF60A5FAL,
        0xFFFDF2F8L to 0xFFF472B6L,
        0xFFFEF9C3L to 0xFFFACC15L,
        0xFFECFEFFL to 0xFF22D3EEL,
        0xFFF5F3FFL to 0xFFA78BFAL,
        0xFFFFF7EDL to 0xFFFB923CL
    )
    val (primaryHex, accentHex) = palettes[hash % palettes.size]
    val rawHeadline = preset.headlineSample
        .ifBlank { preset.name }
        .split(Regex("\\s+"))
        .filter { it.isNotBlank() }
        .take(3)
        .joinToString(" ")
        .uppercase()

    return DepthTypographySpec(
        enabled = true,
        headline = rawHeadline.ifBlank { "CREATE BOLD" },
        kicker = preset.category.uppercase().take(20),
        fontId = fonts[hash % fonts.size],
        revealAnimation = overrideReveal ?: reveals[hash % reveals.size],
        verticalBias = 0.27f,
        scaleFactor = 1.06f,
        letterSpacingEm = if (fonts[hash % fonts.size] == "playfair_display") 0.02f else 0.05f,
        primaryColorHex = primaryHex,
        accentColorHex = accentHex,
        cutoutOcclusionEnabled = true,
        confidenceThreshold = 0.50f,
        edgeFeather = 0.18f,
        startUs = 0L,
        endUs = 4_800_000L
    )
}

/**
 * Full-height rounded 9:16 pan-card stacked carousel for Templates.
 *
 * Swiping horizontally pans and tilts the front 9:16 card while smoothly stacking the underlying
 * cards upward/downward in depth with spring physics. The active card plays a live 3-layer
 * Behind-Subject Typography Cutout Reveal animation using on-device ML Kit Selfie Segmentation.
 */
@Composable
fun StackedTemplateCardCarousel(
    presets: List<MotionTemplatePreset>,
    userPreviewModel: Any?,
    hapticsEnabled: Boolean,
    onUsePresetWithDepth: (MotionTemplatePreset, DepthTypographySpec) -> Unit,
    onInspectPreset: (MotionTemplatePreset) -> Unit,
    customTemplateIds: Set<String> = emptySet(),
    customDepthByPresetId: Map<String, DepthTypographySpec> = emptyMap(),
    onDeleteCustomTemplate: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    if (presets.isEmpty()) return

    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val cutoutEngine = remember(context) { SubjectCutoutMaskEngine(context.applicationContext) }

    var activeIndex by rememberSaveable(presets.size) { mutableIntStateOf(0) }
    val safeIndex = activeIndex.coerceIn(0, presets.lastIndex)
    var selectedRevealOverride by rememberSaveable { mutableStateOf<DepthRevealAnimation?>(null) }

    val dragX = remember { Animatable(0f) }

    // Continuous smooth looping phase for behind-subject reveal animation on the active card
    val infinite = rememberInfiniteTransition(label = "depth_template_reveal")
    val loopPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "reveal_loop"
    )
    // 0.00..0.48 -> smooth animate in, 0.48..0.88 -> crisp editorial hold, 0.88..1.00 -> gentle breathe
    val revealProgress = remember(loopPhase) {
        when {
            loopPhase < 0.48f -> FastOutSlowInEasing.transform(loopPhase / 0.48f)
            loopPhase < 0.90f -> 1f
            else -> 1f - ((loopPhase - 0.90f) / 0.10f) * 0.08f
        }
    }

    val activePreset = presets[safeIndex]
    val activeDepthSpec = remember(activePreset.id, selectedRevealOverride, customDepthByPresetId) {
        val savedCustom = customDepthByPresetId[activePreset.id]
        if (savedCustom != null && savedCustom.enabled) {
            if (selectedRevealOverride != null) savedCustom.copy(revealAnimation = selectedRevealOverride!!)
            else savedCustom
        } else {
            deriveDepthTypographyForPreset(activePreset, selectedRevealOverride)
        }
    }

    // Extract foreground subject cutout asynchronously for the active preview card
    val activeFallbackRes = remember(activePreset.id) {
        resolveOnboardingPreviewDrawable(abs(activePreset.id.hashCode()))
    }
    var foregroundCutout by remember(activePreset.id, userPreviewModel) {
        mutableStateOf<Bitmap?>(null)
    }
    LaunchedEffect(activePreset.id, userPreviewModel, activeFallbackRes) {
        foregroundCutout = null
        val extracted = withContext(Dispatchers.Default) {
            val userUri = userPreviewModel?.toString()?.takeIf { it.isNotBlank() }
            if (userUri != null && (userUri.startsWith("content://") || userUri.startsWith("file://") || userUri.startsWith("/"))) {
                val isVideo = userUri.lowercase().let { it.endsWith(".mp4") || it.endsWith(".mov") || it.contains("video") }
                cutoutEngine.extractForegroundCutoutFromMedia(
                    uriString = userUri,
                    localPath = if (userUri.startsWith("/")) userUri else null,
                    isImage = !isVideo,
                    timestampUs = 500_000L,
                    maxDimension = 340
                )
            } else {
                val bmp = runCatching {
                    val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
                    BitmapFactory.decodeResource(context.resources, activeFallbackRes, opts)
                }.getOrNull()
                if (bmp != null) {
                    try {
                        cutoutEngine.extractForegroundCutout(bmp)
                    } finally {
                        if (!bmp.isRecycled) bmp.recycle()
                    }
                } else {
                    null
                }
            }
        }
        foregroundCutout = extracted
    }

    fun stepCard(direction: Int) {
        if (presets.size <= 1) return
        scope.launch {
            val targetX = if (direction > 0) -900f else 900f
            dragX.animateTo(
                targetValue = targetX,
                animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing)
            )
            activeIndex = (safeIndex + direction + presets.size) % presets.size
            dragX.snapTo(0f)
            KimoHaptics.performSnapTick(view, hapticsEnabled)
        }
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .fillMaxSize()
            .testTag("stacked_template_carousel")
    ) {
        // Full-height 9:16 pan-card stack centerpiece
        BoxWithConstraints(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(top = 4.dp, bottom = 10.dp)
        ) {
            val cardMaxHeight = (maxHeight - 28.dp).coerceAtLeast(260.dp)
            val cardWidthFromHeight = cardMaxHeight * (9f / 16f)
            val cardWidth = minOf(maxWidth - 28.dp, cardWidthFromHeight).coerceAtLeast(180.dp)
            val swipeThresholdPx = (cardWidth.value * 0.9f).coerceAtLeast(140f)
            val dragProgress = (abs(dragX.value) / (swipeThresholdPx * 1.6f)).coerceIn(0f, 1f)

            // Render back-to-front (3 visible stacked cards)
            val stackDepth = minOf(3, presets.size)
            for (depth in (stackDepth - 1) downTo 0) {
                val itemIdx = (safeIndex + depth) % presets.size
                val preset = presets[itemIdx]
                val isFront = depth == 0
                val cardDepthSpec = if (isFront) {
                    activeDepthSpec
                } else {
                    remember(preset.id, customDepthByPresetId) {
                        customDepthByPresetId[preset.id]?.takeIf { it.enabled }
                            ?: deriveDepthTypographyForPreset(preset)
                    }
                }
                val fallbackRes = remember(preset.id) {
                    resolveOnboardingPreviewDrawable(abs(preset.id.hashCode()))
                }

                // Smoothly lift stacked background cards up as front card pans away
                val effectiveDepth = (depth.toFloat() - dragProgress).coerceAtLeast(0f)
                val cardScale = 1f - (effectiveDepth * 0.062f)
                val stackOffsetYDp = effectiveDepth * 16f
                val stackOffsetXDp = if (isFront) 0f else effectiveDepth * 10f * (if (dragX.value >= 0f) 1f else -1f)
                val cardAlpha = (1f - effectiveDepth * 0.16f).coerceIn(0.65f, 1f)

                val gestureModifier = if (isFront && presets.size > 1) {
                    Modifier.pointerInput(safeIndex, presets.size) {
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                val current = dragX.value
                                if (abs(current) > swipeThresholdPx) {
                                    val dir = if (current < 0f) 1 else -1
                                    stepCard(dir)
                                } else {
                                    scope.launch {
                                        dragX.animateTo(
                                            targetValue = 0f,
                                            animationSpec = spring(
                                                dampingRatio = 0.78f,
                                                stiffness = Spring.StiffnessMedium
                                            )
                                        )
                                    }
                                }
                            },
                            onDragCancel = {
                                scope.launch {
                                    dragX.animateTo(
                                        targetValue = 0f,
                                        animationSpec = spring(
                                            dampingRatio = 0.82f,
                                            stiffness = Spring.StiffnessMedium
                                        )
                                    )
                                }
                            },
                            onHorizontalDrag = { _, dragAmount ->
                                scope.launch {
                                    dragX.snapTo(dragX.value + dragAmount)
                                }
                            }
                        )
                    }
                } else {
                    Modifier
                }

                Box(
                    modifier = Modifier
                        .zIndex((stackDepth - depth).toFloat())
                        .width(cardWidth)
                        .aspectRatio(9f / 16f)
                        .graphicsLayer {
                            if (isFront) {
                                translationX = dragX.value
                                translationY = -abs(dragX.value) * 0.04f
                                rotationZ = (dragX.value / 42f).coerceIn(-8.5f, 8.5f)
                            } else {
                                translationX = stackOffsetXDp.dp.toPx()
                                translationY = stackOffsetYDp.dp.toPx()
                                scaleX = cardScale
                                scaleY = cardScale
                                alpha = cardAlpha
                            }
                        }
                        .shadow(
                            elevation = if (isFront) 20.dp else 8.dp,
                            shape = RoundedCornerShape(28.dp),
                            ambientColor = Color.Black,
                            spotColor = Color.Black
                        )
                        .clip(RoundedCornerShape(28.dp))
                        .background(Color(0xFF0D0F16))
                        .then(gestureModifier)
                        .clickable(enabled = isFront) {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onInspectPreset(preset)
                        }
                        .testTag(if (isFront) "stacked_template_front_card" else "stacked_template_back_$depth")
                ) {
                    // LAYER 1: Full-bleed 9:16 visual backdrop
                    if (userPreviewModel != null) {
                        AsyncImage(
                            model = userPreviewModel,
                            contentDescription = preset.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Image(
                            painter = painterResource(id = fallbackRes),
                            contentDescription = preset.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    // Subtle studio vignette for legibility
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0.0f to Color.Black.copy(alpha = 0.28f),
                                    0.38f to Color.Transparent,
                                    0.66f to Color.Black.copy(alpha = 0.18f),
                                    1.0f to Color(0xFF080A10).copy(alpha = 0.90f)
                                )
                            )
                    )

                    // LAYER 2 & 3: Live Behind-Subject Typography + ML Kit Cutout Subject
                    BehindSubjectTypographyOverlay(
                        spec = cardDepthSpec,
                        revealProgress = if (isFront) revealProgress else 1f,
                        foregroundCutout = if (isFront) foregroundCutout else null,
                        modifier = Modifier.fillMaxSize()
                    )

                    // Top editorial badge row
                    val isCustomCard = preset.id in customTemplateIds
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 14.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (isCustomCard) Color(0xFF1D4ED8).copy(alpha = 0.85f) else Color.Black.copy(alpha = 0.56f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.20f))
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Icon(
                                    imageVector = if (isCustomCard) AppIcons.Sparkle else EditorIcons.Layers,
                                    contentDescription = if (isCustomCard) "Saved custom template" else "Depth cutout template",
                                    tint = if (isCustomCard) Color(0xFFFDE047) else Color(0xFF60A5FA),
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = if (isCustomCard) "Custom" else "9:16 Cutout",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (isFront && isCustomCard && onDeleteCustomTemplate != null) {
                                Surface(
                                    shape = CircleShape,
                                    color = Color.Black.copy(alpha = 0.58f),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                                            onDeleteCustomTemplate(preset.id)
                                        }
                                        .testTag("stacked_template_delete_custom_${preset.id}")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = AppIcons.Delete,
                                            contentDescription = "Delete custom template",
                                            tint = Color(0xFFFCA5A5),
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = Color.Black.copy(alpha = 0.56f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
                            ) {
                                Text(
                                    text = "${safeIndex + 1} / ${presets.size}",
                                    color = Color.White.copy(alpha = 0.88f),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }

                    // Bottom card info + live reveal-style pills + primary Use CTA
                    if (isFront) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 16.dp)
                        ) {
                            Text(
                                text = preset.name,
                                color = Color.White,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${preset.category} • Swipe card left/right to stack",
                                color = Color.White.copy(alpha = 0.76f),
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )

                            // Live reveal-style selector pills right on the 9:16 card
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                            ) {
                                DepthRevealAnimation.entries.forEach { anim ->
                                    val selected = activeDepthSpec.revealAnimation == anim
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (selected) Color.White else Color.White.copy(alpha = 0.12f),
                                        border = BorderStroke(
                                            1.dp,
                                            if (selected) Color.White else Color.White.copy(alpha = 0.18f)
                                        ),
                                        modifier = Modifier
                                            .heightIn(min = 34.dp)
                                            .clip(RoundedCornerShape(999.dp))
                                            .clickable {
                                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                                selectedRevealOverride = anim
                                            }
                                            .testTag("depth_reveal_pill_${anim.name.lowercase()}")
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        ) {
                                            Text(
                                                text = anim.label,
                                                color = if (selected) Color(0xFF0A0C12) else Color.White,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(Modifier.height(2.dp))

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = Color.White.copy(alpha = 0.14f),
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .clickable { stepCard(-1) }
                                        .testTag("stacked_template_prev_btn")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = AppIcons.Back,
                                            contentDescription = "Previous template card",
                                            tint = Color.White
                                        )
                                    }
                                }

                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = Color.White,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .clickable {
                                            KimoHaptics.performPrimaryAction(view, hapticsEnabled)
                                            onUsePresetWithDepth(preset, activeDepthSpec)
                                        }
                                        .testTag("stacked_template_use_btn")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                                    ) {
                                        Icon(
                                            imageVector = AppIcons.Sparkle,
                                            contentDescription = null,
                                            tint = Color(0xFF0B0E14),
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = "Use Cutout Template",
                                            color = Color(0xFF0B0E14),
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1
                                        )
                                    }
                                }

                                Surface(
                                    shape = CircleShape,
                                    color = Color.White.copy(alpha = 0.14f),
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .clickable { stepCard(1) }
                                        .testTag("stacked_template_next_btn")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = AppIcons.Forward,
                                            contentDescription = "Next template card",
                                            tint = Color.White
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Bottom safe padding above navigation bar
        Spacer(modifier = Modifier.height(82.dp))
    }
}
