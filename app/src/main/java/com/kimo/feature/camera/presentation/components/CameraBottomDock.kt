package com.kimo.feature.camera.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kimo.core.ui.icons.AppIconSize
import com.kimo.core.ui.icons.NavigationIcons
import com.kimo.design.components.GlassMaterialVariant
import com.kimo.design.components.LiquidGlassSpec
import com.kimo.design.components.kimoLiquidGlassSurface
import com.kimo.design.tokens.KimoDesign
import com.kimo.design.tokens.KimoHaptics

enum class CreatorStudioTab(
    val label: String,
    val testTag: String,
    val unselectedIcon: ImageVector,
    val selectedIcon: ImageVector
) {
    CREATE("Create", "nav_tab_create", NavigationIcons.Create, NavigationIcons.CreateSelected),
    SAVED("Saved", "nav_tab_saved", NavigationIcons.Saved, NavigationIcons.SavedSelected),
    TEMPLATES("Templates", "nav_tab_templates", NavigationIcons.Templates, NavigationIcons.TemplatesSelected),
    INSIGHTS("Insights", "nav_tab_insights", NavigationIcons.Insights, NavigationIcons.InsightsSelected)
}

/**
 * 4-destination Creator Studio bottom navigation dock inspired by Instagram Edits:
 * Create, Saved, Templates, Insights — with safe navigationBarsPadding and Phosphor icons.
 */
@Composable
fun CameraBottomDock(
    selectedTab: CreatorStudioTab,
    hapticsEnabled: Boolean,
    darkCameraStyle: Boolean = true,
    onSelectTab: (CreatorStudioTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val scheme = MaterialTheme.colorScheme
    val containerTint = if (darkCameraStyle) {
        KimoDesign.colors.cameraTrayBackground.copy(alpha = 0.78f)
    } else {
        scheme.surfaceContainer.copy(alpha = 0.80f)
    }
    val activeColor = if (darkCameraStyle) Color.White else scheme.primary
    val inactiveColor = if (darkCameraStyle) {
        Color.White.copy(alpha = 0.62f)
    } else {
        scheme.onSurfaceVariant
    }

    androidx.compose.foundation.layout.Box(
        modifier = modifier
            .fillMaxWidth()
            .kimoLiquidGlassSurface(
                spec = LiquidGlassSpec(
                    variant = GlassMaterialVariant.SUBTLE,
                    cornerRadius = 0.dp,
                    tintColor = containerTint,
                    darkBackdrop = if (darkCameraStyle) true else null,
                    interactive = false,
                    rimLightStrength = 0.55f
                ),
                shape = androidx.compose.ui.graphics.RectangleShape
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            CreatorStudioTab.entries.forEach { tab ->
                val isSelected = tab == selectedTab
                val itemModifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .then(
                        if (isSelected) {
                            Modifier.kimoLiquidGlassSurface(
                                spec = com.kimo.design.components.LiquidGlassSpec(
                                    variant = com.kimo.design.components.GlassMaterialVariant.TINTED,
                                    cornerRadius = 16.dp,
                                    tintColor = activeColor.copy(alpha = 0.16f),
                                    darkBackdrop = if (darkCameraStyle) true else null
                                ),
                                shape = RoundedCornerShape(16.dp)
                            )
                        } else {
                            Modifier.clip(RoundedCornerShape(16.dp))
                        }
                    )
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = itemModifier
                        .clickable {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onSelectTab(tab)
                        }
                        .padding(vertical = 6.dp)
                        .semantics(mergeDescendants = true) {}
                        .testTag(tab.testTag)
                ) {
                    Icon(
                        imageVector = if (isSelected) tab.selectedIcon else tab.unselectedIcon,
                        contentDescription = tab.label,
                        tint = if (isSelected) activeColor else inactiveColor,
                        modifier = Modifier.size(AppIconSize.Md)
                    )
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (isSelected) activeColor else inactiveColor,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
