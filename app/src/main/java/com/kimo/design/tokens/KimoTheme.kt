package com.kimo.design.tokens

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.kimo.core.database.AccentPalette
import com.kimo.core.database.ThemeMode

@Immutable
data class KimoSemanticColors(
    val mediaStageBackground: Color,
    val mediaStageOnSurface: Color,
    val trackVideo: Color,
    val trackAudio: Color,
    val trackVoiceover: Color,
    val trackText: Color,
    val trackSubtitle: Color,
    val trackOverlay: Color,
    val trackEffect: Color,
    val keyframeActive: Color,
    val keyframeIdle: Color,
    val success: Color,
    val warning: Color,
    val info: Color,
    val destructive: Color,
    val dottedCanvasBackground: Color,
    val dottedCanvasDot: Color,
    val dottedCanvasText: Color,
    val dottedCanvasPlaceholder: Color
)

private val DarkKimoSemanticColors = KimoSemanticColors(
    mediaStageBackground = Color(0xFF05070B),
    mediaStageOnSurface = Color(0xFFF4F7FB),
    trackVideo = Color(0xFF3E8EDE),
    trackAudio = Color(0xFF3AD09E),
    trackVoiceover = Color(0xFF53C5D8),
    trackText = Color(0xFF9F9BFF),
    trackSubtitle = Color(0xFFF2B950),
    trackOverlay = Color(0xFF7CB7FF),
    trackEffect = Color(0xFFD58AF6),
    keyframeActive = Color(0xFFBCE3FA),
    keyframeIdle = Color(0xFFF6C667),
    success = Color(0xFF6CE5B1),
    warning = Color(0xFFF6C667),
    info = Color(0xFFBCE3FA),
    destructive = Color(0xFFFF7A85),
    dottedCanvasBackground = Color(0xFFEAF1F8),
    dottedCanvasDot = Color(0xFF9EB0C7).copy(alpha = 0.35f),
    dottedCanvasText = Color(0xFF0E1420),
    dottedCanvasPlaceholder = Color(0xFF5D6B7E)
)

private val LightKimoSemanticColors = KimoSemanticColors(
    mediaStageBackground = Color(0xFF0B0E14),
    mediaStageOnSurface = Color(0xFFF4F7FB),
    trackVideo = Color(0xFF0D6494),
    trackAudio = Color(0xFF0D7A5F),
    trackVoiceover = Color(0xFF0E7490),
    trackText = Color(0xFF5652A8),
    trackSubtitle = Color(0xFFB4690E),
    trackOverlay = Color(0xFF2563EB),
    trackEffect = Color(0xFF7E22CE),
    keyframeActive = Color(0xFF0D6494),
    keyframeIdle = Color(0xFFB4690E),
    success = Color(0xFF0D7A5F),
    warning = Color(0xFFB4690E),
    info = Color(0xFF0D6494),
    destructive = Color(0xFFBA1A1A),
    dottedCanvasBackground = Color(0xFFEAF1F8),
    dottedCanvasDot = Color(0xFF9EB0C7).copy(alpha = 0.42f),
    dottedCanvasText = Color(0xFF0E1420),
    dottedCanvasPlaceholder = Color(0xFF5D6B7E)
)

val LocalKimoSemanticColors = staticCompositionLocalOf { DarkKimoSemanticColors }

object KimoDesign {
    val colors: KimoSemanticColors
        @Composable
        @ReadOnlyComposable
        get() = LocalKimoSemanticColors.current
}

