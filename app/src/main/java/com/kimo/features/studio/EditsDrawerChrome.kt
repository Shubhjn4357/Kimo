package com.kimo.features.studio

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kimo.design.components.LocalStudioBorderless
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoPalette

internal data class EditsIconTabItem<T>(
    val value: T,
    val contentDescription: String,
    val testTag: String,
    val icon: ImageVector? = null,
    val textGlyph: String? = null,
    val isColorWheel: Boolean = false
)

/**
 * Calm, icon-only drawer tab bar inspired by clean dark mobile video editors:
 * active item sits in a crisp white rounded-square pill (`#FFFFFF`), inactive items are subtle white icons.
 * Every tab reserves a full 48.dp interactive touch target.
 */
@Composable
internal fun <T> EditsIconTabBar(
    items: List<EditsIconTabItem<T>>,
    selectedItem: T,
    onSelect: (T) -> Unit,
    hapticsEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEach { item ->
            key(item.value) {
            val isSelected = item.value == selectedItem
            val pillBg by animateColorAsState(
                targetValue = if (isSelected) Color.White else Color.Transparent,
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                label = "edits_icon_tab_bg"
            )
            val iconTint by animateColorAsState(
                targetValue = if (isSelected) KimoPalette.OnAccentDark else Color.White.copy(alpha = 0.80f),
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                label = "edits_icon_tab_tint"
            )
            val scale by animateFloatAsState(
                targetValue = if (isSelected) 1f else 0.94f,
                animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
                label = "edits_icon_tab_scale"
            )

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable {
                        KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                        onSelect(item.value)
                    }
                    .semantics {
                        contentDescription = item.contentDescription
                        selected = isSelected
                    }
                    .testTag(item.testTag)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(38.dp)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                        }
                        .clip(RoundedCornerShape(10.dp))
                        .background(pillBg)
                ) {
                    when {
                        item.isColorWheel -> {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(
                                        Brush.sweepGradient(
                                            listOf(
                                                Color(0xFFEF4444),
                                                Color(0xFFFACC15),
                                                Color(0xFF22C55E),
                                                Color(0xFF38BDF8),
                                                Color(0xFFA855F7),
                                                Color(0xFFEF4444)
                                            )
                                        )
                                    )
                                    .border(
                                        width = if (isSelected) 1.5.dp else 1.dp,
                                        color = if (isSelected) KimoPalette.OnAccentDark.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.25f),
                                        shape = CircleShape
                                    )
                            )
                        }
                        item.textGlyph != null -> {
                            Text(
                                text = item.textGlyph,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = (-0.5).sp
                                ),
                                color = iconTint,
                                maxLines = 1
                            )
                        }
                        item.icon != null -> {
                            Icon(
                                imageVector = item.icon,
                                contentDescription = item.contentDescription,
                                tint = iconTint,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }
            }
        }
    }
}

/**
 * Calm dark rounded grid card matching the clean reference aesthetic:
 * `#1F2126` surface, `14.dp` rounded corners, crisp `2.dp` white border when selected.
 */
@Composable
internal fun EditsCleanGridCard(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    heightDp: Int = 78,
    testTag: String? = null,
    content: @Composable () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = KimoPalette.StudioSurfaceElevated,
        border = if (selected) {
            BorderStroke(2.dp, Color.White)
        } else if (!LocalStudioBorderless.current) {
            BorderStroke(0.5.dp, Color.White.copy(alpha = 0.06f))
        } else {
            null
        },
        modifier = modifier
            .fillMaxWidth()
            .height(heightDp.dp)
            .let { if (testTag != null) it.testTag(testTag) else it }
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            content()
        }
    }
}
