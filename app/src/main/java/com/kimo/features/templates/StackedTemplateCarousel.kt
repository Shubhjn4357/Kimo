package com.kimo.features.templates

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import com.kimo.core.model.AspectRatioPreset
import com.kimo.core.model.DepthRevealAnimation
import com.kimo.core.model.DepthTypographySpec
import com.kimo.core.model.MotionTemplatePreset
import com.kimo.core.rendering.SubjectCutoutMaskEngine
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.design.components.resolveOnboardingPreviewDrawable
import com.kimo.design.tokens.KimoHaptics
import com.kimo.features.studio.BehindSubjectTypographyOverlay
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Computed card frame dimensions inside the stacked carousel viewport for a given aspect ratio.
 */
data class StackedCardDimensions(
    val widthDp: Float,
    val heightDp: Float,
    val aspectRatio: Float
)

/**
 * Returns the normalized width / height aspect ratio float for any [AspectRatioPreset].
 */
fun aspectRatioFloatFor(preset: AspectRatioPreset): Float {
    val w = preset.width.coerceAtLeast(1).toFloat()
    val h = preset.height.coerceAtLeast(1).toFloat()
    return (w / h).coerceIn(0.45f, 2.2f)
}

/**
 * Fits a template preview card of [aspectRatio] inside a container of [maxWidthDp] x [maxHeightDp]
 * while preserving exact aspect proportions and leaving room for stacked depth offsets.
 */
fun resolveStackedCardDimensions(
    maxWidthDp: Float,
    maxHeightDp: Float,
    aspectRatio: Float
): StackedCardDimensions {
    val safeRatio = aspectRatio.coerceIn(0.45f, 2.2f)
    val availW = (maxWidthDp - 24f).coerceAtLeast(140f)
    val availH = (maxHeightDp - 28f).coerceAtLeast(130f)
    val widthIfHeightBound = availH * safeRatio
    val finalW: Float
    val finalH: Float
    if (widthIfHeightBound <= availW) {
        finalH = availH
        finalW = widthIfHeightBound
    } else {
        finalW = availW
        finalH = (availW / safeRatio).coerceAtLeast(96f)
    }
    return StackedCardDimensions(
        widthDp = finalW,
        heightDp = finalH,
        aspectRatio = safeRatio
    )
}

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
 * Adaptive-ratio gesture-based pan-card stacked carousel for Templates.
 *
 * Every card in the stack dynamically morphs its exact frame proportions to match either
 * [selectedAspectOverride] (when a size filter is selected) or each template's own
 * [MotionTemplatePreset.defaultAspect] (`9:16`, `3:4`, `1:1`, `4:3`, `16:9`).
 * Action controls and reveal-style pills sit in a clean deck beneath the preview stage so
 * wide (`16:9`, `4:3`) and square (`1:1`) frames stay unobstructed and accurately sized.
 */
