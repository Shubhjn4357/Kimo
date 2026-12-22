package com.kimo.features.studio

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kimo.R
import com.kimo.core.depth.DepthLightingMode
import com.kimo.core.depth.DepthTextTemplateEngine
import com.kimo.core.model.DepthRevealAnimation
import com.kimo.core.model.DepthTypographySpec
import com.kimo.design.tokens.KimoHaptics
import kotlin.math.abs

/**
 * Resolves bundled editorial display fonts from `res/font/` for behind-subject cutout typography.
 */
fun resolveEditorialDisplayFont(fontId: String): FontFamily = when (fontId.lowercase()) {
    "anton" -> FontFamily(Font(R.font.anton, FontWeight.Normal))
    "oswald" -> FontFamily(Font(R.font.oswald, FontWeight.Bold))
    "syne" -> FontFamily(Font(R.font.syne, FontWeight.ExtraBold))
    "playfair_display" -> FontFamily(Font(R.font.playfair_display, FontWeight.Bold))
    "bebas_neue" -> FontFamily(Font(R.font.bebas_neue, FontWeight.Normal))
    "instrument_serif" -> FontFamily(Font(R.font.instrument_serif, FontWeight.Normal))
    "space_grotesk" -> FontFamily(Font(R.font.space_grotesk, FontWeight.Bold))
    else -> FontFamily(Font(R.font.anton, FontWeight.Normal))
}

/**
 * Resolves the gradient color stops for a behind-subject editorial title.
 */
fun resolveDepthGradientColors(
    gradientStyleId: String,
    primaryColor: Color,
    accentColor: Color
): List<Color> = when (gradientStyleId.lowercase()) {
    "sunset" -> listOf(Color(0xFFFFE082), Color(0xFFFF8A65), Color(0xFFEC4899))
    "cyber" -> listOf(Color(0xFFE0F2FE), Color(0xFF38BDF8), Color(0xFFA855F7))
    "gold" -> listOf(Color(0xFFFFFBEB), Color(0xFFFDE047), Color(0xFFD97706))
    "solid" -> listOf(primaryColor, primaryColor, primaryColor)
    else -> listOf(
        primaryColor,
        primaryColor.copy(alpha = 0.92f),
        accentColor.copy(alpha = 0.86f)
    )
}

/**
 * Renders Layer 2 (Animated Editorial Display Typography) and optionally Layer 3 (Segmented Foreground
 * Subject Cutout Bitmap) directly over Layer 1 (Base Video Surface).
 *
 * In the live Studio Canvas, Layer 3 can be rendered separately inside the exact transformed video
 * surface box (via `renderCutoutLayer = false`) so Ken Burns / zoom / pan / color grading match 1:1
 * with zero drift or background glitching, while [BehindSubjectTypographyGestureOverlay] sits above
 * all layers for direct drag, pinch-scale, and two-finger rotate editing.
 */
