package com.kimo.design.components

import android.os.Build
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
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.Text
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kimo.design.tokens.KimoHaptics

data class FloatingGlassNavItem(
    val id: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

/**
 * Floating pill-shaped glassmorphism bottom navigation bar powered by Android's
 * system dynamic color scheme (Material You on Android 12+) with a spring-animated
 * sliding pill indicator for the active tab.
 */
@Composable
fun FloatingGlassBottomNavBar(
    items: List<FloatingGlassNavItem>,
    selectedIndex: Int,
    hapticsEnabled: Boolean,
    onSelectIndex: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) return

    val context = LocalContext.current
    val view = LocalView.current
    val fallbackScheme = MaterialTheme.colorScheme
    val isDarkSurface = fallbackScheme.background.luminance() < 0.5f

    // Use live Android system dynamic theme colors on Android 12+ (API 31+), with seamless fallback
    val dynamicScheme = remember(context, isDarkSurface, fallbackScheme) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                if (isDarkSurface) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            }.getOrDefault(fallbackScheme)
        } else {
            fallbackScheme
        }
    }

    val safeSelectedIndex = selectedIndex.coerceIn(0, items.lastIndex)

    // Layered glassmorphism colors derived from the system dynamic color palette
    val glassBaseColor = if (isDarkSurface) {
        dynamicScheme.surfaceContainerHigh.copy(alpha = 0.78f)
    } else {
        dynamicScheme.surfaceContainerLowest.copy(alpha = 0.84f)
    }
    val glassGradientBrush = Brush.verticalGradient(
        colors = if (isDarkSurface) {
            listOf(
                dynamicScheme.primary.copy(alpha = 0.16f),
                glassBaseColor,
                dynamicScheme.surfaceContainerHighest.copy(alpha = 0.86f)
            )
        } else {
            listOf(
                Color.White.copy(alpha = 0.90f),
                dynamicScheme.surfaceContainerHigh.copy(alpha = 0.78f),
                dynamicScheme.primaryContainer.copy(alpha = 0.45f)
            )
        }
    )
    val glassBorderBrush = Brush.linearGradient(
        colors = if (isDarkSurface) {
            listOf(
                Color.White.copy(alpha = 0.28f),
                dynamicScheme.primary.copy(alpha = 0.42f),
                dynamicScheme.tertiary.copy(alpha = 0.22f),
                Color.White.copy(alpha = 0.10f)
            )
        } else {
            listOf(
                Color.White.copy(alpha = 0.92f),
                dynamicScheme.primary.copy(alpha = 0.35f),
                dynamicScheme.outline.copy(alpha = 0.24f)
            )
        }
    )
    val activePillBrush = Brush.horizontalGradient(
        colors = listOf(
            dynamicScheme.primary,
            dynamicScheme.tertiary.copy(alpha = 0.92f)
        )
    )
    val activePillRim = Brush.verticalGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.42f),
            Color.White.copy(alpha = 0.08f)
        )
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .height(66.dp)
                .shadow(
                    elevation = 18.dp,
                    shape = CircleShape,
                    ambientColor = dynamicScheme.primary.copy(alpha = 0.45f),
                    spotColor = dynamicScheme.primary.copy(alpha = 0.45f)
                )
                .clip(CircleShape)
                .background(glassBaseColor)
                .background(glassGradientBrush)
                .border(width = 1.2.dp, brush = glassBorderBrush, shape = CircleShape)
                .padding(5.dp)
                .testTag("floating_glass_bottom_nav")
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val slotWidth = maxWidth / items.size
                val animatedPillOffset by animateDpAsState(
                    targetValue = slotWidth * safeSelectedIndex,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioLowBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    label = "active_nav_pill_offset"
                )

                // Spring-animated sliding active pill behind the selected tab
                Box(
                    modifier = Modifier
                        .offset(x = animatedPillOffset)
                        .width(slotWidth)
                        .fillMaxHeight()
                        .padding(horizontal = 1.dp, vertical = 1.dp)
                        .shadow(
                            elevation = 8.dp,
                            shape = CircleShape,
                            ambientColor = dynamicScheme.primary.copy(alpha = 0.55f),
                            spotColor = dynamicScheme.primary.copy(alpha = 0.55f)
                        )
                        .clip(CircleShape)
                        .background(activePillBrush)
                        .border(width = 0.9.dp, brush = activePillRim, shape = CircleShape)
                        .testTag("floating_glass_active_pill")
                )

                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items.forEachIndexed { index, item ->
                        val isSelected = index == safeSelectedIndex
                        val contentColor by animateColorAsState(
                            targetValue = if (isSelected) {
                                dynamicScheme.onPrimary
                            } else {
                                dynamicScheme.onSurfaceVariant.copy(alpha = 0.86f)
                            },
                            animationSpec = spring(stiffness = Spring.StiffnessMedium),
                            label = "nav_item_color_$index"
                        )
                        val iconScale by animateFloatAsState(
                            targetValue = if (isSelected) 1.12f else 0.96f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMedium
                            ),
                            label = "nav_item_scale_$index"
                        )

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(CircleShape)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = ripple(
                                        bounded = true,
                                        color = dynamicScheme.primary
                                    ),
                                    onClick = {
                                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                                        onSelectIndex(index)
                                    }
                                )
                                .testTag(item.testTag),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = if (isSelected) item.selectedIcon else item.unselectedIcon,
                                contentDescription = item.label,
                                tint = contentColor,
                                modifier = Modifier
                                    .size(22.dp)
                                    .graphicsLayer {
                                        scaleX = iconScale
                                        scaleY = iconScale
                                    }
                            )
                            Text(
                                text = item.label,
                                color = contentColor,
                                fontSize = 10.sp,
                                lineHeight = 12.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
