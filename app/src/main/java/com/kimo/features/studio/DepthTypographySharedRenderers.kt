package com.kimo.features.studio

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kimo.core.depth.DepthDistortionMode
import com.kimo.core.depth.DepthKineticMode
import com.kimo.core.depth.DepthLightingMode
import com.kimo.core.depth.DepthMaterialMode
import com.kimo.core.depth.DepthRenderModulePlan
import com.kimo.core.depth.DepthTextTemplateEngine
import com.kimo.core.model.DepthRevealAnimation
import com.kimo.core.model.DepthTypographySpec
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Resolves gradient color stops including the new Chrome, Glass, Cyberpunk, and Holographic
 * material palettes shared across all 25 parameter-driven templates.
 */
fun resolveExtendedDepthGradientColors(
    gradientStyleId: String,
    primaryColor: Color,
    accentColor: Color,
    materialMode: DepthMaterialMode = DepthMaterialMode.NONE
): List<Color> = when {
    materialMode == DepthMaterialMode.CHROME || gradientStyleId.equals("chrome", true) -> listOf(
        Color(0xFFFFFFFF),
        Color(0xFF94A3B8),
        Color(0xFF1E293B),
        Color(0xFFF8FAFC),
        Color(0xFF64748B)
    )
    materialMode == DepthMaterialMode.GLASS || gradientStyleId.equals("glass", true) -> listOf(
        Color.White.copy(alpha = 0.88f),
        primaryColor.copy(alpha = 0.42f),
        accentColor.copy(alpha = 0.56f),
        Color.White.copy(alpha = 0.72f)
    )
    materialMode == DepthMaterialMode.HOLOGRAPHIC || gradientStyleId.equals("holographic", true) -> listOf(
        Color(0xFF67E8F9),
        Color(0xFFA78BFA),
        Color(0xFFF472B6),
        Color(0xFFFDE047),
        Color(0xFF6EE7B7)
    )
    gradientStyleId.equals("cyberpunk", true) -> listOf(
        Color(0xFFFF2A85),
        Color(0xFFEC4899),
        Color(0xFF8B5CF6),
        Color(0xFF00F0FF)
    )
    gradientStyleId.equals("sunset", true) -> listOf(Color(0xFFFFE082), Color(0xFFFF8A65), Color(0xFFEC4899))
    gradientStyleId.equals("cyber", true) -> listOf(Color(0xFFE0F2FE), Color(0xFF38BDF8), Color(0xFFA855F7))
    gradientStyleId.equals("gold", true) -> listOf(Color(0xFFFFFBEB), Color(0xFFFDE047), Color(0xFFD97706))
    gradientStyleId.equals("solid", true) -> listOf(primaryColor, primaryColor, primaryColor)
    else -> listOf(
        primaryColor,
        primaryColor.copy(alpha = 0.92f),
        accentColor.copy(alpha = 0.86f)
    )
}

/**
 * Reusable Compose rendering module: Volumetric light rays drawn behind typography.
 */
@Composable
fun DepthVolumetricRaysLayer(
    accentColor: Color,
    intensity: Float,
    revealProgress: Float,
    modifier: Modifier = Modifier
) {
    val clamped = intensity.coerceIn(0.1f, 1f)
    val drift = (revealProgress - 0.5f) * 0.14f
    Canvas(modifier = modifier.fillMaxSize()) {
        val origin = Offset(size.width * (0.5f + drift), -size.height * 0.15f)
        val rayColors = listOf(
            accentColor.copy(alpha = 0.30f * clamped),
            accentColor.copy(alpha = 0.08f * clamped),
            Color.Transparent
        )
        listOf(-0.34f, -0.10f, 0.16f, 0.38f).forEachIndexed { i, spread ->
            val halfW = size.width * (0.10f + (i % 2) * 0.05f)
            val endX = size.width * (0.5f + spread + drift * 0.8f)
            val path = Path().apply {
                moveTo(origin.x - halfW * 0.18f, origin.y)
                lineTo(origin.x + halfW * 0.18f, origin.y)
                lineTo(endX + halfW, size.height * 1.1f)
                lineTo(endX - halfW, size.height * 1.1f)
                close()
            }
            drawPath(
                path = path,
                brush = Brush.verticalGradient(colors = rayColors, startY = 0f, endY = size.height)
            )
        }
    }
}

/**
 * Reusable Compose rendering module: Subject cast drop shadow and neon rim edge halo.
 * Draws right behind/around the foreground cutout bitmap using cached alpha silhouette.
 */
