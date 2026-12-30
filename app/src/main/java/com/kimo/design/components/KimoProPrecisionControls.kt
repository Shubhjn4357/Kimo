package com.kimo.design.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.kimo.R
import com.kimo.core.color.ColorGradingEngine
import com.kimo.core.model.ColorGradeSpec
import com.kimo.core.rendering.HardwarePreviewBuffer
import com.kimo.core.ui.icons.AppIcons
import com.kimo.design.tokens.JetBrainsMonoFontFamily
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoPalette
import com.kimo.design.tokens.LocalKimoMotion
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private val PRO_CRIMSON_ACTIVE = KimoPalette.HardwareRed
private val PRO_TILE_FROSTED = KimoPalette.CameraTrayIndicator.copy(alpha = 0.80f)
private val PRO_SLIDER_BG = Color.Black

private val ONBOARDING_PREVIEW_DRAWABLES = listOf(
    R.drawable.img_onboarding_hero,
    R.drawable.img_onboarding_pose_camera,
    R.drawable.img_onboarding_pose_effects
)

fun resolveOnboardingPreviewDrawable(seedIndex: Int): Int {
    val safeIndex = ((seedIndex % ONBOARDING_PREVIEW_DRAWABLES.size) + ONBOARDING_PREVIEW_DRAWABLES.size) % ONBOARDING_PREVIEW_DRAWABLES.size
    return ONBOARDING_PREVIEW_DRAWABLES[safeIndex]
}

/**
 * GPU-rendered preview frame:
 * 1) Live camera / video player `ImageBitmap` filtered on GPU via ColorFilter.colorMatrix
 * 2) Active clip `previewModel` (File/Uri/ImageBitmap) filtered on GPU via ColorFilter.colorMatrix
 * 3) Bundled onboarding preview photography filtered via GPU ColorFilter + blur when live media is absent
 * 4) Procedural GPU studio canvas if fallbackDrawableRes is explicitly null
 */
