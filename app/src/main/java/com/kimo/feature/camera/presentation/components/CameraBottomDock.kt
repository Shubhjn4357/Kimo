package com.kimo.feature.camera.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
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
 * Clean 4-destination Creator Studio bottom navigation dock.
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
    val containerColor = if (darkCameraStyle) {
        KimoDesign.colors.cameraTrayBackground
    } else {
        scheme.surfaceContainer
    }
    val dividerColor = if (darkCameraStyle) {
        Color.White.copy(alpha = 0.08f)
    } else {
        scheme.outlineVariant.copy(alpha = 0.45f)
    }
    val activeColor = if (darkCameraStyle) Color.White else scheme.primary
    val inactiveColor = if (darkCameraStyle) {
        Color.White.copy(alpha = 0.62f)
    } else {
        scheme.onSurfaceVariant
    }

    Surface(
        color = containerColor,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(thickness = 0.75.dp, color = dividerColor)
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
                    val pillColor = if (isSelected) {
                        if (darkCameraStyle) Color.White.copy(alpha = 0.16f) else scheme.primaryContainer
                    } else {
                        Color.Transparent
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(16.dp))
                            .background(pillColor)
                            .then(
                                if (isSelected && darkCameraStyle) {
                                    Modifier.border(0.75.dp, Color.White.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                                } else {
                                    Modifier
                                }
                            )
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
}