@Composable
fun DepthSubjectShadowAndRimLayer(
    foregroundCutout: Bitmap,
    plan: DepthRenderModulePlan,
    spec: DepthTypographySpec,
    contentScale: ContentScale,
    modifier: Modifier = Modifier
) {
    if (!plan.subjectShadowEnabled && !plan.subjectEdgeRimEnabled) return
    val imageBitmap = remember(foregroundCutout) { foregroundCutout.asImageBitmap() }
    val accent = Color(spec.accentColorHex)

    Box(modifier = modifier.fillMaxSize()) {
        // Module: Cast subject drop-shadow onto the typography behind the person
        if (plan.subjectShadowEnabled) {
            val shadowAlpha = (0.35f + spec.shadowOpacity.coerceIn(0f, 1f) * 0.55f).coerceIn(0.25f, 0.88f)
            Image(
                bitmap = imageBitmap,
                contentDescription = null,
                contentScale = contentScale,
                colorFilter = ColorFilter.tint(Color.Black.copy(alpha = shadowAlpha), BlendMode.SrcIn),
                modifier = Modifier
                    .fillMaxSize()
                    .offset { IntOffset(14, 18) }
                    .blur(12.dp)
            )
        }

        // Module: Neon/holographic rim glow around the subject's silhouette
        if (plan.subjectEdgeRimEnabled) {
            val rimAlpha = (0.45f + spec.glowIntensity.coerceIn(0.1f, 1f) * 0.5f).coerceIn(0.35f, 0.95f)
            Image(
                bitmap = imageBitmap,
                contentDescription = null,
                contentScale = contentScale,
                colorFilter = ColorFilter.tint(accent.copy(alpha = rimAlpha), BlendMode.SrcIn),
                modifier = Modifier
                    .fillMaxSize()
                    .offset { IntOffset(-5, 0) }
                    .blur((5f + spec.glowIntensity * 9f).dp)
            )
            Image(
                bitmap = imageBitmap,
                contentDescription = null,
                contentScale = contentScale,
                colorFilter = ColorFilter.tint(
                    Color(spec.primaryColorHex).copy(alpha = rimAlpha * 0.72f),
                    BlendMode.SrcIn
                ),
                modifier = Modifier
                    .fillMaxSize()
                    .offset { IntOffset(5, 0) }
                    .blur((4f + spec.glowIntensity * 7f).dp)
            )
        }
    }
}

/**
 * Reusable parameterized Compose text renderer combining:
 * - Motion Echo layers
 * - Digital Glitch RGB channel separation & Liquid Melt wave offset
 * - Multi-layer 3D Extrusion & Bevel highlight
 * - Material shader brushes (Chrome, Liquid Glass, Bubble, Beveled Gold, Holographic)
 * - Glow & Lighting (Neon Rim, Cyberpunk dual-color bloom, Electric Pulse)
 * - Perspective & Parallax transforms
 * - Depth / Atmospheric blur
 */
