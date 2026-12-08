package com.kimo.feature.camera.presentation.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kimo.core.model.AspectRatioPreset
import com.kimo.core.ui.icons.AppIcons
import com.kimo.design.components.StudioBottomDrawer
import com.kimo.design.components.StudioExpressiveSwitch
import com.kimo.design.components.StudioSelectableChip
import com.kimo.feature.camera.domain.model.AnamorphicDeSqueeze
import com.kimo.feature.camera.domain.model.CameraColorMode
import com.kimo.feature.camera.domain.model.CameraMicSource
import com.kimo.feature.camera.domain.model.CameraQualityConfig
import com.kimo.feature.camera.domain.model.CameraResolution
import com.kimo.feature.camera.domain.model.CameraUiState
import com.kimo.feature.camera.domain.model.CinemaFrameGuide

@Composable
fun CameraSettingsSheet(
    state: CameraUiState,
    onUpdateQuality: ((CameraQualityConfig) -> CameraQualityConfig) -> Unit,
    onDismiss: () -> Unit
) {
    StudioBottomDrawer(
        onDismiss = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(vertical = 8.dp)
                .testTag("camera_settings_sheet")
        ) {
            Text(
                text = "Camera Quality & Capture Settings",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )

            // Real Storage Estimator Banner
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (state.isLowStorage) {
                    MaterialTheme.colorScheme.errorContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(12.dp)
                ) {
                    Icon(
                        imageVector = if (state.isLowStorage) AppIcons.WarningFilled else AppIcons.Storage,
                        contentDescription = "Storage estimate",
                        tint = if (state.isLowStorage) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (state.isLowStorage) {
                                "Low Storage Warning (${state.availableStorageMb} MB free)"
                            } else {
                                "${state.availableStorageMb} MB available • Est. ~${state.estimatedRecordingMb} MB max"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Save location: ${state.quality.saveLocationLabel}${if (state.quality.saveToGalleryCopy) " + Movies/KimoStudio" else ""}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Resolution (strictly hardware-supported)
            SettingsChipGroup(
                title = "Resolution (device-verified)",
                subtitle = if (CameraResolution.UHD_4K !in state.capabilities.supportedResolutions) {
                    "4K is not supported by this lens."
                } else null
            ) {
                CameraResolution.entries.forEach { res ->
                    val supported = res in state.capabilities.supportedResolutions
                    StudioSelectableChip(
                        label = if (supported) res.label else "${res.label} (N/A)",
                        selected = state.quality.resolution == res,
                        enabled = supported,
                        onClick = { onUpdateQuality { it.copy(resolution = res) } },
                        testTag = "camera_res_${res.name.lowercase()}"
                    )
                }
            }

            // Frame Rate
            SettingsChipGroup(
                title = "Frame Rate",
                subtitle = if (60 !in state.capabilities.supportedFps) {
                    "60 FPS is not supported by this camera sensor."
                } else null
            ) {
                listOf(24, 30, 60, 120).forEach { fps ->
                    val supported = fps in state.capabilities.supportedFps
                    StudioSelectableChip(
                        label = "$fps FPS",
                        selected = state.quality.fps == fps,
                        enabled = supported,
                        onClick = { onUpdateQuality { it.copy(fps = fps) } },
                        testTag = "camera_fps_$fps"
                    )
                }
            }

            // Color Mode (SDR / HDR / Pro Log)
            SettingsChipGroup(
                title = "Dynamic Range",
                subtitle = if (!state.capabilities.supportsHdr) {
                    "HLG 10-bit HDR unavailable on this lens; Pro Log is available."
                } else null
            ) {
                CameraColorMode.entries.forEach { mode ->
                    val supported = mode != CameraColorMode.HDR || state.capabilities.supportsHdr
                    StudioSelectableChip(
                        label = mode.label,
                        selected = state.quality.colorMode == mode,
                        enabled = supported,
                        onClick = { onUpdateQuality { it.copy(colorMode = mode) } },
                        testTag = "camera_color_${mode.name.lowercase()}"
                    )
                }
            }

            // Aspect Ratio
            SettingsChipGroup(title = "Aspect Ratio") {
                listOf(
                    AspectRatioPreset.PORTRAIT_9_16,
                    AspectRatioPreset.SOCIAL_4_5,
                    AspectRatioPreset.SQUARE_1_1,
                    AspectRatioPreset.LANDSCAPE_16_9
                ).forEach { ratio ->
                    StudioSelectableChip(
                        label = ratio.label,
                        selected = state.quality.aspectRatio == ratio,
                        onClick = { onUpdateQuality { it.copy(aspectRatio = ratio) } },
                        testTag = "camera_ratio_${ratio.name.lowercase()}"
                    )
                }
            }

            // Max Duration
            SettingsChipGroup(title = "Max Clip Duration") {
                listOf(0 to "Unlimited", 30 to "30s", 60 to "1m", 180 to "3m", 300 to "5m", 600 to "10m").forEach { (sec, lbl) ->
                    StudioSelectableChip(
                        label = lbl,
                        selected = state.quality.maxDurationSeconds == sec,
                        onClick = { onUpdateQuality { it.copy(maxDurationSeconds = sec) } },
                        testTag = "camera_dur_$sec"
                    )
                }
            }

            // Microphone Source
            SettingsChipGroup(title = "Microphone Mode") {
                CameraMicSource.entries.forEach { mic ->
                    StudioSelectableChip(
                        label = mic.label,
                        selected = state.quality.micSource == mic,
                        enabled = state.quality.recordAudio && state.micAvailable,
                        onClick = { onUpdateQuality { it.copy(micSource = mic) } },
                        testTag = "camera_mic_${mic.name.lowercase()}"
                    )
                }
            }

            // Pro Photo Capture Switches
            SettingsSwitchRow(
                title = "Ultra HDR Photos",
                subtitle = if (state.capabilities.supportsUltraHdr) {
                    "10-bit gainmap HDR on Android 14+ displays"
                } else {
                    "Not supported on this device"
                },
                checked = state.quality.ultraHdrEnabled && state.capabilities.supportsUltraHdr,
                enabled = state.capabilities.supportsUltraHdr,
                testTag = "switch_ultra_hdr",
                onCheckedChange = { v ->
                    onUpdateQuality {
                        it.copy(
                            ultraHdrEnabled = v,
                            rawCaptureEnabled = if (v) false else it.rawCaptureEnabled
                        )
                    }
                }
            )
            SettingsSwitchRow(
                title = "RAW (DNG) Capture",
                subtitle = when {
                    state.capabilities.supportsRawJpegCapture -> "Saves uncompressed DNG + JPEG"
                    state.capabilities.supportsRawCapture -> "Saves uncompressed DNG"
                    else -> "Not supported on this sensor"
                },
                checked = state.quality.rawCaptureEnabled && state.capabilities.supportsRawCapture,
                enabled = state.capabilities.supportsRawCapture,
                testTag = "switch_raw_dng",
                onCheckedChange = { v ->
                    onUpdateQuality {
                        it.copy(
                            rawCaptureEnabled = v,
                            ultraHdrEnabled = if (v) false else it.ultraHdrEnabled
                        )
                    }
                }
            )
            SettingsSwitchRow(
                title = "Night Burst Stack",
                subtitle = "3-frame aligned noise reduction in Night Boost",
                checked = state.quality.burstLowLightStackEnabled,
                testTag = "switch_night_burst_stack",
                onCheckedChange = { v -> onUpdateQuality { it.copy(burstLowLightStackEnabled = v) } }
            )

            // Cinema Optics & Framing
            SettingsChipGroup(title = "Anamorphic De-Squeeze") {
                AnamorphicDeSqueeze.entries.forEach { mode ->
                    StudioSelectableChip(
                        label = mode.label,
                        selected = state.quality.anamorphicDeSqueeze == mode,
                        onClick = { onUpdateQuality { it.copy(anamorphicDeSqueeze = mode) } },
                        testTag = "camera_anamorphic_${mode.name.lowercase()}"
                    )
                }
            }
            SettingsChipGroup(title = "Cinema Frame Guides") {
                CinemaFrameGuide.entries.forEach { guide ->
                    StudioSelectableChip(
                        label = guide.label,
                        selected = state.quality.cinemaFrameGuide == guide,
                        onClick = { onUpdateQuality { it.copy(cinemaFrameGuide = guide) } },
                        testTag = "camera_guide_${guide.name.lowercase()}"
                    )
                }
            }
            SettingsSwitchRow(
                title = "Live Audio Level Meter",
                subtitle = "Real-time dB bar with peak-hold and clipping warning",
                checked = state.quality.audioMeterEnabled,
                testTag = "switch_audio_meter",
                onCheckedChange = { v -> onUpdateQuality { it.copy(audioMeterEnabled = v) } }
            )
            SettingsSwitchRow(
                title = "Voice Isolation",
                subtitle = "Hardware NoiseSuppressor for clearer dialogue",
                checked = state.quality.voiceIsolationEnabled,
                enabled = state.quality.recordAudio && state.micAvailable,
                testTag = "switch_voice_isolation",
                onCheckedChange = { v ->
                    onUpdateQuality {
                        it.copy(
                            voiceIsolationEnabled = v,
                            micSource = if (v) CameraMicSource.VOICE_ISOLATION else CameraMicSource.UNPROCESSED
                        )
                    }
                }
            )

            // Hardware & Framing Switches
            SettingsSwitchRow(
                title = "Video Stabilization",
                subtitle = if (state.capabilities.supportsVideoStabilization) "Hardware stabilization active" else "Not reported on this lens",
                checked = state.quality.videoStabilizationEnabled && state.capabilities.supportsVideoStabilization,
                enabled = state.capabilities.supportsVideoStabilization,
                onCheckedChange = { v -> onUpdateQuality { it.copy(videoStabilizationEnabled = v) } }
            )
            SettingsSwitchRow(
                title = "Horizontal Lock",
                subtitle = "Counter-rotates frame to keep horizon flat while moving",
                checked = state.quality.horizontalLockEnabled,
                onCheckedChange = { v -> onUpdateQuality { it.copy(horizontalLockEnabled = v) } }
            )
            SettingsSwitchRow(
                title = "Rule-of-Thirds Grid",
                subtitle = "Framing overlay on camera preview",
                checked = state.quality.showGrid,
                onCheckedChange = { v -> onUpdateQuality { it.copy(showGrid = v) } }
            )
            SettingsSwitchRow(
                title = "Horizon Level Indicator",
                subtitle = "Uses hardware accelerometer tilt sensor",
                checked = state.quality.showLevelIndicator,
                onCheckedChange = { v -> onUpdateQuality { it.copy(showLevelIndicator = v) } }
            )
            SettingsSwitchRow(
                title = "Record Audio",
                subtitle = if (state.micAvailable) "Capture audio alongside video" else "No microphone detected",
                checked = state.quality.recordAudio && state.micAvailable,
                enabled = state.micAvailable,
                onCheckedChange = { v -> onUpdateQuality { it.copy(recordAudio = v) } }
            )
            SettingsSwitchRow(
                title = "Also Save Copy to Gallery",
                subtitle = "Copies finalized MP4 to Movies/KimoStudio via MediaStore",
                checked = state.quality.saveToGalleryCopy,
                onCheckedChange = { v -> onUpdateQuality { it.copy(saveToGalleryCopy = v) } }
            )

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@Composable
private fun SettingsChipGroup(
    title: String,
    subtitle: String? = null,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        if (subtitle != null) {
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            content()
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    testTag: String? = null,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        StudioExpressiveSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            testTag = testTag ?: "sheet_switch_${title.lowercase().replace(" ", "_")}"
        )
    }
}
