package com.kimo.design.tokens

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.kimo.core.database.AccentPalette
import com.kimo.core.database.ThemeMode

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
        outline = KimoPalette.StudioOutline,
        error = KimoPalette.ErrorCoral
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
        outline = KimoPalette.StudioOutline,
        error = KimoPalette.ErrorCoral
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
        outline = KimoPalette.StudioOutline,
        error = KimoPalette.ErrorCoral
    )
}

private val LightStudioScheme = lightColorScheme(
    primary = KimoPalette.LightPrimary,
    onPrimary = Color.White,
    primaryContainer = KimoPalette.IceCyan,
    onPrimaryContainer = KimoPalette.OnAccentDark,
    secondary = KimoPalette.LightSecondary,
    onSecondary = Color.White,
    secondaryContainer = KimoPalette.MintGlow,
    onSecondaryContainer = KimoPalette.OnAccentDark,
    tertiary = Color(0xFF5652A8),
    background = KimoPalette.LightBackground,
    onBackground = KimoPalette.LightTextPrimary,
    surface = KimoPalette.LightSurface,
    onSurface = KimoPalette.LightTextPrimary,
    surfaceVariant = KimoPalette.LightSurfaceVariant,
    onSurfaceVariant = KimoPalette.LightTextSecondary,
    outline = Color(0xFFCBD5E4),
    error = Color(0xFFBA1A1A)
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

    MaterialTheme(
        colorScheme = colorScheme,
        typography = KimoTypography,
        shapes = KimoShapes,
        content = content
    )
}
