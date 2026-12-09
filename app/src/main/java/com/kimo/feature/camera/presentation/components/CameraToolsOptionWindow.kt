package com.kimo.feature.camera.presentation.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kimo.core.model.AspectRatioPreset
import com.kimo.core.ui.icons.AppIcons
import com.kimo.core.ui.icons.AudioIcons
import com.kimo.core.ui.icons.CameraIcons
import com.kimo.core.ui.icons.EditorIcons
import com.kimo.design.tokens.JetBrainsMonoFontFamily
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoPalette
import com.kimo.feature.camera.domain.model.CameraCaptureMode
import com.kimo.feature.camera.domain.model.CameraColorMode
import com.kimo.feature.camera.domain.model.CameraFlashMode
import com.kimo.feature.camera.domain.model.CameraQualityConfig
import com.kimo.feature.camera.domain.model.CameraResolution
import com.kimo.feature.camera.domain.model.CameraTool
import com.kimo.feature.camera.domain.model.TimerCountdownMode

private val TOOLS_GRID_BG = Color.Black.copy(alpha = 0.72f)
private val TOOLS_GRID_DIVIDER = Color.White.copy(alpha = 0.14f)
private val TOOLS_GRID_ACTIVE_ACCENT = Color(0xFFFF3B30)

private val CAMERA_CANVAS_PRESETS = listOf(
    AspectRatioPreset.PORTRAIT_9_16,
    AspectRatioPreset.PORTRAIT_3_4,
    AspectRatioPreset.LANDSCAPE_4_3,
    AspectRatioPreset.SQUARE_1_1,
    AspectRatioPreset.SOCIAL_4_5,
    AspectRatioPreset.LANDSCAPE_16_9
)

private data class CameraToolGridCell(
    val icon: ImageVector,
    val label: String,
    val active: Boolean,
    val enabled: Boolean = true,
    val testTag: String,
    val onClick: () -> Unit
)

