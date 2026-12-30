package com.kimo.design.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kimo.core.color.ColorGradingEngine
import com.kimo.core.model.ColorGradeSpec
import com.kimo.core.model.ColorWheelOffset
import com.kimo.core.ui.icons.AppIcons
import com.kimo.design.tokens.KimoDesign
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoPalette
import com.kimo.feature.camera.domain.model.CameraEffectKind
import com.kimo.feature.camera.domain.model.CameraEffectSpec
import com.kimo.feature.camera.domain.model.CameraFilterCatalog
import com.kimo.feature.camera.domain.model.CameraFilterPreset
import com.kimo.feature.camera.domain.model.RetouchConfig
import java.util.Locale
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Shared converter so Camera presets and Editor LUT/color presets share the exact same
 * ColorGradingEngine matrix & live preview tile component.
 */
fun cameraFilterToColorGradeSpec(
    preset: CameraFilterPreset,
    intensity: Float = 1f
): ColorGradeSpec {
    if (preset.id == "none") {
        return ColorGradeSpec(enabled = false)
    }
    val k = intensity.coerceIn(0f, 1f)
    return ColorGradeSpec(
        enabled = true,
        presetId = preset.id,
        intensity = k,
        exposure = preset.exposure * k,
        contrast = (preset.contrast - 1f) * k,
        saturation = (preset.saturation - 1f) * k,
        temperature = preset.warmth * k,
        tint = preset.tint * k,
        vignette = preset.vignette * k
    )
}

fun cameraEffectToColorGradeSpec(
    kind: CameraEffectKind,
    intensity: Float = 0.65f
): ColorGradeSpec {
    val k = intensity.coerceIn(0f, 1f)
    return when (kind) {
        CameraEffectKind.NONE -> ColorGradeSpec(enabled = false)
        CameraEffectKind.SOFT_VIGNETTE -> ColorGradeSpec(enabled = true, contrast = 0.14f * k, vignette = 0.55f * k)
        CameraEffectKind.BG_BLUR -> ColorGradeSpec(enabled = true, brightness = 0.03f * k, saturation = 0.06f * k)
        CameraEffectKind.GLOW_HALATION -> ColorGradeSpec(enabled = true, brightness = 0.06f * k, temperature = 0.22f * k, fade = 0.16f * k)
        CameraEffectKind.SUBTLE_GRAIN -> ColorGradeSpec(enabled = true, contrast = 0.12f * k, fade = 0.18f * k, saturation = -0.10f * k)
        CameraEffectKind.SPLIT_TONE -> ColorGradeSpec(
            enabled = true,
            shadowsWheel = ColorWheelOffset(195f, 0.35f * k),
            highlightsWheel = ColorWheelOffset(34f, 0.30f * k)
        )
        CameraEffectKind.STUDIO_FRAME -> ColorGradeSpec(enabled = true, contrast = 0.10f * k, saturation = 0.08f * k, vignette = 0.18f * k)
    }
}

/**
 * Unified live camera grade combiner: merges active Filter + Retouch + Effect into a single
 * GPU ColorGradeSpec so every slider and preset updates the live viewfinder simultaneously.
 */
fun combineCameraLookGradeSpec(
    filter: CameraFilterPreset,
    filterIntensity: Float,
    retouch: RetouchConfig,
    effect: CameraEffectSpec
): ColorGradeSpec? {
    val hasFilter = filter.id != CameraFilterCatalog.NONE.id && filterIntensity > 0.02f
    val hasRetouch = !retouch.isDefault
    val hasEffect = effect.enabled && effect.kind != CameraEffectKind.NONE && effect.intensity > 0.02f
    if (!hasFilter && !hasRetouch && !hasEffect) return null

    val filterSpec = if (hasFilter) cameraFilterToColorGradeSpec(filter, filterIntensity) else ColorGradeSpec(enabled = false)
    val effectSpec = if (hasEffect) cameraEffectToColorGradeSpec(effect.kind, effect.intensity) else ColorGradeSpec(enabled = false)

    val retouchExposure = if (hasRetouch) retouch.exposure else 0f
    val retouchBrightness = if (hasRetouch) retouch.brightness * 0.72f + retouch.skinSmoothing * 0.04f else 0f
    val retouchContrast = if (hasRetouch) retouch.contrast - retouch.skinSmoothing * 0.08f else 0f
    val retouchTemp = if (hasRetouch) retouch.colorBalance * 0.85f + retouch.skinSmoothing * 0.05f else 0f

    return ColorGradeSpec(
        enabled = true,
        presetId = filterSpec.presetId ?: effectSpec.presetId,
        intensity = 1f,
        exposure = (filterSpec.exposure + effectSpec.exposure + retouchExposure).coerceIn(-1.2f, 1.2f),
        brightness = (filterSpec.brightness + effectSpec.brightness + retouchBrightness).coerceIn(-0.45f, 0.45f),
        contrast = (filterSpec.contrast + effectSpec.contrast + retouchContrast).coerceIn(-0.6f, 0.8f),
        saturation = (filterSpec.saturation + effectSpec.saturation).coerceIn(-1f, 1f),
        temperature = (filterSpec.temperature + effectSpec.temperature + retouchTemp).coerceIn(-0.8f, 0.8f),
        tint = (filterSpec.tint + effectSpec.tint).coerceIn(-0.6f, 0.6f),
        fade = (filterSpec.fade + effectSpec.fade).coerceIn(0f, 0.6f),
        vignette = (filterSpec.vignette + effectSpec.vignette).coerceIn(0f, 0.9f),
        shadowsWheel = effectSpec.shadowsWheel,
        highlightsWheel = effectSpec.highlightsWheel
    )
}

