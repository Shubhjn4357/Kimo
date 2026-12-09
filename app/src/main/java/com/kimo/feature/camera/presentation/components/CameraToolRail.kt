package com.kimo.feature.camera.presentation.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.CameraIcons
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoPalette
import com.kimo.feature.camera.domain.model.CameraCaptureMode
import com.kimo.feature.camera.domain.model.CameraEffectKind
import com.kimo.feature.camera.domain.model.CameraFilterCatalog
import com.kimo.feature.camera.domain.model.CameraSpeedMode
import com.kimo.feature.camera.domain.model.CameraTool
import com.kimo.feature.camera.domain.model.CameraUiState
import com.kimo.feature.camera.domain.model.TimerCountdownMode

/**
 * Mode-aware left rail tool selection:
 * - Includes `EFFECTS` cleanly on the floating rail (removed from bottom-left shutter corner).
 * - Shows only tools genuinely applicable to the active [CameraCaptureMode].
 */
fun visibleRailToolsForMode(mode: CameraCaptureMode): List<CameraTool> = when (mode) {
    CameraCaptureMode.ACTION -> listOf(
        CameraTool.MUSIC,
        CameraTool.TELEPROMPTER,
        CameraTool.FILTERS,
        CameraTool.EFFECTS,
        CameraTool.FRAMES,
        CameraTool.RETOUCH
    )
    CameraCaptureMode.PHOTO -> listOf(
        CameraTool.FRAMES,
        CameraTool.FILTERS,
        CameraTool.EFFECTS,
        CameraTool.GREEN_SCREEN,
        CameraTool.RETOUCH
    )
    CameraCaptureMode.PORTRAIT -> listOf(
        CameraTool.FRAMES,
        CameraTool.FILTERS,
        CameraTool.RETOUCH
    )
    CameraCaptureMode.STUDIO -> listOf(
        CameraTool.FRAMES,
        CameraTool.FILTERS,
        CameraTool.EFFECTS,
        CameraTool.RETOUCH,
        CameraTool.GREEN_SCREEN
    )
    CameraCaptureMode.VIDEO -> listOf(
        CameraTool.MUSIC,
        CameraTool.FRAMES,
        CameraTool.GREEN_SCREEN,
        CameraTool.SPEED,
        CameraTool.TELEPROMPTER,
        CameraTool.FILTERS,
        CameraTool.EFFECTS,
        CameraTool.RETOUCH
    )
    CameraCaptureMode.SLOW_MO -> listOf(
        CameraTool.FILTERS,
        CameraTool.EFFECTS,
        CameraTool.FRAMES,
        CameraTool.RETOUCH
    )
    CameraCaptureMode.DUAL -> listOf(
        CameraTool.FRAMES,
        CameraTool.FILTERS,
        CameraTool.EFFECTS,
        CameraTool.RETOUCH
    )
    CameraCaptureMode.PRO -> listOf(
        CameraTool.FRAMES,
        CameraTool.FILTERS,
        CameraTool.EFFECTS,
        CameraTool.RETOUCH,
        CameraTool.TELEPROMPTER
    )
}

