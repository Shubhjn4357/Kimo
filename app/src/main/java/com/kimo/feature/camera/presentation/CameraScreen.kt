package com.kimo.feature.camera.presentation

import android.Manifest
import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kimo.design.tokens.KimoHaptics
import com.kimo.feature.camera.domain.model.CameraCaptureMode
import com.kimo.feature.camera.domain.model.CameraTool
import com.kimo.feature.camera.domain.model.RecordingPhase
import com.kimo.feature.camera.permissions.CameraPermissionManager
import com.kimo.feature.camera.presentation.components.CameraActiveToolSheet
import com.kimo.feature.camera.presentation.components.CameraPreview
import com.kimo.feature.camera.presentation.components.CameraSettingsSheet
import com.kimo.feature.camera.presentation.components.CameraToolRail
import com.kimo.feature.camera.presentation.components.CameraTopBar
import com.kimo.feature.camera.presentation.components.CameraZoomSelector
import com.kimo.feature.camera.presentation.components.ClipReviewSheet
import com.kimo.feature.camera.presentation.components.RecordButtonBar
import com.kimo.feature.camera.presentation.components.StoryboardSheet
import com.kimo.feature.camera.presentation.components.TeleprompterOverlay
import kotlinx.coroutines.delay

/**
 * Full-screen Native Camera & Creator Studio screen inspired by Instagram Edits.
 * Connects real CameraX capture, Teleprompter Studio, GPU Green Screen, Filters/Retouch,
 * Background Music mixing, and Multi-Take Review directly to the Kimo Video Editor.
 */
