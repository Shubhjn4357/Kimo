package com.kimo.feature.camera.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kimo.core.database.AppSettings
import com.kimo.core.model.AspectRatioPreset
import com.kimo.core.ui.icons.AppIcons
import com.kimo.design.components.LocalStudioBorderless
import com.kimo.design.components.StudioExpressiveSwitch
import com.kimo.design.components.StudioIconButton
import com.kimo.design.components.StudioSelectableChip
import com.kimo.design.components.StudioSurfaceCard
import com.kimo.design.tokens.KimoSpacing
import com.kimo.feature.camera.domain.model.AnamorphicDeSqueeze
import com.kimo.feature.camera.domain.model.CameraColorMode
import com.kimo.feature.camera.domain.model.CameraMicSource
import com.kimo.feature.camera.domain.model.CameraQualityConfig
import com.kimo.feature.camera.domain.model.CameraResolution
import com.kimo.feature.camera.domain.model.CinemaFrameGuide

/**
 * Dedicated full-screen Camera Settings page (iPhone-inspired):
 * Reached from the quick-toggle drawer inside the Camera for full quality, framing, audio,
 * storage, and interactive camera sound customization.
 */
@Composable
fun CameraSettingsScreen(
    cameraViewModel: CameraViewModel,
    appSettings: AppSettings,
    onSetCameraSoundsEnabled: (Boolean) -> Unit,
    onSetCameraZoomSoundEnabled: (Boolean) -> Unit,
    onSetCameraShutterSoundEnabled: (Boolean) -> Unit,
    onSetCameraRecordSoundEnabled: (Boolean) -> Unit,
    onSetCameraCountdownSoundEnabled: (Boolean) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by cameraViewModel.uiState.collectAsStateWithLifecycle()

    CompositionLocalProvider(LocalStudioBorderless provides true) {
        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            containerColor = MaterialTheme.colorScheme.background,
            modifier = modifier.testTag("camera_settings_screen")
        ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = KimoSpacing.md, vertical = KimoSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    StudioIconButton(
                        icon = AppIcons.Back,
                        contentDescription = "Back to camera",
                        onClick = onBack,
                        testTag = "camera_settings_back_btn"
                    )
                    Text(
                        text = "Camera Settings",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                // Storage Strip
                Surface(
                    shape = RoundedCornerShape(16.dp),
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
                        modifier = Modifier.padding(14.dp)
                    ) {
                        Icon(
                            imageVector = if (state.isLowStorage) AppIcons.WarningFilled else AppIcons.Storage,
                            contentDescription = "Storage",
                            tint = if (state.isLowStorage) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${state.availableStorageMb} MB free • ~${state.estimatedRecordingMb} MB est.",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
                            Text(
                                text = state.quality.saveLocationLabel + if (state.quality.saveToGalleryCopy) " + Gallery" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                            if (state.capabilities.lensDiscoverySummary.isNotBlank()) {
                                val ctx = androidx.compose.ui.platform.LocalContext.current
                                Text(
                                    text = "Lenses: ${state.capabilities.lensDiscoverySummary}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                                    ),
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 5,
                                    modifier = Modifier
                                        .clickable {
                                            runCatching {
                                                val cb = ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                                                cb?.setPrimaryClip(
                                                    android.content.ClipData.newPlainText(
                                                        "Camera Lens Info",
                                                        "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}: ${state.capabilities.lensDiscoverySummary}"
                                                    )
                                                )
                                                android.widget.Toast.makeText(ctx, "Lens info copied", android.widget.Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                        .padding(vertical = 4.dp)
                                )
                                if (state.capabilities.lensDiscoverySummary.contains("1x only") ||
                                    state.capabilities.lensDiscoverySummary.contains("blocked by OS HAL")
                                ) {
                                    Text(
                                        text = "Android/OEM only exposes the 1x rear lens to third-party apps on this device.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2
                                    )
                                }
                            }
                        }
                    }
                }

                // Video Format Card
                StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = "Format",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )

                        CameraOptionChipRow(title = "Resolution") {
                            CameraResolution.entries.forEach { res ->
                                val supported = res in state.capabilities.supportedResolutions
                                StudioSelectableChip(
                                    label = res.label,
                                    selected = state.quality.resolution == res,
                                    enabled = supported,
                                    onClick = { cameraViewModel.updateQuality { it.copy(resolution = res) } },
                                    hapticsEnabled = appSettings.hapticsEnabled,
                                    testTag = "cam_set_res_${res.name.lowercase()}"
                                )
                            }
                        }

                        CameraOptionChipRow(title = "Frame Rate") {
                            listOf(24, 30, 60, 120).forEach { fps ->
                                val supported = fps in state.capabilities.supportedFps
                                StudioSelectableChip(
                                    label = "${fps}fps",
                                    selected = state.quality.fps == fps,
                                    enabled = supported,
                                    onClick = { cameraViewModel.updateQuality { it.copy(fps = fps) } },
                                    hapticsEnabled = appSettings.hapticsEnabled,
                                    testTag = "cam_set_fps_$fps"
                                )
                            }
                        }

                        CameraOptionChipRow(title = "Color") {
                            CameraColorMode.entries.forEach { mode ->
                                val supported = mode != CameraColorMode.HDR || state.capabilities.supportsHdr
                                StudioSelectableChip(
                                    label = mode.label,
                                    selected = state.quality.colorMode == mode,
                                    enabled = supported,
                                    onClick = { cameraViewModel.updateQuality { it.copy(colorMode = mode) } },
                                    hapticsEnabled = appSettings.hapticsEnabled,
                                    testTag = "cam_set_color_${mode.name.lowercase()}"
                                )
                            }
                        }

                        CameraOptionChipRow(title = "Aspect Ratio") {
                            listOf(
                                AspectRatioPreset.PORTRAIT_9_16,
                                AspectRatioPreset.SOCIAL_4_5,
                                AspectRatioPreset.SQUARE_1_1,
                                AspectRatioPreset.LANDSCAPE_16_9
                            ).forEach { ratio ->
                                StudioSelectableChip(
                                    label = ratio.label,
                                    selected = state.quality.aspectRatio == ratio,
                                    onClick = { cameraViewModel.updateQuality { it.copy(aspectRatio = ratio) } },
                                    hapticsEnabled = appSettings.hapticsEnabled,
                                    testTag = "cam_set_aspect_${ratio.name.lowercase()}"
                                )
                            }
                        }

                        CameraOptionChipRow(title = "Max Length") {
                            listOf(0 to "Unlimited", 30 to "30s", 60 to "1m", 180 to "3m", 300 to "5m", 600 to "10m").forEach { (sec, lbl) ->
                                StudioSelectableChip(
                                    label = lbl,
                                    selected = state.quality.maxDurationSeconds == sec,
                                    onClick = { cameraViewModel.updateQuality { it.copy(maxDurationSeconds = sec) } },
                                    hapticsEnabled = appSettings.hapticsEnabled,
                                    testTag = "cam_set_len_$sec"
                                )
                            }
                        }
                    }
                }

                // Pro Photo Capture Card
                StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Pro Capture",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        CameraSwitchItem(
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
                                cameraViewModel.updateQuality {
                                    it.copy(
                                        ultraHdrEnabled = v,
                                        rawCaptureEnabled = if (v) false else it.rawCaptureEnabled
                                    )
                                }
                            }
                        )
                        CameraSwitchItem(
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
                                cameraViewModel.updateQuality {
                                    it.copy(
                                        rawCaptureEnabled = v,
                                        ultraHdrEnabled = if (v) false else it.ultraHdrEnabled
                                    )
                                }
                            }
                        )
                        CameraSwitchItem(
                            title = "Night Burst Stack",
                            subtitle = "3-frame aligned noise reduction in Night Boost",
                            checked = state.quality.burstLowLightStackEnabled,
                            testTag = "switch_night_burst_stack",
                            onCheckedChange = { v ->
                                cameraViewModel.updateQuality { it.copy(burstLowLightStackEnabled = v) }
                            }
                        )
                        CameraSwitchItem(
                            title = "Live Audio Level Meter",
                            subtitle = "Real-time dB peak/clipping bar in Video & Pro modes",
                            checked = state.quality.audioMeterEnabled,
                            testTag = "switch_audio_meter",
                            onCheckedChange = { v ->
                                cameraViewModel.updateQuality { it.copy(audioMeterEnabled = v) }
                            }
                        )
                        CameraSwitchItem(
                            title = "Voice Isolation",
                            subtitle = "Hardware NoiseSuppressor for crisp speech",
                            checked = state.quality.voiceIsolationEnabled,
                            enabled = state.quality.recordAudio && state.micAvailable,
                            testTag = "switch_voice_isolation",
                            onCheckedChange = { v ->
                                cameraViewModel.updateQuality {
                                    it.copy(
                                        voiceIsolationEnabled = v,
                                        micSource = if (v) CameraMicSource.VOICE_ISOLATION else CameraMicSource.UNPROCESSED
                                    )
                                }
                            }
                        )
                        Text(
                            text = "Anamorphic De-Squeeze",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Medium
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AnamorphicDeSqueeze.entries.forEach { mode ->
                                StudioSelectableChip(
                                    label = mode.label,
                                    selected = state.quality.anamorphicDeSqueeze == mode,
                                    onClick = { cameraViewModel.updateQuality { it.copy(anamorphicDeSqueeze = mode) } },
                                    testTag = "settings_anamorphic_${mode.name.lowercase()}"
                                )
                            }
                        }
                        Text(
                            text = "Cinema Frame Guides",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Medium
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CinemaFrameGuide.entries.forEach { guide ->
                                StudioSelectableChip(
                                    label = guide.label,
                                    selected = state.quality.cinemaFrameGuide == guide,
                                    onClick = { cameraViewModel.updateQuality { it.copy(cinemaFrameGuide = guide) } },
                                    testTag = "settings_guide_${guide.name.lowercase()}"
                                )
                            }
                        }
                    }
                }

                // Framing & Stabilization Card
                StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Composition & Capture",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        CameraSwitchItem(
                            title = "Stabilization",
                            checked = state.quality.videoStabilizationEnabled && state.capabilities.supportsVideoStabilization,
                            enabled = state.capabilities.supportsVideoStabilization,
                            onCheckedChange = { v -> cameraViewModel.updateQuality { it.copy(videoStabilizationEnabled = v) } }
                        )
                        CameraSwitchItem(
                            title = "Horizontal Lock",
                            checked = state.quality.horizontalLockEnabled,
                            onCheckedChange = { v -> cameraViewModel.updateQuality { it.copy(horizontalLockEnabled = v) } }
                        )
                        CameraSwitchItem(
                            title = "Grid Overlay",
                            checked = state.quality.showGrid,
                            onCheckedChange = { v -> cameraViewModel.updateQuality { it.copy(showGrid = v) } }
                        )
                        CameraSwitchItem(
                            title = "Horizon Level",
                            checked = state.quality.showLevelIndicator,
                            onCheckedChange = { v -> cameraViewModel.updateQuality { it.copy(showLevelIndicator = v) } }
                        )
                        CameraSwitchItem(
                            title = "Save to Gallery",
                            checked = state.quality.saveToGalleryCopy,
                            onCheckedChange = { v -> cameraViewModel.updateQuality { it.copy(saveToGalleryCopy = v) } }
                        )
                    }
                }

                // Audio & Mic Card
                StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Microphone",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        CameraSwitchItem(
                            title = "Record Audio",
                            checked = state.quality.recordAudio && state.micAvailable,
                            enabled = state.micAvailable,
                            onCheckedChange = { v -> cameraViewModel.updateQuality { it.copy(recordAudio = v) } }
                        )
                        CameraOptionChipRow(title = "Input Mode") {
                            CameraMicSource.entries.forEach { mic ->
                                StudioSelectableChip(
                                    label = mic.label,
                                    selected = state.quality.micSource == mic,
                                    enabled = state.quality.recordAudio && state.micAvailable,
                                    onClick = { cameraViewModel.updateQuality { it.copy(micSource = mic) } },
                                    hapticsEnabled = appSettings.hapticsEnabled,
                                    testTag = "cam_set_mic_${mic.name.lowercase()}"
                                )
                            }
                        }
                    }
                }

                // Camera Sounds Card (synced directly with SettingsDataStore)
                StudioSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Camera Sounds",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        CameraSwitchItem(
                            title = "Enable Sounds",
                            checked = appSettings.cameraSoundsEnabled,
                            onCheckedChange = onSetCameraSoundsEnabled
                        )
                        if (appSettings.cameraSoundsEnabled) {
                            CameraSwitchItem(
                                title = "Zoom Ticks",
                                checked = appSettings.cameraZoomSoundEnabled,
                                onCheckedChange = onSetCameraZoomSoundEnabled
                            )
                            CameraSwitchItem(
                                title = "Photo Shutter",
                                checked = appSettings.cameraShutterSoundEnabled,
                                onCheckedChange = onSetCameraShutterSoundEnabled
                            )
                            CameraSwitchItem(
                                title = "Record Start / Stop",
                                checked = appSettings.cameraRecordSoundEnabled,
                                onCheckedChange = onSetCameraRecordSoundEnabled
                            )
                            CameraSwitchItem(
                                title = "Countdown Chime",
                                checked = appSettings.cameraCountdownSoundEnabled,
                                onCheckedChange = onSetCameraCountdownSoundEnabled
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
    }
}

@Composable
private fun CameraOptionChipRow(
    title: String,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false
        )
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
private fun CameraSwitchItem(
    title: String,
    checked: Boolean,
    enabled: Boolean = true,
    subtitle: String? = null,
    testTag: String? = null,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2
                )
            }
        }
        StudioExpressiveSwitch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            testTag = testTag ?: "cam_set_switch_${title.lowercase().replace(" ", "_")}"
        )
    }
}