@Composable
fun StackedTemplateCardCarousel(
    presets: List<MotionTemplatePreset>,
    userPreviewModel: Any?,
    hapticsEnabled: Boolean,
    onUsePresetWithDepth: (MotionTemplatePreset, DepthTypographySpec) -> Unit,
    onInspectPreset: (MotionTemplatePreset) -> Unit,
    selectedAspectOverride: AspectRatioPreset? = null,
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

    val deckKey = remember(presets, selectedAspectOverride) {
        "${selectedAspectOverride?.name ?: "ALL"}_${presets.size}_${presets.firstOrNull()?.id.orEmpty()}"
    }
    var activeIndex by rememberSaveable(deckKey) { mutableIntStateOf(0) }
    val safeIndex = activeIndex.coerceIn(0, presets.lastIndex)
    var selectedRevealOverride by rememberSaveable { mutableStateOf<DepthRevealAnimation?>(null) }

    val dragX = remember { Animatable(0f) }

    LaunchedEffect(deckKey) {
        dragX.snapTo(0f)
    }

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
    val revealProgress = remember(loopPhase) {
        when {
            loopPhase < 0.48f -> FastOutSlowInEasing.transform(loopPhase / 0.48f)
            loopPhase < 0.90f -> 1f
            else -> 1f - ((loopPhase - 0.90f) / 0.10f) * 0.08f
        }
    }

    val activePreset = presets[safeIndex]
    val activeEffectiveAspect = selectedAspectOverride ?: activePreset.defaultAspect
    val activePresetResolved = remember(activePreset, activeEffectiveAspect) {
        if (activePreset.defaultAspect == activeEffectiveAspect) activePreset
        else activePreset.copy(defaultAspect = activeEffectiveAspect)
    }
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
        // Adaptive-aspect pan-card stack centerpiece (smoothly resizes to 9:16, 3:4, 1:1, 4:3, 16:9)
        BoxWithConstraints(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(top = 4.dp, bottom = 6.dp)
                .testTag("stacked_template_stage")
        ) {
            val stageMaxWidthDp = maxWidth.value
            val stageMaxHeightDp = maxHeight.value
            val stackDepth = minOf(3, presets.size)

            // Render back-to-front (3 visible stacked cards), each sized to its own animated aspect ratio
            for (depth in (stackDepth - 1) downTo 0) {
                val itemIdx = (safeIndex + depth) % presets.size
                val preset = presets[itemIdx]
                val isFront = depth == 0
                val cardEffectiveAspect = selectedAspectOverride ?: preset.defaultAspect
                val targetCardRatio = aspectRatioFloatFor(cardEffectiveAspect)
                val animatedCardRatio by animateFloatAsState(
                    targetValue = targetCardRatio,
                    animationSpec = spring(
                        dampingRatio = 0.82f,
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    label = "stacked_card_ratio_$depth"
                )
                val dims = resolveStackedCardDimensions(
                    maxWidthDp = stageMaxWidthDp,
                    maxHeightDp = stageMaxHeightDp,
                    aspectRatio = animatedCardRatio
                )
                val cardWidth = dims.widthDp.dp
                val cardHeight = dims.heightDp.dp
                val cardCornerRadius = if (animatedCardRatio >= 1.25f) 20.dp else 24.dp
                val swipeThresholdPx = (dims.widthDp * 0.85f).coerceAtLeast(130f)
                val dragProgress = (abs(dragX.value) / (swipeThresholdPx * 1.6f)).coerceIn(0f, 1f)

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
                val stackOffsetYDp = effectiveDepth * (if (animatedCardRatio >= 1.25f) 13f else 15f)
                val stackOffsetXDp = if (isFront) 0f else effectiveDepth * 10f * (if (dragX.value >= 0f) 1f else -1f)
                val cardAlpha = (1f - effectiveDepth * 0.16f).coerceIn(0.65f, 1f)

                val gestureModifier = if (isFront && presets.size > 1) {
                    Modifier.pointerInput(safeIndex, presets.size, cardEffectiveAspect) {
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

                val cardShape = RoundedCornerShape(cardCornerRadius)
                Box(
                    modifier = Modifier
                        .zIndex((stackDepth - depth).toFloat())
                        .width(cardWidth)
                        .height(cardHeight)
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
                            elevation = if (isFront) 18.dp else 8.dp,
                            shape = cardShape,
                            ambientColor = Color.Black,
                            spotColor = Color.Black
                        )
                        .clip(cardShape)
                        .background(Color(0xFF0D0F16))
                        .then(gestureModifier)
                        .clickable(enabled = isFront) {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onInspectPreset(activePresetResolved)
                        }
                        .testTag(if (isFront) "stacked_template_front_card" else "stacked_template_back_$depth")
                ) {
                    // LAYER 1: Full-bleed aspect-accurate visual backdrop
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
                                    0.42f to Color.Transparent,
                                    0.74f to Color.Black.copy(alpha = 0.16f),
                                    1.0f to Color(0xFF080A10).copy(alpha = 0.56f)
                                )
                            )
                    )

                    // LAYER 2 & 3: Live Behind-Subject Typography + ML Kit Cutout Subject (aligned Crop)
                    BehindSubjectTypographyOverlay(
                        spec = cardDepthSpec,
                        revealProgress = if (isFront) revealProgress else 1f,
                        foregroundCutout = if (isFront) foregroundCutout else null,
                        cutoutContentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )

                    // Top editorial badge row (reflects live card aspect ratio + index)
                    val isCustomCard = preset.id in customTemplateIds
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (isCustomCard) Color(0xFF1D4ED8).copy(alpha = 0.85f) else Color.Black.copy(alpha = 0.58f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.20f))
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            ) {
                                Icon(
                                    imageVector = if (isCustomCard) AppIcons.Sparkle else EditorIcons.Layers,
                                    contentDescription = if (isCustomCard) "Saved custom template" else "Depth cutout template",
                                    tint = if (isCustomCard) Color(0xFFFDE047) else Color(0xFF60A5FA),
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = if (isCustomCard) {
                                        "Custom • ${cardEffectiveAspect.label}"
                                    } else {
                                        "${cardEffectiveAspect.label} Cutout"
                                    },
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    modifier = Modifier.testTag(
                                        if (isFront) "stacked_template_aspect_badge" else "stacked_template_back_badge_$depth"
                                    )
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (isFront && isCustomCard && onDeleteCustomTemplate != null) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clickable {
                                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                                            onDeleteCustomTemplate(preset.id)
                                        }
                                        .testTag("stacked_template_delete_custom_${preset.id}")
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = Color.Black.copy(alpha = 0.58f),
                                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                                        modifier = Modifier.size(30.dp)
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
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = Color.Black.copy(alpha = 0.58f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
                            ) {
                                Text(
                                    text = "${safeIndex + 1} / ${presets.size}",
                                    color = Color.White.copy(alpha = 0.90f),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Dedicated control deck below the card stage so 16:9, 4:3, 1:1, 3:4, and 9:16 previews stay clear
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = activePreset.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${activeEffectiveAspect.label} • ${activePreset.category} • Swipe card to browse",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Live behind-subject reveal-style selector pills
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
                        color = if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        border = BorderStroke(
                            1.dp,
                            if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                            }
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
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = anim.label,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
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
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .clickable {
                            KimoHaptics.performPrimaryAction(view, hapticsEnabled)
                            onUsePresetWithDepth(activePresetResolved, activeDepthSpec)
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
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Use ${activeEffectiveAspect.label} Template",
                            color = MaterialTheme.colorScheme.onPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }

                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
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
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        // Bottom safe padding above navigation bar
        Spacer(modifier = Modifier.height(78.dp))
    }
}