/**
 * Clean icon-only floating left camera tool rail matching the Instagram Edits reference:
 * - Crisp borderless white icons (zero cluttering text labels over the viewfinder).
 * - Speed tool displays its crisp typographic multiplier (`1×`, `0.5×`, `2×`).
 * - Active/open tools highlight inside a clean white rounded-square tile with a dark icon.
 * - Swipe-left hides the rail cleanly; tap or swipe-right on the subtle edge handle reveals it.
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
    val uiRot by animateFloatAsState(
        targetValue = sensorUiRotationDeg,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 360f),
        label = "rail_sensor_rot"
    )
    val visibleTools = visibleRailToolsForMode(state.captureMode)

    AnimatedContent(
        targetState = expanded,
        transitionSpec = {
            (fadeIn(tween(180)) + slideInHorizontally(spring(dampingRatio = 0.84f, stiffness = 460f)) { -it / 2 }) togetherWith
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
                    .padding(start = 10.dp, top = 6.dp, bottom = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                visibleTools.forEach { tool ->
                    val isOpen = state.activeTool == tool || (tool == CameraTool.TELEPROMPTER && state.teleprompter.visible)
                    val isConfigured = isToolConfigured(tool, state)
                    val speedGlyph = if (tool == CameraTool.SPEED) {
                        state.speedMode.label.replace("x", "×")
                    } else {
                        null
                    }

                    CameraRailIconTile(
                        icon = iconForTool(tool, isOpen || isConfigured),
                        contentLabel = tool.label,
                        glyphText = speedGlyph,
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
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.Black.copy(alpha = 0.18f))
                    .border(1.dp, Color.White.copy(alpha = 0.30f), RoundedCornerShape(14.dp))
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
private fun CameraRailIconTile(
    icon: ImageVector,
    contentLabel: String,
    glyphText: String?,
    selected: Boolean,
    active: Boolean,
    iconRotationDeg: Float = 0f,
    testTag: String,
    onClick: () -> Unit
) {
    val tileTint by animateColorAsState(
        targetValue = if (selected) Color.White.copy(alpha = 0.20f) else Color.Black.copy(alpha = 0.18f),
        label = "rail_tile_bg"
    )
    val contentTint by animateColorAsState(
        targetValue = Color.White,
        label = "rail_tile_tint"
    )
    val borderTint by animateColorAsState(
        targetValue = if (selected) Color.White.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.30f),
        label = "rail_tile_border"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(40.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(tileTint)
            .border(
                width = 1.dp,
                color = borderTint,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .semantics { contentDescription = contentLabel }
            .testTag(testTag)
    ) {
        if (glyphText != null) {
            Text(
                text = glyphText,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.4).sp
                ),
                color = contentTint,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.graphicsLayer { rotationZ = iconRotationDeg }
            )
        } else {
            Icon(
                imageVector = icon,
                contentDescription = contentLabel,
                tint = contentTint,
                modifier = Modifier
                    .size(23.dp)
                    .graphicsLayer { rotationZ = iconRotationDeg }
            )
        }

        if (active && !selected) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 4.dp, end = 4.dp)
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(KimoPalette.RecordingCrimson)
            )
        }
    }
}

private fun iconForTool(tool: CameraTool, active: Boolean): ImageVector = when (tool) {
    CameraTool.MUSIC -> CameraIcons.Music
    CameraTool.GREEN_SCREEN -> CameraIcons.GreenScreen
    CameraTool.TIMER -> if (active) CameraIcons.TimerActive else CameraIcons.Timer
    CameraTool.SPEED -> CameraIcons.Speed
    CameraTool.TELEPROMPTER -> CameraIcons.Teleprompter
    CameraTool.FILTERS -> CameraIcons.Filters
    CameraTool.FRAMES -> CameraIcons.Frames
    CameraTool.RETOUCH -> CameraIcons.Retouch
    CameraTool.EFFECTS -> if (active) CameraIcons.EffectsActive else CameraIcons.Effects
}

private fun isToolConfigured(tool: CameraTool, state: CameraUiState): Boolean = when (tool) {
    CameraTool.MUSIC -> state.music.enabled && state.music.title.isNotBlank()
    CameraTool.GREEN_SCREEN -> state.greenScreen.enabled
    CameraTool.TIMER -> state.timerMode != TimerCountdownMode.OFF
    CameraTool.SPEED -> state.speedMode != CameraSpeedMode.NORMAL_1X
    CameraTool.TELEPROMPTER -> state.teleprompter.visible
    CameraTool.FILTERS -> state.activeFilterId != CameraFilterCatalog.NONE.id
    CameraTool.FRAMES -> state.activeFrame.isActive
    CameraTool.RETOUCH -> !state.retouch.isDefault
    CameraTool.EFFECTS -> state.activeEffect.enabled && state.activeEffect.kind != CameraEffectKind.NONE
}
