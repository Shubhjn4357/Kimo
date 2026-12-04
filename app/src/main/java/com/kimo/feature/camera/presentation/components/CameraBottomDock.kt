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
    val containerColor = if (darkCameraStyle) {
        KimoDesign.colors.cameraTrayBackground.copy(alpha = 0.94f)
    } else {
        MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.96f)
    }
    val activeColor = if (darkCameraStyle) Color.White else MaterialTheme.colorScheme.primary
    val inactiveColor = if (darkCameraStyle) {
        Color.White.copy(alpha = 0.56f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        color = containerColor,
        tonalElevation = if (darkCameraStyle) 0.dp else 3.dp,
        modifier = modifier.fillMaxWidth()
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
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (isSelected) activeColor.copy(alpha = 0.12f) else Color.Transparent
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