@Composable
fun ParameterizedDepthHeadlineBlock(
    text: String,
    spec: DepthTypographySpec,
    plan: DepthRenderModulePlan,
    fontFamily: FontFamily,
    sizeSp: Float,
    revealProgress: Float,
    eased: Float,
    modifier: Modifier = Modifier,
    isThumbnail: Boolean = false
) {
    val primaryColor = Color(spec.primaryColorHex)
    val accentColor = Color(spec.accentColorHex)
    val extrusionColor = Color(spec.extrusionColorHex)
    val gradColors = remember(
        spec.gradientStyleId,
        spec.primaryColorHex,
        spec.accentColorHex,
        plan.materialMode
    ) {
        resolveExtendedDepthGradientColors(
            gradientStyleId = spec.gradientStyleId,
            primaryColor = primaryColor,
            accentColor = accentColor,
            materialMode = plan.materialMode
        )
    }

    val pulseFactor = if (plan.lightingMode == DepthLightingMode.ELECTRIC_PULSE) {
        0.74f + 0.26f * kotlin.math.abs(sin(revealProgress * PI.toFloat() * 7f))
    } else {
        1f
    }

    val shadowBlur = when (plan.lightingMode) {
        DepthLightingMode.NEON_RIM -> (14f + spec.glowIntensity * 28f) * if (isThumbnail) 0.45f else 1f
        DepthLightingMode.CYBERPUNK -> (18f + spec.glowIntensity * 34f) * if (isThumbnail) 0.45f else 1f
        DepthLightingMode.VOLUMETRIC -> (22f + spec.glowIntensity * 24f) * if (isThumbnail) 0.45f else 1f
        DepthLightingMode.ELECTRIC_PULSE -> (20f + spec.glowIntensity * 32f * pulseFactor) * if (isThumbnail) 0.45f else 1f
        DepthLightingMode.NONE -> (10f + spec.shadowOpacity * 16f) * if (isThumbnail) 0.4f else 1f
    }

    val mainShadow = when {
        plan.lightingMode != DepthLightingMode.NONE -> Shadow(
            color = accentColor.copy(alpha = (0.45f + spec.glowIntensity * 0.45f) * pulseFactor),
            offset = Offset.Zero,
            blurRadius = shadowBlur
        )
        spec.shadowOpacity > 0.03f -> Shadow(
            color = Color.Black.copy(alpha = spec.shadowOpacity.coerceIn(0f, 0.9f)),
            offset = Offset(0f, if (isThumbnail) 2f else 6f),
            blurRadius = shadowBlur
        )
        else -> null
    }

    val mainBrush = remember(gradColors, plan.materialMode, revealProgress) {
        when (plan.materialMode) {
            DepthMaterialMode.HOLOGRAPHIC -> Brush.linearGradient(colors = gradColors)
            DepthMaterialMode.CHROME,
            DepthMaterialMode.BEVELED_GOLD -> Brush.verticalGradient(colors = gradColors)
            else -> Brush.verticalGradient(colors = gradColors)
        }
    }

    val mainStyle = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Black,
        fontSize = sizeSp.sp,
        lineHeight = (sizeSp * 0.93f).sp,
        letterSpacing = (sizeSp * spec.letterSpacingEm).sp,
        brush = mainBrush,
        shadow = mainShadow
    )
    // Separate flat style without brush so secondary passes cleanly specify solid colors
    val flatStyle = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Black,
        fontSize = sizeSp.sp,
        lineHeight = (sizeSp * 0.93f).sp,
        letterSpacing = (sizeSp * spec.letterSpacingEm).sp
    )

    val meltOffsetY = if (plan.distortionMode == DepthDistortionMode.LIQUID_MELT) {
        sin(revealProgress * PI.toFloat() * 3f) * (spec.distortionAmount * if (isThumbnail) 2.5f else 7f)
    } else {
        0f
    }
    val stretchX = if (plan.kineticMode == DepthKineticMode.STRETCH) {
        1f + (1f - eased) * 0.34f + (spec.parallaxStrength * 0.08f)
    } else {
        1f
    }
    val stretchY = if (plan.kineticMode == DepthKineticMode.STRETCH) {
        1f - (1f - eased) * 0.14f
    } else {
        1f
    }
    val blurDp = if (plan.depthBlurActive && !isThumbnail) {
        (spec.blurRadius * 9f).dp
    } else if (plan.depthBlurActive && isThumbnail) {
        (spec.blurRadius * 1.4f).dp
    } else {
        0.dp
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .graphicsLayer {
                rotationX = spec.perspectiveX.coerceIn(-45f, 45f)
                rotationY = spec.perspectiveY.coerceIn(-45f, 45f)
                rotationZ = spec.perspectiveZ.coerceIn(-45f, 45f)
                cameraDistance = 12f * density
                scaleX = stretchX
                scaleY = stretchY
                if (plan.parallaxActive && !isThumbnail) {
                    translationX += (eased - 0.5f) * spec.parallaxStrength * 46f
                    translationY += (1f - eased) * spec.parallaxStrength * 28f
                }
                translationY += meltOffsetY
            }
            .then(if (blurDp > 0.dp) Modifier.blur(blurDp) else Modifier)
            .alpha(if (plan.materialMode == DepthMaterialMode.GLASS) 0.90f else pulseFactor.coerceIn(0.65f, 1f))
    ) {
        // Module: Motion Echo trail copies
        if (plan.echoLayerCount > 0) {
            val step = if (isThumbnail) 4f else 11f
            for (i in plan.echoLayerCount downTo 1) {
                val ratio = i.toFloat() / (plan.echoLayerCount + 1).toFloat()
                Text(
                    text = text,
                    style = flatStyle.copy(
                        color = accentColor.copy(alpha = (0.34f * (1f - ratio * 0.72f)))
                    ),
                    textAlign = TextAlign.Center,
                    maxLines = if (isThumbnail) 1 else 2,
                    softWrap = !isThumbnail,
                    modifier = Modifier.graphicsLayer {
                        translationY = i * step * (0.6f + (1f - eased) * 0.9f)
                        translationX = if (spec.revealAnimation == DepthRevealAnimation.MASKED_SLIDE) -i * step * 0.5f else 0f
                        scaleX = 1f - ratio * 0.06f
                        scaleY = 1f - ratio * 0.06f
                    }
                )
            }
        }

        // Module: Volumetric / Cyberpunk outer bloom backpass
        if (plan.lightingMode == DepthLightingMode.CYBERPUNK || plan.lightingMode == DepthLightingMode.NEON_RIM) {
            val bloomColor = if (plan.lightingMode == DepthLightingMode.CYBERPUNK) Color(0xFF00F0FF) else accentColor
            Text(
                text = text,
                style = flatStyle.copy(
                    color = bloomColor.copy(alpha = 0.52f * spec.glowIntensity.coerceIn(0.2f, 1f)),
                    shadow = Shadow(
                        color = bloomColor.copy(alpha = 0.85f),
                        offset = Offset.Zero,
                        blurRadius = shadowBlur * 1.4f
                    )
                ),
                textAlign = TextAlign.Center,
                maxLines = if (isThumbnail) 1 else 2,
                softWrap = !isThumbnail,
                modifier = if (isThumbnail) Modifier else Modifier.blur(2.dp)
            )
        }

        // Module: Digital Glitch RGB channel separation
        if (plan.distortionMode == DepthDistortionMode.GLITCH && spec.distortionAmount > 0.05f) {
            val split = (if (isThumbnail) 3f else 9f) * spec.distortionAmount.coerceIn(0.1f, 1f)
            Text(
                text = text,
                style = flatStyle.copy(color = Color(0xFFFF006E).copy(alpha = 0.82f)),
                textAlign = TextAlign.Center,
                maxLines = if (isThumbnail) 1 else 2,
                softWrap = !isThumbnail,
                modifier = Modifier.graphicsLayer { translationX = -split; translationY = split * 0.16f }
            )
            Text(
                text = text,
                style = flatStyle.copy(color = Color(0xFF00F5D4).copy(alpha = 0.82f)),
                textAlign = TextAlign.Center,
                maxLines = if (isThumbnail) 1 else 2,
                softWrap = !isThumbnail,
                modifier = Modifier.graphicsLayer { translationX = split; translationY = -split * 0.16f }
            )
        }

        // Module: Multi-layer 3D Extrusion stack
        if (plan.extrusionActive && plan.extrusionLayerCount > 0) {
            val stepPx = (if (isThumbnail) 0.9f else 2.2f) * (0.5f + spec.extrusionDepth)
            for (i in plan.extrusionLayerCount downTo 1) {
                val shade = 0.55f + 0.45f * (1f - i.toFloat() / plan.extrusionLayerCount.toFloat())
                val layerColor = Color(
                    red = (extrusionColor.red * shade).coerceIn(0f, 1f),
                    green = (extrusionColor.green * shade).coerceIn(0f, 1f),
                    blue = (extrusionColor.blue * shade).coerceIn(0f, 1f),
                    alpha = 1f
                )
                Text(
                    text = text,
                    style = flatStyle.copy(color = layerColor),
                    textAlign = TextAlign.Center,
                    maxLines = if (isThumbnail) 1 else 2,
                    softWrap = !isThumbnail,
                    modifier = Modifier.graphicsLayer {
                        translationX = i * stepPx
                        translationY = i * stepPx * 1.15f
                    }
                )
            }
        }

        // Module: Liquid Melt vertical drip ghost pass
        if (plan.distortionMode == DepthDistortionMode.LIQUID_MELT) {
            Text(
                text = text,
                style = flatStyle.copy(color = accentColor.copy(alpha = 0.50f)),
                textAlign = TextAlign.Center,
                maxLines = if (isThumbnail) 1 else 2,
                softWrap = !isThumbnail,
                modifier = Modifier.graphicsLayer {
                    scaleY = 1.14f + spec.distortionAmount * 0.18f
                    translationY = if (isThumbnail) 2f else 8f * spec.distortionAmount
                }
            )
        }

        // Module: Glass/Bevel specular rim stroke behind primary face
        if (spec.bevelSize > 0.08f || plan.materialMode == DepthMaterialMode.GLASS || plan.materialMode == DepthMaterialMode.BUBBLE) {
            Text(
                text = text,
                style = flatStyle.copy(
                    color = Color.White.copy(
                        alpha = when (plan.materialMode) {
                            DepthMaterialMode.GLASS -> 0.85f
                            DepthMaterialMode.BUBBLE -> 0.72f
                            else -> 0.42f + spec.bevelSize * 0.35f
                        }
                    ),
                    drawStyle = Stroke(width = if (isThumbnail) 1.6f else (2.5f + spec.bevelSize * 4f))
                ),
                textAlign = TextAlign.Center,
                maxLines = if (isThumbnail) 1 else 2,
                softWrap = !isThumbnail
            )
        }

        // Primary face
        Text(
            text = text,
            style = mainStyle,
            textAlign = TextAlign.Center,
            maxLines = if (isThumbnail) 1 else 2,
            softWrap = !isThumbnail,
            overflow = TextOverflow.Clip
        )
    }
}

