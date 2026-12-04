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
    val elevatedBackground: Color,
    val divider: Color,
    val trackVideo: Color,
    val trackAudio: Color,
    val trackVoiceover: Color,
    val trackText: Color,
    val trackSubtitle: Color,
    val trackOverlay: Color,
    val trackEffect: Color,
    val keyframeActive: Color,
    val keyframeIdle: Color,
    val active: Color,
    val selected: Color,
    val success: Color,
    val warning: Color,
    val info: Color,
    val destructive: Color,
    val recording: Color,
    val playback: Color,
    val audioWaveform: Color,
    val videoWaveform: Color,
    val selectionHandles: Color,
    val rulerNeedle: Color,
    val focusReticle: Color,
    val cameraTrayBackground: Color,
    val cameraTraySurface: Color,
    val cameraTrayIndicator: Color,
    val dottedCanvasBackground: Color,
    val dottedCanvasDot: Color,
    val dottedCanvasText: Color,
    val dottedCanvasPlaceholder: Color
)

private val DarkKimoSemanticColors = KimoSemanticColors(
    mediaStageBackground = Color(0xFF05070B),
    mediaStageOnSurface = Color(0xFFF4F7FB),
    elevatedBackground = KimoPalette.StudioSurfaceElevated,
    divider = KimoPalette.StudioDividerDark,
    trackVideo = Color(0xFF3E8EDE),
    trackAudio = Color(0xFF3AD09E),
    trackVoiceover = Color(0xFF53C5D8),
    trackText = Color(0xFF9F9BFF),
    trackSubtitle = Color(0xFFF2B950),
    trackOverlay = Color(0xFF7CB7FF),
    trackEffect = Color(0xFFD58AF6),
    keyframeActive = Color(0xFFBCE3FA),
    keyframeIdle = Color(0xFFF6C667),
    active = KimoPalette.IceCyan,
    selected = KimoPalette.IceCyan,
    success = Color(0xFF6CE5B1),
    warning = Color(0xFFF6C667),
    info = Color(0xFFBCE3FA),
    destructive = Color(0xFFFF7A85),
    recording = KimoPalette.RecordingCrimson,
    playback = KimoPalette.ActiveEmerald,
    audioWaveform = Color(0xFF3AD09E),
    videoWaveform = Color(0xFF3E8EDE),
    selectionHandles = Color(0xFFF4F7FB),
    rulerNeedle = KimoPalette.HardwareRed,
    focusReticle = KimoPalette.FocusAmber,
    cameraTrayBackground = KimoPalette.CameraTrayBackground,
    cameraTraySurface = KimoPalette.CameraTraySurface,
    cameraTrayIndicator = KimoPalette.CameraTrayIndicator,
    dottedCanvasBackground = Color(0xFFEAF1F8),
    dottedCanvasDot = Color(0xFF9EB0C7).copy(alpha = 0.35f),
    dottedCanvasText = Color(0xFF0E1420),
    dottedCanvasPlaceholder = Color(0xFF5D6B7E)
)

private val LightKimoSemanticColors = KimoSemanticColors(
    mediaStageBackground = Color(0xFF0B0E14),
    mediaStageOnSurface = Color(0xFFF4F7FB),
    elevatedBackground = KimoPalette.LightContainerHigh,
    divider = KimoPalette.LightDivider,
    trackVideo = Color(0xFF0D6494),
    trackAudio = Color(0xFF0D7A5F),
    trackVoiceover = Color(0xFF0E7490),
    trackText = Color(0xFF5652A8),
    trackSubtitle = Color(0xFFB4690E),
    trackOverlay = Color(0xFF2563EB),
    trackEffect = Color(0xFF7E22CE),
    keyframeActive = Color(0xFF0D6494),
    keyframeIdle = Color(0xFFB4690E),
    active = KimoPalette.LightPrimary,
    selected = KimoPalette.LightPrimary,
    success = Color(0xFF0D7A5F),
    warning = Color(0xFFB4690E),
    info = Color(0xFF0D6494),
    destructive = Color(0xFFBA1A1A),
    recording = KimoPalette.HardwareRed,
    playback = Color(0xFF0D7A5F),
    audioWaveform = Color(0xFF0D7A5F),
    videoWaveform = Color(0xFF0D6494),
    selectionHandles = KimoPalette.LightPrimary,
    rulerNeedle = KimoPalette.HardwareRed,
    focusReticle = KimoPalette.FocusAmber,
    cameraTrayBackground = KimoPalette.CameraTrayBackground,
    cameraTraySurface = KimoPalette.CameraTraySurface,
    cameraTrayIndicator = KimoPalette.CameraTrayIndicator,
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

    val layout: KimoLayoutTokens
        @Composable
        @ReadOnlyComposable
        get() = LocalKimoLayout.current

    val motion: KimoMotionTokens
        @Composable
        @ReadOnlyComposable
        get() = LocalKimoMotion.current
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
        outlineVariant = KimoPalette.StudioDividerDark,
        error = KimoPalette.ErrorCoral,
        onError = KimoPalette.OnAccentDark,
        errorContainer = KimoPalette.ErrorContainerDark,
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
        outlineVariant = KimoPalette.StudioDividerDark,
        error = KimoPalette.ErrorCoral,
        onError = KimoPalette.OnAccentDark,
        errorContainer = KimoPalette.ErrorContainerDark,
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
        outlineVariant = KimoPalette.StudioDividerDark,
        error = KimoPalette.ErrorCoral,
        onError = KimoPalette.OnAccentDark,
        errorContainer = KimoPalette.ErrorContainerDark,
        onErrorContainer = KimoPalette.ErrorCoral
    )
}