fun colorMatrixForGradeSpec(spec: ColorGradeSpec): ColorMatrix {
    return ColorMatrix(ColorGradingEngine.computeColorMatrixArray(spec))
}

/**
 * Reusable 3:4 vertical GPU preview card used identically in Camera Filters/Effects sheets
 * and Studio Video Editor Color/Looks panels. Renders live frames through [KimoGpuFilteredPreviewFrame].
 */
@Composable
fun KimoLiveFilterTile(
    label: String,
    gradeSpec: ColorGradeSpec,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    previewModel: Any? = null,
    liveBitmap: ImageBitmap? = null,
    liveBitmapProvider: (() -> ImageBitmap?)? = null,
    blurRadius: Dp = 0.dp,
    grainAmount: Float = 0f,
    showFavoriteButton: Boolean = false,
    isFavorite: Boolean = false,
    onToggleFavorite: (() -> Unit)? = null,
    accentHintColor: Color? = null,
    darkChrome: Boolean = false,
    tileWidth: Dp = 72.dp,
    previewHeight: Dp = 96.dp,
    hapticsEnabled: Boolean = true,
    fallbackDrawableRes: Int? = com.kimo.R.drawable.img_onboarding_hero,
    testTag: String = "live_filter_tile"
) {
    val view = LocalView.current
    val scheme = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }

    val selectionScale by animateFloatAsState(
        targetValue = if (selected) 1.035f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "filter_tile_scale"
    )
    val cardBg by animateColorAsState(
        targetValue = when {
            darkChrome && selected -> Color.White.copy(alpha = 0.18f)
            darkChrome -> KimoPalette.CameraTraySurface
            selected -> scheme.primaryContainer.copy(alpha = 0.65f)
            else -> scheme.surfaceContainerLow
        },
        label = "filter_tile_bg"
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            selected -> if (darkChrome) Color.White else scheme.primary
            darkChrome -> Color.White.copy(alpha = 0.14f)
            else -> scheme.outlineVariant.copy(alpha = 0.5f)
        },
        label = "filter_tile_border"
    )
    val textColor = when {
        selected && !darkChrome -> scheme.primary
        darkChrome -> Color.White
        else -> scheme.onSurface
    }

    Surface(
        onClick = {
            KimoHaptics.performSnapTick(view, hapticsEnabled)
            onClick()
        },
        interactionSource = interactionSource,
        shape = RoundedCornerShape(14.dp),
        color = cardBg,
        border = BorderStroke(if (selected) 2.dp else 1.dp, borderColor),
        modifier = modifier
            .then(if (tileWidth != Dp.Unspecified) Modifier.width(tileWidth) else Modifier)
            .kimoPressScale(interactionSource = interactionSource, pressedScale = 0.95f)
            .graphicsLayer {
                scaleX = selectionScale
                scaleY = selectionScale
            }
            .testTag(testTag)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(previewHeight)
                    .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                    .background(KimoPalette.CameraHudChip)
            ) {
                val curtainFraction by animateFloatAsState(
                    targetValue = if (selected) 1f else 0f,
                    animationSpec = spring(dampingRatio = 0.80f, stiffness = Spring.StiffnessMediumLow),
                    label = "live_filter_curtain_$label"
                )
                val sheenProgress = remember(label) { Animatable(0f) }
                var prevSelected by remember(label) { mutableStateOf(selected) }
                LaunchedEffect(selected) {
                    if (selected && !prevSelected) {
                        sheenProgress.snapTo(0f)
                        sheenProgress.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(durationMillis = 380, easing = FastOutSlowInEasing)
                        )
                        sheenProgress.snapTo(0f)
                    }
                    prevSelected = selected
                }
                if (curtainFraction < 0.99f) {
                    KimoGpuFilteredPreviewFrame(
                        gradeSpec = gradeSpec,
                        contentDescription = label,
                        liveBitmap = liveBitmap,
                        liveBitmapProvider = liveBitmapProvider,
                        previewModel = previewModel,
                        accentHintColor = accentHintColor,
                        blurRadius = blurRadius,
                        grainAmount = grainAmount,
                        fallbackDrawableRes = fallbackDrawableRes,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                if (curtainFraction > 0.01f) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .fillMaxHeight(curtainFraction)
                            .align(Alignment.BottomCenter)
                            .background((accentHintColor ?: scheme.primary).copy(alpha = 0.86f))
                    )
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
                                    Color.White.copy(alpha = 0.34f * (1f - sheen * 0.35f)),
                                    Color.Transparent
                                ),
                                start = Offset(bandCenter - bandW, 0f),
                                end = Offset(bandCenter + bandW, size.height)
                            )
                        )
                    }
                }

                if (showFavoriteButton && onToggleFavorite != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .minimumInteractiveComponentSize()
                            .clickable {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                onToggleFavorite()
                            },
                        contentAlignment = Alignment.TopStart
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(3.dp)
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.45f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isFavorite) AppIcons.HeartFilled else AppIcons.Heart,
                                contentDescription = "Favorite $label",
                                tint = if (isFavorite) KimoPalette.RecordingCrimson else Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(11.dp)
                            )
                        }
                    }
                }

                if (selected) {
                    Surface(
                        shape = CircleShape,
                        color = Color.White,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(4.dp)
                            .size(16.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = AppIcons.Check,
                                contentDescription = null,
                                tint = KimoDesign.colors.mediaStageBackground,
                                modifier = Modifier.size(10.dp)
                            )
                        }
                    }
                }
            }

            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = textColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 5.dp)
            )
        }
    }
}

