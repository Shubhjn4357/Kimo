package com.kimo.design.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.kimo.design.tokens.KimoDesign
import com.kimo.design.tokens.KimoHaptics

data class FloatingGlassNavItem(
    val id: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

/**
 * Clean full-width rounded-capsule bottom tab bar modeled after the reference design:
 * - Lives in Scaffold's bottomBar tray so it NEVER overlaps the Camera viewfinder or page content.
 * - Sleek matte capsule with crisp sliding rounded pill behind the active icon.
 */
@Composable
fun FloatingGlassBottomNavBar(
    items: List<FloatingGlassNavItem>,
    selectedIndex: Int,
    hapticsEnabled: Boolean,
    onSelectIndex: (Int) -> Unit,
    forceDarkChrome: Boolean = false,
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) return

    val view = LocalView.current
    val scheme = MaterialTheme.colorScheme

    val safeIndex = selectedIndex.coerceIn(0, items.lastIndex)
    val hasSelection = selectedIndex in items.indices

    val trayBackground = if (forceDarkChrome) KimoDesign.colors.cameraTrayBackground else scheme.background
    val capsuleTint = if (forceDarkChrome) {
        KimoDesign.colors.cameraTraySurface.copy(alpha = 0.72f)
    } else {
        scheme.surfaceContainerHigh.copy(alpha = 0.74f)
    }
    val activeIndicatorTint = if (forceDarkChrome) {
        scheme.primary.copy(alpha = 0.86f)
    } else {
        scheme.primaryContainer.copy(alpha = 0.88f)
    }
    val activeIconColor = if (forceDarkChrome) scheme.onPrimary else scheme.onPrimaryContainer
    val inactiveIconColor = if (forceDarkChrome) Color.White.copy(alpha = 0.72f) else scheme.onSurfaceVariant

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(trayBackground)
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .height(56.dp)
                .kimoLiquidGlassSurface(
                    spec = LiquidGlassSpec(
                        variant = GlassMaterialVariant.REGULAR,
                        cornerRadius = 999.dp,
                        tintColor = capsuleTint,
                        darkBackdrop = if (forceDarkChrome) true else null,
                        rimLightStrength = 0.92f
                    ),
                    shape = CircleShape
                )
                .padding(4.dp)
                .testTag("floating_glass_bottom_nav")
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val slotWidth = maxWidth / items.size
                val animatedOffset by animateDpAsState(
                    targetValue = slotWidth * safeIndex,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    label = "bottom_nav_pill_offset"
                )
                val indicatorAlpha by animateFloatAsState(
                    targetValue = if (hasSelection) 1f else 0f,
                    animationSpec = spring(stiffness = Spring.StiffnessMedium),
                    label = "bottom_nav_pill_alpha"
                )

                // Sliding Liquid Glass lens indicator pill
                Box(
                    modifier = Modifier
                        .offset(x = animatedOffset)
                        .width(slotWidth)
                        .fillMaxHeight()
                        .graphicsLayer { alpha = indicatorAlpha }
                        .kimoLiquidGlassSurface(
                            spec = LiquidGlassSpec(
                                variant = GlassMaterialVariant.TINTED,
                                cornerRadius = 999.dp,
                                tintColor = activeIndicatorTint,
                                darkBackdrop = if (forceDarkChrome) true else null,
                                interactive = false,
                                rimLightStrength = 1.15f
                            ),
                            shape = CircleShape
                        )
                        .testTag("floating_glass_active_pill")
                )

                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    items.forEachIndexed { index, item ->
                        val isSelected = hasSelection && index == safeIndex
                        val tint by animateColorAsState(
                            targetValue = if (isSelected) activeIconColor else inactiveIconColor,
                            animationSpec = spring(stiffness = Spring.StiffnessMedium),
                            label = "nav_icon_tint_$index"
                        )
                        val iconScale by animateFloatAsState(
                            targetValue = if (isSelected) 1.08f else 0.98f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMedium
                            ),
                            label = "nav_icon_scale_$index"
                        )

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(CircleShape)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = ripple(bounded = true, color = activeIconColor),
                                    onClick = {
                                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                                        onSelectIndex(index)
                                    }
                                )
                                .testTag(item.testTag),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isSelected) item.selectedIcon else item.unselectedIcon,
                                contentDescription = item.label,
                                tint = tint,
                                modifier = Modifier
                                    .size(23.dp)
                                    .graphicsLayer {
                                        scaleX = iconScale
                                        scaleY = iconScale
                                    }
                            )
                        }
                    }
                }
            }
        }
    }
}
