package com.kimo.features.studio

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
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
import com.kimo.core.model.DepthRevealAnimation
import com.kimo.core.model.DepthTypographySpec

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
 * Renders Layer 2 (Animated Editorial Display Typography) and Layer 3 (Segmented Foreground
 * Subject Cutout Bitmap) directly over Layer 1 (Base Video Surface).
 *
 * Because Layer 3 contains only the segmented person/subject pixels with transparent background,
 * the typography appears cleanly occluded *behind* the speaker's head and shoulders.
 *
 * @param revealProgress Normalized 0f..1f reveal progress (driven by playhead or looping preview).
 * @param foregroundCutout Optional ML Kit segmented subject RGBA bitmap drawn on top of the text.
 */
@Composable
fun BehindSubjectTypographyOverlay(
    spec: DepthTypographySpec,
    revealProgress: Float,
    foregroundCutout: Bitmap?,
    modifier: Modifier = Modifier
) {
    if (!spec.enabled || spec.headline.isBlank()) return

    val p = revealProgress.coerceIn(0f, 1f)
    // Smooth ease-out cubic for tactile cinematic settle
    val eased = 1f - (1f - p) * (1f - p) * (1f - p)

    val fontFamily = remember(spec.fontId) { resolveEditorialDisplayFont(spec.fontId) }
    val primaryColor = Color(spec.primaryColorHex)
    val accentColor = Color(spec.accentColorHex)

    val verticalBias = ((spec.verticalBias.coerceIn(0.10f, 0.82f) - 0.5f) * 2f)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .testTag("behind_subject_typography_overlay")
    ) {
        val baseHeadlineSp = (maxWidth.value * 0.21f * spec.scaleFactor.coerceIn(0.75f, 1.45f))
            .coerceIn(28f, 112f)
        val kickerSp = (baseHeadlineSp * 0.24f).coerceIn(10f, 20f)
        val words = remember(spec.headline) {
            spec.headline.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        }

        // LAYER 2: Animated Editorial Typography (sits behind foreground subject)
        Box(
            contentAlignment = BiasAlignment(0f, verticalBias),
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
            ) {
                if (spec.kicker.isNotBlank()) {
                    Text(
                        text = spec.kicker.uppercase(),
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
                    Text(
                        text = line1.uppercase(),
                        style = editorialHeadlineStyle(
                            fontFamily = fontFamily,
                            sizeSp = baseHeadlineSp,
                            letterSpacingEm = spec.letterSpacingEm,
                            primaryColor = primaryColor,
                            accentColor = accentColor
                        ),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.graphicsLayer { translationX = -spread }
                    )
                    Text(
                        text = line2.uppercase(),
                        style = editorialHeadlineStyle(
                            fontFamily = fontFamily,
                            sizeSp = baseHeadlineSp,
                            letterSpacingEm = spec.letterSpacingEm,
                            primaryColor = primaryColor,
                            accentColor = accentColor
                        ),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.graphicsLayer { translationX = spread }
                    )
                } else {
                    Text(
                        text = spec.headline.uppercase(),
                        style = editorialHeadlineStyle(
                            fontFamily = fontFamily,
                            sizeSp = baseHeadlineSp,
                            letterSpacingEm = spec.letterSpacingEm,
                            primaryColor = primaryColor,
                            accentColor = accentColor
                        ),
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Clip
                    )
                }
            }
        }

        // LAYER 3: Foreground Subject Cutout (occludes typography behind head & shoulders)
        if (spec.cutoutOcclusionEnabled && foregroundCutout != null && !foregroundCutout.isRecycled) {
            val imageBitmap = remember(foregroundCutout) { foregroundCutout.asImageBitmap() }
            Image(
                bitmap = imageBitmap,
                contentDescription = "Subject cutout foreground layer",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

private fun editorialHeadlineStyle(
    fontFamily: FontFamily,
    sizeSp: Float,
    letterSpacingEm: Float,
    primaryColor: Color,
    accentColor: Color
): TextStyle {
    return TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Black,
        fontSize = sizeSp.sp,
        lineHeight = (sizeSp * 0.94f).sp,
        letterSpacing = (sizeSp * letterSpacingEm).sp,
        brush = Brush.verticalGradient(
            colors = listOf(
                primaryColor,
                primaryColor.copy(alpha = 0.92f),
                accentColor.copy(alpha = 0.85f)
            )
        ),
        shadow = Shadow(
            color = Color.Black.copy(alpha = 0.42f),
            offset = Offset(0f, 6f),
            blurRadius = 18f
        )
    )
}