/**
 * Renders a crisp realistic reference scene evaluated directly through ColorGradingEngine
 * so previews always match the active pipeline even when no bitmap URI is attached.
 */
@Composable
private fun StudioSampleFrameCanvas(
    gradeSpec: ColorGradeSpec,
    accentHintColor: Color?,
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
        val skyBase = accentHintColor ?: Color(0xFF4B6D88)
        // Upper sky band
        drawRect(color = gradeColor(skyBase), size = Size(w, h * 0.56f))
        // Horizon sunlit haze band
        drawRect(
            color = gradeColor(Color(0xFFD8AE7E)),
            topLeft = Offset(0f, h * 0.44f),
            size = Size(w, h * 0.22f)
        )
        // Warm sun / skin tone key subject circle
        drawCircle(
            color = gradeColor(Color(0xFFE7B690)),
            radius = h * 0.16f,
            center = Offset(w * 0.68f, h * 0.36f)
        )
        // Mountain silhouette
        val ridge = Path().apply {
            moveTo(0f, h * 0.68f)
            lineTo(w * 0.30f, h * 0.46f)
            lineTo(w * 0.58f, h * 0.64f)
            lineTo(w * 0.85f, h * 0.50f)
            lineTo(w, h * 0.62f)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(path = ridge, color = gradeColor(Color(0xFF28333D)))
        // Deep foreground foliage/shadow bar
        drawRect(
            color = gradeColor(Color(0xFF1A2229)),
            topLeft = Offset(0f, h * 0.72f),
            size = Size(w, h * 0.28f)
        )
    }
}

private val CACHED_TILE_GRAIN_POINTS: FloatArray = run {
    // 96 deterministic normalized (x, y, polarity) grain specks — zero per-frame PRNG loops
    val out = FloatArray(96 * 3)
    var seed = 1337
    for (i in 0 until 96) {
        seed = (seed * 1103515245 + 12345) and 0x7fffffff
        out[i * 3] = (seed % 1000) / 1000f
        seed = (seed * 1103515245 + 12345) and 0x7fffffff
        out[i * 3 + 1] = (seed % 1000) / 1000f
        seed = (seed * 1103515245 + 12345) and 0x7fffffff
        out[i * 3 + 2] = if ((seed and 1) == 0) 1f else 0f
    }
    out
}

