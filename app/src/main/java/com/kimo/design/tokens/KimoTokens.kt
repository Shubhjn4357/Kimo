package com.kimo.design.tokens

import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

object KimoPalette {
    // Dark Studio Charcoal Surfaces
    val StudioVoid = Color(0xFF07090D)
    val StudioCharcoal = Color(0xFF0B0D12)
    val StudioSurface = Color(0xFF131720)
    val StudioSurfaceElevated = Color(0xFF1B202C)
    val StudioSurfaceBright = Color(0xFF252C3B)
    val StudioOutline = Color(0xFF2D3546)
    val StudioDividerDark = Color(0xFF222938)

    // Accents: Ice Cyan, Mint Glow, Soft Lavender, Hardware Crimson, Studio HUD
    val IceCyan = Color(0xFFBCE3FA)
    val MintGlow = Color(0xFFA8F0D8)
    val LavenderAccent = Color(0xFFB8B5FF)
    val HardwareRed = Color(0xFFD71921)
    val RecordingCrimson = Color(0xFFFF005C)
    val FocusAmber = Color(0xFFFACC15)
    val FocusGold = Color(0xFFFFD60A)
    val OnAccentDark = Color(0xFF081018)

    // Camera & Tray Dark Chrome Tokens
    val CameraTrayBackground = Color(0xFF0A0C10)
    val CameraTraySurface = Color(0xFF171B22)
    val CameraTrayIndicator = Color(0xFF282E38)
    val CameraHudSurface = Color(0xFF151821)
    val CameraHudChip = Color(0xFF11141B)

    // Text
    val TextPrimary = Color(0xFFF4F7FB)
    val TextSecondary = Color(0xFFA1ACBF)
    val TextMuted = Color(0xFF6B768B)

    // Semantic Status
    val SuccessMint = Color(0xFF6CE5B1)
    val ActiveEmerald = Color(0xFF4ADE80)
    val WarningAmber = Color(0xFFF6C667)
    val ErrorCoral = Color(0xFFFF7A85)
    val ErrorContainerDark = Color(0xFF471B22)

    // Timeline Chrome Mode Tokens
    val TimelineCompoundTeal = Color(0xFF14B8A6)
    val TimelineOnCompoundDark = Color(0xFF061312)
    val TimelineCompoundSurface = Color(0xFF101D1E)
    val TimelineSlipCyan = Color(0xFF38BDF8)
    val TimelineSlideAmber = Color(0xFFF59E0B)
    val TimelineEnvelopeEmerald = Color(0xFF34D399)
    val TimelineMarkerGold = Color(0xFFF5C451)
    val TimelineBeatGold = Color(0xFFFFD166)
    val TimelineToggleTextOff = Color(0xFFD5DCE8)
    val PrecisionSliderFill = Color(0xFF9C849A)

    // Studio Light Mode
    val LightBackground = Color(0xFFF4F7FB)
    val LightSurface = Color(0xFFFFFFFF)
    val LightSurfaceVariant = Color(0xFFE7EEF6)
    val LightContainerLow = Color(0xFFF6F9FD)
    val LightContainer = Color(0xFFEDF2F8)
    val LightContainerHigh = Color(0xFFE3EBF4)
    val LightContainerHighest = Color(0xFFD9E3EF)
    val LightOutline = Color(0xFFCBD5E4)
    val LightDivider = Color(0xFFD8E1ED)
    val LightPrimary = Color(0xFF0D6494)
    val LightSecondary = Color(0xFF107A62)
    val LightTextPrimary = Color(0xFF0F141D)
    val LightTextSecondary = Color(0xFF4F5D73)
    val LightError = Color(0xFFBA1A1A)
    val LightErrorContainer = Color(0xFFFFDAD6)
    val LightOnErrorContainer = Color(0xFF410002)
}

object KimoSpacing {
    val xxs = 4.dp
    val xs = 8.dp
    val sm = 12.dp
    val md = 16.dp
    val lg = 24.dp
    val xl = 32.dp
    val xxl = 48.dp
    val minTouchTarget = 48.dp
}

val KimoShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Immutable
data class KimoMotionTokens(
    val reducedMotion: Boolean = false,
    val fastDurationMs: Int = 140,
    val standardDurationMs: Int = 220,
    val emphasizedDurationMs: Int = 280
) {
    fun <T> crispSpring() = if (reducedMotion) {
        tween<T>(durationMillis = 1)
    } else {
        spring<T>(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium
        )
    }

    fun <T> mechanicalSnapSpring() = if (reducedMotion) {
        tween<T>(durationMillis = 1)
    } else {
        spring<T>(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessMedium
        )
    }

    fun <T> tactileDetentSpring() = if (reducedMotion) {
        tween<T>(durationMillis = 1)
    } else {
        spring<T>(
            dampingRatio = 0.78f,
            stiffness = Spring.StiffnessHigh
        )
    }
}

val LocalKimoMotion = staticCompositionLocalOf { KimoMotionTokens() }

object KimoMotion {
    const val FastDurationMs = 150
    const val StandardDurationMs = 220

    fun <T> studioSpring() = spring<T>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMedium
    )

    fun <T> mechanicalSnapSpring() = spring<T>(
        dampingRatio = Spring.DampingRatioLowBouncy,
        stiffness = Spring.StiffnessMedium
    )

    fun <T> tactileSpring() = spring<T>(
        dampingRatio = 0.78f,
        stiffness = Spring.StiffnessHigh
    )
}

object KimoHaptics {
    fun performSnapTick(view: View, enabled: Boolean) {
        if (!enabled) return
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    fun performPrimaryAction(view: View, enabled: Boolean) {
        if (!enabled) return
        view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
    }

    fun performSegmentSelect(view: View, enabled: Boolean) {
        if (!enabled) return
        view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
    }

    fun performDragStart(view: View, enabled: Boolean) {
        if (!enabled) return
        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
    }

    fun performConfirm(view: View, enabled: Boolean) {
        if (!enabled) return
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        } else {
            view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
        }
    }
}

@Immutable
data class StickyNoteSwatch(
    val label: String,
    val paperHex: Long,
    val inkColor: Color
)

object KimoStickySwatches {
    val DarkInk = Color(0xFF14161D)
    val FoldShadow = Color(0x33000000)

    val presets = listOf(
        StickyNoteSwatch("Lavender", 0xFFC5B9FFL, DarkInk),
        StickyNoteSwatch("Peach", 0xFFFAD2C4L, DarkInk),
        StickyNoteSwatch("Butter", 0xFFF7E59AL, DarkInk),
        StickyNoteSwatch("Sky", 0xFFBCE3FAL, DarkInk),
        StickyNoteSwatch("Mint", 0xFFA8F0D8L, DarkInk),
        StickyNoteSwatch("Rose", 0xFFF7BBD2L, DarkInk)
    )

    fun paperColorFor(hex: Long): Color = Color(hex)
}

