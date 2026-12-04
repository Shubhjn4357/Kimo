package com.kimo.feature.camera.presentation

import android.Manifest
import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kimo.core.ui.icons.AppIcons
import com.kimo.design.tokens.KimoHaptics
import com.kimo.design.tokens.KimoPalette
import com.kimo.feature.camera.domain.model.CameraCaptureMode
import com.kimo.feature.camera.domain.model.CameraColorMode
import com.kimo.feature.camera.domain.model.CameraResolution
import com.kimo.feature.camera.domain.model.CameraTool
import com.kimo.feature.camera.domain.model.RecordingPhase
import com.kimo.feature.camera.domain.model.TimerCountdownMode
import com.kimo.feature.camera.permissions.CameraPermissionManager
import com.kimo.feature.camera.presentation.components.CameraActiveToolSheet
import com.kimo.feature.camera.presentation.components.CameraModeCarousel
import com.kimo.feature.camera.presentation.components.CameraMusicBottomDrawer
import com.kimo.feature.camera.presentation.components.CameraPreview
import com.kimo.feature.camera.presentation.components.CameraToolRail
import com.kimo.feature.camera.presentation.components.CameraTopBar
import com.kimo.feature.camera.presentation.components.CameraZoomSelector
import com.kimo.feature.camera.presentation.components.ClipReviewSheet
import com.kimo.feature.camera.presentation.components.RecordButtonBar
import com.kimo.feature.camera.presentation.components.StoryboardSheet
import com.kimo.feature.camera.presentation.components.TeleprompterOverlay
import kotlinx.coroutines.delay

/**
 * Full-bleed rounded Camera Studio:
 * - Instant permission refresh on activity/resume & permission prompt result.
 * - Curved arc zoom selector + iPhone-style semicircular zoom wheel.
 * - Left borderless icon+label rail with sensor UI rotation and swipe-hide.
 * - Music Library presented as a bottom sheet drawer with track thumbnails + preview play buttons.
 * - Quick resolution/FPS toggle buttons + Samsung-style Horizontal Lock stabilization.
 */