private fun DrawScope.drawFilmGrainOverlay(amount: Float) {
    val alpha = (amount * 0.18f).coerceIn(0f, 0.22f)
    val lightColor = Color.White.copy(alpha = alpha)
    val darkColor = Color.Black.copy(alpha = alpha)
    var i = 0
    while (i < CACHED_TILE_GRAIN_POINTS.size) {
        val x = CACHED_TILE_GRAIN_POINTS[i] * size.width
        val y = CACHED_TILE_GRAIN_POINTS[i + 1] * size.height
        val isLight = CACHED_TILE_GRAIN_POINTS[i + 2] > 0.5f
        drawCircle(
            color = if (isLight) lightColor else darkColor,
            radius = 1.05f,
            center = Offset(x, y)
        )
        i += 3
    }
}

enum class ToneCurveChannel(val label: String, val accent: Color) {
    MASTER("RGB", Color(0xFFE5E7EB)),
    RED("R", Color(0xFFEF4444)),
    GREEN("G", Color(0xFF22C55E)),
    BLUE("B", Color(0xFF38BDF8))
}

/**
 * Interactive RGB & Channel Spline Tone Curve Editor backed directly by ColorGradeSpec
 * (`lumaLift`, `rgbCurveGamma`, `lumaGain`, `redGain`, `greenGain`, `blueGain`).
 */
