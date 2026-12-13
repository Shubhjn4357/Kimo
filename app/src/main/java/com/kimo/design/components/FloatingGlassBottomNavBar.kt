package com.kimo.design.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
 * Clean, flat, docked Material 3 bottom navigation bar (no floating capsule pill).
 * - Full-width docked surface with subtle top hairline divider and system navigation bar insets.
 * - Crisp icon + short label per destination with accessible 48dp+ touch targets.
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
    val hasSelection = selectedIndex in items.indices
    val safeIndex = selectedIndex.coerceIn(0, items.lastIndex)

    val barBackground = if (forceDarkChrome) {
        KimoDesign.colors.cameraTrayBackground
    } else {
        scheme.surface
    }
    val dividerColor = if (forceDarkChrome) {
        Color.White.copy(alpha = 0.10f)
    } else {
        scheme.outlineVariant.copy(alpha = 0.45f)
    }
    val activeColor = if (forceDarkChrome) {
        scheme.primary
    } else {
        scheme.primary
    }
    val inactiveColor = if (forceDarkChrome) {
        Color.White.copy(alpha = 0.62f)
    } else {
        scheme.onSurfaceVariant
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(barBackground)
            .navigationBarsPadding()
            .testTag("kimo_simple_bottom_nav"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        HorizontalDivider(
            thickness = 1.dp,
            color = dividerColor
        )
        Row(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxWidth()
                .height(60.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            items.forEachIndexed { index, item ->
                val isSelected = hasSelection && index == safeIndex
                val contentTint by animateColorAsState(
                    targetValue = if (isSelected) activeColor else inactiveColor,
                    animationSpec = spring(stiffness = Spring.StiffnessMedium),
                    label = "nav_item_tint_$index"
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minWidth = 48.dp, minHeight = 56.dp)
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
                            indication = ripple(bounded = true, color = activeColor),
                            onClick = {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                onSelectIndex(index)
                            }
                        )
                        .padding(vertical = 6.dp, horizontal = 2.dp)
                        .testTag(item.testTag),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = if (isSelected) item.selectedIcon else item.unselectedIcon,
                        contentDescription = item.label,
                        tint = contentTint,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        color = contentTint,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