@Composable
fun CameraScreen(
    viewModel: CameraViewModel,
    hapticsEnabled: Boolean,
    onImportMediaToEditor: () -> Unit,
    onOpenAiModels: () -> Unit,
    onOpenCameraSettings: () -> Unit,
    onOpenProjectInEditor: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val view = LocalView.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    var railExpanded by remember { mutableStateOf(true) }
    var railInteractionToken by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var liveTileBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    var sensorUiRotationDeg by remember { mutableFloatStateOf(0f) }
    var previewContainerSize by remember { mutableStateOf(IntSize.Zero) }

    // Immediately re-check permissions & hardware whenever screen resumes (e.g., returning from Android permission/Settings)
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissionsAndHardware()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(state.teleprompter.visible, state.activeTool) {
        if (state.teleprompter.visible || state.activeTool != null) {
            railExpanded = false
        }
    }

    LaunchedEffect(railExpanded, railInteractionToken, state.recordingPhase) {
        if (railExpanded && state.recordingPhase == RecordingPhase.IDLE && state.activeTool == null) {
            delay(8500L)
            railExpanded = false
        }
    }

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

    LaunchedEffect(Unit) {
        viewModel.refreshPermissionsAndHardware()
        if (!CameraPermissionManager.hasCameraPermission(context) && CameraPermissionManager.hasAnyCameraHardware(context)) {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    LaunchedEffect(state.statusBanner) {
        if (state.statusBanner != null) {
            delay(3200L)
            viewModel.clearBanners()
        }
    }

    val isCapturing = state.recordingPhase == RecordingPhase.RECORDING || state.recordingPhase == RecordingPhase.PAUSED

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(KimoPalette.CameraTrayBackground)
            .statusBarsPadding()
            .padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 2.dp)
            .testTag("camera_studio_screen")
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(30.dp))
                .background(Color.Black)
                .onSizeChanged { previewContainerSize = it }
        ) {
            val shouldSampleLiveTiles = !isCapturing &&
                (state.activeTool == CameraTool.FILTERS || state.activeTool == CameraTool.EFFECTS)

            CameraPreview(
                state = state,
                controller = viewModel.cameraController,
                sampleLiveTiles = shouldSampleLiveTiles,
                hapticsEnabled = hapticsEnabled,
                onLiveTileFrame = { liveTileBitmap = it },
                onRequestCameraPermission = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
                onOpenAppSettings = {
                    runCatching { context.startActivity(CameraPermissionManager.buildAppSettingsIntent(context)) }
                },
                onCapabilitiesReady = viewModel::onCapabilitiesReady,
                onZoomObserved = viewModel::onZoomObserved,
                onSetZoom = viewModel::setZoomRatio,
                onSetExposure = viewModel::setExposureIndex,
                onFocusTap = viewModel::onFocusTap,
                onUnlockAeAf = viewModel::unlockAeAf,
                onFlipCamera = viewModel::toggleLensFacing,
                onSensorOrientationChanged = { sensorUiRotationDeg = it },
                onHorizonRollChanged = viewModel::onHorizonRollUpdated,
                onReady = viewModel::onCameraReady,
                onError = viewModel::onCameraError,
                modifier = Modifier.fillMaxSize()
            )

            // Top Bar + Quick Quality Toggle Drawer
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
            ) {
                CameraTopBar(
                    state = state,
                    sensorUiRotationDeg = sensorUiRotationDeg,
                    onOpenSettings = { viewModel.setShowSettingsSheet(!state.showSettingsSheet) },
                    onToggleHorizontalLock = viewModel::toggleHorizontalLock,
                    onOpenStoryboard = { viewModel.setShowStoryboardSheet(true) },
                    onImportToEditor = onImportMediaToEditor,
                    onOpenClipReview = { viewModel.setShowClipReviewSheet(true) }
                )

                AnimatedVisibility(
                    visible = state.showSettingsSheet && !isCapturing,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = KimoPalette.CameraHudSurface.copy(alpha = 0.92f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 2.dp)
                            .testTag("camera_quick_settings_drawer")
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CameraResolution.entries.filter { it in state.capabilities.supportedResolutions }.forEach { res ->
                                    QuickCameraPill(
                                        label = res.label,
                                        selected = state.quality.resolution == res,
                                        onClick = { viewModel.updateQuality { it.copy(resolution = res) } }
                                    )
                                }
                                listOf(24, 30, 60, 120).filter { it in state.capabilities.supportedFps }.forEach { fps ->
                                    QuickCameraPill(
                                        label = "${fps}fps",
                                        selected = state.quality.fps == fps,
                                        onClick = { viewModel.updateQuality { it.copy(fps = fps) } }
                                    )
                                }
                                CameraCaptureMode.entries.forEach { mode ->
                                    QuickCameraPill(
                                        label = mode.label,
                                        selected = state.captureMode == mode,
                                        onClick = { viewModel.setCaptureMode(mode) }
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    QuickCameraPill(
                                        label = "Grid",
                                        selected = state.quality.showGrid,
                                        onClick = { viewModel.updateQuality { it.copy(showGrid = !it.showGrid) } }
                                    )
                                    QuickCameraPill(
                                        label = "Level",
                                        selected = state.quality.showLevelIndicator,
                                        onClick = { viewModel.updateQuality { it.copy(showLevelIndicator = !it.showLevelIndicator) } }
                                    )
                                    QuickCameraPill(
                                        label = "H-Lock",
                                        selected = state.quality.horizontalLockEnabled,
                                        onClick = viewModel::toggleHorizontalLock
                                    )
                                    if (state.capabilities.supportsHdr) {
                                        QuickCameraPill(
                                            label = "HDR",
                                            selected = state.quality.colorMode == CameraColorMode.HDR,
                                            onClick = {
                                                viewModel.updateQuality {
                                                    it.copy(
                                                        colorMode = if (it.colorMode == CameraColorMode.HDR) CameraColorMode.SDR else CameraColorMode.HDR
                                                    )
                                                }
                                            }
                                        )
                                    }
                                }
                                Surface(
                                    onClick = {
                                        viewModel.setShowSettingsSheet(false)
                                        onOpenCameraSettings()
                                    },
                                    shape = CircleShape,
                                    color = Color.White,
                                    modifier = Modifier.testTag("camera_open_full_settings_btn")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    ) {
                                        Text(
                                            text = "Full Settings",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.Black,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                        Icon(
                                            imageVector = AppIcons.ChevronRight,
                                            contentDescription = null,
                                            tint = Color.Black,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Draggable & Resizable Teleprompter Overlay
            if (state.teleprompter.visible) {
                val topOffsetDp = (58 + (state.teleprompter.verticalPositionFraction * 220f).toInt()).dp
                val xShiftDp = ((state.teleprompter.horizontalOffsetFraction * 200f).toInt()).dp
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
                    containerSize = previewContainerSize,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .offset(x = xShiftDp)
                        .padding(top = topOffsetDp, start = 12.dp, end = 12.dp)
                )
            }

            // Left Floating Borderless Creator Tool Rail
            if (!isCapturing) {
                CameraToolRail(
                    state = state,
                    expanded = railExpanded,
                    hapticsEnabled = hapticsEnabled,
                    sensorUiRotationDeg = sensorUiRotationDeg,
                    onSetExpanded = { next ->
                        railExpanded = next
                        railInteractionToken = System.currentTimeMillis()
                    },
                    onSelectTool = { tool ->
                        railInteractionToken = System.currentTimeMillis()
                        viewModel.selectTool(tool)
                    },
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(top = 56.dp, bottom = 156.dp)
                )
            }

            // Full-frame Visual Countdown Overlay
            AnimatedVisibility(
                visible = state.recordingPhase == RecordingPhase.COUNTDOWN && state.countdownRemainingSec > 0,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = Color.Black.copy(alpha = 0.68f),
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

            // Floating Status / Error / Thermal / Low Storage Safeguard Banners
            val banner = state.errorBanner ?: state.thermalWarningBanner ?: if (state.isLowStorage) {
                "Low storage (${state.availableStorageMb} MB free)"
            } else {
                state.statusBanner
            }
            if (banner != null) {
                val isAlert = state.errorBanner != null || state.thermalWarningBanner != null || state.isLowStorage
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isAlert) KimoPalette.HardwareRed.copy(alpha = 0.92f) else Color.Black.copy(alpha = 0.78f),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 60.dp, start = 20.dp, end = 20.dp)
                        .clickable { viewModel.clearBanners() }
                        .testTag("camera_hud_banner")
                ) {
                    Text(
                        text = banner,
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        maxLines = 2,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }

            // Bottom Overlaid Controls INSIDE Rounded Camera Frame
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val activeSheetKey = if (!isCapturing && state.activeTool != CameraTool.MUSIC && state.activeTool != CameraTool.TELEPROMPTER) {
                    state.activeTool
                } else {
                    null
                }
                AnimatedContent(
                    targetState = activeSheetKey,
                    transitionSpec = {
                        val enter = fadeIn(tween(180)) +
                            slideInVertically(spring(dampingRatio = 0.84f, stiffness = 460f)) { it / 5 } +
                            scaleIn(initialScale = 0.96f, animationSpec = tween(180))
                        val exit = fadeOut(tween(130)) +
                            slideOutVertically(tween(150)) { it / 6 } +
                            scaleOut(targetScale = 0.96f, animationSpec = tween(130))
                        enter togetherWith exit
                    },
                    label = "camera_bottom_panel_transition"
                ) { tool ->
                    if (tool != null) {
                        CameraActiveToolSheet(
                            state = state,
                            liveTileBitmap = liveTileBitmap,
                            onDismiss = { viewModel.selectTool(null) },
                            onUpdateGreenScreen = viewModel::updateGreenScreen,
                            onSetGreenScreenColor = viewModel::setGreenScreenColor,
                            onSelectGreenScreenBackdrop = viewModel::selectGreenScreenBackdrop,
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
                            onSelectOpener = viewModel::selectOpener,
                            onUpdateOpenerCustomization = viewModel::updateOpenerCustomization,
                            onSetEffectIntensity = viewModel::setEffectIntensity,
                            onResetEffect = viewModel::resetEffect,
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                    } else if (state.cameraPermissionGranted && state.cameraAvailable) {
                        CameraZoomSelector(
                            stops = state.capabilities.zoomStops,
                            currentZoom = state.zoomRatio,
                            minZoom = state.capabilities.minZoomRatio,
                            maxZoom = state.capabilities.maxZoomRatio,
                            hapticsEnabled = hapticsEnabled,
                            onSelectZoom = viewModel::setZoomRatio,
                            onAnimateZoomTo = viewModel::animateZoomTo,
                            modifier = Modifier.padding(bottom = 2.dp)
                        )
                    }
                }

                // Centered Scrollable/Draggable iPhone-style Capture Mode Carousel (hold for quick FPS/Res/H-Lock/Timer)
                if (!isCapturing && activeSheetKey == null) {
                    CameraModeCarousel(
                        currentMode = state.captureMode,
                        maxSlowMoFps = state.capabilities.maxSlowMoFps,
                        quality = state.quality,
                        supportedResolutions = state.capabilities.supportedResolutions,
                        supportedFps = state.capabilities.supportedFps,
                        timerMode = state.timerMode,
                        hapticsEnabled = hapticsEnabled,
                        onSelectMode = viewModel::setCaptureMode,
                        onCycleResolution = viewModel::cycleResolution,
                        onCycleFps = viewModel::cycleFps,
                        onToggleHorizontalLock = viewModel::toggleHorizontalLock,
                        onCycleTimer = {
                            val nextTimer = when (state.timerMode) {
                                TimerCountdownMode.OFF -> TimerCountdownMode.SEC_3
                                TimerCountdownMode.SEC_3 -> TimerCountdownMode.SEC_5
                                TimerCountdownMode.SEC_5 -> TimerCountdownMode.SEC_10
                                else -> TimerCountdownMode.OFF
                            }
                            viewModel.setTimerMode(nextTimer)
                        },
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }

                // Bottom Camera Shutter Row
                RecordButtonBar(
                    state = state,
                    hapticsEnabled = hapticsEnabled,
                    sensorUiRotationDeg = sensorUiRotationDeg,
                    onCycleFlash = viewModel::cycleFlashMode,
                    onOpenEffects = { viewModel.selectTool(CameraTool.EFFECTS) },
                    onRecordTap = {
                        if (state.captureMode != CameraCaptureMode.PHOTO &&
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
                    onCycleResolution = viewModel::cycleResolution,
                    onCycleFps = viewModel::cycleFps,
                    onOpenQualitySettings = { viewModel.setShowSettingsSheet(!state.showSettingsSheet) }
                )
            }
        }
    }

    // Bottom Drawer for Music Library
    if (state.activeTool == CameraTool.MUSIC && !isCapturing) {
        CameraMusicBottomDrawer(
            state = state,
            onDismiss = {
                viewModel.stopMusicPlayback()
                viewModel.selectTool(null)
            },
            onSearchMusic = viewModel::refreshOpenSourceMusic,
            onPreviewTrack = viewModel::previewCatalogTrack,
            onSelectCatalogTrack = viewModel::selectOpenSourceMusicTrack,
            onSelectSoundItem = viewModel::selectLocalSoundLibraryItem,
            onImportMusic = { runCatching { musicPicker.launch(arrayOf("audio/*")) } },
            onToggleMusicPreview = viewModel::toggleMusicPreview,
            onUpdateMusic = viewModel::updateMusic
        )
    }

    // Modal Bottom Drawer for Storyboard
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

    // Modal Bottom Drawer for Multi-Clip Review / Retake / Trim / Edit
    if (state.showClipReviewSheet) {
        ClipReviewSheet(
            takes = state.sessionTakes,
            onRetakeLast = viewModel::retakeLastClip,
            onDeleteTake = viewModel::deleteSessionTake,
            onReorderTake = viewModel::reorderSessionTake,
            onTrimTake = viewModel::trimSessionTake,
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

@Composable
private fun QuickCameraPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) Color.White else Color.White.copy(alpha = 0.12f)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) Color.Black else Color.White.copy(alpha = 0.88f),
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}
