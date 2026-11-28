package com.kimo.design.tokens

import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

object KimoPalette {
    // Dark Studio Charcoal Surfaces (matching 3-screen aesthetic)
    val StudioVoid = Color(0xFF07090D)
    val StudioCharcoal = Color(0xFF0B0D12)
    val StudioSurface = Color(0xFF131720)
    val StudioSurfaceElevated = Color(0xFF1B202C)
    val StudioSurfaceBright = Color(0xFF252C3B)
    val StudioOutline = Color(0xFF2D3546)

    // Accents: Ice Cyan, Mint Gradient, Soft Lavender
    val IceCyan = Color(0xFFBCE3FA)
    val MintGlow = Color(0xFFA8F0D8)
    val LavenderAccent = Color(0xFFB8B5FF)
    val OnAccentDark = Color(0xFF081018)

    // Text
    val TextPrimary = Color(0xFFF4F7FB)
    val TextSecondary = Color(0xFFA1ACBF)
    val TextMuted = Color(0xFF6B768B)

    // Semantic Status
    val SuccessMint = Color(0xFF6CE5B1)
    val WarningAmber = Color(0xFFF6C667)
    val ErrorCoral = Color(0xFFFF7A85)

    // Studio Light Mode
    val LightBackground = Color(0xFFF4F7FB)
    val LightSurface = Color(0xFFFFFFFF)
    val LightSurfaceVariant = Color(0xFFE7EEF6)
    val LightPrimary = Color(0xFF0D6494)
    val LightSecondary = Color(0xFF107A62)
    val LightTextPrimary = Color(0xFF0F141D)
    val LightTextSecondary = Color(0xFF4F5D73)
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

object KimoMotion {
    const val FastDurationMs = 180
    const val StandardDurationMs = 260
    fun <T> studioSpring() = spring<T>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow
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