/**
 * Real rendered miniature preview card for the 25-template picker UI.
 * Reuses [ParameterizedDepthHeadlineBlock] and silhouette occlusion so every template tile
 * shows an authentic live preview of its actual rendering modules.
 */
@Composable
fun DepthTypographyThumbnailPreview(
    spec: DepthTypographySpec,
    modifier: Modifier = Modifier
) {
    val plan = remember(spec) { DepthTextTemplateEngine.resolveModulePlan(spec) }
    val fontFamily = remember(spec.fontId) { resolveEditorialDisplayFont(spec.fontId) }
    val displayText = remember(spec.headline, spec.uppercase) {
        val raw = spec.headline.ifBlank { "DEPTH" }.take(8)
        if (spec.uppercase) raw.uppercase() else raw
    }
    val accent = Color(spec.accentColorHex)

    Box(
        modifier = modifier
            .background(
                Brush.linearGradient(
                    colors = when (plan.lightingMode) {
                        DepthLightingMode.CYBERPUNK -> listOf(Color(0xFF140826), Color(0xFF0A1B2E))
                        DepthLightingMode.VOLUMETRIC -> listOf(Color(0xFF1A160B), Color(0xFF0D0F14))
                        DepthLightingMode.NEON_RIM -> listOf(Color(0xFF081421), Color(0xFF121A2B))
                        else -> listOf(Color(0xFF11151E), Color(0xFF1C2333))
                    }
                )
            )
    ) {
        if (plan.lightingMode == DepthLightingMode.VOLUMETRIC) {
            DepthVolumetricRaysLayer(
                accentColor = accent,
                intensity = spec.glowIntensity,
                revealProgress = 0.65f
            )
        }

        // Rendered typography using the shared module stack
        Box(
            contentAlignment = if (plan.splitSandwich) Alignment.TopCenter else Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 4.dp, vertical = 4.dp)
        ) {
            ParameterizedDepthHeadlineBlock(
                text = displayText,
                spec = spec,
                plan = plan,
                fontFamily = fontFamily,
                sizeSp = if (plan.giantBackground) 23f else 18f,
                revealProgress = 0.85f,
                eased = 0.92f,
                isThumbnail = true
            )
        }

        // Subtle subject silhouette overlay for subject-aware templates (Behind/Sandwich/Shadow/Rim)
        if (plan.subjectMaskActive) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width * 0.5f
                val headR = size.minDimension * 0.145f
                val headCy = size.height * 0.44f
                val body = Path().apply {
                    moveTo(cx - size.width * 0.24f, size.height)
                    cubicTo(
                        cx - size.width * 0.24f, size.height * 0.66f,
                        cx - size.width * 0.12f, size.height * 0.58f,
                        cx, size.height * 0.58f
                    )
                    cubicTo(
                        cx + size.width * 0.12f, size.height * 0.58f,
                        cx + size.width * 0.24f, size.height * 0.66f,
                        cx + size.width * 0.24f, size.height
                    )
                    close()
                }
                if (plan.subjectEdgeRimEnabled) {
                    drawCircle(
                        color = accent.copy(alpha = 0.65f),
                        radius = headR + 2.5f,
                        center = Offset(cx, headCy)
                    )
                    drawPath(body, color = accent.copy(alpha = 0.55f), style = Stroke(width = 3.5f))
                }
                drawCircle(color = Color(0xFF0A0D12).copy(alpha = 0.88f), radius = headR, center = Offset(cx, headCy))
                drawPath(body, color = Color(0xFF0A0D12).copy(alpha = 0.90f))
            }
        }

        // Split Sandwich puts kicker pill in front of the silhouette
        if (plan.splitSandwich && spec.kicker.isNotBlank()) {
            Column(
                verticalArrangement = Arrangement.Bottom,
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = 5.dp)
            ) {
                Text(
                    text = spec.kicker.uppercase(),
                    color = accent,
                    fontSize = 6.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    maxLines = 1
                )
            }
        }
    }
}