@Composable
fun KimoToneCurveEditor(
    colorGrade: ColorGradeSpec,
    onBeginEdit: () -> Unit,
    onUpdateColorGrade: (ColorGradeSpec) -> Unit,
    hapticsEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val scheme = MaterialTheme.colorScheme
    var channel by remember { mutableStateOf(ToneCurveChannel.MASTER) }
    var activeHandle by remember { mutableStateOf(1) } // 0 = Lift, 1 = Gamma, 2 = Gain

    val latestGrade by rememberUpdatedState(colorGrade)
    val latestOnUpdate by rememberUpdatedState(onUpdateColorGrade)
    val latestOnBegin by rememberUpdatedState(onBeginEdit)

    // Map ColorGradeSpec parameters into normalized curve handle Y values [0..1]
    val liftNormY = (colorGrade.lumaLift.coerceIn(-0.25f, 0.25f) + 0.10f).coerceIn(0f, 0.45f)
    val gammaBias = when (channel) {
        ToneCurveChannel.MASTER -> (1f - colorGrade.rgbCurveGamma.coerceIn(0.6f, 1.6f)) * 0.42f
        ToneCurveChannel.RED -> (colorGrade.redGain - 1f) * 0.35f
        ToneCurveChannel.GREEN -> (colorGrade.greenGain - 1f) * 0.35f
        ToneCurveChannel.BLUE -> (colorGrade.blueGain - 1f) * 0.35f
    }
    val midNormY = (0.5f + gammaBias).coerceIn(0.15f, 0.85f)
    val gainNormY = (0.85f + (colorGrade.lumaGain - 1f) * 0.28f).coerceIn(0.55f, 1f)

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = KimoPalette.CameraHudChip,
        border = if (LocalStudioBorderless.current) null else BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.35f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("color_curve_editor")
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    ToneCurveChannel.entries.forEach { ch ->
                        val selected = ch == channel
                        Surface(
                            onClick = {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                channel = ch
                            },
                            shape = CircleShape,
                            color = if (selected) ch.accent.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.06f),
                            border = if (LocalStudioBorderless.current) {
                                null
                            } else {
                                BorderStroke(
                                    1.dp,
                                    if (selected) ch.accent else Color.White.copy(alpha = 0.14f)
                                )
                            },
                            modifier = Modifier.testTag("curve_channel_${ch.name.lowercase()}")
                        ) {
                            Text(
                                text = ch.label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) ch.accent else Color.White.copy(alpha = 0.78f),
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }

                IconButton(
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onBeginEdit()
                        val resetSpec = when (channel) {
                            ToneCurveChannel.MASTER -> colorGrade.copy(
                                lumaLift = 0f,
                                rgbCurveGamma = 1f,
                                lumaGain = 1f
                            )
                            ToneCurveChannel.RED -> colorGrade.copy(redGain = 1f)
                            ToneCurveChannel.GREEN -> colorGrade.copy(greenGain = 1f)
                            ToneCurveChannel.BLUE -> colorGrade.copy(blueGain = 1f)
                        }
                        onUpdateColorGrade(resetSpec)
                    },
                    modifier = Modifier
                        .testTag("curve_reset_channel")
                ) {
                    Icon(
                        imageVector = AppIcons.Reset,
                        contentDescription = "Reset curve",
                        tint = Color.White.copy(alpha = 0.78f),
                        modifier = Modifier.size(15.dp)
                    )
                }
            }

            // Interactive Curve Canvas
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(148.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(KimoPalette.CameraTrayBackground)
                    .pointerInput(channel) {
                        detectDragGestures(
                            onDragStart = { startOffset ->
                                latestOnBegin()
                                val w = size.width.toFloat().coerceAtLeast(1f)
                                val fracX = (startOffset.x / w).coerceIn(0f, 1f)
                                activeHandle = when {
                                    channel != ToneCurveChannel.MASTER -> 1
                                    fracX < 0.30f -> 0
                                    fracX > 0.72f -> 2
                                    else -> 1
                                }
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                val h = size.height.toFloat().coerceAtLeast(1f)
                                val deltaYNorm = -dragAmount.y / h
                                val cur = latestGrade
                                val next = when (channel) {
                                    ToneCurveChannel.MASTER -> when (activeHandle) {
                                        0 -> cur.copy(
                                            enabled = true,
                                            lumaLift = (cur.lumaLift + deltaYNorm * 0.45f).coerceIn(-0.25f, 0.25f)
                                        )
                                        2 -> cur.copy(
                                            enabled = true,
                                            lumaGain = (cur.lumaGain + deltaYNorm * 0.9f).coerceIn(0.6f, 1.45f)
                                        )
                                        else -> cur.copy(
                                            enabled = true,
                                            rgbCurveGamma = (cur.rgbCurveGamma - deltaYNorm * 0.95f).coerceIn(0.6f, 1.6f)
                                        )
                                    }
                                    ToneCurveChannel.RED -> cur.copy(
                                        enabled = true,
                                        redGain = (cur.redGain + deltaYNorm * 1.1f).coerceIn(0.55f, 1.55f)
                                    )
                                    ToneCurveChannel.GREEN -> cur.copy(
                                        enabled = true,
                                        greenGain = (cur.greenGain + deltaYNorm * 1.1f).coerceIn(0.55f, 1.55f)
                                    )
                                    ToneCurveChannel.BLUE -> cur.copy(
                                        enabled = true,
                                        blueGain = (cur.blueGain + deltaYNorm * 1.1f).coerceIn(0.55f, 1.55f)
                                    )
                                }
                                latestOnUpdate(next)
                            }
                        )
                    }
                    .testTag("tone_curve_canvas")
            ) {
                val pad = 12.dp.toPx()
                val w = (size.width - pad * 2f).coerceAtLeast(1f)
                val h = (size.height - pad * 2f).coerceAtLeast(1f)

                fun toPx(nx: Float, ny: Float): Offset = Offset(
                    x = pad + nx * w,
                    y = pad + (1f - ny.coerceIn(0f, 1f)) * h
                )

                // Rule-of-fourths studio scope grid
                val gridColor = Color.White.copy(alpha = 0.08f)
                for (i in 0..4) {
                    val f = i / 4f
                    drawLine(gridColor, toPx(f, 0f), toPx(f, 1f), strokeWidth = 1f)
                    drawLine(gridColor, toPx(0f, f), toPx(1f, f), strokeWidth = 1f)
                }

                // Subtle simulated tonal histogram silhouette at bottom
                val histPath = Path().apply {
                    moveTo(pad, pad + h)
                    val bins = 24
                    for (i in 0..bins) {
                        val t = i / bins.toFloat()
                        val bell = (0.12f + 0.24f * sin(t * PI).toFloat() + 0.08f * sin(t * 3.0 * PI).toFloat())
                            .coerceIn(0.06f, 0.42f)
                        val pt = toPx(t, bell)
                        lineTo(pt.x, pt.y)
                    }
                    lineTo(pad + w, pad + h)
                    close()
                }
                drawPath(path = histPath, color = channel.accent.copy(alpha = 0.09f))

                // Linear neutral diagonal
                drawLine(
                    color = Color.White.copy(alpha = 0.16f),
                    start = toPx(0f, 0f),
                    end = toPx(1f, 1f),
                    strokeWidth = 1.2f
                )

                // Sampled smooth tonal curve
                val curvePath = Path()
                val gammaExp = colorGrade.rgbCurveGamma.coerceIn(0.6f, 1.6f)
                val channelGain = when (channel) {
                    ToneCurveChannel.MASTER -> colorGrade.lumaGain.coerceIn(0.6f, 1.45f)
                    ToneCurveChannel.RED -> colorGrade.redGain.coerceIn(0.55f, 1.55f)
                    ToneCurveChannel.GREEN -> colorGrade.greenGain.coerceIn(0.55f, 1.55f)
                    ToneCurveChannel.BLUE -> colorGrade.blueGain.coerceIn(0.55f, 1.55f)
                }
                val liftBase = if (channel == ToneCurveChannel.MASTER) colorGrade.lumaLift.coerceIn(-0.25f, 0.25f) else 0f

                val steps = 36
                for (i in 0..steps) {
                    val x = i / steps.toFloat()
                    val gammaMapped = x.toDouble().pow(gammaExp.toDouble()).toFloat()
                    val y = (liftBase + gammaMapped * channelGain).coerceIn(0f, 1f)
                    val pt = toPx(x, y)
                    if (i == 0) curvePath.moveTo(pt.x, pt.y) else curvePath.lineTo(pt.x, pt.y)
                }
                drawPath(
                    path = curvePath,
                    color = channel.accent,
                    style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )

                // Control Handles
                if (channel == ToneCurveChannel.MASTER) {
                    val handles = listOf(
                        Triple(0, 0.08f, liftNormY.coerceIn(0f, 0.45f)),
                        Triple(1, 0.50f, midNormY),
                        Triple(2, 0.92f, gainNormY)
                    )
                    handles.forEach { (idx, hx, hy) ->
                        val center = toPx(hx, hy)
                        val isSel = activeHandle == idx
                        drawCircle(
                            color = KimoPalette.CameraTrayBackground,
                            radius = if (isSel) 7.dp.toPx() else 5.5.dp.toPx(),
                            center = center
                        )
                        drawCircle(
                            color = if (isSel) scheme.primary else channel.accent,
                            radius = if (isSel) 7.dp.toPx() else 5.5.dp.toPx(),
                            center = center,
                            style = Stroke(width = 2.2.dp.toPx())
                        )
                    }
                } else {
                    val center = toPx(0.5f, midNormY)
                    drawCircle(color = KimoPalette.CameraTrayBackground, radius = 6.5.dp.toPx(), center = center)
                    drawCircle(color = channel.accent, radius = 6.5.dp.toPx(), center = center, style = Stroke(width = 2.2.dp.toPx()))
                }
            }

            // Compact live numerical readout
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = String.format(Locale.US, "Lift %+.2f", colorGrade.lumaLift),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.72f),
                    maxLines = 1,
                    softWrap = false
                )
                Text(
                    text = String.format(Locale.US, "Gamma %.2f", colorGrade.rgbCurveGamma),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.72f),
                    maxLines = 1,
                    softWrap = false
                )
                Text(
                    text = String.format(
                        Locale.US,
                        "Gain %.2f",
                        when (channel) {
                            ToneCurveChannel.MASTER -> colorGrade.lumaGain
                            ToneCurveChannel.RED -> colorGrade.redGain
                            ToneCurveChannel.GREEN -> colorGrade.greenGain
                            ToneCurveChannel.BLUE -> colorGrade.blueGain
                        }
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = channel.accent,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

/**
 * Interactive Da Vinci Resolve-style 3-Wheel Color Grading Board (Lift/Shadows, Gamma/Midtones, Gain/Highlights)
 * with 2D chromatic puck wheels + paired Luma master trims + Reset buttons.
 */
@Composable
fun KimoColorWheelsBoard(
    colorGrade: ColorGradeSpec,
    onBeginEdit: () -> Unit,
    onUpdateColorGrade: (ColorGradeSpec) -> Unit,
    hapticsEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    val latestGrade by rememberUpdatedState(colorGrade)
    val latestOnUpdate by rememberUpdatedState(onUpdateColorGrade)
    val latestOnBegin by rememberUpdatedState(onBeginEdit)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            KimoDaVinciColorWheel(
                title = "Shadows",
                wheel = colorGrade.shadowsWheel,
                lumaValue = colorGrade.shadows,
                lumaRange = -0.6f..0.6f,
                onBeginEdit = latestOnBegin,
                onWheelChange = { nextWheel ->
                    latestOnUpdate(latestGrade.copy(enabled = true, shadowsWheel = nextWheel))
                },
                onLumaChange = { nextLuma ->
                    latestOnUpdate(latestGrade.copy(enabled = true, shadows = nextLuma))
                },
                onReset = {
                    latestOnBegin()
                    latestOnUpdate(latestGrade.copy(shadowsWheel = ColorWheelOffset(), shadows = 0f))
                },
                hapticsEnabled = hapticsEnabled,
                testTag = "davinci_wheel_shadows"
            )

            KimoDaVinciColorWheel(
                title = "Midtones",
                wheel = colorGrade.midtonesWheel,
                lumaValue = colorGrade.brightness,
                lumaRange = -0.4f..0.4f,
                onBeginEdit = latestOnBegin,
                onWheelChange = { nextWheel ->
                    latestOnUpdate(latestGrade.copy(enabled = true, midtonesWheel = nextWheel))
                },
                onLumaChange = { nextLuma ->
                    latestOnUpdate(latestGrade.copy(enabled = true, brightness = nextLuma))
                },
                onReset = {
                    latestOnBegin()
                    latestOnUpdate(latestGrade.copy(midtonesWheel = ColorWheelOffset(), brightness = 0f))
                },
                hapticsEnabled = hapticsEnabled,
                testTag = "davinci_wheel_midtones"
            )

            KimoDaVinciColorWheel(
                title = "Highlights",
                wheel = colorGrade.highlightsWheel,
                lumaValue = colorGrade.highlights,
                lumaRange = -0.6f..0.6f,
                onBeginEdit = latestOnBegin,
                onWheelChange = { nextWheel ->
                    latestOnUpdate(latestGrade.copy(enabled = true, highlightsWheel = nextWheel))
                },
                onLumaChange = { nextLuma ->
                    latestOnUpdate(latestGrade.copy(enabled = true, highlights = nextLuma))
                },
                onReset = {
                    latestOnBegin()
                    latestOnUpdate(latestGrade.copy(highlightsWheel = ColorWheelOffset(), highlights = 0f))
                },
                hapticsEnabled = hapticsEnabled,
                testTag = "davinci_wheel_highlights"
            )
        }
    }
}

