package com.kimo.design.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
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
    onTabHoverOrPressStart: (Int) -> Unit = {},
    forceDarkChrome: Boolean = false,
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) return

    val view = LocalView.current
    val scheme = MaterialTheme.colorScheme

    val safeIndex = selectedIndex.coerceIn(0, items.lastIndex)
    val hasSelection = selectedIndex in items.indices

    val trayBackground = if (forceDarkChrome) KimoDesign.colors.cameraTrayBackground else scheme.background
    val capsuleColor = if (forceDarkChrome) {
        KimoDesign.colors.cameraTraySurface
    } else {
        scheme.surfaceContainerHigh
    }
    val capsuleBorderColor = if (forceDarkChrome) {
        Color.White.copy(alpha = 0.14f)
    } else {
        scheme.outlineVariant.copy(alpha = 0.55f)
    }
    val activeIndicatorColor = if (forceDarkChrome) {
        scheme.primary
    } else {
        scheme.primaryContainer
    }
    val activeIconColor = if (forceDarkChrome) scheme.onPrimary else scheme.onPrimaryContainer
    val inactiveIconColor = if (forceDarkChrome) Color.White.copy(alpha = 0.72f) else scheme.onSurfaceVariant

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(trayBackground)
            .navigationBarsPadding()
            .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .height(52.dp)
                .clip(CircleShape)
                .background(capsuleColor)
                .border(1.dp, capsuleBorderColor, CircleShape)
                .padding(3.dp)
                .testTag("floating_glass_bottom_nav")
        ) {
            val latestSelectedIndex by rememberUpdatedState(safeIndex)
            val latestOnSelectIndex by rememberUpdatedState(onSelectIndex)
            val latestHapticsEnabled by rememberUpdatedState(hapticsEnabled)
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(items.size) {
                        var lastScrubbedIndex = latestSelectedIndex
                        detectHorizontalDragGestures(
                            onDragStart = { offset ->
                                val w = size.width.coerceAtLeast(1)
                                val idx = ((offset.x / w) * items.size).toInt().coerceIn(0, items.lastIndex)
                                lastScrubbedIndex = idx
                            },
                            onHorizontalDrag = { change, _ ->
                                val w = size.width.coerceAtLeast(1)
                                val idx = ((change.position.x / w) * items.size).toInt().coerceIn(0, items.lastIndex)
                                if (idx != lastScrubbedIndex) {
                                    lastScrubbedIndex = idx
                                    KimoHaptics.performSnapTick(view, latestHapticsEnabled)
                                    latestOnSelectIndex(idx)
                                }
                            }
                        )
                    }
            ) {
                val slotWidth = maxWidth / items.size
                val animatedOffset by animateDpAsState(
                    targetValue = slotWidth * safeIndex,
                    animationSpec = spring(
                        dampingRatio = 0.72f,
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    label = "bottom_nav_pill_offset"
                )
                val indicatorAlpha by animateFloatAsState(
                    targetValue = if (hasSelection) 1f else 0f,
                    animationSpec = spring(stiffness = Spring.StiffnessMedium),
                    label = "bottom_nav_pill_alpha"
                )
                val targetOffset = slotWidth * safeIndex
                val travelDeltaFraction = if (slotWidth.value > 0f) {
                    (kotlin.math.abs(animatedOffset.value - targetOffset.value) / slotWidth.value).coerceIn(0f, 1f)
                } else {
                    0f
                }

                // Crisp Material 3 active indicator pill with kinetic spring velocity stretch
                Box(
                    modifier = Modifier
                        .offset(x = animatedOffset)
                        .width(slotWidth)
                        .fillMaxHeight()
                        .graphicsLayer {
                            alpha = indicatorAlpha
                            scaleX = 1f + travelDeltaFraction * 0.14f
                            scaleY = 1f - travelDeltaFraction * 0.06f
                        }
                        .clip(CircleShape)
                        .background(activeIndicatorColor)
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
                                .pointerInput(index) {
                                    awaitPointerEventScope {
                                        while (true) {
                                            val event = awaitPointerEvent(PointerEventPass.Initial)
                                            if (event.type == PointerEventType.Press ||
                                                event.type == PointerEventType.Enter
                                            ) {
                                                onTabHoverOrPressStart(index)
                                            }
                                        }
                                    }
                                }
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