@Composable
fun KimoGpuFilteredPreviewFrame(
    gradeSpec: ColorGradeSpec,
    contentDescription: String,
    modifier: Modifier = Modifier,
    liveBitmap: ImageBitmap? = null,
    liveBitmapProvider: (() -> ImageBitmap?)? = null,
    previewModel: Any? = null,
    accentHintColor: Color? = null,
    blurRadius: Dp = 0.dp,
    grainAmount: Float = 0f,
    fallbackDrawableRes: Int? = R.drawable.img_onboarding_hero
) {
    val context = LocalContext.current
    val colorFilter = remember(gradeSpec) {
        HardwarePreviewBuffer.getOrBuildColorFilter(gradeSpec)
    }
    val vignetteAlpha = (gradeSpec.vignette * 0.65f).coerceIn(0f, 0.7f)
    val softHazeAlpha = (blurRadius.value * 0.09f).coerceIn(0f, 0.32f)
    val streamBitmap = if (liveBitmapProvider == null) liveBitmap else null
    val rawBitmap = streamBitmap ?: (previewModel as? ImageBitmap)
    val resolvedBitmap = rawBitmap?.takeUnless {
        runCatching { it.asAndroidBitmap().isRecycled }.getOrDefault(false)
    }
    val resolvedAsyncModel = previewModel.takeUnless { it is ImageBitmap }
    val boundedAsyncRequest = remember(resolvedAsyncModel, fallbackDrawableRes, context) {
        val dataModel: Any? = resolvedAsyncModel ?: fallbackDrawableRes
        dataModel?.let { model ->
            ImageRequest.Builder(context)
                .data(model)
                .size(144, 180)
                .allowHardware(false)
                .crossfade(false)
                .build()
        }
    }

    Box(modifier = modifier.background(KimoPalette.StudioSurface)) {
        when {
            liveBitmapProvider != null -> {
                // Draw-phase-only Canvas reads liveBitmapProvider() inside onDraw so 10fps camera tile updates
                // never trigger Compose recomposition of filter/effect LazyRow items during fast swiping.
                if (boundedAsyncRequest != null) {
                    AsyncImage(
                        model = boundedAsyncRequest,
                        contentDescription = contentDescription,
                        contentScale = ContentScale.Crop,
                        colorFilter = colorFilter,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val bmp = liveBitmapProvider() ?: return@Canvas
                    if (runCatching { bmp.asAndroidBitmap().isRecycled }.getOrDefault(false)) return@Canvas
                    val bw = bmp.width
                    val bh = bmp.height
                    if (bw <= 0 || bh <= 0 || size.width <= 1f || size.height <= 1f) return@Canvas
                    val dstAspect = size.width / size.height
                    val srcAspect = bw.toFloat() / bh.toFloat()
                    val srcW: Int
                    val srcH: Int
                    val srcX: Int
                    val srcY: Int
                    if (srcAspect > dstAspect) {
                        srcH = bh
                        srcW = (bh * dstAspect).toInt().coerceIn(1, bw)
                        srcX = ((bw - srcW) / 2).coerceAtLeast(0)
                        srcY = 0
                    } else {
                        srcW = bw
                        srcH = (bw / dstAspect).toInt().coerceIn(1, bh)
                        srcX = 0
                        srcY = ((bh - srcH) / 2).coerceAtLeast(0)
                    }
                    runCatching {
                        drawImage(
                            image = bmp,
                            srcOffset = androidx.compose.ui.unit.IntOffset(srcX, srcY),
                            srcSize = androidx.compose.ui.unit.IntSize(srcW, srcH),
                            dstSize = androidx.compose.ui.unit.IntSize(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1)),
                            colorFilter = colorFilter
                        )
                    }
                }
            }
            resolvedBitmap != null -> {
                Image(
                    bitmap = resolvedBitmap,
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Crop,
                    colorFilter = colorFilter,
                    modifier = Modifier.fillMaxSize()
                )
            }
            boundedAsyncRequest != null -> {
                AsyncImage(
                    model = boundedAsyncRequest,
                    contentDescription = contentDescription,
                    contentScale = ContentScale.Crop,
                    colorFilter = colorFilter,
                    modifier = Modifier.fillMaxSize()
                )
            }
            else -> {
                KimoGpuStudioReferenceCanvas(
                    gradeSpec = gradeSpec,
                    accentHintColor = accentHintColor,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        if (softHazeAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.White.copy(alpha = softHazeAlpha))
            )
        }

        if (vignetteAlpha > 0.04f || grainAmount > 0.02f) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                if (vignetteAlpha > 0.04f) {
                    val radialRadius = (size.maxDimension * 0.72f).coerceAtLeast(1f)
                    drawRect(
                        brush = Brush.radialGradient(
                            colorStops = arrayOf(
                                0.0f to Color.Transparent,
                                0.56f to Color.Transparent,
                                1.0f to Color.Black.copy(alpha = (vignetteAlpha * 0.42f).coerceIn(0f, 0.42f))
                            ),
                            center = center,
                            radius = radialRadius
                        )
                    )
                }
                if (grainAmount > 0.02f) {
                    val alpha = (grainAmount * 0.18f).coerceIn(0f, 0.22f)
                    val light = Color.White.copy(alpha = alpha)
                    val dark = Color.Black.copy(alpha = alpha)
                    for (i in 0 until 12) {
                        val nx = ((i * 73 + 19) % 100) / 100f
                        val ny = ((i * 41 + 37) % 100) / 100f
                        drawCircle(
                            color = if (i % 2 == 0) light else dark,
                            radius = 1.15f,
                            center = Offset(nx * size.width, ny * size.height)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Pure GPU-evaluated tonal studio scene (sky, warm skin-tone sphere, sunlit ridge, shadow floor)
 * driven directly by ColorGradingEngine.computeColorMatrixArray — zero raster placeholder assets.
 */
@Composable
fun KimoGpuStudioReferenceCanvas(
    gradeSpec: ColorGradeSpec,
    accentHintColor: Color? = null,
    modifier: Modifier = Modifier
) {
    val m = remember(gradeSpec) { ColorGradingEngine.computeColorMatrixArray(gradeSpec) }
    fun gradeColor(base: Color): Color {
        val r = (m[0] * base.red + m[1] * base.green + m[2] * base.blue + m[4] / 255f).coerceIn(0f, 1f)
        val g = (m[5] * base.red + m[6] * base.green + m[7] * base.blue + m[9] / 255f).coerceIn(0f, 1f)
        val b = (m[10] * base.red + m[11] * base.green + m[12] * base.blue + m[14] / 255f).coerceIn(0f, 1f)
        return Color(r, g, b, base.alpha)
    }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 1f || h <= 1f) return@Canvas
        val topSky = gradeColor(accentHintColor ?: Color(0xFF3F6584))
        val midHorizon = gradeColor(Color(0xFFD9AE7E))
        val skinKey = gradeColor(Color(0xFFE7B690))
        val tealAccent = gradeColor(Color(0xFF2A7F8A))
        val crimsonAccent = gradeColor(Color(0xFFC44D56))
        val ridgeColor = gradeColor(Color(0xFF283440))
        val deepShadow = gradeColor(Color(0xFF151C24))

        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(topSky, midHorizon),
                startY = 0f,
                endY = (h * 0.68f).coerceAtLeast(1f)
            ),
            size = Size(w, h * 0.68f)
        )
        // Warm skin/sun calibration sphere
        val orbRadius = (h * 0.28f).coerceAtLeast(1f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(skinKey, midHorizon.copy(alpha = 0.0f)),
                center = Offset(w * 0.68f, h * 0.34f),
                radius = orbRadius
            ),
            radius = orbRadius,
            center = Offset(w * 0.68f, h * 0.34f)
        )
        // Subtle color-checker swatches in mid-ground
        drawRoundRect(
            color = tealAccent.copy(alpha = 0.72f),
            topLeft = Offset(w * 0.14f, h * 0.36f),
            size = Size(w * 0.18f, h * 0.20f),
            cornerRadius = CornerRadius(4f, 4f)
        )
        drawRoundRect(
            color = crimsonAccent.copy(alpha = 0.75f),
            topLeft = Offset(w * 0.36f, h * 0.42f),
            size = Size(w * 0.16f, h * 0.16f),
            cornerRadius = CornerRadius(4f, 4f)
        )
        // Mountain silhouette
        val ridge = Path().apply {
            moveTo(0f, h * 0.68f)
            lineTo(w * 0.32f, h * 0.48f)
            lineTo(w * 0.60f, h * 0.64f)
            lineTo(w * 0.86f, h * 0.52f)
            lineTo(w, h * 0.64f)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(path = ridge, color = ridgeColor)
        drawRect(
            color = deepShadow,
            topLeft = Offset(0f, h * 0.74f),
            size = Size(w, h * 0.26f)
        )
    }
}

/**
 * Precision dark-chrome ruler slider with the app-wide signature horizontal pill thumb:
 * - Uppercase monospace label left, numeric readout centered
 * - Shaded horizontal gradient bar with bottom hairline + expanding horizontal pill thumb
 * - Supports both unipolar (0..100) and center-anchored bipolar (-100..+100) ranges
 */
@Composable
fun KimoPrecisionRulerSlider(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    bipolar: Boolean = false,
    accentFillColor: Color = KimoPalette.PrecisionSliderFill,
    hapticsEnabled: Boolean = true,
    onBeginEdit: (() -> Unit)? = null,
    testTag: String = "precision_ruler_slider"
) {
    val view = LocalView.current
    val reducedMotion = LocalKimoMotion.current.reducedMotion
    val latestOnChange by rememberUpdatedState(onValueChange)
    val latestOnBegin by rememberUpdatedState(onBeginEdit)
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f)
    val safeValue = value.takeIf { it.isFinite() } ?: valueRange.start
    val norm = ((safeValue - valueRange.start) / span).let { if (it.isFinite()) it else 0f }.coerceIn(0f, 1f)
    var isInteracting by remember { mutableStateOf(false) }
    val expandFraction by animateFloatAsState(
        targetValue = if (isInteracting) 1f else 0f,
        animationSpec = if (reducedMotion) snap() else spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "precision_slider_thumb_expand"
    )

    fun mapPxToValue(xPx: Float, widthPx: Float, padPx: Float): Float {
        val usable = (widthPx - padPx * 2f).coerceAtLeast(1f)
        val f = ((xPx - padPx) / usable).coerceIn(0f, 1f)
        val raw = valueRange.start + f * span
        return if (bipolar && abs(raw) < span * 0.025f) 0f else raw
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(PRO_SLIDER_BG)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag(testTag),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = label.uppercase(Locale.US),
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 12.sp,
                letterSpacing = 1.4.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White.copy(alpha = 0.92f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.CenterStart)
            )
            Text(
                text = valueText,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 13.sp,
                letterSpacing = 0.6.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        val latestNorm by rememberUpdatedState(norm)
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp)
                .pointerInput(valueRange, bipolar) {
                    val padPx = 14.dp.toPx()
                    val thumbHitHalfWidth = 28.dp.toPx()
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val usable = (size.width.toFloat() - padPx * 2f).coerceAtLeast(1f)
                        val thumbX = (padPx + latestNorm * usable).coerceIn(padPx, padPx + usable)
                        if (abs(down.position.x - thumbX) > thumbHitHalfWidth) {
                            return@awaitEachGesture
                        }
                        val grabOffsetX = down.position.x - thumbX
                        var lastTickBucket = (latestNorm * 20f).roundToInt()
                        var dragged = false
                        down.consume()
                        isInteracting = true
                        latestOnBegin?.invoke()
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                isInteracting = false
                                break
                            }
                            if (abs(change.position.x - down.position.x) > viewConfiguration.touchSlop * 0.25f) {
                                dragged = true
                            }
                            if (dragged) {
                                change.consume()
                                val next = mapPxToValue(change.position.x - grabOffsetX, size.width.toFloat(), padPx)
                                val bucket = (((next - valueRange.start) / span) * 20f).roundToInt()
                                if (bucket != lastTickBucket) {
                                    lastTickBucket = bucket
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                }
                                latestOnChange(next)
                            }
                        }
                        isInteracting = false
                    }
                }
        ) {
            if (size.width <= 1f || size.height <= 1f) return@Canvas
            val t = expandFraction.coerceIn(0f, 1f)
            val padX = 14.dp.toPx()
            val usableW = (size.width - padX * 2f).coerceAtLeast(1f)
            val centerY = size.height * 0.46f
            val baseTrackH = 6.dp.toPx()
            val barH = baseTrackH + 3.dp.toPx() * t
            val barTop = centerY - barH / 2f
            val thumbX = (padX + norm * usableW).coerceIn(padX, padX + usableW)

            // Base subtle shaded rail
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.08f),
                        Color.White.copy(alpha = 0.20f),
                        Color.White.copy(alpha = 0.08f)
                    ),
                    startX = padX,
                    endX = padX + usableW
                ),
                topLeft = Offset(padX, barTop),
                size = Size(usableW, barH),
                cornerRadius = CornerRadius(barH / 2f, barH / 2f)
            )

            // Active shaded gradient fill
            if (bipolar) {
                val centerX = padX + usableW * 0.5f
                val left = minOf(centerX, thumbX)
                val fillW = abs(thumbX - centerX)
                if (fillW > 1f) {
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.28f),
                                Color.White.copy(alpha = 0.62f)
                            ),
                            startX = left,
                            endX = left + fillW
                        ),
                        topLeft = Offset(left, barTop),
                        size = Size(fillW, barH),
                        cornerRadius = CornerRadius(barH / 2f, barH / 2f)
                    )
                }
                // Center neutral notch
                drawLine(
                    color = Color.White.copy(alpha = 0.60f),
                    start = Offset(centerX, barTop - 2.dp.toPx()),
                    end = Offset(centerX, barTop + barH + 2.dp.toPx()),
                    strokeWidth = 1.4.dp.toPx(),
                    cap = StrokeCap.Round
                )
            } else {
                val fillW = (thumbX - padX).coerceAtLeast(0f)
                if (fillW > 1f) {
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                accentFillColor.copy(alpha = 0.35f),
                                accentFillColor.copy(alpha = 0.92f)
                            ),
                            startX = padX,
                            endX = thumbX.coerceAtLeast(padX + 1f)
                        ),
                        topLeft = Offset(padX, barTop),
                        size = Size(fillW, barH),
                        cornerRadius = CornerRadius(barH / 2f, barH / 2f)
                    )
                }
            }

            // Crisp bottom baseline hairline
            val baselineY = centerY + barH / 2f + 4.dp.toPx()
            drawLine(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.08f),
                        Color.White.copy(alpha = 0.70f),
                        Color.White.copy(alpha = 0.08f)
                    ),
                    startX = padX,
                    endX = padX + usableW
                ),
                start = Offset(padX, baselineY),
                end = Offset(padX + usableW, baselineY),
                strokeWidth = 1.dp.toPx()
            )

            // App-wide signature horizontal pill thumb (unified with StudioSlider)
            val thumbScale = 1f + 0.26f * t
            val thumbW = 22.dp.toPx() * thumbScale
            val thumbH = 10.dp.toPx() * thumbScale

            if (t > 0.02f) {
                val glowPad = 4.dp.toPx() * t
                drawRoundRect(
                    color = PRO_CRIMSON_ACTIVE.copy(alpha = 0.26f * t),
                    topLeft = Offset(thumbX - thumbW / 2f - glowPad, centerY - thumbH / 2f - glowPad),
                    size = Size(thumbW + glowPad * 2f, thumbH + glowPad * 2f),
                    cornerRadius = CornerRadius((thumbH + glowPad * 2f) / 2f, (thumbH + glowPad * 2f) / 2f)
                )
            }

            val ringPad = 2.dp.toPx()
            drawRoundRect(
                color = PRO_SLIDER_BG,
                topLeft = Offset(thumbX - thumbW / 2f - ringPad, centerY - thumbH / 2f - ringPad),
                size = Size(thumbW + ringPad * 2f, thumbH + ringPad * 2f),
                cornerRadius = CornerRadius((thumbH + ringPad * 2f) / 2f, (thumbH + ringPad * 2f) / 2f)
            )

            drawRoundRect(
                color = PRO_CRIMSON_ACTIVE,
                topLeft = Offset(thumbX - thumbW / 2f, centerY - thumbH / 2f),
                size = Size(thumbW, thumbH),
                cornerRadius = CornerRadius(thumbH / 2f, thumbH / 2f)
            )

            val sheenW = thumbW * 0.44f
            val sheenH = (1.5f + 0.5f * t).dp.toPx()
            drawRoundRect(
                color = Color.White.copy(alpha = 0.80f),
                topLeft = Offset(thumbX - sheenW / 2f, centerY - sheenH / 2f),
                size = Size(sheenW, sheenH),
                cornerRadius = CornerRadius(sheenH / 2f, sheenH / 2f)
            )
        }
    }
}