@Composable
fun BehindSubjectTypographyOverlay(
    spec: DepthTypographySpec,
    revealProgress: Float,
    foregroundCutout: Bitmap?,
    modifier: Modifier = Modifier,
    interactiveEditEnabled: Boolean = false,
    hapticsEnabled: Boolean = true,
    onUpdateSpec: ((DepthTypographySpec) -> Unit)? = null,
    renderCutoutLayer: Boolean = true,
    renderGestureLayer: Boolean = true,
    cutoutContentScale: ContentScale = ContentScale.Fit,
    cutoutColorFilter: ColorFilter? = null
) {
    if (!spec.enabled || spec.headline.isBlank()) return

    val p = revealProgress.coerceIn(0f, 1f)
    val eased = 1f - (1f - p) * (1f - p) * (1f - p)

    val plan = remember(spec) { DepthTextTemplateEngine.resolveModulePlan(spec) }
    val fontFamily = remember(spec.fontId) { resolveEditorialDisplayFont(spec.fontId) }
    val accentColor = Color(spec.accentColorHex)

    val horizontalBias = ((spec.horizontalBias.coerceIn(0.14f, 0.86f) - 0.5f) * 2f)
    val verticalBias = ((spec.verticalBias.coerceIn(0.10f, 0.84f) - 0.5f) * 2f)

    val displayHeadline = remember(spec.headline, spec.uppercase) {
        if (spec.uppercase) spec.headline.uppercase() else spec.headline
    }
    val displayKicker = remember(spec.kicker, spec.uppercase) {
        if (spec.uppercase) spec.kicker.uppercase() else spec.kicker
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .testTag("behind_subject_typography_overlay")
    ) {
        val giantBoost = if (plan.giantBackground) 1.24f else 1f
        val baseHeadlineSp = (
            minOf(maxWidth.value * 0.21f, maxHeight.value * 0.24f) *
                spec.scaleFactor.coerceIn(0.55f, 1.85f) * giantBoost
            ).coerceIn(20f, 168f)
        val kickerSp = (baseHeadlineSp * 0.24f).coerceIn(10f, 24f)
        val words = remember(displayHeadline) {
            displayHeadline.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        }

        // Volumetric light rays behind typography when lighting module requests them
        if (plan.lightingMode == com.kimo.core.depth.DepthLightingMode.VOLUMETRIC) {
            DepthVolumetricRaysLayer(
                accentColor = accentColor,
                intensity = spec.glowIntensity,
                revealProgress = p,
                modifier = Modifier.fillMaxSize()
            )
        }

        // LAYER 2: Animated Parameter-Driven Typography (sits behind foreground subject)
        Box(
            contentAlignment = BiasAlignment(horizontalBias, verticalBias),
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        rotationZ = spec.rotationDegrees
                        when (spec.revealAnimation) {
                            DepthRevealAnimation.RISE_BEHIND -> {
                                translationY = (1f - eased) * 84f
                                alpha = (eased * 1.15f).coerceIn(0f, 1f)
                                scaleX = 0.94f + 0.06f * eased
                                scaleY = 0.94f + 0.06f * eased
                            }
                            DepthRevealAnimation.KINETIC_ZOOM -> {
                                val s = 1.38f - 0.38f * eased
                                scaleX = s
                                scaleY = s
                                alpha = (eased * 1.25f).coerceIn(0f, 1f)
                            }
                            DepthRevealAnimation.MASKED_SLIDE -> {
                                translationX = (1f - eased) * -96f
                                alpha = (eased * 1.2f).coerceIn(0f, 1f)
                            }
                            DepthRevealAnimation.SPLIT_HORIZON -> {
                                alpha = (eased * 1.2f).coerceIn(0f, 1f)
                            }
                        }
                    }
                    .then(
                        if (interactiveEditEnabled) {
                            Modifier
                                .border(
                                    width = 1.dp,
                                    color = accentColor.copy(alpha = 0.72f),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        } else {
                            Modifier
                        }
                    )
            ) {
                // In SPLIT_SANDWICH mode, the kicker renders in front of the subject cutout below
                if (spec.kicker.isNotBlank() && !plan.splitSandwich) {
                    Text(
                        text = displayKicker,
                        color = accentColor,
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = kickerSp.sp,
                        letterSpacing = (kickerSp * 0.22f).sp,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (spec.revealAnimation == DepthRevealAnimation.SPLIT_HORIZON && words.size >= 2) {
                    val splitIdx = (words.size + 1) / 2
                    val line1 = words.take(splitIdx).joinToString(" ")
                    val line2 = words.drop(splitIdx).joinToString(" ")
                    val spread = (1f - eased) * 78f
                    ParameterizedDepthHeadlineBlock(
                        text = line1,
                        spec = spec,
                        plan = plan,
                        fontFamily = fontFamily,
                        sizeSp = baseHeadlineSp,
                        revealProgress = p,
                        eased = eased,
                        modifier = Modifier.graphicsLayer { translationX = -spread }
                    )
                    ParameterizedDepthHeadlineBlock(
                        text = line2,
                        spec = spec,
                        plan = plan,
                        fontFamily = fontFamily,
                        sizeSp = baseHeadlineSp,
                        revealProgress = p,
                        eased = eased,
                        modifier = Modifier.graphicsLayer { translationX = spread }
                    )
                } else {
                    ParameterizedDepthHeadlineBlock(
                        text = displayHeadline,
                        spec = spec,
                        plan = plan,
                        fontFamily = fontFamily,
                        sizeSp = baseHeadlineSp,
                        revealProgress = p,
                        eased = eased
                    )
                }
            }
        }

        // LAYER 3: Optional inline Subject Shadow, Neon Rim, and Foreground Subject Cutout
        if (renderCutoutLayer && plan.requiresForegroundCutout && foregroundCutout != null && !foregroundCutout.isRecycled) {
            DepthSubjectShadowAndRimLayer(
                foregroundCutout = foregroundCutout,
                plan = plan,
                spec = spec,
                contentScale = cutoutContentScale
            )
            val imageBitmap = remember(foregroundCutout) { foregroundCutout.asImageBitmap() }
            Image(
                bitmap = imageBitmap,
                contentDescription = "Subject cutout foreground layer",
                contentScale = cutoutContentScale,
                colorFilter = cutoutColorFilter,
                modifier = Modifier.fillMaxSize()
            )
        }

        // LAYER 4: SPLIT_SANDWICH front subtitle/kicker floating in front of the subject
        if (plan.splitSandwich && spec.kicker.isNotBlank()) {
            Box(
                contentAlignment = BiasAlignment(horizontalBias, (verticalBias + 0.42f).coerceIn(-0.85f, 0.85f)),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp)
            ) {
                Text(
                    text = displayKicker,
                    color = accentColor,
                    fontFamily = fontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = (kickerSp * 1.18f).sp,
                    letterSpacing = (kickerSp * 0.24f).sp,
                    style = TextStyle(
                        shadow = Shadow(
                            color = Color.Black.copy(alpha = 0.72f),
                            offset = Offset(0f, 4f),
                            blurRadius = 14f
                        )
                    ),
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.graphicsLayer { alpha = (eased * 1.15f).coerceIn(0f, 1f) }
                )
            }
        }

        // Direct manipulation layer when embedded directly
        if (renderGestureLayer && interactiveEditEnabled && onUpdateSpec != null) {
            BehindSubjectTypographyGestureOverlay(
                spec = spec,
                hapticsEnabled = hapticsEnabled,
                onUpdateSpec = onUpdateSpec,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

/**
 * Direct-manipulation gesture & magnetic center-snap guide layer for Behind-Subject Depth Typography.
 * Placed cleanly above the subject cutout layer when Depth Text editing is active.
 */
@Composable
fun BehindSubjectTypographyGestureOverlay(
    spec: DepthTypographySpec,
    hapticsEnabled: Boolean,
    onUpdateSpec: (DepthTypographySpec) -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val density = LocalDensity.current
    val latestSpec by rememberUpdatedState(spec)
    val latestOnUpdate by rememberUpdatedState(onUpdateSpec)

    var showCenterXGuide by remember { mutableStateOf(false) }
    var showCenterYGuide by remember { mutableStateOf(false) }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val widthPx = with(density) { maxWidth.toPx().coerceAtLeast(1f) }
        val heightPx = with(density) { maxHeight.toPx().coerceAtLeast(1f) }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .testTag("behind_subject_typography_gesture_layer")
                .pointerInput(widthPx, heightPx) {
                    detectTransformGestures { _, pan, zoom, rotation ->
                        val current = latestSpec
                        var nextX = (current.horizontalBias + pan.x / widthPx).coerceIn(0.14f, 0.86f)
                        var nextY = (current.verticalBias + pan.y / heightPx).coerceIn(0.10f, 0.84f)
                        val nextScale = (current.scaleFactor * zoom).coerceIn(0.55f, 1.85f)
                        var nextRot = (current.rotationDegrees + rotation).coerceIn(-35f, 35f)

                        val snappedX = abs(nextX - 0.5f) < 0.022f
                        if (snappedX) {
                            if (!showCenterXGuide) KimoHaptics.performSnapTick(view, hapticsEnabled)
                            nextX = 0.5f
                        }
                        showCenterXGuide = snappedX

                        val snappedY = abs(nextY - 0.5f) < 0.022f || abs(nextY - 0.28f) < 0.022f
                        if (snappedY) {
                            if (!showCenterYGuide) KimoHaptics.performSnapTick(view, hapticsEnabled)
                            nextY = if (abs(nextY - 0.28f) < 0.022f) 0.28f else 0.5f
                        }
                        showCenterYGuide = snappedY

                        if (abs(nextRot) < 2.2f) {
                            nextRot = 0f
                        }

                        latestOnUpdate.invoke(
                            current.copy(
                                horizontalBias = nextX,
                                verticalBias = nextY,
                                scaleFactor = nextScale,
                                rotationDegrees = nextRot
                            )
                        )
                    }
                }
        ) {
            if (showCenterXGuide || showCenterYGuide) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val guideColor = Color(0xFF38BDF8).copy(alpha = 0.85f)
                    if (showCenterXGuide) {
                        drawLine(
                            color = guideColor,
                            start = Offset(size.width * 0.5f, 0f),
                            end = Offset(size.width * 0.5f, size.height),
                            strokeWidth = 2.5f
                        )
                    }
                    if (showCenterYGuide) {
                        val yLine = if (abs(spec.verticalBias - 0.28f) < 0.03f) {
                            size.height * 0.28f
                        } else {
                            size.height * 0.5f
                        }
                        drawLine(
                            color = guideColor,
                            start = Offset(0f, yLine),
                            end = Offset(size.width, yLine),
                            strokeWidth = 2.5f
                        )
                    }
                }
            }
        }
    }
}

private fun editorialHeadlineStyle(
    fontFamily: FontFamily,
    sizeSp: Float,
    letterSpacingEm: Float,
    gradientColors: List<Color>,
    accentColor: Color,
    glowEnabled: Boolean,
    glowIntensity: Float
): TextStyle {
    val shadow = if (glowEnabled) {
        val alpha = (0.35f + glowIntensity.coerceIn(0f, 1f) * 0.55f).coerceIn(0.25f, 0.92f)
        val radius = 16f + glowIntensity.coerceIn(0f, 1f) * 30f
        Shadow(
            color = accentColor.copy(alpha = alpha),
            offset = Offset(0f, 0f),
            blurRadius = radius
        )
    } else {
        Shadow(
            color = Color.Black.copy(alpha = 0.42f),
            offset = Offset(0f, 6f),
            blurRadius = 18f
        )
    }

    return TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Black,
        fontSize = sizeSp.sp,
        lineHeight = (sizeSp * 0.94f).sp,
        letterSpacing = (sizeSp * letterSpacingEm).sp,
        brush = Brush.verticalGradient(colors = gradientColors),
        shadow = shadow
    )
}