@Composable
fun KimoDaVinciColorWheel(
    title: String,
    wheel: ColorWheelOffset,
    lumaValue: Float,
    lumaRange: ClosedFloatingPointRange<Float>,
    onBeginEdit: () -> Unit,
    onWheelChange: (ColorWheelOffset) -> Unit,
    onLumaChange: (Float) -> Unit,
    onReset: () -> Unit,
    hapticsEnabled: Boolean,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val scheme = MaterialTheme.colorScheme
    val latestOnWheelChange by rememberUpdatedState(onWheelChange)
    val latestOnBegin by rememberUpdatedState(onBeginEdit)

    fun mapOffsetToWheel(touch: Offset, sizePx: Float): ColorWheelOffset {
        val center = sizePx / 2f
        val maxRadius = (sizePx * 0.44f).coerceAtLeast(1f)
        val dx = touch.x - center
        val dy = touch.y - center
        val dist = hypot(dx, dy)
        val amount = (dist / maxRadius).coerceIn(0f, 1f)
        val deg = ((atan2(dy.toDouble(), dx.toDouble()) * 180.0 / PI).toFloat() + 360f) % 360f
        return ColorWheelOffset(hueDegrees = deg, amount = amount)
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = KimoPalette.CameraHudChip,
        border = if (LocalStudioBorderless.current) null else BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.35f)),
        modifier = modifier
            .width(152.dp)
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    softWrap = false
                )
                IconButton(
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onReset()
                    },
                    modifier = Modifier
                ) {
                    Icon(
                        imageVector = AppIcons.Reset,
                        contentDescription = "Reset $title",
                        tint = Color.White.copy(alpha = 0.72f),
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            // 2D Optical Da Vinci Wheel
            Box(
                modifier = Modifier
                    .size(112.dp)
                    .aspectRatio(1f),
                contentAlignment = Alignment.Center
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .pointerInput(Unit) {
                            detectTapGestures { offset ->
                                latestOnBegin()
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                latestOnWheelChange(mapOffsetToWheel(offset, size.width.toFloat()))
                            }
                        }
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { start ->
                                    latestOnBegin()
                                    latestOnWheelChange(mapOffsetToWheel(start, size.width.toFloat()))
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    latestOnWheelChange(mapOffsetToWheel(change.position, size.width.toFloat()))
                                }
                            )
                        }
                ) {
                    if (size.width <= 1f || size.height <= 1f) return@Canvas
                    val radius = size.minDimension / 2f
                    val center = Offset(size.width / 2f, size.height / 2f)

                    // Outer dark studio bezel
                    drawCircle(color = KimoPalette.CameraTraySurface, radius = radius, center = center)

                    // Discrete stepped chromatic sectors (clean optical color instrument without gradient haze)
                    val innerR = radius * 0.88f
                    val rings = 5
                    val sectors = 36
                    val sectorSweep = 360f / sectors
                    for (rIdx in rings downTo 1) {
                        val ringRadius = innerR * (rIdx / rings.toFloat())
                        val sat = (rIdx / rings.toFloat()) * 0.82f
                        for (sIdx in 0 until sectors) {
                            val hue = sIdx * sectorSweep
                            drawArc(
                                color = Color.hsv(hue = hue, saturation = sat, value = 0.86f),
                                startAngle = hue - sectorSweep / 2f,
                                sweepAngle = sectorSweep + 0.6f,
                                useCenter = true,
                                topLeft = Offset(center.x - ringRadius, center.y - ringRadius),
                                size = Size(ringRadius * 2f, ringRadius * 2f)
                            )
                        }
                    }

                    // Neutral center point + crosshairs
                    drawCircle(color = KimoPalette.CameraTrayIndicator.copy(alpha = 0.72f), radius = innerR * 0.14f, center = center)
                    drawLine(
                        color = Color.White.copy(alpha = 0.25f),
                        start = Offset(center.x - innerR, center.y),
                        end = Offset(center.x + innerR, center.y),
                        strokeWidth = 1f
                    )
                    drawLine(
                        color = Color.White.copy(alpha = 0.25f),
                        start = Offset(center.x, center.y - innerR),
                        end = Offset(center.x, center.y + innerR),
                        strokeWidth = 1f
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.22f),
                        radius = innerR,
                        center = center,
                        style = Stroke(width = 1.2.dp.toPx())
                    )

                    // Active target puck
                    val puckRad = wheel.hueDegrees * (PI / 180.0)
                    val puckDist = innerR * 0.92f * wheel.amount.coerceIn(0f, 1f)
                    val puckCenter = Offset(
                        x = center.x + (cos(puckRad) * puckDist).toFloat(),
                        y = center.y + (sin(puckRad) * puckDist).toFloat()
                    )
                    drawLine(
                        color = Color.White.copy(alpha = 0.65f),
                        start = center,
                        end = puckCenter,
                        strokeWidth = 1.4.dp.toPx()
                    )
                    drawCircle(
                        color = Color.Black.copy(alpha = 0.55f),
                        radius = 7.dp.toPx(),
                        center = puckCenter
                    )
                    drawCircle(
                        color = Color.White,
                        radius = 6.dp.toPx(),
                        center = puckCenter,
                        style = Stroke(width = 2.dp.toPx())
                    )
                }
            }

            val safeHue = if (wheel.hueDegrees.isFinite()) wheel.hueDegrees else 0f
            val safeAmount = (if (wheel.amount.isFinite()) wheel.amount else 0f).coerceIn(0f, 1f)
            Text(
                text = "${safeHue.roundToInt()}° • ${(safeAmount * 100f).roundToInt()}%",
                style = MaterialTheme.typography.labelSmall,
                color = scheme.primary,
                maxLines = 1,
                softWrap = false
            )

            // Paired Luma Wheel Master Slider
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Luma",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = Color.White.copy(alpha = 0.68f),
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = String.format(Locale.US, "%+.0f", lumaValue * 100f),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = Color.White,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                StudioSlider(
                    label = "",
                    valueText = "",
                    value = lumaValue.coerceIn(lumaRange.start, lumaRange.endInclusive),
                    onValueChange = onLumaChange,
                    valueRange = lumaRange,
                    compact = true,
                    activeColor = scheme.primary,
                    inactiveColor = Color.White.copy(alpha = 0.16f),
                    thumbIdleColor = Color.White,
                    testTag = "color_wheel_luma_slider"
                )
            }
        }
    }
}