private fun darkStudioScheme(accentPalette: AccentPalette) = when (accentPalette) {
    AccentPalette.ICE_MINT -> darkColorScheme(
        primary = KimoPalette.IceCyan,
        onPrimary = KimoPalette.OnAccentDark,
        primaryContainer = KimoPalette.StudioSurfaceBright,
        onPrimaryContainer = KimoPalette.IceCyan,
        secondary = KimoPalette.MintGlow,
        onSecondary = KimoPalette.OnAccentDark,
        secondaryContainer = Color(0xFF172B27),
        onSecondaryContainer = KimoPalette.MintGlow,
        tertiary = KimoPalette.LavenderAccent,
        onTertiary = KimoPalette.OnAccentDark,
        background = KimoPalette.StudioCharcoal,
        onBackground = KimoPalette.TextPrimary,
        surface = KimoPalette.StudioSurface,
        onSurface = KimoPalette.TextPrimary,
        surfaceVariant = KimoPalette.StudioSurfaceElevated,
        onSurfaceVariant = KimoPalette.TextSecondary,
        surfaceContainerLowest = KimoPalette.StudioVoid,
        surfaceContainerLow = KimoPalette.StudioCharcoal,
        surfaceContainer = KimoPalette.StudioSurface,
        surfaceContainerHigh = KimoPalette.StudioSurfaceElevated,
        surfaceContainerHighest = KimoPalette.StudioSurfaceBright,
        outline = KimoPalette.StudioOutline,
        error = KimoPalette.ErrorCoral,
        onError = KimoPalette.OnAccentDark,
        errorContainer = Color(0xFF471B22),
        onErrorContainer = KimoPalette.ErrorCoral
    )
    AccentPalette.LAVENDER_SKY -> darkColorScheme(
        primary = KimoPalette.LavenderAccent,
        onPrimary = KimoPalette.OnAccentDark,
        primaryContainer = KimoPalette.StudioSurfaceBright,
        onPrimaryContainer = KimoPalette.LavenderAccent,
        secondary = KimoPalette.IceCyan,
        onSecondary = KimoPalette.OnAccentDark,
        tertiary = KimoPalette.MintGlow,
        background = KimoPalette.StudioCharcoal,
        onBackground = KimoPalette.TextPrimary,
        surface = KimoPalette.StudioSurface,
        onSurface = KimoPalette.TextPrimary,
        surfaceVariant = KimoPalette.StudioSurfaceElevated,
        onSurfaceVariant = KimoPalette.TextSecondary,
        surfaceContainerLowest = KimoPalette.StudioVoid,
        surfaceContainerLow = KimoPalette.StudioCharcoal,
        surfaceContainer = KimoPalette.StudioSurface,
        surfaceContainerHigh = KimoPalette.StudioSurfaceElevated,
        surfaceContainerHighest = KimoPalette.StudioSurfaceBright,
        outline = KimoPalette.StudioOutline,
        error = KimoPalette.ErrorCoral,
        onError = KimoPalette.OnAccentDark,
        errorContainer = Color(0xFF471B22),
        onErrorContainer = KimoPalette.ErrorCoral
    )
    AccentPalette.PRO_AMBER -> darkColorScheme(
        primary = KimoPalette.WarningAmber,
        onPrimary = KimoPalette.OnAccentDark,
        primaryContainer = KimoPalette.StudioSurfaceBright,
        onPrimaryContainer = KimoPalette.WarningAmber,
        secondary = KimoPalette.IceCyan,
        onSecondary = KimoPalette.OnAccentDark,
        tertiary = KimoPalette.MintGlow,
        background = KimoPalette.StudioVoid,
        onBackground = KimoPalette.TextPrimary,
        surface = KimoPalette.StudioSurface,
        onSurface = KimoPalette.TextPrimary,
        surfaceVariant = KimoPalette.StudioSurfaceElevated,
        onSurfaceVariant = KimoPalette.TextSecondary,
        surfaceContainerLowest = Color(0xFF04060A),
        surfaceContainerLow = KimoPalette.StudioVoid,
        surfaceContainer = KimoPalette.StudioSurface,
        surfaceContainerHigh = KimoPalette.StudioSurfaceElevated,
        surfaceContainerHighest = KimoPalette.StudioSurfaceBright,
        outline = KimoPalette.StudioOutline,
        error = KimoPalette.ErrorCoral,
        onError = KimoPalette.OnAccentDark,
        errorContainer = Color(0xFF471B22),
        onErrorContainer = KimoPalette.ErrorCoral
    )
}

private val LightStudioScheme = lightColorScheme(
    primary = KimoPalette.LightPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD4ECFA),
    onPrimaryContainer = KimoPalette.OnAccentDark,
    secondary = KimoPalette.LightSecondary,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCFF4E6),
    onSecondaryContainer = KimoPalette.OnAccentDark,
    tertiary = Color(0xFF5652A8),
    background = KimoPalette.LightBackground,
    onBackground = KimoPalette.LightTextPrimary,
    surface = KimoPalette.LightSurface,
    onSurface = KimoPalette.LightTextPrimary,
    surfaceVariant = KimoPalette.LightSurfaceVariant,
    onSurfaceVariant = KimoPalette.LightTextSecondary,
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF6F9FD),
    surfaceContainer = Color(0xFFEDF2F8),
    surfaceContainerHigh = Color(0xFFE3EBF4),
    surfaceContainerHighest = Color(0xFFD9E3EF),
    outline = Color(0xFFCBD5E4),
    error = Color(0xFFBA1A1A),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002)
)

@Composable
fun KimoTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    dynamicColor: Boolean = false,
    accentPalette: AccentPalette = AccentPalette.ICE_MINT,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        isDark -> darkStudioScheme(accentPalette)
        else -> LightStudioScheme
    }

    val semanticColors = if (isDark) {
        DarkKimoSemanticColors.copy(
            trackVideo = colorScheme.primary,
            trackText = colorScheme.tertiary,
            keyframeActive = colorScheme.primary,
            info = colorScheme.primary,
            destructive = colorScheme.error
        )
    } else {
        LightKimoSemanticColors.copy(
            trackVideo = colorScheme.primary,
            trackText = colorScheme.tertiary,
            keyframeActive = colorScheme.primary,
            info = colorScheme.primary,
            destructive = colorScheme.error
        )
    }

    CompositionLocalProvider(LocalKimoSemanticColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = KimoTypography,
            shapes = KimoShapes,
            content = content
        )
    }
}
