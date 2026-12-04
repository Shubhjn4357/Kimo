package com.kimo.design.tokens

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Immutable
data class KimoSpacingScale(
    val xxs: Dp = KimoSpacing.xxs,
    val xs: Dp = KimoSpacing.xs,
    val sm: Dp = KimoSpacing.sm,
    val md: Dp = KimoSpacing.md,
    val lg: Dp = KimoSpacing.lg,
    val xl: Dp = KimoSpacing.xl,
    val xxl: Dp = KimoSpacing.xxl,
    val minTouchTarget: Dp = KimoSpacing.minTouchTarget
)

@Immutable
data class KimoControlHeightScale(
    val compact: Dp = 36.dp,
    val standard: Dp = 44.dp,
    val comfortable: Dp = 48.dp,
    val prominent: Dp = 56.dp
)

@Immutable
data class KimoRadiusScale(
    val xs: Dp = 8.dp,
    val sm: Dp = 12.dp,
    val md: Dp = 18.dp,
    val lg: Dp = 24.dp,
    val xl: Dp = 32.dp,
    val pill: Dp = 999.dp
)

@Immutable
data class KimoBorderScale(
    val hairline: Dp = 0.75.dp,
    val subtle: Dp = 1.dp,
    val strong: Dp = 1.5.dp,
    val focus: Dp = 2.dp
)

@Immutable
data class KimoLayoutTokens(
    val spacing: KimoSpacingScale = KimoSpacingScale(),
    val controlHeight: KimoControlHeightScale = KimoControlHeightScale(),
    val radius: KimoRadiusScale = KimoRadiusScale(),
    val border: KimoBorderScale = KimoBorderScale(),
    val maxContentWidth: Dp = 640.dp
)

val DefaultKimoLayoutTokens = KimoLayoutTokens()

val LocalKimoLayout = staticCompositionLocalOf { DefaultKimoLayoutTokens }
