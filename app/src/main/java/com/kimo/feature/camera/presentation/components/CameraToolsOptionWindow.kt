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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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

private val TOOLS_PANEL_BG = Color(0xFF0A0B0E).copy(alpha = 0.88f)
private val TOOLS_HAIRLINE = Color.White.copy(alpha = 0.10f)
private val TOOLS_ACTIVE_ACCENT = Color(0xFFFF3B30)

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
    val accentColor: Color = TOOLS_ACTIVE_ACCENT,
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
 * Clean Nothing-Camera-inspired More Options panel:
 * - Slim header with mode label, borderless Settings icon, and borderless Close icon.
 * - Borderless inline aspect-ratio / canvas size strip with subtle gold active dot.
 * - Unified borderless 4-column icon + label toggle grid integrating Creator Tools & Camera Controls
 *   with zero inner cell borders or card clutter.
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
    isWideAngleMode: Boolean = false,
    faceTrackingEnabled: Boolean = true,
    onToggleWideAngleMode: () -> Unit = {},
    onToggleFaceTracking: () -> Unit = {},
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
                initialScale = 0.90f,
                transformOrigin = TransformOrigin(0.84f, 1.0f),
                animationSpec = spring(dampingRatio = 0.74f, stiffness = 480f)
            ),
        exit = fadeOut() +
            slideOutVertically(spring(dampingRatio = 0.88f, stiffness = 540f)) { it / 5 } +
            scaleOut(
                targetScale = 0.92f,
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
            accentColor = KimoPalette.FocusGold,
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
            accentColor = KimoPalette.FocusGold,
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
            accentColor = KimoPalette.FocusGold,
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
            accentColor = KimoPalette.FocusGold,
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
            accentColor = KimoPalette.FocusGold,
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
            accentColor = KimoPalette.FocusGold,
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
            accentColor = KimoPalette.FocusGold,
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
            accentColor = TOOLS_ACTIVE_ACCENT,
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
            accentColor = KimoPalette.FocusGold,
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
            accentColor = KimoPalette.FocusGold,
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
            accentColor = KimoPalette.FocusGold,
            testTag = "camera_night_boost_button",
            onClick = {
                KimoHaptics.performSnapTick(view, hapticsEnabled)
                onToggleNightBoost()
            }
        )
        val wideAngleCell = CameraToolGridCell(
            icon = EditorIcons.Fullscreen,
            label = "Wide",
            active = isWideAngleMode,
            accentColor = KimoPalette.FocusGold,
            testTag = "camera_tools_opt_wide_angle",
            onClick = {
                KimoHaptics.performSnapTick(view, hapticsEnabled)
                onToggleWideAngleMode()
            }
        )
        val faceTrackCell = CameraToolGridCell(
            icon = EditorIcons.Cutout,
            label = "Face Track",
            active = faceTrackingEnabled,
            accentColor = KimoPalette.FocusGold,
            testTag = "camera_tools_opt_face_track",
            onClick = {
                KimoHaptics.performSnapTick(view, hapticsEnabled)
                onToggleFaceTracking()
            }
        )

        val hardwareCells: List<CameraToolGridCell> = when (captureMode) {
            CameraCaptureMode.ACTION -> buildList {
                add(flashCell)
                add(wideAngleCell)
                add(faceTrackCell)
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
            }
            CameraCaptureMode.PHOTO, CameraCaptureMode.PORTRAIT, CameraCaptureMode.STUDIO -> buildList {
                add(flashCell)
                add(wideAngleCell)
                add(faceTrackCell)
                add(nightBoostCell)
                add(timerCell)
                if (supportsHdr) add(hdrCell)
                add(gridCell)
                add(levelCell)
            }
            CameraCaptureMode.PRO, CameraCaptureMode.DUAL -> buildList {
                add(flashCell)
                add(wideAngleCell)
                add(faceTrackCell)
                add(timerCell)
                add(resCell)
                add(fpsCell)
                add(micCell)
                add(vuMeterCell)
                add(voiceIsoCell)
                add(gridCell)
                add(levelCell)
            }
            CameraCaptureMode.SLOW_MO -> listOf(
                flashCell,
                wideAngleCell,
                faceTrackCell,
                hLockCell,
                timerCell,
                resCell,
                gridCell,
                levelCell
            )
            CameraCaptureMode.VIDEO -> buildList {
                add(flashCell)
                add(wideAngleCell)
                add(faceTrackCell)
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
            }
        }

        val creatorCells: List<CameraToolGridCell> = availableCreatorTools.map { tool ->
            val isOpen = activeCreatorTool == tool
            val isConfigured = isCreatorToolActive(tool)
            val label = if (tool == CameraTool.SPEED && !speedLabel.isNullOrBlank()) {
                speedLabel
            } else {
                tool.label
            }
            CameraToolGridCell(
                icon = creatorToolIcon(tool, isOpen || isConfigured),
                label = label,
                active = isOpen || isConfigured,
                accentColor = if (isOpen) KimoPalette.FocusGold else TOOLS_ACTIVE_ACCENT,
                testTag = "camera_rail_${tool.name.lowercase()}",
                onClick = {
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                    onSelectCreatorTool(tool)
                }
            )
        }

        Surface(
            shape = RoundedCornerShape(24.dp),
            color = TOOLS_PANEL_BG,
            border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.16f)),
            modifier = Modifier
                .widthIn(max = 388.dp)
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .testTag("camera_mode_hold_options")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 430.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(top = 6.dp, bottom = 10.dp)
            ) {
                // Top Header Bar: Mode indicator + Borderless Settings & Close actions (Nothing style)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = captureMode.label.uppercase(),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.0.sp
                            ),
                            color = Color.White.copy(alpha = 0.62f)
                        )
                        Text(
                            text = "•",
                            fontSize = 10.sp,
                            color = Color.White.copy(alpha = 0.35f)
                        )
                        Text(
                            text = quality.aspectRatio.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = KimoPalette.FocusGold
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    onOpenFullSettings()
                                }
                                .testTag("camera_open_full_settings_btn")
                        ) {
                            Icon(
                                imageVector = AppIcons.Settings,
                                contentDescription = "Camera settings",
                                tint = Color.White.copy(alpha = 0.88f),
                                modifier = Modifier
                                    .size(19.dp)
                                    .graphicsLayer { rotationZ = optionRot }
                            )
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    onDismiss()
                                }
                                .testTag("camera_tools_close_button")
                        ) {
                            Icon(
                                imageVector = AppIcons.Close,
                                contentDescription = "Close options",
                                tint = Color.White.copy(alpha = 0.78f),
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }

                // Integrated Borderless Aspect Ratio / Canvas Size Strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 2.dp)
                        .testTag("camera_tools_canvas_section"),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CAMERA_CANVAS_PRESETS.forEach { preset ->
                        val selected = quality.aspectRatio == preset
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    KimoHaptics.performSegmentSelect(view, hapticsEnabled)
                                    onSelectAspectRatio(preset)
                                }
                                .testTag("camera_canvas_ratio_${preset.name.lowercase()}")
                        ) {
                            Text(
                                text = preset.label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 11.5.sp,
                                    fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium
                                ),
                                color = if (selected) KimoPalette.FocusGold else Color.White.copy(alpha = 0.72f),
                                maxLines = 1,
                                softWrap = false
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Box(
                                modifier = Modifier
                                    .width(if (selected) 14.dp else 0.dp)
                                    .height(2.dp)
                                    .clip(CircleShape)
                                    .background(if (selected) KimoPalette.FocusGold else Color.Transparent)
                            )
                        }
                    }
                }

                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = TOOLS_HAIRLINE,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                )

                // Borderless 4-column Creator Tools Grid (integrated directly in same style)
                if (creatorCells.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp)
                            .testTag("camera_tools_creator_section")
                    ) {
                        BorderlessToolsGridRows(
                            cells = creatorCells,
                            optionRotationDeg = optionRot
                        )
                    }
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = TOOLS_HAIRLINE,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                    )
                }

                // Borderless 4-column Camera Hardware Controls Grid
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp)
                ) {
                    BorderlessToolsGridRows(
                        cells = hardwareCells,
                        optionRotationDeg = optionRot
                    )
                }
            }
        }
    }
}