data class ProFilterItem(
    val id: String,
    val name: String,
    val monogram: String,
    val gradeSpec: ColorGradeSpec,
    val tintColor: Color,
    val isNone: Boolean = false,
    val isFavorite: Boolean = false
)

/**
 * Nothing/Leica-inspired live GPU Filter Strip modeled directly after Ref 1:
 * - Leading translucent `\` None card
 * - Rounded-square cards with live GPU-filtered camera/video frame on top + colored monogram band (`LE`, `DI`, `DV`, `ST`) + dot
 * - Crisp white outer ring on the selected filter
 */
@Composable
fun KimoProFilterStrip(
    items: List<ProFilterItem>,
    selectedId: String,
    onSelect: (ProFilterItem) -> Unit,
    modifier: Modifier = Modifier,
    liveBitmap: ImageBitmap? = null,
    liveBitmapProvider: (() -> ImageBitmap?)? = null,
    previewModel: Any? = null,
    onToggleFavorite: ((ProFilterItem) -> Unit)? = null,
    hapticsEnabled: Boolean = true,
    centerSnapEnabled: Boolean = true,
    testTagPrefix: String = "pro_filter"
) {
    val view = LocalView.current
    val reducedMotion = LocalKimoMotion.current.reducedMotion
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val latestOnSelect by rememberUpdatedState(onSelect)
    val latestItems by rememberUpdatedState(items)

    val initialIndex = remember(items, selectedId) {
        items.indexOfFirst { it.id == selectedId }.coerceAtLeast(0)
    }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialIndex)
    val flingBehavior = rememberSnapFlingBehavior(lazyListState = listState)

    // Determine centered index inside viewport without triggering sheet recomposition during scroll
    val centeredIndex by remember(listState) {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val visible = layoutInfo.visibleItemsInfo
            if (visible.isEmpty()) return@derivedStateOf -1
            val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2
            visible.minByOrNull { item ->
                abs((item.offset + item.size / 2) - viewportCenter)
            }?.index ?: -1
        }
    }

    // Track user-driven scroll crossing center threshold -> tactile TextHandleMove tick + select filter
    var programmaticScroll by remember { mutableStateOf(false) }
    LaunchedEffect(centeredIndex, listState.isScrollInProgress) {
        if (!centerSnapEnabled) return@LaunchedEffect
        val idx = centeredIndex
        if (idx in latestItems.indices && listState.isScrollInProgress && !programmaticScroll) {
            val target = latestItems[idx]
            if (target.id != selectedId) {
                if (hapticsEnabled) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                latestOnSelect(target)
            }
        }
    }

    // Keep carousel centered when selectedId changes externally (category change, reset, or tap)
    LaunchedEffect(selectedId, items.size) {
        if (!centerSnapEnabled || items.isEmpty()) return@LaunchedEffect
        val targetIndex = items.indexOfFirst { it.id == selectedId }
        if (targetIndex in items.indices && targetIndex != centeredIndex && !listState.isScrollInProgress) {
            programmaticScroll = true
            runCatching { listState.animateScrollToItem(targetIndex) }
            programmaticScroll = false
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val tileWidthDp = 72.dp
        val tileHeightDp = 84.dp
        val sidePad = if (centerSnapEnabled) {
            ((maxWidth - tileWidthDp) / 2f).coerceAtLeast(12.dp)
        } else {
            2.dp
        }

        LazyRow(
            state = listState,
            flingBehavior = flingBehavior,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("${testTagPrefix}_strip"),
            contentPadding = PaddingValues(horizontal = sidePad, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            itemsIndexed(items = items, key = { _, item -> item.id }) { index, item ->
                val selected = item.id == selectedId
                val isCentered = if (centerSnapEnabled && centeredIndex >= 0) {
                    index == centeredIndex
                } else {
                    selected
                }
                val interactionSource = remember { MutableInteractionSource() }
                val scale by animateFloatAsState(
                    targetValue = when {
                        selected || isCentered -> 1.10f
                        else -> 0.96f
                    },
                    animationSpec = if (reducedMotion) snap() else spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                    label = "pro_filter_scale"
                )
                val tileAlpha by animateFloatAsState(
                    targetValue = if (!centerSnapEnabled || selected || isCentered) 1.0f else 0.62f,
                    animationSpec = if (reducedMotion) snap() else tween(160),
                    label = "pro_filter_alpha"
                )

                Box(
                    modifier = Modifier
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            alpha = tileAlpha
                        }
                        .padding(3.dp)
                        .size(width = tileWidthDp, height = tileHeightDp)
                        .kimoPressScale(interactionSource = interactionSource, pressedScale = 0.95f)
                        .clip(RoundedCornerShape(13.dp))
                        .background(if (item.isNone) KimoPalette.CameraTrayIndicator.copy(alpha = 0.60f) else KimoPalette.CameraTraySurface)
                ) {
                    Surface(
                        onClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            latestOnSelect(item)
                            if (centerSnapEnabled) {
                                scope.launch {
                                    programmaticScroll = true
                                    runCatching { listState.animateScrollToItem(index) }
                                    programmaticScroll = false
                                }
                            }
                        },
                        interactionSource = interactionSource,
                        color = Color.Transparent,
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("${testTagPrefix}_${item.id}")
                    ) {
                        if (item.isNone) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                Canvas(modifier = Modifier.size(22.dp)) {
                                    drawLine(
                                        color = Color.White.copy(alpha = 0.92f),
                                        start = Offset(4f, 2f),
                                        end = Offset(size.width - 4f, size.height - 2f),
                                        strokeWidth = 2.dp.toPx(),
                                        cap = StrokeCap.Round
                                    )
                                }
                            }
                        } else {
                            Box(modifier = Modifier.fillMaxSize()) {
                                val curtainHeightFraction by animateFloatAsState(
                                    targetValue = if (selected) 1.0f else 0.38f,
                                    animationSpec = if (reducedMotion) snap() else spring(
                                        dampingRatio = 0.80f,
                                        stiffness = Spring.StiffnessMediumLow
                                    ),
                                    label = "pro_filter_slide_up_${item.id}"
                                )

                                val sheenProgress = remember(item.id) { Animatable(0f) }
                                var prevSelected by remember(item.id) { mutableStateOf(selected) }
                                LaunchedEffect(selected, reducedMotion) {
                                    if (selected && !prevSelected && !reducedMotion) {
                                        sheenProgress.snapTo(0f)
                                        sheenProgress.animateTo(
                                            targetValue = 1f,
                                            animationSpec = tween(durationMillis = 380, easing = FastOutSlowInEasing)
                                        )
                                        sheenProgress.snapTo(0f)
                                    }
                                    prevSelected = selected
                                }

                                if (curtainHeightFraction < 0.99f) {
                                    KimoGpuFilteredPreviewFrame(
                                        gradeSpec = item.gradeSpec,
                                        contentDescription = item.name,
                                        liveBitmap = liveBitmap,
                                        liveBitmapProvider = liveBitmapProvider,
                                        previewModel = previewModel,
                                        accentHintColor = item.tintColor,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .fillMaxHeight(0.68f)
                                            .align(Alignment.TopCenter)
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .fillMaxHeight(curtainHeightFraction)
                                        .align(Alignment.BottomCenter)
                                        .background(item.tintColor.copy(alpha = if (selected) 0.98f else 0.94f))
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(31.dp)
                                            .align(Alignment.BottomCenter)
                                            .padding(horizontal = 7.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = item.monogram.uppercase(Locale.US),
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            maxLines = 1
                                        )
                                        Box(
                                            modifier = Modifier
                                                .size(6.5.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (item.isFavorite) PRO_CRIMSON_ACTIVE
                                                    else Color.White.copy(alpha = if (selected) 0.94f else 0.58f)
                                                )
                                        )
                                    }
                                }

                                val sheen = sheenProgress.value
                                if (sheen in 0.01f..0.99f) {
                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                        val bandCenter = -size.width * 0.4f + (size.width * 1.8f + size.height * 0.4f) * sheen
                                        val bandW = size.width * 0.34f
                                        drawRect(
                                            brush = Brush.linearGradient(
                                                colors = listOf(
                                                    Color.Transparent,
                                                    Color.White.copy(alpha = 0.36f * (1f - sheen * 0.35f)),
                                                    Color.Transparent
                                                ),
                                                start = Offset(bandCenter - bandW, 0f),
                                                end = Offset(bandCenter + bandW, size.height)
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Fixed dead-center gold/white selection reticle overlay
        if (centerSnapEnabled && items.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(width = 82.dp, height = 94.dp)
                    .border(2.dp, KimoPalette.FocusGold, RoundedCornerShape(16.dp))
            )
        }
    }
}

data class ProAdjustParam(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val value: Float,
    val range: ClosedFloatingPointRange<Float>,
    val displayInt: Int,
    val bipolar: Boolean = true
)

/**
 * Pro Adjustment Parameter Strip modeled directly after Ref 3:
 * - Leading Reset (`↻`) tile
 * - Frosted dark rounded square tiles with centered crisp icon + live integer readout
 * - Active selected tile glows HardwareRed (`KimoPalette.HardwareRed`)
 */
@Composable
fun KimoProAdjustStrip(
    params: List<ProAdjustParam>,
    selectedParamId: String,
    onSelectParam: (ProAdjustParam) -> Unit,
    onResetAll: () -> Unit,
    modifier: Modifier = Modifier,
    hapticsEnabled: Boolean = true,
    testTagPrefix: String = "pro_adjust"
) {
    val view = LocalView.current
    val reducedMotion = LocalKimoMotion.current.reducedMotion

    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 2.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        item(key = "adjust_reset_tile") {
            Surface(
                onClick = {
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                    onResetAll()
                },
                shape = RoundedCornerShape(14.dp),
                color = PRO_TILE_FROSTED,
                modifier = Modifier
                    .size(width = 56.dp, height = 74.dp)
                    .testTag("${testTagPrefix}_reset_tile")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = AppIcons.Reset,
                        contentDescription = "Reset adjustments",
                        tint = Color.White.copy(alpha = 0.92f),
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        items(items = params, key = { it.id }) { param ->
            val selected = param.id == selectedParamId
            val isModified = param.displayInt != 0
            // Animated slide-up crimson selection curtain covering the tile from bottom to top
            val slideUpFraction by animateFloatAsState(
                targetValue = if (selected) 1f else 0f,
                animationSpec = if (reducedMotion) snap() else spring(
                    dampingRatio = 0.80f,
                    stiffness = Spring.StiffnessMediumLow
                ),
                label = "adjust_tile_slide_up_${param.id}"
            )
            val interactionSource = remember { MutableInteractionSource() }

            Surface(
                onClick = {
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                    onSelectParam(param)
                },
                interactionSource = interactionSource,
                shape = RoundedCornerShape(14.dp),
                color = PRO_TILE_FROSTED,
                border = if (!LocalStudioBorderless.current && !selected && isModified) BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)) else null,
                modifier = Modifier
                    .size(width = 58.dp, height = 74.dp)
                    .kimoPressScale(interactionSource = interactionSource, pressedScale = 0.94f)
                    .testTag("${testTagPrefix}_${param.id}")
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    if (slideUpFraction > 0.005f) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(slideUpFraction)
                                .align(Alignment.BottomCenter)
                                .background(PRO_CRIMSON_ACTIVE)
                        )
                    }
                    if (isModified && !selected) {
                        StudioLiveLedDot(
                            active = true,
                            color = PRO_CRIMSON_ACTIVE,
                            dotSize = 4.5.dp,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 4.dp, end = 4.dp)
                        )
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(vertical = 10.dp, horizontal = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Icon(
                            imageVector = param.icon,
                            contentDescription = param.label,
                            tint = Color.White,
                            modifier = Modifier.size(23.dp)
                        )
                        Text(
                            text = if (param.displayInt > 0) "+${param.displayInt}" else "${param.displayInt}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            fontWeight = if (selected || isModified) FontWeight.Bold else FontWeight.Medium,
                            color = Color.White,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

fun buildFilterMonogram(name: String): String {
    val words = name.trim().split(Regex("[\\s&\\-/]+")).filter { it.isNotBlank() }
    return when {
        words.size >= 2 -> "${words[0].first()}${words[1].first()}".uppercase(Locale.US)
        words.size == 1 && words[0].length >= 2 -> words[0].take(2).uppercase(Locale.US)
        words.size == 1 -> words[0].uppercase(Locale.US)
        else -> "FX"
    }
}
