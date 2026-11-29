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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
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
 * Compact frosted dynamic-color floating bottom navigation bar:
 * - Primary pill houses the 2 core workspace tabs (Create & Projects) with a spring-animated active capsule.
 * - Adjacent circular frosted More button opens secondary destinations (Templates, AI Models, Settings).
 *
 * Uses MaterialTheme.colorScheme directly so Android 12+ Material You dynamic wallpaper colors,
 * Light/Dark mode, and user Settings accent palettes stay synchronized automatically.
 */
@Composable
fun FloatingGlassBottomNavBar(
    items: List<FloatingGlassNavItem>,
    selectedIndex: Int,
    hapticsEnabled: Boolean,
    onSelectIndex: (Int) -> Unit,
    moreItems: List<FloatingGlassNavItem> = emptyList(),
    selectedMoreId: String? = null,
    onSelectMoreItem: (FloatingGlassNavItem) -> Unit = {},
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) return

    val view = LocalView.current
    val scheme = MaterialTheme.colorScheme
    val isDarkSurface = scheme.background.luminance() < 0.5f

    val hasSelectedPrimary = selectedIndex in items.indices
    val safePillIndex = selectedIndex.coerceIn(0, items.lastIndex)
    val isMoreSelected = !hasSelectedPrimary && selectedMoreId != null

    // Subtle frosted translucent backdrop derived from active MaterialTheme dynamic ColorScheme
    val frostSurfaceColor = if (isDarkSurface) {
        scheme.surfaceContainerHigh.copy(alpha = 0.86f)
    } else {
        scheme.surfaceContainerLowest.copy(alpha = 0.90f)
    }
    val frostBrush = Brush.verticalGradient(
        colors = if (isDarkSurface) {
            listOf(
                scheme.surfaceContainerHighest.copy(alpha = 0.84f),
                frostSurfaceColor,
                scheme.primaryContainer.copy(alpha = 0.16f)
            )
        } else {
            listOf(
                Color.White.copy(alpha = 0.92f),
                frostSurfaceColor,
                scheme.primaryContainer.copy(alpha = 0.24f)
            )
        }
    )
    val frostBorderBrush = Brush.linearGradient(
        colors = if (isDarkSurface) {
            listOf(
                Color.White.copy(alpha = 0.20f),
                scheme.outlineVariant.copy(alpha = 0.50f),
                scheme.primary.copy(alpha = 0.26f)
            )
        } else {
            listOf(
                Color.White.copy(alpha = 0.95f),
                scheme.outlineVariant.copy(alpha = 0.55f),
                scheme.primary.copy(alpha = 0.22f)
            )
        }
    )
    val activePillAlpha by animateFloatAsState(
        targetValue = if (hasSelectedPrimary) 1f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "active_pill_alpha"
    )
    val activePillBrush = Brush.horizontalGradient(
        colors = listOf(
            scheme.primary,
            scheme.primary.copy(alpha = 0.90f)
        )
    )

    var moreMenuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Compact 2-item Frosted Pill (Create + Projects)
        Box(
            modifier = Modifier
                .widthIn(max = 264.dp)
                .weight(1f, fill = false)
                .fillMaxWidth()
                .height(58.dp)
                .shadow(
                    elevation = 14.dp,
                    shape = CircleShape,
                    ambientColor = scheme.primary.copy(alpha = 0.24f),
                    spotColor = scheme.primary.copy(alpha = 0.24f)
                )
                .clip(CircleShape)
                .background(frostSurfaceColor)
                .background(frostBrush)
                .border(width = 1.dp, brush = frostBorderBrush, shape = CircleShape)
                .padding(4.dp)
                .testTag("floating_glass_bottom_nav")
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val slotWidth = maxWidth / items.size
                val animatedPillOffset by animateDpAsState(
                    targetValue = slotWidth * safePillIndex,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioLowBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    label = "active_nav_pill_offset"
                )

                // Spring-animated sliding frosted pill indicator when Create or Projects is active
                Box(
                    modifier = Modifier
                        .offset(x = animatedPillOffset)
                        .width(slotWidth)
                        .fillMaxHeight()
                        .padding(1.dp)
                        .graphicsLayer { alpha = activePillAlpha }
                        .shadow(
                            elevation = if (hasSelectedPrimary) 6.dp else 0.dp,
                            shape = CircleShape,
                            ambientColor = scheme.primary.copy(alpha = 0.35f),
                            spotColor = scheme.primary.copy(alpha = 0.35f)
                        )
                        .clip(CircleShape)
                        .background(activePillBrush)
                        .testTag("floating_glass_active_pill")
                )

                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items.forEachIndexed { index, item ->
                        val isSelected = hasSelectedPrimary && index == safePillIndex
                        val contentColor by animateColorAsState(
                            targetValue = if (isSelected) {
                                scheme.onPrimary
                            } else {
                                scheme.onSurfaceVariant
                            },
                            animationSpec = spring(stiffness = Spring.StiffnessMedium),
                            label = "nav_item_color_$index"
                        )
                        val iconScale by animateFloatAsState(
                            targetValue = if (isSelected) 1.08f else 0.96f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMedium
                            ),
                            label = "nav_item_scale_$index"
                        )

                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(CircleShape)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = ripple(
                                        bounded = true,
                                        color = scheme.primary
                                    ),
                                    onClick = {
                                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                                        onSelectIndex(index)
                                    }
                                )
                                .testTag(item.testTag),
                            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (isSelected) item.selectedIcon else item.unselectedIcon,
                                contentDescription = item.label,
                                tint = contentColor,
                                modifier = Modifier
                                    .size(20.dp)
                                    .graphicsLayer {
                                        scaleX = iconScale
                                        scaleY = iconScale
                                    }
                            )
                            Text(
                                text = item.label,
                                color = contentColor,
                                fontSize = 12.sp,
                                lineHeight = 14.sp,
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

        if (moreItems.isNotEmpty()) {
            Spacer(modifier = Modifier.width(10.dp))

            // Adjacent circular frosted More button opening Templates, AI Models & Settings
            Box {
                val moreContainerTint by animateColorAsState(
                    targetValue = if (isMoreSelected || moreMenuExpanded) {
                        scheme.primary
                    } else {
                        frostSurfaceColor
                    },
                    animationSpec = spring(stiffness = Spring.StiffnessMedium),
                    label = "more_btn_bg"
                )
                val moreIconTint by animateColorAsState(
                    targetValue = if (isMoreSelected || moreMenuExpanded) {
                        scheme.onPrimary
                    } else {
                        scheme.onSurfaceVariant
                    },
                    animationSpec = spring(stiffness = Spring.StiffnessMedium),
                    label = "more_btn_fg"
                )

                Surface(
                    onClick = {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        moreMenuExpanded = true
                    },
                    shape = CircleShape,
                    color = moreContainerTint,
                    modifier = Modifier
                        .size(58.dp)
                        .shadow(
                            elevation = 14.dp,
                            shape = CircleShape,
                            ambientColor = scheme.primary.copy(alpha = 0.24f),
                            spotColor = scheme.primary.copy(alpha = 0.24f)
                        )
                        .border(width = 1.dp, brush = frostBorderBrush, shape = CircleShape)
                        .testTag("nav_more_button")
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(
                                if (!isMoreSelected && !moreMenuExpanded) {
                                    Modifier.background(frostBrush)
                                } else {
                                    Modifier
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreHoriz,
                            contentDescription = "More destinations",
                            tint = moreIconTint,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                DropdownMenu(
                    expanded = moreMenuExpanded,
                    onDismissRequest = { moreMenuExpanded = false },
                    shape = RoundedCornerShape(20.dp),
                    containerColor = scheme.surfaceContainerHigh,
                    modifier = Modifier.testTag("nav_more_dropdown_menu")
                ) {
                    moreItems.forEach { moreItem ->
                        val active = moreItem.id == selectedMoreId
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = moreItem.label,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    color = if (active) scheme.primary else scheme.onSurface
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (active) moreItem.selectedIcon else moreItem.unselectedIcon,
                                    contentDescription = null,
                                    tint = if (active) scheme.primary else scheme.onSurfaceVariant
                                )
                            },
                            trailingIcon = if (active) {
                                {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "Active",
                                        tint = scheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            } else {
                                null
                            },
                            onClick = {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                moreMenuExpanded = false
                                onSelectMoreItem(moreItem)
                            },
                            modifier = Modifier.testTag(moreItem.testTag)
                        )
                    }
                }
            }
        }
    }
}
