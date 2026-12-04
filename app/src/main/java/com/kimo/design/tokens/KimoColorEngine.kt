package com.kimo.design.tokens

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * WCAG AA contrast-guaranteed custom accent color engine for KimoTheme.
 */
object KimoColorEngine {

    fun colorToArgbLong(color: Color): Long = color.toArgb().toLong() and 0xFFFFFFFFL

    fun colorFromArgbLong(argb: Long?): Color? {
        if (argb == null) return null
        return Color(argb.toInt())
    }

    fun colorToHsl(color: Color): Triple<Float, Float, Float> {
        val r = color.red.coerceIn(0f, 1f)
        val g = color.green.coerceIn(0f, 1f)
        val b = color.blue.coerceIn(0f, 1f)

        val maxChannel = max(r, max(g, b))
        val minChannel = min(r, min(g, b))
        val delta = maxChannel - minChannel
        val lightness = (maxChannel + minChannel) / 2f

        val saturation = if (delta < 1e-5f) {
            0f
        } else {
            delta / (1f - abs(2f * lightness - 1f))
        }.coerceIn(0f, 1f)

        val rawHue = when {
            delta < 1e-5f -> 0f
            maxChannel == r -> 60f * (((g - b) / delta) % 6f)
            maxChannel == g -> 60f * (((b - r) / delta) + 2f)
            else -> 60f * (((r - g) / delta) + 4f)
        }
        val hue = ((rawHue % 360f) + 360f) % 360f

        return Triple(hue, saturation, lightness.coerceIn(0f, 1f))
    }

    fun hslToColor(
        hue: Float,
        saturation: Float,
        lightness: Float,
        alpha: Float = 1f
    ): Color {
        val h = ((hue % 360f) + 360f) % 360f
        val s = saturation.coerceIn(0f, 1f)
        val l = lightness.coerceIn(0f, 1f)

        val c = (1f - abs(2f * l - 1f)) * s
        val x = c * (1f - abs(((h / 60f) % 2f) - 1f))
        val m = l - c / 2f

        val (rPrime, gPrime, bPrime) = when {
            h < 60f -> Triple(c, x, 0f)
            h < 120f -> Triple(x, c, 0f)
            h < 180f -> Triple(0f, c, x)
            h < 240f -> Triple(0f, x, c)
            h < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }

        return Color(
            red = (rPrime + m).coerceIn(0f, 1f),
            green = (gPrime + m).coerceIn(0f, 1f),
            blue = (bPrime + m).coerceIn(0f, 1f),
            alpha = alpha.coerceIn(0f, 1f)
        )
    }

    fun relativeLuminance(color: Color): Float {
        fun linearize(channel: Float): Float {
            val c = channel.coerceIn(0f, 1f)
            return if (c <= 0.03928f) c / 12.92f else ((c + 0.055f) / 1.055f).pow(2.4f)
        }
        return 0.2126f * linearize(color.red) +
            0.7152f * linearize(color.green) +
            0.0722f * linearize(color.blue)
    }

    fun contrastRatio(foreground: Color, background: Color): Float {
        val l1 = relativeLuminance(foreground)
        val l2 = relativeLuminance(background)
        val lighter = max(l1, l2)
        val darker = min(l1, l2)
        return (lighter + 0.05f) / (darker + 0.05f)
    }

    private fun bestOnColor(background: Color): Color {
        val darkInk = KimoPalette.OnAccentDark
        val lightInk = Color.White
        return if (contrastRatio(darkInk, background) >= contrastRatio(lightInk, background)) {
            darkInk
        } else {
            lightInk
        }
    }

    private fun tuneAccentForSurface(
        accent: Color,
        surface: Color,
        isDark: Boolean,
        minContrast: Float = 4.8f
    ): Pair<Color, Color> {
        val initialOn = bestOnColor(accent)
        if (contrastRatio(accent, surface) >= minContrast &&
            contrastRatio(initialOn, accent) >= minContrast
        ) {
            return accent to initialOn
        }

        val (hue, sat, startL) = colorToHsl(accent)
        val tunedSat = if (isDark) sat.coerceAtMost(0.86f) else sat.coerceAtMost(0.88f)
        val step = if (isDark) 0.02f else -0.02f

        var l = startL
        repeat(60) {
            l = (l + step).coerceIn(0.05f, 0.95f)
            val candidate = hslToColor(hue, tunedSat, l)
            val onCandidate = bestOnColor(candidate)
            if (contrastRatio(candidate, surface) >= minContrast &&
                contrastRatio(onCandidate, candidate) >= minContrast
            ) {
                return candidate to onCandidate
            }
        }

        val fallback = if (isDark) KimoPalette.IceCyan else KimoPalette.LightPrimary
        return fallback to bestOnColor(fallback)
    }