private fun lightStudioScheme(accentPalette: AccentPalette) = when (accentPalette) {
    AccentPalette.ICE_MINT -> lightColorScheme(
        primary = Color(0xFF00779E),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFCDEEFF),
        onPrimaryContainer = Color(0xFF002635),
        secondary = Color(0xFF0B8064),
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFC6F5E6),
        onSecondaryContainer = Color(0xFF00291E),
        tertiary = Color(0xFF5652A8),
        onTertiary = Color.White,
        background = KimoPalette.LightBackground,
        onBackground = KimoPalette.LightTextPrimary,
        surface = KimoPalette.LightSurface,
        onSurface = KimoPalette.LightTextPrimary,
        surfaceVariant = KimoPalette.LightSurfaceVariant,
        onSurfaceVariant = KimoPalette.LightTextSecondary,
        surfaceContainerLowest = KimoPalette.LightSurface,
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
    AccentPalette.LAVENDER_SKY -> lightColorScheme(
        primary = Color(0xFF6348C9),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFE5DEFF),
        onPrimaryContainer = Color(0xFF1E0D5C),
        secondary = Color(0xFF0E7490),
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFCFF2FC),
        onSecondaryContainer = Color(0xFF062A36),
        tertiary = Color(0xFF0B8064),
        onTertiary = Color.White,
        background = Color(0xFFF8F7FC),
        onBackground = Color(0xFF151424),
        surface = Color(0xFFFFFFFF),
        onSurface = Color(0xFF151424),
        surfaceVariant = Color(0xFFECE9F7),
        onSurfaceVariant = Color(0xFF4D4A66),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFF5F3FA),
        surfaceContainer = Color(0xFFEDEAF6),
        surfaceContainerHigh = Color(0xFFE4E0F2),
        surfaceContainerHighest = Color(0xFFDAD4EC),
        outline = Color(0xFFCBC4E0),
        outlineVariant = Color(0xFFDAD4EC),
        error = KimoPalette.LightError,
        onError = Color.White,
        errorContainer = KimoPalette.LightErrorContainer,
        onErrorContainer = KimoPalette.LightOnErrorContainer
    )
    AccentPalette.PRO_AMBER -> lightColorScheme(
        primary = Color(0xFFB45309),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFFFE5C2),
        onPrimaryContainer = Color(0xFF3A1800),
        secondary = Color(0xFF0E7490),
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFD4F1FA),
        onSecondaryContainer = Color(0xFF062936),
        tertiary = Color(0xFF0B8064),
        onTertiary = Color.White,
        background = Color(0xFFFCF9F5),
        onBackground = Color(0xFF1D1712),
        surface = Color(0xFFFFFFFF),
        onSurface = Color(0xFF1D1712),
        surfaceVariant = Color(0xFFF3ECE3),
        onSurfaceVariant = Color(0xFF5D5247),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFF9F4EC),
        surfaceContainer = Color(0xFFF2EAE0),
        surfaceContainerHigh = Color(0xFFEBE0D3),
        surfaceContainerHighest = Color(0xFFE2D5C5),
        outline = Color(0xFFD5C6B5),
        outlineVariant = Color(0xFFE2D5C5),
        error = KimoPalette.LightError,
        onError = Color.White,
        errorContainer = KimoPalette.LightErrorContainer,
        onErrorContainer = KimoPalette.LightOnErrorContainer
    )
}

@Composable
fun KimoTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    dynamicColor: Boolean = false,
    accentPalette: AccentPalette = AccentPalette.ICE_MINT,
    customAccentArgb: Long? = null,
    reducedMotion: Boolean = false,
    layoutTokens: KimoLayoutTokens = DefaultKimoLayoutTokens,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val customColor = KimoColorEngine.colorFromArgbLong(customAccentArgb)
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        customColor != null -> KimoColorEngine.buildCustomAccentColorScheme(customColor, isDark)
        isDark -> darkStudioScheme(accentPalette)
        else -> lightStudioScheme(accentPalette)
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

    val motionTokens = KimoMotionTokens(reducedMotion = reducedMotion)

    CompositionLocalProvider(
        LocalKimoSemanticColors provides semanticColors,
        LocalKimoLayout provides layoutTokens,
        LocalKimoMotion provides motionTokens
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = KimoTypography,
            shapes = KimoShapes,
            content = content
        )
    }
}