@Composable
private fun BorderlessToolsGridRows(
    cells: List<CameraToolGridCell>,
    optionRotationDeg: Float
) {
    val rows = cells.chunked(4)
    Column(
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        rows.forEach { rowCells ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Start,
                verticalAlignment = Alignment.CenterVertically
            ) {
                for (colIdx in 0 until 4) {
                    val cell = rowCells.getOrNull(colIdx)
                    if (cell != null) {
                        BorderlessToolsTile(
                            cell = cell,
                            optionRotationDeg = optionRotationDeg,
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        Spacer(
                            modifier = Modifier
                                .weight(1f)
                                .height(62.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BorderlessToolsTile(
    cell: CameraToolGridCell,
    optionRotationDeg: Float = 0f,
    modifier: Modifier = Modifier
) {
    val iconTint = when {
        !cell.enabled -> Color.White.copy(alpha = 0.30f)
        cell.active -> cell.accentColor
        else -> Color.White.copy(alpha = 0.90f)
    }
    val textTint = when {
        !cell.enabled -> Color.White.copy(alpha = 0.30f)
        cell.active -> Color.White
        else -> Color.White.copy(alpha = 0.78f)
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .height(62.dp)
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = cell.enabled, onClick = cell.onClick)
            .padding(horizontal = 4.dp, vertical = 4.dp)
            .testTag(cell.testTag)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.graphicsLayer {
                rotationZ = optionRotationDeg
            }
        ) {
            Box(contentAlignment = Alignment.TopEnd) {
                Icon(
                    imageVector = cell.icon,
                    contentDescription = cell.label,
                    tint = iconTint,
                    modifier = Modifier
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                        .size(21.dp)
                )
                if (cell.active && cell.enabled) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(cell.accentColor)
                    )
                }
            }
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                text = cell.label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.5.sp,
                    letterSpacing = 0.1.sp
                ),
                fontWeight = if (cell.active) FontWeight.SemiBold else FontWeight.Normal,
                color = textTint,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
