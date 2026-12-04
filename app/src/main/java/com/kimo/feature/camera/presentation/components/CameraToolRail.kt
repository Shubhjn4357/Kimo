package com.kimo.feature.camera.presentation.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kimo.core.ui.icons.AppIconSize
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.CameraIcons
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoPalette
import com.kimo.feature.camera.domain.model.CameraEffectKind
import com.kimo.feature.camera.domain.model.CameraFilterCatalog
import com.kimo.feature.camera.domain.model.CameraSpeedMode
import com.kimo.feature.camera.domain.model.CameraTool
import com.kimo.feature.camera.domain.model.CameraUiState
import com.kimo.feature.camera.domain.model.TimerCountdownMode

/**
 * Reference-matched left-side floating camera tool rail:
 * - Clean borderless white icons + subtle shadowed labels (Music, Green screen, Timer, Speed, Teleprompter, Filters, Retouch, Effects).
 * - Supports swipe-left to hide, tap/swipe-right edge handle to reveal, and automatic collapse when Teleprompter is active
 *   so side options and Teleprompter never overlap.
 */
@Composable
fun CameraToolRail(
    state: CameraUiState,
    expanded: Boolean,
    hapticsEnabled: Boolean,
    sensorUiRotationDeg: Float = 0f,
    onSetExpanded: (Boolean) -> Unit,
    onSelectTool: (CameraTool) -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val uiRot by androidx.compose.animation.core.animateFloatAsState(
        targetValue = sensorUiRotationDeg,
        animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.8f, stiffness = 360f),
        label = "rail_sensor_rot"
    )

    AnimatedContent(
        targetState = expanded,
        transitionSpec = {
            (fadeIn(tween(180)) + slideInHorizontally(androidx.compose.animation.core.spring(dampingRatio = 0.84f, stiffness = 460f)) { -it / 2 }) togetherWith
                (fadeOut(tween(140)) + slideOutHorizontally(tween(160)) { -it / 2 })
        },
        modifier = modifier,
        label = "camera_tool_rail_visibility"
    ) { isShown ->
        if (isShown) {
            Column(
                modifier = Modifier
                    .pointerInput(Unit) {
                        var totalDrag = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { totalDrag = 0f },
                            onHorizontalDrag = { _, dragAmount ->
                                totalDrag += dragAmount
                                if (totalDrag < -44f) {
                                    onSetExpanded(false)
                                }
                            }
                        )
                    }
                    .verticalScroll(rememberScrollState())
                    .padding(start = 14.dp, top = 6.dp, bottom = 6.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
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
                        iconRotationDeg = uiRot,
                        testTag = "camera_rail_${tool.name.lowercase()}",
                        onClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onSelectTool(tool)
                        }
                    )
                }
            }
        } else {
            // Minimal edge reveal tab when rail is auto-hidden or swiped away
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .padding(start = 6.dp)
                    .pointerInput(Unit) {
                        var totalDrag = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { totalDrag = 0f },
                            onHorizontalDrag = { _, dragAmount ->
                                totalDrag += dragAmount
                                if (totalDrag > 30f) {
                                    onSetExpanded(true)
                                }
                            }
                        )
                    }
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.Black.copy(alpha = 0.44f))
                    .clickable {
                        KimoHaptics.performSnapTick(view, hapticsEnabled)
                        onSetExpanded(true)
                    }
                    .padding(horizontal = 6.dp, vertical = 14.dp)
                    .testTag("camera_rail_reveal_handle")
            ) {
                Icon(
                    imageVector = AppIcons.ChevronRight,
                    contentDescription = "Show camera tools",
                    tint = Color.White.copy(alpha = 0.90f),
                    modifier = Modifier.size(16.dp)
                )
            }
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
    iconRotationDeg: Float = 0f,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) Color.Black.copy(alpha = 0.44f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = if (selected) 8.dp else 2.dp, vertical = if (selected) 5.dp else 2.dp)
            .semantics(mergeDescendants = true) {}
            .testTag(testTag)
    ) {
        Box {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected || active) Color.White else Color.White.copy(alpha = 0.94f),
                modifier = Modifier
                    .size(22.dp)
                    .graphicsLayer { rotationZ = iconRotationDeg }
            )
            if (active && !selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(KimoPalette.RecordingCrimson)
                )
            }
        }
        Text(
            text = badgeText ?: label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 12.5.sp,
                shadow = Shadow(
                    color = Color.Black.copy(alpha = 0.72f),
                    offset = Offset(0f, 1.5f),
                    blurRadius = 6f
                )
            ),
            fontWeight = if (selected || active) FontWeight.Bold else FontWeight.Medium,
            color = Color.White.copy(alpha = if (selected || active) 1f else 0.92f),
            maxLines = 1,
            softWrap = false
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
