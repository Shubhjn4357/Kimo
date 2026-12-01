package com.kimo.feature.camera.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import com.kimo.core.ui.icons.CameraIcons
import com.kimo.design.tokens.KimoHaptics
import com.kimo.feature.camera.domain.model.CameraEffectKind
import com.kimo.feature.camera.domain.model.CameraFilterCatalog
import com.kimo.feature.camera.domain.model.CameraSpeedMode
import com.kimo.feature.camera.domain.model.CameraTool
import com.kimo.feature.camera.domain.model.CameraUiState
import com.kimo.feature.camera.domain.model.TimerCountdownMode

/**
 * Left-side floating vertical creator tool rail inspired by Instagram Edits:
 * Music, Green Screen, Timer, Speed, Teleprompter, Filters, Retouch, Effects.
 */
@Composable
fun CameraToolRail(
    state: CameraUiState,
    hapticsEnabled: Boolean,
    onSelectTool: (CameraTool) -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(start = 10.dp, top = 4.dp, bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.Start
    ) {
        CameraTool.entries.forEach { tool ->
            val isOpen = state.activeTool == tool || (tool == CameraTool.TELEPROMPTER && state.teleprompter.visible)
            val badgeText = activeBadgeForTool(tool, state)
            val isConfigured = badgeText != null

            CameraRailItem(
                icon = iconForTool(tool, isOpen || isConfigured),
                label = tool.label,
                badgeText = badgeText,
                selected = isOpen,
                active = isConfigured,
                testTag = "camera_rail_${tool.name.lowercase()}",
                onClick = {
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                    onSelectTool(tool)
                }
            )
        }
    }
}

@Composable
private fun CameraRailItem(
    icon: ImageVector,
    label: String,
    badgeText: String?,
    selected: Boolean,
    active: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .background(
                when {
                    selected -> Color.White.copy(alpha = 0.24f)
                    active -> Color.Black.copy(alpha = 0.48f)
                    else -> Color.Black.copy(alpha = 0.30f)
                }
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 7.dp)
            .semantics(mergeDescendants = true) {}
            .testTag(testTag)
    ) {
        Box {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected || active) Color.White else Color.White.copy(alpha = 0.90f),
                modifier = Modifier.size(AppIconSize.Md)
            )
            if (active && !selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                )
            }
        }
        Text(
            text = badgeText ?: label,
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.5.sp),
            fontWeight = if (selected || active) FontWeight.SemiBold else FontWeight.Medium,
            color = Color.White,
            maxLines = 1
        )
    }
}

private fun iconForTool(tool: CameraTool, active: Boolean): ImageVector = when (tool) {
    CameraTool.MUSIC -> CameraIcons.Music
    CameraTool.GREEN_SCREEN -> CameraIcons.GreenScreen
    CameraTool.TIMER -> if (active) CameraIcons.TimerActive else CameraIcons.Timer
    CameraTool.SPEED -> CameraIcons.Speed
    CameraTool.TELEPROMPTER -> CameraIcons.Teleprompter
    CameraTool.FILTERS -> CameraIcons.Filters
    CameraTool.RETOUCH -> CameraIcons.Retouch
    CameraTool.EFFECTS -> if (active) CameraIcons.EffectsActive else CameraIcons.Effects
}

private fun activeBadgeForTool(tool: CameraTool, state: CameraUiState): String? = when (tool) {
    CameraTool.MUSIC -> if (state.music.enabled && state.music.title.isNotBlank()) state.music.title.take(10) else null
    CameraTool.GREEN_SCREEN -> if (state.greenScreen.enabled) "GS On" else null
    CameraTool.TIMER -> if (state.timerMode != TimerCountdownMode.OFF) "${state.effectiveTimerSeconds}s" else null
    CameraTool.SPEED -> if (state.speedMode != CameraSpeedMode.NORMAL_1X) state.speedMode.label else null
    CameraTool.TELEPROMPTER -> if (state.teleprompter.visible) "Script" else null
    CameraTool.FILTERS -> if (state.activeFilterId != CameraFilterCatalog.NONE.id) state.activeFilter.name.take(9) else null
    CameraTool.RETOUCH -> if (!state.retouch.isDefault) "On" else null
    CameraTool.EFFECTS -> if (state.activeEffect.enabled && state.activeEffect.kind != CameraEffectKind.NONE) state.activeEffect.kind.label.take(9) else null
}