private fun creatorToolIcon(tool: CameraTool, active: Boolean): ImageVector = when (tool) {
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

/**
 * Unified Bottom-Right Camera Tools & Creator Studio Drawer:
 * - Houses ALL creator tools (moved cleanly from the left side rail so the viewfinder stays 100% open),
 *   the live Canvas / Aspect Ratio selector (`9:16`, `3:4`, `4:3`, `1:1`, `4:5`, `16:9`),
 *   and all camera controls (Flash, Night, Timer, H-Lock, Res, FPS, HDR, Mic, VU Meter, Voice Iso, Grid, Level, More, Close).
 * - Triggered by tapping the bottom-right Tools icon OR long-pressing the active mode pill.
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
    nightBoostEnabled: Boolean = false,
    availableCreatorTools: List<CameraTool> = emptyList(),
    activeCreatorTool: CameraTool? = null,
    isCreatorToolActive: (CameraTool) -> Boolean = { false },
    speedLabel: String? = null,
    onSelectCreatorTool: (CameraTool) -> Unit = {},
    onSelectAspectRatio: (AspectRatioPreset) -> Unit = {},
    onToggleAudioMeter: () -> Unit = {},
    onToggleVoiceIsolation: () -> Unit = {},
    onToggleNightBoost: () -> Unit = {},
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
    sensorUiRotationDeg: Float = 0f,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val optionRot by animateFloatAsState(
        targetValue = sensorUiRotationDeg,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 360f),
        label = "camera_tools_option_rot"
    )

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() +
            slideInVertically(spring(dampingRatio = 0.74f, stiffness = 480f)) { it / 5 } +
            scaleIn(
                initialScale = 0.88f,
                transformOrigin = TransformOrigin(0.84f, 1.0f),
                animationSpec = spring(dampingRatio = 0.74f, stiffness = 480f)
            ),
        exit = fadeOut() +
            slideOutVertically(spring(dampingRatio = 0.88f, stiffness = 540f)) { it / 5 } +
            scaleOut(
                targetScale = 0.90f,
                transformOrigin = TransformOrigin(0.84f, 1.0f),
                animationSpec = spring(dampingRatio = 0.88f, stiffness = 540f)
            ),
        modifier = modifier
    ) {
        val resShort = when (quality.resolution) {
            CameraResolution.UHD_8K -> "8K"
            CameraResolution.UHD_4K -> "4K"
            CameraResolution.QHD_1440P -> "2K"
            CameraResolution.FHD_1080P -> "1080p"
            CameraResolution.HD_720P -> "720p"
        }

        val flashCell = CameraToolGridCell(
            icon = when (flashMode) {
                CameraFlashMode.OFF -> CameraIcons.FlashOff
                CameraFlashMode.AUTO -> CameraIcons.FlashAuto
                CameraFlashMode.ON, CameraFlashMode.TORCH -> CameraIcons.FlashOn
            },
            label = if (flashMode == CameraFlashMode.OFF) "Flash" else flashMode.label,
            active = flashMode != CameraFlashMode.OFF,
            testTag = "camera_flash_button",
            onClick = {
                KimoHaptics.performSnapTick(view, hapticsEnabled)
                onCycleFlash()
            }
        )
        val timerCell = CameraToolGridCell(
            icon = if (timerMode != TimerCountdownMode.OFF) CameraIcons.TimerActive else CameraIcons.Timer,
            label = if (timerMode == TimerCountdownMode.OFF) "Timer" else timerMode.label,
            active = timerMode != TimerCountdownMode.OFF,
            testTag = "camera_hold_opt_timer",
            onClick = {
                KimoHaptics.performSnapTick(view, hapticsEnabled)
                onCycleTimer()
            }
        )
        val hLockCell = CameraToolGridCell(
            icon = CameraIcons.HorizonLock,
            label = "H-Lock",
            active = quality.horizontalLockEnabled,
            testTag = "camera_hold_opt_hlock",
            onClick = {
                KimoHaptics.performSnapTick(view, hapticsEnabled)
                onToggleHorizontalLock()
            }
        )
        val gridCell = CameraToolGridCell(
            icon = CameraIcons.Grid,
            label = "Grid",
            active = quality.showGrid,
            testTag = "camera_tools_opt_grid",
            onClick = {
                KimoHaptics.performSnapTick(view, hapticsEnabled)
                onToggleGrid()
            }
        )
        val levelCell = CameraToolGridCell(
            icon = CameraIcons.Level,
            label = "Level",
            active = quality.showLevelIndicator,
            testTag = "camera_tools_opt_level",
            onClick = {
                KimoHaptics.performSnapTick(view, hapticsEnabled)
                onToggleLevel()
            }
        )
        val resCell = CameraToolGridCell(
            icon = EditorIcons.AspectRatio,
            label = resShort,
            active = quality.resolution >= CameraResolution.UHD_4K,
            enabled = supportedResolutions.size > 1,
            testTag = "camera_hold_opt_resolution",
            onClick = {
                KimoHaptics.performSnapTick(view, hapticsEnabled)
                onCycleResolution()
            }
        )
        val fpsCell = CameraToolGridCell(
            icon = CameraIcons.Speed,
            label = "${quality.fps} FPS",
            active = quality.fps >= 60,
            enabled = supportedFps.size > 1,
            testTag = "camera_hold_opt_fps",
            onClick = {
                KimoHaptics.performSnapTick(view, hapticsEnabled)
                onCycleFps()
            }
        )
        val hdrCell = CameraToolGridCell(
            icon = AppIcons.Sparkle,
            label = "HDR",
            active = quality.colorMode == CameraColorMode.HDR,
            testTag = "camera_tools_opt_hdr",
            onClick = {
                KimoHaptics.performSnapTick(view, hapticsEnabled)
                onToggleHdr()
            }
        )
        val micCell = CameraToolGridCell(
            icon = if (quality.recordAudio) AudioIcons.Microphone else AudioIcons.VolumeMute,
            label = if (quality.recordAudio) "Mic" else "Muted",
            active = !quality.recordAudio,
            testTag = "camera_tools_opt_mic",
            onClick = {
                KimoHaptics.performSnapTick(view, hapticsEnabled)
                onToggleAudio()
            }
        )
        val vuMeterCell = CameraToolGridCell(
            icon = AudioIcons.Waveform,
            label = "VU Meter",
            active = quality.audioMeterEnabled,
            enabled = quality.recordAudio,
            testTag = "camera_tools_opt_vu_meter",
            onClick = {
                KimoHaptics.performSnapTick(view, hapticsEnabled)
                onToggleAudioMeter()
            }
        )
        val voiceIsoCell = CameraToolGridCell(
            icon = AudioIcons.Voiceover,
            label = "Voice Iso",
            active = quality.voiceIsolationEnabled,
            enabled = quality.recordAudio,
            testTag = "camera_tools_opt_voice_iso",
            onClick = {
                KimoHaptics.performSnapTick(view, hapticsEnabled)
                onToggleVoiceIsolation()
            }
        )
        val nightBoostCell = CameraToolGridCell(
            icon = if (nightBoostEnabled) AppIcons.SparkleFilled else AppIcons.Sparkle,
            label = "Night",
            active = nightBoostEnabled,
            testTag = "camera_night_boost_button",
            onClick = {
                KimoHaptics.performSnapTick(view, hapticsEnabled)
                onToggleNightBoost()
            }
        )
        val settingsCell = CameraToolGridCell(
            icon = AppIcons.Settings,
            label = "Settings",
            active = false,
            testTag = "camera_open_full_settings_btn",
            onClick = {
                KimoHaptics.performSnapTick(view, hapticsEnabled)
                onOpenFullSettings()
            }
        )
        val closeCell = CameraToolGridCell(
            icon = AppIcons.Close,
            label = "Close",
            active = false,
            testTag = "camera_tools_close_button",
            onClick = {
                KimoHaptics.performSnapTick(view, hapticsEnabled)
                onDismiss()
            }
        )

        val cells: List<CameraToolGridCell> = when (captureMode) {
            CameraCaptureMode.ACTION -> buildList {
                add(flashCell)
                add(nightBoostCell)
                add(hLockCell)
                add(resCell)
                add(fpsCell)
                if (supportsHdr) add(hdrCell)
                add(micCell)
                add(vuMeterCell)
                add(voiceIsoCell)
                add(gridCell)
                add(levelCell)
                add(settingsCell)
                add(closeCell)
            }
            CameraCaptureMode.PHOTO, CameraCaptureMode.PORTRAIT -> buildList {
                add(flashCell)
                add(nightBoostCell)
                add(timerCell)
                if (supportsHdr) add(hdrCell)
                add(gridCell)
                add(levelCell)
                add(settingsCell)
                add(closeCell)
            }
            CameraCaptureMode.PRO, CameraCaptureMode.DUAL -> buildList {
                add(flashCell)
                add(timerCell)
                add(resCell)
                add(fpsCell)
                add(micCell)
                add(vuMeterCell)
                add(voiceIsoCell)
                add(gridCell)
                add(levelCell)
                add(settingsCell)
                add(closeCell)
            }
            CameraCaptureMode.SLOW_MO -> listOf(
                flashCell,
                hLockCell,
                timerCell,
                resCell,
                gridCell,
                levelCell,
                settingsCell,
                closeCell
            )
            CameraCaptureMode.VIDEO -> buildList {
                add(flashCell)
                add(nightBoostCell)
                add(timerCell)
                add(hLockCell)
                if (supportsHdr) add(hdrCell)
                add(resCell)
                add(fpsCell)
                add(micCell)
                add(vuMeterCell)
                add(voiceIsoCell)
                add(gridCell)
                add(levelCell)
                add(settingsCell)
                add(closeCell)
            }
        }

        val rows = cells.chunked(4)

        Surface(
            shape = RoundedCornerShape(22.dp),
            color = TOOLS_GRID_BG,
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
            modifier = Modifier
                .widthIn(max = 396.dp)
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .testTag("camera_mode_hold_options")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 430.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                // Section 1: Integrated Canvas / Aspect Ratio Selector
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .testTag("camera_tools_canvas_section")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "CANVAS SIZE",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.9.sp
                            ),
                            color = Color.White.copy(alpha = 0.68f)
                        )
                        Text(
                            text = quality.aspectRatio.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold
                            ),
                            color = KimoPalette.FocusGold
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CAMERA_CANVAS_PRESETS.forEach { preset ->
                            val selected = quality.aspectRatio == preset
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .height(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (selected) KimoPalette.FocusGold else Color.White.copy(alpha = 0.10f)
                                    )
                                    .border(
                                        width = 0.85.dp,
                                        color = if (selected) KimoPalette.FocusGold else Color.White.copy(alpha = 0.24f),
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                    .clickable {
                                        KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                                        onSelectAspectRatio(preset)
                                    }
                                    .padding(horizontal = 11.dp)
                                    .testTag("camera_canvas_ratio_${preset.name.lowercase()}")
                            ) {
                                Text(
                                    text = if (preset == AspectRatioPreset.PORTRAIT_9_16) "9:16 Full" else preset.label,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.5.sp,
                                        fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold
                                    ),
                                    color = if (selected) Color.Black else Color.White.copy(alpha = 0.92f),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }

                // Section 2: All Creator Studio Tools (moved from floating left side rail into More menu)
                if (availableCreatorTools.isNotEmpty()) {
                    HorizontalDivider(thickness = 0.5.dp, color = TOOLS_GRID_DIVIDER)
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("camera_tools_creator_section")
                    ) {
                        Text(
                            text = "CREATOR TOOLS",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.9.sp
                            ),
                            color = Color.White.copy(alpha = 0.68f)
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            availableCreatorTools.forEach { tool ->
                                val isOpen = activeCreatorTool == tool
                                val isConfigured = isCreatorToolActive(tool)
                                val label = if (tool == CameraTool.SPEED && !speedLabel.isNullOrBlank()) {
                                    speedLabel
                                } else {
                                    tool.label
                                }
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .widthIn(min = 56.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(
                                            when {
                                                isOpen -> KimoPalette.FocusGold.copy(alpha = 0.24f)
                                                isConfigured -> TOOLS_GRID_ACTIVE_ACCENT.copy(alpha = 0.22f)
                                                else -> Color.White.copy(alpha = 0.08f)
                                            }
                                        )
                                        .border(
                                            width = 0.9.dp,
                                            color = when {
                                                isOpen -> KimoPalette.FocusGold
                                                isConfigured -> TOOLS_GRID_ACTIVE_ACCENT.copy(alpha = 0.85f)
                                                else -> Color.White.copy(alpha = 0.22f)
                                            },
                                            shape = RoundedCornerShape(14.dp)
                                        )
                                        .clickable {
                                            KimoHaptics.performSnapTick(view, hapticsEnabled)
                                            onSelectCreatorTool(tool)
                                        }
                                        .padding(horizontal = 10.dp, vertical = 8.dp)
                                        .testTag("camera_rail_${tool.name.lowercase()}")
                                ) {
                                    Box {
                                        Icon(
                                            imageVector = creatorToolIcon(tool, isOpen || isConfigured),
                                            contentDescription = tool.label,
                                            tint = when {
                                                isOpen -> KimoPalette.FocusGold
                                                isConfigured -> TOOLS_GRID_ACTIVE_ACCENT
                                                else -> Color.White.copy(alpha = 0.94f)
                                            },
                                            modifier = Modifier
                                                .size(20.dp)
                                                .graphicsLayer { rotationZ = optionRot }
                                        )
                                        if (isConfigured && !isOpen) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .size(5.dp)
                                                    .clip(CircleShape)
                                                    .background(TOOLS_GRID_ACTIVE_ACCENT)
                                            )
                                        }
                                    }
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 10.sp,
                                            fontWeight = if (isOpen || isConfigured) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        color = when {
                                            isOpen -> KimoPalette.FocusGold
                                            isConfigured -> Color.White
                                            else -> Color.White.copy(alpha = 0.88f)
                                        },
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(thickness = 0.5.dp, color = TOOLS_GRID_DIVIDER)

                // Section 3: 4-Column Camera Hardware Controls Grid
                rows.forEachIndexed { rowIdx, rowCells ->
                    if (rowIdx > 0) {
                        HorizontalDivider(thickness = 0.5.dp, color = TOOLS_GRID_DIVIDER)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min)
                    ) {
                        for (colIdx in 0 until 4) {
                            if (colIdx > 0) {
                                Box(
                                    modifier = Modifier
                                        .width(0.5.dp)
                                        .fillMaxHeight()
                                        .background(TOOLS_GRID_DIVIDER)
                                )
                            }
                            val cell = rowCells.getOrNull(colIdx)
                            if (cell != null) {
                                ToolsGridTile(
                                    cell = cell,
                                    optionRotationDeg = optionRot,
                                    modifier = Modifier.weight(1f)
                                )
                            } else {
                                Spacer(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(68.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolsGridTile(
    cell: CameraToolGridCell,
    optionRotationDeg: Float = 0f,
    modifier: Modifier = Modifier
) {
    val contentColor = when {
        !cell.enabled -> Color.White.copy(alpha = 0.34f)
        cell.active -> TOOLS_GRID_ACTIVE_ACCENT
        else -> Color.White.copy(alpha = 0.92f)
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .height(68.dp)
            .minimumInteractiveComponentSize()
            .clickable(enabled = cell.enabled, onClick = cell.onClick)
            .padding(horizontal = 4.dp, vertical = 6.dp)
            .testTag(cell.testTag)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.graphicsLayer {
                rotationZ = optionRotationDeg
            }
        ) {
            Icon(
                imageVector = cell.icon,
                contentDescription = cell.label,
                tint = contentColor,
                modifier = Modifier.size(21.dp)
            )
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text = cell.label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.sp,
                    letterSpacing = 0.1.sp
                ),
                fontWeight = if (cell.active) FontWeight.SemiBold else FontWeight.Normal,
                color = contentColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