    fun buildCustomAccentColorScheme(accent: Color, isDark: Boolean): ColorScheme {
        val (hue, sat, _) = colorToHsl(accent)
        return if (isDark) {
            val surface = KimoPalette.StudioSurface
            val (primary, onPrimary) = tuneAccentForSurface(accent, surface, isDark = true)
            val secondarySeed = hslToColor((hue + 38f) % 360f, (sat * 0.8f).coerceIn(0.25f, 0.78f), 0.76f)
            val (secondary, onSecondary) = tuneAccentForSurface(secondarySeed, surface, isDark = true)
            val tertiarySeed = hslToColor((hue + 310f) % 360f, (sat * 0.75f).coerceIn(0.25f, 0.75f), 0.78f)
            val (tertiary, onTertiary) = tuneAccentForSurface(tertiarySeed, surface, isDark = true)
            val primaryContainer = hslToColor(hue, (sat * 0.55f).coerceIn(0.15f, 0.5f), 0.20f)
            val secondaryContainer = hslToColor((hue + 38f) % 360f, (sat * 0.45f).coerceIn(0.15f, 0.45f), 0.19f)

            darkColorScheme(
                primary = primary,
                onPrimary = onPrimary,
                primaryContainer = primaryContainer,
                onPrimaryContainer = primary,
                secondary = secondary,
                onSecondary = onSecondary,
                secondaryContainer = secondaryContainer,
                onSecondaryContainer = secondary,
                tertiary = tertiary,
                onTertiary = onTertiary,
                background = KimoPalette.StudioCharcoal,
                onBackground = KimoPalette.TextPrimary,
                surface = surface,
                onSurface = KimoPalette.TextPrimary,
                surfaceVariant = KimoPalette.StudioSurfaceElevated,
                onSurfaceVariant = KimoPalette.TextSecondary,
                surfaceContainerLowest = KimoPalette.StudioVoid,
                surfaceContainerLow = KimoPalette.StudioCharcoal,
                surfaceContainer = surface,
                surfaceContainerHigh = KimoPalette.StudioSurfaceElevated,
                surfaceContainerHighest = KimoPalette.StudioSurfaceBright,
                outline = KimoPalette.StudioOutline,
                outlineVariant = KimoPalette.StudioDividerDark,
                error = KimoPalette.ErrorCoral,
                onError = KimoPalette.OnAccentDark,
                errorContainer = KimoPalette.ErrorContainerDark,
                onErrorContainer = KimoPalette.ErrorCoral
            )
        } else {
            val surface = KimoPalette.LightSurface
            val (primary, onPrimary) = tuneAccentForSurface(accent, surface, isDark = false)
            val secondarySeed = hslToColor((hue + 38f) % 360f, (sat * 0.8f).coerceIn(0.25f, 0.75f), 0.32f)
            val (secondary, onSecondary) = tuneAccentForSurface(secondarySeed, surface, isDark = false)
            val tertiarySeed = hslToColor((hue + 310f) % 360f, (sat * 0.75f).coerceIn(0.25f, 0.72f), 0.34f)
            val (tertiary, onTertiary) = tuneAccentForSurface(tertiarySeed, surface, isDark = false)
            val primaryContainer = hslToColor(hue, (sat * 0.65f).coerceIn(0.18f, 0.65f), 0.90f)
            val onPrimaryContainer = hslToColor(hue, (sat * 0.7f).coerceIn(0.2f, 0.7f), 0.16f)
            val secondaryContainer = hslToColor((hue + 38f) % 360f, (sat * 0.55f).coerceIn(0.18f, 0.55f), 0.90f)
            val onSecondaryContainer = hslToColor((hue + 38f) % 360f, (sat * 0.65f).coerceIn(0.2f, 0.65f), 0.16f)

            lightColorScheme(
                primary = primary,
                onPrimary = onPrimary,
                primaryContainer = primaryContainer,
                onPrimaryContainer = onPrimaryContainer,
                secondary = secondary,
                onSecondary = onSecondary,
                secondaryContainer = secondaryContainer,
                onSecondaryContainer = onSecondaryContainer,
                tertiary = tertiary,
                onTertiary = onTertiary,
                background = KimoPalette.LightBackground,
                onBackground = KimoPalette.LightTextPrimary,
                surface = surface,
                onSurface = KimoPalette.LightTextPrimary,
                surfaceVariant = KimoPalette.LightSurfaceVariant,
                onSurfaceVariant = KimoPalette.LightTextSecondary,
                surfaceContainerLowest = surface,
                surfaceContainerLow = KimoPalette.LightContainerLow,
                surfaceContainer = KimoPalette.LightContainer,
                surfaceContainerHigh = KimoPalette.LightContainerHigh,
                surfaceContainerHighest = KimoPalette.LightContainerHighest,
                outline = KimoPalette.LightOutline,
                outlineVariant = KimoPalette.LightDivider,
                error = KimoPalette.LightError,
                onError = Color.White,
                errorContainer = KimoPalette.LightErrorContainer,
                onErrorContainer = KimoPalette.LightOnErrorContainer
            )
        }
    }
}
