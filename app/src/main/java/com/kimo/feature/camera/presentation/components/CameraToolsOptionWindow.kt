package com.kimo.feature.camera.presentation.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.AudioIcons
import com.kimo.core.ui.icons.CameraIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoPalette
import com.kimo.feature.camera.domain.model.CameraCaptureMode
import com.kimo.feature.camera.domain.model.CameraColorMode
import com.kimo.feature.camera.domain.model.CameraFlashMode
import com.kimo.feature.camera.domain.model.CameraQualityConfig
import com.kimo.feature.camera.domain.model.CameraResolution
import com.kimo.feature.camera.domain.model.TimerCountdownMode

/**
 * Single-source-of-truth frosted-glass iPhone-style Camera Tools Option Window
 * triggered by EITHER tapping the Camera Tools icon OR long-pressing the active mode pill.
 */
@Composable
fun CameraToolsOptionWindow(
    visible: Boolean,
    captureMode: CameraCaptureMode,
    flashMode: CameraFlashMode,
    quality: CameraQualityConfig,
    timerMode: TimerCountdownMode,
    supportedResolutions: List<CameraResolution>,
    supportedFps: List<Int>,
    supportsHdr: Boolean,
    hapticsEnabled: Boolean,
    onCycleFlash: () -> Unit,
    onToggleHorizontalLock: () -> Unit,
    onCycleTimer: () -> Unit,
    onCycleResolution: () -> Unit,
    onCycleFps: () -> Unit,
    onToggleGrid: () -> Unit,
    onToggleLevel: () -> Unit,
    onToggleHdr: () -> Unit,
    onToggleAudio: () -> Unit,
    onOpenFullSettings: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() +
            slideInVertically(spring(dampingRatio = 0.84f, stiffness = 460f)) { it / 4 } +
            scaleIn(initialScale = 0.94f),
        exit = fadeOut() +
            slideOutVertically(spring(dampingRatio = 0.86f, stiffness = 480f)) { it / 4 } +
            scaleOut(targetScale = 0.94f),
        modifier = modifier
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = KimoPalette.CameraHudSurface.copy(alpha = 0.88f),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
            shadowElevation = 16.dp,
            modifier = Modifier
                .widthIn(max = 380.dp)
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .testTag("camera_mode_hold_options")
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Spacer(modifier = Modifier.width(28.dp))
                    Text(
                        text = "${captureMode.label.uppercase()} TOOLS",
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.2.sp),
                        fontWeight = FontWeight.Bold,
                        color = Color.White.copy(alpha = 0.78f),
                        maxLines = 1,
                        softWrap = false
                    )
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.12f))
                            .clickable(onClick = onDismiss)
                            .testTag("camera_tools_close_button")
                    ) {
                        Icon(
                            imageVector = AppIcons.Close,
                            contentDescription = "Close camera tools",
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }

                // Row 1: Flash, H-Lock, Timer
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    ToolsWindowCircularButton(
                        icon = when (flashMode) {
                            CameraFlashMode.OFF -> CameraIcons.FlashOff
                            CameraFlashMode.AUTO -> CameraIcons.FlashAuto
                            CameraFlashMode.ON, CameraFlashMode.TORCH -> CameraIcons.FlashOn
                        },
                        label = "FLASH • ${flashMode.label.uppercase()}",
                        active = flashMode != CameraFlashMode.OFF,
                        onClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onCycleFlash()
                        },
                        testTag = "camera_flash_button"
                    )
                    ToolsWindowCircularButton(
                        icon = CameraIcons.HorizonLock,
                        label = if (quality.horizontalLockEnabled) "H-LOCK ON" else "H-LOCK",
                        active = quality.horizontalLockEnabled,
                        onClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onToggleHorizontalLock()
                        },
                        testTag = "camera_hold_opt_hlock"
                    )
                    ToolsWindowCircularButton(
                        icon = if (timerMode != TimerCountdownMode.OFF) CameraIcons.TimerActive else CameraIcons.Timer,
                        label = if (timerMode == TimerCountdownMode.OFF) "TIMER" else "TIMER ${timerMode.label}",
                        active = timerMode != TimerCountdownMode.OFF,
                        onClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onCycleTimer()
                        },
                        testTag = "camera_hold_opt_timer"
                    )
                }

                // Row 2: Resolution, FPS, Grid
                val resShort = when (quality.resolution) {
                    CameraResolution.UHD_8K -> "8K"
                    CameraResolution.UHD_4K -> "4K"
                    CameraResolution.QHD_1440P -> "2K"
                    CameraResolution.FHD_1080P -> "1080P"
                    CameraResolution.HD_720P -> "720P"
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    ToolsWindowCircularButton(
                        icon = EditorIcons.AspectRatio,
                        label = "RES • $resShort",
                        active = quality.resolution >= CameraResolution.UHD_4K,
                        enabled = supportedResolutions.size > 1,
                        onClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onCycleResolution()
                        },
                        testTag = "camera_hold_opt_resolution"
                    )
                    ToolsWindowCircularButton(
                        icon = CameraIcons.Speed,
                        label = "${quality.fps} FPS",
                        active = quality.fps >= 60,
                        enabled = supportedFps.size > 1,
                        onClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onCycleFps()
                        },
                        testTag = "camera_hold_opt_fps"
                    )
                    ToolsWindowCircularButton(
                        icon = CameraIcons.Grid,
                        label = "GRID",
                        active = quality.showGrid,
                        onClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onToggleGrid()
                        },
                        testTag = "camera_tools_opt_grid"
                    )
                }

                // Row 3: Level, HDR / Audio, Full Settings
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    ToolsWindowCircularButton(
                        icon = CameraIcons.Level,
                        label = "LEVEL",
                        active = quality.showLevelIndicator,
                        onClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onToggleLevel()
                        },
                        testTag = "camera_tools_opt_level"
                    )
                    if (supportsHdr) {
                        ToolsWindowCircularButton(
                            icon = AppIcons.Sparkle,
                            label = if (quality.colorMode == CameraColorMode.HDR) "HDR ON" else "HDR",
                            active = quality.colorMode == CameraColorMode.HDR,
                            onClick = {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                onToggleHdr()
                            },
                            testTag = "camera_tools_opt_hdr"
                        )
                    } else {
                        ToolsWindowCircularButton(
                            icon = if (quality.recordAudio) AudioIcons.Microphone else AudioIcons.VolumeMute,
                            label = if (quality.recordAudio) "MIC ON" else "MIC OFF",
                            active = quality.recordAudio,
                            onClick = {
                                KimoHaptics.performSnapTick(view, hapticsEnabled)
                                onToggleAudio()
                            },
                            testTag = "camera_tools_opt_mic"
                        )
                    }
                    ToolsWindowCircularButton(
                        icon = AppIcons.Settings,
                        label = "SETTINGS",
                        active = false,
                        onClick = {
                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                            onOpenFullSettings()
                        },
                        testTag = "camera_open_full_settings_btn"
                    )
                }
            }
        }
    }
}

@Composable
private fun ToolsWindowCircularButton(
    icon: ImageVector,
    label: String,
    active: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
    testTag: String
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier
            .width(84.dp)
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 2.dp)
            .testTag(testTag)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(
                    when {
                        !enabled -> Color.White.copy(alpha = 0.06f)
                        active -> KimoPalette.FocusGold
                        else -> Color.White.copy(alpha = 0.14f)
                    }
                )
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = when {
                    !enabled -> Color.White.copy(alpha = 0.35f)
                    active -> KimoPalette.CameraTrayBackground
                    else -> Color.White
                },
                modifier = Modifier.size(22.dp)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                letterSpacing = 0.3.sp
            ),
            fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
            color = when {
                !enabled -> Color.White.copy(alpha = 0.42f)
                active -> KimoPalette.FocusGold
                else -> Color.White.copy(alpha = 0.86f)
            },
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}