@Composable
fun CameraScreen(
    viewModel: CameraViewModel,
    hapticsEnabled: Boolean,
    onImportMediaToEditor: () -> Unit,
    onOpenAiModels: () -> Unit,
    onOpenProjectInEditor: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    // Least-privilege runtime permission launchers
    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val activity = context as? Activity
        val permanentlyDenied = !granted && activity != null &&
            !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.CAMERA)
        viewModel.onCameraPermissionResult(granted, permanentlyDenied)
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.onAudioPermissionResult(granted)
    }

    // Play-policy zero-permission Android Photo Picker for Green Screen image/video backgrounds
    val gsImagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.attachGreenScreenBackgroundUri(uri, isVideo = false)
    }
    val gsVideoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.attachGreenScreenBackgroundUri(uri, isVideo = true)
    }

    // SAF pickers for local audio & teleprompter .txt scripts
    val musicPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importMusicUri(uri)
    }
    val scriptTxtPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importScriptFromUri(uri)
    }

    // Request camera permission lazily when entering Camera screen
    LaunchedEffect(Unit) {
        viewModel.refreshPermissionsAndHardware()
        if (!CameraPermissionManager.hasCameraPermission(context) && CameraPermissionManager.hasAnyCameraHardware(context)) {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    // Auto-clear status toast after 3.5s
    LaunchedEffect(state.statusBanner) {
        if (state.statusBanner != null) {
            delay(3500L)
            viewModel.clearBanners()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0A0B0F))
            .statusBarsPadding()
            .padding(bottom = 84.dp) // Clearance for 2+1 floating pill bottom bar
            .testTag("camera_studio_screen")
    ) {
        // Main Full-Bleed Rounded Live Camera Frame
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 6.dp, vertical = 4.dp)
        ) {
            CameraPreview(
                state = state,
                controller = viewModel.cameraController,
                onRequestCameraPermission = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
                onOpenAppSettings = {
                    runCatching { context.startActivity(CameraPermissionManager.buildAppSettingsIntent(context)) }
                },
                onCapabilitiesReady = viewModel::onCapabilitiesReady,
                onZoomObserved = viewModel::onZoomObserved,
                onSetZoom = viewModel::setZoomRatio,
                onSetExposure = viewModel::setExposureIndex,
                onFocusTap = viewModel::onFocusTap,
                onTiltUpdated = viewModel::updateDeviceTilt,
                onReady = viewModel::onCameraReady,
                onError = viewModel::onCameraError,
                modifier = Modifier.fillMaxSize()
            )

            // Safe-Area Top Bar inside rounded camera canvas
            CameraTopBar(
                state = state,
                onOpenSettings = { viewModel.setShowSettingsSheet(true) },
                onOpenStoryboard = { viewModel.setShowStoryboardSheet(true) },
                onImportToEditor = onImportMediaToEditor,
                onOpenClipReview = { viewModel.setShowClipReviewSheet(true) },
                modifier = Modifier.align(Alignment.TopCenter)
            )

            // Floating Teleprompter Studio positioned close to top camera lens
            if (state.teleprompter.visible) {
                val topOffsetDp = (54 + (state.teleprompter.verticalPositionFraction * 260f).toInt()).dp
                TeleprompterOverlay(
                    config = state.teleprompter,
                    scripts = state.scripts,
                    activeScript = state.activeScript,
                    isScrolling = state.teleprompterScrolling,
                    resetNonce = state.teleprompterScrollResetNonce,
                    voiceFollowingAvailableOffline = state.voiceFollowingAvailableOffline,
                    voiceFollowingListening = state.voiceFollowingListening,
                    onUpdateConfig = viewModel::updateTeleprompter,
                    onSetScrolling = viewModel::setTeleprompterScrolling,
                    onResetScroll = viewModel::resetTeleprompterScroll,
                    onSelectScript = viewModel::selectScript,
                    onSaveScript = viewModel::saveScript,
                    onDeleteScript = viewModel::deleteScript,
                    onImportTextFile = {
                        runCatching { scriptTxtPicker.launch(arrayOf("text/plain", "text/*")) }
                    },
                    onSetVoiceListening = viewModel::setVoiceFollowingListening,
                    onClose = { viewModel.updateTeleprompter { it.copy(visible = false) } },
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = topOffsetDp, start = 10.dp, end = 10.dp)
                )
            }

            // Left Floating Vertical Creator Tool Rail (hidden during active capture to keep preview clean)
            val isCapturing = state.recordingPhase == RecordingPhase.RECORDING || state.recordingPhase == RecordingPhase.PAUSED
            if (!isCapturing) {
                CameraToolRail(
                    state = state,
                    hapticsEnabled = hapticsEnabled,
                    onSelectTool = viewModel::selectTool,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(top = if (state.teleprompter.visible) 180.dp else 44.dp, bottom = 68.dp)
                )
            }

            // Full-frame Visual Countdown Overlay
            androidx.compose.animation.AnimatedVisibility(
                visible = state.recordingPhase == RecordingPhase.COUNTDOWN && state.countdownRemainingSec > 0,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = Color.Black.copy(alpha = 0.65f),
                    modifier = Modifier
                        .clickable { viewModel.cancelCountdown() }
                        .testTag("camera_countdown_overlay")
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(horizontal = 36.dp, vertical = 22.dp)
                    ) {
                        Text(
                            text = "${state.countdownRemainingSec}",
                            style = MaterialTheme.typography.displayLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = "Tap to cancel",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.78f)
                        )
                    }
                }
            }

            // Floating Status / Error Toast Banner
            val banner = state.errorBanner ?: state.statusBanner
            if (banner != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (state.errorBanner != null) Color(0xFFDC2626).copy(alpha = 0.92f) else Color.Black.copy(alpha = 0.78f),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 58.dp, start = 20.dp, end = 20.dp)
                        .clickable { viewModel.clearBanners() }
                ) {
                    Text(
                        text = banner,
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }

            // Contextual Configuration Card for Active Tool (Music / Green Screen / Timer / Speed / Filters / Retouch / Effects)
            if (state.activeTool != null && !isCapturing) {
                CameraActiveToolSheet(
                    state = state,
                    onDismiss = { viewModel.selectTool(null) },
                    onSelectSoundItem = viewModel::selectLocalSoundLibraryItem,
                    onImportMusic = { runCatching { musicPicker.launch(arrayOf("audio/*")) } },
                    onToggleMusicPreview = viewModel::toggleMusicPreview,
                    onUpdateMusic = viewModel::updateMusic,
                    onUpdateGreenScreen = viewModel::updateGreenScreen,
                    onSetGreenScreenColor = viewModel::setGreenScreenColor,
                    onPickGreenScreenImage = {
                        runCatching { gsImagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                    },
                    onPickGreenScreenVideo = {
                        runCatching { gsVideoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) }
                    },
                    onOpenAiModels = onOpenAiModels,
                    onSetTimerMode = viewModel::setTimerMode,
                    onSetCustomTimerSec = viewModel::setCustomTimerSeconds,
                    onSetTimerAudioTick = viewModel::setTimerAudioTick,
                    onSetTimerHapticTick = viewModel::setTimerHapticTick,
                    onSetSpeedMode = viewModel::setSpeedMode,
                    onSelectFilter = viewModel::selectFilter,
                    onSetFilterIntensity = viewModel::setFilterIntensity,
                    onToggleFavoriteFilter = viewModel::toggleFavoriteFilter,
                    onResetFilter = viewModel::resetFilter,
                    onUpdateRetouch = viewModel::updateRetouch,
                    onResetRetouch = viewModel::resetRetouch,
                    onSelectEffect = viewModel::selectEffect,
                    onSetEffectIntensity = viewModel::setEffectIntensity,
                    onResetEffect = viewModel::resetEffect,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 8.dp)
                )
            } else if (state.cameraPermissionGranted && state.cameraAvailable) {
                // Curved / Floating Zoom Selector anchored above shutter bar
                CameraZoomSelector(
                    stops = state.capabilities.zoomStops,
                    currentZoom = state.zoomRatio,
                    hapticsEnabled = hapticsEnabled,
                    onSelectZoom = viewModel::setZoomRatio,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 12.dp)
                )
            }
        }

        // Compact Video / Photo Mode Pill
        if (state.recordingPhase == RecordingPhase.IDLE) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                horizontalArrangement = Arrangement.Center
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.08f)
                ) {
                    Row(
                        modifier = Modifier.padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        CameraCaptureMode.entries.forEach { mode ->
                            val selected = state.captureMode == mode
                            Surface(
                                onClick = {
                                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                                    viewModel.setCaptureMode(mode)
                                },
                                shape = CircleShape,
                                color = if (selected) Color.White else Color.Transparent,
                                modifier = Modifier.testTag("camera_mode_${mode.name.lowercase()}")
                            ) {
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) Color.Black else Color.White.copy(alpha = 0.78f),
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Bottom Camera Controls Row (Flash + Effects | Record/Shutter | Switch Camera + Quality)
        RecordButtonBar(
            state = state,
            hapticsEnabled = hapticsEnabled,
            onCycleFlash = viewModel::cycleFlashMode,
            onOpenEffects = { viewModel.selectTool(CameraTool.EFFECTS) },
            onRecordTap = {
                if (state.captureMode == CameraCaptureMode.VIDEO &&
                    state.recordingPhase == RecordingPhase.IDLE &&
                    state.quality.recordAudio &&
                    !state.audioPermissionGranted
                ) {
                    audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
                viewModel.onRecordButtonTapped {
                    KimoHaptics.performSnapTick(view, hapticsEnabled)
                }
            },
            onTogglePauseResume = viewModel::togglePauseResumeRecording,
            onFlipCamera = viewModel::toggleLensFacing,
            onOpenQualitySettings = { viewModel.setShowSettingsSheet(true) }
        )
    }

    // Modal Quality Settings Sheet
    if (state.showSettingsSheet) {
        CameraSettingsSheet(
            state = state,
            onUpdateQuality = viewModel::updateQuality,
            onDismiss = { viewModel.setShowSettingsSheet(false) }
        )
    }

    // Modal Storyboard Sheet
    if (state.showStoryboardSheet) {
        StoryboardSheet(
            scenes = state.storyboardScenes,
            onAddScene = viewModel::addStoryboardScene,
            onToggleComplete = viewModel::toggleStoryboardSceneComplete,
            onMoveScene = viewModel::moveStoryboardScene,
            onDeleteScene = viewModel::deleteStoryboardScene,
            onLoadIntoTeleprompter = viewModel::loadSceneIntoTeleprompter,
            onDismiss = { viewModel.setShowStoryboardSheet(false) }
        )
    }

    // Modal Multi-Clip Review / Retake / Edit Sheet
    if (state.showClipReviewSheet) {
        ClipReviewSheet(
            takes = state.sessionTakes,
            onRetakeLast = viewModel::retakeLastClip,
            onDeleteTake = viewModel::deleteSessionTake,
            onReorderTake = viewModel::reorderSessionTake,
            onContinueRecording = { viewModel.setShowClipReviewSheet(false) },
            onEditInFullEditor = {
                viewModel.openTakesInFullEditor { project ->
                    onOpenProjectInEditor(project.id)
                }
            },
            onDismiss = { viewModel.setShowClipReviewSheet(false) }
        )
    }
}
